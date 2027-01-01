@file:OptIn(ExperimentalTestApi::class)

package org.boxtheta.ui.charts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HeatMapTest {
    private val speed = ChartBins.named(ChartFixtures.speeds, "Engine speed", "rpm")
    private val load = ChartBins.named(ChartFixtures.loads, "Load", "%")
    private val whole: (Double) -> String = { ChartNumbers.decimal(it, 0) }

    // Pictures.

    @Test fun table() = shot("heat", 640.dp, 340.dp, Offset(300f, 150f)) { HeatMap("Ignition advance", speed, load, ChartFixtures.map, it, "°", format = whole, selected = ChartCell(9, 6)) }
    @Test fun tableNarrow() = shot("heat-narrow", 260.dp, 280.dp, Offset(100f, 150f)) { HeatMap("Ignition advance", speed, load, ChartFixtures.map, it, "°", 0.0..40.0) }
    @Test fun rightToLeft() = shot("heat-rtl", 640.dp, 340.dp) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HeatMap("Ignition advance", speed, load, ChartFixtures.map, it, "°", selected = ChartCell(0, 0)) }
    }
    @Test fun gaps() = shot("heat-gaps", 480.dp, 200.dp) { HeatMap("Correction", ChartBins.whole(1), ChartBins.named(listOf("A", "B", "C")), DoubleArray(24) { i -> if (i % 5 == 2) Double.NaN else i - 9.0 }, it, "%", status = ChartStatus.Working(0.8)) }
    @Test fun bytePairs() = shot("heat-pairs", 420.dp, 420.dp, Offset(200f, 150f)) {
        HeatMap("Byte pairs", ChartBins.bytes("Second"), ChartBins.bytes("First"), DoubleArray(65536) { i -> val a = i / 256; val b = i % 256; if (a in 0x20..0x7E && b in 0x20..0x7E) 6.0 + (a * b % 7) / 3.0 else if (a == 0) 9.0 - b / 40.0 else (a * 31 + b * 17) % 13 / 5.0 }, it)
    }
    @Test fun nothing() = shot("heat-empty", 480.dp, 200.dp) { HeatMap("Correction", speed, load, DoubleArray(140) { Double.NaN }, it) }

    // Behaviour.

    private inner class Harness {
        var selected by mutableStateOf<ChartCell?>(null)
        val opened = mutableListOf<ChartCell>()
        val menus = mutableListOf<ChartCell>()
        lateinit var ink: ChartInk

        fun show(test: ComposeUiTest) = test.setBtContent {
            ink = rememberChartInk()
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                HeatMap("Ignition advance", speed, load, ChartFixtures.map, Modifier.testTag("chart").size(640.dp, 300.dp), "°", format = whole, selected = selected, onSelect = { selected = it }, onOpen = { opened += it }, onContextMenu = { cell, _ -> menus += cell })
                Button("After", {}, Modifier.testTag("after"))
            }
        }

        fun at(column: Int, row: Int): Offset =
            CellController().also { it.ink = ink; it.cells = Cells.of("Ignition advance", speed, load, ChartFixtures.map, "°", null, whole) }.layout(Size(640f, 300f))!!.area(ChartCell(column, row)).center
    }

    private fun run(test: ComposeUiTest.(Harness) -> Unit) = runComposeUiTest {
        val h = Harness()
        h.show(this)
        waitForIdle()
        test(h)
    }

    private fun ComposeUiTest.press(key: Key) {
        chart().performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun aClickChoosesACellAndAnotherOneOnItTakesItBack() = run { h ->
        chart().performMouseInput { click(h.at(3, 5)) }
        waitForIdle()
        assertEquals(ChartCell(3, 5), h.selected)
        chart().assertIsFocused()
        mainClock.advanceTimeBy(1000)
        chart().performMouseInput { click(h.at(3, 5)) }
        waitForIdle()
        assertNull(h.selected)
        // Pressed in one cell and let go in another is no click.
        chart().performMouseInput { moveTo(h.at(1, 1)); press(); moveTo(h.at(6, 6)); release() }
        waitForIdle()
        assertNull(h.selected)
    }

    @Test fun aDoubleClickAndEnterOpen() = run { h ->
        chart().performMouseInput { doubleClick(h.at(3, 5)) }
        waitForIdle()
        press(Key.DirectionDown)
        press(Key.Enter)
        assertEquals(listOf(ChartCell(3, 5), ChartCell(3, 6)), h.opened)
    }

    @Test fun aMenuIsForACell() = run { h ->
        chart().performMouseInput { click(h.at(3, 5), MouseButton.Secondary) }
        waitForIdle()
        assertNull(h.selected)
        chart().performMouseInput { click(h.at(6, 2)) }
        waitForIdle()
        press(MenuKey)
        chart().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) } }
        press(Key.F10)
        assertEquals(listOf(ChartCell(3, 5), ChartCell(6, 2), ChartCell(6, 2)), h.menus)
    }

    @Test fun arrowsGoFromCellToCell() = run { h ->
        onNodeWithTag("before").requestFocus()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        chart().assertIsFocused()
        press(Key.DirectionDown)
        assertEquals(ChartCell(0, 0), h.selected)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertEquals(ChartCell(1, 1), h.selected)
        press(Key.MoveEnd)
        press(Key.PageDown)
        press(Key.DirectionRight)
        press(Key.DirectionDown)
        assertEquals(ChartCell(13, 9), h.selected)
        press(Key.MoveHome)
        press(Key.PageUp)
        assertEquals(ChartCell(0, 0), h.selected)
        press(Key.Escape)
        assertNull(h.selected)
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun aScreenReaderHearsTheCell() = run { h ->
        assertTrue(chart().said().startsWith("Engine speed: 600 rpm to 6500 rpm. Load: 10 % to 100 %. Ignition advance: "), chart().said())
        chart().performMouseInput { click(h.at(0, 0)) }
        waitForIdle()
        assertEquals("600 rpm, 10 %: 10°", chart().said())
    }

    @Test fun theShadesReachFromTheLowestToTheHighest() {
        fun of(range: ClosedFloatingPointRange<Double>?, vararg v: Double) = Cells.of("t", ChartBins.whole(), ChartBins.named(listOf("a")), v, null, range, null).scale.let { it.from..it.to }
        assertEquals(900.0..1000.0, of(null, 905.0, 987.0))
        assertEquals(0.0..5.0, of(0.0..5.0, 905.0, 987.0))
        assertEquals(3.5..10.5, of(null, 7.0, 7.0))
        assertEquals("0.00300", Cells.of("t", ChartBins.whole(), ChartBins.named(listOf("a")), doubleArrayOf(0.003, 0.003), null, null, null).text(0.003))
        assertEquals(0.0..1.0, of(null, Double.NaN))
    }

    @Test fun theNumberOfValuesMustFit() {
        assertFailsWith<IllegalArgumentException> { Cells.of("t", ChartBins.named(listOf("a", "b")), ChartBins.named(listOf("a", "b")), DoubleArray(3), null, null, null) }
        assertFailsWith<IllegalArgumentException> { Cells.of("t", ChartBins.whole(), ChartBins.whole(), DoubleArray(4), null, null, null) }
        assertEquals(8, Cells.of("t", ChartBins.whole(), ChartBins.named(listOf("a", "b")), DoubleArray(16), null, null, null).across)
    }

    @Test fun columnsAndRowsMayBothBePartsOfARange() {
        val t = Cells.of("t", ChartBins.even(0.0..8.0, count = 4), ChartBins.whole(1), DoubleArray(12), null, null, null)
        assertEquals(4 to 3, t.across to t.down)
        assertEquals("2 – 4, 3", t.place(ChartCell(1, 2)))
        assertFailsWith<IllegalArgumentException> { Cells.of("t", ChartBins.even(0.0..8.0, count = 5), ChartBins.whole(1), DoubleArray(12), null, null, null) }
        assertFailsWith<IllegalArgumentException> { ChartBins.whole(count = 0) }
    }

    @Test fun theKeyboardGoesOnFromWhatTheApplicationShows() = run { h ->
        chart().performMouseInput { click(h.at(3, 5)) }
        waitForIdle()
        h.selected = ChartCell(8, 1)
        waitForIdle()
        press(Key.DirectionRight)
        assertEquals(ChartCell(9, 1), h.selected)
        press(Key.Escape)
        assertEquals("Nothing selected", chart().said())
    }

    /** The scale's labels had no place between two ends that had changed places. */
    @Test fun lowerThanALineOfTextItIsStillDrawn() {
        for (height in listOf(1, 20, 40, 60)) shot("heat-low", 300.dp, height.dp) { HeatMap("Low", ChartBins.whole(1), ChartBins.named(listOf("a", "b")), DoubleArray(20) { v -> v.toDouble() }, it) }
    }

    @Test fun aDoubleClickOnTheChosenCellIsSaid() = run { h ->
        h.selected = ChartCell(3, 5)
        waitForIdle()
        chart().performMouseInput { doubleClick(h.at(3, 5)) }
        waitForIdle()
        assertEquals(ChartCell(3, 5), h.selected)
        assertTrue("no" !in chart().said() && chart().said().endsWith("°"), chart().said())
    }
}
