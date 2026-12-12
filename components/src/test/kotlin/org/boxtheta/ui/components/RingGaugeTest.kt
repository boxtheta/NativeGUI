package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.math.abs
import androidx.compose.ui.graphics.Color

@OptIn(ExperimentalTestApi::class)
class RingGaugeTest {
    /** Edge pixels of a stroked circle carry a little anti-aliasing: compare within 4 % per channel. */
    private fun assertNear(expected: Color, actual: Color, message: String? = null) {
        val d = maxOf(abs(expected.red - actual.red), abs(expected.green - actual.green), abs(expected.blue - actual.blue))
        assertTrue(d < 0.04f, "${message ?: ""} expected $expected, was $actual")
    }

    private fun state(s: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, s)
    private fun figure(s: String) = SemanticsMatcher.expectValue(RingFigureKey, s)
    private fun range(v: Float, max: Float) = SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(v, 0f..max))
    private val meter = SemanticsMatcher.keyIsDefined(RingFigureKey)

    @Test fun textsAsBundleJsPrintsThem() {
        val pct = RingSpec.percent(1820.0, 2400.0)
        assertEquals("76", RingSpec.figure(pct))
        assertEquals("75.8 %", RingSpec.percentText(pct))
        assertEquals("18.5 %", RingSpec.percentText(18.5))
        assertEquals("64 %", RingSpec.percentText(64.0))
        assertEquals(100.0, RingSpec.percent(130.0, 100.0), "clamped")
        assertEquals(0.0, RingSpec.percent(-4.0, 100.0), "clamped")
        assertEquals(37f, RingSpec.radius(RingGaugeSize.Lg)) // 80 / 2 − 6 / 2
        assertEquals(22f, RingSpec.radius(RingGaugeSize.Md))
        assertEquals(8.5f, RingSpec.radius(RingGaugeSize.Sm))
    }

    @Test fun meterCarriesLabelValueTextAndRange() = runComposeUiTest {
        setBtContent { RingGauge(1820.0, max = 2400.0, label = "LUT utilization", valueText = "1 820 / 2 400", size = RingGaugeSize.Lg) }
        onNodeWithContentDescription("LUT utilization")
            .assert(state("1 820 / 2 400"))
            .assert(range(1820f, 2400f))
            .assert(figure("76"))
        // The printed label and value are aria-hidden: only the meter is read.
        onNodeWithText("LUT UTILIZATION").assertDoesNotExist()
        onNodeWithText("1 820 / 2 400").assertDoesNotExist()
        onAllNodes(isFocusable()).assertCountEquals(0)
    }

    @Test fun withoutValueTextThePercentageIsTheValue() = runComposeUiTest {
        setBtContent { RingGauge(18.5, label = "node 0x12", size = RingGaugeSize.Sm) }
        onNodeWithContentDescription("node 0x12").assert(state("18.5 %")).assert(range(18.5f, 100f)).assert(figure(""))
    }

    @Test fun withoutAValueTheRingIsEmptyAndReadsNoReading() = runComposeUiTest {
        setBtContent { RingGauge(label = "node 0x21") }
        onNodeWithContentDescription("node 0x21")
            .assert(state("No reading"))
            .assert(figure("—"))
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
    }

    @Test fun overMaxIsClampedOnTheRingButTheReadingStays() = runComposeUiTest {
        setBtContent { RingGauge(130.0, label = "Over") }
        onNodeWithContentDescription("Over").assert(state("100 %")).assert(range(100f, 100f)).assert(figure("100"))
    }

    @Test fun dialSizesAndSideText() = runComposeUiTest {
        setBtContent {
            Column {
                RingGauge(64.0, Modifier.testTag("md"))
                RingGauge(42.0, Modifier.testTag("sm"), size = RingGaugeSize.Sm)
                RingGauge(23.0, Modifier.testTag("lg"), max = 24.0, label = "BRAM", valueText = "23 / 24 blocks", size = RingGaugeSize.Lg)
                RingGauge(40.0, Modifier.testTag("md-label"), label = "Stack")
                RingGauge(40.0, Modifier.testTag("no-value"), label = "Stack", showValue = false)
            }
        }
        // md without label or valueText: the dial alone.
        onNodeWithTag("md").assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        // sm always prints the value beside the 20 px dial (gap space-2), on one 16 px line.
        onNodeWithTag("sm").assertHeightIsEqualTo(20.dp)
        assertNotEquals(20f, onNodeWithTag("sm").fetchSemanticsNode().size.width.toFloat())
        onNodeWithTag("lg").assertHeightIsEqualTo(80.dp)
        // Label 16 + value 16 beside a 48 px dial; showValue = false leaves the label only.
        onNodeWithTag("md-label").assertHeightIsEqualTo(48.dp)
        val withValue = onNodeWithTag("md-label").fetchSemanticsNode().size.width
        val labelOnly = onNodeWithTag("no-value").fetchSemanticsNode().size.width
        assertEquals(withValue, labelOnly, "the label is the wider of the two here")
    }

    @Test fun bandFillsClockwiseFromTwelveInTheTone() = runComposeUiTest {
        setBtContent(dark = true) {
            Column {
                RingGauge(30.0, Modifier.testTag("ink"), size = RingGaugeSize.Lg)
                RingGauge(30.0, Modifier.testTag("fault"), size = RingGaugeSize.Lg, tone = ProgressTone.Fault)
            }
        }
        val dark = BtColorTokens.dark
        val ink = onNodeWithTag("ink").captureToImage().toPixelMap()
        // Band centre radius 37 around (40, 40): 1 o'clock is filled, 6 and 11 o'clock show the track.
        assertNear(dark.ink, ink[40 + 13, 40 - 35]) // just right of 12 o'clock
        assertNear(dark.lineStrong, ink[40, 40 + 37]) // 6 o'clock
        assertNear(dark.lineStrong, ink[3, 40]) // 9 o'clock
        val fault = onNodeWithTag("fault").captureToImage().toPixelMap()
        assertNear(dark.fault, fault[40 + 13, 40 - 35])
    }

    @Test fun valueChangesMoveTheBandOverDurationBase() = runComposeUiTest {
        mainClock.autoAdvance = false
        var v by mutableStateOf(0.0)
        setBtContent(dark = true) { RingGauge(v, Modifier.testTag("r"), size = RingGaugeSize.Lg) }
        mainClock.advanceTimeByFrame()
        v = 100.0
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(48) // about a third of 160 ms: past 3 o'clock is not filled yet
        val dark = BtColorTokens.dark
        val mid = onNodeWithTag("r").captureToImage().toPixelMap()
        assertNear(dark.lineStrong, mid[40, 40 + 37], "6 o'clock not yet filled")
        mainClock.advanceTimeBy(200)
        val end = onNodeWithTag("r").captureToImage().toPixelMap()
        assertNear(dark.ink, end[40, 40 + 37], "filled at the end")
        onNode(meter).assert(state("100 %"))
    }

    @Test fun reducedMotionMovesTheBandAtOnce() = runComposeUiTest {
        mainClock.autoAdvance = false
        var v by mutableStateOf(0.0)
        setBtContent(dark = true, reducedMotion = true) { RingGauge(v, Modifier.testTag("r"), size = RingGaugeSize.Lg) }
        mainClock.advanceTimeByFrame()
        v = 100.0
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        assertNear(BtColorTokens.dark.ink, onNodeWithTag("r").captureToImage().toPixelMap()[40, 40 + 37])
    }
}
