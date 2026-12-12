package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.DescriptionItem
import org.boxtheta.ui.components.DescriptionList
import org.boxtheta.ui.components.DescriptionListLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val DescriptionListPage = GalleryPage(
    name = "DescriptionList",
    reference = { DescriptionListReference() },
    states = { DescriptionListStates() },
)

private val referenceItems = listOf(
    DescriptionItem("Path", "hw/net/ifaces/eth0/mtu", mono = true),
    DescriptionItem("Type", "u32", mono = true),
    DescriptionItem("Size", "4 B", mono = true),
    DescriptionItem("Stored", "Inline, in segment 12"),
)

/** design-system/components/DescriptionList/preview.html, instance for instance. */
@Composable
fun DescriptionListReference() {
    BtStackLayout {
        DescriptionList(referenceItems)
    }
}

/** Stacked layout, the 120 px term minimum in a narrow panel, and long values that wrap. */
@Composable
fun DescriptionListStates() {
    val core = listOf(
        DescriptionItem("Device", "xcku040-ffva1156-2-e", mono = true, id = "device"),
        DescriptionItem("Tool version", "Vivado 2025.2", id = "tool"),
        DescriptionItem("Fmax", "452.1 MHz", mono = true, id = "fmax"),
        DescriptionItem(
            "Notes",
            "Timing closed at the slow corner with 0.112 ns of slack; the hold fix-up added 41 LUTs on the AXI side.",
            id = "notes",
        ),
        DescriptionItem("Bitstream", "build/impl/dma_core_top_2025_12_09_nightly_seed42_routed.bit", mono = true, id = "bit"),
    )
    BtStackLayout {
        StatesSection("Rows in a narrow panel (320 px: the term column stays at its 120 px minimum) · stacked (280 px)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalAlignment = Alignment.Top) {
                DescriptionList(core, Modifier.width(320.dp))
                DescriptionList(core, Modifier.width(280.dp), layout = DescriptionListLayout.Stacked)
            }
        }
        StatesSection("Rows at full width") {
            DescriptionList(core)
        }
    }
}
