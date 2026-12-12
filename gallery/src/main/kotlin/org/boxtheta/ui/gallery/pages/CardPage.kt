package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Card
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.components.Tag
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val CardPage = GalleryPage(
    name = "Card",
    reference = { CardReference() },
    states = { CardStates() },
)

/**
 * design-system/components/Card/preview.html, instance for instance: a grid of
 * `repeat(auto-fit, minmax(240px, 1fr))` with `gap: 16px` (three equal columns at 1000 px), each row one height.
 */
@Composable
fun CardReference() {
    BtStackLayout {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
            Card(
                "Scatter-gather DMA between AXI4-Stream and AXI4. 452 MHz on UltraScale+ -2.",
                Modifier.weight(1f).fillMaxHeight(),
                eyebrow = "Data movement",
                title = "Stream DMA engine",
                href = "#",
                footer = {
                    Tag("AXI4-Stream")
                    Tag("SystemVerilog")
                },
            )
            Card(
                "IEEE 802.3 MAC with 64-bit datapath and PTP timestamping.",
                Modifier.weight(1f).fillMaxHeight(),
                eyebrow = "Interfaces",
                title = "10G Ethernet MAC",
                href = "#",
                footer = { StatusPill(Status.Caution, text = "In review") },
            )
            Card(
                "Deterministic scheduler with watchdog supervision. Safe state within 50 ms of a fault.",
                Modifier.weight(1f).fillMaxHeight(),
                eyebrow = "Software",
                title = "Fail-safe node runtime",
                href = "#",
                footer = {
                    Tag("Rust")
                    Tag("Zephyr RTOS")
                },
            )
        }
    }
}

/** A linked card at rest, hovered and keyboard-focused; a card without a link; partial cards; custom content. */
@Composable
fun CardStates() {
    BtStackLayout {
        StatesSection("Linked card at rest, hovered, keyboard focus (forced)") {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                listOf(ForcedState.Rest, ForcedState.Hover, ForcedState.Focus).forEachIndexed { i, state ->
                    Card(
                        "IEEE 802.3 MAC with 64-bit datapath and PTP timestamping.",
                        Modifier.weight(1f).fillMaxHeight(),
                        eyebrow = listOf("Rest", "Hover", "Focus")[i],
                        title = "10G Ethernet MAC",
                        href = "#",
                        interactionSource = rememberForcedInteraction(state),
                        footer = { StatusPill(Status.Nominal, text = "Released") },
                    )
                }
            }
        }
        StatesSection("Without a link (an article: no arrow, no hover; the footer keeps its own Tab stops)") {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                Card(
                    "Measured at 25 °C, 10 000 cycles, worst-case load.",
                    Modifier.weight(1f).fillMaxHeight(),
                    eyebrow = "BT-DS-0001",
                    title = "Characterisation",
                    footer = {
                        Button("Download", {}, size = ButtonSize.Sm)
                        Tag("PDF")
                    },
                )
                Card("A card with a body only: no eyebrow, title or footer.", Modifier.weight(1f).fillMaxHeight())
                Card(Modifier.weight(1f).fillMaxHeight(), eyebrow = "Software", title = "Title and eyebrow only", href = "#")
            }
        }
        StatesSection("Custom body content and a long title that wraps with its arrow") {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
                Card(Modifier.weight(1f).fillMaxHeight(), eyebrow = "Readout", title = "Fmax", href = "#") {
                    BtText("452 MHz", style = Bt.type.dataLg, color = Bt.colors.ink)
                }
                Card(
                    "Two clock domains, one reset tree.",
                    Modifier.weight(1f).fillMaxHeight(),
                    eyebrow = "Interfaces",
                    title = "Dual-clock asynchronous FIFO with gray-coded pointers",
                    href = "#",
                )
                Card("An empty third column keeps the grid at three.", Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}
