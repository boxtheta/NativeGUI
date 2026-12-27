package org.boxtheta.ui.components

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runDesktopComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TooltipTest {
    private val tip = "Worst negative slack, post-route"

    @Test fun hoverShowsItAndLeavingHidesIt() = runComposeUiTest {
        setBtContent {
            Box(Modifier.padding(80.dp)) { Tooltip(tip) { Button("WNS", {}, Modifier.testTag("b")) } }
        }
        onNode(hasText(tip)).assertDoesNotExist()
        onNodeWithTag("b").performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performMouseInput { moveTo(Offset(-40f, -40f)) }
        waitForIdle()
        onNode(hasText(tip)).assertDoesNotExist()
    }

    @Test fun keyboardFocusShowsItAndBlurHidesIt() = runComposeUiTest {
        setBtContent {
            Column(Modifier.padding(80.dp)) {
                Tooltip(tip) { Button("WNS", {}, Modifier.testTag("b")) }
                Button("Next", {}, Modifier.testTag("next"))
            }
        }
        onNodeWithTag("b").requestFocus()
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("next").assertIsFocused() // the tooltip took no Tab stop
        onNode(hasText(tip)).assertDoesNotExist()
    }

    @Test fun escHidesItAndStillReachesTheSurroundingLayer() = runComposeUiTest {
        var outerEsc = 0
        setBtContent {
            Box(Modifier.padding(80.dp).onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) outerEsc++; false }) {
                Tooltip(tip) { Button("WNS", {}, Modifier.testTag("b")) }
            }
        }
        onNodeWithTag("b").requestFocus()
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNode(hasText(tip)).assertDoesNotExist()
        onNodeWithTag("b").assertIsFocused()
        assertEquals(1, outerEsc)
    }

    @Test fun theTooltipIsNotFocusable() = runComposeUiTest {
        setBtContent { Box(Modifier.padding(80.dp)) { Tooltip(tip, open = true) { Button("WNS", {}) } } }
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNode(hasText(tip) and isFocusable()).assertDoesNotExist()
    }

    @Test fun openForcesItShownOrHidden() = runComposeUiTest {
        setBtContent {
            Column(Modifier.padding(80.dp)) {
                Tooltip("forced on", open = true) { Button("A", {}) }
                Tooltip("forced off", open = false) { Button("B", {}, Modifier.testTag("off")) }
            }
        }
        waitForIdle()
        onNodeWithText("forced on").assertExists()
        onNodeWithTag("off").requestFocus()
        onNodeWithTag("off").performMouseInput { moveTo(center) }
        waitForIdle()
        onNode(hasText("forced off")).assertDoesNotExist()
    }

    @Test fun topSitsCentredSixPxAboveAndBottomSixPxBelow() = runComposeUiTest {
        setBtContent {
            Column(Modifier.padding(start = 200.dp, top = 80.dp)) {
                Tooltip("above", open = true) { Button("Anchor top", {}, Modifier.testTag("top")) }
                Box(Modifier.padding(top = 80.dp)) {
                    Tooltip("below", side = TooltipSide.Bottom, open = true) { Button("Anchor bottom", {}, Modifier.testTag("bottom")) }
                }
            }
        }
        waitForIdle()
        val top = onNodeWithTag("top").getBoundsInRoot()
        val above = onNodeWithText("above").getBoundsInRoot()
        assertEquals((top.top - 6.dp - 4.dp).value, above.bottom.value, 1f) // text bottom + 4px padding + 6px gap
        assertTrue(abs(((above.left + above.right) / 2 - (top.left + top.right) / 2).value) <= 1f, "centred on the anchor")
        val bottom = onNodeWithTag("bottom").getBoundsInRoot()
        val below = onNodeWithText("below").getBoundsInRoot()
        assertEquals((bottom.bottom + 6.dp + 4.dp).value, below.top.value, 1f)
    }

    @Test fun aLongLabelWrapsAtTwoHundredFortyPx() {
        val text = "Clock domain crossing between core_clk and axi_clk, synchronised with a two-stage flop chain"
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Box(Modifier.padding(start = 300.dp, top = 80.dp)) { Tooltip(text, open = true) { Button("CDC", {}) } }
        }
        val box = r.boxes.single { it.cls == "bt-tip" }
        assertEquals(256f, box.w) // 240 content + 2 × 8 padding
        assertTrue(box.h >= 40f, "wraps onto several 16px lines")
    }

    // ---- several lines ----

    /** The bubble of a forced-open tooltip saying [text], in a window [windowDp] wide. */
    private fun bubble(text: String, windowDp: Int = 1000): ProbeBox =
        BtRenderer.render(windowDp, dark = false, scale = 1) {
            Box(Modifier.padding(start = (windowDp / 3).dp, top = 200.dp)) { Tooltip(text, open = true) { Button("CDC", {}) } }
        }.boxes.single { it.cls == "bt-tip" }

    @Test fun aLineBreakStartsANewLineAndTheWidestLineSetsTheWidth() {
        val widest = bubble("Big-endian: 134217728")
        val two = bubble("Unsigned, 32 bits\nBig-endian: 134217728")
        assertEquals(widest.w, two.w)
        assertEquals(40f, two.h) // 2 × 16px lines + 2 × 4 padding
        val three = bubble("Unsigned\nBig-endian: 134217728\n32 bits")
        assertEquals(widest.w, three.w)
        assertEquals(56f, three.h)
        assertEquals(two.w, bubble("Unsigned, 32 bits\r\nBig-endian: 134217728").w)
        assertEquals(two.h, bubble("Unsigned, 32 bits\r\nBig-endian: 134217728").h)
    }

    @Test fun aLineTooLongAmongSeveralWrapsAtTwoHundredFortyPx() {
        val box = bubble("CDC\nClock domain crossing between core_clk and axi_clk")
        assertEquals(256f, box.w)
        assertEquals(56f, box.h) // CDC, and the long line on two
    }

    @Test fun aTextThatChangesWhileItShowsIsCentredAgainInTheSameFrame() = runComposeUiTest {
        mainClock.autoAdvance = false
        var text by mutableStateOf("8")
        setBtContent { Box(Modifier.padding(start = 300.dp, top = 200.dp)) { Tooltip(text, open = true) { Button("u16", {}, Modifier.testTag("b")) } } }
        repeat(3) { mainClock.advanceTimeByFrame() }
        for (next in listOf("Unsigned, 16 bits\nBig-endian: 2048", "8", "Little-endian")) {
            text = next
            mainClock.advanceTimeByFrame()
            val b = onNodeWithTag("b").getBoundsInRoot()
            val t = onNodeWithText(next).getBoundsInRoot()
            assertTrue(abs(((t.left + t.right) / 2 - (b.left + b.right) / 2).value) <= 1f, "\"$next\" is centred: $t on $b")
            assertEquals((b.top - 6.dp - 4.dp).value, t.bottom.value, 1f, "\"$next\" is above: $t on $b")
        }
    }

    // ---- right to left ----

    @Test fun rightToLeftTextIsWholeInTheBubble() {
        val arabic = "\u0645\u0644\u0641 \u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"
        val texts = listOf(arabic, "$arabic.bin", "file $arabic", "$arabic\nu32", "Name\nfirmware_board_rev_c_", "firmware_board_rev_c_", "Name")
        for (direction in LayoutDirection.entries) for (text in texts) {
            var widest = 0f
            val box = BtRenderer.render(1000, dark = false, scale = 1) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    // What the text layout itself needs, on lines as wide as they come.
                    widest = rememberTextMeasurer().measure(text, Bt.type.code.merge(TextStyle(fontSize = 12.sp, lineHeight = 16.sp))).multiParagraph.maxIntrinsicWidth
                    Box(Modifier.padding(start = 400.dp, top = 200.dp)) { Tooltip(text, open = true) { Button("CDC", {}) } }
                }
            }.boxes.single { it.cls == "bt-tip" }
            assertEquals(widest + 16f, box.w, 1f, "$direction \"$text\"")
            val lines = text.lines().size // a line in the fallback font for Arabic can be a pixel or two over 16
            assertTrue(box.h - 8f in 16f * lines..18f * lines, "$direction \"$text\": ${box.h} px tall")
        }
    }

    // ---- the pointer ----

    @Test fun itStaysOpenAndLetsThePointerThroughWhereItLiesOverItsAnchor() = runDesktopComposeUiTest(width = 400, height = 40) {
        // A 36px button in a 40px window: room for the tooltip neither above nor below, so it lies over the button.
        // Frame by frame: a tooltip that took the pointer would close and open again for ever, and never be idle.
        mainClock.autoAdvance = false
        var clicks = 0
        setBtContent { Box(Modifier.padding(start = 100.dp, top = 2.dp)) { Tooltip(tip) { Button("WNS", { clicks++ }, Modifier.testTag("b")) } } }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("b").performMouseInput { moveTo(center) }
        repeat(3) { mainClock.advanceTimeByFrame() }
        repeat(20) {
            mainClock.advanceTimeByFrame()
            onNodeWithText(tip).assertExists("frame $it")
        }
        val b = onNodeWithTag("b").getBoundsInRoot()
        val t = onNodeWithText(tip).getBoundsInRoot()
        val x = (b.left + b.right) / 2
        val y = (b.top + b.bottom) / 2
        assertTrue(x > t.left && x < t.right && y > t.top - 4.dp && y < t.bottom + 4.dp, "the tooltip $t lies under the pointer at ($x, $y)")
        repeat(5) {
            onNodeWithTag("b").performMouseInput { moveBy(Offset(1f, 0f)) }
            mainClock.advanceTimeByFrame()
            onNodeWithText(tip).assertExists("moved $it")
        }
        onNodeWithTag("b").performMouseInput { press(); release() }
        repeat(3) { mainClock.advanceTimeByFrame() }
        assertEquals(1, clicks) // the press went to the anchor
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performMouseInput { moveTo(Offset(-60f, 5f)) }
        repeat(3) { mainClock.advanceTimeByFrame() }
        onNode(hasText(tip)).assertDoesNotExist()
    }

    @Test fun withRoomOnNeitherSideItStaysInsideTheWindow() = runDesktopComposeUiTest(width = 400, height = 60) {
        // The popup reports no size, so nothing but the tooltip's own placement keeps it inside.
        var side by mutableStateOf(TooltipSide.Top)
        var text by mutableStateOf("")
        setBtContent { Box(Modifier.padding(start = 150.dp, top = 12.dp)) { Tooltip(text, side = side, open = true) { Button("WNS", {}) } } }
        for ((s, lines, top) in listOf(Triple(TooltipSide.Top, 1, 0), Triple(TooltipSide.Bottom, 1, 36), Triple(TooltipSide.Top, 6, 0), Triple(TooltipSide.Bottom, 6, 0))) {
            side = s
            text = List(lines) { "Line ${it + 1}" }.joinToString("\n")
            waitForIdle()
            // One line (24px with its padding) stands at the edge; of six, too tall for the window, the first ones show.
            assertEquals(top + 4f, onNodeWithText(text).getBoundsInRoot().top.value, 0.5f, "$s, $lines line(s)")
        }
    }

    @Test fun whatLiesUnderItStillTakesThePointerAndTheWheel() = runComposeUiTest {
        var clicks = 0
        var turned = 0f
        setBtContent {
            Column(Modifier.scrollable(rememberScrollableState { turned += it; it }, Orientation.Vertical).padding(80.dp)) {
                Button("Under the tooltip", { clicks++ }, Modifier.testTag("under"))
                Tooltip(tip, open = true) { Button("WNS", {}) }
            }
        }
        waitForIdle()
        val under = onNodeWithTag("under").getBoundsInRoot()
        val t = onNodeWithText(tip).getBoundsInRoot()
        val at = (under.left + 20.dp) to (t.top + t.bottom) / 2
        assertTrue(at.first > t.left && at.first < t.right && at.second > under.top && at.second < under.bottom, "$t lies over $under")
        onNodeWithTag("under").performMouseInput {
            moveTo(Offset((at.first - under.left).toPx(), (at.second - under.top).toPx()))
            press()
            release()
            scroll(1f)
        }
        waitForIdle()
        assertEquals(1, clicks)
        assertTrue(turned != 0f, "the wheel turned what lies under it")
    }

    // ---- narrow windows ----

    /** The whole text is laid out inside its box, and its box inside a window [windowDp] wide, with a margin where the window narrowed it. */
    private fun ComposeUiTest.assertAllOfItShows(text: String, windowDp: Int) {
        val layouts = mutableListOf<TextLayoutResult>()
        val node = onNodeWithText(text)
        node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val p = layout.multiParagraph
        // The layout result is rebuilt for the test in the text's snapped width, a fraction of a pixel less than a line
        // may need: it says nothing about a text whose 7.2px cells fit that width.
        if (text.length * 7.2f > layout.size.width + 0.5f) {
            assertTrue(!p.didExceedMaxLines && p.height <= layout.size.height + 1f, "\"$text\": cut, ${p.lineCount} line(s) in a box ${layout.size.width} wide")
            assertEquals(text.length, p.getLineEnd(p.lineCount - 1), "\"$text\": laid out to its end")
            for (i in 0 until p.lineCount) assertTrue(p.getLineRight(i) <= layout.size.width + 0.5f, "\"$text\": line $i ends at ${p.getLineRight(i)}")
        }
        val b = node.getBoundsInRoot()
        val left = b.left - 8.dp // the bubble's padding
        val right = b.right + 8.dp
        assertTrue(left >= 0.dp && right <= windowDp.dp + 1.dp, "\"$text\": the bubble from $left to $right in a window $windowDp wide")
        assertTrue(right - left <= (windowDp - 8).dp + 1.dp, "\"$text\": the bubble is ${right - left} wide in a window $windowDp wide")
        if (p.lineCount > 1 && windowDp < 264) assertEquals(4.dp, left, "\"$text\": in the middle of the window that narrowed it")
    }

    @Test fun inANarrowWindowItWrapsInsideTheWindow() = runDesktopComposeUiTest(width = 160, height = 400) {
        val sentence = "Unsigned, 16 bits. Big-endian: 1 and little-endian: 256"
        val word = "firmware_v2_1_board_rev_c_signed_release_0123456789.bin"
        var text by mutableStateOf("")
        setBtContent { Box(Modifier.padding(start = 20.dp, top = 200.dp)) { Tooltip(text, open = true) { Button("u16", {}) } } }
        for (whole in listOf(sentence, word)) for (n in (21..whole.length) + (1..20)) {
            text = whole.take(n).trimEnd()
            waitForIdle()
            assertAllOfItShows(text, 160)
        }
    }

    @Test fun aLongWordBreaksInsideTheBubble() = runComposeUiTest {
        val word = "0123456789abcdef".repeat(12)
        setBtContent { Box(Modifier.padding(start = 300.dp, top = 200.dp)) { Tooltip(word, open = true) { Button("Name", {}) } } }
        waitForIdle()
        assertAllOfItShows(word, 1024)
        assertEquals(240f, onNodeWithText(word).getBoundsInRoot().let { it.right - it.left }.value, 0.5f)
    }

    // ---- reference ----

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = true, scale = 2) {
            Box(Modifier.padding(start = 140.dp, top = 40.dp, end = 16.dp, bottom = 8.dp)) {
                Tooltip(tip, open = true) { Button("WNS +0.112 ns", {}, size = ButtonSize.Sm) }
            }
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json Tooltip: wrap 140,40 119.61×28; tip 76.59,10 246.41×24
        assertEquals(76, r.heightDp)
        assertEquals(140f, box("bt-tip-wrap").x)
        assertEquals(246.41f, box("bt-tip").w, 1f)
        assertEquals(24f, box("bt-tip").h)
        assertEquals(10f, box("bt-tip").y, 0.5f)
        assertEquals(76.59f, box("bt-tip").x, 1f)
    }
}
