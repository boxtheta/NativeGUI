package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.Drawer
import org.boxtheta.ui.components.DrawerSide
import org.boxtheta.ui.components.NumberField
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val DrawerPage = GalleryPage(
    name = "Drawer",
    reference = { DrawerReference() },
    states = { DrawerStates() },
    variants = listOf(GalleryVariant("Drawer-modal", heightDp = 420) { DrawerModalReference() }),
)

@Composable
private fun MtuActions() {
    Button("Cancel", {})
    Button("Set value", {}, variant = ButtonVariant.Primary)
}

@Composable
private fun MtuBody() {
    // A `.bt-field` is a block: it stretches to the body, up to its 320px max-width.
    NumberField("Value", Modifier.fillMaxWidth(), defaultValue = 1500.0, unit = "B", hint = "u32")
}

/** design-system/components/Drawer/preview.html (`inline: true`) in a `.bt-stack` root capped at `max-width: 420px`. */
@Composable
fun DrawerReference() {
    BtStackLayout(Modifier.widthIn(max = 452.dp)) { // 420px content box + 2 × space-4 padding
        Drawer("Edit mtu", inline = true, onClose = {}, actions = { MtuActions() }) { MtuBody() }
    }
}

/** reference/components.json extra `Drawer-modal`: the trigger in an unpadded `.bt-row`, then the open drawer (420 px high). */
@Composable
fun DrawerModalReference() {
    BtStackLayout {
        Row { Button("Edit mtu", {}) }
        Drawer("Edit mtu", open = true, onClose = {}, actions = { MtuActions() }) { MtuBody() }
    }
}

/** Inline forms (left side, no × or actions, a long body), and live modal drawers on both sides (window only). */
@Composable
fun DrawerStates() {
    BtStackLayout {
        StatesSection("Inline, side = left: the same panel (side only changes where the modal docks)") {
            Drawer("Edit mtu", inline = true, side = DrawerSide.Left, onClose = {}, actions = { MtuActions() }) { MtuBody() }
        }
        StatesSection("Inline: title and body only (no onClose, no actions), at the 240px minimum height") {
            Drawer("Run 4812", inline = true) { BtText("Started 09:12 by ci-runner-03. No failures so far.") }
        }
        StatesSection("Inline: a longer body with two fields and three actions, primary last") {
            Drawer(
                "Edit interface eth0",
                inline = true,
                onClose = {},
                actions = {
                    Button("Cancel", {})
                    Button("Reset", {})
                    Button("Save", {}, variant = ButtonVariant.Primary)
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    TextField("Name", Modifier.fillMaxWidth(), defaultValue = "eth0")
                    NumberField("MTU", Modifier.fillMaxWidth(), defaultValue = 9000.0, unit = "B", hint = "576 to 9216")
                    BtText("Changes apply after the link renegotiates; traffic pauses for about a second.")
                }
            }
        }
        StatesSection("Modal (window only): slides in, focus on ×, Tab trapped, Esc or × closes, focus returns (the headless modal is the Drawer-modal capture)") {
            var right by remember { mutableStateOf(false) }
            var left by remember { mutableStateOf(false) }
            var result by remember { mutableStateOf("none") }
            val rightTrigger = remember { FocusRequester() }
            val leftTrigger = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Button("Open right", { right = true }, Modifier.focusRequester(rightTrigger))
                Button("Open left", { left = true }, Modifier.focusRequester(leftTrigger))
                BtText("last action = $result", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
            Drawer(
                "Edit mtu",
                open = right,
                onClose = { right = false; result = "closed" },
                returnFocus = rightTrigger,
                actions = {
                    Button("Cancel", { right = false; result = "cancel" })
                    Button("Set value", { right = false; result = "set" }, variant = ButtonVariant.Primary)
                },
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                    MtuBody()
                    repeat(12) { BtText("Line ${it + 1} of a body long enough to scroll while the title and actions stay in place.") }
                }
            }
            Drawer("Filters", open = left, side = DrawerSide.Left, onClose = { left = false; result = "closed left" }, returnFocus = leftTrigger) {
                TextField("Search runs", defaultValue = "dma_core")
            }
        }
    }
}
