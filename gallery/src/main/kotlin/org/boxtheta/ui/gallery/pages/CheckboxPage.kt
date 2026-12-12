package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Checkbox
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val CheckboxPage = GalleryPage(
    name = "Checkbox",
    reference = { CheckboxReference() },
    states = { CheckboxStates() },
)

/** design-system/components/Checkbox/preview.html, instance for instance: a `.bt-stack` holding a 10px-gap grid. */
@Composable
fun CheckboxReference() {
    BtStackLayout {
        // style={{display:'grid', gap:'10px'}}: grid items stretch to the full width.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Checkbox("Include testbench", Modifier.fillMaxWidth(), defaultChecked = true)
            Checkbox("All interfaces", Modifier.fillMaxWidth(), indeterminate = true, hint = "2 of 3 selected")
            Checkbox("Encrypted netlist", Modifier.fillMaxWidth(), enabled = false)
        }
    }
}

@Composable
private fun StateRow(content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) { content() }
}

/** Off / on / indeterminate in rest, hover, focus and pressed; disabled; wrapping; a parent of partly selected children. */
@Composable
fun CheckboxStates() {
    BtStackLayout {
        listOf(
            "Rest" to ForcedState.Rest,
            "Hover (forced)" to ForcedState.Hover,
            "Focus (forced)" to ForcedState.Focus,
            "Pressed (forced; no :active rule, as rest + hover)" to ForcedState.Pressed,
        ).forEach { (title, forced) ->
            StatesSection(title) {
                StateRow {
                    Checkbox("Off", interactionSource = rememberForcedInteraction(forced))
                    Checkbox("On", defaultChecked = true, interactionSource = rememberForcedInteraction(forced))
                    Checkbox("Indeterminate", indeterminate = true, interactionSource = rememberForcedInteraction(forced))
                    Checkbox("With hint", hint = "Shown under the label.", interactionSource = rememberForcedInteraction(forced))
                }
            }
        }
        StatesSection("Disabled: off · on · indeterminate · hovered (forced)") {
            StateRow {
                Checkbox("Off", enabled = false)
                Checkbox("On", defaultChecked = true, enabled = false)
                Checkbox("Indeterminate", indeterminate = true, enabled = false)
                Checkbox("Hovered", enabled = false, interactionSource = rememberForcedInteraction(ForcedState.Hover))
            }
        }
        StatesSection("A long label wraps beside the box (240 px)") {
            Checkbox(
                "Keep intermediate synthesis checkpoints after the run completes",
                Modifier.width(240.dp),
                hint = "Uses about 2 GiB per run.",
            )
        }
        StatesSection("Parent of partly selected children (controlled)") {
            val names = listOf("axi_m0", "axi_m1", "axi_s0")
            val on = remember { mutableStateListOf(true, true, false) }
            val all = on.all { it }
            val none = on.none { it }
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                Checkbox(
                    "All interfaces",
                    checked = all,
                    indeterminate = !all && !none,
                    hint = "${on.count { it }} of ${on.size} selected",
                    onChange = { v -> on.indices.forEach { on[it] = v } },
                )
                names.forEachIndexed { i, n ->
                    Checkbox(n, Modifier.padding(start = BtSpace.space6), checked = on[i], onChange = { on[i] = it })
                }
            }
        }
        StatesSection("Controlled by the owner") {
            var v by remember { mutableStateOf(false) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                Checkbox("Include testbench", checked = v, onChange = { v = it })
                BtText("checked = $v", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
