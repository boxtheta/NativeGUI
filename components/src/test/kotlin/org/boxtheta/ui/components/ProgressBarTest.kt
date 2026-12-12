package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ProgressBarTest {
    private fun range(info: ProgressBarRangeInfo) = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, info)

    /** Track columns (inside the 1 px border, on the middle row of the 6 px fill) that are [color]. */
    private fun PixelMap.columns(color: Color): List<Int> = (1 until width - 1).filter { this[it, 4] == color }

    @Test fun valueTextAsBundleJsPrintsIt() {
        assertEquals("67 %", ProgressSpec.defaultValueText(ProgressSpec.percent(142f, 212f)))
        assertEquals("71.5 %", ProgressSpec.defaultValueText(71.5f))
        assertEquals("33.3 %", ProgressSpec.defaultValueText(33.33f))
        assertEquals("0 %", ProgressSpec.defaultValueText(0f))
        assertEquals("100 %", ProgressSpec.defaultValueText(ProgressSpec.percent(250f, 200f)), "clamped to 100")
        assertEquals(-1f, ProgressSpec.slide(0), "translateX(-100%)")
        assertEquals(1.2f, ProgressSpec.slide(600), 0.001f, "linear: half-way to translateX(340%)")
    }

    @Test fun progressSemanticsWithLabelAndValueText() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column {
                ProgressBar(142f, max = 212f, label = "Simulation", valueText = "142 / 212 tests")
                ProgressBar(250f, max = 200f, label = "Overrun")
                ProgressBar(label = "Implementing")
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithContentDescription("Simulation")
            .assert(range(ProgressBarRangeInfo(142f, 0f..212f)))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "142 / 212 tests"))
        onNodeWithContentDescription("Overrun").assert(range(ProgressBarRangeInfo(200f, 0f..200f)))
        onNodeWithContentDescription("Implementing").assert(range(ProgressBarRangeInfo.Indeterminate))
        // The head reads the label as written (shown uppercase) and the value.
        onNodeWithText("Simulation").assertExists()
        onNodeWithText("142 / 212 tests").assertExists()
        onNodeWithText("100 %").assertExists()
    }

    @Test fun geometryOfBundleCss() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column(Modifier.width(420.dp)) {
                ProgressBar(142f, Modifier.testTag("value"), max = 212f, label = "Simulation", valueText = "142 / 212 tests")
                ProgressBar(modifier = Modifier.testTag("ind"), label = "Implementing")
                ProgressBar(modifier = Modifier.testTag("bare"))
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("value").assertHeightIsEqualTo(28.dp) // head 16 (12 px line-height normal) + space-1 + 8
        onNodeWithTag("ind").assertHeightIsEqualTo(26.dp) // head 14 (11 px label alone) + 4 + 8
        onNodeWithTag("bare").assertHeightIsEqualTo(8.dp) // no head: 6 + 2 × 1 border
        val track = onNodeWithTag("value").captureToImage().toPixelMap()
        val l = BtColorTokens.light
        // The track starts 20 px down; its row 24 is the fill's middle. 142 / 212 of 418 = 279.97 px.
        val row = (1 until 419).filter { track[it, 24] == l.signal }
        assertEquals(1, row.first())
        assertEquals(280, row.size)
        assertEquals(l.line, track[0, 24], "1 px line border")
        assertEquals(l.surfaceSunken, track[300, 24], "surface-sunken track")
    }

    @Test fun indeterminateSlidesWithTheTestClock() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent { ProgressBar(modifier = Modifier.testTag("p").width(202.dp)) }
        mainClock.advanceTimeByFrame()
        val signal = BtColorTokens.light.signal
        assertEquals(emptyList(), onNodeWithTag("p").captureToImage().toPixelMap().columns(signal), "t = 0: translateX(-100%), off the track")
        mainClock.advanceTimeBy(600)
        // 30 % of 200 = 60 px, moved by 1.2 widths: x 72–132 inside the border (give or take a frame).
        val mid = onNodeWithTag("p").captureToImage().toPixelMap().columns(signal)
        assertEquals(60, mid.size)
        assertTrue(mid.first() in 64..80, "fill starts at ${mid.first()}")
    }

    @Test fun underReducedMotionIndeterminateFillsTheTrackAt40Percent() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(reducedMotion = true) { ProgressBar(modifier = Modifier.testTag("p").width(202.dp)) }
        mainClock.advanceTimeByFrame()
        val l = BtColorTokens.light
        fun fill() = onNodeWithTag("p").captureToImage().toPixelMap()[100, 4]
        val first = fill()
        assertEquals(l.signal.red * 0.4f + l.surfaceSunken.red * 0.6f, first.red, 0.02f, "signal at 40 % over surface-sunken")
        mainClock.advanceTimeBy(600)
        assertEquals(first, fill(), "animation: none")
        assertEquals(first, onNodeWithTag("p").captureToImage().toPixelMap()[2, 4], "width: 100%")
    }

    @Test fun valueChangesMoveTheFillOver160MsOrAtOnceUnderReducedMotion() {
        for (reduced in listOf(false, true)) runComposeUiTest {
            mainClock.autoAdvance = false
            var value by mutableFloatStateOf(0f)
            setBtContent(reducedMotion = reduced) { ProgressBar(value, Modifier.testTag("p").width(202.dp)) }
            mainClock.advanceTimeByFrame()
            val signal = BtColorTokens.light.signal
            // Head 16 + space-1: the track starts at y 20, its fill's middle row is 24.
            fun filled() = onNodeWithTag("p").captureToImage().toPixelMap().let { px -> (1 until 201).count { px[it, 24] == signal } }
            assertEquals(0, filled())
            value = 100f
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeBy(80)
            if (reduced) assertEquals(200, filled(), "transition: none") else assertTrue(filled() in 70..130, "linear: about half after 80 ms, was ${filled()}")
            mainClock.advanceTimeBy(160)
            assertEquals(200, filled())
        }
    }

    @Test fun takesNoTabStop() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                ProgressBar(30f, label = "Synthesis")
                ProgressBar(label = "Implementing")
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("after").assertIsFocused()
    }
}
