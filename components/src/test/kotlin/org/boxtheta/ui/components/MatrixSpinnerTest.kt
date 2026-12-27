package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.MatrixSpinnerPattern.Shuttle
import org.boxtheta.ui.components.MatrixSpinnerPattern.Sweep
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MatrixSpinnerTest {
    @Test fun theSizesAreThoseOfTheDesign() = runComposeUiTest {
        setBtContent { Row { MatrixSpinnerSize.entries.forEach { MatrixSpinner(Modifier.testTag(it.name), size = it) } } }
        fun size(tag: String, width: Dp, height: Dp) = onNodeWithTag(tag).assertWidthIsEqualTo(width).assertHeightIsEqualTo(height)
        size("Sm", 31.dp, 21.dp)
        size("Md", 62.dp, 42.dp)
        size("Lg", 93.dp, 63.dp)
    }

    /**
     * bundle.css, `@keyframes bt-matrix-shuttle-0` to `-3` and `bt-matrix-sweep-0` to `-6`: a cell rests until the first
     * percentage, has turned from the second to the third, and rests again from the fourth on.
     */
    @Test fun theCellsTurnWhenTheKeyframesSay() {
        val shuttle = listOf(listOf(0, 15, 65, 80), listOf(5, 20, 60, 75), listOf(10, 25, 55, 70), listOf(15, 30, 50, 65))
        val sweep = listOf(
            listOf(0, 15, 68, 83), listOf(3, 18, 65, 80), listOf(6, 21, 62, 77), listOf(9, 24, 59, 74), listOf(12, 27, 56, 71), listOf(15, 30, 53, 68),
            listOf(18, 33, 50, 65),
        )
        for ((pattern, keyframes) in listOf(Shuttle to shuttle, Sweep to sweep)) keyframes.forEachIndexed { step, percent ->
            val (rests, turned, turns, back) = percent.map { it * MatrixSpinnerSpec.PERIOD_MILLIS / 100L }
            fun at(t: Long) = MatrixSpinnerSpec.turned(pattern, step, t)
            val name = "$pattern $step"
            for (t in listOf(0L, rests, back, 1999L, 2000L, 2000 + rests)) assertEquals(0f, at(t), 1e-4f, "$name rests at $t ms")
            for (t in listOf(turned, 1000L, turns, 2000 + turned)) assertEquals(1f, at(t), 1e-4f, "$name has turned at $t ms")
            for (t in listOf(rests + 60, turns + 60)) assertTrue(at(t) in 0.05f..0.95f, "$name is on its way at $t ms: ${at(t)}")
            // Each way is eased by itself: fast first.
            assertTrue(at(rests + 100) > 0.6f && at(turns + 100) < 0.4f, name)
        }
    }

    @Test fun theStepsCrossByRowsAndByDiagonals() {
        fun steps(p: MatrixSpinnerPattern) = (0..3).map { row -> (0..3).map { MatrixSpinnerSpec.step(p, row, it) } }
        assertEquals(listOf(listOf(0, 0, 0, 0), listOf(1, 1, 1, 1), listOf(2, 2, 2, 2), listOf(3, 3, 3, 3)), steps(Shuttle))
        assertEquals(listOf(listOf(0, 1, 2, 3), listOf(1, 2, 3, 4), listOf(2, 3, 4, 5), listOf(3, 4, 5, 6)), steps(Sweep))
    }

    private val ink = Color.Black
    private val signal = BtColorTokens.light.signal

    private fun near(a: Color, b: Color) = abs(a.red - b.red) < 0.02f && abs(a.green - b.green) < 0.02f && abs(a.blue - b.blue) < 0.02f

    /** The cells of a large matrix that are filled, as rows of `#` and `o`: each cell is 9 px, 12 px from the next, from (24, 9) on. */
    private fun PixelMap.weave(): List<String> = (0..3).map { row ->
        (0..3).joinToString("") { column ->
            val x = 24 + 12 * column
            val y = 9 + 12 * row
            val edge = this[x + 1, y + 1]
            val middle = this[x + 4, y + 4]
            when {
                near(edge, signal) && near(middle, signal) -> "#"
                near(edge, ink) && !near(middle, ink) && !near(middle, signal) -> "o"
                else -> "?"
            }
        }
    }

    private fun weaveAt(millis: Long, pattern: MatrixSpinnerPattern, direction: LayoutDirection = LayoutDirection.Ltr): List<String> {
        var result = emptyList<String>()
        runComposeUiTest {
            mainClock.autoAdvance = false
            setBtContent {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    MatrixSpinner(Modifier.testTag("m"), size = MatrixSpinnerSize.Lg, pattern = pattern, color = ink)
                }
            }
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeBy(millis)
            result = onNodeWithTag("m").captureToImage().toPixelMap().weave()
        }
        return result
    }

    private val weave = listOf("#o#o", "o#o#", "#o#o", "o#o#")
    private val inverted = listOf("o#o#", "#o#o", "o#o#", "#o#o")

    @Test fun theWeaveIsInvertedAndRestored() {
        for (p in MatrixSpinnerPattern.entries) {
            assertEquals(weave, weaveAt(0, p), "$p at rest")
            assertEquals(inverted, weaveAt(840, p), "$p has crossed")
            assertEquals(weave, weaveAt(1900, p), "$p has come back")
        }
    }

    @Test fun rightToLeftTheFirstCellIsAtTheRight() {
        assertEquals(weave.map { it.reversed() }, weaveAt(0, Shuttle, LayoutDirection.Rtl))
    }

    @Test fun theBracketsStandAroundTheCells() = runComposeUiTest {
        setBtContent { MatrixSpinner(Modifier.testTag("m"), size = MatrixSpinnerSize.Lg, color = ink) }
        val p = onNodeWithTag("m").captureToImage().toPixelMap()
        // 93 × 63: bars 6 wide, arms 18 long.
        for (x in listOf(0, 5, 87, 92)) for (y in listOf(0, 31, 62)) assertTrue(near(p[x, y], ink), "the bar at $x, $y")
        for (x in listOf(17, 75)) for (y in listOf(0, 5, 57, 62)) assertTrue(near(p[x, y], ink), "the arm at $x, $y")
        for ((x, y) in listOf(18 to 2, 74 to 2, 6 to 6, 86 to 56, 46 to 2, 46 to 60)) assertTrue(!near(p[x, y], ink), "nothing at $x, $y")
    }

    @Test fun underReducedMotionTheCellsHoldStillAndFade() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(reducedMotion = true) { MatrixSpinner(Modifier.testTag("m"), size = MatrixSpinnerSize.Lg, color = ink) }
        mainClock.advanceTimeByFrame()
        fun pixels() = onNodeWithTag("m").captureToImage().toPixelMap()
        val rest = pixels()
        assertEquals(weave, rest.weave())
        mainClock.advanceTimeBy(LoaderSpec.CALM_PERIOD_MILLIS / 2L)
        val faded = pixels()
        assertTrue(faded[25, 10].blue > 0.3f && !near(faded[25, 10], signal), "the first cell has faded")
        assertTrue(near(faded[25 + 12, 10], faded[25 + 12, 11]) && !near(faded[25 + 12, 10], ink), "a hollow one too")
        assertTrue(near(faded[2, 30], ink), "the brackets have not")
    }

    @Test fun itIsReadOutAsBusyWithItsLabel() = runComposeUiTest {
        setBtContent {
            Row {
                MatrixSpinner(Modifier.testTag("plain"))
                MatrixSpinner(Modifier.testTag("shown"), showLabel = true, label = "Reading store")
            }
        }
        for ((tag, label) in listOf("plain" to "Loading", "shown" to "Reading store")) {
            onNodeWithTag(tag)
                .assert(hasContentDescription(label))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        }
        // 12 between the matrix and its label, which is 16 high.
        onNodeWithTag("shown").assertHeightIsEqualTo((42 + 12 + 16).dp)
    }
}
