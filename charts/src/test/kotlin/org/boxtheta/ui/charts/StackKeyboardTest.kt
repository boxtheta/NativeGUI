@file:OptIn(ExperimentalTestApi::class)

package org.boxtheta.ui.charts

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every line of charts/README.md, "Keyboard", and what a screen reader is told. */
class StackKeyboardTest {
    private fun run(h: StackHarness = StackHarness(ChartState(0.0..1000.0, marker = 500.0)), test: ComposeUiTest.(StackHarness) -> Unit) = runComposeUiTest {
        h.show(this)
        waitForIdle()
        chart().requestFocus()
        test(h)
    }

    private fun ComposeUiTest.press(key: Key, with: Key? = null) {
        chart().performKeyInput { if (with == null) pressKey(key) else withKeyDown(with) { pressKey(key) } }
        waitForIdle()
    }

    @Test fun theChartsAreOneTabStop() = run {
        onNodeWithTag("before").requestFocus()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        chart().assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
        onRoot().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        chart().assertIsFocused()
    }

    @Test fun arrowsMoveTheMarkerByAColumn() = run { h ->
        val column = 1000.0 / h.layout.columns
        press(Key.DirectionRight)
        near(500 + column, h.state.marker, 1e-6)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        near(500 - column, h.state.marker, 1e-6)
        assertEquals(3, h.events.size)
    }

    @Test fun zoomedInAnArrowGoesToTheNextValue() = run { h ->
        h.state.visible = 490.0..510.0
        waitForIdle()
        press(Key.DirectionRight)
        assertEquals(501.0, h.state.marker)
    }

    @Test fun withoutAMarkerTheFirstArrowPutsItInTheMiddle() = run(StackHarness()) { h ->
        press(Key.DirectionRight)
        assertEquals(500.0, h.state.marker)
    }

    @Test fun inATableAnArrowGoesToTheNextPlace() = run(StackHarness(ChartState(0.0..1000.0, marker = 100.0), series = ChartSeries.table("Curve", doubleArrayOf(0.0, 100.0, 450.0, 1000.0), doubleArrayOf(0.1, 0.4, 0.9, 0.8)))) { h ->
        press(Key.DirectionRight)
        assertEquals(450.0, h.state.marker)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        assertEquals(0.0, h.state.marker)
    }

    @Test fun shiftChoosesARangeAndEscapeTakesItBack() = run { h ->
        press(Key.PageDown, Key.ShiftLeft)
        press(Key.PageDown, Key.ShiftLeft)
        assertEquals(500.0..700.0, h.state.range)
        press(Key.PageUp, Key.ShiftLeft)
        press(Key.PageUp, Key.ShiftLeft)
        press(Key.PageUp, Key.ShiftLeft)
        assertEquals(400.0..500.0, h.state.range)
        press(Key.Escape)
        assertNull(h.state.range)
        assertEquals("no range", h.events.last())
    }

    @Test fun pagesAndEnds() = run { h ->
        press(Key.PageUp)
        assertEquals(400.0, h.state.marker)
        press(Key.PageDown)
        assertEquals(500.0, h.state.marker)
        press(Key.MoveEnd)
        assertEquals(999.0, h.state.marker)
        press(Key.MoveHome)
        assertEquals(0.0, h.state.marker)
    }

    @Test fun theKeyWithAnArrowGoesToTheNextFinding() = run(StackHarness(ChartState(0.0..1000.0, marker = 500.0), findings = listOf(ChartFinding(800.0, "Second"), ChartFinding(100.0, "First", to = 200.0)))) { h ->
        press(Key.DirectionRight, StackHarness.primary)
        assertEquals(800.0, h.state.marker)
        assertEquals("Second, 800", chart().said().replace(".0", ""))
        press(Key.DirectionRight, StackHarness.primary)
        assertEquals(800.0, h.state.marker)
        assertEquals("No further finding", chart().said())
        press(Key.DirectionLeft, StackHarness.primary)
        assertEquals(100.0, h.state.marker)
    }

    @Test fun zoomKeysGoAroundTheMarker() = run { h ->
        press(Key.Equals)
        assertEquals(100.0..900.0, h.state.visible)
        press(Key.NumPadAdd)
        assertEquals(640.0, h.state.visible.endInclusive - h.state.visible.start, 1e-9)
        press(Key.Minus)
        assertEquals(800.0, h.state.visible.endInclusive - h.state.visible.start, 1e-9)
        press(Key.Zero)
        assertEquals(0.0..1000.0, h.state.visible)
    }

    @Test fun theMarkerStaysInSight() = run { h ->
        h.state.visible = 450.0..550.0
        waitForIdle()
        press(Key.MoveHome)
        assertTrue(0.0 in h.state.visible)
        assertEquals(100.0, h.state.visible.endInclusive - h.state.visible.start, 1e-9)
    }

    @Test fun enterOpens() = run { h ->
        press(Key.Enter)
        assertEquals(listOf("open 500"), h.events)
    }

    @Test fun escapeWithNothingToTakeBackIsLeftToOthers() = run { h ->
        press(Key.Escape)
        assertTrue(h.events.isEmpty())
    }

    @Test fun aScreenReaderHearsWhatTheChartShows() = run(StackHarness(findings = listOf(ChartFinding(100.0, "First")))) { h ->
        assertEquals("0 to 1,000. Ramp: 0.00 to 1.00. Half: 0.50 to 0.50. 1 finding", chart().said())
        chart().performKeyInput { pressKey(Key.DirectionRight) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertTrue(chart().said().matches(Regex("500(\\.0)?: Ramp 0\\.50, Half 0\\.50")), chart().said())
        h.state.range = 100.0..200.0
        press(Key.Escape)
        assertEquals("Range cleared", chart().said())
    }

    @Test fun aRangeBeginsWhereTheMarkerIsNow() = run { h ->
        press(Key.PageDown, Key.ShiftLeft)
        assertEquals(500.0..600.0, h.state.range)
        // The application, or a click, puts the marker elsewhere.
        h.state.marker = 200.0
        waitForIdle()
        press(Key.PageDown, Key.ShiftLeft)
        assertEquals(200.0..300.0, h.state.range)
        press(Key.PageDown, Key.ShiftLeft)
        assertEquals(200.0..400.0, h.state.range)
    }

    @Test fun endGoesToTheLastValue() = run { h ->
        press(Key.MoveEnd)
        assertEquals(999.0, h.state.marker)
        assertTrue("no value" !in chart().said(), chart().said())
        press(Key.DirectionRight)
        assertEquals(999.0, h.state.marker)
    }

    @Test fun pageDownGoesOnWhereATablesPlacesAreFarApart() =
        run(StackHarness(ChartState(0.0..1000.0, marker = 0.0), series = ChartSeries.table("T", doubleArrayOf(0.0, 400.0, 812.5), doubleArrayOf(0.1, 0.2, 0.3)))) { h ->
            press(Key.PageDown)
            assertEquals(400.0, h.state.marker)
            press(Key.PageDown)
            assertEquals(812.5, h.state.marker)
            mainClock.advanceTimeBy(2000)
            waitForIdle()
            assertTrue(chart().said().startsWith("812.5: "), chart().said())
            press(Key.PageUp)
            assertEquals(400.0, h.state.marker)
        }

    @Test fun theMenuKeyAsksForTheMenuAtTheMarker() = run(StackHarness(ChartState(0.0..1000.0, marker = 250.0))) { h ->
        press(MenuKey)
        assertEquals("menu 250 null", h.events.single())
        press(Key.F10, Key.ShiftLeft)
        assertEquals(listOf("menu 250 null", "menu 250 null"), h.events)
        near(h.at(250.0).x.toDouble(), h.menu!!.x.toDouble())
    }

    @Test fun aPlaceIsReadOutAgainWhenTheMarkerComesBack() = run(StackHarness(ChartState(0.0..1000.0, marker = 500.0, range = 100.0..200.0))) { h ->
        press(Key.Escape)
        assertEquals("Range cleared", chart().said())
        for (at in listOf(700.0, 500.0)) {
            h.state.marker = at
            mainClock.advanceTimeBy(2000)
            waitForIdle()
            assertTrue(chart().said().startsWith("$at".substringBefore('.')), "at $at: ${chart().said()}")
        }
    }

    @Test fun aRangeTheApplicationRoundsStillGrows() = run { h ->
        // To blocks of 64, at once.
        h.onRange = { r -> if (r != null) h.state.range = kotlin.math.floor(r.start / 64) * 64..kotlin.math.floor(r.endInclusive / 64) * 64 + 63 }
        repeat(4) { press(Key.PageDown, Key.ShiftLeft) }
        assertEquals(900.0, h.state.marker)
        assertEquals(448.0..959.0, h.state.range)
    }

    @Test fun anArrowToTheRightNeverGoesToTheLeft() =
        run(StackHarness(ChartState(0.0..1000.0, marker = 800.0), series = ChartSeries.even("Half of it", FloatArray(1000) { 0.5f }, count = 500))) { h ->
            press(Key.DirectionRight)
            assertTrue(h.state.marker!! > 800.0, "${h.state.marker}")
            // Between the last value and the end of the axis, where the pointer can put it.
            h.state.marker = 999.7
            press(Key.DirectionRight)
            assertEquals(999.7, h.state.marker)
            press(Key.DirectionLeft)
            assertTrue(h.state.marker!! < 999.0, "${h.state.marker}")
        }

    @Test fun homeAndEndGoToTheFirstAndTheLastValue() = runComposeUiTest {
        val state = ChartState(0.0..1000.0, marker = 500.0)
        val source = ChartSeries.even("Part", FloatArray(100) { 1f }, start = 300.0, step = 2.0, count = 50)
        setBtContent { LineChart("Part", listOf(source), ChartAxis.linear(), Modifier.testTag("chart").size(400.dp, 200.dp), state = state) }
        chart().requestFocus()
        press(Key.MoveHome)
        assertEquals(300.0, state.marker)
        press(Key.MoveEnd)
        assertEquals(398.0, state.marker)
    }

    @Test fun whatWasSaidOfOtherValuesIsOver() = run { h ->
        press(Key.Zero)
        assertEquals("Showing 0 to 1,000", chart().said())
        h.series = ChartSeries.even("Other", FloatArray(1000) { 0.25f })
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        assertTrue("Other: 0.25 to 0.25" in chart().said(), chart().said())
        h.state.marker = 100.0
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        h.series = ChartSeries.even("Third", FloatArray(1000) { 0.75f })
        mainClock.advanceTimeBy(2000)
        waitForIdle()
        assertTrue(chart().said().startsWith("100: Third 0.75"), chart().said())
    }
}
