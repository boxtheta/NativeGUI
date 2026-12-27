package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.animateBtColor
import org.boxtheta.ui.theme.btFocusRingVisible
import java.awt.Cursor
import kotlin.math.max
import kotlin.math.roundToInt

/** SplitPane orientations (`index.d.ts` SplitPaneProps.orientation): panes left and right, or top and bottom. */
public enum class SplitPaneOrientation { Horizontal, Vertical }

/** SplitPane values bundle.css and bundle.js set without a token, and its words for assistive technology. */
internal object SplitPaneSpec {
    /** bundle.js defaults: `defaultSize` 280, `min` 120, `max` 640. */
    val DefaultSize = 280.dp
    val Min = 120.dp
    val Max = 640.dp
    /** `.bt-split-handle::before { left: -4px; right: -4px }`: the grab area around the 1 px line. */
    val GrabOutset = 4.dp
    /** bundle.js `onKey`: 16 px a step, 64 px with Shift. */
    val Step = 16.dp
    val ShiftStep = 64.dp
    /** `.bt-split-handle:focus-visible { box-shadow: 0 0 0 1px var(--signal) }`. */
    val FocusSpread = 1.dp

    /** bundle.js: `aria-label={label || 'Resize panes'}`. */
    val DEFAULT_LABEL: String get() = Texts.controls.splitPane.label
}

/** [v] within [min]..[max] in whole px, as bundle.js `clamp` (`Math.max(min, Math.min(max, n))`: min wins if they cross). */
internal fun splitClamp(v: Dp, min: Dp, max: Dp): Dp = v.value.coerceAtMost(max.value).coerceAtLeast(min.value).roundToInt().dp

/**
 * Two panes side by side ([orientation] `Horizontal`) or one above the other (`Vertical`) with a divider the reader
 * can move (`.bt-split`). [first] is the fixed pane, [size] wide (or tall); [second] takes the rest. Controlled with
 * [size] and [onSizeChange]; uncontrolled from [defaultSize] when [size] is null. Sizes are whole px within
 * [min]..[max].
 *
 * The divider is a `line` hairline with an 8 px grab area, `ink` on hover and `signal` with keyboard focus. Drag
 * it, or focus it and press the arrow keys along the split (16 px a step, 64 px with Shift), Home and End for the
 * limits; a double-click returns to [defaultSize]. A press focuses it. It is a separator named [label] with the
 * size as its range value (settable by assistive technology).
 *
 * The component fills its parent's bounded width and height (give the parent a height); each pane clips its
 * content, which scrolls itself (TreeView, DataTable) or can be given a scroll modifier.
 */
@Composable
public fun SplitPane(
    modifier: Modifier = Modifier,
    orientation: SplitPaneOrientation = SplitPaneOrientation.Horizontal,
    size: Dp? = null,
    defaultSize: Dp = SplitPaneSpec.DefaultSize,
    onSizeChange: (Dp) -> Unit = {},
    min: Dp = SplitPaneSpec.Min,
    max: Dp = SplitPaneSpec.Max,
    label: String = SplitPaneSpec.DEFAULT_LABEL,
    interactionSource: MutableInteractionSource? = null,
    first: @Composable () -> Unit,
    second: @Composable () -> Unit,
) {
    val vertical = orientation == SplitPaneOrientation.Vertical
    var inner by remember { mutableStateOf(defaultSize) }
    val current = size ?: inner
    val latest by rememberUpdatedState(current)
    val emit by rememberUpdatedState<(Dp) -> Unit>({ next ->
        val v = splitClamp(next, min, max)
        if (v != latest) {
            if (size == null) inner = v
            onSizeChange(v)
        }
    })
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hairline = BtStroke.strokeHairline
    val grab = SplitPaneSpec.GrabOutset

    Layout(
        content = {
            Box(Modifier.layoutId(SplitSlot.First).btProbe("bt-split-pane").clipToBounds()) { first() }
            SplitHandle(
                vertical = vertical,
                current = current,
                min = min,
                max = max,
                label = label,
                source = source,
                onChange = { emit(it) },
                onDoubleClick = { emit(defaultSize) }, // `onDoubleClick: setSize(clamp(def))`
                modifier = Modifier.layoutId(SplitSlot.Handle),
            )
            Box(Modifier.layoutId(SplitSlot.Second).btProbe("bt-split-pane").clipToBounds()) { second() }
        },
        modifier = modifier.btProbe("bt-split"),
    ) { measurables, constraints ->
        val firstM = measurables.first { it.layoutId == SplitSlot.First }
        val handleM = measurables.first { it.layoutId == SplitSlot.Handle }
        val secondM = measurables.first { it.layoutId == SplitSlot.Second }
        val line = hairline.roundToPx()
        val outset = grab.roundToPx()
        val fixed = current.roundToPx().coerceAtLeast(0)
        // Along the split: the first pane is `size` (flex: none), the line 1 px, the second pane the rest (flex: 1,
        // min-size 0). Across it the panes stretch to the component, which fills the parent's bounded size.
        val alongMax = if (vertical) constraints.maxHeight else constraints.maxWidth
        val acrossMax = if (vertical) constraints.maxWidth else constraints.maxHeight
        val acrossBounded = if (vertical) constraints.hasBoundedWidth else constraints.hasBoundedHeight
        val alongBounded = if (vertical) constraints.hasBoundedHeight else constraints.hasBoundedWidth
        fun cons(along: Int?, across: Int?): Constraints {
            val a0 = along ?: 0
            val a1 = along ?: Constraints.Infinity
            val c0 = across ?: 0
            val c1 = across ?: Constraints.Infinity
            return if (vertical) Constraints(c0, c1, a0, a1) else Constraints(a0, a1, c0, c1)
        }
        val acrossFixed = if (acrossBounded) acrossMax else null
        val firstP = firstM.measure(cons(fixed, acrossFixed))
        val secondAlong = if (alongBounded) max(0, alongMax - fixed - line) else null
        val secondP = secondM.measure(cons(secondAlong, acrossFixed))
        val across = acrossFixed ?: max(if (vertical) firstP.width else firstP.height, if (vertical) secondP.width else secondP.height)
        val along = if (alongBounded) alongMax else fixed + line + (if (vertical) secondP.height else secondP.width)
        val handleP = handleM.measure(cons(line + 2 * outset, across))
        val w = if (vertical) across else along
        val h = if (vertical) along else across
        layout(w.coerceIn(constraints.minWidth, constraints.maxWidth), h.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            if (vertical) {
                firstP.placeRelative(0, 0)
                secondP.placeRelative(0, fixed + line)
                handleP.placeRelative(0, fixed - outset, zIndex = 1f)
            } else {
                firstP.placeRelative(0, 0)
                secondP.placeRelative(fixed + line, 0)
                handleP.placeRelative(fixed - outset, 0, zIndex = 1f)
            }
        }
    }
}

private enum class SplitSlot { First, Handle, Second }

/**
 * The divider of a [SplitPane], also between the children of a [DockLayout] split: the 8 px grab area (give it
 * `stroke-hairline + 2 × GrabOutset` across) around a `line` hairline, `ink` on hover and `signal` with keyboard
 * focus, the resize cursor, a separator named [label] with [current] as its range value within [min]..[max].
 * The arrow keys along the split ask for [current] ± 16 px (64 with Shift; reversed in a right-to-left row),
 * Home and End for [min] and [max], a drag for the start size plus the travel, a double-click calls [onDoubleClick];
 * [onChange] gets the asked size unclamped. A press focuses it.
 */
@Composable
internal fun SplitHandle(
    vertical: Boolean,
    current: Dp,
    min: Dp,
    max: Dp,
    label: String,
    source: MutableInteractionSource,
    onChange: (Dp) -> Unit,
    onDoubleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = Bt.colors
    val latest by rememberUpdatedState(current)
    val change by rememberUpdatedState(onChange)
    val double by rememberUpdatedState(onDoubleClick)
    val hovered by source.collectIsHoveredAsState()
    val focused by source.collectIsFocusedAsState()
    val ring = btFocusRingVisible(focused)
    // `.bt-split-handle { transition: background-color 80ms linear }`: line, ink on hover, signal with focus (focus wins).
    val lineColor by animateBtColor(
        when {
            ring -> c.signal
            hovered -> c.ink
            else -> c.line
        },
        label = "splitHandle",
    )
    val signal = c.signal
    val focus = remember { FocusRequester() }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    // In a right-to-left row the first pane is on the right: the divider follows the pointer and the arrow keys.
    val sign = if (!vertical && rtl) -1f else 1f
    val hairline = BtStroke.strokeHairline
    val grab = SplitPaneSpec.GrabOutset
    Box(
        modifier
            .pointerHoverIcon(PointerIcon(Cursor(if (vertical) Cursor.N_RESIZE_CURSOR else Cursor.E_RESIZE_CURSOR)))
            .drawBehind {
                // `box-shadow: 0 0 0 1px var(--signal)` around the line while it shows keyboard focus.
                if (!ring) return@drawBehind
                val g = grab.toPx()
                val s = SplitPaneSpec.FocusSpread.toPx()
                val w = hairline.toPx()
                if (vertical) drawRect(signal, Offset(0f, g - s), Size(this.size.width, w + 2 * s))
                else drawRect(signal, Offset(g - s, 0f), Size(w + 2 * s, this.size.height))
            }
            .semantics {
                contentDescription = label
                // aria-orientation: a side-by-side split has a vertical divider.
                separator(if (vertical) DividerOrientation.Horizontal else DividerOrientation.Vertical)
                progressBarRangeInfo = ProgressBarRangeInfo(current.value, min.value..max(min.value, max.value))
                setProgress { target -> change(target.dp); true }
            }
            .focusRequester(focus)
            .onKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return@onKeyEvent false
                val step = if (e.isShiftPressed) SplitPaneSpec.ShiftStep else SplitPaneSpec.Step
                val next = when (e.key) {
                    (if (vertical) Key.DirectionUp else Key.DirectionLeft) -> latest - step * sign
                    (if (vertical) Key.DirectionDown else Key.DirectionRight) -> latest + step * sign
                    Key.MoveHome -> min
                    Key.MoveEnd -> max
                    else -> return@onKeyEvent false
                }
                change(next)
                true
            }
            .focusable(interactionSource = source)
            .hoverable(source)
            .pointerInput(vertical, sign) {
                var lastUp = Long.MIN_VALUE / 2
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture // bundle.js: `if (e.button) return`
                    down.consume()
                    runCatching { focus.requestFocus() }
                    val second = down.uptimeMillis - lastUp <= viewConfiguration.doubleTapTimeoutMillis
                    val start = latest
                    var travel = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (ch.changedToUp() || !ch.pressed) {
                            ch.consume()
                            if (second) {
                                double()
                                lastUp = Long.MIN_VALUE / 2
                            } else {
                                lastUp = ch.uptimeMillis
                            }
                            break
                        }
                        val d = ch.positionChange()
                        if (d != Offset.Zero) {
                            travel += (if (vertical) d.y else d.x) * sign
                            change(start + (travel / density).dp)
                            ch.consume()
                        }
                    }
                }
            },
    ) {
        Box(
            Modifier
                .align(Alignment.Center)
                .btProbe("bt-split-handle")
                .then(if (vertical) Modifier.fillMaxWidth().height(hairline) else Modifier.fillMaxHeight().width(hairline))
                .background(lineColor),
        )
    }
}
