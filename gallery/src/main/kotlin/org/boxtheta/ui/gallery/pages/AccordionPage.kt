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
import org.boxtheta.ui.components.Accordion
import org.boxtheta.ui.components.AccordionItem
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.Link
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val AccordionPage = GalleryPage(
    name = "Accordion",
    reference = { AccordionReference() },
    states = { AccordionStates() },
)

private val faq = listOf(
    AccordionItem(
        "a",
        "Which devices are supported?",
        "Any FPGA or ASIC flow that accepts SystemVerilog-2012. Figures in each datasheet name the device, speed grade and tool version.",
        defaultOpen = true,
    ),
    AccordionItem("b", "Do you deliver source code?", "Yes, under a source licence."),
    AccordionItem("c", "How is the IP verified?", "Constrained-random UVM with functional coverage."),
)

/** design-system/components/Accordion/preview.html, instance for instance. */
@Composable
fun AccordionReference() {
    BtStackLayout {
        Accordion(faq)
    }
}

private val labelWidth = 120.dp

/** Header hovered and keyboard-focused, all open, all closed, rich content, a long title, and a controlled accordion. */
@Composable
fun AccordionStates() {
    BtStackLayout {
        StatesSection("Closed header at rest, hovered (no hover style in bundle.css), keyboard focus (forced)") {
            listOf("rest" to ForcedState.Rest, "hover" to ForcedState.Hover, "focus" to ForcedState.Focus).forEach { (name, state) ->
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                    BtText(name, Modifier.width(labelWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
                    Accordion(
                        listOf(AccordionItem("b", "Do you deliver source code?", "Yes, under a source licence.", interactionSource = rememberForcedInteraction(state))),
                        Modifier.width(640.dp),
                    )
                }
            }
        }
        StatesSection("Every section open (− icons)") {
            Accordion(faq.map { AccordionItem(it.id, it.title, defaultOpen = true, content = it.content) })
        }
        StatesSection("Every section closed (+ icons)") {
            Accordion(faq.map { AccordionItem(it.id, it.title, defaultOpen = false, content = it.content) })
        }
        StatesSection("Rich content: a link and a button inside a body; a title that wraps") {
            Accordion(
                listOf(
                    AccordionItem("r", { BtText("Where are the datasheets?") }, defaultOpen = true) {
                        Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                            BtText("Each IP core ships with a datasheet and an integration guide.")
                            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                                Link("Browse datasheets", href = "#")
                                Button("Request access", {})
                            }
                        }
                    },
                    AccordionItem(
                        "l",
                        "Can a licence cover several products, several sites and several generations of the same device family at once?",
                        "Yes: one licence names every product, site and device family it covers.",
                    ),
                ),
                Modifier.width(560.dp),
            )
        }
        StatesSection("Controlled: the owner holds the open set") {
            var open by remember { mutableStateOf(setOf("c")) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.Top) {
                Accordion(faq, Modifier.width(560.dp), expandedIds = open, onExpandedChange = { open = it })
                BtText("expandedIds = ${open.sorted()}", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
