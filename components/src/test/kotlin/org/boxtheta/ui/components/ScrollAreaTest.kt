package org.boxtheta.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtText
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * ScrollArea and Scrollbar: bars only on overflow, thumb geometry drawn at 1x and 2x in both themes, gutter, thumb
 * drag, paging by a press on the bar, the wheel over content and bar, keys and Tab order, semantics.
 */
@OptIn(ExperimentalTestApi::class)
class ScrollAreaTest {
    // ---- geometry, from the pixels ----

    /** A decoded headless render: the thumb is the only `line-strong` (rest) colour in these scenes. */
    private class Shot(val bmp: Bitmap, val scale: Int) {
        fun at(x: Int, y: Int): Int = bmp.getColor(x, y)
        /** Device-pixel rows of column [x] that are exactly [color], as a range (null: none). */
        fun run(x: Int, color: Int, along: Int, vertical: Boolean): IntRange? {
            val hits = (0 until along).filter { i -> (if (vertical) at(x, i) else at(i, x)) == color }
            return if (hits.isEmpty()) null else hits.first()..hits.last()
        }
        fun count(color: Int): Int {
            var n = 0
            for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (bmp.getColor(x, y) == color) n++
            return n
        }
    }

    private fun shot(widthDp: Int, heightDp: Int, dark: Boolean, scale: Int, content: @Composable () -> Unit): Shot {
        val r = BtRenderer.render(widthDp, dark = dark, scale = scale, heightDp = heightDp) { content() }
        return Shot(Bitmap.makeFromImage(Image.makeFromEncoded(r.png)), scale)
    }

    /** Content of [w] × [h] dp on `surface-raised`, so the thumb is the only `line-strong` in the scene. */
    @Composable
    private fun Block(w: Int, h: Int) {
        Box(Modifier.size(w.dp, h.dp).background(org.boxtheta.ui.theme.Bt.colors.surfaceRaised))
    }

    private fun thumb(dark: Boolean): Int = (if (dark) BtColorTokens.dark.lineStrong else BtColorTokens.light.lineStrong).toArgb()

    @Test fun theVerticalThumbIsProportionalAndFollowsTheScrollPositionAt1xAnd2xInBothThemes() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            // A 200 × 100 viewport over 400 dp of content: the thumb is a quarter of the bar, 25 dp.
            val s = shot(200, 100, dark, scale) {
                // The state is in device pixels: 150 dp is 150 × scale px.
                ScrollArea(Modifier.size(200.dp, 100.dp), verticalState = rememberScrollState(150 * scale)) { Block(200, 400) }
            }
            val x = (200 - 4) * scale // the bar's middle column, 8 dp wide at the end edge
            val run = assertNotNull(s.run(x, thumb(dark), 100 * scale, vertical = true), "dark=$dark @${scale}x: no thumb")
            // 150 of 300 px scrolled: the thumb's top is half of the 75 dp it can travel, 37.5 dp.
            assertNear(25 * scale, run.last - run.first + 1, scale, "dark=$dark @${scale}x thumb length $run")
            assertNear(37.5f * scale, run.first.toFloat(), scale / 2f + 0.5f, "dark=$dark @${scale}x thumb top $run")
            // 8 dp thick: the columns just outside the bar are content.
            assertEquals(thumb(dark), s.at((200 - 8) * scale, run.first + 4 * scale))
            assertTrue(s.at((200 - 8) * scale - 1, run.first + 4 * scale) != thumb(dark), "dark=$dark @${scale}x: bar wider than 8 dp")
        }
    }

    @Test fun theThumbIsNeverShorterThan16Dp() {
        for (scale in listOf(1, 2)) {
            val s = shot(200, 100, false, scale) {
                ScrollArea(Modifier.size(200.dp, 100.dp)) { Block(200, 20_000) }
            }
            val run = assertNotNull(s.run((200 - 4) * scale, thumb(false), 100 * scale, vertical = true))
            assertNear(16 * scale, run.last - run.first + 1, 1, "@${scale}x min thumb $run")
            assertEquals(0, run.first, "at the top")
        }
    }

    @Test fun contentThatFitsShowsNoBarAndTheAreaIsTheContent() {
        for (scale in listOf(1, 2)) {
            val s = shot(200, 100, false, scale) {
                ScrollArea(Modifier.heightIn(max = 100.dp), axes = ScrollAxes.Both, gutter = true) { Block(150, 60) }
            }
            assertEquals(0, s.count(thumb(false)), "@${scale}x: a bar was drawn")
        }
    }

    @Test fun bothAxesStopShortOfEachOther() {
        val s = shot(200, 100, false, 1) {
            ScrollArea(Modifier.size(200.dp, 100.dp), axes = ScrollAxes.Both) { Block(800, 400) }
        }
        // Vertical bar: 100 − 8 dp tall, its thumb 92 × 100/400 = 23 dp at the top.
        val v = assertNotNull(s.run(196, thumb(false), 100, vertical = true))
        assertEquals(0, v.first)
        assertNear(23, v.last - v.first + 1, 1, "vertical thumb $v")
        // Horizontal bar: 200 − 8 dp wide, its thumb 192 × 200/800 = 48 dp at the start.
        val h = assertNotNull(s.run(96, thumb(false), 200, vertical = false))
        assertEquals(0, h.first)
        assertNear(48, h.last - h.first + 1, 1, "horizontal thumb $h")
        // The corner is empty.
        assertTrue(s.at(196, 96) != thumb(false))
    }

    @Test fun aHoveredThumbIsInkMuted() {
        for (dark in listOf(false, true)) {
            val s = shot(200, 100, dark, 1) {
                val state = rememberScrollState()
                Box(Modifier.size(200.dp, 100.dp)) {
                    Column(Modifier.verticalScroll(state)) { Block(200, 400) }
                    Scrollbar(state, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight(), interactionSource = rememberForcedInteraction(ForcedState.Hover))
                }
            }
            val ink = (if (dark) BtColorTokens.dark.inkMuted else BtColorTokens.light.inkMuted).toArgb()
            assertNotNull(s.run(196, ink, 100, vertical = true), "dark=$dark: hovered thumb")
            assertEquals(0, s.count(thumb(dark)), "dark=$dark: no resting colour left")
        }
    }

    @Test fun rightToLeftPutsTheVerticalBarOnTheLeft() {
        val s = shot(200, 100, false, 1) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ScrollArea(Modifier.size(200.dp, 100.dp)) { Block(200, 400) }
            }
        }
        assertNotNull(s.run(4, thumb(false), 100, vertical = true), "bar at the left edge")
        assertNull(s.run(196, thumb(false), 100, vertical = true), "nothing at the right edge")
    }

    // ---- layout ----

    @Test fun theAreaTakesTheContentSizeUpToItsBoundAndAGutterOnlyWhileTheBarShows() = runComposeUiTest {
        var tall by mutableStateOf(false)
        setBtContent {
            Column {
                ScrollArea(Modifier.heightIn(max = 280.dp).testTag("a"), gutter = true) {
                    Box(Modifier.fillMaxWidth().height(if (tall) 900.dp else 120.dp).testTag("c"))
                }
            }
        }
        val width = onNodeWithTag("a").fetchSemanticsNode().size.width
        assertEquals(120, onNodeWithTag("a").fetchSemanticsNode().size.height, "the content's height")
        assertEquals(width, onNodeWithTag("c").fetchSemanticsNode().size.width, "no gutter while it fits")
        tall = true
        waitForIdle()
        assertEquals(280, onNodeWithTag("a").fetchSemanticsNode().size.height, "its bound")
        assertEquals(width - 8, onNodeWithTag("c").fetchSemanticsNode().size.width, "an 8 dp gutter while the bar shows")
        tall = false
        waitForIdle()
        assertEquals(width, onNodeWithTag("c").fetchSemanticsNode().size.width, "the gutter goes with the bar")
    }

    @Test fun anOverlayBarLeavesTheContentWidthAlone() = runComposeUiTest {
        setBtContent {
            ScrollArea(Modifier.size(200.dp, 100.dp).testTag("a")) { Box(Modifier.fillMaxWidth().height(400.dp).testTag("c")) }
        }
        assertEquals(200, onNodeWithTag("c").fetchSemanticsNode().size.width)
    }

    // ---- pointer ----

    private fun ComposeUiTest.area(state: ScrollState, axes: ScrollAxes = ScrollAxes.Vertical, h: ScrollState = ScrollState(0)) = setBtContent {
        ScrollArea(Modifier.size(200.dp, 100.dp).testTag("a"), axes = axes, verticalState = state, horizontalState = h, label = "Log") {
            Box(Modifier.size(if (axes == ScrollAxes.Vertical) 200.dp else 800.dp, 400.dp))
        }
    }

    @Test fun draggingTheThumbScrollsByTheContentToTrackRatio() = runComposeUiTest {
        val state = ScrollState(0)
        area(state)
        // The thumb is 25 dp at the top; 30 dp of drag is 30 × 300 / 75 = 120 px of content.
        onNodeWithTag("a").performMouseInput {
            moveTo(Offset(196f, 12f))
            press()
            moveBy(Offset(0f, 15f))
            moveBy(Offset(0f, 15f))
            release()
        }
        waitForIdle()
        assertEquals(120f, state.value.toFloat(), 2f, "dragged")
    }

    @Test fun aPressOnTheBarPagesTowardsIt() = runComposeUiTest {
        val state = ScrollState(0)
        area(state)
        onNodeWithTag("a").performMouseInput { click(Offset(196f, 90f)) }
        waitForIdle()
        assertEquals(100, state.value, "one viewport down")
        onNodeWithTag("a").performMouseInput { click(Offset(196f, 4f)) }
        waitForIdle()
        assertEquals(0, state.value, "and back up")
    }

    @Test fun theWheelScrollsOverTheContentAndOverTheBar() = runComposeUiTest {
        val state = ScrollState(0)
        area(state)
        onNodeWithTag("a").performMouseInput { moveTo(Offset(60f, 50f)); scroll(1f) }
        waitForIdle()
        val afterContent = state.value
        assertTrue(afterContent > 0, "wheel over the content")
        onNodeWithTag("a").performMouseInput { moveTo(Offset(196f, 50f)); scroll(1f) }
        waitForIdle()
        assertTrue(state.value > afterContent, "wheel over the bar: ${state.value} after $afterContent")
    }

    // ---- keyboard ----

    @Test fun anAreaWithNothingFocusableIsATabStopAndScrollsByKey() = runComposeUiTest {
        val state = ScrollState(0)
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                ScrollArea(Modifier.size(200.dp, 100.dp), verticalState = state, label = "Credits") { Box(Modifier.size(200.dp, 400.dp)) }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        val area = onNode(hasContentDescription("Credits"))
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        area.assertIsFocused()
        area.performKeyInput { pressKey(Key.DirectionDown) }
        waitForIdle()
        assertEquals(40, state.value, "↓: 40 dp")
        area.performKeyInput { pressKey(Key.PageDown) }
        waitForIdle()
        assertNear(40 + 87, state.value, 1, "Page Down: 87.5 % of 100 dp")
        area.performKeyInput { pressKey(Key.MoveEnd) }
        waitForIdle()
        assertEquals(300, state.value, "End")
        area.performKeyInput { pressKey(Key.DirectionUp) }
        waitForIdle()
        assertEquals(260, state.value, "↑")
        area.performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Spacebar) } }
        waitForIdle()
        assertNear(260 - 87, state.value, 1, "Shift+Space pages up")
        area.performKeyInput { pressKey(Key.MoveHome) }
        waitForIdle()
        assertEquals(0, state.value, "Home")
        area.performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
        onNodeWithTag("after").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        area.assertIsFocused()
    }

    @Test fun anAreaThatFitsIsNoTabStop() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                ScrollArea(Modifier.heightIn(max = 100.dp), label = "Credits") { Box(Modifier.size(200.dp, 40.dp)) }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
        assertFalse(onNode(hasContentDescription("Credits")).fetchSemanticsNode().config.contains(SemanticsProperties.Focused))
    }

    @Test fun theAreaNeverTakesATabStopFromItsContent() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                ScrollArea(Modifier.size(300.dp, 100.dp), label = "Settings") {
                    Column {
                        Button("First", {}, Modifier.testTag("first"))
                        Box(Modifier.height(300.dp))
                        Button("Last", {}, Modifier.testTag("last"))
                    }
                }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        val area = onNode(hasContentDescription("Settings"))
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("first").assertIsFocused()
        area.assertIsNotFocused()
        onNodeWithTag("first").performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("last").assertIsFocused()
        onNodeWithTag("last").performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
        // Backwards: last, first, then out of the area.
        onNodeWithTag("after").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        onNodeWithTag("last").assertIsFocused()
        onNodeWithTag("last").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        onNodeWithTag("first").assertIsFocused()
        onNodeWithTag("first").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        onNodeWithTag("before").assertIsFocused()
    }

    @Test fun aSidewaysAreaScrollsWithTheArrowsAndPagesSideways() = runComposeUiTest {
        val h = ScrollState(0)
        setBtContent {
            ScrollArea(Modifier.size(200.dp, 60.dp), axes = ScrollAxes.Horizontal, horizontalState = h, label = "Wide") {
                Box(Modifier.size(1000.dp, 60.dp))
            }
        }
        val area = onNode(hasContentDescription("Wide"))
        area.requestFocus()
        area.assertIsFocused()
        area.performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        assertEquals(40, h.value)
        area.performKeyInput { pressKey(Key.DirectionDown) } // no vertical axis: nothing
        area.performKeyInput { pressKey(Key.PageDown) }
        waitForIdle()
        assertNear(40 + 175, h.value, 1, "Page Down sideways")
        area.performKeyInput { pressKey(Key.MoveEnd) }
        waitForIdle()
        assertEquals(800, h.value)
    }

    // ---- semantics ----

    @Test fun theScrollingNodeHasScrollSemanticsAndItsLabel() = runComposeUiTest {
        val v = ScrollState(0)
        val hs = ScrollState(0)
        area(v, ScrollAxes.Both, hs)
        val node = onNode(hasScrollAction() and hasContentDescription("Log"))
        val config = node.fetchSemanticsNode().config
        assertEquals(300f, config[SemanticsProperties.VerticalScrollAxisRange].maxValue())
        assertEquals(600f, config[SemanticsProperties.HorizontalScrollAxisRange].maxValue())
        node.performSemanticsAction(SemanticsActions.ScrollBy) { it(30f, 50f) }
        waitForIdle()
        assertEquals(50, v.value)
        assertEquals(30, hs.value)
        // The bars add no nodes of their own: one focusable, scrollable node.
        assertEquals(1, onAllNodes(hasScrollAction()).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodes(isFocusable()).fetchSemanticsNodes().size)
    }

    // ---- the bar on its own ----

    @Test fun aScrollbarBesideALazyColumnFollowsAndScrollsIt() = runComposeUiTest {
        var list: androidx.compose.foundation.lazy.LazyListState? = null
        setBtContent {
            val state = rememberLazyListState().also { list = it }
            Row(Modifier.size(200.dp, 100.dp).testTag("row")) {
                LazyColumn(Modifier.width(192.dp).fillMaxHeight(), state = state) {
                    items(100) { BtText("Item $it", Modifier.height(20.dp)) }
                }
                Scrollbar(state, Orientation.Vertical, Modifier.fillMaxHeight())
            }
        }
        // 100 rows of 20 dp in 100 dp: a press below the thumb pages down by one viewport (five rows).
        onNodeWithTag("row").performMouseInput { click(Offset(196f, 90f)) }
        waitForIdle()
        assertEquals(5, list!!.firstVisibleItemIndex)
        onNodeWithTag("row").performMouseInput { moveTo(Offset(196f, 50f)); scroll(1f) }
        waitForIdle()
        assertTrue(list!!.firstVisibleItemIndex > 5 || list!!.firstVisibleItemScrollOffset > 0, "wheel over the bar")
    }

    @Test fun aScrollbarHasNoSemanticsAndIsNoTabStop() = runComposeUiTest {
        setBtContent {
            val state = rememberScrollState()
            Box(Modifier.size(200.dp, 100.dp)) {
                Column(Modifier.verticalScroll(state)) { Box(Modifier.size(200.dp, 400.dp)) }
                Scrollbar(state, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight().testTag("bar"))
            }
        }
        onNodeWithTag("bar").assertExists() // a caller's tag survives
        assertEquals(0, onAllNodes(isFocusable()).fetchSemanticsNodes().size)
        // Only the column's own scroll node: the bar adds none.
        assertEquals(1, onAllNodes(hasScrollAction()).fetchSemanticsNodes().size)
    }

    private fun assertNear(expected: Int, actual: Int, tolerance: Int, message: String) =
        assertTrue(kotlin.math.abs(expected - actual) <= tolerance, "$message: expected $expected ± $tolerance, was $actual")

    private fun assertNear(expected: Float, actual: Float, tolerance: Float, message: String) =
        assertTrue(kotlin.math.abs(expected - actual) <= tolerance, "$message: expected $expected ± $tolerance, was $actual")
}
