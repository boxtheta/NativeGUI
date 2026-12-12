package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ProgressTone
import org.boxtheta.ui.components.RingGauge
import org.boxtheta.ui.components.RingGaugeSize
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.StatusPill
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.BtSpace

val RingGaugePage = GalleryPage(
    name = "RingGauge",
    reference = { RingGaugeReference() },
    states = { RingGaugeStates() },
)

/** The preview's `row`: `display: flex; flex-wrap: wrap; gap: 32px; align-items: center`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RingRow(content: @Composable () -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space8),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space8),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** design-system/components/RingGauge/preview.html, instance for instance: a grid of three rows, `gap: 24px`. */
@Composable
fun RingGaugeReference() {
    BtStackLayout {
        Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
            RingRow {
                RingGauge(1820.0, max = 2400.0, size = RingGaugeSize.Lg, label = "LUT utilization", valueText = "1 820 / 2 400")
                RingGauge(96.4, size = RingGaugeSize.Lg, label = "Line coverage", valueText = "96.4 %", tone = ProgressTone.Nominal)
                RingGauge(23.0, max = 24.0, size = RingGaugeSize.Lg, label = "BRAM", valueText = "23 / 24 blocks", tone = ProgressTone.Caution)
            }
            RingRow {
                RingGauge(412.0, max = 1024.0, label = "Stack high-water", valueText = "412 / 1 024 B")
                RingGauge(98.7, label = "Flash", valueText = "98.7 %", tone = ProgressTone.Fault)
                RingGauge(64.0)
            }
            RingRow {
                RingGauge(18.5, size = RingGaugeSize.Sm, label = "node 0x12")
                RingGauge(71.5, size = RingGaugeSize.Sm, label = "node 0x1A", tone = ProgressTone.Caution)
                RingGauge(42.0, size = RingGaugeSize.Sm)
                RingGauge(size = RingGaugeSize.Sm, label = "node 0x21")
            }
        }
    }
}

/** Sizes, tones, the ends of the range, no reading, showValue = false, a pill beside the ring, and the value transition. */
@Composable
fun RingGaugeStates() {
    BtStackLayout {
        StatesSection("Sizes sm · md · lg, with and without label") {
            RingRow {
                RingGaugeSize.entries.forEach { s -> RingGauge(64.0, size = s, label = "Load ${s.name.lowercase()}") }
                RingGaugeSize.entries.forEach { s -> RingGauge(64.0, size = s) }
            }
        }
        StatesSection("Tone: none (ink), nominal, caution, fault") {
            RingRow {
                RingGauge(58.0, size = RingGaugeSize.Lg, label = "No tone")
                ProgressTone.entries.forEach { t -> RingGauge(58.0, size = RingGaugeSize.Lg, label = t.name, tone = t) }
            }
        }
        StatesSection("0, 0.4 (rounds to 0), 50, 99.6 (rounds to 100), 100, over max (clamped)") {
            RingRow {
                listOf(0.0, 0.4, 50.0, 99.6, 100.0).forEach { v -> RingGauge(v, size = RingGaugeSize.Lg, label = "value $v") }
                RingGauge(130.0, size = RingGaugeSize.Lg, label = "Over", valueText = "130 / 100")
            }
        }
        StatesSection("No reading (dash) · showValue = false · valueText only · custom max") {
            RingRow {
                RingGauge(label = "No reading", size = RingGaugeSize.Lg)
                RingGauge(label = "No reading")
                RingGauge(71.0, label = "Value hidden", showValue = false)
                RingGauge(71.0, size = RingGaugeSize.Sm, label = "Value hidden", showValue = false)
                RingGauge(3.0, max = 8.0, valueText = "3 / 8 seeds")
            }
        }
        StatesSection("Tone is not a status: a StatusPill in the same row") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                RingGauge(98.7, label = "Flash", valueText = "98.7 %", tone = ProgressTone.Fault)
                StatusPill(Status.Fault, text = "Full")
            }
        }
        StatesSection("Value change: the band moves over 160 ms, linearly (window only)") {
            var v by remember { mutableDoubleStateOf(20.0) }
            RingGauge(v, size = RingGaugeSize.Lg, label = "Bus load")
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Button("−20", { v = (v - 20.0).coerceAtLeast(0.0) })
                Button("+20", { v = (v + 20.0).coerceAtMost(100.0) })
            }
        }
    }
}
