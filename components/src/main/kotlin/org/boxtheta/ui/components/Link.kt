package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.awtRole
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.btCssBaseline
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forWords
import org.boxtheta.ui.components.primitives.mirroredInRtl
import org.boxtheta.ui.components.primitives.rememberBtCssStrut
import org.boxtheta.ui.components.primitives.rememberBtTextWidth
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btContentColor
import javax.accessibility.AccessibleRole
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Link values bundle.css sets without a token. */
internal object LinkSpec {
    /** `.bt-link { text-decoration-thickness: 1px }`; `.bt-link:hover { text-decoration-thickness: 2px }`. */
    val Underline = 1.dp
    val UnderlineHover = 2.dp

    /** `text-underline-offset: 3px`: the underline's top edge 3px below the alphabetic baseline (as Chrome draws it). */
    val UnderlineOffset = 3.dp

    /** `.bt-link-ext { font-family: var(--font-mono); font-size: .85em; margin-left: 2px }`. */
    const val EXT_SIZE_EM = 0.85f
    val ExtMargin = 2.dp
}

/**
 * An inline text link named after its destination ("AXI4-Stream specification", never "here"): `link` colour,
 * a 1px underline 3px below the baseline, `signal-strong` and a 2px underline on hover. [external] adds the ↗
 * glyph; [quiet] keeps the surrounding text colour with a `line-strong` underline (footers, dense metadata).
 * [onClick] runs on click or Enter; without it [href] is opened through `LocalUriHandler`. With neither it is
 * an anchor without href: styled, but not focusable and not a link. Space does not activate it, as in browsers.
 *
 * The link is one inline box (the font's content area, as the browser's `<a>` box): place it on a line of text
 * with `BtCssInline` or a baseline-aligned row. A label that wraps is underlined on every line.
 */
@Composable
public fun Link(
    text: String,
    href: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    external: Boolean = false,
    quiet: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
) {
    LinkFrame(href, onClick, external, quiet, interactionSource, modifier, underlineContent = false) { underline ->
        val style = LocalBtTextStyle.current ?: Bt.type.body
        BtUnderlinedText(text, style, underline)
    }
}

/**
 * A link around custom [content] (text gets the link's colour through `LocalBtContentColor`); the underline runs
 * under the whole content at its first baseline. Otherwise as the text overload.
 */
@Composable
public fun Link(
    href: String?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    external: Boolean = false,
    quiet: Boolean = false,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) {
    LinkFrame(href, onClick, external, quiet, interactionSource, modifier, underlineContent = true) { content() }
}

/** The colour and thickness of a link underline (CSS `text-decoration`); [color] Unspecified draws none. */
internal class BtUnderline(val color: Color, val thickness: Dp)

@Composable
private fun LinkFrame(
    href: String?,
    onClick: (() -> Unit)?,
    external: Boolean,
    quiet: Boolean,
    interactionSource: MutableInteractionSource?,
    modifier: Modifier,
    underlineContent: Boolean,
    content: @Composable (BtUnderline) -> Unit,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    // bundle.css has no transition on `.bt-link`: hover changes are immediate.
    val fg = when {
        quiet && hovered -> c.ink
        quiet -> btContentColor() // `color: inherit`
        hovered -> c.signalStrong
        else -> c.link
    }
    val underline = BtUnderline(
        color = if (quiet && !hovered) c.lineStrong else fg, // quiet: `text-decoration-color: line-strong`, hover currentColor
        thickness = if (hovered) LinkSpec.UnderlineHover else LinkSpec.Underline,
    )
    val style = LocalBtTextStyle.current ?: Bt.type.body
    // The `<a>` inline box is the font's content area (ascent + descent rounded as Blink does), not the line box.
    val area = rememberBtCssStrut(style.copy(lineHeight = TextUnit.Unspecified))
    val extStyle = Bt.type.code.merge(TextStyle(fontSize = style.fontSize * LinkSpec.EXT_SIZE_EM)).copy(lineHeight = TextUnit.Unspecified)
    val extArea = rememberBtCssStrut(extStyle)

    Layout(
        content = {
            CompositionLocalProvider(LocalBtContentColor provides fg) {
                val contentModifier = if (underlineContent) Modifier.btUnderlineAtBaseline(underline) else Modifier
                Box(contentModifier) { content(underline) }
                if (external) {
                    val glyphStyle = extStyle.copy(lineHeight = extArea.lineHeight.sp)
                    BtText(
                        BtGlyphs.ARROW_UP_RIGHT,
                        Modifier
                            .btProbe("bt-link-ext")
                            .btUnderlineAtBaseline(underline)
                            .mirroredInRtl()
                            .btCssLineBox(glyphStyle.lineHeight) // Skia's line is taller than the CSS content area
                            .btCssOneLineWidth(BtGlyphs.ARROW_UP_RIGHT, glyphStyle)
                            .clearAndSetSemantics { }, // aria-hidden
                        style = glyphStyle,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        },
        modifier = modifier
            .btProbe("bt-link")
            .btCssBaseline(area.above.dp)
            .btFocusRing(source, radius = BtRadius.radius0) // `a` has no border radius
            .btLinkBehavior(href, onClick, source),
    ) { measurables, constraints ->
        val ext = if (external) measurables[1].measure(Constraints()) else null
        val extW = if (ext != null) LinkSpec.ExtMargin.roundToPx() + ext.width else 0
        val maxW = if (constraints.hasBoundedWidth) max(0, constraints.maxWidth - extW) else Constraints.Infinity
        val p = measurables[0].measure(Constraints(maxWidth = maxW))
        val ascent = area.above * density
        val descent = (area.lineHeight - area.above) * density
        val first = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }?.toFloat() ?: ascent
        val last = p[LastBaseline].takeIf { it != AlignmentLine.Unspecified }?.toFloat() ?: first
        // Trim the content's line box to the content area of its first and last line.
        val top = (first - ascent).roundToInt()
        val bottom = (last + descent).roundToInt()
        val width = (p.width + extW).coerceIn(constraints.minWidth, max(constraints.minWidth, constraints.maxWidth))
        val height = (bottom - top).coerceIn(constraints.minHeight, max(constraints.minHeight, constraints.maxHeight))
        layout(width, height, mapOf(FirstBaseline to (first - top).roundToInt(), LastBaseline to (last - top).roundToInt())) {
            p.placeRelative(0, -top)
            if (ext != null) {
                val extBase = ext[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: ext.height
                // `vertical-align: baseline`: the glyph sits on the link's (last) baseline.
                ext.placeRelative(p.width + LinkSpec.ExtMargin.roundToPx(), (last - top).roundToInt() - extBase)
            }
        }
    }
}

/**
 * The behaviour of an `<a href>`: one Tab stop; Enter and a click activate it (Space does not, as in browsers,
 * and passes on to the parent); pointer cursor; the AWT `HYPERLINK` accessibility role (Compose has no link
 * [androidx.compose.ui.semantics.Role]); one merged semantics node named by its text. [onClick] wins over
 * [href]; [href] alone is opened through `LocalUriHandler`. With neither it is an anchor without href: only hover
 * is tracked (CSS `:hover` still applies); not focusable, no role. Hover and focus are reported to [source].
 */
@OptIn(ExperimentalComposeUiApi::class) // awtRole
@Composable
internal fun Modifier.btLinkBehavior(
    href: String?,
    onClick: (() -> Unit)?,
    source: MutableInteractionSource,
): Modifier {
    if (href == null && onClick == null) return this.hoverable(source) // `a:hover` still matches
    val uriHandler = LocalUriHandler.current
    val action by rememberUpdatedState<() -> Unit>({ if (onClick != null) onClick() else uriHandler.openUri(href!!) })
    return this
        .onKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                action()
                true
            } else {
                false
            }
        }
        .focusable(interactionSource = source)
        .hoverable(source)
        .pointerHoverIcon(PointerIcon.Hand)
        .pointerInput(Unit) { detectTapGestures(onTap = { action() }) }
        .semantics(mergeDescendants = true) {
            awtRole = AccessibleRole.HYPERLINK
            onClick { action(); true }
        }
}

/** Draws [underline] under the whole element, [LinkSpec.UnderlineOffset] below its first baseline. */
@Composable
internal fun Modifier.btUnderlineAtBaseline(underline: BtUnderline): Modifier {
    val baseline = remember { FloatArray(1) { Float.NaN } }
    return this
        .drawBehind {
            if (underline.color == Color.Unspecified || baseline[0].isNaN()) return@drawBehind
            val y = baseline[0] + LinkSpec.UnderlineOffset.toPx()
            drawRect(underline.color, Offset(0f, y), Size(size.width, underline.thickness.toPx()))
        }
        .layout { m, c ->
            val p = m.measure(c)
            baseline[0] = p[FirstBaseline].takeIf { it != AlignmentLine.Unspecified }?.toFloat() ?: Float.NaN
            layout(p.width, p.height) { p.place(0, 0) }
        }
}

/**
 * [text] in [style] (colour from `LocalBtContentColor`) with [underline] under every line, 3px below its baseline;
 * one line is as wide as the browser makes it (the fractional advance, snapped to a device pixel).
 */
@Composable
internal fun BtUnderlinedText(text: String, style: TextStyle, underline: BtUnderline?, modifier: Modifier = Modifier) {
    val layoutResult = remember { mutableStateOf<TextLayoutResult?>(null) }
    BasicText(
        text,
        modifier
            .drawBehind {
                val l = layoutResult.value ?: return@drawBehind
                if (underline == null || underline.color == Color.Unspecified) return@drawBehind
                val off = LinkSpec.UnderlineOffset.toPx()
                val t = underline.thickness.toPx()
                // Where the text begins: its last fraction of a pixel sticks out at the layout's end
                // (btCssOneLineWidth).
                val x = if (layoutDirection == LayoutDirection.Rtl) size.width - l.size.width else 0f
                for (i in 0 until l.lineCount) {
                    val left = x + l.getLineLeft(i)
                    val right = x + l.getLineRight(i)
                    if (right > left) drawRect(underline.color, Offset(left, l.getLineBaseline(i) + off), Size(right - left, t))
                }
            }
            .btCssOneLineWidth(text, style),
        style = style.merge(TextStyle(color = btContentColor())).forWords(text),
        onTextLayout = { layoutResult.value = it },
    )
}

/**
 * Reports one line of [text] in [style] as wide as the browser makes it ([rememberBtTextWidth]: the fractional
 * advance snapped to a device pixel) instead of Compose's whole-pixel ceiling; wrapped text keeps its width.
 * The text still draws in full (at most a pixel's fraction past the reported edge).
 */
@Composable
internal fun Modifier.btCssOneLineWidth(text: String, style: TextStyle): Modifier {
    val css = rememberBtTextWidth(text, style)
    return this.layout { m, c ->
        val p = m.measure(c)
        val single = p[FirstBaseline] == p[LastBaseline]
        val w = if (single) min(p.width, css.roundToPx()).coerceAtLeast(c.minWidth) else p.width
        layout(w, p.height) { p.placeRelative(0, 0) }
    }
}

/** The CSS `line-height: normal` of [style]: its font's ascent + descent, rounded as Blink rounds them. */
@Composable
internal fun rememberCssNormalLineHeight(style: TextStyle): TextUnit =
    rememberBtCssStrut(style.copy(lineHeight = TextUnit.Unspecified)).lineHeight.sp
