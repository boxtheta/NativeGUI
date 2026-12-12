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
import org.boxtheta.ui.components.SearchField
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val SearchFieldPage = GalleryPage(
    name = "SearchField",
    reference = { SearchFieldReference() },
    states = { SearchFieldStates() },
)

/** design-system/components/SearchField/preview.html, instance for instance (`.bt-row` with `align-items: flex-end`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchFieldReference() {
    FlowRow(
        Modifier.fillMaxWidth().padding(BtSpace.space4),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space3),
        itemVerticalAlignment = Alignment.Bottom,
    ) {
        SearchField("Find", placeholder = "Find a key or value", defaultValue = "ifaces")
        SearchField("Filter signals", hideLabel = true, placeholder = "Filter signals")
    }
}

/** Rest, focus, hover on ×, × focused, error, disabled, hint, widths, and the onChange / onSearch split. */
@Composable
fun SearchFieldStates() {
    BtStackLayout {
        StatesSection("Empty with placeholder · with text · focus (forced) · × hovered (forced)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                SearchField("Empty", placeholder = "Find a key or value")
                SearchField("Text", defaultValue = "ifaces")
                SearchField("Focus", defaultValue = "ifaces", interactionSource = rememberForcedInteraction(ForcedState.Focus))
                SearchField("Clear hover", defaultValue = "ifaces", clearInteractionSource = rememberForcedInteraction(ForcedState.Hover))
            }
        }
        StatesSection("× focused (forced) · hint · error · disabled") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                SearchField("Clear focus", defaultValue = "ifaces", clearInteractionSource = rememberForcedInteraction(ForcedState.Focus))
                SearchField("Registers", placeholder = "Name or address", hint = "Matches names and hex addresses.")
                SearchField("Signals", defaultValue = "clk[", error = "Unclosed bracket.")
                SearchField("Disabled", defaultValue = "ifaces", enabled = false)
            }
        }
        StatesSection("Hidden label (toolbar use) · stretched to the 320 px cap · fixed 160 px · read-only") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Bottom) {
                SearchField("Filter signals", hideLabel = true, placeholder = "Filter signals")
                SearchField("Stretched", Modifier.width(600.dp), defaultValue = "axi_")
                SearchField("Fixed", Modifier.width(160.dp), defaultValue = "a long query that clips")
                SearchField("Read-only", defaultValue = "ifaces", readOnly = true)
            }
        }
        StatesSection("onChange filters as you type; onSearch runs on Enter") {
            var filter by remember { mutableStateOf("") }
            var searched by remember { mutableStateOf<String?>(null) }
            val signals = listOf("clk", "rst_n", "axi_awvalid", "axi_awready", "axi_wdata", "irq_o")
            val shown = signals.filter { filter in it }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                SearchField("Filter", value = filter, onChange = { filter = it }, placeholder = "Filter signals", hint = "${shown.size} of ${signals.size} match.")
                SearchField("Search", placeholder = "Find in the log", onSearch = { searched = it })
                BtText(
                    "filter = \"$filter\" → ${shown.joinToString()}\nlast search = ${searched?.let { "\"$it\"" } ?: "none"}",
                    style = Bt.type.code,
                    color = Bt.colors.inkMuted,
                )
            }
        }
        StatesSection("onSubmit (library extension): a SearchField as a dialog's field; Enter calls onSearch when given, else onSubmit, never both") {
            var find by remember { mutableStateOf("Timeout") }
            var submitted by remember { mutableStateOf("—") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                SearchField("Find what", value = find, onChange = { find = it }, onSubmit = { submitted = find }, hint = "Enter finds the next match.")
                BtText("submitted: $submitted", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
