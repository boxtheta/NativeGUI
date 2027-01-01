package org.boxtheta.ui.charts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.charts.ChartFixtures.BLOCK
import org.boxtheta.ui.charts.ChartFixtures.FILE
import org.boxtheta.ui.components.Status
import kotlin.test.Test

/** Draws the charts in their states, in both themes, for looking at: build/test-renders. */
class StackRenderTest {
    private fun bytes(state: ChartState = ChartState(0.0..FILE), findings: List<ChartFinding> = ChartFixtures.findings, gaps: List<ChartGap> = emptyList(), status: ChartStatus = ChartStatus.Ready): @Composable (Modifier) -> Unit = { m ->
        ChartStack(state, ChartAxis.address(), m, findings = findings, gaps = gaps, status = status) {
            lines("Kinds of bytes", ChartFixtures.kinds, ChartAxis.percent(), stacked = true)
            lines("Entropy", listOf(ChartFixtures.entropySeries), ChartAxis.linear(0.0..1.0))
        }
    }

    @Test fun stack() = shot("stack", 900.dp, 380.dp, content = bytes())

    @Test fun stackWithMarkerRangeAndPointer() =
        shot("stack-marked", 900.dp, 380.dp, Offset(700f, 300f), bytes(ChartState(0.0..FILE, marker = 1900.0 * BLOCK, range = 1900.0 * BLOCK..2700.0 * BLOCK - 1)))

    @Test fun zoomed() = shot("stack-zoomed", 900.dp, 380.dp, Offset(420f, 290f), bytes(ChartState(0.0..FILE).also { it.visible = 1850.0 * BLOCK..1960.0 * BLOCK }))

    @Test fun narrow() = shot("stack-narrow", 300.dp, 380.dp, content = bytes(ChartState(0.0..FILE, marker = 2000.0 * BLOCK)))

    @Test fun gapsAndWorking() = shot(
        "stack-working", 900.dp, 380.dp,
        content = { m ->
            val upTo = 2600
            ChartStack(ChartState(0.0..FILE), ChartAxis.address(), m, gaps = listOf(ChartGap(600.0 * BLOCK, 900.0 * BLOCK)), status = ChartStatus.Working(upTo / ChartFixtures.BLOCKS.toDouble())) {
                lines("Entropy", listOf(ChartSeries.even("Entropy", ChartFixtures.entropy.copyOf().also { it.fill(Float.NaN, 600, 900) }, step = BLOCK.toDouble(), count = upTo)), ChartAxis.linear(0.0..1.0))
            }
        },
    )

    @Test fun curves() = shot("curves", 640.dp, 320.dp) { LineChart("Ignition advance", ChartFixtures.curves, ChartFixtures.speed, it, ChartFixtures.advance) }

    @Test fun curvesWithMarkerAndPointer() = shot("curves-marked", 640.dp, 320.dp, Offset(250f, 150f)) {
        LineChart("Ignition advance", ChartFixtures.curves, ChartFixtures.speed, it, ChartFixtures.advance, rememberChartState(600.0..6500.0, marker = 4000.0))
    }

    @Test fun curvesInANarrowPanel() = shot("curves-narrow", 260.dp, 240.dp, Offset(120f, 110f)) { LineChart("Ignition advance", ChartFixtures.curves, ChartFixtures.speed, it, ChartFixtures.advance) }

    @Test fun rightToLeft() = shot("curves-rtl", 640.dp, 320.dp, Offset(250f, 150f)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            LineChart("Ignition advance", ChartFixtures.curves, ChartFixtures.speed, it, ChartFixtures.advance, rememberChartState(600.0..6500.0, marker = 4000.0))
        }
    }

    @Test fun logarithmic() = shot("logarithmic", 640.dp, 260.dp) {
        val x = DoubleArray(60) { i -> 0.5 + i * 2.0 }
        LineChart(
            "Noise", listOf(ChartSeries.table("Sensor", x, DoubleArray(60) { i -> 4000 / x[i] + 0.4 }, points = false), ChartSeries.table("Limit", doubleArrayOf(0.5, 118.5), doubleArrayOf(20.0, 20.0), points = false, dashed = true)),
            ChartAxis.linear(title = "Frequency", unit = "Hz"), it, ChartAxis.logarithmic(unit = "µV"),
        )
    }

    @Test fun steps() = shot("steps", 480.dp, 220.dp, Offset(200f, 90f)) {
        LineChart("Idle speed target", listOf(ChartSeries.table("Target", doubleArrayOf(-30.0, 0.0, 20.0, 60.0, 90.0, 120.0), doubleArrayOf(1300.0, 1150.0, 1000.0, 850.0, 800.0, 800.0), ChartLine.Steps, fill = true)), ChartAxis.linear(title = "Coolant", unit = "°C"), it, ChartAxis.linear(unit = "rpm"))
    }

    @Test fun tones() = shot("tones", 640.dp, 220.dp, Offset(330f, 100f)) {
        ChartStack(rememberChartState(0.0..100.0, marker = 20.0), ChartAxis.linear(title = "Time", unit = "s"), it, findings = listOf(
            ChartFinding(8.0, "Started", state = Status.Nominal), ChartFinding(52.0, "Voltage low", state = Status.Caution),
            ChartFinding(54.0, "Reset", state = Status.Fault), ChartFinding(70.0, "Limp mode", to = 92.0, state = Status.Fault))) {
            lines("Battery", listOf(ChartSeries.even("Voltage", FloatArray(1000) { i -> if (i in 500..560) 9.2f else 13.8f + (i * 37 % 11) / 40f }, step = 0.1)), ChartAxis.linear(unit = "V"))
        }
    }

    @Test fun empty() = shot("empty", 480.dp, 200.dp) { LineChart("Entropy", emptyList(), ChartAxis.address(), it, ChartAxis.linear(0.0..1.0), rememberChartState(0.0..65536.0), emptyText = "No data: the file is empty") }

    @Test fun failed() = shot("failed", 480.dp, 200.dp) { LineChart("Entropy", emptyList(), ChartAxis.address(), it, status = ChartStatus.Failed("Entropy could not be worked out", "The file was changed while it was read. Run the analysis again.")) }

    @Test fun disabled() = shot("disabled", 640.dp, 320.dp, Offset(250f, 150f)) { LineChart("Ignition advance", ChartFixtures.curves, ChartFixtures.speed, it, ChartFixtures.advance, enabled = false) }
}
