package org.boxtheta.ui.components

import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [BtWindow] with the custom frame (forced on macOS) resized for real: the menu bar folds into Menu and back,
 * [LocalBtWidthClass] follows the window, and [ResponsiveShell] swaps its sidebar for the drawer below 720 dp.
 * Run by `./gradlew :components:windowTest`; skipped headless. The window is resized with `setSize` (as the
 * OS's edge drag ends up doing); input is posted (WindowTestHarness, no java.awt.Robot).
 */
class ResponsiveFrameWindowTest {
    private val labels = listOf("File", "Edit", "Selection", "View", "Go", "Run", "Terminal", "Window", "Help")
    private val runs = CopyOnWriteArrayList<String>()
    private val menuBarState = MenuBarState()
    private val classes = CopyOnWriteArrayList<BtWidthClass>()
    private val chosen = CopyOnWriteArrayList<String>()
    private val focusLog = CopyOnWriteArrayList<String>()
    private var harness: WindowTestHarness? = null

    @AfterTest fun close() {
        harness?.close()
    }

    private fun menus() = labels.map { l ->
        MenuBarMenu(l, l.first(), listOf(
            MenuBarItem.Action("$l first", { runs += "$l first" }, mnemonic = 'i'),
            MenuBarItem.Action("$l second", { runs += "$l second" }, mnemonic = 'c'),
        ))
    }

    private fun open(width: Int, content: @Composable () -> Unit): WindowTestHarness {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val h = WindowTestHarness().also { harness = it }
        h.start {
            TestBtWindow(h, size = DpSize(width.dp, 440.dp), title = "Responsive test", decoration = BtWindowDecoration.Custom, menuBar = menus(), menuBarState = menuBarState) {
                content()
            }
        }
        return h
    }

    @Composable
    private fun RecordClass() {
        val c = LocalBtWidthClass.current
        SideEffect { if (classes.lastOrNull() != c) classes += c }
    }

    private fun resize(h: WindowTestHarness, width: Int) {
        h.onEdt { h.window.setSize(width, h.window.height) }
        assertTrue(h.eventually(3000) { h.window.width == width }, "resized to $width: ${h.onEdt { h.window.width }}")
        h.settle(300)
    }

    /** The element named [name] whose top is in the title bar (above [maxY] px from the window's top). */
    private fun inTitleBar(h: WindowTestHarness, name: String, maxY: Int = 44): WindowTestHarness.Found? {
        val top = h.onEdt { h.window.locationOnScreen.y }
        return h.findAll { it == name }.firstOrNull { it.screen.y - top < maxY && it.window === h.window }
    }

    private fun insideWindow(h: WindowTestHarness, r: Rectangle): Boolean = h.onEdt { h.window.bounds.contains(r) }

    @Test fun narrowingFoldsTheMenusIntoMenuAndWideningRestoresThem() {
        val h = open(1000) { RecordClass() }
        h.await("Help")
        assertFalse(menuBarState.isCollapsed, "every title fits at 1000 dp")
        assertNull(inTitleBar(h, MenuBarSpec.COLLAPSED_LABEL))
        assertEquals(BtWidthClass.Medium, classes.last())

        resize(h, 520)
        assertTrue(h.eventually { menuBarState.isCollapsed }, "folded at 520 dp")
        val menu = assertNotNull(h.eventually { inTitleBar(h, MenuBarSpec.COLLAPSED_LABEL) != null }.let { inTitleBar(h, MenuBarSpec.COLLAPSED_LABEL) }, "Menu in the title bar")
        assertNull(inTitleBar(h, "Help"), "the titles are gone")
        for (b in listOf(WindowText.MINIMIZE, WindowText.MAXIMIZE, WindowText.CLOSE)) {
            val f = assertNotNull(inTitleBar(h, b), "$b stays")
            assertTrue(insideWindow(h, f.screen), "$b inside the window: ${f.screen} in ${h.onEdt { h.window.bounds }}")
        }
        assertTrue(menu.screen.x + menu.screen.width < h.await(WindowText.MINIMIZE).screen.x, "Menu before the buttons")
        assertEquals(BtWidthClass.Compact, classes.last(), "LocalBtWidthClass follows the window: $classes")

        resize(h, 1000)
        assertTrue(h.eventually { !menuBarState.isCollapsed }, "unfolded at 1000 dp")
        assertTrue(h.eventually { inTitleBar(h, "Help") != null }, "the titles are back")
        assertNull(inTitleBar(h, MenuBarSpec.COLLAPSED_LABEL))
        assertEquals(BtWidthClass.Medium, classes.last(), "$classes")
        assertEquals(listOf(BtWidthClass.Medium, BtWidthClass.Compact, BtWidthClass.Medium), classes.toList(), "one recomposition per class change")

        // Expanded needs 1200 dp: only where the screen has the room.
        val room = h.onEdt { h.window.graphicsConfiguration.bounds.width - h.window.x }
        if (room >= 1240) {
            resize(h, 1220)
            assertEquals(BtWidthClass.Expanded, classes.last(), "$classes")
        } else {
            h.trace("Expanded not checked: $room px to the screen's edge")
        }
    }

    @Test fun theFoldedMenuOpensByClickAndItsSubmenusWork() {
        val h = open(520) { RecordClass() }
        val w = h.window
        assertTrue(h.eventually { menuBarState.isCollapsed })
        val menu = assertNotNull(h.eventually { inTitleBar(h, MenuBarSpec.COLLAPSED_LABEL) != null }.let { inTitleBar(h, MenuBarSpec.COLLAPSED_LABEL) })
        h.click(menu)
        assertTrue(h.eventually { menuBarState.openMenu == 0 }, "a click opens Menu")
        // Hover the Edit row: its submenu opens; click its first item.
        val edit = h.await("Edit")
        h.move(edit.window, h.centre(edit))
        val first = h.await("Edit first")
        assertTrue(first.screen.x >= edit.screen.x + edit.screen.width - 2, "the submenu opens beside its row: ${first.screen} vs ${edit.screen}")
        assertTrue(insideWindow(h, first.screen), "the submenu is inside the window")
        h.click(first)
        assertTrue(h.eventually { runs.toList() == listOf("Edit first") }, "the item ran: $runs")
        assertTrue(h.eventually { menuBarState.openMenu == -1 }, "and the menu closed")
        // A click on Menu then a click outside closes it.
        h.click(menu)
        assertTrue(h.eventually { menuBarState.openMenu == 0 })
        h.click(w, java.awt.Point(w.width / 2, w.height - 60))
        assertTrue(h.eventually { menuBarState.openMenu == -1 }, "a click outside closes it")
    }

    @Test fun theFoldedMenuWorksFromTheKeyboard() {
        val h = open(520) { RecordClass() }
        assertTrue(h.eventually { menuBarState.isCollapsed })
        // Alt alone: keyboard mode on Menu; ↓ opens it on its first row; → opens File; Enter runs File first.
        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { menuBarState.isKeyboardActive && menuBarState.highlightedMenu == 0 }, "Alt marks Menu")
        h.key(KeyEvent.VK_DOWN)
        assertTrue(h.eventually { menuBarState.openMenu == 0 }, "↓ opens Menu")
        h.key(KeyEvent.VK_DOWN) // second row: Edit
        h.key(KeyEvent.VK_RIGHT)
        assertTrue(h.eventually { menuBarState.activePath.size == 2 }, "→ opens Edit's submenu: ${menuBarState.activePath}")
        h.await("Edit first")
        h.key(KeyEvent.VK_DOWN)
        h.key(KeyEvent.VK_ENTER)
        assertTrue(h.eventually { runs.toList() == listOf("Edit second") }, "Enter ran Edit second: $runs (path ${menuBarState.activePath})")
        assertTrue(h.eventually { menuBarState.openMenu == -1 && !menuBarState.isKeyboardActive })
        // Alt+mnemonic opens Menu with that submenu open.
        h.modifierDown(KeyEvent.VK_ALT, InputEvent.ALT_DOWN_MASK)
        h.key(KeyEvent.VK_V, InputEvent.ALT_DOWN_MASK, 'v')
        h.modifierUp(KeyEvent.VK_ALT)
        assertTrue(h.eventually { menuBarState.openMenu == 0 && menuBarState.activePath.size == 2 }, "Alt+V opens Menu ▸ View: ${menuBarState.activePath}")
        h.await("View first")
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { menuBarState.activePath.size == 1 }, "Esc closes the submenu only: ${menuBarState.activePath}")
        h.key(KeyEvent.VK_ESCAPE)
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { menuBarState.openMenu == -1 && !menuBarState.isKeyboardActive }, "Esc leaves the bar")
    }

    @Test fun responsiveShellSwapsTheSidebarForTheDrawerAndFocusReturns() {
        val overview = MutableInteractionSource()
        val h = open(900) {
            RecordClass()
            LaunchedEffect(overview) {
                overview.interactions.collect { i ->
                    when (i) {
                        is FocusInteraction.Focus -> focusLog += "overview+"
                        is FocusInteraction.Unfocus -> focusLog += "overview-"
                    }
                }
            }
            ResponsiveShell(
                sections = listOf(SidebarSection(listOf(
                    SidebarItem("#overview", "Overview", onClick = { chosen += "overview" }, interactionSource = overview),
                    SidebarItem("#ports", "Ports", onClick = { chosen += "ports" }),
                ))),
                label = "Sections",
                drawerTitle = "Go to",
            ) {
                Box(Modifier.padding(16.dp)) {
                    Button("Apply", { chosen += "apply" }, Modifier.onFocusChanged { if (it.isFocused) focusLog += "apply+" })
                }
            }
        }
        val w = h.window
        val y0 = h.onEdt { w.locationOnScreen.y }
        fun shellMenu() = h.findAll { it == ResponsiveShellSpec.MENU_LABEL }.firstOrNull { it.screen.y - y0 > 44 }
        assertNotNull(h.await("Overview"), "docked at 900 dp")
        assertNull(shellMenu(), "no Menu button while docked")

        resize(h, 600)
        assertEquals(BtWidthClass.Compact, classes.last())
        assertTrue(h.eventually { h.find("Overview") == null }, "the sidebar left the layout")
        val menu = assertNotNull(h.eventually { shellMenu() != null }.let { shellMenu() }, "the shell's Menu button")
        h.click(menu)
        h.await("Overview")
        assertTrue(h.eventually { h.find("Go to") != null }, "the drawer is open, titled Go to")
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { h.find("Overview") == null }, "Esc closes the drawer")
        // Focus is back on the Menu button: Space opens the drawer again.
        h.key(KeyEvent.VK_SPACE, char = ' ')
        assertTrue(h.eventually { h.find("Overview") != null }, "Space on the Menu button reopens the drawer (focus returned to it)")
        h.click(h.await("Ports"))
        assertTrue(h.eventually { chosen.toList() == listOf("ports") && h.find("Overview") == null }, "choosing an item closes the drawer: $chosen")
        h.key(KeyEvent.VK_SPACE, char = ' ')
        assertTrue(h.eventually { h.find("Overview") != null }, "focus returned to Menu after choosing")

        // Widen with the drawer open (focus on a sidebar item in it): the drawer closes, the sidebar docks, and focus
        // goes to the docked sidebar instead of being lost with the drawer.
        h.key(KeyEvent.VK_TAB) // into the drawer's items
        focusLog.clear()
        resize(h, 900)
        assertEquals(BtWidthClass.Medium, classes.last())
        assertTrue(h.eventually { shellMenu() == null && h.find("Go to") == null }, "the drawer and the Menu button are gone: menu ${shellMenu()?.screen}, drawer ${h.find("Go to")?.screen}, window ${h.onEdt { w.bounds }}")
        val docked = h.await("Overview")
        assertTrue(docked.screen.x - h.onEdt { w.locationOnScreen.x } < 40, "the sidebar is docked at the start: ${docked.screen}")
        assertTrue(h.eventually { focusLog.lastOrNull() == "overview+" }, "focus went to the docked sidebar: $focusLog")
        // Narrowing with focus in the docked sidebar: focus goes to the Menu button (Space opens the drawer).
        resize(h, 600)
        assertTrue(h.eventually { shellMenu() != null }, "compact again")
        assertTrue(h.eventually { h.find("Overview") == null }, "the drawer is closed")
        h.key(KeyEvent.VK_SPACE, char = ' ')
        assertTrue(h.eventually { h.find("Overview") != null }, "focus moved to the Menu button: Space opens the drawer")
        h.key(KeyEvent.VK_ESCAPE)
    }
}
