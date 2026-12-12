package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.Checkbox
import org.boxtheta.ui.components.Divider
import org.boxtheta.ui.components.Fieldset
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.components.Select
import org.boxtheta.ui.components.Switch
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val FieldsetPage = GalleryPage(
    name = "Fieldset",
    reference = { FieldsetReference() },
    states = { FieldsetStates() },
)

/** design-system/components/Fieldset/preview.html, instance for instance. */
@Composable
fun FieldsetReference() {
    BtStackLayout {
        Fieldset(legend = "Store geometry", hint = "Fixed when the store is formatted.", inline = true) {
            Select("Segment size", listOf("1 KiB", "4 KiB", "64 KiB"), defaultValue = "4 KiB")
            NumberField("Segments", defaultValue = 64.0, min = 2.0, max = 65536.0)
            Select("Alignment", listOf("4", "8", "16", "32", "64"), defaultValue = "4")
        }
    }
}

/** Stacked and inline bodies, legend and hint optional, a disabled group, and groups separated by a Divider. */
@Composable
fun FieldsetStates() {
    BtStackLayout {
        StatesSection("Stacked (the default): space-4 between controls, each stretched to the group (fields stop at 320 px)") {
            Fieldset(Modifier.width(480.dp), legend = "Notifications", hint = "Sent to the address on your account.") {
                Switch("Email me when a regression fails", defaultChecked = true)
                Switch("Email me a weekly summary")
                Checkbox("Include passing runs", hint = "Adds one line per run.")
            }
        }
        StatesSection("Inline, aligned on the bottom edge: fields with and without a hint, and a button") {
            Fieldset(legend = "Clock", inline = true) {
                TextField("Target", defaultValue = "450", unit = "MHz", hint = "100 to 600 MHz.")
                TextField("Uncertainty", defaultValue = "0.05", unit = "ns")
                Button("Apply", {})
            }
        }
        StatesSection("Disabled: the whole group is at 40 %, its controls are inert and Tab passes over it") {
            Fieldset(legend = "Store geometry", hint = "Locked while the store is mounted.", inline = true, enabled = false) {
                Select("Segment size", listOf("1 KiB", "4 KiB", "64 KiB"), defaultValue = "4 KiB")
                NumberField("Segments", defaultValue = 64.0, min = 2.0, max = 65536.0)
                Checkbox("Compress", defaultChecked = true)
            }
        }
        StatesSection("No legend, no hint · groups separated by a Divider") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalAlignment = Alignment.Top) {
                androidx.compose.foundation.layout.Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                    Fieldset { Checkbox("Keep checkpoints"); Checkbox("Keep logs", defaultChecked = true) }
                    Divider()
                    Fieldset(legend = "Output") { Checkbox("Write bitstream", defaultChecked = true) }
                }
            }
        }
    }
}
