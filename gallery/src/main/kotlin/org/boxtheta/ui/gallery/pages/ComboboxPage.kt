package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Combobox
import org.boxtheta.ui.components.ComboboxOption
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations

/** The test tag of the Combobox the headless states render opens with a click. */
private const val CLICK_TAG = "combobox-click"

val ComboboxPage = GalleryPage(
    name = "Combobox",
    reference = { ComboboxReference() },
    states = { ComboboxStates() },
    statesInputs = listOf(BtSceneInput.Click(CLICK_TAG)),
    variants = listOf(GalleryVariant("Combobox-open", heightDp = 360) { ComboboxOpenReference() }),
)

/** design-system/components/Combobox/preview.html: twelve value types, `sealed` disabled. */
private val valueTypes = listOf(
    ComboboxOption("none", hint = "0 B"),
    ComboboxOption("bool", hint = "1 B"),
    ComboboxOption("u8", hint = "1 B"),
    ComboboxOption("u16", hint = "2 B"),
    ComboboxOption("u32", hint = "4 B"),
    ComboboxOption("u64", hint = "8 B"),
    ComboboxOption("f64", hint = "8 B"),
    ComboboxOption("string"),
    ComboboxOption("bytes"),
    ComboboxOption("uuid", hint = "16 B"),
    ComboboxOption("timestamp", hint = "8 B"),
    ComboboxOption("sealed", enabled = false),
)

/** design-system/components/Combobox/preview.html, instance for instance (a `.bt-stack` grid item: the field stretches to 320 px). */
@Composable
fun ComboboxReference() {
    BtStackLayout {
        Combobox("Value type", valueTypes, Modifier.fillMaxWidth(), defaultValue = "u32", placeholder = "Choose a type", hint = "Type to filter")
    }
}

/**
 * reference/components.json `Combobox-open`: the preview after a real click on the input, so the field has focus
 * (its focus style shows) and the list is open on the current value. A headless variant takes no input, so the
 * list is held open with the controlled `open` and the focus style comes from a forced focus interaction.
 */
@Composable
fun ComboboxOpenReference() {
    var open by remember { mutableStateOf(true) }
    BtStackLayout {
        Combobox(
            "Value type", valueTypes, Modifier.fillMaxWidth(), defaultValue = "u32", placeholder = "Choose a type", hint = "Type to filter",
            open = open, onOpenChange = { open = it }, interactionSource = rememberForcedInteraction(ForcedState.Focus),
        )
    }
}

/** Open in headless renders (which hold it open whatever happens); closed and live in the window. */
@Composable
private fun DemoOpenCombobox(label: String, options: List<ComboboxOption>, default: String?, emptyText: String = "No match") {
    val headless = LocalBtFrozenAnimations.current
    var open by remember { mutableStateOf(headless) }
    Combobox(
        label, options, Modifier.width(280.dp), defaultValue = default, placeholder = "Choose a type", emptyText = emptyText,
        open = open || headless, onOpenChange = { open = it },
    )
}

/** Rest, focus, error, disabled, required, placeholder, controlled, the open list, the empty text and a list opened by a click. */
@Composable
fun ComboboxStates() {
    BtStackLayout {
        StatesSection("Rest · focus (forced) · error · disabled") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Combobox("Rest", valueTypes, Modifier.width(220.dp), defaultValue = "u32")
                Combobox("Focus", valueTypes, Modifier.width(220.dp), defaultValue = "u32", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                Combobox("Error", valueTypes, Modifier.width(220.dp), placeholder = "Choose a type", error = "Choose a value type.")
                Combobox("Disabled", valueTypes, Modifier.width(220.dp), defaultValue = "bool", enabled = false, hint = "Fixed by the schema.")
            }
        }
        StatesSection("Required with hint · placeholder · controlled") {
            var type by remember { mutableStateOf("u64") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Combobox("Key type", valueTypes, Modifier.width(220.dp), required = true, defaultValue = "uuid", hint = "Keys are never null.")
                Combobox("Value type", valueTypes, Modifier.width(220.dp), placeholder = "Choose a type")
                Combobox("Controlled", valueTypes, Modifier.width(220.dp), value = type, onChange = { type = it })
                BtText("value = \"$type\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("Open: the current option highlighted and in 600, hints in mono, the list scrolls · no options: the empty text") {
            Row(Modifier.height(320.dp), horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                DemoOpenCombobox("Value type", valueTypes, "u32")
                DemoOpenCombobox("Column", emptyList(), null, emptyText = "No columns in this table")
            }
        }
        StatesSection("Opened by a click: focus stays in the field") {
            Row(Modifier.height(300.dp)) {
                Combobox("Value type", valueTypes, Modifier.width(280.dp).testTag(CLICK_TAG), defaultValue = "timestamp", hint = "Opens on the current value.")
            }
        }
    }
}
