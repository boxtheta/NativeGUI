package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Slider
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val SliderPage = GalleryPage(
    name = "Slider",
    reference = { SliderReference() },
    states = { SliderStates() },
)

/** design-system/components/Slider/preview.html, instance for instance: two fields in the `.bt-stack` grid, stretched to their 320 px cap. */
@Composable
fun SliderReference() {
    BtStackLayout {
        Slider("Backlight", Modifier.fillMaxWidth(), defaultValue = 60.0, unit = "%")
        Slider("Sample rate", Modifier.fillMaxWidth(), defaultValue = 48.0, min = 8.0, max = 96.0, step = 8.0, unit = "kHz", hint = "Steps of 8 kHz")
    }
}

private val fieldWidth = 280.dp

/** Rest, focus, disabled, error, required, the ends of the range, fine steps, no readout, intrinsic width, and a controlled slider. */
@Composable
fun SliderStates() {
    BtStackLayout {
        StatesSection("Rest · focus (forced) · disabled · error") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Slider("Rest", Modifier.width(fieldWidth), defaultValue = 60.0, unit = "%")
                Slider("Focus", Modifier.width(fieldWidth), defaultValue = 60.0, unit = "%", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                Slider("Disabled", Modifier.width(fieldWidth), defaultValue = 60.0, unit = "%", enabled = false, hint = "Fixed by the board.")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Slider("Threshold", Modifier.width(fieldWidth), defaultValue = 92.0, unit = "°C", error = "Above the 85 °C junction limit.")
                Slider("Fan duty", Modifier.width(fieldWidth), defaultValue = 35.0, unit = "%", required = true, hint = "Applied at the next tick.")
            }
        }
        StatesSection("Range ends · fine steps · no readout · no unit · intrinsic width") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Slider("At min", Modifier.width(fieldWidth), defaultValue = 0.0, unit = "%")
                Slider("At max", Modifier.width(fieldWidth), defaultValue = 100.0, unit = "%")
                Slider("Gain", Modifier.width(fieldWidth), defaultValue = 1.5, min = 0.0, max = 4.0, step = 0.1, unit = "dB")
            }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Slider("Zoom", Modifier.width(fieldWidth), defaultValue = 40.0, showValue = false, hint = "Value shown in the status bar.")
                Slider("Lanes", Modifier.width(fieldWidth), defaultValue = 4.0, min = 1.0, max = 16.0)
                Slider("Intrinsic", defaultValue = 20.0, unit = "%")
            }
        }
        StatesSection("Controlled: the owner holds the value") {
            var value by remember { mutableDoubleStateOf(450.0) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                Slider("Target clock", Modifier.width(fieldWidth), value = value, onChange = { value = it }, min = 100.0, max = 600.0, step = 25.0, unit = "MHz")
                BtText("value = $value", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
