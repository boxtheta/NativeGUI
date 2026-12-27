package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [Tooltip] in a real window with room for it neither above nor below its anchor (`./gradlew :components:windowTest`; skipped
 * headless): it lies over the anchor under the pointer (posted mouse events, WindowTestHarness), stays, lets the click
 * through, and is in the accessibility tree at its place though its popup reports no bounds.
 */
class TooltipWindowTest {
    private var harness: WindowTestHarness? = null

    @AfterTest fun close() {
        harness?.close()
    }

    @Test fun overItsAnchorItStaysAndLetsTheClickThrough() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val tip = (1..12).joinToString("\n") { "Path $it: slack 0.112 ns" } // 200 px tall
        val clicks = AtomicInteger()
        val h = WindowTestHarness().also { harness = it }
        h.start {
            // BtWindow's least size: about 130 px above the button and as many below.
            TestBtWindow(h, size = DpSize(480.dp, 320.dp), title = "Tooltip test", decoration = BtWindowDecoration.Native) {
                Box(Modifier.padding(start = 180.dp, top = 130.dp)) { Tooltip(tip) { Button("WNS", { clicks.incrementAndGet() }) } }
            }
        }
        val button = h.await("WNS")
        val at = h.centre(button)
        h.move(button.window, at)
        val bubble = h.await(tip).screen
        assertTrue(bubble.contains(button.screen.centerX, button.screen.centerY), "the tooltip $bubble lies over the button ${button.screen}")
        repeat(10) {
            h.move(button.window, Point(at.x + it % 2, at.y))
            assertNotNull(h.find(tip), "still there after ${it + 1} moves")
        }
        h.click(button.window, at)
        assertEquals(1, clicks.get(), "the click went to the button")
        assertNotNull(h.find(tip))
        h.exit(button.window, at)
        assertTrue(h.eventually { h.find(tip) == null }, "leaving hides it")
    }
}
