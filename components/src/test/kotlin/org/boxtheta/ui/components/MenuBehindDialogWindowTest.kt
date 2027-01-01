package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.jetbrains.skiko.SkiaLayer
import org.junit.Assume.assumeFalse
import java.awt.Component
import java.awt.Container
import java.awt.Dialog
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * A choice in a menu that opens a modal AWT dialog at once, as `FileDialog` is one, and returns only when that is
 * answered: the menu is gone from the window behind it, not only when the dialog is (real windows,
 * `./gradlew :components:windowTest`; skipped headless). For the three menus of the library, by key and by click.
 */
class MenuBehindDialogWindowTest {
    private lateinit var h: WindowTestHarness
    private var dialog: Dialog? = null
    @Volatile private var answered = false

    @BeforeTest fun setUp() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        h = WindowTestHarness()
    }

    @AfterTest fun tearDown() {
        if (!::h.isInitialized) return
        h.onEdt { dialog?.dispose() }
        h.close()
    }

    /** What the item runs. It stays in here while the dialog is open; the event queue goes on meanwhile. */
    private fun ask() {
        val d = Dialog(h.window, "Question", true)
        d.isAutoRequestFocus = false // the keyboard stays with whoever uses the machine
        d.setBounds(h.window.x + 30, h.window.y + h.window.height + 10, 200, 60)
        dialog = d
        d.isVisible = true
        answered = true
    }

    private val items = listOf(MenuItem.Action("ask", "Ask", onSelect = ::ask), MenuItem.Action("other", "Other"))

    private fun open() {
        h.start {
            TestBtWindow(
                h, size = DpSize(520.dp, 340.dp), title = "Main", decoration = BtWindowDecoration.Custom,
                menuBar = listOf(MenuBarMenu("Bar", items = listOf(MenuBarItem.Action("Ask", ::ask), MenuBarItem.Action("Other", {})))),
            ) {
                Column {
                    Menu("Button", items)
                    ContextMenu(items, Modifier.fillMaxSize(), label = "Actions") { Box(Modifier.fillMaxSize()) }
                }
            }
        }
        h.await(WindowText.CLOSE)
    }

    private fun layerIn(c: Component): SkiaLayer? = c as? SkiaLayer ?: (c as? Container)?.components?.firstNotNullOfOrNull(::layerIn)

    /** What was drawn last in the part [r] of the window (screen coordinates). */
    private fun drawn(r: Rectangle): List<Int> = h.onEdt {
        val layer = layerIn(h.window)!!
        val picture = layer.screenshot()!!
        val scale = picture.width / layer.width.toDouble()
        val o = layer.locationOnScreen
        (r.y until r.y + r.height step 2).flatMap { y ->
            (r.x until r.x + r.width step 2).map { x -> picture.getColor(((x - o.x) * scale).toInt(), ((y - o.y) * scale).toInt()) }
        }
    }

    /** [show] opens a menu, [choose] takes its item Ask. The place of the item is looked at before, meanwhile and after. */
    private fun check(show: () -> Unit, choose: (WindowTestHarness.Found) -> Unit) {
        open()
        // Where the pointer is while a picture is taken: over nothing that shows it.
        val aside = Point(500, 330)
        fun picture(r: Rectangle): List<Int> { h.move(h.window, aside); return drawn(r) }
        show()
        val place = h.await("Ask").screen
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { h.find("Ask") == null })
        h.key(KeyEvent.VK_ESCAPE) // the menu bar, too
        h.settle(300)
        val without = picture(place)

        show()
        val item = h.await("Ask")
        assertEquals(place, item.screen)
        h.settle(400) // it fades in
        assertNotEquals(without, drawn(place), "the menu is drawn")
        choose(item)
        assertTrue(h.eventually(3000) { dialog?.isShowing == true }, "the dialog opened")
        val isGone = h.eventually(2000) { h.find("Ask") == null }
        assertFalse(answered, "the item runs until the dialog is answered")
        assertTrue(isGone, "the menu is gone while the dialog is open")
        assertTrue(h.eventually(2000) { drawn(place) == without }, "nothing of it is drawn while the dialog is open")

        h.onEdt { dialog!!.dispose() }
        assertTrue(h.eventually { answered }, "the item returned")
        h.settle(200)
        assertTrue(h.find("Ask") == null, "the menu stays closed")
        assertEquals(without, picture(place))
    }

    private fun rightClick() = h.click(h.window, Point(200, 200), button = MouseEvent.BUTTON3, popupTrigger = true)
    private val enter: (WindowTestHarness.Found) -> Unit = { h.key(KeyEvent.VK_ENTER) }
    private val click: (WindowTestHarness.Found) -> Unit = { h.click(it) }

    @Test fun aContextMenuByClick() = check(::rightClick, click)

    @Test fun aContextMenuByKey() = check(::rightClick, enter)

    @Test fun aMenuByClick() = check({ h.click(h.await("Button")) }, click)

    @Test fun aMenuByKey() = check({ h.click(h.await("Button")) }, enter)

    @Test fun theMenuBarByClick() = check({ h.click(h.await("Bar")) }, click)

    @Test fun theMenuBarByKey() = check(
        {
            h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
            h.modifierUp(KeyEvent.VK_ALT)
            h.key(KeyEvent.VK_DOWN)
        },
        enter,
    )
}
