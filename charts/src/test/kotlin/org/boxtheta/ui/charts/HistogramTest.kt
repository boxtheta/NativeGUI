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
import androidx.compose.ui.test.performMultiModalInput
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HistogramTest {
    private val log = ChartAxis.logarithmic()

    // Pictures.

    @Test fun byteValues() = shot("bytes", 640.dp, 260.dp) { Histogram("Byte values", ChartFixtures.byteCounts, ChartBins.bytes(), it, log) }
    @Test fun byteValuesLinear() = shot("bytes-linear", 640.dp, 260.dp, Offset(400f, 100f)) { Histogram("Byte values", ChartFixtures.byteCounts, ChartBins.bytes(), it) }
    @Test fun byteValuesWide() = shot("bytes-wide", 1240.dp, 260.dp, Offset(400f, 100f)) { Histogram("Byte values", ChartFixtures.byteCounts, ChartBins.bytes("Value"), it, log, selected = 0x20..0x7E, onSelect = {}) }
    @Test fun byteValuesNarrow() = shot("bytes-narrow", 260.dp, 180.dp, Offset(120f, 100f)) { Histogram("Byte values", ChartFixtures.byteCounts, ChartBins.bytes(), it, log, selected = 0x48..0x48) }
    @Test fun distribution() = shot("distribution", 480.dp, 240.dp, Offset(330f, 100f)) {
        val n = LongArray(50).also { n -> for (e in ChartFixtures.entropy) n[(e * 50).toInt().coerceAtMost(49)]++ }
        Histogram("Entropy, blocks of 4 KB", n, ChartBins.even(0.0..1.0, "Entropy"), it)
    }
    @Test fun few() = shot("bars-named", 360.dp, 200.dp) { Histogram("Sections", longArrayOf(3, 1, 0, 2), ChartBins.named(listOf("Code", "Data", "Unused", "Tables")), it) }
    @Test fun working() = shot("bars-working", 480.dp, 200.dp) { Histogram("Byte values", ChartFixtures.byteCounts, ChartBins.bytes(), it, log, status = ChartStatus.Working(0.42)) }
    @Test fun nothing() = shot("bars-empty", 480.dp, 200.dp) { Histogram("Byte values", LongArray(256), ChartBins.bytes(), it, log) }
    @Test fun rightToLeft() = shot("bars-rtl", 640.dp, 260.dp, Offset(200f, 100f)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Histogram("Byte values", ChartFixtures.byteCounts, ChartBins.bytes(), it, log, selected = 0x80..0xFF) }
    }

    // Behaviour.

    private class Harness(counts: LongArray = LongArray(100) { it.toLong() + 1 }, val choose: Boolean = true) {
        var counts by mutableStateOf(counts)
        var enabled by mutableStateOf(true)
        val menus = mutableListOf<Int>()

        /** What the application does with a choice: it shows it, unless a test says otherwise. */
        var answer: (IntRange?) -> Unit = { selected = it }
        var selected by mutableStateOf<IntRange?>(null)
        val opened = mutableListOf<Int>()
        lateinit var ink: ChartInk
        val bins = ChartBins.whole()

        fun show(test: ComposeUiTest) = test.setBtContent {
            ink = rememberChartInk()
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Histogram("Values", counts, bins, Modifier.testTag("chart").size(640.dp, 200.dp), selected = selected, onSelect = if (choose) { { answer(it) } } else null, onOpen = { opened += it }, onContextMenu = { bar, _ -> menus += bar }, enabled = enabled)
                Button("After", {}, Modifier.testTag("after"))
            }
        }

        fun at(bar: Int): Offset {
            val l = BarController().also { it.ink = ink; it.bars = Bars("Values", counts, bins, ChartAxis.linear(), ChartColor.Series1) }.layout(Size(640f, 200f))!!
            return Offset(l.x(bar) + l.slot / 2, (l.top + l.bottom) / 2)
        }
    }

    private fun run(h: Harness = Harness(), test: ComposeUiTest.(Harness) -> Unit) = runComposeUiTest {
        h.show(this)
        waitForIdle()
        test(h)
    }

    private fun ComposeUiTest.press(key: Key, shift: Boolean = false) {
        chart().performKeyInput { if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key) }
        waitForIdle()
    }

    @Test fun aClickChoosesABarAndAnotherOneOnItTakesItBack() = run { h ->
        chart().performMouseInput { click(h.at(42)) }
        waitForIdle()
        assertEquals(42..42, h.selected)
        chart().assertIsFocused()
        mainClock.advanceTimeBy(1000)
        chart().performMouseInput { click(h.at(42)) }
        waitForIdle()
        assertNull(h.selected)
    }

    @Test fun aDragChoosesSeveralAndShiftClickReachesFurther() = run { h ->
        chart().performMouseInput { moveTo(h.at(60)); press(); moveTo(h.at(50)); moveTo(h.at(20)); release() }
        waitForIdle()
        assertEquals(20..60, h.selected)
        mainClock.advanceTimeBy(1000)
        chart().performMultiModalInput { key { keyDown(Key.ShiftLeft) }; mouse { click(h.at(80)) }; key { keyUp(Key.ShiftLeft) } }
        waitForIdle()
        assertEquals(60..80, h.selected)
    }

    @Test fun escapeTakesADragBack() = run { h ->
        h.selected = 5..6
        waitForIdle()
        chart().performMouseInput { moveTo(h.at(60)); press(); moveTo(h.at(50)); moveTo(h.at(20)) }
        waitForIdle()
        assertEquals(20..60, h.selected)
        press(Key.Escape)
        assertEquals(5..6, h.selected)
        chart().performMouseInput { moveTo(h.at(90)); release() }
        waitForIdle()
        assertEquals(5..6, h.selected)
        press(Key.Escape)
        assertNull(h.selected)
    }

    @Test fun aDoubleClickAndEnterOpen() = run { h ->
        chart().performMouseInput { doubleClick(h.at(42)) }
        waitForIdle()
        assertEquals(listOf(42), h.opened)
        assertEquals(42..42, h.selected)
        press(Key.DirectionRight)
        press(Key.Enter)
        assertEquals(listOf(42, 43), h.opened)
    }

    @Test fun theKeyboardGoesFromBarToBar() = run { h ->
        onNodeWithTag("before").requestFocus()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        chart().assertIsFocused()
        press(Key.DirectionRight)
        assertEquals(0..0, h.selected)
        press(Key.PageDown)
        press(Key.DirectionRight)
        assertEquals(11..11, h.selected)
        press(Key.DirectionRight, shift = true)
        press(Key.DirectionRight, shift = true)
        assertEquals(11..13, h.selected)
        press(Key.DirectionLeft)
        assertEquals(12..12, h.selected)
        press(Key.MoveEnd)
        assertEquals(99..99, h.selected)
        press(Key.DirectionRight)
        assertEquals(99..99, h.selected)
        press(Key.MoveHome)
        press(Key.DirectionLeft)
        assertEquals(0..0, h.selected)
        onRoot().performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun aScreenReaderHearsTheBar() = run { h ->
        assertEquals("0 to 99. Highest: 99: 100 times, 2.0 % of all".replace("2.0", "2"), chart().said())
        chart().requestFocus()
        press(Key.MoveEnd)
        assertEquals("99: 100 times, 2 % of all", chart().said())
        press(Key.DirectionLeft, shift = true)
        assertEquals("98 – 99: 199 times, 3.9 % of all", chart().said())
        press(Key.Escape)
        assertEquals("Nothing selected", chart().said())
    }

    @Test fun withoutOnSelectItIsStillReadByKeyboard() = run(Harness(choose = false)) { h ->
        chart().requestFocus()
        press(Key.MoveEnd)
        assertNull(h.selected)
        assertEquals("99: 100 times, 2 % of all", chart().said())
        press(Key.Enter)
        assertEquals(listOf(99), h.opened)
        chart().performMouseInput { moveTo(h.at(60)); press(); moveTo(h.at(20)); release() }
        waitForIdle()
        assertNull(h.selected)
    }

    @Test fun binsHaveTheirNames() {
        assertEquals("0x48 'H'", ChartBins.bytes().name(0x48, 256))
        assertEquals("0x00", ChartBins.bytes().name(0, 256))
        assertEquals("0x20 – 0x7E", ChartBins.bytes().range(0x20..0x7E, 256))
        assertEquals("0.42 – 0.44", ChartBins.even(0.0..1.0).name(21, 50))
        assertEquals("0.42 – 1.00", ChartBins.even(0.0..1.0).range(21..49, 50))
        assertEquals("1,200 rpm", ChartBins.whole(1000, unit = "rpm").name(200, 500))
        assertEquals("b – c", ChartBins.named(listOf("a", "b", "c")).range(1..2, 3))
    }

    @Test fun aValueThatOccursOnceHasABarOnALogarithmicAxis() {
        val once = Bars("x", longArrayOf(1, 0, 1000), ChartBins.whole(), log, ChartColor.Series1)
        assertTrue(once.scale.place(1.0) > 0.05)
        assertEquals(1000.0, once.scale.to, 1e-9)
    }

    @Test fun labelsUnderBarsNeverOverlap() = runComposeUiTest {
        lateinit var ink: ChartInk
        setBtContent { ink = rememberChartInk() }
        waitForIdle()
        val all = listOf(ChartBins.bytes() to 256, ChartBins.whole(1000) to 7001, ChartBins.even(0.0..1.0) to 50, ChartBins.named(List(30) { "Section $it" }) to 30)
        for ((bins, n) in all) for (width in 160..1900 step 31) for (chosen in listOf(null, 0..n / 9, n / 2..n / 2, n - 2..n - 1)) {
            val l = BarLayout(40f, width - 6f, 20f, 150f, emptyList(), n)
            val flag = chosen?.let { r -> val w = ink.flagWidth(bins.range(r, n)); AxisText("", ((l.x(r.first) + l.x(r.last + 1) - w) / 2).coerceIn(34f, maxOf(34f, width - w)), w) }
            val labels = (binTexts(bins, l, width.toFloat(), ink, flag).second + listOfNotNull(flag)).sortedBy { it.left }
            labels.zipWithNext { a, b -> assertTrue(a.left + a.width < b.left, "$width: ${a.text}, ${b.text}") }
            assertTrue(labels.isNotEmpty())
        }
    }

    @Test fun aHundredThousandBarsAreDrawnWithTheirHighest() = shot("bars-many", 640.dp, 200.dp) {
        Histogram("Sizes", LongArray(100_000) { i -> if (i == 77_777) 900 else (i % 97).toLong() }, ChartBins.whole(), it)
    }

    @Test fun theKeyboardGoesOnFromWhatTheApplicationShows() = run { h ->
        chart().performMouseInput { click(h.at(10)) }
        waitForIdle()
        h.selected = 40..42
        waitForIdle()
        press(Key.DirectionRight, shift = true)
        assertEquals(40..43, h.selected)
        press(Key.DirectionRight)
        assertEquals(44..44, h.selected)
        // Back to what the last key chose before the application spoke up is its own choice too.
        h.selected = 44..60
        waitForIdle()
        press(Key.DirectionLeft)
        assertEquals(59..59, h.selected)
    }

    @Test fun afterADragWasTakenBackTheKeyboardGoesOnFromBefore() = run { h ->
        h.selected = 5..7
        waitForIdle()
        chart().performMouseInput { moveTo(h.at(30)); press(); moveTo(h.at(35)); moveTo(h.at(50)) }
        waitForIdle()
        press(Key.Escape)
        assertEquals(5..7, h.selected)
        chart().performMouseInput { release() }
        press(Key.DirectionRight)
        assertEquals(8..8, h.selected)
    }

    @Test fun takingAChoiceBackIsSaid() = run { h ->
        chart().performMouseInput { click(h.at(10)) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        chart().performMouseInput { click(h.at(10)) }
        waitForIdle()
        assertNull(h.selected)
        assertEquals("Nothing selected", chart().said())
    }

    @Test fun whatWasSaidKeepsUpWithTheCounts() = run { h ->
        chart().performMouseInput { click(h.at(10)) }
        waitForIdle()
        assertTrue(chart().said().startsWith("10: 11 times"), chart().said())
        h.counts = LongArray(100) { 7 }
        waitForIdle()
        assertTrue(chart().said().startsWith("10: 7 times"), chart().said())
        h.counts = LongArray(3) { 7 }
        waitForIdle()
        assertTrue(chart().said().startsWith("0 to 2"), chart().said())
    }

    @Test fun theBarsMayGoInTheMiddleOfADrag() = run { h ->
        chart().performMouseInput { moveTo(h.at(30)); press(); moveTo(h.at(50)) }
        waitForIdle()
        for (n in listOf(4, 0)) {
            h.counts = LongArray(n) { 1 }
            waitForIdle()
            chart().performMouseInput { moveBy(Offset(9f, 0f)) }
            waitForIdle()
        }
        chart().performMouseInput { release() }
        waitForIdle()
    }

    @Test fun switchedOffInADragItKeepsWhatIsChosen() = run { h ->
        chart().performMouseInput { moveTo(h.at(30)); press(); moveTo(h.at(40)) }
        waitForIdle()
        h.enabled = false
        waitForIdle()
        h.enabled = true
        waitForIdle()
        chart().performMouseInput { moveTo(h.at(60)); release() }
        waitForIdle()
        assertEquals(30..40, h.selected)
    }

    @Test fun aMenuIsForABar() = run { h ->
        chart().performMouseInput { click(h.at(12), MouseButton.Secondary) }
        waitForIdle()
        assertNull(h.selected)
        chart().performMouseInput { click(h.at(20)) }
        waitForIdle()
        press(Key.F10, shift = true)
        press(MenuKey)
        press(Key.Menu)
        press(Key.F10)
        assertEquals(listOf(12, 20, 20, 20), h.menus)
    }

    @Test fun partsOfARangeHaveTheirEndsInFull() {
        assertEquals("0.125 – 0.250", ChartBins.even(0.0..1.0).name(1, 8))
        assertEquals("0.5 – 1.5", ChartBins.even(0.5..4.5).name(0, 4))
        assertEquals("0.333 – 0.667", ChartBins.even(0.0..1.0).name(1, 3))
    }

    private fun fours(r: IntRange?): IntRange? = r?.let { it.first / 4 * 4..it.last / 4 * 4 + 3 }

    @Test fun anApplicationMayRoundWhatIsChosen() = run { h ->
        h.answer = { h.selected = fours(it) }
        chart().performMouseInput { moveTo(h.at(10)); press() }
        for (bar in listOf(9, 7, 3)) {
            chart().performMouseInput { moveTo(h.at(bar)) }
            waitForIdle()
        }
        assertEquals(0..11, h.selected)
        chart().performMouseInput { release() }
        waitForIdle()
        assertTrue(chart().said().startsWith("0 – 11: "), chart().said())
        // And with the keyboard, to the left and to the right: from group to group.
        h.selected = 40..40
        waitForIdle()
        repeat(3) { press(Key.DirectionLeft, shift = true) }
        assertEquals(28..43, h.selected)
        h.selected = 80..80
        waitForIdle()
        repeat(3) { press(Key.DirectionRight, shift = true) }
        assertEquals(80..91, h.selected)
    }

    @Test fun anApplicationMayAnswerLate() = run { h ->
        chart().requestFocus()
        h.selected = 10..10
        waitForIdle()
        val asked = mutableListOf<IntRange?>()
        h.answer = { asked += it; if (asked.size > 1) h.selected = asked[asked.size - 2] }
        repeat(3) { press(Key.DirectionLeft, shift = true) }
        assertEquals(listOf<IntRange?>(9..10, 8..10, 7..10), asked.toList())
    }

    @Test fun anApplicationMayRefuse() = run { h ->
        chart().requestFocus()
        h.answer = {}
        repeat(3) { press(Key.DirectionRight) }
        assertNull(h.selected)
        assertTrue(chart().said().startsWith("2: "), chart().said())
    }

    @Test fun aChoiceThatWasTakenBackDoesNotComeAgain() = run { h ->
        fun left(right: Int) = press(Key.DirectionRight, shift = true).also { assertEquals(right - 1..right, h.selected) }
        chart().requestFocus()
        // By the application.
        h.selected = 10..20
        waitForIdle()
        h.selected = null
        waitForIdle()
        left(21)
        // By Escape.
        press(Key.DirectionRight, shift = true)
        press(Key.Escape)
        assertNull(h.selected)
        left(23)
        press(Key.Escape)
        // By Escape in a drag: the keyboard is where it was before.
        chart().performMouseInput { moveTo(h.at(60)); press(); moveTo(h.at(50)); moveTo(h.at(30)) }
        waitForIdle()
        press(Key.Escape)
        chart().performMouseInput { release() }
        assertNull(h.selected)
        left(24)
    }

    @Test fun aDoubleClickOnTheChosenBarIsSaid() = run { h ->
        h.selected = 10..10
        waitForIdle()
        chart().performMouseInput { doubleClick(h.at(10)) }
        waitForIdle()
        assertEquals(10..10, h.selected)
        assertEquals(listOf(10), h.opened)
        assertTrue(chart().said().startsWith("10: "), chart().said())
    }
}
