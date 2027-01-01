package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [ContextMenu] with submenus in a real window (`./gradlew :components:windowTest`; skipped headless): opened by a
 * posted secondary click (WindowTestHarness, no java.awt.Robot), placed at the pointer, kept inside the window
 * near its right and bottom edges, submenus by hover and →, Esc one level at a time, a click outside closes all.
 */
class ContextMenuWindowTest {
    private val selected = CopyOnWriteArrayList<String>()
    private val closes = AtomicInteger()
    private var harness: WindowTestHarness? = null

    @AfterTest fun close() {
        harness?.close()
    }

    private val items = listOf(
        MenuItem.Action("cut", "Cut"),
        MenuItem.Action("copy", "Copy"),
        MenuItem.Separator,
        MenuItem.Submenu("more", "More", listOf(
            MenuItem.Action("alpha", "Alpha"),
            MenuItem.Submenu("deeper", "Deeper", listOf(MenuItem.Action("deep1", "Deep one"), MenuItem.Action("deep2", "Deep two"))),
        )),
        MenuItem.Action("delete", "Delete", danger = true),
    )

    private fun open(inside: @Composable () -> Unit = {}): WindowTestHarness {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val h = WindowTestHarness().also { harness = it }
        // The custom frame: the canvas is the whole window, so window bounds and canvas bounds agree.
        h.start {
            TestBtWindow(h, size = DpSize(640.dp, 420.dp), title = "Context menu test", decoration = BtWindowDecoration.Custom) {
                ContextMenu(items, Modifier.fillMaxSize(), onSelect = { selected += it }, label = "Actions", onClose = { closes.incrementAndGet() }) {
                    Box(Modifier.fillMaxSize()) { inside() }
                }
            }
        }
        h.await(WindowText.CLOSE)
        return h
    }

    private fun rightClick(h: WindowTestHarness, p: Point) = h.click(h.window, p, button = MouseEvent.BUTTON3, popupTrigger = true)

    private fun canvasRect(h: WindowTestHarness): Rectangle = h.onEdt {
        val c = h.canvasOf(h.window)
        val o = c.locationOnScreen
        Rectangle(o.x, o.y, c.width, c.height)
    }

    /** The menu list frame (named by `label`). */
    private fun list(h: WindowTestHarness) = h.await("Actions")

    /** The More row of the first list (the open submenu's frame is named More too: the smaller one). */
    private fun moreRow(h: WindowTestHarness): WindowTestHarness.Found {
        // The accessibility tree fills in over a few frames.
        var row: WindowTestHarness.Found? = null
        assertTrue(h.eventually(3000) { row = h.findAll { it == "More" }.minByOrNull { it.screen.width * it.screen.height }; row != null }, "the More row is in the accessibility tree")
        return row!!
    }

    @Test fun opensAtThePointerAndSubmenusOpenOnHover() {
        val h = open()
        val at = Point(120, 100)
        rightClick(h, at)
        val frame = list(h)
        val canvas = canvasRect(h)
        assertTrue(abs(frame.screen.x - (canvas.x + at.x)) <= 2 && abs(frame.screen.y - (canvas.y + at.y)) <= 2, "the list's corner is at the pointer: ${frame.screen} vs ${Point(canvas.x + at.x, canvas.y + at.y)}")
        // Hover More: its submenu opens beside it, no click.
        val more = moreRow(h)
        h.move(more.window, h.centre(more))
        val alpha = h.await("Alpha")
        assertTrue(alpha.screen.x >= more.screen.x + more.screen.width - 8, "beside the row, after it: ${alpha.screen} vs ${more.screen}")
        assertTrue(abs(alpha.screen.y - more.screen.y) <= 8, "level with the row")
        val deeper = h.await("Deeper")
        h.move(deeper.window, h.centre(deeper))
        h.await("Deep one")
        // Esc closes one level at a time, then the menu.
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { h.find("Deep one") == null && h.find("Alpha") != null }, "Esc closes the deepest level only")
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { h.find("Alpha") == null && h.find("Actions") != null }, "Esc closes More, the list stays")
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { h.find("Actions") == null }, "Esc closes the menu")
        assertEquals(1, closes.get())
        assertTrue(selected.isEmpty())
    }

    @Test fun arrowsOpenSubmenusAndEnterChooses() {
        val h = open()
        rightClick(h, Point(100, 90))
        list(h)
        // Focus is on Cut; ↓ ↓ to More, → opens it on Alpha, ↓ to Deeper, → opens it on Deep one, ↓, Enter.
        h.key(KeyEvent.VK_DOWN)
        h.key(KeyEvent.VK_DOWN)
        h.key(KeyEvent.VK_RIGHT)
        h.await("Alpha")
        h.key(KeyEvent.VK_DOWN)
        h.key(KeyEvent.VK_RIGHT)
        h.await("Deep one")
        h.key(KeyEvent.VK_DOWN)
        h.key(KeyEvent.VK_ENTER)
        assertTrue(h.eventually { selected.toList() == listOf("deep2") }, "Enter chose Deep two: $selected")
        assertTrue(h.eventually { h.find("Actions") == null }, "the whole menu closed")
    }

    @Test fun theMenuKeyOpensItWhereTheFocusIs() {
        val h = open { Button("Inside", {}) }
        h.key(KeyEvent.VK_TAB)
        h.key(KeyEvent.VK_CONTEXT_MENU)
        list(h)
        h.key(KeyEvent.VK_ENTER)
        assertTrue(h.eventually { selected.toList() == listOf("cut") }, "the first item has the focus: $selected")
    }

    @Test fun nearTheRightAndBottomEdgesTheListAndSubmenusStayInside() {
        val h = open()
        val canvas = canvasRect(h)
        rightClick(h, Point(canvas.width - 20, canvas.height - 20))
        val frame = list(h)
        assertTrue(canvas.contains(frame.screen), "the list is inside the window: ${frame.screen} in $canvas")
        assertTrue(frame.screen.x + frame.screen.width <= canvas.x + canvas.width - 3, "4 px from the right edge")
        assertTrue(frame.screen.y + frame.screen.height <= canvas.y + canvas.height - 3, "4 px from the bottom edge")
        val more = moreRow(h)
        h.move(more.window, h.centre(more))
        val alpha = h.await("Alpha")
        // No room after the row: the submenu flips before it.
        assertTrue(alpha.screen.x + alpha.screen.width <= more.screen.x + 8, "flipped to the left of its row: ${alpha.screen} vs ${more.screen}")
        h.trace("submenu Alpha ${alpha.screen}, row More ${more.screen}, canvas $canvas")
        assertTrue(canvas.contains(alpha.screen), "the submenu is inside the window: ${alpha.screen}")
        val deeper = h.await("Deeper")
        h.move(deeper.window, h.centre(deeper))
        val deep = h.await("Deep two")
        assertTrue(canvas.contains(deep.screen), "the second level is inside the window: ${deep.screen} in $canvas")
        // It goes on to the left, as cascading menus do, instead of opening back over the first list.
        assertTrue(deep.screen.x + deep.screen.width <= deeper.screen.x + 8, "the second level goes on to the left: ${deep.screen} vs ${deeper.screen}")
    }

    @Test fun aClickOutsideClosesEveryLevel() {
        val h = open()
        rightClick(h, Point(100, 90))
        val more = moreRow(h)
        h.move(more.window, h.centre(more))
        val deeper = h.await("Deeper")
        h.move(deeper.window, h.centre(deeper))
        h.await("Deep one")
        // A press inside a submenu does not close the menu (a row's gap would choose nothing): hover only.
        val canvas = canvasRect(h)
        h.click(h.window, Point(canvas.width - 40, canvas.height - 40))
        assertTrue(h.eventually { h.find("Actions") == null && h.find("Alpha") == null && h.find("Deep one") == null }, "everything closed")
        assertEquals(1, closes.get())
        assertTrue(selected.isEmpty())
        // A click on a submenu item works (the press inside a submenu is not an outside click).
        rightClick(h, Point(100, 90))
        val more2 = moreRow(h)
        h.move(more2.window, h.centre(more2))
        h.click(h.await("Alpha"))
        assertTrue(h.eventually { selected.toList() == listOf("alpha") }, "Alpha chosen by click: $selected")
        assertNotNull(closes.get())
    }
}
