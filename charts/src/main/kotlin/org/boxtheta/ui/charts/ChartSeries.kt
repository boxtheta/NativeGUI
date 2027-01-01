package org.boxtheta.ui.charts

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.theme.BtColors

/** How a line goes from one value of a table to the next. */
public enum class ChartLine {
    /** Straight to it. */
    Straight,

    /** The value holds until the next one: a step. */
    Steps,
}

/** The colours of series, from the theme. A series without one takes the next in this order. */
public enum class ChartColor {
    Series1, Series2, Series3, Series4,

    /** Grey: for what is not to stand out, and for a fifth series. */
    Neutral;

    internal fun of(c: BtColors): Color = when (this) {
        Series1 -> c.series1
        Series2 -> c.series2
        Series3 -> c.series3
        Series4 -> c.series4
        Neutral -> c.inkFaint
    }
}

/**
 * The lowest, the highest and the mean value in each column of pixels: what a [ColumnSource] fills in. A column without a
 * value is NaN in all three, as every one is at the start.
 */
public class ChartColumns(public val size: Int) {
    public val low: FloatArray = FloatArray(size) { Float.NaN }
    public val high: FloatArray = FloatArray(size) { Float.NaN }
    public val mean: FloatArray = FloatArray(size) { Float.NaN }
}

/**
 * Values that the application reduces itself, for more of them than fit into an array or for values it keeps in another
 * form. [read] is called on the UI thread whenever another part is to be seen, and for a single column wherever a value is
 * to be said, so it must answer at once.
 */
public fun interface ColumnSource {
    /**
     * Fills [into]: its columns lie evenly from [from] to [to] on the x axis. They may reach beyond the last value; what has
     * no value is left as it is.
     */
    public fun read(from: Double, to: Double, into: ChartColumns)
}

/**
 * One line of a chart, with its [name] for the legend, the box at the pointer and the screen reader. Values never change
 * inside a series: for new ones the application passes a new series (it may keep its array; see [even]).
 *
 * At most five series are told apart by their colours. From the sixth on the colours come again, dashed; two charts one
 * above the other are easier to read by then.
 */
@Immutable
public class ChartSeries private constructor(
    public val name: String,
    internal val data: SeriesData,
    internal val color: ChartColor?,
    internal val points: Boolean,
    internal val fill: Boolean,
    internal val dashed: Boolean,
    internal val format: ((Double) -> String)?,
) {
    /** The same arrays with the same options: an application may make its series anew each time it draws. */
    override fun equals(other: Any?): Boolean = other is ChartSeries && name == other.name && data == other.data && color == other.color &&
        points == other.points && fill == other.fill && dashed == other.dashed && format == other.format

    override fun hashCode(): Int = 31 * name.hashCode() + data.hashCode()

    public companion object {
        /**
         * Values at even steps: `values[i]` holds from `start + i * step` until the next one. Of many that share a column
         * of pixels the mean is drawn, and behind it a band from the lowest to the highest, so that no peak is lost.
         * NaN is a gap, and so is anything infinite.
         *
         * [count]: how many of [values] there are yet. While they are still being worked out, the application passes a new
         * series with the same array and a larger [count]; an axis that goes by its series reaches to the end of the array
         * from the beginning. Arrays are told apart by what they are, not by what is in them: for other values the
         * application passes another one.
         */
        public fun even(
            name: String,
            values: FloatArray,
            start: Double = 0.0,
            step: Double = 1.0,
            count: Int = values.size,
            color: ChartColor? = null,
            fill: Boolean = false,
            dashed: Boolean = false,
            format: ((Double) -> String)? = null,
        ): ChartSeries {
            require(step > 0.0 && step.isFinite() && start.isFinite()) { "values from $start in steps of $step" }
            require(count in 0..values.size) { "$count of ${values.size} values" }
            return ChartSeries(name, SeriesData.Even(values, start, step, count), color, false, fill, dashed, format)
        }

        /**
         * A table with an axis of its own: the value [y]`[i]` at [x]`[i]`, which rise from one to the next. [points] marks
         * each with a small shape, another for each series.
         */
        public fun table(
            name: String,
            x: DoubleArray,
            y: DoubleArray,
            line: ChartLine = ChartLine.Straight,
            points: Boolean = line == ChartLine.Straight,
            color: ChartColor? = null,
            fill: Boolean = false,
            dashed: Boolean = false,
            format: ((Double) -> String)? = null,
        ): ChartSeries {
            require(x.size == y.size) { "${x.size} places and ${y.size} values" }
            for (i in 1 until x.size) require(x[i] > x[i - 1]) { "the places of a table rise, but ${x[i]} follows ${x[i - 1]}" }
            return ChartSeries(name, SeriesData.Table(x, y, line), color, points, fill, dashed, format)
        }

        /**
         * Values that [source] reduces to columns when they are to be seen. [step]: how far apart its values lie. [extent]:
         * where on the x axis they begin and end, for a [LineChart] without a state of its own. [bounds]: their lowest and
         * highest value, or a y axis needs a range. A logarithmic one begins at the lowest, or three decades below the
         * highest when that is not above 0.
         */
        public fun columns(
            name: String,
            source: ColumnSource,
            step: Double = 1.0,
            extent: ClosedFloatingPointRange<Double>? = null,
            bounds: ClosedFloatingPointRange<Double>? = null,
            color: ChartColor? = null,
            fill: Boolean = false,
            dashed: Boolean = false,
            format: ((Double) -> String)? = null,
        ): ChartSeries {
            require(step > 0.0 && step.isFinite()) { "the step between values is $step" }
            require(extent == null || extent.start < extent.endInclusive) { "values need some length of the axis, not $extent" }
            require(bounds == null || bounds.start <= bounds.endInclusive) { "values from ${bounds?.start} to ${bounds?.endInclusive}" }
            return ChartSeries(name, SeriesData.Source(source, step, extent, bounds), color, false, fill, dashed, format)
        }
    }
}

/**
 * A mark that something was found: at one place, or from [at] to [to] as a band. [name] says what ("Large entropy drop"):
 * it stands over the charts where there is room, and in the box at the pointer. [state] gives it a sign and a colour.
 */
@Immutable
public data class ChartFinding(val at: Double, val name: String, val to: Double? = null, val state: Status? = null) {
    init {
        require(to == null || to >= at) { "a finding from $at to $to" }
    }
}

/** A part of the x axis whose values are missing, hatched, with [name] on it ("Not read" without one). */
@Immutable
public data class ChartGap(val from: Double, val to: Double, val name: String? = null) {
    init {
        require(to >= from) { "a gap from $from to $to" }
    }
}

/** Whether what a chart shows is all there is. */
@Immutable
public sealed interface ChartStatus {
    /** It is. */
    public data object Ready : ChartStatus

    /**
     * Part of it is still being worked out: [done] says how much is there, from 0 to 1. In a chart over an axis that is the
     * part from its beginning, and the rest is hatched.
     */
    public data class Working(val done: Double) : ChartStatus {
        init {
            require(done in 0.0..1.0) { "$done done" }
        }

        /** "42 % done". Whole percents only, and never "100 %" before it is. */
        internal val text: String get() = Texts.charts.working(percent = Texts.charts.percent(n = ChartNumbers.count((done * 100).toLong().coerceAtMost(99))))
    }

    /** There is nothing to show, because it failed: [title] says what, [text] what to do about it. */
    public data class Failed(val title: String, val text: String? = null) : ChartStatus
}
