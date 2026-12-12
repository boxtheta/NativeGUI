package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.Gauge
import org.boxtheta.ui.components.GaugeSize
import org.boxtheta.ui.components.GaugeSweep
import org.boxtheta.ui.components.GaugeZone
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import kotlin.random.Random

val GaugePage = GalleryPage(
    name = "Gauge",
    reference = { GaugeReference() },
    states = { GaugeStates() },
)

private val railZones = listOf(
    GaugeZone(3.0, 3.135, Status.Fault),
    GaugeZone(3.135, 3.2, Status.Caution),
    GaugeZone(3.4, 3.465, Status.Caution),
    GaugeZone(3.465, 3.6, Status.Fault),
)
private val tjZones = listOf(GaugeZone(85.0, 100.0, Status.Caution), GaugeZone(100.0, 125.0, Status.Fault))
private val deadlineZones = listOf(GaugeZone(0.0, 0.5, Status.Fault), GaugeZone(0.5, 1.0, Status.Caution))

/** The preview's `row`: `display: flex; flex-wrap: wrap; gap: 32px; align-items: flex-start`. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GaugeRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(BtSpace.space8), verticalArrangement = Arrangement.spacedBy(BtSpace.space8)) { content() }
}

/**
 * design-system/components/Gauge/preview.html, instance for instance (a grid of two rows, `gap: 32px`). Like the
 * preview, the bus load wanders every 1.4 s unless motion is reduced; headless renders hold 61.4 as the
 * reference capture does.
 */
@Composable
fun GaugeReference() {
    var load by remember { mutableDoubleStateOf(61.4) }
    if (!Bt.reducedMotion && !LocalBtFrozenAnimations.current) {
        LaunchedEffect(Unit) {
            while (true) {
                delay(1400)
                load = (load + (Random.nextDouble() - 0.5) * 9).coerceIn(35.0, 88.0)
            }
        }
    }
    BtStackLayout {
        Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space8)) {
            GaugeRow {
                Gauge("CAN0 bus load", value = load, valueText = String.format(java.util.Locale.ROOT, "%.1f", load), unit = "%", ticks = 10, live = true, detail = "500 kbit/s · 1 s window")
                Gauge(
                    "VDD 3V3 rail", value = 3.312, valueText = "3.312", unit = "V", min = 3.0, max = 3.6, minText = "3.0",
                    zones = railZones, target = 3.3, ticks = 6, state = Status.Nominal, detail = "tolerance ± 5 %",
                )
                Gauge("Junction temp", value = 91.5, valueText = "91.5", unit = "°C", min = -40.0, max = 125.0, zones = tjZones, detail = "limit 100.0 °C")
                Gauge("Fan 2 speed", min = 0.0, max = 6000.0, maxText = "6 000", unit = "rpm", state = Status.Standby, detail = "no tach signal")
                Gauge("Coolant pump", critical = true, min = 0.0, max = 6000.0, maxText = "6 000", unit = "rpm", detail = "last 4 210 rpm · 14:02:11Z")
                Gauge(
                    "VDD 1V8 monitor", critical = true, acknowledged = true, min = 1.6, max = 2.0, minText = "1.6", maxText = "2.0",
                    unit = "V", detail = "ack 14:03:40Z",
                )
            }
            GaugeRow {
                Gauge("CPU load, core 0", sweep = GaugeSweep.Half, value = 38.2, valueText = "38.2", unit = "%", ticks = 4)
                Gauge(
                    "Deadline margin", sweep = GaugeSweep.Half, value = 0.31, valueText = "0.31", unit = "ms", min = 0.0, max = 5.0,
                    maxText = "5.00", zones = deadlineZones, detail = "budget 5.00 ms",
                )
                Gauge("Heap", size = GaugeSize.Sm, value = 72.0, unit = "%")
                Gauge("Stack", size = GaugeSize.Sm, sweep = GaugeSweep.Half, value = 41.0, unit = "%")
            }
        }
    }
}

/** Every size in both sweeps, every state, live, target, range off, no reading, and the critical-sensor cycle. */
@Composable
fun GaugeStates() {
    BtStackLayout {
        StatesSection("Sizes sm · md · lg, 270° and 180°") {
            GaugeRow {
                GaugeSize.entries.forEach { s -> Gauge("Load ${s.name.lowercase()}", size = s, value = 64.0, unit = "%", ticks = 4) }
                GaugeSize.entries.forEach { s -> Gauge("Load ${s.name.lowercase()}", size = s, sweep = GaugeSweep.Half, value = 64.0, unit = "%", ticks = 4) }
            }
        }
        StatesSection("States: nominal · caution · fault · standby · info · zone-derived · live (state wins over live)") {
            GaugeRow {
                Status.entries.forEach { st -> Gauge(st.word, value = 55.0, unit = "%", state = st) }
                Gauge("From zone", value = 92.0, unit = "°C", zones = listOf(GaugeZone(60.0, 90.0, Status.Nominal), GaugeZone(90.0, 100.0, Status.Caution)))
                Gauge("Live + caution", value = 81.0, unit = "%", live = true, state = Status.Caution)
            }
        }
        StatesSection("Target, no range figures, large ticks, clamped values") {
            GaugeRow {
                Gauge("Set point", value = 47.0, unit = "°C", target = 50.0, ticks = 5)
                Gauge("No range", value = 30.0, unit = "%", showRange = false)
                Gauge("Over max", value = 140.0, valueText = "140", unit = "%")
                Gauge("Under min", value = -5.0, valueText = "−5", unit = "%")
                Gauge("Lg zones", size = GaugeSize.Lg, value = 3.33, valueText = "3.330", unit = "V", min = 3.0, max = 3.6, minText = "3.0", zones = railZones, target = 3.3, ticks = 6)
            }
        }
        StatesSection("No reading · lost critical sensor (blinks; reduced motion holds !) · state override · acknowledged") {
            var ack by remember { mutableStateOf(false) }
            GaugeRow {
                Gauge("No reading", unit = "rpm")
                Gauge("Lost, sm", size = GaugeSize.Sm, critical = true, unit = "V")
                Gauge("Lost, half", sweep = GaugeSweep.Half, critical = true, unit = "V")
                Gauge("Lost, lg", size = GaugeSize.Lg, critical = true, unit = "V", acknowledged = ack, detail = if (ack) "ack 14:03:40Z" else "not acknowledged")
                Gauge("Lost, standby", critical = true, state = Status.Standby, unit = "rpm", detail = "state overrides the pill")
            }
            Button(if (ack) "Clear acknowledgement" else "Acknowledge", { ack = !ack })
        }
    }
}
