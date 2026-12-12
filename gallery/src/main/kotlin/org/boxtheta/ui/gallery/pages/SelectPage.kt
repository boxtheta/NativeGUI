package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.boxtheta.ui.components.Select
import org.boxtheta.ui.components.SelectOption
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

/** The test tag of the Select the headless states render opens with a click. */
private const val OPEN_TAG = "select-open"

val SelectPage = GalleryPage(
    name = "Select",
    reference = { SelectReference() },
    states = { SelectStates() },
    statesInputs = listOf(BtSceneInput.Click(OPEN_TAG)),
)

/** design-system/components/Select/preview.html, instance for instance. */
@Composable
fun SelectReference() {
    BtRowLayout {
        Select(
            "Target family",
            listOf(SelectOption("a7", "Artix-7"), SelectOption("ku", "Kintex UltraScale+"), SelectOption("agx", "Agilex 7")),
            defaultValue = "ku",
        )
        Select("Speed grade", listOf("-1", "-2", "-3"), defaultValue = "", placeholder = "Select…", error = "Choose a speed grade.")
    }
}

private val families = listOf(
    SelectOption("a7", "Artix-7", hint = "28 nm"),
    SelectOption("ku", "Kintex UltraScale+", hint = "16 nm"),
    SelectOption("versal", "Versal Premium", enabled = false, hint = "no licence"),
    SelectOption("agx", "Agilex 7", hint = "10 nm"),
    SelectOption("ecp5", "ECP5", hint = "40 nm"),
    SelectOption("pf", "PolarFire", hint = "28 nm"),
)

/** Rest, focus, error, disabled, required, placeholder, a controlled select, and the open list (opened by a click in headless renders). */
@Composable
fun SelectStates() {
    BtStackLayout {
        StatesSection("Rest · focus (forced) · error · disabled") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Select("Rest", families, defaultValue = "ku")
                Select("Focus", families, defaultValue = "ku", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                Select("Error", listOf("-1", "-2", "-3"), placeholder = "Select…", error = "Choose a speed grade.")
                Select("Disabled", families, defaultValue = "a7", enabled = false, hint = "Fixed by the board.")
            }
        }
        StatesSection("Required with hint · placeholder · controlled") {
            var grade by remember { mutableStateOf("-2") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Select("Speed grade", listOf("-1", "-2", "-3"), required = true, defaultValue = "-1", hint = "-3 is the fastest.")
                Select("Package", listOf("ffvb676", "ffve1517", "sfvb784"), placeholder = "Select…")
                Select("Controlled", listOf("-1", "-2", "-3"), value = grade, onChange = { grade = it })
                BtText("value = \"$grade\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("Open list: current option in 600, disabled option at 40 %, hints in mono (opened by a click)") {
            Select("Target family", families, Modifier.testTag(OPEN_TAG), defaultValue = "ku", hint = "The list opens under the field.")
        }
    }
}
