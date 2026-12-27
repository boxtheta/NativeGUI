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
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.DescriptionItem
import org.boxtheta.ui.components.DescriptionList
import org.boxtheta.ui.components.DescriptionListLayout
import org.boxtheta.ui.components.MiddleEllipsisText
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.RightToLeft
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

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

private val copyableItems = listOf(
    DescriptionItem("Path", "hw/net/ifaces/eth0/mtu", mono = true, id = "path"),
    DescriptionItem("Size", "1 MiB", mono = true, id = "size", copyText = "1048576"),
    DescriptionItem("Checksum", "Not computed yet", id = "sum", copyText = ""),
    DescriptionItem("Stored", "Inline, in segment 12", id = "stored"),
)

/** The rows as one Tab stop, and what was copied last, which the list leaves to the application to say. */
@Composable
private fun CopyableFacts() {
    var copied by remember { mutableStateOf("—") }
    DescriptionList(copyableItems, copyable = true, onCopied = { copied = "${it.term}: ${it.copyText ?: it.description}" })
    BtText("Copied last: $copied", color = Bt.colors.inkMuted)
}

/**
 * Stacked layout, the 120 px term minimum in a narrow panel, long values that wrap, rows that can be copied, and
 * MiddleEllipsisText for values that must not wrap.
 */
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
        StatesSection("copyable (library extension): one Tab stop, ↑/↓/Home/End move, Ctrl/Cmd+C or the row's menu copies its value; Size copies 1048576, Checksum has nothing to copy") {
            CopyableFacts()
        }
        StatesSection("MiddleEllipsisText (library extension): one line that gives way in its middle · beside a button · endShare two thirds · right to left") {
            val file = "/work/dma_core/build/impl/nightly/dma_core_top_routed.bit"
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                for (width in listOf(480.dp, 320.dp, 160.dp)) MiddleEllipsisText(file, Modifier.width(width), Bt.type.code)
                Row(Modifier.width(320.dp), horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    MiddleEllipsisText(file, Modifier.weight(1f, fill = false), Bt.type.bodySm)
                    Button("Open", {}, size = ButtonSize.Sm)
                }
                MiddleEllipsisText(file, Modifier.width(320.dp), Bt.type.code, endShare = 2 / 3f)
                RightToLeft {
                    MiddleEllipsisText("דוח בדיקה לילי של ליבת העברה מהירה לזיכרון", Modifier.width(200.dp))
                }
            }
        }
    }
}
