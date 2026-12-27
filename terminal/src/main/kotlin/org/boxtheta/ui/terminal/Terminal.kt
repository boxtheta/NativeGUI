package org.boxtheta.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtBreakpoint
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.drawInsetRing
import java.awt.GraphicsEnvironment

/** Terminal values bundle.css sets without a token. */
internal object TerminalSpec {
    /** `.bt-term-head { min-height: 40px }`. */
    val HeadMinHeight = 40.dp
    /** `.bt-term-head`, `.bt-term-detail { font-size: 12px }`; the head's `line-height: normal` is 16 px in JetBrains Mono. */
    val FontSize = 12.sp
    val HeadLineHeight = 16.sp
    /** `.bt-term-detail { line-height: 18px }`. */
    val DetailLineHeight = 18.sp
    /** `.bt-kbd { font-size: 11px }`; inline, its box is the font's content area (14 px) plus the 1 + 2 px borders. */
    val KeyFontSize = 11.sp
    val KeyContentHeight = 14.sp
    val KeyPaddingX = 5.dp
    val KeyBottomBorder = 2.dp
    val HINT_ENTER: String get() = Texts.terminal.enterKey
    val HINT_LEAVE_KEY: String get() = Texts.terminal.leaveKeys
}

/**
 * The handle of a [Terminal] (`index.d.ts` TerminalHandle): its connection state and the actions of the web
 * version's ref. Methods may be called from any thread; they do nothing while no [Terminal] uses this state.
 */
@Stable
public class TerminalState internal constructor() {
    /** The connection state the header shows. */
    public var status: TerminalStatus by mutableStateOf(TerminalStatus.Idle)
        internal set

    /** The one-line detail of the last status report (errors, abnormal closes), or empty. */
    public var detail: String by mutableStateOf("")
        internal set

    @Volatile internal var controller: TerminalController? = null

    /** Connects the transport (again). */
    public fun connect() {
        controller?.connect()
    }

    /** Closes the transport; the status becomes `Closed`. */
    public fun disconnect() {
        controller?.let { it.disconnect(it.transport) }
    }

    /** Writes [data] to the screen (not to the transport): text with escape sequences, as a program would. */
    public fun write(data: String) {
        controller?.write(data)
    }

    /** Writes UTF-8 [data] to the screen; a character split across two calls is decoded correctly. */
    public fun write(data: ByteArray) {
        controller?.write(data)
    }

    /** Clears the screen and the scrollback, keeping the cursor's line (xterm.js `clear()`). */
    public fun clear() {
        controller?.clear()
    }

    /** Moves keyboard focus into the screen (as Enter on the frame does). */
    public fun focus() {
        controller?.focusScreen()
    }
}

/** A [TerminalState] for one [Terminal]. */
@Composable
public fun rememberTerminalState(): TerminalState = remember { TerminalState() }

/** How the screen is shown: a Swing component (a real window) or a picture of it (headless scenes). */
internal enum class TerminalScreenMode { Auto, Swing, Offscreen }

/**
 * Forces a [TerminalScreenMode]. [TerminalScreenMode.Auto] uses Swing unless AWT is headless: a `SwingPanel`
 * needs a window, which `ImageComposeScene` and `runComposeUiTest` do not have.
 */
internal val LocalTerminalScreenMode = staticCompositionLocalOf { TerminalScreenMode.Auto }

/**
 * A terminal emulator (JediTerm) connected to a [transport]: a header with [title], the connection state and a
 * Connect/Reconnect button, and the screen ([height] tall, padding included). The frame is one Tab stop: Enter
 * (or a click on the screen) moves keyboard focus into the screen, which then takes every key including Tab;
 * Shift+Esc comes back to the frame. Output is themed from the colour tokens and follows theme changes.
 *
 * [fontSize] is in px (JetBrains Mono); [scrollback] lines are kept (read when the terminal is created).
 * [autoConnect] connects as soon as the terminal (or a new [transport]) appears. [readOnly] shows output but
 * sends no keystrokes. [onStatusChange] gets every status report with its detail. [state] reports the status
 * and connects, disconnects, writes, clears and focuses from code.
 *
 * In a window the screen is a Swing component (through `SwingPanel`), which draws above Compose content that
 * overlaps it; see the module README.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
public fun Terminal(
    transport: TerminalTransport?,
    modifier: Modifier = Modifier,
    title: String = Texts.terminal.defaultTitle,
    height: Dp = 360.dp,
    fontSize: Int = 13,
    scrollback: Int = 5000,
    autoConnect: Boolean = true,
    readOnly: Boolean = false,
    onStatusChange: (status: TerminalStatus, detail: String) -> Unit = { _, _ -> },
    state: TerminalState = rememberTerminalState(),
) {
    val colors = Bt.colors
    val termColors = remember(colors) { TerminalController.colorsOf(colors) }
    val mode = LocalTerminalScreenMode.current
    val offscreen = when (mode) {
        TerminalScreenMode.Auto -> GraphicsEnvironment.isHeadless()
        TerminalScreenMode.Swing -> false
        TerminalScreenMode.Offscreen -> true
    }
    val controller = remember(state, offscreen) {
        TerminalController(state, title, termColors, fontSize, scrollback, offscreen)
    }
    val frameRequester = remember { FocusRequester() }
    val statusCallback by rememberUpdatedState(onStatusChange)
    val blink = !(Bt.reducedMotion || LocalBtFrozenAnimations.current)

    DisposableEffect(controller) {
        state.controller = controller
        controller.onStatusChange = { st, detail -> statusCallback(st, detail) }
        controller.onLeave = { runCatching { frameRequester.requestFocus() } }
        onDispose {
            if (state.controller === controller) state.controller = null
            controller.dispose()
        }
    }
    SideEffect {
        controller.readOnly = readOnly
        controller.blink = blink
    }
    LaunchedEffect(controller, termColors) { controller.applyColors(termColors) }
    LaunchedEffect(controller, fontSize) { controller.setFontSize(fontSize) }
    DisposableEffect(controller, transport) {
        controller.transport = transport
        if (transport != null && autoConnect) controller.connect()
        onDispose { controller.disconnect(transport) }
    }

    val status = state.status
    val detail = state.detail
    var frameFocused by remember { mutableStateOf(false) }
    val screenFocused by controller.screenFocused
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val canConnect = transport != null &&
        (status == TerminalStatus.Idle || status == TerminalStatus.Closed || status == TerminalStatus.Error)

    Column(
        modifier
            .btProbe("bt-term")
            .btFocusRing(frameFocused, BtRadius.radiusMd)
            .semantics {
                contentDescription = title
                stateDescription = status.word
            }
            .focusRequester(frameRequester)
            .onFocusChanged { frameFocused = it.isFocused }
            .onKeyEvent { e ->
                if (frameFocused && e.type == KeyEventType.KeyDown && (e.key == Key.Enter || e.key == Key.NumPadEnter)) {
                    controller.focusScreen()
                    true
                } else {
                    false
                }
            }
            .focusable()
            .clip(shape)
            .background(colors.surfaceSunken)
            .border(BtStroke.strokeHairline, colors.line, shape)
            .padding(BtStroke.strokeHairline),
    ) {
        Header(title, status, canConnect, onConnect = { controller.connect() })
        if (detail.isNotEmpty()) Detail(detail)
        Box(
            Modifier
                .btProbe("bt-term-screen")
                .fillMaxWidth()
                .height(height)
                .then(if (screenFocused) Modifier.drawInsetRing(colors.focus, 0.dp) else Modifier)
                // CSS: space-2 above and below, space-3 left, none right. The 2 px on the right keep the
                // focus ring visible beside the screen, which (unlike xterm's) paints an opaque background.
                .padding(start = BtSpace.space3, top = BtSpace.space2, bottom = BtSpace.space2, end = BtStroke.strokeBracket),
        ) {
            if (offscreen) OffscreenScreen(controller) else SwingScreen(controller)
        }
    }
}

@Composable
private fun Header(title: String, status: TerminalStatus, canConnect: Boolean, onConnect: () -> Unit) {
    val colors = Bt.colors
    val head = Bt.type.code.merge(TextStyle(fontSize = TerminalSpec.FontSize, lineHeight = TerminalSpec.HeadLineHeight))
    val density = LocalDensity.current
    val wide = with(density) { LocalWindowInfo.current.containerSize.width.toDp() } >= BtBreakpoint.bpMd
    Row(
        Modifier
            .btProbe("bt-term-head")
            .fillMaxWidth()
            .background(colors.surfaceRaised)
            .drawBehind {
                val w = BtStroke.strokeHairline.toPx()
                drawRect(colors.line, topLeft = Offset(0f, size.height - w), size = androidx.compose.ui.geometry.Size(size.width, w))
            }
            .padding(bottom = BtStroke.strokeHairline)
            .heightIn(min = TerminalSpec.HeadMinHeight)
            .padding(start = BtSpace.space3, end = BtSpace.space2),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BtText(
            title,
            Modifier.weight(1f).btProbe("bt-term-title"),
            style = head.merge(TextStyle(fontWeight = FontWeight.SemiBold)),
            color = colors.ink,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (wide) Hint(head)
        StatusPill(status.pill, text = status.word)
        if (canConnect) {
            val said = if (status == TerminalStatus.Idle) Texts.terminal.connectButton else Texts.terminal.reconnectButton
            Button(said, onConnect, size = ButtonSize.Sm)
        }
    }
}

/** `.bt-term-hint`: "Enter to type, Shift+Esc to leave", with the two keys as inline key caps. */
@Composable
private fun Hint(style: TextStyle) {
    val faint = Bt.colors.inkFaint
    // One sentence for its translator, cut here at the places of the two keys: a NUL and a letter stand for each.
    val pieces = Texts.terminal.hint(enter = "\u0000e", leave = "\u0000l").split('\u0000')
    Row(Modifier.btProbe("bt-term-hint"), verticalAlignment = Alignment.Top) {
        pieces.forEachIndexed { i, piece ->
            if (i > 0) InlineKey(if (piece.startsWith('e')) TerminalSpec.HINT_ENTER else TerminalSpec.HINT_LEAVE_KEY)
            val words = if (i > 0) piece.drop(1) else piece
            if (words.isNotEmpty()) HintText(words, style, faint)
        }
    }
}

@Composable
private fun HintText(text: String, style: TextStyle, color: androidx.compose.ui.graphics.Color) {
    BtText(text, Modifier.btCssTextWidth(text, style), style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
}

/**
 * An inline `.bt-kbd` (the hint uses the class on a plain `<kbd>`, not the Kbd component's block key cap):
 * 1 px `line` border, 2 px at the bottom, `radius-sm`, `surface`, mono 11 px `ink-muted`. Its top is the line's
 * top and it hangs 1 px below the 16 px line, as the inline box does in the reference.
 */
@Composable
private fun InlineKey(key: String) {
    val colors = Bt.colors
    val style = Bt.type.code.merge(TextStyle(fontSize = TerminalSpec.KeyFontSize, lineHeight = TerminalSpec.KeyContentHeight))
    val hair = BtStroke.strokeHairline
    val shape = RoundedCornerShape(BtRadius.radiusSm)
    Box(
        Modifier
            // Take only the line's height in the row; the key cap's extra pixel hangs below it.
            .layout { m, c ->
                val p = m.measure(c.copy(minHeight = 0, maxHeight = androidx.compose.ui.unit.Constraints.Infinity))
                val lineH = TerminalSpec.HeadLineHeight.roundToPx()
                layout(p.width, minOf(p.height, lineH)) { p.place(0, 0) }
            }
            .btProbe("bt-kbd")
            .clip(shape)
            .background(colors.line)
            .padding(start = hair, end = hair, top = hair, bottom = TerminalSpec.KeyBottomBorder)
            .background(colors.surface)
            .padding(horizontal = TerminalSpec.KeyPaddingX),
    ) {
        BtText(key, Modifier.btCssTextWidth(key, style), style = style, color = colors.inkMuted, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
    }
}

/** `.bt-term-detail` (role=status): the one-line detail of an error or abnormal close. */
@Composable
private fun Detail(detail: String) {
    val colors = Bt.colors
    val style = Bt.type.code.merge(TextStyle(fontSize = TerminalSpec.FontSize, lineHeight = TerminalSpec.DetailLineHeight))
    Box(
        Modifier
            .btProbe("bt-term-detail")
            .fillMaxWidth()
            .background(colors.surfaceRaised)
            .drawBehind {
                val w = BtStroke.strokeHairline.toPx()
                drawRect(colors.line, topLeft = Offset(0f, size.height - w), size = androidx.compose.ui.geometry.Size(size.width, w))
            }
            .padding(bottom = BtStroke.strokeHairline)
            .padding(horizontal = BtSpace.space3, vertical = BtSpace.space1)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        BtText(detail, style = style, color = colors.inkMuted)
    }
}

@Composable
private fun SwingScreen(controller: TerminalController) {
    SwingPanel(
        background = Bt.colors.surfaceSunken,
        factory = { controller.container },
        modifier = Modifier.fillMaxSize(),
    )
}

/**
 * The screen as a picture: JediTerm paints into an image whenever its content, size or colours change. Used
 * where there is no window (headless renders and tests); it shows exactly what the Swing screen would.
 */
@Composable
private fun OffscreenScreen(controller: TerminalController) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    val version = controller.renderVersion.intValue
    val density = LocalDensity.current.density
    LaunchedEffect(controller, size, version, density) {
        if (size.width > 0 && size.height > 0) {
            image = controller.snapshot(size.width, size.height, density)?.toComposeImageBitmap()
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .drawBehind { image?.let { drawImage(it) } },
    )
}
