package org.boxtheta.ui.components.primitives

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtZ
import org.boxtheta.ui.theme.LocalBtModalDepth
import org.boxtheta.ui.theme.btFocusVisibilityTracker
import org.boxtheta.ui.theme.btMoveTween
import org.boxtheta.ui.theme.btModalRegistry
import org.boxtheta.ui.theme.btOverlayShadow

/** Stacking level of a floating layer, from the `z-*` tokens. */
public enum class OverlayLevel(public val z: Float) {
    Dropdown(BtZ.zDropdown),
    Modal(BtZ.zModal),
    Toast(BtZ.zToast),
    Tooltip(BtZ.zTooltip),
}

/** Side of the anchor an anchored overlay opens on (it flips when there is no room). */
public enum class OverlayPlacement { Below, Above }

/** Which edge of the anchor an anchored overlay lines up with (start/end follow the layout direction). */
public enum class OverlayAlign { Start, End }

/** Why an overlay asks to close. */
public enum class OverlayDismissReason { Escape, OutsideClick }

/**
 * The open floating layers of a window, in opening order. Compose paints popups in the order they were
 * created, so when a layer opens below the level of non-focusable layers already open (a Dropdown under a
 * Toast or Tooltip), those are re-created to stay on top, as the `z-*` tokens require. Focusable layers keep
 * their focus and are not re-created.
 */
@Stable
public class OverlayStack {
    /** One open layer. */
    public class Layer internal constructor(public val level: OverlayLevel, internal val focusable: Boolean) {
        internal var generation: Int by mutableIntStateOf(0)
    }

    private val layers = mutableStateListOf<Layer>()

    /** The open layers, oldest first. */
    public val openLayers: List<Layer> get() = layers.toList()

    /** Times [layer] has been re-created to restore the z order. */
    public fun generationOf(layer: Layer): Int = layer.generation

    internal fun register(layer: Layer) {
        layers.filter { it.level.z > layer.level.z && !it.focusable }.forEach { it.generation++ }
        layers += layer
    }

    internal fun unregister(layer: Layer) {
        layers.remove(layer)
    }

    /** Creates and registers a layer (for tests and custom hosts); [unregisterLayer] removes it. */
    public fun registerLayer(level: OverlayLevel, focusable: Boolean): Layer = Layer(level, focusable).also { register(it) }

    /** Removes a layer added with [registerLayer]. */
    public fun unregisterLayer(layer: Layer): Unit = unregister(layer)
}

/** The overlay stack of the current window. */
public val LocalOverlayStack: ProvidableCompositionLocal<OverlayStack> = staticCompositionLocalOf { OverlayStack() }

/** Positions an overlay next to its anchor: [placement] side first, flipped when it does not fit, kept inside the window. */
public class AnchoredPositionProvider(
    private val placement: OverlayPlacement,
    private val align: OverlayAlign,
    private val gapPx: Int,
) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val startEdge = (align == OverlayAlign.Start) == (layoutDirection == LayoutDirection.Ltr)
        var x = if (startEdge) anchorBounds.left else anchorBounds.right - w
        val below = anchorBounds.bottom + gapPx
        val above = anchorBounds.top - gapPx - h
        val fitsBelow = below + h <= windowSize.height
        val fitsAbove = above >= 0
        var y = when (placement) {
            OverlayPlacement.Below -> if (fitsBelow || !fitsAbove) below else above
            OverlayPlacement.Above -> if (fitsAbove || !fitsBelow) above else below
        }
        x = x.coerceIn(0, (windowSize.width - w).coerceAtLeast(0))
        y = y.coerceIn(0, (windowSize.height - h).coerceAtLeast(0))
        return IntOffset(x, y)
    }
}

/** Positions an overlay at a fixed window position (e.g. a context menu at the pointer), kept inside the window. */
public class FixedPositionProvider(private val position: IntOffset) : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
        IntOffset(
            position.x.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
            position.y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
}

private object FullWindowPositionProvider : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

private class FocusReturn {
    var wasOpen = false
    var suppress = false
}

/**
 * Returns focus to [returnFocus] when [open] turns false, unless the overlay closed because of a click outside
 * it (the click moves focus itself). Returns the dismiss callback to hand to the popup.
 */
@Composable
private fun rememberFocusReturn(
    open: Boolean,
    returnFocus: FocusRequester?,
    returnOnOutsideClick: Boolean,
    onDismissRequest: (OverlayDismissReason) -> Unit,
): (OverlayDismissReason) -> Unit {
    val state = remember { FocusReturn() }
    val currentReturn by rememberUpdatedState(returnFocus)
    LaunchedEffect(open) {
        if (open) {
            state.suppress = false
        } else if (state.wasOpen && !state.suppress) {
            currentReturn?.let { runCatching { it.requestFocus() } }
        }
        state.wasOpen = open
    }
    val dismiss by rememberUpdatedState(onDismissRequest)
    return remember {
        { reason: OverlayDismissReason ->
            if (reason == OverlayDismissReason.OutsideClick && !returnOnOutsideClick) state.suppress = true
            dismiss(reason)
        }
    }
}

/** Frames [ModalOverlay] tries to place its initial focus in. */
private const val MODAL_FOCUS_ATTEMPTS = 4

@Composable
private fun OverlayPopup(
    level: OverlayLevel,
    focusable: Boolean,
    positionProvider: PopupPositionProvider,
    dismissOnOutsideClick: Boolean,
    onDismiss: (OverlayDismissReason) -> Unit,
    onKeyEvent: ((KeyEvent) -> Boolean)?,
    content: @Composable () -> Unit,
) {
    val stack = LocalOverlayStack.current
    val layer = remember(stack) { OverlayStack.Layer(level, focusable) }
    DisposableEffect(stack, layer) {
        stack.register(layer)
        onDispose { stack.unregister(layer) }
    }
    key(layer.generation) {
        Popup(
            popupPositionProvider = positionProvider,
            onDismissRequest = if (dismissOnOutsideClick) ({ onDismiss(OverlayDismissReason.OutsideClick) }) else null,
            properties = PopupProperties(focusable = focusable, dismissOnBackPress = false, dismissOnClickOutside = dismissOnOutsideClick),
            onKeyEvent = { e ->
                when {
                    onKeyEvent?.invoke(e) == true -> true
                    e.type == KeyEventType.KeyDown && e.key == Key.Escape -> { onDismiss(OverlayDismissReason.Escape); true }
                    else -> false
                }
            },
        ) {
            Box(Modifier.btFocusVisibilityTracker()) { content() }
        }
    }
}

/**
 * A floating layer anchored to the layout it is placed in (put it in the same `Box` as the trigger): opens
 * on [placement] side [gap] away (default `space-1`, as `top: calc(100% + 4px)`), aligned to the [align] edge,
 * flips when there is no room and stays inside the window. A [focusable] layer gets keyboard focus (and Esc);
 * a non-focusable one leaves focus on the trigger, which then handles Esc (see [dismissOnEscape]). Closing by
 * Esc or by the caller returns focus to [returnFocus]; closing by an outside click does not.
 */
@Composable
public fun AnchoredOverlay(
    open: Boolean,
    onDismissRequest: (OverlayDismissReason) -> Unit,
    placement: OverlayPlacement = OverlayPlacement.Below,
    align: OverlayAlign = OverlayAlign.Start,
    gap: Dp = BtSpace.space1,
    focusable: Boolean = false,
    level: OverlayLevel = OverlayLevel.Dropdown,
    returnFocus: FocusRequester? = null,
    dismissOnOutsideClick: Boolean = true,
    onKeyEvent: ((KeyEvent) -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val dismiss = rememberFocusReturn(open, returnFocus, returnOnOutsideClick = false, onDismissRequest)
    if (!open) return
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    val provider = remember(placement, align, gapPx) { AnchoredPositionProvider(placement, align, gapPx) }
    OverlayPopup(level, focusable, provider, dismissOnOutsideClick, dismiss, onKeyEvent, content)
}

/**
 * A floating layer at [position] in window coordinates (context menus), kept inside the window; otherwise
 * as [AnchoredOverlay].
 */
@Composable
public fun FixedOverlay(
    open: Boolean,
    position: DpOffset,
    onDismissRequest: (OverlayDismissReason) -> Unit,
    focusable: Boolean = true,
    level: OverlayLevel = OverlayLevel.Dropdown,
    returnFocus: FocusRequester? = null,
    dismissOnOutsideClick: Boolean = true,
    onKeyEvent: ((KeyEvent) -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val dismiss = rememberFocusReturn(open, returnFocus, returnOnOutsideClick = false, onDismissRequest)
    if (!open) return
    val density = LocalDensity.current
    val offset = with(density) { IntOffset(position.x.roundToPx(), position.y.roundToPx()) }
    val provider = remember(offset) { FixedPositionProvider(offset) }
    OverlayPopup(level, focusable, provider, dismissOnOutsideClick, dismiss, onKeyEvent, content)
}

/**
 * A floating layer placed by [positionProvider] (placements the other overlays do not cover, such as a tooltip
 * centred on its anchor; the anchor bounds it receives are those of the layout it is placed in); otherwise as
 * [AnchoredOverlay].
 */
@Composable
public fun PositionedOverlay(
    open: Boolean,
    positionProvider: PopupPositionProvider,
    onDismissRequest: (OverlayDismissReason) -> Unit,
    focusable: Boolean = false,
    level: OverlayLevel = OverlayLevel.Dropdown,
    returnFocus: FocusRequester? = null,
    dismissOnOutsideClick: Boolean = true,
    onKeyEvent: ((KeyEvent) -> Boolean)? = null,
    content: @Composable () -> Unit,
) {
    val dismiss = rememberFocusReturn(open, returnFocus, returnOnOutsideClick = false, onDismissRequest)
    if (!open) return
    OverlayPopup(level, focusable, positionProvider, dismissOnOutsideClick, dismiss, onKeyEvent, content)
}

/** The size of a [PassThroughOverlay]'s content, which its popup does not report. */
private class PassThroughContent {
    var size: IntSize by mutableStateOf(IntSize.Zero)
}

/**
 * A floating layer that takes neither pointer nor key input (CSS `pointer-events: none`): what lies under it stays
 * hovered and gets the clicks and the wheel. [positionProvider] places it (as in [PositionedOverlay]) and keeps it
 * inside the window itself.
 *
 * Compose sends a popup every pointer event inside its bounds, whether or not its content handles input, so this one
 * reports empty bounds and draws its content beyond them. The content is measured with the window's size as its limit.
 */
@Composable
internal fun PassThroughOverlay(
    open: Boolean,
    positionProvider: PopupPositionProvider,
    level: OverlayLevel,
    content: @Composable () -> Unit,
) {
    if (!open) return
    val measured = remember { PassThroughContent() }
    val provider = remember(positionProvider) {
        object : PopupPositionProvider {
            // The size is read here, in the popup's placement: a change of it places the popup again.
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset =
                positionProvider.calculatePosition(anchorBounds, windowSize, layoutDirection, measured.size)
        }
    }
    OverlayPopup(level, focusable = false, provider, dismissOnOutsideClick = false, onDismiss = {}, onKeyEvent = null) {
        Layout(content) { measurables, constraints ->
            val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
            measured.size = IntSize(placeables.maxOfOrNull { it.width } ?: 0, placeables.maxOfOrNull { it.height } ?: 0)
            layout(0, 0) { placeables.forEach { it.place(0, 0) } }
        }
    }
}

/**
 * A modal layer over the whole window, like `<dialog>.showModal()`: `overlay-scrim` backdrop, focus trapped
 * inside (its own focus owner: Tab and Shift+Tab cycle within it), [initialFocus] or else the first focusable
 * element focused on open, Esc and (with [dismissOnScrimClick]) a click on the scrim ask to close, and focus
 * returns to [returnFocus] when [open] turns false. While open, focus rings outside it are hidden.
 */
@Composable
public fun ModalOverlay(
    open: Boolean,
    onDismissRequest: (OverlayDismissReason) -> Unit,
    modifier: Modifier = Modifier,
    initialFocus: FocusRequester? = null,
    returnFocus: FocusRequester? = null,
    dismissOnScrimClick: Boolean = true,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable () -> Unit,
) {
    val dismiss = rememberFocusReturn(open, returnFocus, returnOnOutsideClick = true, onDismissRequest)
    if (!open) return
    val registry = btModalRegistry
    val depth = LocalBtModalDepth.current + 1
    OverlayPopup(OverlayLevel.Modal, focusable = true, FullWindowPositionProvider, dismissOnOutsideClick = false, dismiss, onKeyEvent = null) {
        DisposableEffect(registry) {
            val close = registry.open()
            onDispose { close() }
        }
        val focusManager = LocalFocusManager.current
        LaunchedEffect(Unit) {
            // The popup's focus owner may not take focus in its first frame (an offscreen scene attaches the
            // layer a frame later): retry for a few frames.
            repeat(MODAL_FOCUS_ATTEMPTS) {
                val requested = initialFocus != null && runCatching { initialFocus.requestFocus(FocusDirection.Enter) }.getOrDefault(false)
                if (requested || focusManager.moveFocus(FocusDirection.Next)) return@LaunchedEffect
                withFrameNanos { }
            }
        }
        var contentBounds by remember { mutableStateOf(Rect.Zero) }
        CompositionLocalProvider(LocalBtModalDepth provides depth) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Bt.colors.overlayScrim)
                    .pointerInput(dismissOnScrimClick) {
                        detectTapGestures { p -> if (dismissOnScrimClick && !contentBounds.contains(p)) dismiss(OverlayDismissReason.OutsideClick) }
                    },
                contentAlignment = contentAlignment,
            ) {
                Box(modifier.onGloballyPositioned { contentBounds = it.boundsInParent() }.focusGroup()) { content() }
            }
        }
    }
}

/**
 * The opening motion of a floating layer (menus, list boxes, dialogs): a fade-in over `duration-base` with
 * the system easing ("160 ms for panels"); it starts fully shown under reduced motion. Put it before
 * [btOverlaySurface] so the shadow fades with the surface.
 */
@Composable
public fun Modifier.btOverlayEnter(): Modifier {
    val reduced = Bt.reducedMotion
    val progress = remember { Animatable(if (reduced) 1f else 0f) }
    val spec = btMoveTween<Float>()
    LaunchedEffect(Unit) { progress.animateTo(1f, spec) }
    return this.graphicsLayer { alpha = progress.value }
}

/** The surface of a floating layer: `shadow-overlay` (drop shadow over the 1px ring, as CSS paints it) on `surface-raised`. */
@Composable
public fun Modifier.btOverlaySurface(radius: Dp = BtRadius.radiusMd): Modifier =
    this.btOverlayShadow(radius).background(Bt.colors.surfaceRaised, RoundedCornerShape(radius))

/** For the trigger of a non-focusable overlay: Esc calls [onDismiss] while [open]. */
public fun Modifier.dismissOnEscape(open: Boolean, onDismiss: () -> Unit): Modifier = this.onKeyEvent { e ->
    if (open && e.type == KeyEventType.KeyDown && e.key == Key.Escape) { onDismiss(); true } else false
}
