package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Textarea
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val TextareaPage = GalleryPage(
    name = "Textarea",
    reference = { TextareaReference() },
    states = { TextareaStates() },
)

/** design-system/components/Textarea/preview.html, instance for instance. */
@Composable
fun TextareaReference() {
    BtRowLayout {
        Textarea(
            "Project description",
            hint = "Target device, interfaces and clock requirements.",
            defaultValue = "Kintex UltraScale+, AXI4-Stream in and out, 250 MHz.",
            maxLength = 500,
        )
        Textarea("Notes", required = true, error = "Required.")
    }
}

/** Rest, focus, placeholder, disabled, read-only, rows, a full counter, scrolling text, widths, controlled. */
@Composable
fun TextareaStates() {
    BtStackLayout {
        StatesSection("Rest · focus (forced) · placeholder · disabled") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Textarea("Rest", defaultValue = "AXI4-Stream in and out.")
                Textarea("Focus", defaultValue = "AXI4-Stream in and out.", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                Textarea("Placeholder", placeholder = "What the core must do")
                Textarea("Disabled", defaultValue = "Locked by the release.", enabled = false, hint = "Frozen at REV C.")
            }
        }
        StatesSection("rows = 2 (the 88 px minimum) · rows = 6 · counter at its limit · error with focus") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Textarea("Two rows", rows = 2, defaultValue = "Short.")
                Textarea("Six rows", rows = 6, defaultValue = "Line one\nLine two\nLine three\nLine four\nLine five\nLine six")
                Textarea("Limit", maxLength = 24, defaultValue = "Exactly twenty-four ch.!")
                Textarea(
                    "Notes", required = true, error = "Required.",
                    interactionSource = rememberForcedInteraction(ForcedState.Focus),
                )
            }
        }
        StatesSection("Stretched to the 320 px cap · text taller than the box scrolls · read-only") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Textarea("Stretched", Modifier.width(600.dp), defaultValue = "Kintex UltraScale+, AXI4-Stream in and out, 250 MHz.", maxLength = 500)
                Textarea(
                    "Long text", Modifier.width(240.dp),
                    defaultValue = (1..12).joinToString("\n") { "Requirement $it: the core shall meet timing at 250 MHz." },
                )
                Textarea("Read-only", defaultValue = "Generated from the register map.", readOnly = true)
            }
        }
        StatesSection("Controlled: the owner holds the value") {
            var value by remember { mutableStateOf("Kintex UltraScale+") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Textarea("Device", value = value, onChange = { value = it }, maxLength = 40)
                BtText("value = \"$value\"", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
        StatesSection("Library extensions: mono = true (the data face at 14/20) · onSubmit on Ctrl+Enter or Cmd+Enter · maxWidth = Dp.Unspecified") {
            var value by remember { mutableStateOf("C:\\Windows\\System32\nC:\\Windows\nC:\\Program Files\\BoxTheta") }
            var submitted by remember { mutableStateOf(0) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Textarea("Path (REG_MULTI_SZ)", value = value, onChange = { value = it }, mono = true, onSubmit = { submitted++ }, hint = "Ctrl+Enter or Cmd+Enter saves.")
                Textarea("Sans, for comparison", defaultValue = "C:\\Windows\\System32\nC:\\Windows")
                BtText("submitted $submitted ×", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
            Textarea("Uncapped", Modifier.fillMaxWidth(), defaultValue = "As wide as the column: maxWidth = Dp.Unspecified.", rows = 2, maxWidth = Dp.Unspecified)
        }
    }
}
