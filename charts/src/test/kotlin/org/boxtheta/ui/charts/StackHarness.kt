@file:OptIn(ExperimentalTestApi::class)

package org.boxtheta.ui.charts

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onNodeWithTag
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtPlatform
import androidx.compose.ui.input.key.Key
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp

/** Two charts of a thousand values over 0 to 1000, between two buttons, and a list of what they called. */
internal class StackHarness(
    val state: ChartState = ChartState(0.0..1000.0),
    val axis: ChartAxis = ChartAxis.linear(),
    var findings: List<ChartFinding> = emptyList(),
    series: ChartSeries = ChartSeries.even("Ramp", FloatArray(1000) { it / 1000f }),
) {
    var series by mutableStateOf(series)
    val events = mutableListOf<String>()
    var enabled by mutableStateOf(true)
    var there by mutableStateOf(true)
    var menu: Offset? = null

    /** What the application does when a range is chosen: nothing, unless a test says otherwise. */
    var onRange: (ClosedFloatingPointRange<Double>?) -> Unit = {}
    lateinit var ink: ChartInk
    private val second = ChartSeries.even("Half", FloatArray(1000) { 0.5f })
    private val only: Boolean get() = series.data is SeriesData.Table
    private val y = ChartAxis.linear(0.0..1.0)

    fun show(test: ComposeUiTest) = test.setBtContent {
        ink = rememberChartInk()
        Column {
            Button("Before", {}, Modifier.testTag("before"))
            if (there) ChartStack(
                state, axis, Modifier.testTag("chart").size(WIDTH.dp, HEIGHT.dp), findings = findings, enabled = enabled,
                onMarkerMove = { at, dragging -> events += "marker ${ChartNumbers.decimal(at, 1)}${if (dragging) "…" else ""}" },
                onRangeChosen = { r -> onRange(r); events += r?.let { "range ${ChartNumbers.decimal(it.start, 1)} ${ChartNumbers.decimal(it.endInclusive, 1)}" } ?: "no range" },
                onOpen = { at -> events += "open ${ChartNumbers.decimal(at, 1)}" },
                onContextMenu = { at, chart, position -> events += "menu ${ChartNumbers.decimal(at, 1)} $chart"; menu = position },
            ) {
                lines("Values", listOf(series), y)
                if (!only) lines("Others", listOf(second), y)
            }
            Button("After", {}, Modifier.testTag("after"))
        }
    }

    val layout: StackLayout
        get() {
            val plots = listOfNotNull(Plot("Values", y, listOf(series), 1f, false, false), if (only) null else Plot("Others", y, listOf(second), 1f, false, false))
            return StackLayout.of(Size(WIDTH, HEIGHT), plots, axis, ink, state.marker != null, findings.isNotEmpty())
        }

    /** Where [at] is in the chart, in its upper part or, with [row], in the chart below it. */
    fun at(at: Double, row: Int = 0): Offset = layout.let { l ->
        val v = state.visible
        Offset(l.left + ((at - v.start) / (v.endInclusive - v.start) * l.columns).toFloat(), l.boxes[row].let { (it.top + it.bottom) / 2 })
    }

    companion object {
        const val WIDTH = 640f
        const val HEIGHT = 260f
        val primary = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft
    }
}

internal fun ComposeUiTest.chart(): SemanticsNodeInteraction = onNodeWithTag("chart")

internal fun SemanticsNodeInteraction.said(): String = fetchSemanticsNode().config[SemanticsProperties.StateDescription]

/** Within [by] of [expected]: a place of the pointer is exact to a pixel. */
internal fun near(expected: Double, is_: Double?, by: Double = 2.0) {
    if (is_ == null || kotlin.math.abs(expected - is_) > by) throw AssertionError("expected about $expected, not $is_")
}
