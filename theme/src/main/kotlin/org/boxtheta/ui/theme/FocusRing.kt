package org.boxtheta.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp

/**
 * CSS `:focus-visible` heuristic: focus rings show after keyboard input and hide after a pointer press.
 * Starts in keyboard mode, so programmatic focus before any input shows the ring.
 */
@Stable
public class BtFocusVisibility {
    /** True when the last input was a key press (or there was no input yet). */
    public var keyboardModality: Boolean by mutableStateOf(true)
}

/** Counts the modal layers that are open, so focus rings behind the top one can be hidden. */
@Stable
public class BtModalRegistry {
    /** Number of open modal layers. */
    public var openCount: Int by mutableIntStateOf(0)
        private set

    /** Registers an open modal layer; call the returned function when it closes. */
    public fun open(): () -> Unit {
        openCount++
        var closed = false
        return { if (!closed) { closed = true; openCount-- } }
    }
}

internal val LocalBtFocusVisibilityOrNull = staticCompositionLocalOf<BtFocusVisibility?> { null }
internal val LocalBtModalRegistryOrNull = staticCompositionLocalOf<BtModalRegistry?> { null }

private val fallbackVisibility = BtFocusVisibility()
private val fallbackRegistry = BtModalRegistry()

/** The focus-visibility state of the current [BtTheme]. */
public val btFocusVisibility: BtFocusVisibility
    @Composable @ReadOnlyComposable get() = LocalBtFocusVisibilityOrNull.current ?: fallbackVisibility

/** The modal registry of the current [BtTheme]. */
public val btModalRegistry: BtModalRegistry
    @Composable @ReadOnlyComposable get() = LocalBtModalRegistryOrNull.current ?: fallbackRegistry

/**
 * How many modal layers the content is inside: 0 in the window, n inside the n-th open modal. Set by the
 * modal overlay layer; a focus ring shows only when no modal is open above its depth.
 */
public val LocalBtModalDepth: ProvidableCompositionLocal<Int> = compositionLocalOf { 0 }

/**
 * Tracks pointer and key input for [BtFocusVisibility]. Apply once at the window root and at the root of
 * every popup layer (their input does not pass through the window root).
 */
@Composable
public fun Modifier.btFocusVisibilityTracker(): Modifier {
    val visibility = btFocusVisibility
    return this
        .onPreviewKeyEvent { e ->
            if (e.type == KeyEventType.KeyDown && e.key !in modifierKeys) visibility.keyboardModality = true
            false
        }
        .pointerInput(visibility) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.type == PointerEventType.Press) visibility.keyboardModality = false
                }
            }
        }
}

private val modifierKeys = setOf(
    Key.ShiftLeft, Key.ShiftRight, Key.CtrlLeft, Key.CtrlRight, Key.AltLeft, Key.AltRight, Key.MetaLeft, Key.MetaRight,
)

/**
 * Whether a focus ring should show for an element whose focus state is [focused]: only for keyboard focus
 * (unless [keyboardOnly] is false, as for `:focus-within` field boxes) and never behind an open modal layer.
 */
@Composable
@ReadOnlyComposable
public fun btFocusRingVisible(focused: Boolean, keyboardOnly: Boolean = true): Boolean =
    focused &&
        (!keyboardOnly || btFocusVisibility.keyboardModality) &&
        LocalBtModalDepth.current >= btModalRegistry.openCount

/**
 * The `focus-ring` token drawn around the element's border box with corner [radius] (2px ground gap, then
 * 2px signal), or with [inset] a 2px `focus` ring inside the box (tree rows, table rows, sidebar links).
 */
@Composable
public fun Modifier.btFocusRing(
    focused: Boolean,
    radius: Dp = BtRadius.radiusSm,
    inset: Boolean = false,
    keyboardOnly: Boolean = true,
): Modifier {
    if (!btFocusRingVisible(focused, keyboardOnly)) return this
    return if (inset) drawInsetRing(Bt.colors.focus, radius) else drawFocusRing(Bt.shadows.focusRing, radius)
}

/** Draws the outer focus ring layers unconditionally (CSS `box-shadow: var(--focus-ring)`). */
public fun Modifier.drawFocusRing(layers: List<BtShadowLayer>, radius: Dp): Modifier = drawBehind {
    for (layer in layers.asReversed()) drawCssHardShadow(layer, radius)
}

/** Draws CSS `box-shadow: inset 0 0 0 2px <color>` (stroke-bracket width) unconditionally. */
public fun Modifier.drawInsetRing(color: Color, radius: Dp, width: Dp = BtStroke.strokeBracket): Modifier = drawWithInset(color, radius, width)

private fun Modifier.drawWithInset(color: Color, radius: Dp, width: Dp): Modifier = this.then(
    Modifier.drawBehind {
        val w = width.toPx()
        val r = (radius.toPx() - w / 2).coerceAtLeast(0f)
        drawRoundRect(
            color = color,
            topLeft = Offset(w / 2, w / 2),
            size = Size(size.width - w, size.height - w),
            cornerRadius = CornerRadius(r),
            style = Stroke(w),
        )
    },
)
