package org.boxtheta.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.InDirection
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText

// On-screen keyboards, part 2 of 4: the keys (NumericKeypad, TextKeyboard and their shared key grid).

/** On-screen keyboard values the design system has no token for (it has no keyboard spec). */
public object OnScreenKeyboardSpec {
    /** Height of a text-keyboard key: a touch target of at least 48 dp (`control-lg`, 44, is below that). */
    public val KeyHeight: Dp = 48.dp

    /** Height of a numeric-pad key: larger, as on the user's reference pad. */
    public val NumericKeyHeight: Dp = 56.dp

    /** Narrowest a key of weight 1 may get, so it stays a 48 dp touch target. */
    public val MinKeyWidth: Dp = 48.dp

    /** A key cap's bottom border, heavier as on [Kbd] (`.bt-kbd { border-bottom-width: 2px }`). */
    public val KeyBottomBorder: Dp = 2.dp

    /** Held this long, Backspace and the caret arrows start repeating. */
    public const val REPEAT_DELAY_MS: Long = 500

    /** Then they repeat this often. */
    public const val REPEAT_INTERVAL_MS: Long = 50

    /** Shift held this long locks it (Caps Lock). */
    public const val LONG_PRESS_MS: Long = 500

    /** A second Shift press within this time of the first locks it (Caps Lock). */
    public const val DOUBLE_TAP_MS: Long = 400

    /**
     * How long a password editor shows the character just typed before it becomes a bullet, as phone keyboards
     * do: long enough to see it, short enough that it is masked before the next glance (about 1 s). Timed on the
     * composition's frame clock, so tests can advance it. See [TextEntryOptions.revealLastCharacter].
     */
    public const val REVEAL_LAST_CHARACTER_MS: Long = 1000

    /** The state description of a Shift key that is on for one character, and locked. */
    public val SHIFT_ON: String get() = Texts.keyboard.shiftOnState
    public val SHIFT_LOCKED: String get() = Texts.keyboard.shiftLockedState
}

/** Shift on a [TextKeyboard]: off, on for the next character, or locked (Caps Lock). */
public enum class ShiftState { Off, OneShot, Locked }

/**
 * The state of an on-screen keyboard: the layer shown and Shift. Create it with [rememberKeyboardState] to start
 * a keyboard on another layer or with Shift on (the gallery does), or to read them.
 */
@Stable
public class KeyboardState(layer: String, shift: ShiftState = ShiftState.Off) {
    /** The name of the layer shown. */
    public var layer: String by mutableStateOf(layer)

    /** Shift. */
    public var shift: ShiftState by mutableStateOf(shift)

    private var lastShiftPress = Long.MIN_VALUE / 2

    /**
     * Presses [key] at [timeMillis] (event time; null for a press from assistive technology, which never counts
     * as a double tap) and returns the action to report, if any. Text keys use Shift once; Shift goes off → on
     * → off, and a second press within [OnScreenKeyboardSpec.DOUBLE_TAP_MS] locks it; a layer key switches layer
     * and turns Shift off.
     */
    public fun press(key: KeyboardKey, timeMillis: Long? = null): KeyboardAction? = when (val k = key.kind) {
        is KeyboardKeyKind.Text -> {
            val out = if (shift != ShiftState.Off) k.shiftedOutput ?: k.output.uppercase() else k.output
            if (shift == ShiftState.OneShot) shift = ShiftState.Off
            KeyboardAction.Insert(out)
        }
        KeyboardKeyKind.Backspace -> KeyboardAction.Backspace
        KeyboardKeyKind.Clear -> KeyboardAction.Clear
        KeyboardKeyKind.Enter -> KeyboardAction.Enter
        KeyboardKeyKind.CaretLeft -> KeyboardAction.MoveCaret(-1)
        KeyboardKeyKind.CaretRight -> KeyboardAction.MoveCaret(1)
        is KeyboardKeyKind.ToggleMask -> KeyboardAction.ToggleMask
        KeyboardKeyKind.Shift -> {
            val double = timeMillis != null && timeMillis - lastShiftPress <= OnScreenKeyboardSpec.DOUBLE_TAP_MS
            shift = when {
                shift == ShiftState.OneShot && double -> ShiftState.Locked
                shift == ShiftState.Off -> ShiftState.OneShot
                else -> ShiftState.Off
            }
            lastShiftPress = timeMillis ?: Long.MIN_VALUE / 2
            null
        }
        is KeyboardKeyKind.Layer -> {
            layer = k.layer
            shift = ShiftState.Off
            null
        }
    }

    /** Shift held for [OnScreenKeyboardSpec.LONG_PRESS_MS]: lock it. */
    internal fun shiftHeld() {
        shift = ShiftState.Locked
    }
}

/** Remembers a [KeyboardState] for [layout], starting on [layer] (default: its first) with [shift]. */
@Composable
public fun rememberKeyboardState(layout: KeyboardLayout, layer: String = layout.layers.first().name, shift: ShiftState = ShiftState.Off): KeyboardState =
    remember(layout) { KeyboardState(layer, shift) }

/**
 * A numeric pad (default: [KeyboardLayouts.Numeric], the user's reference: 7-8-9 on top, Backspace, Clear, `e`,
 * −, ., +). Each key reports its [KeyboardAction] to [onKey] when pressed down (not on release, the HMI
 * convention); Backspace repeats while held. Keys never take focus, so a focused input stays focused. Use it
 * inline, or through [NumericKeypadPanel] / [NumericKeypadWindow] with an input box.
 */
@Composable
public fun NumericKeypad(
    onKey: (KeyboardAction) -> Unit,
    modifier: Modifier = Modifier,
    layout: KeyboardLayout = KeyboardLayouts.Numeric,
    enabled: Boolean = true,
    state: KeyboardState = rememberKeyboardState(layout),
) {
    KeyboardKeys(layout, state, onKey, OnScreenKeyboardSpec.NumericKeyHeight, enabled, null, modifier.btProbe("bt-osk-numeric"))
}

/**
 * A text keyboard (default: [KeyboardLayouts.Qwerty]): letters, Shift (one character; double tap or long press
 * for Caps Lock), a numbers-and-symbols layer, space, Backspace and the caret arrows (repeat while held) and
 * Enter. Keys act on press-down and never take focus; [onKey] gets each [KeyboardAction]. [state] holds the
 * layer and Shift. [masked] says whether the text typed into is a password and masked: true draws the
 * [KeyboardKeyKind.ToggleMask] key as "Show", false as "Hide"; null (the default: not a password) leaves it out.
 */
@Composable
public fun TextKeyboard(
    onKey: (KeyboardAction) -> Unit,
    modifier: Modifier = Modifier,
    layout: KeyboardLayout = KeyboardLayouts.Qwerty,
    enabled: Boolean = true,
    state: KeyboardState = rememberKeyboardState(layout),
    masked: Boolean? = null,
) {
    KeyboardKeys(layout, state, onKey, OnScreenKeyboardSpec.KeyHeight, enabled, masked, modifier.btProbe("bt-osk-text"))
}

/**
 * The key grid: the current layer's rows on `surface-sunken`, keys sized by weight. Without [masked] the
 * [KeyboardKeyKind.ToggleMask] keys are left out and their weight goes to the widest key of their row.
 */
@Composable
private fun KeyboardKeys(
    layout: KeyboardLayout,
    state: KeyboardState,
    onKey: (KeyboardAction) -> Unit,
    keyHeight: Dp,
    enabled: Boolean,
    masked: Boolean?,
    modifier: Modifier,
) {
    val c = Bt.colors
    val currentOnKey by rememberUpdatedState(onKey)
    Column(
        modifier
            .background(c.surfaceSunken, RoundedCornerShape(BtRadius.radiusSm))
            .padding(BtSpace.space1)
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space1),
    ) {
        // A keyboard is not mirrored: 7 8 9 and Q W E run from left to right everywhere, and "(" must not show as ")".
        InDirection(LayoutDirection.Ltr) {
            for (all in layout.layer(state.layer).rows) {
                val row = if (masked == null) all.filter { it.kind !is KeyboardKeyKind.ToggleMask } else all
                val spare = all.sumOf { it.weight.toDouble() }.toFloat() - row.sumOf { it.weight.toDouble() }.toFloat()
                val widest = row.maxByOrNull { it.weight }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BtSpace.space1)) {
                    for (key in row) {
                        val weight = if (key === widest) key.weight + spare else key.weight
                        KeyCap(
                            key,
                            state,
                            enabled,
                            masked,
                            keyHeight,
                            Modifier.weight(weight).widthIn(min = OnScreenKeyboardSpec.MinKeyWidth * key.weight),
                        ) { time -> state.press(key, time)?.let { currentOnKey(it) } }
                    }
                }
            }
        }
    }
}

/** Whether [kind] repeats while held. */
private fun repeats(kind: KeyboardKeyKind) = kind == KeyboardKeyKind.Backspace || kind == KeyboardKeyKind.CaretLeft || kind == KeyboardKeyKind.CaretRight

/**
 * One key cap, drawn as [Kbd]'s cap at touch size: `line` border with a 2 px bottom edge, `radius-sm`, ground
 * `surface`; pressed: `surface-raised` ground and `ink` border (the secondary Button's hot colours); a Shift
 * that is on: `signal-soft` ground, locked: `signal` ground with `on-signal` text. No hover state and no focus:
 * it is a button by semantics only, named [KeyboardKey.name].
 */
@Composable
private fun KeyCap(key: KeyboardKey, state: KeyboardState, enabled: Boolean, masked: Boolean?, height: Dp, modifier: Modifier, fire: (timeMillis: Long?) -> Unit) {
    val c = Bt.colors
    var pressedCount by remember { mutableIntStateOf(0) }
    val pressed = pressedCount > 0
    val isShift = key.kind == KeyboardKeyKind.Shift
    val shiftOn = isShift && state.shift != ShiftState.Off
    val locked = isShift && state.shift == ShiftState.Locked
    val ground = when {
        locked -> c.signal
        pressed -> c.surfaceRaised
        shiftOn -> c.signalSoft
        else -> c.surface
    }
    val border = if (pressed || shiftOn) c.ink else c.line
    val fg = if (locked) c.onSignal else c.ink
    val currentFire by rememberUpdatedState(fire)
    val currentEnabled by rememberUpdatedState(enabled)
    val shift = state.shift
    val toggle = key.kind as? KeyboardKeyKind.ToggleMask
    val unmasked = toggle?.takeIf { masked == false }
    val shown = unmasked?.unmaskedLabel ?: keyLabel(key, shift)
    val name = when {
        unmasked != null -> unmasked.unmaskedName
        key.name == key.label -> shown
        else -> key.name
    }
    val hair = BtStroke.strokeHairline
    Box(
        modifier
            .btProbe("bt-osk-key")
            .height(height)
            .drawBehind {
                val r = BtRadius.radiusSm.toPx()
                val b = hair.toPx()
                val bb = OnScreenKeyboardSpec.KeyBottomBorder.toPx()
                drawRoundRect(border, cornerRadius = CornerRadius(r))
                val inner = RoundRect(
                    left = b, top = b, right = size.width - b, bottom = size.height - bb,
                    topLeftCornerRadius = CornerRadius(r - b),
                    topRightCornerRadius = CornerRadius(r - b),
                    bottomRightCornerRadius = CornerRadius((r - b).coerceAtLeast(0f), (r - bb).coerceAtLeast(0f)),
                    bottomLeftCornerRadius = CornerRadius((r - b).coerceAtLeast(0f), (r - bb).coerceAtLeast(0f)),
                )
                drawPath(Path().apply { addRoundRect(inner) }, ground)
            }
            // Press-down acts at once; a held Backspace or arrow repeats; a held Shift locks. Each key handles
            // its own pointer, so a second finger on another key registers while the first is still down.
            .pointerInput(key) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!currentEnabled) return@awaitEachGesture
                    down.consume()
                    pressedCount++
                    try {
                        currentFire(down.uptimeMillis)
                        when {
                            repeats(key.kind) -> {
                                var wait = OnScreenKeyboardSpec.REPEAT_DELAY_MS
                                while (withTimeoutOrNull(wait) { waitForUpOrCancellation(); true } == null) {
                                    currentFire(null)
                                    wait = OnScreenKeyboardSpec.REPEAT_INTERVAL_MS
                                }
                            }
                            key.kind == KeyboardKeyKind.Shift -> {
                                if (withTimeoutOrNull(OnScreenKeyboardSpec.LONG_PRESS_MS) { waitForUpOrCancellation(); true } == null) {
                                    state.shiftHeld()
                                    waitForUpOrCancellation()
                                }
                            }
                            else -> waitForUpOrCancellation()
                        }
                    } finally {
                        pressedCount--
                    }
                }
            }
            .clearAndSetSemantics {
                contentDescription = name
                role = Role.Button
                if (isShift) {
                    when (shift) {
                        ShiftState.OneShot -> stateDescription = OnScreenKeyboardSpec.SHIFT_ON
                        ShiftState.Locked -> stateDescription = OnScreenKeyboardSpec.SHIFT_LOCKED
                        ShiftState.Off -> {}
                    }
                }
                // On while the password is shown; the name says what a press does ("Show password", "Hide password").
                if (toggle != null) toggleableState = ToggleableState(unmasked != null)
                if (enabled) onClick { currentFire(null); true } else disabled()
            }
            .padding(start = hair, end = hair, top = hair, bottom = OnScreenKeyboardSpec.KeyBottomBorder),
        contentAlignment = Alignment.Center,
    ) {
        val style = if (shown.length == 1) Bt.type.dataLg else Bt.type.data
        BtText(shown, style = style, color = fg, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
    }
}

/** What [key] shows: its label, in upper case for a letter while Shift is on. */
private fun keyLabel(key: KeyboardKey, shift: ShiftState): String {
    val k = key.kind
    if (shift == ShiftState.Off || k !is KeyboardKeyKind.Text) return key.label
    return if (key.label == k.output) (k.shiftedOutput ?: k.output.uppercase()) else key.label
}
