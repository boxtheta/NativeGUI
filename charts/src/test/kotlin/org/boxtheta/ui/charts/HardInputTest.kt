@file:OptIn(ExperimentalTestApi::class)

package org.boxtheta.ui.charts

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.junit.Test
import kotlin.random.Random

/**
 * Data as it should not be but will be: nothing, one value, no numbers, numbers far apart, charts of a few pixels, and
 * data that gets shorter under the pointer. Nothing may throw and nothing may go on for ever; what is drawn is not looked
 * at here. The random numbers are the same at each run.
 */
class HardInputTest {
    private val sizes = listOf(0 to 0, 1 to 1, 3 to 40, 40 to 3, 17 to 60, 90 to 30, 300 to 200)
    private val keys = listOf(
        Key.DirectionRight, Key.DirectionLeft, Key.DirectionUp, Key.DirectionDown, Key.PageUp, Key.PageDown, Key.MoveHome, Key.MoveEnd,
        Key.Plus, Key.Minus, Key.Zero, Key.Enter, Key.Escape,
    )

    private fun Random.value(): Double = when (nextInt(12)) {
        0 -> Double.NaN
        1 -> Double.POSITIVE_INFINITY
        2 -> Double.NEGATIVE_INFINITY
        3 -> 0.0
        4 -> 1e300
        5 -> -1e-300
        6 -> 9007199254740992.0
        else -> nextDouble(-100.0, 100.0)
    }

    /** Plays with each of [scenes] in turn, in one composition, so that each has to do with what the one before left. */
    private fun play(seed: Int, scenes: List<@Composable (Modifier) -> Unit>) = runComposeUiTest {
        val r = Random(seed)
        var scene by mutableStateOf(scenes[0])
        var size by mutableStateOf(300 to 200)
        setBtContent { scene(Modifier.testTag("chart").size(size.first.dp, size.second.dp)) }
        for (next in scenes) {
            scene = next
            size = 300 to 200
            waitForIdle()
            repeat(4) { act(r) }
            size = sizes[r.nextInt(sizes.size)]
            waitForIdle()
            onRoot().captureToImage()
            act(r)
        }
    }

    private fun ComposeUiTest.act(r: Random) {
        fun at() = Offset(r.nextInt(310).toFloat(), r.nextInt(210).toFloat())
        when (r.nextInt(4)) {
            0 -> onRoot().performMouseInput { moveTo(at()) }
            1 -> onRoot().performMouseInput { moveTo(at()); press(); if (r.nextBoolean()) { moveTo(at()); moveTo(at()) }; release() }
            2 -> onRoot().performMouseInput { moveTo(at()); scroll(r.nextInt(-3, 4).toFloat()) }
            else -> {
                chart().requestFocus()
                chart().performKeyInput { repeat(3) { val k = keys[r.nextInt(keys.size)]; if (r.nextBoolean()) pressKey(k) else withKeyDown(Key.ShiftLeft) { pressKey(k) } } }
            }
        }
        waitForIdle()
    }

    @Test(timeout = 60_000) fun lines() {
        val r = Random(1)
        // One state for all of it: the marker and the range are left over from other data.
        val state = ChartState(0.0..100.0, marker = 1e9, range = -5.0..3.0)
        play(1, List(60) { n ->
            val count = listOf(0, 1, 2, 3, 200)[r.nextInt(5)]
            val length = listOf(1e-9, 1.0, 100.0, 9e15)[r.nextInt(4)]
            val series = List(r.nextInt(0, 7)) { k ->
                if (r.nextBoolean()) ChartSeries.even("s$k", FloatArray(count) { r.value().toFloat() }, step = length / count.coerceAtLeast(1))
                else ChartSeries.table("t$k", DoubleArray(count) { it * length / count }, DoubleArray(count) { r.value() }, if (r.nextBoolean()) ChartLine.Steps else ChartLine.Straight, fill = r.nextBoolean())
            }
            val stacked = r.nextInt(3) == 0
            val y = if (!stacked && r.nextInt(3) == 0) ChartAxis.logarithmic() else ChartAxis.linear()
            val x = listOf(ChartAxis.linear(), ChartAxis.address(), ChartAxis.percent())[r.nextInt(3)]
            val findings = List(r.nextInt(4)) { ChartFinding(r.nextDouble(-1.0, 2.0) * length, "f$it") }
            val status = if (r.nextInt(4) == 0) ChartStatus.Working(r.nextDouble()) else ChartStatus.Ready
            val scene: @Composable (Modifier) -> Unit = { m ->
                remember(length) { state.extent = 0.0..length }
                ChartStack(state, x, m, findings = findings, gaps = listOf(ChartGap(-length, length / 9)), status = status) {
                    repeat(1 + n % 3) { lines("Chart $it", series, y, stacked = stacked) }
                }
            }
            scene
        })
    }

    @Test(timeout = 60_000) fun bars() {
        val r = Random(2)
        var selected by mutableStateOf<IntRange?>(3..900)
        play(2, List(60) {
            val counts = LongArray(listOf(0, 1, 2, 50, 256, 5000)[r.nextInt(6)]) { if (r.nextInt(3) == 0) 0L else r.nextLong(0, listOf(2L, 1000L, Long.MAX_VALUE / 10_000)[r.nextInt(3)]) }
            val bins = listOf(ChartBins.whole(-3), ChartBins.even(0.0..1e-9), ChartBins.even(-1e15..1e15), ChartBins.named(List(counts.size) { "n$it" }))[r.nextInt(4)]
            val y = if (r.nextBoolean()) ChartAxis.logarithmic() else ChartAxis.linear()
            val scene: @Composable (Modifier) -> Unit = { m -> Histogram("Bars", counts, bins, m, y, selected, { selected = it }, {}) }
            scene
        })
    }

    @Test(timeout = 60_000) fun cells() {
        val r = Random(3)
        var selected by mutableStateOf<ChartCell?>(ChartCell(900, 900))
        play(3, List(60) {
            val across = listOf(0, 1, 5, 400)[r.nextInt(4)]
            val down = listOf(0, 1, 5, 300)[r.nextInt(4)]
            val values = DoubleArray(across * down) { r.value() }
            val scene: @Composable (Modifier) -> Unit = { m -> HeatMap("Cells", ChartBins.named(List(across) { "c$it" }), ChartBins.named(List(down) { "r$it" }), values, m, selected = selected, onSelect = { selected = it }) }
            scene
        })
    }
}
