package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.primitives.InDirection
import org.boxtheta.ui.components.primitives.btCssTextAdvance
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing
import java.awt.datatransfer.StringSelection

/** CodeBlock values bundle.css and bundle.js set without a token. */
internal object CodeBlockSpec {
    /** `.bt-code-head { height: 36px; font-size: 12px }` plus its 1 px bottom border. */
    val HeadHeight = 36.dp
    val HeadFontSize = 12.sp
    /** `.bt-code-lang { font-size: 11px; letter-spacing: .08em }`. */
    val LangFontSize = 11.sp
    const val LANG_TRACKING_EM = 0.08f
    /** `.bt-code-copy { height: 26px }` (border box). */
    val CopyHeight = 26.dp
    /** `.bt-code-lines .bt-code-line::before { width: 3ch }`. */
    const val NUMBER_CH = 3
    /** bundle.js: "Copied" shows for 1.6 s after a copy. */
    const val COPIED_MILLIS = 1600L
    val COPY: String get() = Texts.controls.codeBlock.copyButton
    val COPIED: String get() = Texts.controls.codeBlock.copiedButton
    /** Chrome scrolls a focused scroller by 40 px per arrow key press. */
    val ArrowStep = 40.dp
    /** `pre` keeps tabs at `tab-size: 8`. */
    const val TAB_SIZE = 8

    /** bundle.js: `String(code).replace(/\n$/, '').split('\n')`. */
    fun lines(code: String): List<String> = code.removeSuffix("\n").split("\n")

    /** A line with its tabs expanded to the next multiple of [TAB_SIZE] columns, as `pre` shows them. */
    fun expandTabs(line: String): String {
        if ('\t' !in line) return line
        val sb = StringBuilder()
        for (ch in line) {
            if (ch == '\t') {
                val n = TAB_SIZE - sb.length % TAB_SIZE
                repeat(n) { sb.append(' ') }
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }
}

/**
 * A block of [code] or a command on `surface-sunken`, in the `code` text style (JetBrains Mono 13/20). With a
 * [filename] or a [language] it has a header: the file name, the language in uppercase and a Copy button, which
 * puts [code] on the clipboard (`LocalClipboard`) and reads "Copied" for 1.6 s. [lineNumbers] numbers the lines
 * in `ink-faint`; the numbers cannot be selected. The code is selectable and never wraps: a long line scrolls
 * the block sideways, and then the block is a Tab stop whose Left and Right arrows scroll it by 40 px.
 * [copyInteractionSource] receives the Copy button's hover and focus. Code runs from left to right in a right-to-left
 * layout too; the header is mirrored.
 */
@Composable
public fun CodeBlock(
    code: String,
    modifier: Modifier = Modifier,
    filename: String? = null,
    language: String? = null,
    lineNumbers: Boolean = false,
    copyInteractionSource: MutableInteractionSource? = null,
) {
    val c = Bt.colors
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    // `figure.bt-code`: 1 px `line` border, radius-md, `overflow: hidden`; the head and the code are clipped to the inner corner.
    Column(
        modifier
            .btProbe("bt-code")
            .fillMaxWidth()
            .background(c.surfaceSunken, shape)
            .border(BtStroke.strokeHairline, c.line, shape)
            .padding(BtStroke.strokeHairline)
            .clip(RoundedCornerShape(BtRadius.radiusMd - BtStroke.strokeHairline)),
    ) {
        if (filename != null || language != null) CodeHead(code, filename, language, copyInteractionSource)
        // Code runs from left to right in any layout, its line numbers at the left; only the head is mirrored.
        InDirection(LayoutDirection.Ltr) { CodePre(code, lineNumbers) }
    }
}

/** `figcaption.bt-code-head`: file name, language (pushed to the end by `margin-left: auto`) and the Copy button, gap space-3. */
@Composable
private fun CodeHead(code: String, filename: String?, language: String?, copyInteractionSource: MutableInteractionSource?) {
    val c = Bt.colors
    val base = Bt.type.code.merge(TextStyle(fontSize = CodeBlockSpec.HeadFontSize))
    // Each span keeps its font's `line-height: normal` (12 px → 16, 11 px → 14).
    val fileStyle = base.copy(lineHeight = rememberBtCssStrut(base.copy(lineHeight = TextUnit.Unspecified)).lineHeight.sp)
    val langBase = base.merge(TextStyle(fontSize = CodeBlockSpec.LangFontSize, letterSpacing = CodeBlockSpec.LANG_TRACKING_EM.em))
    val langStyle = langBase.copy(lineHeight = rememberBtCssStrut(langBase.copy(lineHeight = TextUnit.Unspecified)).lineHeight.sp)
    val line = c.line
    Row(
        Modifier
            .btProbe("bt-code-head")
            .fillMaxWidth()
            .background(c.surfaceRaised)
            .drawBehind {
                val w = BtStroke.strokeHairline.toPx()
                drawRect(line, topLeft = Offset(0f, size.height - w), size = Size(size.width, w)) // border-bottom
            }
            .padding(bottom = BtStroke.strokeHairline)
            .height(CodeBlockSpec.HeadHeight)
            .padding(start = BtSpace.space3, end = BtSpace.space2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val file = filename.orEmpty()
        BtText(
            file, Modifier.btProbe("bt-code-file").btCssTextWidth(file, fileStyle),
            style = fileStyle.forValue(), color = c.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
        )
        Spacer(Modifier.width(BtSpace.space3))
        Spacer(Modifier.weight(1f))
        val lang = language.orEmpty().uppercase() // text-transform: uppercase
        BtText(
            lang,
            Modifier
                .btProbe("bt-code-lang")
                .btCssTextWidth(lang, langStyle)
                .clearAndSetSemantics { if (language != null) text = AnnotatedString(language) }, // read as written
            style = langStyle, color = c.inkFaint, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
        )
        Spacer(Modifier.width(BtSpace.space3))
        CopyButton(code, fileStyle, copyInteractionSource)
    }
}

/** `.bt-code-copy`: 26 px, 1 px `line-strong` border (`ink` on hover), transparent; "Copy", then "Copied" for 1.6 s. */
@OptIn(ExperimentalComposeUiApi::class) // ClipEntry(Transferable) on desktop
@Composable
private fun CopyButton(code: String, style: TextStyle, interactionSource: MutableInteractionSource?) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    var copies by remember { mutableIntStateOf(0) }
    var copied by remember { mutableStateOf(false) }
    if (copies > 0) {
        // Each copy restarts the 1.6 s (bundle.js starts a new timeout; the clock is the composition's).
        LaunchedEffect(copies) {
            copied = true
            delay(CodeBlockSpec.COPIED_MILLIS)
            copied = false
        }
    }
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    val text = if (copied) CodeBlockSpec.COPIED else CodeBlockSpec.COPY
    Box(
        Modifier
            .btProbe("bt-code-copy")
            .height(CodeBlockSpec.CopyHeight)
            .btFocusRing(focused, BtRadius.radiusSm)
            .border(BtStroke.strokeHairline, if (hovered) c.ink else c.lineStrong, shape)
            .pointerHoverIcon(PointerIcon.Hand)
            .clickable(interactionSource = source, indication = null, role = Role.Button) {
                scope.launch {
                    // navigator.clipboard.writeText(code).then(done, () => {}): no feedback when the write fails.
                    val ok = runCatching { clipboard.setClipEntry(ClipEntry(StringSelection(code))) }.isSuccess
                    if (ok) copies++
                }
            }
            .padding(horizontal = BtSpace.space2 + BtStroke.strokeHairline),
        contentAlignment = Alignment.Center,
    ) {
        BtText(
            text, Modifier.btCssTextWidth(text, style),
            style = style, color = c.ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible,
        )
    }
}

/**
 * `pre.bt-code-pre`: padding space-3 / space-4, `overflow-x: auto`. The code is one selectable text (so a
 * selection over several lines copies with its line breaks); the line numbers sit in a column beside it.
 */
@Composable
private fun CodePre(code: String, lineNumbers: Boolean) {
    val c = Bt.colors
    val style = Bt.type.code
    val lines = remember(code) { CodeBlockSpec.lines(code).map(CodeBlockSpec::expandTabs) }
    val joined = remember(lines) { lines.joinToString("\n") }
    val scroll = rememberScrollState()
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    // Chrome makes a scroller without focusable content a Tab stop only while it can scroll.
    val scrollable = scroll.maxValue > 0
    val measurer = rememberTextMeasurer()
    // `width: 3ch`: three advances of "0".
    val numberWidth: Dp = remember(style, density, measurer) {
        with(density) { (btCssTextAdvance(measurer, "0", style, density) * CodeBlockSpec.NUMBER_CH).toDp() }
    }
    val gap = BtSpace.space3 // `margin-right: var(--space-3)`
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // The inline box of each `.bt-code-line` span: the font's ascent + descent, set on the 20 px line.
    val strut = rememberBtCssStrut(style)
    val content = rememberBtCssStrut(style.copy(lineHeight = TextUnit.Unspecified))
    val inlineTop = (strut.above - content.above).dp
    val inlineHeight = content.lineHeight.dp
    val lineHeight = strut.lineHeight.dp

    Box(
        Modifier
            .btProbe("bt-code-pre")
            .fillMaxWidth()
            .btFocusRing(focused && scrollable, BtRadius.radius0, inset = true)
            .onKeyEvent { e ->
                if (!scrollable || e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onKeyEvent false
                val step = with(density) { CodeBlockSpec.ArrowStep.toPx() }
                when (e.key) {
                    Key.DirectionLeft -> { scope.launch { scroll.scrollBy(-step) }; true }
                    Key.DirectionRight -> { scope.launch { scroll.scrollBy(step) }; true }
                    else -> false
                }
            }
            .focusable(enabled = scrollable, interactionSource = source)
            .horizontalScroll(scroll),
    ) {
        Box(Modifier.padding(horizontal = BtSpace.space4, vertical = BtSpace.space3)) {
            Row {
                if (lineNumbers) {
                    Column(Modifier.clearAndSetSemantics { }) { // user-select: none; not part of the code
                        lines.indices.forEach { i ->
                            BtText(
                                (i + 1).toString(),
                                Modifier.width(numberWidth).height(lineHeight),
                                style = style, color = c.inkFaint, maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                                overflow = TextOverflow.Visible,
                            )
                        }
                    }
                    Spacer(Modifier.width(gap))
                }
                SelectionContainer {
                    BasicText(
                        joined,
                        style = style.merge(TextStyle(color = c.ink)),
                        softWrap = false,
                        onTextLayout = { layout = it },
                        modifier = Modifier.semantics { },
                    )
                }
            }
            // Geometry of the `.bt-code-line` spans (number box included), for the reference comparison.
            Column {
                lines.indices.forEach { i ->
                    val right = layout?.takeIf { i < it.lineCount }?.getLineRight(i) ?: 0f
                    val w = (if (lineNumbers) numberWidth + gap else 0.dp) + with(density) { right.toDp() }
                    Box(Modifier.height(lineHeight)) {
                        Box(Modifier.padding(top = inlineTop).btProbe("bt-code-line").size(w, inlineHeight))
                    }
                }
            }
        }
    }
}

