package org.boxtheta.ui.charts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.components.ScrollbarSpec
import kotlin.math.floor
import kotlin.math.max

/** One chart of a stack, as the application described it. */
internal data class Plot(
    val title: String,
    val y: ChartAxis,
    val series: List<ChartSeries>,
    val weight: Float,
    val stacked: Boolean,
    val nameLines: Boolean,
) {
    /** The y axis with its range settled by the values, if the application did not. */
    val scale: AxisScale by lazy {
        val bounds = series.mapNotNull { it.data.bounds }
        val high = when {
            bounds.isEmpty() -> Double.NaN
            stacked -> bounds.sumOf { it.endInclusive }
            else -> bounds.maxOf { it.endInclusive }
        }
        val low = when {
            y.logarithmic -> series.mapNotNull { it.data.lowestAboveZero }.minOrNull() ?: Double.NaN
            stacked && bounds.isNotEmpty() -> 0.0
            else -> bounds.minOfOrNull { it.start } ?: Double.NaN
        }
        AxisScale.of(y, low, high)
    }

    /** In capitals, as the design system's labels are, but never the unit: "MV" is not "µV". */
    val heading: String get() = title.uppercase().let { t -> y.unit?.let { Texts.charts.titled(title = t, unit = it) } ?: t }

    fun text(series: ChartSeries, v: Double): String = if (v.isNaN()) ChartNumbers.DASH else series.format?.invoke(v) ?: scale.text(v)

    /** The same with the unit, which a series that writes its values itself has in them already. */
    fun withUnit(series: ChartSeries, v: Double): String = text(series, v).let { if (v.isNaN() || series.format != null) it else ChartNumbers.withUnit(it, y.unit) }
}

/** An entry of a legend: [x] and [line] are its place in the head, [value] where the marker's value goes. */
internal class LegendKey(val series: ChartSeries, val look: SeriesLook, val x: Float, val line: Int, val width: Float, val shown: Boolean)

/** One chart of a stack in its place. */
internal class PlotBox(
    val plot: Plot,
    val looks: List<SeriesLook>,
    val head: Float,
    val top: Float,
    val bottom: Float,
    val keys: List<LegendKey>,
    val steps: List<AxisStep>,
) {
    fun y(v: Double): Float = bottom - plot.scale.place(v).let { if (it.isNaN()) -1.0 else it }.toFloat() * (bottom - top)
}

/** Where everything of a [ChartStack] is, in pixels, for one size of it. */
internal class StackLayout(
    val size: Size,
    val boxes: List<PlotBox>,
    val left: Float,
    val right: Float,
    val lane: Float,
    val namesAtEnds: Boolean,
) {
    /** The columns of pixels the values are reduced to. */
    val columns: Int = max(1, floor(right - left).toInt())
    val width: Float get() = columns.toFloat()
    val base: Float get() = boxes.last().bottom

    fun plotAt(at: Offset): Int = boxes.indexOfFirst { at.x in left - 1..right + 1 && at.y >= it.top - 1 && at.y <= it.bottom + 1 }

    /** Whether [at] is over the charts or between them, where a press takes hold of the marker or begins a range. */
    fun over(at: Offset): Boolean = at.x >= left - 8 && at.x <= right + 8 && at.y >= boxes.first().top - lane && at.y <= base + 1

    companion object {
        fun of(
            size: Size, plots: List<Plot>, x: ChartAxis, ink: ChartInk, marker: Boolean, lane: Boolean,
        ): StackLayout {
            val px = ink::px
            val line = px(ChartSpec.HeadLine)
            val looks = plots.map { p -> p.series.mapIndexed { i, s -> SeriesLook.of(s, i, ink.colors) } }

            // The names at the ends of the lines, if they are asked for and leave enough of the chart.
            val names = plots.filter { it.nameLines && !it.stacked }.flatMap { it.series }.maxOfOrNull { ink.width(it.name, ink.tick) } ?: 0f
            val named = names > 0f && names <= size.width * ChartSpec.MAX_NAMES_SHARE
            val end = if (named) names + 2 * px(ChartSpec.LabelGap) else px(ChartSpec.EndRoom)

            val keys = plots.mapIndexed { i, p -> legend(p, looks[i], size.width, ink, marker, named) }
            val heads = keys.map { k -> (1 + (k.maxOfOrNull { it.line } ?: 0)) * line + px(ChartSpec.HeadGap) }
            val laneHeight = if (lane) px(ChartSpec.Lane) else 0f
            val below = px(ChartSpec.AxisLabels) + (if (x.fullTitle != null) px(ChartSpec.AxisTitle) else 0f) +
                px(ChartSpec.ScrollbarGap) + px(ScrollbarSpec.Thickness)
            val free = (size.height - laneHeight - below - heads.sum() - px(ChartSpec.ChartGap) * (plots.size - 1)).coerceAtLeast(plots.size.toFloat())
            val weights = plots.sumOf { it.weight.toDouble() }.toFloat()

            var y = 0f
            val boxes = plots.mapIndexed { i, p ->
                val head = y
                val top = head + heads[i] + if (i == 0) laneHeight else 0f
                val bottom = top + free * p.weight / weights
                y = bottom + px(ChartSpec.ChartGap)
                PlotBox(p, looks[i], head, top, bottom, keys[i], axisSteps(p.scale, top, bottom, ink))
            }
            val gutter = boxes.flatMap { it.steps }.maxOfOrNull { ink.width(it.text, ink.tick) } ?: 0f
            val left = floor(gutter + px(ChartSpec.LabelGap))
            return StackLayout(size, boxes, left, max(left + 1, size.width - end), laneHeight, named)
        }

        /**
         * The legend beside the title, or on lines of its own under it when it does not fit there. With a [marker] each
         * entry has room for the widest value of its series, so that nothing moves while the marker does.
         */
        private fun legend(p: Plot, looks: List<SeriesLook>, width: Float, ink: ChartInk, marker: Boolean, named: Boolean): List<LegendKey> {
            val px = ink::px
            val single = p.series.size == 1
            // The names at the ends say it all already, until there are values to show.
            if (!marker && (single || (named && p.nameLines))) return emptyList()
            val apart = px(ChartSpec.KeyApart)
            val widths = p.series.map { s ->
                val name = if (single) 0f else keyMark(s, p.stacked, ink) + px(ChartSpec.KeyGap) + ink.width(s.name, ink.name)
                val value = if (!marker) 0f else widestValue(p, s, ink) + if (single) 0f else px(ChartSpec.KeyGap)
                name + value
            }
            var x = ink.width(p.heading, ink.label) + apart
            var line = 0
            if (x + widths.sum() + apart * (widths.size - 1) > width) {
                x = 0f
                line = 1
            }
            return p.series.mapIndexed { i, s ->
                if (x > 0f && x + widths[i] > width) {
                    x = 0f
                    line++
                }
                LegendKey(s, looks[i], x, line, widths[i].coerceAtMost(width), !single).also { x += widths[i] + apart }
            }
        }

        private fun widestValue(p: Plot, s: ChartSeries, ink: ChartInk): Float {
            val b = s.data.bounds
            return listOfNotNull(p.scale.from, p.scale.to, b?.start, b?.endInclusive).maxOf { ink.width(p.text(s, it), ink.name) }
        }

        fun keyMark(s: ChartSeries, stacked: Boolean, ink: ChartInk): Float = ink.px(if (stacked) KEY_AREA else if (s.points) KEY_POINT else KEY_LINE)

        private val KEY_AREA = Dp(9f)
        private val KEY_LINE = Dp(12f)
        private val KEY_POINT = Dp(18f)
    }
}

/** The part of a chart from [from] to [to] pixels. */
internal fun PlotBox.area(from: Float, to: Float): Rect = Rect(from, top, to, bottom)
