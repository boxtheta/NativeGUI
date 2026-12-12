package org.boxtheta.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.event.KeyEvent
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * ScrollArea in a real window (`./gradlew :components:windowTest`; skipped headless): thumb drag, a press on the
 * bar, the wheel over the content and over the bar, and Tab then the arrow keys, with posted AWT events
 * (WindowTestHarness: no java.awt.Robot). The area is found by its accessible name.
 */
class ScrollAreaWindowTest {
    private val state = ScrollState(0)
    @Volatile private var density = 1f
    private var harness: WindowTestHarness? = null

    @AfterTest fun close() {
        harness?.close()
    }

    private fun open(): WindowTestHarness {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val h = WindowTestHarness().also { harness = it }
        h.start {
            TestBtWindow(h, size = DpSize(480.dp, 420.dp), title = "ScrollArea test") {
                density = LocalDensity.current.density
                Column(Modifier.padding(16.dp)) {
                    Button("Before", {})
                    // 300 × 200 dp over 2000 dp of content: the thumb is 20 dp, it travels 180 dp for 1800 dp.
                    ScrollArea(Modifier.size(300.dp, 200.dp), verticalState = state, label = "Log") { Box(Modifier.size(300.dp, 2000.dp)) }
                    Button("After", {})
                }
            }
        }
        h.await("Log")
        return h
    }

    /** The scroll position in dp. */
    private fun WindowTestHarness.scrolled(): Float = onEdt { state.value / density }

    /** The area's top-left and bottom-right in canvas coordinates (dp). */
    private fun WindowTestHarness.area(): Pair<Point, Point> {
        val f = await("Log")
        val tl = toCanvas(f.window, Point(f.screen.x, f.screen.y))
        return tl to Point(tl.x + f.screen.width, tl.y + f.screen.height)
    }

    @Test fun draggingTheThumbAndPressingTheBarScroll() {
        val h = open()
        val (tl, br) = h.area()
        val barX = br.x - 4
        h.drag(h.window, Point(barX, tl.y + 10), Point(barX, tl.y + 60))
        assertTrue(h.eventually { abs(h.scrolled() - 500f) <= 20f }, "a 50 dp drag scrolls 500 dp: ${h.scrolled()}")
        val before = h.scrolled()
        // Below the thumb (now at 50..70 dp): one page down.
        h.click(h.window, Point(barX, br.y - 10))
        assertTrue(h.eventually { abs(h.scrolled() - (before + 200f)) <= 2f }, "a press below the thumb pages down: ${h.scrolled()} after $before")
    }

    @Test fun theWheelScrollsOverTheContentAndOverTheBar() {
        val h = open()
        val (tl, br) = h.area()
        h.wheel(h.window, Point(tl.x + 100, tl.y + 100), 3)
        assertTrue(h.eventually { h.scrolled() > 0f }, "wheel over the content")
        val afterContent = h.scrolled()
        h.wheel(h.window, Point(br.x - 4, tl.y + 100), 3)
        assertTrue(h.eventually { h.scrolled() > afterContent }, "wheel over the bar: ${h.scrolled()} after $afterContent")
    }

    @Test fun tabReachesAnAreaWithNothingFocusableAndTheArrowsScrollIt() {
        val h = open()
        h.click(h.await("Before"))
        h.key(KeyEvent.VK_TAB)
        h.key(KeyEvent.VK_DOWN)
        assertTrue(h.eventually { abs(h.scrolled() - 40f) <= 1f }, "↓ after Tab: ${h.scrolled()}")
        h.key(KeyEvent.VK_END)
        assertTrue(h.eventually { abs(h.scrolled() - 1800f) <= 1f }, "End: ${h.scrolled()}")
    }
}
