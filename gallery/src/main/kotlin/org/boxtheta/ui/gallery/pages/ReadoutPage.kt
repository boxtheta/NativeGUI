package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Readout
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val ReadoutPage = GalleryPage(
    name = "Readout",
    reference = { ReadoutReference() },
    states = { ReadoutStates() },
)

/**
 * design-system/components/Readout/preview.html, instance for instance: a grid of
 * `repeat(auto-fit, minmax(200px, 1fr))` with `gap: 16px`; three tiles share the 968px row equally.
 */
@Composable
fun ReadoutReference() {
    BtStackLayout {
        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4)) {
            Readout("Fmax, post-route", "452.3", Modifier.weight(1f), unit = "MHz", state = Status.Nominal, live = true, detail = "target 450.0 · WNS +0.112 ns")
            Readout("LUT utilization", "71.5", Modifier.weight(1f), unit = "%", state = Status.Caution, detail = "budget 75.0 %")
            Readout("Failing tests", "3", Modifier.weight(1f), unit = "of 212", state = Status.Fault, detail = "regression #1284 · 2026-09-23T02:00Z")
        }
    }
}

private val tile = 240.dp

/** Every state, no state, live, without unit or detail, and a long label next to a pill. */
@Composable
fun ReadoutStates() {
    BtStackLayout {
        StatesSection("Every state (standby, info) · no state · live") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Readout("Fan 2", "—", Modifier.width(tile), unit = "rpm", state = Status.Standby, detail = "no tach signal")
                Readout("Sync", "87", Modifier.width(tile), unit = "%", state = Status.Info, detail = "12 of 14 blocks")
                Readout("Coverage", "98.7", Modifier.width(tile), unit = "%", detail = "line + toggle")
                Readout("Bus load", "61.4", Modifier.width(tile), unit = "%", live = true)
            }
        }
        StatesSection("Value only · long label beside a pill") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space4), verticalAlignment = Alignment.Top) {
                Readout("Seed", "42", Modifier.width(tile))
                Readout("Worst negative slack, setup, all corners", "+0.112", Modifier.width(tile), unit = "ns", state = Status.Nominal)
            }
        }
    }
}
