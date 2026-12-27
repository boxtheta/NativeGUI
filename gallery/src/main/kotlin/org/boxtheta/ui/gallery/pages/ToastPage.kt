package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Toast
import org.boxtheta.ui.components.ToastActionPlacement
import org.boxtheta.ui.components.ToastRegion
import org.boxtheta.ui.components.Tone
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val ToastPage = GalleryPage(
    name = "Toast",
    reference = { ToastReference() },
    states = { ToastStates() },
)

/** design-system/components/Toast/preview.html, instance for instance: an inline region in the `.bt-stack` root. */
@Composable
fun ToastReference() {
    BtStackLayout {
        ToastRegion(inline = true) {
            Toast("Regression passed", tone = Tone.Nominal, onDismiss = {}) { BtText("212 of 212 tests, 98.7 % coverage.") }
            Toast(
                "Upload failed",
                tone = Tone.Fault,
                onDismiss = {},
                action = { Button("Retry", {}, size = ButtonSize.Sm) },
            ) { BtText("The file is larger than 20 MB.") }
        }
    }
}

/** Every tone, the optional parts left out one at a time, and a live region (window only). */
@Composable
fun ToastStates() {
    BtStackLayout {
        StatesSection("Tones: info (signal), nominal, caution, fault") {
            ToastRegion(inline = true) {
                Toast("Synthesis queued", "Position 3 of 5 in the build farm.", tone = Tone.Info, onDismiss = {})
                Toast("Timing met", "WNS +0.112 ns at 450 MHz.", tone = Tone.Nominal, onDismiss = {})
                Toast("Coverage below target", "dma_core reached 91.4 % of 95 %.", tone = Tone.Caution, onDismiss = {})
                Toast("Bitstream rejected", "Signature check failed on the device.", tone = Tone.Fault, onDismiss = {})
            }
        }
        StatesSection("Title only; action without ×; neither action nor ×") {
            ToastRegion(inline = true) {
                Toast("Saved", tone = Tone.Nominal, onDismiss = {})
                Toast("Revision C withdrawn", "Revision B is current again.", tone = Tone.Caution, action = { Button("Undo", {}, size = ButtonSize.Sm) })
                Toast("Connected to bt-lab-04", "Serial console at 115 200 baud.")
            }
        }
        StatesSection("actionPlacement (library extension): Beside, where the action takes of the text's width · Below, where it does not") {
            val text = "Timing was met, but 3 of the 14 clock domains have no constraint, so the paths between them were not looked at."
            ToastRegion(inline = true) {
                Toast("Implementation finished", text, tone = Tone.Caution, onDismiss = {}) { Button("Show paths", {}, size = ButtonSize.Sm) }
                Toast("Implementation finished", text, tone = Tone.Caution, onDismiss = {}, actionPlacement = ToastActionPlacement.Below) {
                    Button("Show paths", {}, size = ButtonSize.Sm)
                }
            }
        }
        StatesSection("Live (window only): info and nominal leave after 5 s unless hovered or focused; caution and fault stay") {
            val toasts = remember { mutableStateListOf<Pair<Int, Tone>>() }
            var next by remember { mutableIntStateOf(1) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Tone.entries.forEach { t -> Button("Show ${t.name.lowercase()}", { toasts += next++ to t }) }
            }
            ToastRegion(inline = true) {
                toasts.forEach { (id, t) ->
                    key(id) { Toast("Toast $id", "Tone ${t.name.lowercase()}.", tone = t, onDismiss = { toasts.removeAll { it.first == id } }) }
                }
            }
        }
    }
}
