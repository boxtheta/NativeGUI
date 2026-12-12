package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SkeletonTest {
    @Test fun pulseFollowsBundleCss() {
        assertEquals(1f, SkeletonSpec.pulseAlpha(0))
        assertEquals(0.75f, SkeletonSpec.pulseAlpha(350), 0.001f, "ease-in-out is symmetric: half-way at a quarter cycle")
        assertEquals(0.5f, SkeletonSpec.pulseAlpha(700), 0.001f, "the 50 % key")
        assertEquals(1f, SkeletonSpec.pulseAlpha(1400), 0.001f)
    }

    @Test fun pulsesWithTheTestClock() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = true) { Skeleton(Modifier.testTag("s").width(100.dp)) }
        mainClock.advanceTimeByFrame()
        val line = BtColorTokens.dark.line
        assertEquals(line, onNodeWithTag("s").captureToImage().toPixelMap()[50, 6], "t = 0: opaque line colour")
        mainClock.advanceTimeBy(700)
        val half = onNodeWithTag("s").captureToImage().toPixelMap()[50, 6]
        assertEquals(line.red * 0.5f, half.red, 0.02f, "the 50 % key: half opacity over black")
        mainClock.advanceTimeBy(700)
        assertEquals(line.red, onNodeWithTag("s").captureToImage().toPixelMap()[50, 6].red, 0.02f, "back to opaque")
    }

    @Test fun underReducedMotionThereIsNoPulse() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = true, reducedMotion = true) { Skeleton(Modifier.testTag("s").width(100.dp)) }
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(700)
        assertEquals(BtColorTokens.dark.line, onNodeWithTag("s").captureToImage().toPixelMap()[50, 6], "animation: none")
    }

    @Test fun geometryOfBundleCssAndJs() = runComposeUiTest {
        setBtContent {
            Column(Modifier.width(360.dp)) {
                Skeleton(Modifier.testTag("one"), width = SkeletonWidth.Percent(40f), height = 20.dp)
                Skeleton(Modifier.testTag("three"), lines = 3)
                Skeleton(Modifier.testTag("fixed"), width = SkeletonWidth.Fixed(120.dp))
            }
        }
        onNodeWithTag("one").assertWidthIsEqualTo(360.dp).assertHeightIsEqualTo(20.dp)
        onNodeWithTag("three").assertHeightIsEqualTo(52.dp) // 3 × 12 + 2 × space-2
        val px = onNodeWithTag("three").captureToImage().toPixelMap()
        val line = BtColorTokens.light.line
        assertEquals(line, px[200, 46], "the last line reaches 60 % (216 px)")
        assertEquals(BtColorTokens.light.surface, px[230, 46], "and no further")
        assertEquals(line, px[350, 26], "the other lines are full width")
        val one = onNodeWithTag("one").captureToImage().toPixelMap()
        assertEquals(line, one[140, 10])
        assertEquals(BtColorTokens.light.surface, one[148, 10], "40 % of 360 = 144 px")
        val fixed = onNodeWithTag("fixed").captureToImage().toPixelMap()
        assertEquals(BtColorTokens.light.surface, fixed[124, 6], "120 px")
    }

    @Test fun hiddenFromAssistiveTechnologyAndNotFocusable() = runComposeUiTest {
        setBtContent { Skeleton(Modifier.testTag("s"), lines = 2) }
        onNodeWithTag("s", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.HideFromAccessibility))
            .assert(!isFocusable())
        assertEquals(0, onNodeWithTag("s", useUnmergedTree = true).fetchSemanticsNode().children.size)
    }
}
