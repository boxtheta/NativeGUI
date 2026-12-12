package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val NumberFieldPage = GalleryPage(
    name = "NumberField",
    reference = { NumberFieldReference() },
    states = { NumberFieldStates() },
)

/** design-system/components/NumberField/preview.html, instance for instance (`.bt-row` with `align-items: flex-start`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NumberFieldReference() {
    FlowRow(
        Modifier.fillMaxWidth().padding(BtSpace.space4),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space3),
        itemVerticalAlignment = Alignment.Top,
    ) {
        NumberField("Timeout", defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", hint = "0 to 1 000 ms")
        NumberField("Data width", defaultValue = 33.0, step = 1.0, unit = "bit", error = "Must be a multiple of 8")
    }
}

/** Rest, focus, step hover, disabled, read-only, empty, decimals, no unit, widths, and a controlled field. */
@Composable
fun NumberFieldStates() {
    BtStackLayout {
        StatesSection("Rest · focus (forced) · − hovered (forced) · + hovered (forced) · disabled") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                NumberField("Rest", defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms")
                NumberField("Focus", defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                NumberField("Decrease hover", defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", decreaseInteractionSource = rememberForcedInteraction(ForcedState.Hover))
                NumberField("Increase hover", defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", increaseInteractionSource = rememberForcedInteraction(ForcedState.Hover))
                NumberField("Disabled", defaultValue = 8.0, min = 1.0, max = 64.0, unit = "lanes", enabled = false, hint = "Fixed by the board.")
            }
        }
        StatesSection("Empty with placeholder · required · decimals (step 0.05) · no unit · negative range · read-only") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                NumberField("Seed", placeholder = "42", required = true, hint = "Any 32-bit integer.")
                NumberField("Supply", defaultValue = 0.85, min = 0.7, max = 1.0, step = 0.05, unit = "V")
                NumberField("Count", defaultValue = 4.0, min = 1.0, max = 16.0)
                NumberField("Offset", defaultValue = -12.0, min = -128.0, max = 127.0, unit = "LSB")
                NumberField("Lanes", defaultValue = 4.0, min = 1.0, max = 16.0, readOnly = true)
            }
        }
        StatesSection("Out of range, reported with error · stretched to the 320 px cap · fixed 180 px") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                NumberField("Timeout", defaultValue = 5000.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", error = "Above the 1 000 ms limit.")
                NumberField("Stretched", Modifier.width(600.dp), defaultValue = 250.0, unit = "MHz")
                NumberField("Fixed", Modifier.width(180.dp), defaultValue = 250.0, unit = "MHz")
            }
        }
        StatesSection("Controlled: the owner holds the value and reports a value outside the range") {
            var value by remember { mutableStateOf<Double?>(64.0) }
            val v = value
            val err = when {
                v == null -> "Required."
                v % 8.0 != 0.0 -> "Must be a multiple of 8"
                else -> null
            }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                NumberField("Data width", value = value, onChange = { value = it }, min = 8.0, max = 512.0, step = 8.0, unit = "bit", error = err, hint = "8 to 512, in steps of 8.")
                BtText("value = $value", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
