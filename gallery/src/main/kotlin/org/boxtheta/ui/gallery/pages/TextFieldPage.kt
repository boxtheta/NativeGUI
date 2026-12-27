package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Combobox
import org.boxtheta.ui.components.FieldRow
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.components.Select
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.components.Textarea
import org.boxtheta.ui.components.primitives.LocalFieldMaxWidth
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val TextFieldPage = GalleryPage(
    name = "TextField",
    reference = { TextFieldReference() },
    states = { TextFieldStates() },
)

/** design-system/components/TextField/preview.html, instance for instance. */
@Composable
fun TextFieldReference() {
    BtRowLayout {
        TextField("Target clock", defaultValue = "450", unit = "MHz", hint = "Between 100 and 600 MHz.")
        TextField("Data width", defaultValue = "48", unit = "bit", error = "Must be a power of two, 8 to 512.")
    }
}

/** Rest, focus, error, disabled, required, read-only, placeholder, widths, and a controlled field. */
@Composable
fun TextFieldStates() {
    BtStackLayout {
        StatesSection("Rest · focus (forced) · error · disabled") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                TextField("Rest", defaultValue = "450", unit = "MHz")
                TextField("Focus", defaultValue = "450", unit = "MHz", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                TextField("Error", defaultValue = "47", unit = "bit", error = "Must be a power of two.")
                TextField("Disabled", defaultValue = "450", unit = "MHz", enabled = false, hint = "Fixed by the board.")
            }
        }
        StatesSection("Required · placeholder · read-only · no unit · error with focus") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                TextField("Seed", required = true, placeholder = "42", hint = "Any 32-bit integer.")
                TextField("Top module", placeholder = "dma_core")
                TextField("Part", defaultValue = "xcku5p-ffvb676-2-e", readOnly = true)
                TextField(
                    "Clock", defaultValue = "650", unit = "MHz", error = "Above the 600 MHz limit.",
                    interactionSource = rememberForcedInteraction(ForcedState.Focus),
                )
            }
        }
        StatesSection("Widths: stretched to 320 px (the cap) · fixed 200 px · long hint wraps at the field width") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                TextField("Stretched", Modifier.width(600.dp), defaultValue = "450", unit = "MHz")
                TextField("Fixed", Modifier.width(200.dp), defaultValue = "450", unit = "MHz")
                TextField(
                    "Long hint", defaultValue = "1 820", unit = "LUT",
                    hint = "Counted after synthesis; the post-route count can be a few percent lower or higher.",
                )
            }
        }
        StatesSection("Hint and error together (library extension): the hint stays and the error comes under it") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                TextField("Target clock", defaultValue = "450", unit = "MHz", hint = "Between 100 and 600 MHz.")
                TextField("Target clock", defaultValue = "650", unit = "MHz", hint = "Between 100 and 600 MHz.", error = "Above the limit.")
                TextField(
                    "Data width", Modifier.width(200.dp), defaultValue = "48", unit = "bit",
                    hint = "8 to 512, the width of one beat on the bus.", error = "Must be a power of two, or the bridge drops the rest.",
                )
            }
        }
        StatesSection("Controlled: the owner holds the value") {
            var value by remember { mutableStateOf("100") }
            val n = value.toIntOrNull()
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    "Target clock", value = value, onChange = { value = it }, unit = "MHz",
                    error = if (n == null) "Not a whole number." else if (n !in 100..600) "Out of range." else null,
                    hint = "Between 100 and 600 MHz.",
                )
                BtText("value = \"$value\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("TextFieldValue (library extension): the owner holds the selection too; the old name begins selected, so that typing replaces it") {
            var name by remember { mutableStateOf(TextFieldValue("Untitled project", TextRange(0, 16))) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                TextField("Project name", name, { name = it })
                BtText("\"${name.text}\", selected ${name.selection.min} to ${name.selection.max}", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("maxWidth (library extension): the 320 px cap by default · maxWidth = 480 dp · Dp.Unspecified, as wide as the column") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                TextField("Default cap", Modifier.fillMaxWidth(), defaultValue = "HKLM\\SOFTWARE\\BoxTheta")
                TextField("maxWidth = 480 dp", Modifier.fillMaxWidth(), defaultValue = "HKLM\\SOFTWARE\\BoxTheta", maxWidth = 480.dp)
                TextField("maxWidth = Dp.Unspecified", Modifier.fillMaxWidth(), defaultValue = "HKLM\\SOFTWARE\\BoxTheta\\Board\\Clocks", maxWidth = Dp.Unspecified)
            }
        }
        StatesSection("LocalFieldMaxWidth provides Dp.Unspecified: a dialog's form without the cap (NumberField, Select, Combobox, Textarea too)") {
            CompositionLocalProvider(LocalFieldMaxWidth provides Dp.Unspecified) {
                Column(Modifier.width(560.dp), verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    TextField("Value name", Modifier.fillMaxWidth(), defaultValue = "Timeout")
                    Select("Type", listOf("REG_SZ", "REG_DWORD", "REG_BINARY"), Modifier.fillMaxWidth(), defaultValue = "REG_DWORD")
                    Combobox("Base", listOf("Hexadecimal", "Decimal"), Modifier.fillMaxWidth(), defaultValue = "Hexadecimal")
                    NumberField("Value data", Modifier.fillMaxWidth(), defaultValue = 30.0)
                    Textarea("Comment", Modifier.fillMaxWidth(), rows = 2)
                }
            }
        }
        StatesSection("onSubmit (library extension): Enter in the field submits; without onSubmit Enter is left to the parent") {
            var submitted by remember { mutableStateOf("—") }
            var name by remember { mutableStateOf("Timeout") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                TextField("Value name", value = name, onChange = { name = it }, onSubmit = { submitted = name })
                BtText("submitted: $submitted", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("FieldRow (library extension): a button and fields lined up on the fields' boxes, with a hint or an error under a field or not") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                FieldRow(Modifier.width(520.dp)) {
                    TextField("File", Modifier.weight(1f), defaultValue = "/var/lib/board/hw.bin", error = "No such file", maxWidth = Dp.Unspecified)
                    Button("Browse…", {})
                }
                FieldRow {
                    TextField("Name", defaultValue = "Timeout", hint = "Shown in the list")
                    Select("Type", listOf("REG_SZ", "REG_DWORD"), defaultValue = "REG_DWORD")
                    TextField("Data", defaultValue = "0x1e", error = "Out of range: 0 to 0x10", maxWidth = 160.dp)
                    Button("Add", {}, variant = ButtonVariant.Primary)
                }
            }
        }
    }
}
