package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Tag
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val TagPage = GalleryPage(
    name = "Tag",
    reference = { TagReference() },
    states = { TagStates() },
)

/** design-system/components/Tag/preview.html, instance for instance. */
@Composable
fun TagReference() {
    BtRowLayout {
        Tag("AXI4-Stream")
        Tag("SystemVerilog")
        Tag("VHDL-2008")
        Tag("UltraScale+", selected = true, onRemove = {})
    }
}

private val labelWidth = 200.dp

/** Plain and selected, with and without ×, the × hovered and keyboard-focused, custom content, and live removal. */
@Composable
fun TagStates() {
    BtStackLayout {
        StatesSection("Plain · selected (with and without ×)") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Tag("AXI4-Lite")
                Tag("AXI4-Lite", onRemove = {})
                Tag("Zynq-7000", selected = true)
                Tag("Zynq-7000", selected = true, onRemove = {})
            }
        }
        StatesSection("× hovered · × keyboard focus (forced)") {
            listOf("hover" to ForcedState.Hover, "focus" to ForcedState.Focus).forEach { (name, state) ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                    BtText(name, Modifier.width(labelWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    Tag("AXI4-Lite", onRemove = {}, removeInteractionSource = rememberForcedInteraction(state))
                    Tag("Zynq-7000", selected = true, onRemove = {}, removeInteractionSource = rememberForcedInteraction(state))
                }
            }
        }
        StatesSection("Custom content") {
            Tag(onRemove = {}, removeLabel = "Remove filter: up to 450 MHz") {
                BtText(BtGlyphs.ARROW_UP)
                BtText("450 MHz")
            }
        }
        StatesSection("Removable filters (click × or Tab to it and press Enter)") {
            val filters = remember { mutableStateListOf("Verilog", "VHDL", "Chisel", "SpinalHDL") }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                filters.forEach { f -> Tag(f, selected = true, onRemove = { filters.remove(f) }) }
            }
        }
    }
}
