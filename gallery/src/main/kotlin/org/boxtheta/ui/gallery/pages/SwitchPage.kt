package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Switch
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val SwitchPage = GalleryPage(
    name = "Switch",
    reference = { SwitchReference() },
    states = { SwitchStates() },
)

/** design-system/components/Switch/preview.html, instance for instance. */
@Composable
fun SwitchReference() {
    BtRowLayout {
        Switch("Email me when a regression fails", defaultChecked = true)
        Switch("Dark theme")
    }
}

/** Off and on in rest, hover, focus and pressed; disabled; without the readout; wrapping; controlled. */
@Composable
fun SwitchStates() {
    BtStackLayout {
        listOf(
            "Rest" to ForcedState.Rest,
            "Hover (forced; bundle.css has no hover rule)" to ForcedState.Hover,
            "Focus (forced)" to ForcedState.Focus,
            "Pressed (forced; no :active rule)" to ForcedState.Pressed,
        ).forEach { (title, forced) ->
            StatesSection(title) {
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                    Switch("Off", interactionSource = rememberForcedInteraction(forced))
                    Switch("On", defaultChecked = true, interactionSource = rememberForcedInteraction(forced))
                }
            }
        }
        StatesSection("Disabled (only the track dims, as bundle.css dims the button)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                Switch("Off", enabled = false)
                Switch("On", defaultChecked = true, enabled = false)
            }
        }
        StatesSection("showState = false · a long label wrapping at 240 px") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Switch("Sync over metered connections", defaultChecked = true, showState = false)
                Switch("Send a summary of every nightly regression run to the whole team", Modifier.width(240.dp))
            }
        }
        StatesSection("accessibleName (library extension): each says On, and is read out by the name of its plugin") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                listOf("Waveform viewer" to true, "Netlist export" to false).forEach { (plugin, on) ->
                    Row(Modifier.width(320.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        BtText(plugin, style = Bt.type.bodySm)
                        Switch("On", defaultChecked = on, showState = false, accessibleName = plugin)
                    }
                }
            }
        }
        StatesSection("Controlled by the owner") {
            var v by remember { mutableStateOf(true) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                Switch("Email me when a regression fails", checked = v, onChange = { v = it })
                BtText("checked = $v", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
