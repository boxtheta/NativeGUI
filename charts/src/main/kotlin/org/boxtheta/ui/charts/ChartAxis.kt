package org.boxtheta.ui.charts

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow

/**
 * One axis of a chart: how values are laid along it, where its steps are and how a value is written. The steps are
 * always round, and there are as many of them as have room.
 *
 * [title] stands at the axis, with [unit] behind it ("Engine speed, rpm"). The y axis of a chart needs no title: its
 * unit stands behind the title of the chart.
 */
@Immutable
public class ChartAxis private constructor(
    internal val kind: Kind,
    internal val range: ClosedFloatingPointRange<Double>?,
    public val title: String?,
    public val unit: String?,
    internal val steps: List<Double>?,
    internal val digits: Int?,
    internal val format: ((Double) -> String)?,
) {
    internal enum class Kind { Linear, Logarithmic, Address, Percent }

    internal val logarithmic: Boolean get() = kind == Kind.Logarithmic

    /** The title with its unit, or whichever of them there is. */
    internal val fullTitle: String?
        get() = if (title != null && unit != null) Texts.charts.titled(title = title, unit = unit) else title ?: unit

    override fun equals(other: Any?): Boolean = other is ChartAxis && kind == other.kind && range == other.range && title == other.title &&
        unit == other.unit && steps == other.steps && digits == other.digits && format == other.format

    override fun hashCode(): Int = listOf(kind, range, title, unit).hashCode()

    public companion object {
        /**
         * Numbers, evenly laid. Without a [range] the axis goes from 0, or from the lowest value if that is less, to the
         * round number above the highest. [steps] sets where its steps are, [format] how a value is written.
         */
        public fun linear(
            range: ClosedFloatingPointRange<Double>? = null,
            title: String? = null,
            unit: String? = null,
            steps: List<Double>? = null,
            format: ((Double) -> String)? = null,
        ): ChartAxis {
            require(range == null || range.start < range.endInclusive) { "an axis needs a range of some length, not $range" }
            return ChartAxis(Kind.Linear, range, title, unit, steps, null, format)
        }

        /**
         * Numbers from decade to decade, for counts and gains that lie orders of magnitude apart. It has no place for 0
         * and less: such a value is not drawn. Without a [range] the axis takes the decades its values are in. Only for the
         * y axis: the x axis of these charts is evenly laid.
         */
        public fun logarithmic(
            range: ClosedFloatingPointRange<Double>? = null,
            title: String? = null,
            unit: String? = null,
            format: ((Double) -> String)? = null,
        ): ChartAxis {
            require(range == null || (range.start > 0.0 && range.start < range.endInclusive)) { "a logarithmic axis begins above 0, not $range" }
            return ChartAxis(Kind.Logarithmic, range, title, unit, null, null, format)
        }

        /**
         * Addresses in hexadecimal (`0x0E61400`), with steps at powers of two. [digits]: how many digits at least;
         * without it as many as the last address has.
         */
        public fun address(title: String? = null, digits: Int? = null): ChartAxis = ChartAxis(Kind.Address, null, title, null, null, digits, null)

        /** 0 to 100 percent. The values are given as 0 to 100 too. */
        public fun percent(title: String? = null): ChartAxis = ChartAxis(Kind.Percent, 0.0..100.0, title, "%", null, null, null)
    }
}

/** A [ChartAxis] with its range settled: places on it, its steps, and its values in words. */
internal class AxisScale(val axis: ChartAxis, val from: Double, val to: Double) {
    val span: Double get() = to - from
    private val low = if (axis.logarithmic) log10(from) else from
    private val high = if (axis.logarithmic) log10(to) else to

    /** Where [v] is from the beginning (0) to the end (1) of the axis, also outside of it; NaN if it has no place. */
    fun place(v: Double): Double = when {
        !axis.logarithmic -> (v - low) / (high - low)
        v > 0.0 -> (log10(v) - low) / (high - low)
        else -> Double.NaN
    }

    fun value(place: Double): Double = (low + place * (high - low)).let { if (axis.logarithmic) 10.0.pow(it) else it }

    /** At most [most] pieces between the steps. */
    fun steps(most: Int): List<Double> {
        axis.steps?.let { given -> return given.filter { it in from..to } }
        return when (axis.kind) {
            ChartAxis.Kind.Address -> atLeastTwo(most) { ChartNumbers.binaryStep(span, it) }
            ChartAxis.Kind.Logarithmic -> decades(most)
            else -> {
                // 0 to 1 and 0 to 100 are read in quarters; the round steps would part them into fifths.
                val quarters = listOf(4, 2, 1).firstOrNull { it <= most } ?: 1
                if (from == 0.0 && (to == 1.0 || to == 100.0) && most < TENTHS) (0..quarters).map { to * it / quarters }
                else atLeastTwo(most) { ChartNumbers.roundStep(span, it) }
            }
        }
    }

    /** One step alone says little: where [most] gives no more, the next smaller ones, of which not all may get a label. */
    private fun atLeastTwo(most: Int, step: (Int) -> Double): List<Double> =
        (most..most + 4).asSequence().map { ChartNumbers.multiples(step(it), from, to) }.run { firstOrNull { it.size >= 2 } ?: first() }

    private fun decades(most: Int): List<Double> {
        val first = ceil(low - 1e-9).toInt()
        val last = floor(high + 1e-9).toInt()
        // Zoomed in to less than two decades there is hardly a power of ten to be seen: round numbers then.
        if (last - first < 1) return ChartNumbers.multiples(ChartNumbers.roundStep(span, most), from, to)
        val every = ceil((last - first) / most.coerceAtLeast(1).toDouble()).toInt().coerceAtLeast(1)
        return (first..last step every).map { 10.0.pow(it) }
    }

    /** The labels of the steps [at], all of them together: how much each has to say depends on the others. */
    fun labels(at: List<Double>): List<String> = when {
        axis.format != null -> at.map(axis.format)
        axis.kind == ChartAxis.Kind.Address -> at.map { ChartNumbers.address(it, digits) }
        else -> ChartNumbers.labels(at, short = axis.logarithmic || (max(abs(from), abs(to)) >= SHORT_FROM && at.zipWithNext().all { (a, b) -> b - a >= SHORT_STEP }))
    }

    /** A value on the axis with [decimals] places behind the point: without them, enough to tell it from its neighbours. */
    fun text(v: Double, decimals: Int = if (axis.kind == ChartAxis.Kind.Percent) 1 else ChartNumbers.decimalsFor(span), fixed: Boolean = true): String = axis.format?.invoke(v) ?: when (axis.kind) {
        ChartAxis.Kind.Address -> ChartNumbers.address(v, digits)
        // As exact near its lower end as near its upper one: three digits below 1.
        ChartAxis.Kind.Logarithmic -> ChartNumbers.decimal(v, if (v >= 100) 0 else if (v >= 1 || v <= 0) 2 else 2 - floor(log10(v)).toInt())
        else -> ChartNumbers.decimal(v, decimals, fixed)
    }

    private val digits: Int = axis.digits ?: max(1, to.toLong().toString(16).length)

    internal companion object {
        private const val TENTHS = 10

        /** From where on an axis has its labels in short, if its steps are no closer than this. */
        private const val SHORT_FROM = 1e4
        private const val SHORT_STEP = 100.0

        /** The scale of a y axis for values from [low] to [high] (NaN when there are none); for a logarithmic one [low] is the lowest above 0. */
        fun of(axis: ChartAxis, low: Double, high: Double): AxisScale {
            axis.range?.let { return AxisScale(axis, it.start, it.endInclusive) }
            if (axis.logarithmic) {
                val first = if (low.isNaN() || low <= 0.0) 1.0 else 10.0.pow(floor(log10(low)))
                val last = if (high.isNaN() || high <= 0.0) 10.0 else 10.0.pow(ceil(log10(high)))
                return AxisScale(axis, first, if (last > first) last else first * 10)
            }
            val from = if (low.isNaN()) 0.0 else minOf(0.0, low)
            val to = if (high.isNaN()) 1.0 else maxOf(0.0, high)
            if (from == to) return AxisScale(axis, from, from + 1)
            val step = ChartNumbers.roundStep(to - from, Y_PIECES)
            return AxisScale(axis, floor(from / step + 1e-9) * step + 0.0, ceil(to / step - 1e-9) * step)
        }

        /** Pieces an axis without a range of its own is rounded to. */
        private const val Y_PIECES = 4
    }
}
