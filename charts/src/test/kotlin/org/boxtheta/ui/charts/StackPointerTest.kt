@file:OptIn(ExperimentalTestApi::class)

package org.boxtheta.ui.charts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performMultiModalInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every line of charts/README.md, "Pointer". */
class StackPointerTest {
    private fun run(h: StackHarness = StackHarness(), test: ComposeUiTest.(StackHarness) -> Unit) = runComposeUiTest {
        h.show(this)
        waitForIdle()
        test(h)
    }

    private fun MouseInjectionScope.drag(from: Offset, to: Offset, button: MouseButton = MouseButton.Primary, release: Boolean = true) {
        moveTo(from)
        press(button)
        for (i in 1..5) moveTo(from + (to - from) * (i / 5f))
        if (release) release(button)
    }

    @Test fun aClickPutsTheMarkerThereAndTakesTheFocus() = run { h ->
        chart().performMouseInput { click(h.at(300.0)) }
        waitForIdle()
        near(300.0, h.state.marker)
        chart().assertIsFocused()
        assertEquals(1, h.events.size, "${h.events}")
        assertTrue(h.events[0].startsWith("marker ") && !h.events[0].endsWith("…"))
    }

    @Test fun draggingTheMarkerReportsEachMoveAndTheLastOne() = run(StackHarness(ChartState(0.0..1000.0, marker = 200.0))) { h ->
        chart().performMouseInput { drag(h.at(200.0, row = 1) + Offset(4f, 0f), h.at(600.0, row = 1)) }
        waitForIdle()
        near(600.0, h.state.marker)
        assertNull(h.state.range)
        assertTrue(h.events.size >= 3 && h.events.dropLast(1).all { it.endsWith("…") } && !h.events.last().endsWith("…"), "${h.events}")
    }

    @Test fun aDragElsewhereChoosesARange() = run { h ->
        chart().performMouseInput { drag(h.at(700.0), h.at(400.0)) }
        waitForIdle()
        near(400.0, h.state.range?.start)
        near(700.0, h.state.range?.endInclusive, 4.0)
        assertNull(h.state.marker)
        assertEquals(1, h.events.count { it.startsWith("range") }, "${h.events}")
    }

    @Test fun anEndOfTheRangeIsMovedByItself() = run(StackHarness(ChartState(0.0..1000.0, range = 300.0..600.0))) { h ->
        chart().performMouseInput { drag(h.at(600.0), h.at(800.0)) }
        waitForIdle()
        assertEquals(300.0, h.state.range?.start)
        near(800.0, h.state.range?.endInclusive, 4.0)
        // Past the other end the two change places.
        chart().performMouseInput { drag(h.at(h.state.range!!.endInclusive), h.at(100.0)) }
        waitForIdle()
        near(100.0, h.state.range?.start)
        assertEquals(300.0, h.state.range?.endInclusive)
    }

    @Test fun anEndOutOfSightStaysWhereItIs() = run(StackHarness(ChartState(0.0..1000.0, range = 123.4..600.0, visible = 500.0..700.0))) { h ->
        chart().performMouseInput { drag(h.at(600.0), h.at(650.0)) }
        waitForIdle()
        assertEquals(123.4, h.state.range?.start)
        near(650.0, h.state.range?.endInclusive, 1.0)
    }

    @Test fun switchedOffOrGoneItPointsAtNothing() = run { h ->
        chart().performMouseInput { moveTo(h.at(400.0)) }
        waitForIdle()
        assertNotNull(h.state.pointed)
        h.enabled = false
        waitForIdle()
        assertNull(h.state.pointed)
        h.enabled = true
        waitForIdle()
        // In the middle of a drag: it ends where it is, and the application is told.
        chart().performMouseInput { drag(h.at(200.0), h.at(400.0), release = false) }
        waitForIdle()
        h.enabled = false
        waitForIdle()
        assertEquals(1, h.events.count { it.startsWith("range") }, "${h.events}")
        near(200.0, h.state.range?.start)
        h.enabled = true
        waitForIdle()
        chart().performMouseInput { release(); moveTo(h.at(700.0)) }
        waitForIdle()
        near(400.0, h.state.range?.endInclusive, 4.0)
        near(700.0, h.state.pointed)
        h.there = false
        waitForIdle()
        assertNull(h.state.pointed)
    }

    @Test fun theSecondaryButtonAsksForTheMenu() = run { h ->
        chart().performMouseInput { click(h.at(300.0), MouseButton.Secondary) }
        waitForIdle()
        near(300.0, h.events.single().removePrefix("menu ").substringBefore(' ').toDouble())
        assertTrue(h.events.single().endsWith(" 0"))
        // In the window, not in the chart: the button above it is there too.
        assertTrue(h.menu!!.y > h.at(300.0).y + 10, "${h.menu} for ${h.at(300.0)}")
        assertNull(h.state.marker)
        chart().assertIsFocused()
        chart().performMouseInput { click(h.at(300.0, row = 1), MouseButton.Secondary) }
        waitForIdle()
        assertTrue(h.events.last().endsWith(" 1"), "${h.events}")
    }

    @Test fun anotherButtonDoesNotEndADrag() = run { h ->
        chart().performMouseInput {
            drag(h.at(200.0), h.at(400.0), release = false)
            press(MouseButton.Secondary)
            release(MouseButton.Secondary)
            moveTo(h.at(600.0))
            release()
        }
        waitForIdle()
        near(600.0, h.state.range?.endInclusive, 4.0)
        assertEquals(1, h.events.size, "${h.events}")
    }

    @Test fun aBandIsNamedWhereverThePointerIsInIt() = run(StackHarness(findings = listOf(ChartFinding(100.0, "Wide", to = 900.0), ChartFinding(400.0, "Narrow", to = 500.0)))) { h ->
        val c = StackController(h.state).also { it.ink = h.ink; it.findings = h.findings }
        val l = h.layout
        assertEquals("Narrow", c.findingAt(l, h.at(450.0))?.name)
        assertEquals("Wide", c.findingAt(l, h.at(700.0, row = 1))?.name)
        assertNull(c.findingAt(l, h.at(950.0)))
    }

    @Test fun aClickInTheRangeKeepsItAndOneOutsideTakesItBack() = run(StackHarness(ChartState(0.0..1000.0, range = 300.0..600.0))) { h ->
        chart().performMouseInput { click(h.at(400.0)) }
        waitForIdle()
        assertEquals(300.0..600.0, h.state.range)
        mainClock.advanceTimeBy(1000)
        chart().performMouseInput { click(h.at(900.0)) }
        waitForIdle()
        assertNull(h.state.range)
        assertTrue("no range" in h.events)
    }

    @Test fun shiftClickReachesFromTheMarker() = run(StackHarness(ChartState(0.0..1000.0, marker = 250.0))) { h ->
        chart().performMultiModalInput {
            key { keyDown(Key.ShiftLeft) }
            mouse { click(h.at(500.0)) }
            key { keyUp(Key.ShiftLeft) }
        }
        waitForIdle()
        near(250.0, h.state.range?.start)
        near(500.0, h.state.range?.endInclusive)
        assertEquals(250.0, h.state.marker)
    }

    @Test fun aDoubleClickShowsTheRangeAndThenEverything() = run(StackHarness(ChartState(0.0..1000.0, range = 300.0..600.0))) { h ->
        chart().performMouseInput { doubleClick(h.at(400.0)) }
        waitForIdle()
        assertEquals(300.0..600.0, h.state.visible)
        h.state.range = null
        mainClock.advanceTimeBy(1000)
        chart().performMouseInput { doubleClick(h.at(400.0)) }
        waitForIdle()
        assertEquals(0.0..1000.0, h.state.visible)
    }

    @Test fun theWheelWithCtrlZoomsAroundThePointer() = run { h ->
        val p = h.at(250.0)
        chart().performMultiModalInput {
            key { keyDown(Key.CtrlLeft) }
            mouse { moveTo(p); repeat(5) { scroll(-1f) } }
            key { keyUp(Key.CtrlLeft) }
        }
        waitForIdle()
        assertTrue(h.state.zoomed)
        near(250.0, h.state.visible.start + (p.x - h.layout.left) / h.layout.columns * (h.state.visible.endInclusive - h.state.visible.start), 0.01)
        near(1000.0 / Math.pow(2.0, 1.5), h.state.visible.endInclusive - h.state.visible.start, 0.5)
    }

    @Test fun theWheelMovesAlongWhatIsZoomed() = run { h ->
        h.state.visible = 400.0..500.0
        waitForIdle()
        chart().performMouseInput { moveTo(h.at(450.0)); scroll(1f) }
        waitForIdle()
        assertTrue(h.state.visible.start > 400.0)
        near(100.0, h.state.visible.endInclusive - h.state.visible.start, 1e-6)
        chart().performMouseInput { scroll(-1f, ScrollWheel.Horizontal) }
        waitForIdle()
        near(400.0, h.state.visible.start, 1e-6)
    }

    @Test fun aChartThatShowsEverythingLeavesTheWheelToThePage() = runComposeUiTest {
        val scroll = androidx.compose.foundation.ScrollState(0)
        val state = ChartState(0.0..10.0)
        setBtContent {
            Column(Modifier.height(200.dp).verticalScroll(scroll)) {
                LineChart("Values", listOf(ChartSeries.even("a", FloatArray(10))), ChartAxis.linear(), Modifier.testTag("chart").size(300.dp, 150.dp), state = state)
                Spacer(Modifier.height(600.dp))
            }
        }
        chart().performMouseInput { moveTo(center); scroll(3f) }
        waitForIdle()
        assertTrue(scroll.value > 0)
        assertTrue(!state.zoomed)
    }

    @Test fun theMiddleButtonMovesAlong() = run { h ->
        h.state.visible = 400.0..500.0
        waitForIdle()
        chart().performMouseInput { drag(h.at(450.0), h.at(430.0), MouseButton.Tertiary) }
        waitForIdle()
        near(420.0, h.state.visible.start, 0.5)
        assertNull(h.state.range)
    }

    @Test fun twoFingersZoomAndMove() = run { h ->
        val a = h.at(400.0)
        val b = h.at(600.0)
        chart().performTouchInput {
            down(0, a)
            down(1, b)
            for (i in 1..5) {
                updatePointerTo(0, a - Offset(20f * i, 0f))
                updatePointerTo(1, b + Offset(20f * i, 0f))
                move()
            }
            up(0)
            up(1)
        }
        waitForIdle()
        assertTrue(h.state.zoomed)
        near(500.0, (h.state.visible.start + h.state.visible.endInclusive) / 2, 5.0)
        assertNull(h.state.range)
        assertNull(h.state.marker)
    }

    @Test fun escapeTakesADragBack() = run(StackHarness(ChartState(0.0..1000.0, marker = 200.0))) { h ->
        chart().performMouseInput { drag(h.at(200.0), h.at(600.0), release = false) }
        waitForIdle()
        near(600.0, h.state.marker)
        chart().performKeyInput { pressKey(Key.Escape) }
        assertEquals(200.0, h.state.marker)
        assertEquals("marker 200", h.events.last())
        // What the pointer does until its release no longer counts.
        chart().performMouseInput { moveTo(h.at(800.0)); release() }
        waitForIdle()
        assertEquals(200.0, h.state.marker)
        // The next press does.
        chart().performMouseInput { click(h.at(500.0)) }
        near(500.0, h.state.marker)
    }

    @Test fun theBoxShowsTheValueUnderThePointer() = run { h ->
        chart().performMouseInput { moveTo(h.at(500.0)) }
        waitForIdle()
        near(500.0, h.state.pointed)
        chart().performMouseInput { exit(Offset(-10f, -10f)) }
        waitForIdle()
        assertNull(h.state.pointed)
    }

    @Test fun aTablesOwnPlacesAreTaken() {
        val table = ChartSeries.table("Curve", doubleArrayOf(0.0, 100.0, 450.0, 1000.0), doubleArrayOf(0.1, 0.4, 0.9, 0.8))
        run(StackHarness(series = table)) { h ->
            chart().performMouseInput { click(h.at(380.0)) }
            waitForIdle()
            assertEquals(450.0, h.state.marker)
            chart().performMouseInput { drag(h.at(120.0), h.at(900.0)) }
            waitForIdle()
            assertEquals(100.0..1000.0, h.state.range)
        }
    }

    @Test fun addressesAreWhole() {
        val state = ChartState(0.0..100_003.0)
        run(StackHarness(state, ChartAxis.address())) { h ->
            chart().performMouseInput { click(h.at(333.3)) }
            assertEquals(state.marker, Math.floor(state.marker!!))
            chart().performMouseInput { drag(h.at(50_000.0), h.at(100_003.0) + Offset(5f, 0f)) }
            waitForIdle()
            // The last address there is, not the first one after it.
            assertEquals(100_002.0, state.range!!.endInclusive)
        }
    }

    /** The pointer's icon changes as it leaves the marker; the press that begins then must not be lost. */
    @Test fun aRangeCanBeginRightAfterTheMarkerWasPut() = run { h ->
        chart().performMouseInput { click(h.at(300.0)) }
        waitForIdle()
        chart().performMouseInput { drag(h.at(500.0), h.at(700.0)) }
        waitForIdle()
        near(500.0, h.state.range?.start)
        near(300.0, h.state.marker)
    }

    @Test fun aDisabledChartTakesNothing() = run { h ->
        h.enabled = false
        waitForIdle()
        chart().performMouseInput { click(h.at(300.0)) }
        waitForIdle()
        assertNull(h.state.marker)
        assertTrue(h.events.isEmpty())
    }

    @Test fun oneStateKeepsChartsTogether() = runComposeUiTest {
        val state = ChartState(0.0..10.0)
        setBtContent {
            Column {
                for (n in listOf("a", "b")) LineChart(n, listOf(ChartSeries.even(n, FloatArray(10))), ChartAxis.linear(), Modifier.testTag(n).size(300.dp, 150.dp), state = state)
            }
        }
        onNodeWithTag("a").performMouseInput { click(center) }
        waitForIdle()
        assertNotNull(state.marker)
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        // The other chart says the same place with its own values.
        assertEquals(onNodeWithTag("a").said().replace("a 0", "b 0"), onNodeWithTag("b").said())
        assertTrue(": b 0" in onNodeWithTag("b").said(), onNodeWithTag("b").said())
    }

    @Test fun pointingMarkingAndChoosingDoNotReduceTheValuesAgain() {
        var reads = 0
        val source = ColumnSource { from, to, into ->
            if (into.size > 1) reads++
            into.low.fill(0.2f); into.high.fill(0.8f); into.mean.fill(((from + to) / 2000).toFloat())
        }
        run(StackHarness(series = ChartSeries.columns("Source", source))) { h ->
            chart().performMouseInput { click(h.at(100.0)) }
            waitForIdle()
            val before = reads
            chart().performMouseInput { for (i in 1..9) moveTo(h.at(100.0 * i)); drag(h.at(100.0), h.at(300.0)); drag(h.at(500.0), h.at(800.0)) }
            waitForIdle()
            assertNotNull(h.state.range)
            assertEquals(before, reads)
            h.state.zoomBy(2.0)
            waitForIdle()
            assertEquals(before + 1, reads)
        }
    }

    /** An application that forgets to remember its arrays must not hang: found while this was written. */
    @Test(timeout = 20_000) fun seriesMadeAnewEachTimeDoNotSpin() = runComposeUiTest {
        var n by mutableStateOf(0)
        setBtContent { LineChart("Values $n", listOf(ChartSeries.even("a", FloatArray(100) { it.toFloat() })), ChartAxis.linear(), Modifier.testTag("chart").size(300.dp, 150.dp)) }
        waitForIdle()
        n++
        waitForIdle()
        chart().performMouseInput { click(center) }
        waitForIdle()
    }
}
