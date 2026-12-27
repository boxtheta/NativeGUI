package org.boxtheta.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.scrollBy
import androidx.compose.ui.semantics.scrollByOffset
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.btFocusRing

/** The axes a [ScrollArea] scrolls along. */
public enum class ScrollAxes { Vertical, Horizontal, Both }

/** ScrollArea values with no token. */
internal object ScrollAreaSpec {
    /** Chrome scrolls a focused scroller by 40 px per arrow key press (as CodeBlock). */
    val ArrowStep = 40.dp
    /** Chrome pages a scroller by 87.5 % of its visible size (`kMinFractionToStepWhenPaging`). */
    const val PAGE_FRACTION = 0.875f
}

private const val CONTENT = "content"
private const val BAR_V = "barV"
private const val BAR_H = "barH"
private const val RING = "ring"

/** Focus bookkeeping of one ScrollArea, written by its focus callback (no recomposition needed). */
private class ScrollAreaFocus {
    /** The area or something inside it had focus after the last change. */
    var had = false
    /** The area itself had focus after the last change. */
    var self = false
    /** The area is handing its focus on to its content: for now the focus may go inwards but not out. */
    var handingOn = false
        private set

    /** Something in the content has the focus. */
    val inside: Boolean get() = had && !self

    fun handOn(move: () -> Unit) {
        handingOn = true
        try { move() } finally { handingOn = false }
    }
}

/**
 * A region that scrolls its [content] along [axes] (vertically by default) and shows the library's [Scrollbar]
 * for each axis on which the content overflows. A bar is there only while its axis overflows: when the content
 * fits, the area is exactly the content, with no bar, gutter or other trace. Give the area a bounded size on each
 * scrolling axis (`Modifier.height(…)`, `heightIn(max = …)`, a weight), as for `verticalScroll`; it takes the
 * content's size up to that bound. The content is placed as in a Box (put a Column or Row inside for several
 * children). Scroll positions live in [verticalState] and [horizontalState]: hoist them to read or set the position
 * (`state.animateScrollTo(…)`); the one for an axis the area does not scroll is ignored.
 *
 * **Bars.** As in DataTable and the editors, a bar overlays the content's end edge (bottom edge for the horizontal
 * bar), on the content, as macOS and the Terminal's xterm.js bar do, so a bar appearing never moves the content.
 * Keep [ScrollbarSpec.Thickness] (8 dp) of padding at that edge if the content has text or controls there, or set
 * [gutter]: the bar then sits in a strip of its own beside the content, reserved only while the bar shows. With
 * both bars they stop short of each other, leaving the corner empty. Thumb drag, paging by a press on the bar and
 * the hover look are [Scrollbar]'s. The mouse wheel and trackpad scroll the content as `verticalScroll` and
 * `horizontalScroll` do (Shift + wheel scrolls sideways), over the bars too.
 *
 * **Keyboard.** The area never takes a Tab stop from its content: when Tab reaches an area whose content holds
 * something focusable, focus goes straight on to the first of it in Tab order (wherever it is laid out, and scrolled
 * into view if need be), Shift+Tab from the control after the area goes to the last, and Shift+Tab from the first
 * leaves the area, and any area this one is in. A request for the focus of an area that can scroll is as an arrival by
 * Tab; one whose content fits is nothing to focus, and Compose picks a control in it by its place. When the content
 * holds nothing focusable, the area is a Tab stop of its own while it can scroll (as Chrome makes such a scroller
 * focusable, and as CodeBlock does), with an inset focus ring (`focus`, 2 px, as the design system draws rings
 * inside scrolling regions), and then: ↑ / ↓ and ← / → scroll by 40 dp; Page Up / Page Down, and Space / Shift+Space,
 * by 87.5 % of the visible height; Home / End go to the start and the end. (With only the horizontal axis, the
 * page and Home / End keys work sideways.) A key at the end it would move towards is left to the parent. A click
 * does not focus the area.
 *
 * **Semantics.** The scrolling node carries Compose's scroll semantics (axis ranges and the scroll-by action), so
 * assistive technology and tests can read and drive it, and [label] as its content description: name the area
 * when it is a Tab stop of its own, for example "Acknowledgements".
 */
@Composable
public fun ScrollArea(
    modifier: Modifier = Modifier,
    axes: ScrollAxes = ScrollAxes.Vertical,
    verticalState: ScrollState = rememberScrollState(),
    horizontalState: ScrollState = rememberScrollState(),
    gutter: Boolean = false,
    label: String? = null,
    content: @Composable () -> Unit,
) {
    val vertical = axes != ScrollAxes.Horizontal
    val horizontal = axes != ScrollAxes.Vertical
    val showV = vertical && verticalState.maxValue > 0
    val showH = horizontal && horizontalState.maxValue > 0
    val canScroll = showV || showH
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val focus = remember { ScrollAreaFocus() }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    /** Scrolls [state] by [delta] px if it can move that way; false (the key goes on to the parent) if not. */
    fun scroll(state: ScrollState, delta: Float): Boolean {
        if (delta == 0f || (delta < 0 && state.value <= 0) || (delta > 0 && state.value >= state.maxValue)) return false
        scope.launch { state.scrollBy(delta) }
        return true
    }

    fun onKey(e: KeyEvent): Boolean {
        if (!focus.self || e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false
        val arrow = with(density) { ScrollAreaSpec.ArrowStep.toPx() }
        // The page and Home/End keys move the vertical axis, or the horizontal one in a sideways-only area.
        val main = if (vertical) verticalState else horizontalState
        val page = (if (vertical) verticalState.viewportSize else horizontalState.viewportSize) * ScrollAreaSpec.PAGE_FRACTION
        val sideways = if (rtl) -1f else 1f // in a right-to-left layout the start is on the right
        return when (e.key) {
            Key.DirectionUp -> vertical && scroll(verticalState, -arrow)
            Key.DirectionDown -> vertical && scroll(verticalState, arrow)
            Key.DirectionLeft -> horizontal && scroll(horizontalState, -arrow * sideways)
            Key.DirectionRight -> horizontal && scroll(horizontalState, arrow * sideways)
            Key.PageUp -> scroll(main, -page)
            Key.PageDown -> scroll(main, page)
            Key.Spacebar -> scroll(main, if (e.isShiftPressed) -page else page)
            Key.MoveHome -> main.value > 0 && scroll(main, -main.value.toFloat())
            Key.MoveEnd -> main.value < main.maxValue && scroll(main, (main.maxValue - main.value).toFloat())
            else -> false
        }
    }

    Layout(
        content = {
            Box(
                Modifier
                    .layoutId(CONTENT)
                    .btProbe("bt-scroll-area")
                    .semantics {
                        if (label != null) contentDescription = label
                        if (vertical && horizontal) {
                            // Both scroll modifiers set a scroll-by action and only one survives, taking one axis:
                            // one action for both axes instead (it wins, being the outer one).
                            scrollBy { x, y ->
                                scope.launch { horizontalState.scrollBy(x); verticalState.scrollBy(y) }
                                true
                            }
                            scrollByOffset { o -> Offset(horizontalState.scrollBy(o.x), verticalState.scrollBy(o.y)) }
                        }
                    }
                    .onKeyEvent(::onKey)
                    .onFocusChanged { s ->
                        val arrived = s.isFocused && !focus.had
                        focus.had = s.hasFocus
                        focus.self = s.isFocused
                        // Arrived from outside (Tab, or requestFocus): hand focus on to the content's first focusable
                        // element, if it has one; with none, the area keeps focus and scrolls by the keyboard. After
                        // the focus move in progress has finished, which would undo a move made from inside it. Next
                        // goes by the order of the content, as Tab does; Enter would go by where things are, and
                        // pass over controls.
                        if (arrived) {
                            var inTheMove = true
                            scope.launch {
                                // A window runs this once the move is over. Where coroutines run at once (Compose's older
                                // test host, a scene without a window) the move is still in progress: a frame later then.
                                if (inTheMove) withFrameNanos { }
                                if (focus.self) focus.handOn { focusManager.moveFocus(FocusDirection.Next) }
                            }
                            inTheMove = false
                        }
                    }
                    // A focus parent comes just before its children, so a move back from the content's first control
                    // would land here and be handed on to that control again. While the focus is in the content the
                    // area is therefore none that can have it, whoever makes the move (Shift+Tab, or a control that
                    // takes the key and moves the focus itself, as Textarea does); so with every area around it.
                    .focusProperties { if (focus.inside) canFocus = false }
                    .focusable(enabled = canScroll, interactionSource = source)
                    .then(if (vertical) Modifier.verticalScroll(verticalState) else Modifier)
                    .then(if (horizontal) Modifier.horizontalScroll(horizontalState) else Modifier),
            ) { content() }
            if (showV) Scrollbar(verticalState, Orientation.Vertical, Modifier.layoutId(BAR_V))
            if (showH) Scrollbar(horizontalState, Orientation.Horizontal, Modifier.layoutId(BAR_H))
            // Drawn last, over the content and the bars.
            if (focused && canScroll) Spacer(Modifier.layoutId(RING).btFocusRing(true, BtRadius.radius0, inset = true))
        },
        // With nothing to focus in the content, handing on (above) would go to what follows the area. A group around the
        // area says no to that; the area itself is not asked when it has the focus. The group is outside of the caller's
        // modifier, whose focus modifiers are for the area. Of two that say whether it can have the focus the outer one
        // counts, so what the area says of that is said here too, for a caller that says it can.
        modifier = Modifier
            .focusProperties { onExit = { if (focus.handingOn) cancelFocusChange() } }
            .focusGroup()
            .focusProperties { if (focus.inside || focus.handingOn) canFocus = false }
            .then(modifier),
    ) { measurables, constraints ->
        val bar = ScrollbarSpec.Thickness.roundToPx()
        val gutterV = if (gutter && showV) bar else 0
        val gutterH = if (gutter && showH) bar else 0
        fun Int.less(g: Int) = if (this == Constraints.Infinity) this else (this - g).coerceAtLeast(0)
        val content = measurables.first { it.layoutId == CONTENT }.measure(
            Constraints(
                minWidth = constraints.minWidth.less(gutterV),
                maxWidth = constraints.maxWidth.less(gutterV),
                minHeight = constraints.minHeight.less(gutterH),
                maxHeight = constraints.maxHeight.less(gutterH),
            ),
        )
        val w = content.width + gutterV
        val h = content.height + gutterH
        val barV = measurables.firstOrNull { it.layoutId == BAR_V }
            ?.measure(Constraints.fixed(bar, (h - if (showH) bar else 0).coerceAtLeast(0)))
        val barH = measurables.firstOrNull { it.layoutId == BAR_H }
            ?.measure(Constraints.fixed((w - if (showV) bar else 0).coerceAtLeast(0), bar))
        val ring = measurables.firstOrNull { it.layoutId == RING }?.measure(Constraints.fixed(w, h))
        layout(w, h) {
            // placeRelative: in a right-to-left layout the vertical bar (and its gutter) is on the left.
            content.placeRelative(0, 0)
            barV?.placeRelative(w - bar, 0)
            barH?.placeRelative(0, h - bar)
            ring?.placeRelative(0, 0)
        }
    }
}
