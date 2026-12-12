package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import java.awt.Cursor
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * DataTable's multi-selection and column resizing in a real window ([BtWindow] with the custom frame and a menu
 * bar, so the menu bar's Alt handling is in the path), run by `./gradlew :components:windowTest`; skipped headless.
 * Input is posted to the AWT event queue (WindowTestHarness: no java.awt.Robot); rows are found by their
 * accessible names, the header boundary from the table's place and the set width.
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
class DataTableWindowTest {
    private class Item(val id: String, val name: String, val size: Int)

    private val items = listOf(
        Item("a", "alpha", 20), Item("b", "bravo", 60), Item("c", "charlie", 5),
        Item("d", "delta", 30), Item("e", "echo", 10), Item("f", "foxtrot", 90),
    )
    private val columns = listOf(
        DataTableColumn<Item>("name", "Name", { it.name }, sortable = true),
        DataTableColumn("size", "Size", { it.size }, numeric = true, sortable = true),
        DataTableColumn("kind", "Kind", { if (it.size > 25) "large" else "small" }),
    )

    @Volatile private var selection: Set<Any> = emptySet()
    private val sorts = CopyOnWriteArrayList<DataTableSort>()
    private val menus = CopyOnWriteArrayList<Any>()
    @Volatile private var widths: Map<String, Dp> = emptyMap()
    private val widthReports = CopyOnWriteArrayList<Map<String, Dp>>()
    /** The table's top-left in canvas coordinates (dp: AWT's logical pixels). */
    @Volatile private var tableAt = Point(0, 0)
    @Volatile private var probeAt = Point(0, 0)
    private val probeEvents = CopyOnWriteArrayList<String>()
    private val menuBarState = MenuBarState()
    private val menuChosen = CopyOnWriteArrayList<String>()

    private var harness: WindowTestHarness? = null

    @AfterTest fun close() {
        harness?.close()
    }

    @Composable
    private fun Content() {
        Column(Modifier.padding(16.dp)) {
            Box(
                Modifier.onGloballyPositioned {
                    val p = it.positionInWindow()
                    tableAt = Point(Math.round(p.x / density()), Math.round(p.y / density()))
                },
            ) {
                DataTable(
                    columns, items, { it.id },
                    modifier = Modifier.width(560.dp),
                    selectionMode = DataTableSelectionMode.Multiple,
                    onSelectionChange = { selection = it },
                    onSortChange = { sorts += it },
                    onRowContextMenu = { id, _ -> menus += id },
                    resizableColumns = true,
                    defaultColumnWidths = mapOf("name" to 200.dp),
                    onColumnWidthsChange = { widths = it; widthReports += it },
                )
            }
            // What Compose reports for a press (the Ctrl+click question).
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(120.dp, 32.dp)
                    .onGloballyPositioned {
                        val p = it.positionInWindow()
                        probeAt = Point((p.x / density()).toInt(), (p.y / density()).toInt())
                    }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent()
                                if (e.type != PointerEventType.Press && e.type != PointerEventType.Release) continue
                                val native = e.nativeEvent as? MouseEvent
                                probeEvents += "${e.type} primary=${e.buttons.isPrimaryPressed} secondary=${e.buttons.isSecondaryPressed} " +
                                    "ctrl=${e.keyboardModifiers.isCtrlPressed} meta=${e.keyboardModifiers.isMetaPressed} " +
                                    "button=${e.button} awtButton=${native?.button} popupTrigger=${native?.isPopupTrigger}"
                            }
                        }
                    },
            )
        }
    }

    private var density = 1f
    private fun density() = density

    private fun open(): WindowTestHarness {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val h = WindowTestHarness().also { harness = it }
        h.start {
            TestBtWindow(
                h,
                size = DpSize(640.dp, 460.dp),
                title = "DataTable test",
                decoration = BtWindowDecoration.Custom,
                menuBarState = menuBarState,
                menuBar = listOf(
                    MenuBarMenu("File", 'F', listOf(MenuBarItem.Action("Open", { menuChosen += "open" }))),
                    MenuBarMenu("Edit", 'E', listOf(MenuBarItem.Action("Copy", { menuChosen += "copy" }))),
                ),
            ) {
                density = androidx.compose.ui.platform.LocalDensity.current.density
                Content()
            }
        }
        h.await(what = "row alpha") { it.startsWith("Name: alpha") }
        return h
    }

    private fun row(h: WindowTestHarness, name: String): Point {
        val f = h.await(what = "row $name") { it.startsWith("Name: $name,") }
        return h.centre(f)
    }

    /** A point on the boundary after the Name column (set to [nameWidth] dp), in the header's middle. */
    private fun boundary(h: WindowTestHarness, nameWidth: Int): Point {
        val first = h.await(what = "row alpha") { it.startsWith("Name: alpha,") }
        val firstTop = h.toCanvas(first.window, Point(first.screen.x, first.screen.y)).y
        return Point(tableAt.x + nameWidth, (tableAt.y + firstTop) / 2)
    }

    @Test fun clickCmdClickShiftClickAndCmdASelectInARealWindow() {
        val h = open()
        val w = h.window
        h.click(w, row(h, "bravo"))
        assertTrue(h.eventually { selection == setOf<Any>("b") }, "click selects bravo only: $selection")
        h.click(w, row(h, "delta"), mods = InputEvent.META_DOWN_MASK)
        assertTrue(h.eventually { selection == setOf<Any>("b", "d") }, "Cmd+click adds delta: $selection")
        h.click(w, row(h, "bravo"), mods = InputEvent.META_DOWN_MASK)
        assertTrue(h.eventually { selection == setOf<Any>("d") }, "Cmd+click toggles bravo off: $selection")
        // The anchor is the last row clicked or toggled without Shift: bravo (toggled off).
        h.click(w, row(h, "foxtrot"), mods = InputEvent.SHIFT_DOWN_MASK)
        assertTrue(h.eventually { selection == setOf<Any>("b", "c", "d", "e", "f") }, "Shift+click selects bravo..foxtrot from the anchor: $selection")
        h.click(w, row(h, "alpha"), mods = InputEvent.SHIFT_DOWN_MASK or InputEvent.META_DOWN_MASK)
        assertTrue(h.eventually { selection == setOf<Any>("a", "b", "c", "d", "e", "f") }, "Cmd+Shift+click adds alpha..delta: $selection")
        h.click(w, row(h, "charlie"))
        assertTrue(h.eventually { selection == setOf<Any>("c") })
        // Keys go to the body, which took focus on the press.
        h.key(KeyEvent.VK_A, InputEvent.META_DOWN_MASK, 'a')
        assertTrue(h.eventually { selection.size == 6 }, "Cmd+A selects every row: $selection (focus ${h.focusOwner()})")
        h.key(KeyEvent.VK_DOWN, InputEvent.SHIFT_DOWN_MASK)
        assertTrue(sorts.isEmpty(), "nothing sorted")
        assertTrue(menuChosen.isEmpty() && menuBarState.openMenu == -1, "the menu bar was not involved")
    }

    /**
     * The flagged risk: macOS delivers a Ctrl+click as a press of button 1 with CTRL_DOWN_MASK, marked as the popup
     * trigger. Records what Compose makes of it, then what the table does (macOS convention: the context menu).
     */
    @Test fun ctrlClickOnMacIsTheContextMenu() {
        val h = open()
        assumeTrue("macOS convention", WindowTestHarness.isMac)
        val w = h.window
        val probe = Point(probeAt.x + 20, probeAt.y + 10)
        // As macOS reports it (popup trigger), and the same event without the popup-trigger flag.
        h.click(w, probe, mods = InputEvent.CTRL_DOWN_MASK, popupTrigger = true)
        h.click(w, probe, mods = InputEvent.CTRL_DOWN_MASK, popupTrigger = false)
        h.click(w, probe, mods = InputEvent.META_DOWN_MASK)
        h.trace("compose pointer events for Ctrl+click (popup trigger), Ctrl+click (no trigger), Cmd+click:\n  " + probeEvents.joinToString("\n  "))
        println("bt-window-test: " + probeEvents.joinToString(" | "))
        assertTrue(probeEvents.size >= 6, "probe saw the presses: $probeEvents")
        assertTrue("secondary=true" in probeEvents[0] && "primary=false" in probeEvents[0], "Compose reports a macOS Ctrl+click as a secondary press: ${probeEvents[0]}")
        assertTrue("primary=true" in probeEvents[4], "Cmd+click is primary: ${probeEvents[4]}")

        h.click(w, row(h, "alpha"))
        h.click(w, row(h, "bravo"), mods = InputEvent.META_DOWN_MASK)
        assertTrue(h.eventually { selection == setOf<Any>("a", "b") })
        // Ctrl+click on a selected row: the context menu for the selection, nothing toggled.
        h.click(w, row(h, "alpha"), mods = InputEvent.CTRL_DOWN_MASK, popupTrigger = true)
        assertTrue(h.eventually { menus.toList() == listOf<Any>("a") }, "Ctrl+click opened the row's context menu: $menus")
        assertEquals(setOf<Any>("a", "b"), selection, "Ctrl+click did not toggle alpha off")
        // On a row outside the selection: selects it only, as any secondary press.
        h.click(w, row(h, "echo"), mods = InputEvent.CTRL_DOWN_MASK, popupTrigger = true)
        assertTrue(h.eventually { menus.toList() == listOf<Any>("a", "e") }, "menus $menus")
        assertEquals(setOf<Any>("e"), selection)
        // A right click is the same.
        h.click(w, row(h, "bravo"), button = MouseEvent.BUTTON3, popupTrigger = true)
        assertTrue(h.eventually { menus.size == 3 }, "right click opens the menu: $menus")
    }

    @Test fun dragOnABoundaryResizesWithoutSortingAndShowsTheResizeCursor() {
        val h = open()
        val w = h.window
        val b = boundary(h, 200)
        h.move(w, Point(b.x - 40, b.y))
        val before = h.cursorOf(w).type
        h.move(w, b)
        assertTrue(h.eventually { h.cursorOf(w).type == Cursor.E_RESIZE_CURSOR }, "resize cursor over the boundary: ${h.cursorOf(w)}")
        h.move(w, Point(b.x - 40, b.y))
        assertTrue(h.eventually { h.cursorOf(w).type != Cursor.E_RESIZE_CURSOR }, "not over the header text: ${h.cursorOf(w)} (was $before)")

        h.drag(w, b, Point(b.x + 60, b.y))
        assertTrue(h.eventually { widths["name"]?.let { abs(it.value - 260f) <= 1.5f } == true }, "dragged 60 dp wider: $widths")
        assertTrue(sorts.isEmpty(), "a drag on the boundary never sorts: $sorts")
        // The handle followed the boundary: drag it back from its new place.
        val b2 = Point(b.x + 60, b.y)
        h.move(w, b2)
        assertTrue(h.eventually { h.cursorOf(w).type == Cursor.E_RESIZE_CURSOR }, "resize cursor at the new boundary")
        h.drag(w, b2, Point(b2.x - 120, b2.y))
        assertTrue(h.eventually { widths["name"]?.let { abs(it.value - 140f) <= 1.5f } == true }, "dragged back 120 dp: $widths")
        assertTrue(sorts.isEmpty(), "still no sort: $sorts")
        // A plain click on the header text sorts (the control: the header is live).
        h.click(w, Point(tableAt.x + 30, b.y))
        assertTrue(h.eventually { sorts.size == 1 }, "a click on the header sorts: $sorts")
    }

    @Test fun doubleClickOnABoundaryFitsTheColumn() {
        val h = open()
        val w = h.window
        val b = boundary(h, 200)
        h.doubleClick(w, b)
        assertTrue(h.eventually { widths["name"]?.let { it.value < 150f && it.value >= 40f } == true }, "fitted to the content (narrower than 200): $widths")
        assertTrue(sorts.isEmpty(), "no sort: $sorts")
        h.trace("fit: Name ${widths["name"]}")
    }

    /**
     * Alt+→ / Alt+← on a focused header in a window with the custom title bar and a menu bar (the flagged risk):
     * the column changes and the menu bar neither opens nor enters keyboard mode; Alt alone still does.
     */
    @Test fun altArrowsOnAHeaderResizeAndLeaveTheMenuBarAlone() {
        val h = open()
        val w = h.window
        // Focus the Name header: Tab from the window's start (the menu bar is not a Tab stop).
        h.key(KeyEvent.VK_TAB)
        assertNotNull(h.focusOwner(), "the window has a focus owner")
        val start = widthReports.size

        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        assertTrue(menuBarState.isAltDown, "the bar saw Alt go down")
        h.key(KeyEvent.VK_RIGHT, InputEvent.ALT_DOWN_MASK)
        h.key(KeyEvent.VK_RIGHT, InputEvent.ALT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { widths["name"]?.let { abs(it.value - 232f) <= 1.5f } == true }, "Alt+→ twice: 200 + 2 × 16 dp: $widths (focus ${h.focusOwner()})")
        assertFalse(menuBarState.isKeyboardActive, "Alt released after Alt+→ does not enter the menu bar's keyboard mode")
        assertEquals(-1, menuBarState.openMenu)
        assertEquals(-1, menuBarState.highlightedMenu)

        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.key(KeyEvent.VK_LEFT, InputEvent.ALT_DOWN_MASK or InputEvent.SHIFT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { widths["name"]?.let { abs(it.value - 168f) <= 1.5f } == true }, "Alt+Shift+← narrows by 64 dp: $widths")
        assertFalse(menuBarState.isKeyboardActive)
        assertEquals(-1, menuBarState.openMenu)
        assertTrue(widthReports.size > start)
        assertTrue(sorts.isEmpty(), "no sort: $sorts")

        // Control: Alt pressed and released alone does focus the bar, and again leaves it; Alt+F opens File.
        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { menuBarState.isKeyboardActive }, "bare Alt enters keyboard mode")
        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { !menuBarState.isKeyboardActive }, "bare Alt again leaves it")
        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.key(KeyEvent.VK_F, InputEvent.ALT_DOWN_MASK, 'f')
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { menuBarState.openMenu == 0 }, "Alt+F opens File")
        h.key(KeyEvent.VK_ESCAPE)
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { menuBarState.openMenu == -1 && !menuBarState.isKeyboardActive })
        // Focus stayed on the header: Alt+→ still resizes.
        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.key(KeyEvent.VK_RIGHT, InputEvent.ALT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { widths["name"]?.let { abs(it.value - 184f) <= 1.5f } == true }, "Alt+→ after the menu: $widths")
        assertFalse(menuBarState.isKeyboardActive)
    }
}
