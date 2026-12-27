package org.boxtheta.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.animateBtColor
import kotlin.math.roundToInt

/**
 * The window operations a [WindowTitleBar] performs. [BtWindow] and [BtDialogWindow] provide one for their AWT
 * window; tests and previews can provide their own. Pointer positions are screen coordinates in AWT's units (the
 * logical pixels `java.awt.MouseEvent.getLocationOnScreen` reports); when no AWT event is at hand (a test scene),
 * they are the pointer's position in the bar.
 */
public interface WindowControls {
    /** True while the window is maximised (the maximise button shows the restore glyph). */
    public val isMaximized: Boolean

    /** True if the window can be minimised here (the button is left out otherwise). */
    public val canMinimize: Boolean

    /** True if the window can be maximised (the button is left out otherwise, and a double-click does nothing). */
    public val canMaximize: Boolean

    public fun minimize()
    public fun toggleMaximize()

    /** Asks to close: the owner's `onCloseRequest`. */
    public fun close()

    /** A drag of the bar starts at [pointer] (after the touch slop). */
    public fun moveStart(pointer: Offset)

    /** The drag is at [pointer]: move the window by the distance from the start (restoring a maximised window first). */
    public fun moveTo(pointer: Offset)

    public fun moveEnd()
}

/** The buttons at the end of a [WindowTitleBar]. */
public enum class WindowButton { Minimize, Maximize, Close }

/** The accessible names (and tooltips) of the window buttons and the window menu items. */
public object WindowText {
    public val MINIMIZE: String get() = Texts.window.minimize
    public val MAXIMIZE: String get() = Texts.window.maximize
    public val RESTORE: String get() = Texts.window.restore
    public val CLOSE: String get() = Texts.window.close
    public val MOVE_HINT: String get() = Texts.window.menu
}

/**
 * The title bar the library draws for a window with custom decorations (Windows and Linux by default; see
 * [BtWindow]): `control-md` tall on `surface` with a `line` rule under it; the app [icon] (`space-4` square), the
 * [menuBar] inline (as an IDE puts it), the [title] in body-sm, and minimise, maximise/restore and close buttons
 * drawn as JetBrains Mono glyphs (− □ ×; restore is two squares), `control-lg` wide. Hover grounds the buttons in
 * `line` (pressed `line-strong`); close hovers in `fault` with an `on-fault` ×. [active] false (an unfocused
 * window) draws the title, menus and glyphs in `ink-faint`.
 *
 * The [menuBar] gets the width the buttons and a drag area ([WindowSpec.MinDragWidth]) leave, so in a narrow window
 * the menus never push the buttons out: give it a collapsible [MenuBar] (as [BtWindow] does) to fold them into one
 * title there.
 *
 * Dragging the bar moves the window ([WindowControls.moveTo]); a double-click toggles maximise; a secondary click,
 * or [windowMenuOpen] (Alt+Space in [BtWindow]), opens the window menu (Restore, Minimise, Maximise, Close). The
 * buttons are not Tab stops, as native caption buttons are not, but carry button semantics with their names
 * ([WindowText]) for assistive technology. [buttonInteractions] forces a button's interaction source (previews).
 */
@Composable
public fun WindowTitleBar(
    title: String,
    controls: WindowControls,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    active: Boolean = true,
    menuBar: (@Composable () -> Unit)? = null,
    windowMenuOpen: Boolean? = null,
    onWindowMenuOpenChange: (Boolean) -> Unit = {},
    buttonInteractions: Map<WindowButton, MutableInteractionSource> = emptyMap(),
) {
    val c = Bt.colors
    val density = LocalDensity.current
    var menuAtInner by remember { mutableStateOf<DpOffset?>(null) }
    var barOrigin by remember { mutableStateOf(Offset.Zero) }
    var barStart by remember { mutableFloatStateOf(0f) } // where the bar begins: at its right in a right-to-left layout
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val barHeight = WindowSpec.BarHeight
    // Controlled: open at the bar's lower start corner, as Alt+Space opens the system menu.
    val menuAt = if (windowMenuOpen == null) menuAtInner else if (windowMenuOpen) menuAtInner ?: with(density) { DpOffset(barStart.toDp(), barOrigin.y.toDp() + barHeight) } else null
    fun openMenu(at: DpOffset?) {
        menuAtInner = at
        onWindowMenuOpenChange(at != null)
    }
    val maximized = controls.isMaximized
    Row(
        modifier
            .fillMaxWidth()
            .height(barHeight)
            .background(c.surface)
            .bottomRule(c.line)
            .onGloballyPositioned {
                barOrigin = it.positionInWindow()
                barStart = barOrigin.x + if (rtl) it.size.width else 0
            }
            .windowDrag(controls) { local -> openMenu(with(density) { DpOffset((barOrigin.x + local.x).toDp(), (barOrigin.y + local.y).toDp()) }) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(icon, contentDescription = null, Modifier.padding(horizontal = BtSpace.space3).size(WindowSpec.IconSize))
        } else {
            Spacer(Modifier.width(BtSpace.space2))
        }
        if (menuBar != null) {
            // The window buttons and a drag area always keep their room: the menus get what is left (a collapsible
            // MenuBar folds into one title when that is too little).
            val buttons = listOf(controls.canMinimize, controls.canMaximize, true).count { it }
            Box(
                Modifier
                    .fillMaxHeight()
                    .layout { m, c ->
                        val reserve = (WindowSpec.CaptionButtonWidth * buttons + WindowSpec.MinDragWidth).roundToPx()
                        val p = m.measure(if (c.hasBoundedWidth) c.copy(maxWidth = (c.maxWidth - reserve).coerceAtLeast(c.minWidth)) else c)
                        layout(p.width, p.height) { p.placeRelative(0, 0) }
                    },
            ) { menuBar() }
        }
        BtText(
            title,
            Modifier.weight(1f).padding(horizontal = BtSpace.space3),
            style = Bt.type.bodySm,
            color = if (active) c.ink else c.inkFaint,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        if (controls.canMinimize) {
            CaptionButton(WindowButton.Minimize, WindowText.MINIMIZE, active, controls::minimize, buttonInteractions[WindowButton.Minimize]) { fg ->
                Glyph(BtGlyphs.MINUS, fontSize = WindowSpec.CaptionGlyphSize, color = fg)
            }
        }
        if (controls.canMaximize) {
            CaptionButton(
                WindowButton.Maximize, if (maximized) WindowText.RESTORE else WindowText.MAXIMIZE, active, controls::toggleMaximize,
                buttonInteractions[WindowButton.Maximize],
            ) { fg -> if (maximized) RestoreGlyph(WindowSpec.CaptionGlyphSize, fg) else Glyph(WindowSpec.SQUARE_GLYPH, fontSize = WindowSpec.CaptionGlyphSize, color = fg) }
        }
        CaptionButton(WindowButton.Close, WindowText.CLOSE, active, controls::close, buttonInteractions[WindowButton.Close]) { fg ->
            Glyph(BtGlyphs.TIMES, fontSize = WindowSpec.CaptionGlyphSize, color = fg)
        }
    }
    val items = listOf(
        MenuItem.Action("restore", WindowText.RESTORE, enabled = maximized && controls.canMaximize, onSelect = controls::toggleMaximize),
        MenuItem.Action("minimize", WindowText.MINIMIZE, enabled = controls.canMinimize, onSelect = controls::minimize),
        MenuItem.Action("maximize", WindowText.MAXIMIZE, enabled = !maximized && controls.canMaximize, onSelect = controls::toggleMaximize),
        MenuItem.Separator,
        MenuItem.Action("close", WindowText.CLOSE, onSelect = controls::close),
    )
    ContextMenu(items, menuAt, onClose = { openMenu(null) }, label = WindowText.MOVE_HINT)
}

/**
 * Moves the window with a primary drag of this element's free area (children such as buttons consume their own
 * presses first), toggles maximise on a double-click (the OS's click count when there is an AWT event, else
 * Compose's double-tap timing) and reports a secondary press at its local position to [onSecondary].
 */
@Composable
private fun Modifier.windowDrag(controls: WindowControls, onSecondary: (Offset) -> Unit): Modifier {
    val current by rememberUpdatedState(controls)
    val secondary by rememberUpdatedState(onSecondary)
    // A secondary press is not a "down" to awaitFirstDown on desktop; watch for it as ContextMenu's region does.
    return pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val e = awaitPointerEvent()
                if (e.type != PointerEventType.Press || !e.buttons.isSecondaryPressed) continue
                val change = e.changes.firstOrNull { !it.isConsumed } ?: continue
                change.consume()
                secondary(change.position)
            }
        }
    }.pointerInput(Unit) {
        var lastUp = Long.MIN_VALUE / 2
        var lastUpAt = Offset.Zero
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = true)
            val first = currentEvent
            if (!first.buttons.isPrimaryPressed) return@awaitEachGesture
            down.consume()
            val clicks = first.awtEventOrNull?.clickCount
            val double = if (clicks != null) {
                clicks >= 2 && clicks % 2 == 0
            } else {
                down.uptimeMillis - lastUp <= viewConfiguration.doubleTapTimeoutMillis && (down.position - lastUpAt).getDistance() <= viewConfiguration.touchSlop
            }
            if (double) {
                lastUp = Long.MIN_VALUE / 2
                if (current.canMaximize) current.toggleMaximize()
                // Swallow the rest of this press.
                while (currentEvent.changes.any { it.pressed }) awaitPointerEvent().changes.forEach { it.consume() }
                return@awaitEachGesture
            }
            val start = screenPoint(first, down.position)
            // Compose sends synthetic moves (no AWT event, the OS pointer's position) when the window moves under
            // the pointer; in a real window only the OS's drag events say where the pointer is.
            val awtDriven = first.awtEventOrNull != null
            var moving = false
            while (true) {
                val e = awaitPointerEvent()
                val change = e.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    lastUp = change.uptimeMillis
                    lastUpAt = change.position
                    break
                }
                if (awtDriven && e.awtEventOrNull == null) continue
                if (!moving && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                    moving = true
                    current.moveStart(start)
                }
                if (moving) {
                    current.moveTo(screenPoint(e, change.position))
                    change.consume()
                }
            }
            if (moving) current.moveEnd()
        }
    }
}

/** The pointer's screen position from the AWT event (logical pixels), or its local position when there is none. */
private fun screenPoint(event: PointerEvent, local: Offset): Offset {
    val awt = event.awtEventOrNull ?: return local
    return Offset(awt.xOnScreen.toFloat(), awt.yOnScreen.toFloat())
}

@Composable
private fun CaptionButton(
    kind: WindowButton,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    interactionSource: MutableInteractionSource?,
    glyph: @Composable (Color) -> Unit,
) {
    val c = Bt.colors
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    val close = kind == WindowButton.Close
    val bg = when {
        close && pressed -> c.faultSoft
        close && hovered -> c.fault
        pressed -> c.lineStrong
        hovered -> c.line
        else -> Color.Transparent
    }
    val fg = when {
        close && pressed -> c.fault
        close && hovered -> c.onFault
        pressed || hovered || active -> c.ink
        else -> c.inkFaint
    }
    val bgAnimated by animateBtColor(bg, label = "captionBg")
    Box(
        Modifier
            .fillMaxHeight()
            .width(WindowSpec.CaptionButtonWidth)
            .background(bgAnimated)
            .focusProperties { canFocus = false } // caption buttons are not Tab stops
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { glyph(fg) }
}

/** Restore: two □ glyphs, the back one up and to the right, with the part behind the front square cut away. */
@Composable
private fun RestoreGlyph(size: TextUnit, color: Color) {
    val em = with(LocalDensity.current) { size.toPx() }
    val shift = em * WindowSpec.RESTORE_SHIFT_EM
    Box {
        Glyph(
            WindowSpec.SQUARE_GLYPH,
            Modifier
                .absoluteOffset { IntOffset(shift.roundToInt(), -shift.roundToInt()) } // the same icon in either layout direction
                .drawWithContent {
                    // The front square's ink, in this (shifted) glyph's coordinates.
                    val s = shift.roundToInt().toFloat()
                    clipRect(
                        left = -s,
                        top = em * WindowSpec.SQUARE_INK_TOP_EM + s,
                        right = em * WindowSpec.SQUARE_INK_WIDTH_EM - s,
                        bottom = em * WindowSpec.SQUARE_INK_BOTTOM_EM + s,
                        clipOp = ClipOp.Difference,
                    ) { this@drawWithContent.drawContent() }
                },
            fontSize = size,
            color = color,
        )
        Glyph(WindowSpec.SQUARE_GLYPH, fontSize = size, color = color)
    }
}

/** A `stroke-hairline` rule in [color] along the bottom edge, inside the element. */
internal fun Modifier.bottomRule(color: Color): Modifier = drawBehind {
    val w = BtStroke.strokeHairline.toPx()
    drawRect(color, topLeft = Offset(0f, size.height - w), size = androidx.compose.ui.geometry.Size(size.width, w))
}
