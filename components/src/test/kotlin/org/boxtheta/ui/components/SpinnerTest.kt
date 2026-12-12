package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SpinnerTest {
    @Test fun keyframesFollowBundleCss() {
        val p = SpinnerSpec.PERIOD_MILLIS
        assertEquals(0b001, SpinnerSpec.mask(0, p), "t=0: the first cell is lit, the others wait for their delay")
        assertEquals(0b001, SpinnerSpec.mask(296, p))
        assertEquals(0b010, SpinnerSpec.mask(300, p))
        assertEquals(0b100, SpinnerSpec.mask(600, p))
        assertEquals(0b001, SpinnerSpec.mask(900, p))
        assertEquals(297, SpinnerSpec.nextChange(0, p))
        assertEquals(300, SpinnerSpec.nextChange(297, p))
        // Reduced motion: 2.7 s cycle with the same delays, so the cells overlap.
        val r = SpinnerSpec.REDUCED_PERIOD_MILLIS
        assertEquals(0b001, SpinnerSpec.mask(0, r))
        assertEquals(0b111, SpinnerSpec.mask(600, r))
        assertTrue(SpinnerSpec.lit(2, 1400, r))
        assertFalse(SpinnerSpec.lit(0, 1000, r))
    }

    @Test fun cellsAreBarsOfTheCssSize() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent { Spinner(Modifier.testTag("s"), size = SpinnerSize.Sm) }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("s").assertWidthIsEqualTo(13.dp).assertHeightIsEqualTo(8.dp) // 3 × 3 + 2 × 2
        onNodeWithTag("s").assert(hasContentDescription("Loading"))
    }

    private fun luminance(c: Color) = (c.red + c.green + c.blue) / 3f

    @Test fun stepsWithTheTestClock() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = true) { Spinner(Modifier.testTag("s"), size = SpinnerSize.Lg) }
        mainClock.advanceTimeByFrame()
        fun lit(): List<Boolean> {
            val px = onNodeWithTag("s").captureToImage().toPixelMap()
            return (0..2).map { i -> luminance(px[i * 8 + 3, 8]) > 0.5f } // 6 px cells, 2 px gaps
        }
        assertEquals(listOf(true, false, false), lit())
        mainClock.advanceTimeBy(310)
        assertEquals(listOf(false, true, false), lit())
        mainClock.advanceTimeBy(300)
        assertEquals(listOf(false, false, true), lit())
    }

    @Test fun underReducedMotionTheSameStepsTakeThreeTimesLonger() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = true, reducedMotion = true) { Spinner(Modifier.testTag("s"), size = SpinnerSize.Lg) }
        mainClock.advanceTimeByFrame()
        fun lit(): List<Boolean> {
            val px = onNodeWithTag("s").captureToImage().toPixelMap()
            return (0..2).map { i -> luminance(px[i * 8 + 3, 8]) > 0.5f }
        }
        assertEquals(listOf(true, false, false), lit())
        mainClock.advanceTimeBy(310) // the second cell's 300 ms delay is unchanged; each stays lit for 891 ms
        assertEquals(listOf(true, true, false), lit())
        mainClock.advanceTimeBy(300)
        assertEquals(listOf(true, true, true), lit(), "animation-duration: 2.7s, not stopped")
        mainClock.advanceTimeBy(400) // ~1010 ms: the first cell has gone dim
        assertEquals(listOf(false, true, true), lit())
    }

    @Test fun busyStatusWithLabelAndNoTabStop() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Spinner(Modifier.testTag("s"), label = "Fetching logs")
                Button("Working", {}, Modifier.testTag("busy"), loading = true)
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("s")
            .assert(hasContentDescription("Fetching logs"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
        // Inside a loading Button the spinner does not turn the button into a progress indicator.
        onNodeWithTag("busy").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun frozenRenderShowsTheFirstFrameAtCssOpacity() {
        val r = BtRenderer.render(40, dark = true, scale = 1) { Spinner(size = SpinnerSize.Lg) }
        val bmp = Bitmap.makeFromImage(Image.makeFromEncoded(r.png))
        fun rgb(x: Int, y: Int) = bmp.getColor(x, y) and 0xFFFFFF
        assertEquals(0xEEF0F2, rgb(3, 8), "lit cell: ink")
        // 25 % of ink (#EEF0F2) over the black ground.
        val dim = rgb(11, 8)
        assertEquals(60, (dim shr 16) and 0xFF, "dim cell red at 25 %")
        assertEquals(dim, rgb(19, 8))
    }
}
