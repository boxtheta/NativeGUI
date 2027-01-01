package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.charts.ChartAxis
import org.boxtheta.ui.charts.ChartLine
import org.boxtheta.ui.charts.ChartSeries
import org.boxtheta.ui.charts.ChartStatus
import org.boxtheta.ui.charts.LineChart
import org.boxtheta.ui.charts.rememberChartState
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.BtSpace
import kotlin.random.Random

private const val POINTED_TAG = "line-chart-pointed"

/**
 * LineChart. The design system has no page for charts, so this one and those of the other charts are in
 * [org.boxtheta.ui.gallery.GalleryPages.withoutBrowserReference]; their spec is charts/README.md.
 */
val LineChartPage = GalleryPage(
    name = "LineChart",
    reference = { BtStackLayout { LineChartReference() } },
    states = { LineChartStates() },
    statesInputs = listOf(BtSceneInput.Click(POINTED_TAG)),
)

/** Three curves of a table: every value has a point, and each line its name at its end. */
@Composable
internal fun LineChartReference() {
    LineChart("Ignition advance", ChartExample.curves, ChartExample.speed, Modifier.fillMaxWidth().height(320.dp), ChartExample.advance)
}

@Composable
private fun LineChartStates() {
    BtStackLayout {
        StatesSection("With the marker and the box at the pointer") {
            LineChart(
                "Ignition advance", ChartExample.curves, ChartExample.speed, Modifier.fillMaxWidth().height(280.dp).testTag(POINTED_TAG),
                ChartExample.advance,
            )
        }
        StatesSection("Steps, a dashed limit, a logarithmic axis") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                LineChart(
                    "Idle speed", remember { listOf(ChartSeries.table("Target", doubleArrayOf(-30.0, 0.0, 20.0, 60.0, 90.0, 120.0), doubleArrayOf(1300.0, 1150.0, 1000.0, 850.0, 800.0, 800.0), ChartLine.Steps, fill = true)) },
                    ChartAxis.linear(title = "Coolant", unit = "°C"), Modifier.weight(1f).height(220.dp), ChartAxis.linear(unit = "rpm"),
                )
                LineChart(
                    "Noise", remember { noise() }, ChartAxis.linear(title = "Frequency", unit = "Hz"), Modifier.weight(1f).height(220.dp),
                    ChartAxis.logarithmic(unit = "µV"),
                )
            }
        }
        StatesSection("A million values: the line is the mean, the band behind it the lowest to the highest") {
            LineChart("Vibration", remember { listOf(million()) }, ChartAxis.linear(title = "Time", unit = "s"), Modifier.fillMaxWidth().height(200.dp), ChartAxis.linear(unit = "g"))
        }
        StatesSection("Zoomed in, and a chart that is off") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                LineChart(
                    "Ignition advance", ChartExample.curves, ChartExample.speed, Modifier.weight(1f).height(240.dp), ChartExample.advance,
                    rememberChartState(600.0..6500.0, visible = 1800.0..4200.0),
                )
                LineChart("Ignition advance", ChartExample.curves, ChartExample.speed, Modifier.weight(1f).height(240.dp), ChartExample.advance, enabled = false)
            }
        }
        StatesSection("Nothing to show, and an error") {
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6)) {
                LineChart("Entropy", emptyList(), ChartAxis.address(), Modifier.weight(1f).height(180.dp), ChartAxis.linear(0.0..1.0), rememberChartState(0.0..65536.0), emptyText = "The file is empty")
                LineChart("Entropy", emptyList(), ChartAxis.address(), Modifier.weight(1f).height(180.dp), status = ChartStatus.Failed("Entropy could not be worked out", "The file was changed while it was read. Run the analysis again."))
            }
        }
    }
}

private fun noise(): List<ChartSeries> {
    val x = DoubleArray(60) { 0.5 + it * 2.0 }
    return listOf(
        ChartSeries.table("Sensor", x, DoubleArray(60) { 4000 / x[it] + 0.4 }, points = false),
        ChartSeries.table("Limit", doubleArrayOf(0.5, 118.5), doubleArrayOf(20.0, 20.0), points = false, dashed = true),
    )
}

private fun million(): ChartSeries {
    val r = Random(5)
    return ChartSeries.even("Sensor", FloatArray(1_000_000) { i -> val t = i / 1e6f; (r.nextFloat() - .5f) * (.4f + 3 * t * (1 - t)) + t + if (i in 640_000..640_040) 2.4f else 0f }, step = 1e-4)
}
