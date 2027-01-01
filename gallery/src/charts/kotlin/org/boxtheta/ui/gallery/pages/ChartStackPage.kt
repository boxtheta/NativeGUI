package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.charts.ChartAxis
import org.boxtheta.ui.charts.ChartFinding
import org.boxtheta.ui.charts.ChartGap
import org.boxtheta.ui.charts.ChartSeries
import org.boxtheta.ui.charts.ChartStack
import org.boxtheta.ui.charts.ChartState
import org.boxtheta.ui.charts.ChartStatus
import org.boxtheta.ui.charts.rememberChartState
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

private const val POINTED_TAG = "chart-stack-pointed"

/** On the lower one of the two charts. */
private val Pointed = Offset(560f, 250f)

/** ChartStack: charts one below the other over the same x axis (spec: charts/README.md). */
val ChartStackPage = GalleryPage(
    name = "ChartStack",
    reference = { BtStackLayout { ChartStackReference() } },
    states = { ChartStackStates() },
    statesInputs = listOf(BtSceneInput.Drag(POINTED_TAG, Pointed, Pointed)),
)

/** What a file is made of, over its addresses: kinds of bytes as areas, entropy as a line, and what an analysis found. */
@Composable
internal fun ChartStackReference() {
    FileCharts(rememberChartState(ChartExample.file, marker = 1900 * ChartExample.BLOCK), Modifier.fillMaxWidth().height(380.dp))
}

@Composable
private fun FileCharts(state: ChartState, modifier: Modifier) {
    ChartStack(state, ChartAxis.address(), modifier, label = "File", findings = ChartExample.findings) {
        lines("Kinds of bytes", ChartExample.kinds, ChartAxis.percent(), stacked = true)
        lines("Entropy", listOf(ChartExample.entropySeries), ChartAxis.linear(0.0..1.0))
    }
}

@Composable
private fun ChartStackStates() {
    BtStackLayout {
        StatesSection("A chosen range, and the box at the pointer") {
            val state = rememberChartState(ChartExample.file, range = 1900 * ChartExample.BLOCK..2700 * ChartExample.BLOCK - 1)
            FileCharts(state, Modifier.fillMaxWidth().height(340.dp).testTag(POINTED_TAG))
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space3), verticalAlignment = Alignment.CenterVertically) {
                Button("Zoom to range", { state.range?.let { state.visible = it } }, size = ButtonSize.Sm, enabled = state.range != null)
                Button("Show all", { state.showAll() }, size = ButtonSize.Sm, enabled = state.zoomed)
                BtText(
                    state.range?.let { "0x%X to 0x%X".format(it.start.toLong(), it.endInclusive.toLong()) } ?: "Drag over the charts to choose a range",
                    style = Bt.type.code, color = Bt.colors.inkMuted,
                )
            }
        }
        StatesSection("Zoomed in: every block has its value again") {
            FileCharts(rememberChartState(ChartExample.file, visible = 1850 * ChartExample.BLOCK..1960 * ChartExample.BLOCK), Modifier.fillMaxWidth().height(340.dp))
        }
        StatesSection("Still at work, with a part that could not be read, and in a narrow panel") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                val done = 2600
                val entropy = remember { ChartExample.entropy.copyOf().also { it.fill(Float.NaN, 600, 900) } }
                ChartStack(
                    rememberChartState(ChartExample.file), ChartAxis.address(), Modifier.weight(1f).height(300.dp),
                    gaps = listOf(ChartGap(600 * ChartExample.BLOCK, 900 * ChartExample.BLOCK)), status = ChartStatus.Working(done / ChartExample.BLOCKS.toDouble()),
                ) {
                    lines("Entropy", listOf(ChartSeries.even("Entropy", entropy, step = ChartExample.BLOCK, count = done)), ChartAxis.linear(0.0..1.0))
                }
                FileCharts(rememberChartState(ChartExample.file), Modifier.width(280.dp).height(300.dp))
            }
        }
        StatesSection("Findings with a state") {
            val voltage = remember { FloatArray(1000) { i -> if (i in 500..560) 9.2f else 13.8f + (i * 37 % 11) / 40f } }
            ChartStack(
                rememberChartState(0.0..100.0), ChartAxis.linear(title = "Time", unit = "s"), Modifier.fillMaxWidth().height(220.dp),
                findings = listOf(
                    ChartFinding(8.0, "Started", state = Status.Nominal), ChartFinding(52.0, "Voltage low", state = Status.Caution),
                    ChartFinding(70.0, "Limp mode", to = 92.0, state = Status.Fault),
                ),
            ) {
                lines("Battery", listOf(ChartSeries.even("Voltage", voltage, step = 0.1)), ChartAxis.linear(unit = "V"))
            }
        }
    }
}
