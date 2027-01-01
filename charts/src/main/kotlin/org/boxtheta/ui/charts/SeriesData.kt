package org.boxtheta.ui.charts

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/** The values of a series, in one of three forms, and how they are reduced to what is drawn. */
internal sealed class SeriesData {
    /** Where the values begin and end on the x axis; null if only the source knows. */
    abstract val extent: ClosedFloatingPointRange<Double>?

    /** Fills [into], whose columns lie evenly from [from] to [to]. */
    abstract fun reduce(from: Double, to: Double, into: ChartColumns)

    /** The value at [at], where one column of pixels is [width] wide on the axis; NaN without one. */
    abstract fun valueAt(at: Double, width: Double): Double

    /** Whether more than one value can share a column that is [width] wide, so that a band says more than the line. */
    abstract fun shares(width: Double): Boolean

    /** The lowest and the highest value in all; null if there is none. Worked out once: the values do not change. */
    val bounds: ClosedFloatingPointRange<Double>? by lazy { findBounds() }
    protected abstract fun findBounds(): ClosedFloatingPointRange<Double>?

    /** The lowest value above 0, where a logarithmic axis begins; null if there is none. */
    val lowestAboveZero: Double? by lazy { bounds?.let { b -> if (b.start > 0) b.start else if (b.endInclusive > 0) findAboveZero() else null } }
    protected open fun findAboveZero(): Double? = null

    /** The places of its first and of its last value, which is before the end of [extent] where a value holds for a while; null if only the source knows. */
    val first: Double? get() = if (last == null) null else extent?.start
    open val last: Double? get() = null

    /** The place of the last value once all are worked out. */
    open val furthest: Double? get() = last

    class Even(val values: FloatArray, val start: Double, val step: Double, val count: Int) : SeriesData() {
        // All of the array, also what is still being worked out: the axis does not grow with it.
        override val extent: ClosedFloatingPointRange<Double>? get() = if (values.isEmpty()) null else start..start + values.size * step
        override val last: Double? get() = if (count == 0) null else start + (count - 1) * step
        override val furthest: Double? get() = if (values.isEmpty()) null else start + (values.size - 1) * step

        override fun equals(other: Any?): Boolean =
            other is Even && values === other.values && start == other.start && step == other.step && count == other.count
        override fun hashCode(): Int = 31 * System.identityHashCode(values) + count

        override fun reduce(from: Double, to: Double, into: ChartColumns) {
            val n = into.size
            val first = (from - start) / step
            val each = (to - from) / step / n
            for (c in 0 until n) {
                // The values whose place begins in the column; at least the one that the column is in.
                val a = index(first + each * c)
                val z = max(index(first + each * (c + 1)), a + 1)
                if (z <= 0 || a >= count) continue
                var low = Float.POSITIVE_INFINITY
                var high = Float.NEGATIVE_INFINITY
                var sum = 0.0
                var have = 0
                for (i in max(a, 0).toInt() until min(z, count.toLong()).toInt()) {
                    val v = values[i]
                    if (!v.isFinite()) continue
                    if (v < low) low = v
                    if (v > high) high = v
                    sum += v
                    have++
                }
                if (have == 0) continue
                into.low[c] = low
                into.high[c] = high
                into.mean[c] = (sum / have).toFloat()
            }
        }

        /** A place in the array. A step such as 0.1 is not exact, and a hair below a whole number is that number: or the last value would be lost. */
        private fun index(place: Double): Long = floor(place + max(1e-9, abs(place) * 1e-12)).toLong()

        override fun valueAt(at: Double, width: Double): Double {
            val one = ChartColumns(1)
            reduce(at, at + width, one)
            return exact(one.mean[0])
        }

        override fun shares(width: Double): Boolean = width > step

        override fun findAboveZero(): Double? {
            var low = Float.POSITIVE_INFINITY
            for (i in 0 until count) if (values[i] > 0f && values[i] < low) low = values[i]
            return if (low.isFinite()) exact(low) else null
        }

        override fun findBounds(): ClosedFloatingPointRange<Double>? {
            var low = Float.POSITIVE_INFINITY
            var high = Float.NEGATIVE_INFINITY
            for (i in 0 until count) {
                val v = values[i]
                if (!v.isFinite()) continue
                if (v < low) low = v
                if (v > high) high = v
            }
            return if (low > high) null else exact(low)..exact(high)
        }
    }

    class Table(val x: DoubleArray, val y: DoubleArray, val line: ChartLine) : SeriesData() {
        override val extent: ClosedFloatingPointRange<Double>? get() = if (x.isEmpty()) null else x.first()..x.last()
        override val last: Double? get() = x.lastOrNull()

        override fun equals(other: Any?): Boolean = other is Table && x === other.x && y === other.y && line == other.line
        override fun hashCode(): Int = 31 * System.identityHashCode(x) + System.identityHashCode(y)

        /** The index of the last place at or before [at]; -1 before the first. */
        fun before(at: Double): Int = x.binarySearch(at).let { if (it >= 0) it else -it - 2 }

        /** The values whose places are in a column, or where there is none the line that goes through it. */
        override fun reduce(from: Double, to: Double, into: ChartColumns) {
            val each = (to - from) / into.size
            var i = x.binarySearch(from).let { if (it >= 0) it else -it - 1 }
            for (c in 0 until into.size) {
                val end = from + each * (c + 1)
                var low = Float.POSITIVE_INFINITY
                var high = Float.NEGATIVE_INFINITY
                var sum = 0.0
                var have = 0
                val before = i
                while (i < x.size && (x[i] < end || (c == into.size - 1 && x[i] <= to))) {
                    val v = y[i++].toFloat()
                    if (!v.isFinite()) continue
                    low = min(low, v)
                    high = max(high, v)
                    sum += v
                    have++
                }
                val through = if (i == before) valueAt(from + each * (c + .5), each).toFloat() else Float.NaN
                into.low[c] = if (have > 0) low else through
                into.high[c] = if (have > 0) high else through
                into.mean[c] = if (have > 0) (sum / have).toFloat() else through
            }
        }

        override fun valueAt(at: Double, width: Double): Double {
            val i = before(at)
            if (i < 0 || at > x.last()) return Double.NaN
            val v = if (line == ChartLine.Steps || x[i] == at || i == x.lastIndex) y[i] else y[i] + (y[i + 1] - y[i]) * (at - x[i]) / (x[i + 1] - x[i])
            // It is drawn from floats, so what is too large for one is no value either.
            return if (v.toFloat().isFinite()) v else Double.NaN
        }

        override fun shares(width: Double): Boolean = false

        override fun findAboveZero(): Double? = y.filter { it > 0 && it.toFloat().isFinite() }.minOrNull()

        override fun findBounds(): ClosedFloatingPointRange<Double>? {
            val there = y.filter { it.toFloat().isFinite() }
            return if (there.isEmpty()) null else there.min()..there.max()
        }
    }

    class Source(val source: ColumnSource, val step: Double, override val extent: ClosedFloatingPointRange<Double>?, private val range: ClosedFloatingPointRange<Double>?) : SeriesData() {
        override val last: Double? get() = extent?.let { max(it.start, it.endInclusive - step) }
        override fun equals(other: Any?): Boolean = other is Source && source === other.source && step == other.step && extent == other.extent && range == other.range
        override fun hashCode(): Int = System.identityHashCode(source)
        override fun reduce(from: Double, to: Double, into: ChartColumns) {
            source.read(from, to, into)
            for (i in 0 until into.size) if (!into.low[i].isFinite() || !into.high[i].isFinite() || !into.mean[i].isFinite()) {
                into.low[i] = Float.NaN
                into.high[i] = Float.NaN
                into.mean[i] = Float.NaN
            }
        }
        override fun valueAt(at: Double, width: Double): Double = exact(ChartColumns(1).also { reduce(at, at + width, it) }.mean[0])
        override fun shares(width: Double): Boolean = width > step

        /** What the application said: asking the source for everything might take long. */
        override fun findBounds(): ClosedFloatingPointRange<Double>? = range

        /** Not known, if [range] begins at 0 or below: some decades below its end. */
        override fun findAboveZero(): Double? = range?.let { it.endInclusive * DECADES_BELOW }

        private companion object {
            const val DECADES_BELOW = 1e-3
        }
    }

    companion object {
        /** The number that is meant by a float: 12.1, not 12.100000381. */
        fun exact(v: Float): Double = if (v.isFinite()) v.toString().toDouble() else Double.NaN
    }
}

/** The columns last worked out for each series, so that a chart drawn again with the same view does not reduce again. */
internal class ColumnCache {
    private class Entry(val from: Double, val to: Double, val columns: ChartColumns)

    private val entries = HashMap<SeriesData, Entry>()

    /** How often something was reduced: for tests. */
    var reductions: Int = 0
        private set

    fun of(data: SeriesData, from: Double, to: Double, size: Int): ChartColumns {
        entries[data]?.let { if (it.from == from && it.to == to && it.columns.size == size) return it.columns }
        reductions++
        return ChartColumns(size).also { data.reduce(from, to, it); entries[data] = Entry(from, to, it) }
    }

    fun retain(present: Collection<SeriesData>) {
        entries.keys.retainAll(present.toSet())
    }
}
