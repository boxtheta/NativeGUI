package org.boxtheta.ui.charts

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.ceil

/** What the bars of a [Histogram], or the columns and rows of a [HeatMap], stand for: their names, and the steps under them. */
@Immutable
public class ChartBins private constructor(
    internal val kind: Kind,
    public val title: String?,
    public val unit: String?,
    private val first: Int = 0,
    private val range: ClosedFloatingPointRange<Double>? = null,
    private val names: List<String>? = null,
    private val format: ((Double) -> String)? = null,
    private val given: Int? = null,
) {
    internal enum class Kind { Bytes, Whole, Even, Named }

    internal val fullTitle: String?
        get() = if (title != null && unit != null) Texts.charts.titled(title = title, unit = unit) else title ?: unit

    /** How many there are, if this says it: otherwise it is as many as there are values. */
    internal val count: Int? get() = when (kind) {
        Kind.Bytes -> BYTES
        Kind.Named -> names!!.size
        else -> given
    }

    /** What bar [i] of [n] stands for: `0x48 'H'`, "1,200 rpm", "0.42 – 0.44". */
    internal fun name(i: Int, n: Int): String = when (kind) {
        Kind.Bytes -> byte(i) + if (i in PRINTED) " '${i.toChar()}'" else ""
        Kind.Whole -> withUnit(value((first + i).toDouble(), 0))
        Kind.Even -> range(i..i, n)
        Kind.Named -> withUnit(names!![i])
    }

    /** The same without its unit, for an axis whose title has it. */
    internal fun short(i: Int, n: Int): String = when (kind) {
        Kind.Named -> names!![i]
        Kind.Whole -> value((first + i).toDouble(), 0)
        else -> name(i, n)
    }

    /** With what it is of: "Engine speed 3,000 rpm". */
    internal fun titled(i: Int, n: Int): String = if (title == null) name(i, n) else Texts.charts.place(title = title, value = name(i, n))

    /** The bars [of] as one range: `0x20 – 0x7E`. */
    internal fun range(of: IntRange, n: Int): String = when {
        kind == Kind.Even -> {
            val r = range!!
            val each = (r.endInclusive - r.start) / n
            val decimals = ChartNumbers.decimalsOf(listOf(r.start, each), each)
            withUnit(Texts.charts.range(from = value(r.start + of.first * each, decimals), to = value(r.start + (of.last + 1) * each, decimals)))
        }
        of.first == of.last -> name(of.first, n)
        kind == Kind.Bytes -> Texts.charts.range(from = byte(of.first), to = byte(of.last))
        kind == Kind.Whole -> withUnit(Texts.charts.range(from = value((first + of.first).toDouble(), 0), to = value((first + of.last).toDouble(), 0)))
        else -> withUnit(Texts.charts.range(from = names!![of.first], to = names[of.last]))
    }

    /** The steps under [n] bars, at most [most] pieces: places counted in bars from the left, and labels. */
    internal fun steps(n: Int, most: Int): List<Pair<Double, String>> = when (kind) {
        // A label stands under the middle of its bar; the last one ends the row, where it has room.
        Kind.Bytes -> ((0 until n step ChartNumbers.binaryStep(n.toDouble(), most).toInt()) + (n - 1)).distinct().map { it + 0.5 to "%02X".format(Locale.ROOT, it) }
        Kind.Whole -> {
            val step = ChartNumbers.roundStep(n.toDouble(), most).coerceAtLeast(1.0)
            ChartNumbers.multiples(ceil(step), first.toDouble(), (first + n - 1).toDouble()).map { it - first + 0.5 to value(it, 0) }
        }
        Kind.Even -> {
            val scale = AxisScale(ChartAxis.linear(range, format = format), range!!.start, range.endInclusive)
            val at = scale.steps(most)
            at.zip(scale.labels(at)) { v, text -> scale.place(v) * n to text }
        }
        Kind.Named -> (0 until n step ceil(n / most.toDouble()).toInt().coerceAtLeast(1)).map { it + 0.5 to names!![it] }
    }

    private fun value(v: Double, decimals: Int) = format?.invoke(v) ?: ChartNumbers.decimal(v, decimals, fixed = true)
    private fun withUnit(s: String) = ChartNumbers.withUnit(s, unit)
    private fun byte(i: Int) = "0x%02X".format(Locale.ROOT, i)

    override fun equals(other: Any?): Boolean = other is ChartBins && kind == other.kind && title == other.title && unit == other.unit && first == other.first &&
        range == other.range && names == other.names && format == other.format && given == other.given

    override fun hashCode(): Int = listOf(kind, title, unit, first, range, names).hashCode()

    public companion object {
        /** The 256 values of a byte: `00` to `FF`, and the letter where one is printed. */
        public fun bytes(title: String? = null): ChartBins = ChartBins(Kind.Bytes, title, null)

        /** A whole number for each bar, from [first] on. [count]: as for [even]. */
        public fun whole(first: Int = 0, title: String? = null, unit: String? = null, count: Int? = null, format: ((Double) -> String)? = null): ChartBins {
            require(count == null || count > 0) { "$count bars" }
            return ChartBins(Kind.Whole, title, unit, first, format = format, given = count)
        }

        /**
         * Equal parts of [range], as many as there are bars: 50 bars over 0 to 1 are 0.02 each. [count] says how many, which
         * only a [HeatMap] needs whose columns and rows are both of this kind or [whole]: one of them has to say it.
         */
        public fun even(range: ClosedFloatingPointRange<Double>, title: String? = null, unit: String? = null, count: Int? = null, format: ((Double) -> String)? = null): ChartBins {
            require(range.start.isFinite() && range.endInclusive.isFinite() && range.start < range.endInclusive) { "bars need a range of some length, not $range" }
            require(count == null || count > 0) { "$count bars" }
            return ChartBins(Kind.Even, title, unit, range = range, format = format, given = count)
        }

        /** A name for each bar, column or row: also numbers at uneven steps, as the axes of a table have them. */
        public fun named(names: List<String>, title: String? = null, unit: String? = null): ChartBins = ChartBins(Kind.Named, title, unit, names = names.toList())

        private const val BYTES = 256
        private val PRINTED = 0x21..0x7E
    }
}
