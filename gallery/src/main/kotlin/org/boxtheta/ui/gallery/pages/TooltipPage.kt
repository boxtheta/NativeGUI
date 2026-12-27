package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Link
import org.boxtheta.ui.components.Tooltip
import org.boxtheta.ui.components.TooltipSide
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val TooltipPage = GalleryPage(
    name = "Tooltip",
    reference = { TooltipReference() },
    states = { TooltipStates() },
    variants = listOf(
        GalleryVariant("Tooltip-narrow", heightDp = 208, widthDp = 160, browserReference = false) { TooltipNarrowWindow() },
        GalleryVariant("Tooltip-low", heightDp = 40, widthDp = 280, browserReference = false) { TooltipLowWindow() },
    ),
)

/** design-system/components/Tooltip/preview.html: a forced-open tooltip on a small Button, in a `40px 16px 8px 140px` padded box. */
@Composable
fun TooltipReference() {
    Box(Modifier.padding(start = 140.dp, top = 40.dp, end = 16.dp, bottom = 8.dp)) {
        Tooltip("Worst negative slack, post-route", open = true) { Button("WNS +0.112 ns", {}, size = ButtonSize.Sm) }
    }
}

/**
 * Both sides forced open, a label long enough to wrap at 240px, line breaks and a word longer than a line, and live
 * ones (window only: hover or Tab to them).
 */
@Composable
fun TooltipStates() {
    BtStackLayout {
        StatesSection("Side: top (default) and bottom, forced open") {
            Row(
                Modifier.padding(top = 32.dp, bottom = 32.dp, start = 64.dp),
                horizontalArrangement = Arrangement.spacedBy(160.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Tooltip("Above the control", open = true) { Button("side = top", {}) }
                Tooltip("Below the control", side = TooltipSide.Bottom, open = true) { Button("side = bottom", {}) }
            }
        }
        StatesSection("A long label wraps at 240px (content box)") {
            Box(Modifier.padding(top = 80.dp, start = 200.dp)) {
                Tooltip("Clock domain crossing between core_clk and axi_clk, synchronised with a two-stage flop chain", open = true) {
                    Button("CDC", {}, size = ButtonSize.Sm)
                }
            }
        }
        StatesSection("A line break starts a new line (the web version makes it a space); a word longer than a line is broken") {
            Row(Modifier.padding(top = 56.dp, start = 64.dp), horizontalArrangement = Arrangement.spacedBy(200.dp)) {
                Tooltip("Unsigned, 32 bits\nBig-endian: 134217728", open = true) { Button("u32", {}, size = ButtonSize.Sm) }
                Tooltip("dma_core.sv\n12 480 bytes\nChanged on disk", open = true) { Button("File", {}, size = ButtonSize.Sm) }
                Tooltip("dma_core_axi_bridge_board_rev_c_timing_closure_signed.bit", open = true) { Button("Name", {}, size = ButtonSize.Sm) }
            }
        }
        StatesSection("Live: hover or Tab to a control; Esc, leaving or blur hides it (not in the headless render)") {
            Row(Modifier.padding(top = BtSpace.space8), horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.CenterVertically) {
                Tooltip("Rerun the last regression") { Button("Rerun", {}) }
                Tooltip("Opens the datasheet", side = TooltipSide.Bottom) { Link("BT-DS-0001", href = null, onClick = {}) }
                Tooltip("Forced closed: never shown", open = false) { Button("open = false", {}) }
            }
            BtText("The tooltip itself is never focusable: Tab goes from one control to the next.", style = Bt.type.bodySm, color = Bt.colors.inkMuted)
        }
    }
}

/** In a window narrower than its 240px a tooltip wraps inside the window, a long word too. */
@Composable
private fun TooltipNarrowWindow() {
    Box(Modifier.padding(start = 16.dp, top = 56.dp)) {
        Tooltip("Unsigned, 16 bits. Big-endian: 2048", open = true) { Button("u16", {}, size = ButtonSize.Sm) }
    }
    Box(Modifier.padding(start = 90.dp, top = 104.dp)) {
        Tooltip("firmware_board_rev_c_signed_release.bin", side = TooltipSide.Bottom, open = true) { Button("Name", {}, size = ButtonSize.Sm) }
    }
}

/** In a window with room neither above nor below it a tooltip lies over its control (which stays hovered and clickable). */
@Composable
private fun TooltipLowWindow() {
    Box(Modifier.padding(start = 16.dp, top = 6.dp)) {
        Tooltip("Rerun the last regression", open = true) { Button("Rerun all of them", {}, size = ButtonSize.Sm) }
    }
}
