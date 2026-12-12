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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Dialog
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

private const val TITLE = "Withdraw revision C?"
private const val BODY = "BT-DS-0001 revision C will be marked Withdrawn. Revision B becomes the current release."

val DialogPage = GalleryPage(
    name = "Dialog",
    reference = { DialogReference() },
    states = { DialogStates() },
    variants = listOf(GalleryVariant("Dialog-modal", heightDp = 420) { DialogModalReference() }),
)

@Composable
private fun WithdrawActions() {
    Button("Cancel", {})
    Button("Withdraw", {}, variant = ButtonVariant.Danger)
}

/** design-system/components/Dialog/preview.html (`inline: true`), instance for instance. */
@Composable
fun DialogReference() {
    BtStackLayout {
        Dialog(TITLE, inline = true, onClose = {}, actions = { WithdrawActions() }) { BtText(BODY) }
    }
}

/** reference/components.json extra `Dialog-modal`: the trigger in an unpadded `.bt-row`, then the open modal (420 px high). */
@Composable
fun DialogModalReference() {
    BtStackLayout {
        Row { Button("Withdraw revision C", {}, variant = ButtonVariant.Danger) }
        Dialog(TITLE, open = true, onClose = {}, actions = { WithdrawActions() }) { BtText(BODY) }
    }
}

/** Inline forms without × or actions, with a form body and wrapping actions, and a live modal (window only). */
@Composable
fun DialogStates() {
    BtStackLayout {
        StatesSection("Inline: title and body only (no onClose, no actions)") {
            Dialog("Revision B is current", inline = true) { BtText("Nothing to decide: this dialog only informs.") }
        }
        StatesSection("Inline: a short input in the body, three actions") {
            Dialog(
                "Rename run",
                inline = true,
                onClose = {},
                actions = {
                    Button("Cancel", {})
                    Button("Rename and rerun", {})
                    Button("Rename", {}, variant = ButtonVariant.Primary)
                },
            ) { TextField("Name", defaultValue = "dma_core_sweep_04") }
        }
        StatesSection("Modal: opens over a scrim, focus on ×, Esc or × closes, focus returns to the trigger (the headless modal is the Dialog-modal capture)") {
            var open by remember { mutableStateOf(false) }
            var result by remember { mutableStateOf("none") }
            val trigger = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Button("Withdraw revision C", { open = true }, Modifier.focusRequester(trigger), variant = ButtonVariant.Danger)
                BtText("last decision = $result", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
            Dialog(
                TITLE,
                open = open,
                onClose = { open = false; result = "closed" },
                returnFocus = trigger,
                actions = {
                    Button("Cancel", { open = false; result = "cancel" })
                    Button("Withdraw", { open = false; result = "withdraw" }, variant = ButtonVariant.Danger)
                },
            ) { BtText(BODY) }
        }
        StatesSection("Modal form with initialFocus (library extension): focus starts in the first field, not on ×; Tab still cycles inside, focus returns to the trigger") {
            var open by remember { mutableStateOf(false) }
            var saved by remember { mutableStateOf("none") }
            var name by remember { mutableStateOf("") }
            val trigger = remember { FocusRequester() }
            val firstField = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Button("Rename sweep", { open = true }, Modifier.focusRequester(trigger))
                BtText("saved = $saved", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
            Dialog(
                "Rename sweep",
                open = open,
                onClose = { open = false },
                returnFocus = trigger,
                initialFocus = firstField,
                actions = {
                    Button("Cancel", { open = false })
                    Button("Rename", { open = false; saved = name.ifEmpty { "none" } }, variant = ButtonVariant.Primary)
                },
            ) { TextField("Name", Modifier.focusRequester(firstField), value = name, onChange = { name = it }) }
        }
    }
}
