package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class LoaderTest {
    private fun busy(label: String) = hasContentDescription(label)
        .and(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
        .and(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

    /*
     * The pixel tests read the mark's geometry from LoaderMarkShape, so they hold for any mark of the shape Loader.kt
     * animates: two turning parts left and right of a fixed one, the same after half a turn. At lg (64 px) a view-box
     * unit is 0.64 px and the view box origin, about which the parts turn, is the pixel (32, 32). The boxes are
     * lazy: the paths need Compose's graphics, registered once a Compose test runs.
     */
    private val unit = 64f / LoaderSpec.VIEW_BOX

    /** The pixels of a view-box rectangle at lg, [inset] pixels in from each edge: x0, y0, x1, y1 (end exclusive). */
    private fun pixels(r: Rect, inset: Int = 1): IntArray = intArrayOf(
        floor((r.left - LoaderSpec.VIEW_BOX_MIN) * unit).toInt() + inset,
        floor((r.top - LoaderSpec.VIEW_BOX_MIN) * unit).toInt() + inset,
        ceil((r.right - LoaderSpec.VIEW_BOX_MIN) * unit).toInt() - inset,
        ceil((r.bottom - LoaderSpec.VIEW_BOX_MIN) * unit).toInt() - inset,
    )

    /** The left turning part's box at rest. */
    private val leftBox: Rect by lazy { LoaderSpec.Paths.filter { it.turns }.minBy { it.bounds.left }.bounds }

    /** Where [leftBox] lies after a quarter turn clockwise, (x, y) to (-y, x): across the top. */
    private val topBox by lazy { Rect(-leftBox.bottom, leftBox.left, -leftBox.top, leftBox.right) }

    /** The fixed part's box. */
    private val fixedBox: Rect by lazy { LoaderSpec.Paths.single { !it.turns }.bounds }

    /** Share of the pixels in the rectangle for which [test] holds. */
    private fun PixelMap.share(r: Rect, inset: Int = 1, test: (Color) -> Boolean): Float {
        val (x0, y0, x1, y1) = pixels(r, inset)
        var n = 0
        for (x in x0 until x1) for (y in y0 until y1) if (test(this[x, y])) n++
        return n / ((x1 - x0) * (y1 - y0)).toFloat()
    }

    /** Share of bright pixels (the dark theme's `ink` mark on black). */
    private fun PixelMap.inkShare(r: Rect, inset: Int = 1) = share(r, inset) { it.red > 0.5f }

    /**
     * Share of pixels with any ink at all, however faint; 2 pixels in from the edges, where the box of a part at rest
     * may touch a corner of [topBox].
     */
    private fun PixelMap.anyInk(r: Rect, inset: Int = 2) = share(r, inset) { it.red > 0.02f }

    /** Mean red of the pixels in the rectangle. */
    private fun PixelMap.meanRed(r: Rect, inset: Int = 1): Float {
        val (x0, y0, x1, y1) = pixels(r, inset)
        var sum = 0f
        for (x in x0 until x1) for (y in y0 until y1) sum += this[x, y].red
        return sum / ((x1 - x0) * (y1 - y0))
    }

    @Test fun keyframesFollowBundleCss() {
        assertEquals(0f, LoaderSpec.angle(0))
        assertEquals(90f, LoaderSpec.angle(420), 0.5f, "half of the 840 ms turn, eased symmetrically")
        assertTrue(LoaderSpec.angle(100) < 10f, "cubic-bezier(.65, 0, .35, 1) starts slowly")
        assertEquals(180f, LoaderSpec.angle(840), 0.01f)
        assertEquals(180f, LoaderSpec.angle(1100), "70 %–100 %: hold")
        assertEquals(0f, LoaderSpec.angle(1200), "the next cycle")
        assertEquals(1f, LoaderSpec.calmAlpha(0))
        assertEquals(0.675f, LoaderSpec.calmAlpha(400), 0.001f, "ease-in-out is symmetric")
        assertEquals(0.35f, LoaderSpec.calmAlpha(800), 0.001f)
        assertEquals(1f, LoaderSpec.calmAlpha(1600), 0.001f)
    }

    // In a Compose test, like the others: the paths need Compose's graphics, which it registers.
    @Test fun markHasTwoTurningPartsAroundAFixedOne() = runComposeUiTest {
        assertEquals(3, LoaderSpec.Paths.size)
        val turning = LoaderSpec.Paths.filter { it.turns }
        assertEquals(2, turning.size)
        assertTrue(turning.minOf { it.bounds.right } < fixedBox.left && turning.maxOf { it.bounds.left } > fixedBox.right, "left and right of the fixed part")
        assertTrue(fixedBox.top > topBox.bottom, "the fixed part stays clear of the band a turning part sweeps through")
    }

    @Test fun outerPartsTurnAQuarterIn420MsWithTheTestClock() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = true) { Loader(Modifier.testTag("l")) }
        mainClock.advanceTimeByFrame()
        val t0 = onNodeWithTag("l").captureToImage().toPixelMap()
        val rest = t0.inkShare(leftBox)
        assertTrue(rest > 0.3f, "t = 0: the left part stands at the left, was $rest")
        assertEquals(0f, t0.anyInk(topBox), "t = 0: nothing above the centre part")
        mainClock.advanceTimeBy(420)
        val quarter = onNodeWithTag("l").captureToImage().toPixelMap()
        // The outer half of the left part's box: its inner half can still hold an end of a part not quite a quarter on.
        val outerHalf = Rect(leftBox.left, leftBox.top, leftBox.center.x, leftBox.bottom)
        assertEquals(0f, quarter.anyInk(outerHalf, inset = 1), "turned: the left side is empty")
        // About a quarter (85–90° within a frame of the clock): the left part lies across the top.
        val top = quarter.inkShare(topBox)
        assertTrue(top > 0.6f * rest, "turned a quarter: the left part lies across the top, was $top (at rest $rest)")
        mainClock.advanceTimeBy(500) // 920 ms: in the 70–100 % hold, half a turn
        val half = onNodeWithTag("l").captureToImage().toPixelMap().inkShare(leftBox)
        assertTrue(half > 0.9f * rest, "half a turn: a part on the left again, was $half (at rest $rest)")
    }

    @Test fun underReducedMotionTheOuterPartsFadeInPlace() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = true, reducedMotion = true) { Loader(Modifier.testTag("l")) }
        mainClock.advanceTimeByFrame()
        val t0 = onNodeWithTag("l").captureToImage().toPixelMap()
        val ink = BtColorTokens.dark.ink
        assertTrue(t0.share(leftBox) { it == ink } > 0.2f, "t = 0: opaque")
        mainClock.advanceTimeBy(800) // the 50 % key of bt-loader-calm: opacity .35
        val px = onNodeWithTag("l").captureToImage().toPixelMap()
        assertEquals(0f, px.anyInk(topBox), "no turn under reduced motion")
        assertEquals(0.35f, px.meanRed(leftBox) / t0.meanRed(leftBox), 0.03f, "the left part at 35 % over black")
        // The fixed part does not fade.
        assertEquals(t0.meanRed(fixedBox), px.meanRed(fixedBox), 0.001f)
        assertTrue(px.share(fixedBox) { it == ink } > 0.2f, "the fixed part is still ink")
    }

    @Test fun statusWithLabelAndBusy() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column {
                Loader(Modifier.testTag("plain"))
                Loader(Modifier.testTag("shown"), showLabel = true, label = "Connecting to board")
                Box(Modifier.width(300.dp)) { Loader(Modifier.testTag("overlay"), overlay = true, inline = true, label = "Opening report") }
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("plain").assert(busy("Loading"))
        onNodeWithTag("shown").assert(busy("Connecting to board"))
        // The shown label is not read a second time as text.
        assertEquals(0, onAllNodesWithText("CONNECTING TO BOARD").fetchSemanticsNodes().size)
        onNodeWithTag("overlay").assert(busy("Opening report"))
    }

    @Test fun sizesOfBundleCss() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column {
                Loader(Modifier.testTag("md"), size = LoaderSize.Md)
                Loader(Modifier.testTag("lg"))
                Loader(Modifier.testTag("xl"), size = LoaderSize.Xl, variant = LoaderVariant.Tile)
                // 96 + space-3 + 16 px label; "CONNECTING TO BOARD" is 19 × (7.2 + 0.96) = 155.04 (browser 155.05).
                Loader(Modifier.testTag("labelled"), size = LoaderSize.Xl, showLabel = true, label = "Connecting to board")
                Box(Modifier.width(312.dp)) { Loader(Modifier.testTag("inline"), overlay = true, inline = true) }
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("md").assertWidthIsEqualTo(48.dp).assertHeightIsEqualTo(48.dp)
        onNodeWithTag("lg").assertWidthIsEqualTo(64.dp).assertHeightIsEqualTo(64.dp)
        onNodeWithTag("xl").assertWidthIsEqualTo(96.dp).assertHeightIsEqualTo(96.dp)
        onNodeWithTag("labelled").assertWidthIsEqualTo(155.dp).assertHeightIsEqualTo(124.dp)
        onNodeWithTag("inline").assertWidthIsEqualTo(312.dp).assertHeightIsEqualTo(240.dp)
    }

    @Test fun tileIsInkWithTheMarkInSurfaceAndPlainIgnoresTheContentColour() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent(dark = false) {
            Column {
                Loader(Modifier.testTag("tile"), variant = LoaderVariant.Tile)
                androidx.compose.runtime.CompositionLocalProvider(org.boxtheta.ui.theme.LocalBtContentColor provides BtColorTokens.light.signal) {
                    Loader(Modifier.testTag("plain"))
                }
            }
        }
        mainClock.advanceTimeByFrame()
        val l = BtColorTokens.light
        val tile = onNodeWithTag("tile").captureToImage().toPixelMap()
        // Halfway between the tile's left edge and the leftmost part, on the middle row.
        val groundX = floor((LoaderSpec.Paths.minOf { it.bounds.left } - LoaderSpec.VIEW_BOX_MIN) * unit / 2).toInt()
        assertEquals(l.ink, tile[groundX, 32], "tile ground")
        assertTrue(tile.share(leftBox) { it == l.surface } > 0.2f, "the left part in surface")
        val plain = onNodeWithTag("plain").captureToImage().toPixelMap()
        assertTrue(plain.share(leftBox) { it == l.ink } > 0.2f, ".bt-loader sets ink itself")
    }

    @Test fun takesNoTabStop() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Loader(overlay = true, inline = true, showLabel = true)
                Loader()
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun windowOverlayCoversWhatIsBelow() = runComposeUiTest {
        mainClock.autoAdvance = false
        var clicks = 0
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Button("Below", { clicks++ }, Modifier.testTag("below"))
                Loader(overlay = true, label = "Starting session")
            }
        }
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        onNodeWithTag("below").performClick()
        mainClock.advanceTimeByFrame()
        assertEquals(0, clicks, "position: fixed; inset: 0 over the window takes the click")
    }
}
