package org.boxtheta.ui.charts

import kotlin.system.measureNanoTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SeriesDataTest {
    private fun even(vararg v: Float, start: Double = 0.0, step: Double = 1.0) = SeriesData.Even(v, start, step, v.size)

    @Test fun oneHighValueInAMillionIsKept() {
        val values = FloatArray(1_000_000) { 0.5f }.also { it[777_777] = 9f; it[123_456] = -3f }
        val into = ChartColumns(1200)
        SeriesData.Even(values, 0.0, 1.0, values.size).reduce(0.0, 1e6, into)
        assertEquals(9f, into.high.max())
        assertEquals(-3f, into.low.min())
        assertEquals(777_777 * 1200 / 1_000_000, into.high.indexOfFirst { it == 9f })
        assertTrue(into.mean.all { it in 0.49f..0.52f })
    }

    @Test fun everyValueIsInExactlyOneColumn() {
        // Seven columns for a thousand values, which do not divide: the sums must come out whole all the same.
        val values = FloatArray(1000) { it.toFloat() }
        val into = ChartColumns(7)
        SeriesData.Even(values, 0.0, 1.0, 1000).reduce(0.0, 1000.0, into)
        assertEquals(0f, into.low[0])
        assertEquals(999f, into.high[6])
        for (c in 1 until 7) assertEquals(into.high[c - 1] + 1, into.low[c])
    }

    @Test fun aGapStaysAGap() {
        val into = ChartColumns(6)
        even(1f, 2f, Float.NaN, Float.NaN, 5f, 6f).reduce(0.0, 6.0, into)
        assertEquals(listOf(1f, 2f, Float.NaN, Float.NaN, 5f, 6f), into.mean.toList())
        // A column that has a value beside a missing one shows the value.
        ChartColumns(3).also { even(1f, Float.NaN, 3f, 3f, Float.NaN, Float.NaN).reduce(0.0, 6.0, it); assertEquals(listOf(1f, 3f, Float.NaN), it.mean.toList()) }
    }

    @Test fun zoomedInEachValueHoldsUntilTheNext() {
        val into = ChartColumns(8)
        even(1f, 2f, start = 100.0, step = 4.0).reduce(100.0, 108.0, into)
        assertEquals(listOf(1f, 1f, 1f, 1f, 2f, 2f, 2f, 2f), into.mean.toList())
    }

    @Test fun outsideOfTheValuesThereIsNothing() {
        val into = ChartColumns(4)
        even(7f).reduce(-1.0, 3.0, into)
        assertTrue(into.mean[0].isNaN())
        assertEquals(7f, into.mean[1])
        assertTrue(into.mean[2].isNaN() && into.mean[3].isNaN())
        ChartColumns(4).also { even().reduce(0.0, 1.0, it); assertTrue(it.mean.all { v -> v.isNaN() }) }
    }

    @Test fun boundsLeaveOutMissingValues() {
        assertEquals(-2.0..5.0, even(Float.NaN, 5f, -2f).bounds)
        assertNull(even(Float.NaN).bounds)
        assertNull(even().bounds)
    }

    @Test fun onlyTheValuesThereAreYetCount() {
        val part = SeriesData.Even(floatArrayOf(1f, 2f, 99f, 99f), 0.0, 1.0, 2)
        assertEquals(1.0..2.0, part.bounds)
        assertTrue(part.valueAt(3.0, 1.0).isNaN())
        assertEquals(1.0, part.last)
        // The axis has room for what is still to come.
        assertEquals(0.0..4.0, part.extent)
    }

    @Test fun aTableGivesItsOwnValuesAndTheLineBetweenThem() {
        val straight = SeriesData.Table(doubleArrayOf(0.0, 10.0, 20.0), doubleArrayOf(0.0, 100.0, 50.0), ChartLine.Straight)
        assertEquals(100.0, straight.valueAt(10.0, 1.0))
        assertEquals(50.0, straight.valueAt(5.0, 1.0))
        assertEquals(50.0, straight.valueAt(20.0, 1.0))
        assertTrue(straight.valueAt(-1.0, 1.0).isNaN())
        assertTrue(straight.valueAt(20.5, 1.0).isNaN())
        val steps = SeriesData.Table(doubleArrayOf(0.0, 10.0, 20.0), doubleArrayOf(0.0, 100.0, 50.0), ChartLine.Steps)
        assertEquals(0.0, steps.valueAt(9.9, 1.0))
        assertEquals(100.0, steps.valueAt(19.9, 1.0))
    }

    @Test fun aTablesPlacesMustRise() {
        assertFailsWith<IllegalArgumentException> { ChartSeries.table("t", doubleArrayOf(1.0, 1.0), doubleArrayOf(0.0, 0.0)) }
        assertFailsWith<IllegalArgumentException> { ChartSeries.table("t", doubleArrayOf(1.0), doubleArrayOf(0.0, 0.0)) }
    }

    @Test fun theSameArraysAreTheSameSeries() {
        val v = floatArrayOf(1f)
        assertEquals(ChartSeries.even("a", v), ChartSeries.even("a", v))
        assertNotEquals(ChartSeries.even("a", v), ChartSeries.even("a", floatArrayOf(1f)))
        assertNotEquals(ChartSeries.even("a", v), ChartSeries.even("a", v, count = 0))
        assertEquals(ChartAxis.address("Address"), ChartAxis.address("Address"))
        assertNotEquals(ChartAxis.linear(), ChartAxis.logarithmic())
    }

    @Test fun theSameViewIsReducedOnce() {
        val cache = ColumnCache()
        val data = even(1f, 2f, 3f)
        val first = cache.of(data, 0.0, 3.0, 10)
        assertTrue(first === cache.of(data, 0.0, 3.0, 10))
        cache.of(data, 0.0, 2.0, 10)
        assertEquals(2, cache.reductions)
    }

    /** A guard, not a measurement: a million values take well under a millisecond on the machine this was written on. */
    @Test fun aMillionValuesAreReducedWithinAFrame() {
        val values = FloatArray(1_000_000) { (it * 31 % 1000) / 1000f }
        val data = SeriesData.Even(values, 0.0, 1.0, values.size)
        val times = List(15) { measureNanoTime { data.reduce(0.0, 1e6, ChartColumns(1200)) } / 1e6 }.sorted()
        println("a million values to 1,200 columns: median ${times[7]} ms")
        assertTrue(times[7] < 16.0, "median ${times[7]} ms")
    }

    /** Steps such as 0.1 are not exact in a computer: without a tolerance one count in fourteen lost its last value. */
    @Test fun noValueIsLostAtTheEnd() {
        for (step in listOf(1.0, 0.1, 0.007, 1.0 / 3)) for (count in 1..400) for (columns in listOf(1, 7, 93, 611)) {
            val into = ChartColumns(columns)
            val data = SeriesData.Even(FloatArray(count).also { it[0] = -1f; it[count - 1] = 1f }, 5.0, step, count)
            data.reduce(5.0, 5.0 + count * step, into)
            assertEquals(1f, into.high[columns - 1], "$count values at $step in $columns columns")
            if (count > 1) assertEquals(-1f, into.low[0], "$count values at $step in $columns columns")
            assertEquals(1.0, data.valueAt(data.last!!, step / 1000))
        }
    }

    @Test fun aLongTableKeepsItsPeaksToo() {
        val x = DoubleArray(100_000) { it * 0.5 }
        val y = DoubleArray(x.size) { 1.0 }.also { it[77_777] = 9.0; it[12_345] = -3.0; it[50_000] = Double.NaN }
        val into = ChartColumns(640)
        SeriesData.Table(x, y, ChartLine.Straight).reduce(x.first(), x.last(), into)
        assertEquals(9f, into.high.max())
        assertEquals(-3f, into.low.min())
        assertTrue(into.mean.none { it.isNaN() })
        // And between far places there is the line.
        ChartColumns(4).also { SeriesData.Table(doubleArrayOf(0.0, 8.0), doubleArrayOf(0.0, 8.0), ChartLine.Straight).reduce(0.0, 8.0, it); assertEquals(listOf(0f, 3f, 5f, 8f), it.mean.toList()) }
    }

    @Test fun valuesAreTheNumbersThatWereMeant() {
        val table = SeriesData.Table(doubleArrayOf(0.0, 1.0), doubleArrayOf(123_456_789.0, 12.1), ChartLine.Steps)
        assertEquals(123_456_789.0, table.valueAt(0.0, 1.0))
        assertEquals(12.1, table.valueAt(1.0, 1.0))
        assertEquals(12.1, even(12.1f).valueAt(0.0, 1.0))
        assertEquals(0.1..12.1, even(12.1f, 0.1f).bounds)
    }

    @Test fun somethingInfiniteIsNoValue() {
        val v = even(1f, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 4f)
        assertEquals(1.0..4.0, v.bounds)
        assertTrue(v.valueAt(1.0, 1.0).isNaN())
        val table = SeriesData.Table(doubleArrayOf(0.0, 1.0, 2.0), doubleArrayOf(1.0, 1e300, 3.0), ChartLine.Straight)
        assertEquals(1.0..3.0, table.bounds)
        assertTrue(table.valueAt(1.0, 1.0).isNaN())
    }

    @Test fun aLogarithmicAxisBeginsAtTheLowestValueAboveZero() {
        fun of(vararg v: Float) = Plot("t", ChartAxis.logarithmic(), listOf(ChartSeries.even("a", v)), 1f, stacked = false, nameLines = false).scale.let { it.from to it.to }
        assertEquals(1e-3 to 0.1, of(0f, 0.002f, 0.05f))
        assertEquals(1e-3 to 0.1, of(-4f, 0.002f, 0.05f))
        assertEquals(1.0 to 10.0, of(0f, 0f))
        val source = ChartSeries.columns("a", { _, _, _ -> }, bounds = 0.0..0.01)
        assertEquals(-5.0 to -2.0, Plot("t", ChartAxis.logarithmic(), listOf(source), 1f, stacked = false, nameLines = false).scale.let { kotlin.math.log10(it.from) to kotlin.math.log10(it.to) })
    }

    @Test fun theApplicationMaySayWhatASourceHolds() {
        val s = ChartSeries.columns("a", { _, _, _ -> }, step = 2.0, extent = 0.0..10.0, bounds = 3.0..7.0)
        assertEquals(0.0..10.0, s.data.extent)
        assertEquals(8.0, s.data.last)
        assertEquals(0.0..8.0, Plot("t", ChartAxis.linear(), listOf(s), 1f, stacked = false, nameLines = false).scale.let { it.from..it.to })
        assertFailsWith<IllegalArgumentException> { ChartSeries.columns("a", { _, _, _ -> }, extent = 1.0..1.0) }
    }
}
