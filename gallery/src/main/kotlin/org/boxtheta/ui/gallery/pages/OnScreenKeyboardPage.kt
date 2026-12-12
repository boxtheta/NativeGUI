package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.KeyboardLayouts
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.components.NumericEntryOptions
import org.boxtheta.ui.components.NumericKeypad
import org.boxtheta.ui.components.NumericKeypadPanel
import org.boxtheta.ui.components.OnScreenKeyboardProvider
import org.boxtheta.ui.components.ShiftState
import org.boxtheta.ui.components.TextEntryOptions
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.components.TextKeyboard
import org.boxtheta.ui.components.TextKeyboardPanel
import org.boxtheta.ui.components.Textarea
import org.boxtheta.ui.components.rememberKeyboardState
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

/** The test tag of the numeric pad the headless states render presses a key on. */
private const val PRESSED_TAG = "osk-pressed"

/** The test tags of the password panels the render types a character into, and presses Show on. */
private const val REVEAL_TAG = "osk-reveal"
private const val SHOWN_TAG = "osk-shown"

/** System property: `true` makes the gallery's form open its keyboards inside the window (`OnScreenKeyboardProvider(overlay = true)`). */
private const val KEYBOARD_OVERLAY_PROPERTY = "boxtheta.gallery.keyboardOverlay"

/** Width of that pad; its "5" key is the second key of the second row. */
private val PressedPadWidth = 320.dp

/**
 * The "5" key's centre in the pad, in dp: 4 dp padding, four keys of (320 − 8 − 3 × 4) / 4 = 75 dp with 4 dp
 * gaps, rows of 56 dp.
 */
private val FiveKeyCentre = Offset(4f + 75f + 4f + 37.5f, 4f + 56f + 4f + 28f)

val OnScreenKeyboardPage = GalleryPage(
    name = "OnScreenKeyboard",
    reference = { OnScreenKeyboardReference() },
    states = { OnScreenKeyboardStates() },
    statesInputs = listOf(
        // → collapses the selection to the end, then "n" is typed: the render ends 576 ms later, inside the
        // reveal time, so the capture shows it in clear.
        BtSceneInput.Click(REVEAL_TAG, "Caret right"),
        BtSceneInput.Click(REVEAL_TAG, "n"),
        BtSceneInput.Click(SHOWN_TAG, "Show password"),
        // Last: held down (not released), so the capture shows the pressed key. The scene has one mouse, so a
        // click after it would release it.
        BtSceneInput.Drag(PRESSED_TAG, FiveKeyCentre, FiveKeyCentre, release = false),
    ),
)

/** The two editor panels inline, as the keyboard windows show them (no browser reference). */
@Composable
fun OnScreenKeyboardReference() {
    BtStackLayout {
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
            NumericKeypadPanel(0.0, onConfirm = {}, onCancel = {}, title = "Measured voltage 1")
            NumericKeypadPanel(
                12.0, onConfirm = {}, onCancel = {}, title = "Retry count",
                options = NumericEntryOptions(min = 0.0, max = 99.0, decimals = 0, prompt = "Enter a whole number:"),
                layout = KeyboardLayouts.Integer,
            )
        }
        TextKeyboardPanel("bring-up 3", onConfirm = {}, onCancel = {}, title = "Run name")
    }
}

/**
 * Symbols layer, Shift and Caps Lock, a pressed key, a numeric error, a password masked, with its last character
 * briefly shown and shown, and a form that opens the windows.
 */
@Composable
fun OnScreenKeyboardStates() {
    val c = Bt.colors
    BtStackLayout {
        StatesSection("Numbers and symbols layer") {
            TextKeyboard(onKey = {}, Modifier.width(720.dp), state = rememberKeyboardState(KeyboardLayouts.Qwerty, layer = KeyboardLayouts.SYMBOLS))
        }
        StatesSection("Shift on for one character · Caps Lock (double tap or long press)") {
            TextKeyboard(onKey = {}, Modifier.width(720.dp), state = rememberKeyboardState(KeyboardLayouts.Qwerty, shift = ShiftState.OneShot))
            TextKeyboard(onKey = {}, Modifier.width(720.dp), state = rememberKeyboardState(KeyboardLayouts.Qwerty, shift = ShiftState.Locked))
        }
        StatesSection("QWERTZ: another layout is a value") {
            TextKeyboard(onKey = {}, Modifier.width(720.dp), layout = KeyboardLayouts.Qwertz)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
            StatesSection("Pressed key (5, held down)") {
                NumericKeypad(onKey = {}, Modifier.width(PressedPadWidth).testTag(PRESSED_TAG))
            }
            StatesSection("Invalid value: flagged, Use value disabled") {
                NumericKeypadPanel(
                    75.0, onConfirm = {}, onCancel = {}, title = "Supply voltage",
                    options = NumericEntryOptions(min = 0.0, max = 50.0, step = 0.5, unit = "V"),
                )
            }
        }
        val password = TextEntryOptions(password = true, maxLength = 32)
        StatesSection("Password, masked: Show shows it") {
            TextKeyboardPanel("hunter2", onConfirm = {}, onCancel = {}, title = "Service password", options = password)
        }
        StatesSection("Password, the character just typed shown for 1 s (in the screenshots: → then n pressed)") {
            TextKeyboardPanel("letmei", onConfirm = {}, onCancel = {}, Modifier.testTag(REVEAL_TAG), title = "Service password", options = password)
        }
        StatesSection("Password, shown (in the screenshots: Show pressed); Hide masks it again") {
            TextKeyboardPanel("hunter2", onConfirm = {}, onCancel = {}, Modifier.testTag(SHOWN_TAG), title = "Service password", options = password)
        }
        StatesSection("A form under OnScreenKeyboardProvider") {
            // -Dboxtheta.gallery.keyboardOverlay=true (./gradlew run -PkeyboardOverlay): the keyboard opens inside
            // this window instead of in its own, for a kiosk compositor that shows one window (cage).
            val overlay = java.lang.Boolean.getBoolean(KEYBOARD_OVERLAY_PROPERTY)
            BtText(
                if (overlay) {
                    "Tap a field: it opens the numeric or text keyboard inside this window " +
                        "(-D$KEYBOARD_OVERLAY_PROPERTY=true; without it the keyboard is a window of its own)."
                } else {
                    "Tap a field when the gallery runs: it opens the numeric or text keyboard window. A second window " +
                        "cannot be drawn in the headless screenshots, so the panels above stand in for the windows there."
                },
                style = Bt.type.bodySm,
                color = c.inkMuted,
            )
            OnScreenKeyboardProvider(overlay = overlay) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    TextField("Operator ID", defaultValue = "op-07")
                    NumberField("Measured voltage 1", defaultValue = 0.0, min = -10.0, max = 10.0, unit = "V")
                    Textarea("Shift notes", maxLength = 200)
                }
            }
        }
    }
}
