@file:OptIn(ExperimentalTestApi::class)

package org.boxtheta.ui.charts

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtLanguage
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChartAxisTest {
    private fun steps(axis: ChartAxis, from: Double, to: Double, most: Int) = AxisScale(axis, from, to).steps(most)

    @Test fun numbersHaveRoundSteps() {
        assertEquals(listOf(0.0, 10.0, 20.0, 30.0, 40.0), steps(ChartAxis.linear(), 0.0, 40.0, 5))
        assertEquals(listOf(-20.0, 0.0, 20.0, 40.0), steps(ChartAxis.linear(), -30.0, 50.0, 4))
        assertEquals(listOf(0.0, 0.25, 0.5, 0.75, 1.0), steps(ChartAxis.linear(), 0.0, 1.0, 5))
        assertEquals(listOf(0.0, 50.0, 100.0), steps(ChartAxis.percent(), 0.0, 100.0, 3))
        for (span in listOf(0.003, 0.7, 13.0, 9999.0, 1.7e9)) for (most in 1..12) {
            val all = steps(ChartAxis.linear(), 0.0, span, most)
            assertTrue(all.size <= most + 5, "$span in $most: $all")
            assertTrue(all.size >= 2, "$span in $most: $all")
        }
    }

    @Test fun addressesHaveStepsAtPowersOfTwo() {
        val all = steps(ChartAxis.address(), 0.0, 0x100000.toDouble(), 5)
        assertEquals(listOf(0x0, 0x40000, 0x80000, 0xC0000, 0x100000).map { it.toDouble() }, all)
        assertEquals("0x00F000", AxisScale(ChartAxis.address(), 0.0, 0x123456.toDouble()).text(0xF000.toDouble()))
        assertEquals("0x00000010", AxisScale(ChartAxis.address(digits = 8), 0.0, 100.0).text(16.0))
    }

    @Test fun aLogarithmicAxisGoesFromDecadeToDecade() {
        val s = AxisScale.of(ChartAxis.logarithmic(), 3.0, 6_200_000.0)
        assertEquals(1.0..1e7, s.from..s.to)
        assertEquals(listOf(1.0, 10.0, 100.0), AxisScale.of(ChartAxis.logarithmic(), 2.0, 90.0).steps(5))
        assertEquals(listOf("10K", "10M"), s.labels(listOf(1e4, 1e7)))
        assertTrue(s.place(0.0).isNaN())
        assertEquals(0.5, AxisScale(ChartAxis.logarithmic(), 1.0, 100.0).place(10.0), 1e-9)
        assertFailsWith<IllegalArgumentException> { ChartAxis.logarithmic(0.0..10.0) }
    }

    @Test fun withoutARangeTheAxisHoldsAllValuesAndZero() {
        assertEquals(0.0..40.0, AxisScale.of(ChartAxis.linear(), 6.0, 39.5).let { it.from..it.to })
        assertEquals(-10.0..20.0, AxisScale.of(ChartAxis.linear(), -4.0, 17.0).let { it.from..it.to })
        assertEquals(0.0..1.0, AxisScale.of(ChartAxis.linear(), Double.NaN, Double.NaN).let { it.from..it.to })
        assertEquals(0.0..1.0, AxisScale.of(ChartAxis.linear(), 0.0, 0.0).let { it.from..it.to })
    }

    @Test fun numbersAreWrittenInTheLanguageOfTheWords() {
        assertEquals("0", ChartNumbers.decimal(-0.0004, 2))
        assertEquals("-1,234.5", ChartNumbers.decimal(-1234.5, 3))
        assertEquals("0.50", ChartNumbers.decimal(0.5, 2, fixed = true))
        assertEquals("0.28 %", ChartNumbers.percent(0.0028))
        assertEquals("42 %", ChartNumbers.percent(0.42))
        val before = BtLanguage.current
        try {
            BtLanguage.current = "pl"
            assertEquals("0,5", ChartNumbers.decimal(0.5, 2))
            assertEquals("10 tys.", ChartNumbers.labels(listOf(10_000.0), short = true).single())
        } finally {
            BtLanguage.current = before
        }
    }

    /** At every width from 200 to 2,000 dp, at every zoom, with the marker and a range anywhere. */
    @Test fun labelsNeverOverlap() = runComposeUiTest {
        lateinit var ink: ChartInk
        setBtContent { ink = rememberChartInk() }
        waitForIdle()
        val plots = listOf(Plot("Entropy", ChartAxis.linear(0.0..1.0), listOf(ChartFixtures.entropySeries), 1f, stacked = false, nameLines = false))
        val axes = listOf(ChartAxis.address() to 0.0..ChartFixtures.FILE, ChartAxis.linear(title = "Engine speed", unit = "rpm") to 600.0..6500.0, ChartAxis.linear() to -0.00031..0.00077, ChartAxis.linear() to 0.0..3_000_000.0)
        for ((axis, extent) in axes) for (width in 200..2000 step 37) for (zoom in listOf(1.0, 7.0, 900.0)) for (at in listOf(0.0, 0.31, 0.98)) {
            val span = extent.endInclusive - extent.start
            val state = ChartState(extent, marker = extent.start + at * span)
            state.zoomBy(zoom, state.marker!!)
            state.range = state.visible.let { v -> val s = v.endInclusive - v.start; v.start + 0.2 * s..v.start + 0.4 * s }
            val ctl = StackController(state).also { it.ink = ink; it.plots = plots; it.axis = axis; it.size = Size(width.toFloat(), 200f) }
            val l = assertNotNull(ctl.layout())
            val t = axisTexts(ctl, l, ink, state.marker, state.range)
            val all = (t.labels + listOfNotNull(t.marker, t.range)).sortedBy { it.left }
            val what = "$width wide, zoom $zoom, marker at $at: ${all.map { "${it.text}@${it.left}+${it.width}" }}"
            all.zipWithNext { a, b -> assertTrue(a.left + a.width < b.left, what) }
            assertTrue(all.isNotEmpty(), what)
            assertTrue(all.all { it.left >= 0f - 8 && it.left + it.width <= width + 1f }, what)
            assertNotNull(t.marker, what)
        }
    }

    @Test fun aRangeWithoutRoomBesideTheMarkerIsLeftOut() = runComposeUiTest {
        lateinit var ink: ChartInk
        setBtContent { ink = rememberChartInk() }
        waitForIdle()
        val state = ChartState(0.0..ChartFixtures.FILE, marker = ChartFixtures.FILE / 2, range = ChartFixtures.FILE / 2..ChartFixtures.FILE * 0.6)
        val ctl = StackController(state).also { it.ink = ink; it.axis = ChartAxis.address(); it.size = Size(230f, 200f) }
        ctl.plots = listOf(Plot("Entropy", ChartAxis.linear(0.0..1.0), listOf(ChartFixtures.entropySeries), 1f, stacked = false, nameLines = false))
        val t = axisTexts(ctl, ctl.layout()!!, ink, state.marker, state.range)
        assertNotNull(t.marker)
        assertNull(t.range)
    }

    @Test fun aLabelSaysWhatItsStepIs() {
        fun linear(vararg at: Double) = AxisScale(ChartAxis.linear(), at.first(), at.last()).labels(at.toList())
        assertEquals(listOf("0", "1.25M", "2.5M"), linear(0.0, 1.25e6, 2.5e6))
        assertEquals(listOf("12,000", "12,250", "12,500"), linear(12_000.0, 12_250.0, 12_500.0))
        assertEquals(listOf("10K", "12.5K", "15K"), linear(10_000.0, 12_500.0, 15_000.0))
        assertEquals(listOf("1,200,000", "1,200,100"), linear(1_200_000.0, 1_200_100.0))
        assertEquals(listOf("0", "0.0000005", "0.000001"), linear(0.0, 5e-7, 1e-6))
        assertEquals(listOf("0", "0.333", "0.667", "1"), linear(0.0, 1 / 3.0, 2 / 3.0, 1.0))
        assertEquals(listOf("0", "0.5", "0.75"), linear(0.0, 0.5, 0.75))
        val log = AxisScale(ChartAxis.logarithmic(), 1e-3, 1e5)
        assertEquals(listOf("0.001", "0.01", "0.1", "1", "10", "100", "1,000", "10K", "100K"), log.labels(log.steps(12)))
        assertEquals("0.00123", log.text(0.00123))
        assertEquals("812", log.text(812.4))
        assertEquals(listOf("1e-15", "1e-12", "1e-9"), AxisScale(ChartAxis.logarithmic(), 1e-15, 1e-9).labels(listOf(1e-15, 1e-12, 1e-9)))
        assertEquals(listOf("0", "2.5e-14", "5e-14"), linear(0.0, 2.5e-14, 5e-14))
        // Microseconds since 1970, ten seconds of them.
        assertEquals(listOf("1,770,000,000,000,000", "1,770,000,002,500,000"), linear(1.77e15, 1.7700000025e15))
    }

    /** For axes of every size: two steps never have the same label, and a label is the number that its step stands at. */
    @Test fun noTwoStepsLookTheSame() {
        val r = kotlin.random.Random(3)
        repeat(4000) {
            val span = 10.0.pow(r.nextDouble(-15.0, 16.0))
            val from = if (r.nextBoolean()) 0.0 else span * r.nextDouble(-50.0, 50.0)
            val logarithmic = r.nextInt(4) == 0
            val scale = if (logarithmic) 10.0.pow(r.nextDouble(-18.0, 9.0)).let { AxisScale(ChartAxis.logarithmic(), it, it * 10.0.pow(r.nextDouble(0.1, 9.0))) } else AxisScale(ChartAxis.linear(), from, from + span)
            val steps = scale.steps(r.nextInt(1, 13))
            val labels = scale.labels(steps)
            assertEquals(labels.size, labels.distinct().size, "$steps $labels")
            val apart = steps.zipWithNext { a, b -> b - a }.minOrNull() ?: return@repeat
            for ((at, text) in steps.zip(labels)) {
                val said = text.replace(",", "").let { s -> s.trimEnd('K', 'M', 'B').toDouble() * (mapOf('K' to 1e3, 'M' to 1e6, 'B' to 1e9)[s.last()] ?: 1.0) }
                assertTrue(kotlin.math.abs(said - at) < apart / 100, "$at is not $text ($labels)")
            }
        }
    }

    @Test fun aUnitStandsWhereTheLanguagePutsIt() {
        assertEquals("3,000 rpm", ChartNumbers.withUnit("3,000", "rpm"))
        assertEquals("12.5°", ChartNumbers.withUnit("12.5", "°"))
        assertEquals("42 %", ChartNumbers.withUnit("42", "%"))
        val before = BtLanguage.current
        try {
            BtLanguage.current = "pl"
            assertEquals("42%", ChartNumbers.withUnit("42", "%"))
        } finally {
            BtLanguage.current = before
        }
    }

    @Test fun theClosestZoomShowsSomething() {
        // A file of 4 KB: not a twenty-fifth of an address.
        val file = ChartState(0.0..4096.0).also { it.wholePlaces = true; it.zoomBy(1e9) }
        assertEquals(16.0, file.visible.endInclusive - file.visible.start)
        // So far out that two columns would have the same number: as close as they still differ.
        val far = ChartState(9e15..9.1e15).also { it.zoomBy(1e12) }
        assertTrue(far.visible.start + (far.visible.endInclusive - far.visible.start) / 2000 > far.visible.start)
        // All of it again is all of it.
        val s = ChartState(0.1..7.3)
        repeat(50) { s.zoomBy(1.37, 3.3) }
        repeat(60) { s.zoomBy(1 / 1.37, 3.3) }
        assertEquals(false, s.zoomed)
    }

    @Test fun twentySeriesAreToldApart() {
        fun ChartInk.look(i: Int, dashed: Boolean) = SeriesLook.of(ChartSeries.even("$i", FloatArray(1), dashed = dashed), i, colors).let { it.color to it.dash?.toList() }
        runComposeUiTest {
            lateinit var ink: ChartInk
            setBtContent { ink = rememberChartInk() }
            waitForIdle()
            for (dashed in listOf<(Int) -> Boolean>({ false }, { true }, { it % 2 == 0 }, { it < 5 })) {
                val all = List(20) { ink.look(it, dashed(it)) }
                assertEquals(20, all.distinct().size, "$all")
            }
        }
    }
}
