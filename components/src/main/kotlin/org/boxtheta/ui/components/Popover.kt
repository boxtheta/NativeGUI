package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.PopupPositionProvider
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.components.primitives.OverlayDismissReason
import org.boxtheta.ui.components.primitives.PositionedOverlay
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle

/** The side of its trigger a [Popover] opens on (`index.d.ts` `side`). It does not flip. */
public enum class PopoverSide { Bottom, Top }

/** What the `trigger` slot of a [Popover] can use: whether the panel is [open], and [toggle] for the trigger's click. */
@Stable
public interface PopoverTriggerScope {
    /** Whether the panel is open. */
    public val open: Boolean

    /** Opens the panel if it is closed, closes it if it is open: call it from the trigger's click. */
    public fun toggle()
}

/** Popover geometry without a token (bundle.css `.bt-popover-panel`). */
private object PopoverSpec {
    /** `min-width: 200px` (content box: `padding: space-4` comes on top). */
    val PanelMinContentWidth = 200.dp

    /** `max-width: min(360px, calc(100vw - 32px))` (content box). */
    val PanelMaxContentWidth = 360.dp

    /** `font-size: 14px; line-height: 22px` (body-sm, with its line height set explicitly). */
    val PanelLineHeight = 22.sp

    /** Frames the panel tries to place initial focus in (a popup's focus owner may attach a frame late). */
    const val FOCUS_ATTEMPTS = 4
}

/**
 * Places the panel on [side] of the anchor, [gapPx] away, aligned to its [align] edge, without flipping
 * (README: "It opens on the given side and does not flip"); it is only kept inside the window.
 */
private class PopoverPositionProvider(
    private val side: PopoverSide,
    private val align: OverlayAlign,
    private val gapPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val startEdge = (align == OverlayAlign.Start) == (layoutDirection == LayoutDirection.Ltr)
        val x = if (startEdge) anchorBounds.left else anchorBounds.right - popupContentSize.width
        val y = when (side) {
            PopoverSide.Bottom -> anchorBounds.bottom + gapPx
            PopoverSide.Top -> anchorBounds.top - gapPx - popupContentSize.height
        }
        return IntOffset(
            x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}

/**
 * A small non-modal panel anchored to the control that opens it, for detail or a few settings that do not
 * deserve a dialog.
 *
 * [trigger] is the one control that opens it, usually a [Button]; call [PopoverTriggerScope.toggle] from its
 * click. [content] is the panel, named [label] for assistive technology (its pane title). The panel opens on
 * [side] of the trigger, 4 px away, aligned to its [align] edge, and does not flip; it is `surface-raised`
 * with `shadow-overlay` and `radius-md`, `space-4` padding, as wide as its content between 200 and 360 px of
 * content width, in body-sm text on a 22 px line.
 *
 * Controlled with [open] and [onOpenChange]; uncontrolled from [defaultOpen] when [open] is null. When it
 * opens, focus moves to the first focusable element in the panel (if there is none, the panel takes the keys
 * without a focused element). Esc closes it and returns focus to the trigger; a click outside closes it
 * (a click on the trigger toggles it). Tab past the last element closes it and moves on from the trigger;
 * Shift+Tab before the first closes it and returns focus to the trigger (the web panel follows its trigger
 * in the page's Tab order; a Compose popup has its own, so leaving it closes the panel).
 */
@Composable
public fun Popover(
    label: String,
    trigger: @Composable PopoverTriggerScope.() -> Unit,
    modifier: Modifier = Modifier,
    open: Boolean? = null,
    defaultOpen: Boolean = false,
    onOpenChange: (Boolean) -> Unit = {},
    side: PopoverSide = PopoverSide.Bottom,
    align: OverlayAlign = OverlayAlign.Start,
    content: @Composable () -> Unit,
) {
    var inner by remember { mutableStateOf(defaultOpen) }
    val isOpen = open ?: inner
    val currentOnOpenChange by rememberUpdatedState(onOpenChange)
    val triggerFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    // Whether the pointer is over the trigger, updated as pointer events arrive: a press on the trigger is
    // "outside" the panel, and the trigger's own click then toggles it.
    val pointerOverTrigger = remember { BooleanArray(1) }
    var moveOn by remember { mutableStateOf(false) }

    fun setOpen(next: Boolean) {
        if (next == isOpen) return
        if (open == null) inner = next
        currentOnOpenChange(next)
    }

    val scope = remember { MutablePopoverTriggerScope() }
    scope.open = isOpen
    scope.onToggle = { setOpen(!isOpen) }

    Box(
        modifier
            .btProbe("bt-popover")
            .focusRequester(triggerFocus) // reaches the trigger's own focus target
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent(PointerEventPass.Initial)
                        when (e.type) {
                            PointerEventType.Enter -> pointerOverTrigger[0] = true
                            PointerEventType.Exit -> pointerOverTrigger[0] = false
                        }
                    }
                }
            }
            .semantics { if (isOpen) collapse { setOpen(false); true } else expand { setOpen(true); true } },
    ) {
        scope.trigger()
        val gapPx = with(LocalDensity.current) { BtSpace.space1.roundToPx() } // top/bottom: calc(100% + 4px)
        val provider = remember(side, align, gapPx) { PopoverPositionProvider(side, align, gapPx) }
        PositionedOverlay(
            open = isOpen,
            positionProvider = provider,
            onDismissRequest = { reason ->
                if (reason != OverlayDismissReason.OutsideClick || !pointerOverTrigger[0]) setOpen(false)
            },
            focusable = true,
            returnFocus = triggerFocus,
        ) {
            PopoverPanel(
                label = label,
                onLeave = { backward ->
                    moveOn = !backward
                    setOpen(false)
                },
                content = content,
            )
        }
    }
    LaunchedEffect(isOpen) {
        // After the overlay has returned focus to the trigger: Tab past the panel moves on from there.
        if (!isOpen && moveOn) {
            moveOn = false
            runCatching { triggerFocus.requestFocus() }
            focusManager.moveFocus(FocusDirection.Next)
        }
    }
}

private class MutablePopoverTriggerScope : PopoverTriggerScope {
    override var open: Boolean by mutableStateOf(false)
    var onToggle: () -> Unit = {}
    override fun toggle() = onToggle()
}

/**
 * The panel: initial focus on its first focusable element, and an empty focusable sentinel after the content
 * that closes the panel when Tab (or Shift+Tab wrapping round) reaches it; [onLeave] gets true for Shift+Tab.
 */
@Composable
private fun PopoverPanel(label: String, onLeave: (backward: Boolean) -> Unit, content: @Composable () -> Unit) {
    val focusManager = LocalFocusManager.current
    // The sentinel only takes focus once initial focus is placed, so an empty panel does not close at once.
    var sentinelReady by remember { mutableStateOf(false) }
    var lastTabBackward by remember { mutableStateOf(false) }
    val leave by rememberUpdatedState(onLeave)
    LaunchedEffect(Unit) {
        repeat(PopoverSpec.FOCUS_ATTEMPTS) {
            if (focusManager.moveFocus(FocusDirection.Next)) {
                sentinelReady = true
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
        sentinelReady = true
    }
    val minWidth = PopoverSpec.PanelMinContentWidth + BtSpace.space4 * 2
    val maxWidth = PopoverSpec.PanelMaxContentWidth + BtSpace.space4 * 2
    Layout(
        content = {
            Column(
                Modifier
                    .btProbe("bt-popover-panel")
                    .semantics { paneTitle = label }
                    .onPreviewKeyEvent { e ->
                        if (e.type == KeyEventType.KeyDown && e.key == Key.Tab) lastTabBackward = e.isShiftPressed
                        false
                    }
                    .btOverlayEnter()
                    .btOverlaySurface()
                    .padding(BtSpace.space4),
            ) {
                CompositionLocalProvider(
                    LocalBtTextStyle provides Bt.type.bodySm.merge(TextStyle(lineHeight = PopoverSpec.PanelLineHeight)),
                    LocalBtContentColor provides Bt.colors.ink,
                ) {
                    content()
                }
                Box(
                    Modifier
                        .size(0.dp)
                        .clearAndSetSemantics { }
                        .focusProperties { canFocus = sentinelReady }
                        .onFocusChanged { if (it.isFocused) leave(lastTabBackward) }
                        .focusable(),
                )
            }
        },
    ) { measurables, constraints ->
        // width: max-content between min-width and max-width. Content that cannot report an intrinsic width
        // (lazy lists, layouts that measure with fixed constraints) gets the minimum width.
        val panel = measurables.single()
        val lo = minWidth.roundToPx()
        val hi = maxWidth.roundToPx().coerceAtLeast(lo)
        val wanted = runCatching { panel.maxIntrinsicWidth(Constraints.Infinity) }.getOrDefault(lo)
        val w = wanted.coerceIn(lo, hi).coerceIn(constraints.minWidth, constraints.maxWidth)
        val p = panel.measure(constraints.copy(minWidth = w, maxWidth = w))
        layout(p.width, p.height) { p.place(0, 0) }
    }
}
