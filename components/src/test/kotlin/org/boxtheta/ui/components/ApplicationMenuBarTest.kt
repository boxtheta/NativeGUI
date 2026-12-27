package org.boxtheta.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtPlatform
import java.awt.Component
import java.awt.KeyboardFocusManager
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.JCheckBoxMenuItem
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JRadioButtonMenuItem
import javax.swing.KeyStroke
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * [ApplicationMenuBar] with a stand-in for the system: what it is handed, that it follows the menus, and its shortcuts
 * (headless; `ApplicationMenuBarWindowTest` has the windows).
 */
@OptIn(ExperimentalTestApi::class)
class ApplicationMenuBarTest {
    private val runs = mutableListOf<String>()
    private var saveable by mutableStateOf(true)
    private var saveLabel by mutableStateOf("Save")
    private var wrap by mutableStateOf(false)
    private var theme by mutableStateOf("Light")
    private var recent by mutableStateOf(listOf("a.bin"))
    private var viewEnabled by mutableStateOf(true)
    private var saveKey by mutableStateOf(Key.S)

    /** What the action does is another one after each change, as an application's lambdas are. */
    private var document by mutableStateOf("one")

    private var shown by mutableStateOf(true)
    private var front = true

    /** The bars the system was handed, in order (null: none any more). */
    private val handed = mutableListOf<JMenuBar?>()

    private fun menus(): List<MenuBarMenu> {
        val doc = document
        return listOf(
            MenuBarMenu("File", 'F', listOf(
                MenuBarItem.Action(saveLabel, { runs += "save $doc" }, MenuShortcut(saveKey), mnemonic = 'S', enabled = saveable),
                MenuBarItem.Submenu("Recent", recent.map { name -> MenuBarItem.Action(name, { runs += name }) }),
                MenuBarItem.Separator,
                MenuBarItem.Action("Close", { runs += "close" }),
            )),
            MenuBarMenu("View", 'V', listOf(
                MenuBarItem.Toggle("Wrap", wrap, { wrap = it }, MenuShortcut(Key.W, shift = true)),
                MenuBarItem.Radio("Light", theme == "Light", { theme = "Light" }),
                MenuBarItem.Radio("Dark", theme == "Dark", { theme = "Dark" }),
            ), enabled = viewEnabled),
        )
    }

    private fun ComposeUiTest.start(): JMenuBar {
        setBtContent { if (shown) ApplicationMenuBar(menus(), { handed += it }, { front }) }
        waitForIdle()
        return assertNotNull(handed.single())
    }

    private fun JMenuBar.menu(i: Int): JMenu = getMenu(i)
    private fun JMenu.item(i: Int): JMenuItem = menuComponents[i] as JMenuItem

    private val primary = if (BtPlatform.isMac) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK

    /** A key pressed in a window's focused element, that did not use it unless [used]. */
    private fun ComposeUiTest.press(code: Int, modifiers: Int = primary, used: Boolean = false, id: Int = KeyEvent.KEY_PRESSED, char: Char = KeyEvent.CHAR_UNDEFINED): KeyEvent {
        val e = KeyEvent(focused, id, 0L, modifiers, code, char)
        if (used) e.consume()
        KeyboardFocusManager.getCurrentKeyboardFocusManager().dispatchKeyEvent(e)
        waitForIdle()
        return e
    }

    private val focused: Component = JPanel()

    @Test fun theSystemIsHandedTheMenus() = runComposeUiTest {
        val bar = start()
        assertEquals(listOf("File", "View"), List(bar.menuCount) { bar.menu(it).text })
        val file = bar.menu(0).menuComponents
        assertEquals(4, file.size)
        assertEquals("Save", (file[0] as JMenuItem).text)
        assertEquals(listOf("a.bin"), assertIs<JMenu>(file[1]).menuComponents.map { (it as JMenuItem).text })
        assertIs<JPopupMenu.Separator>(file[2])
        assertEquals("Close", (file[3] as JMenuItem).text)
        assertIs<JCheckBoxMenuItem>(bar.menu(1).item(0))
        assertIs<JRadioButtonMenuItem>(bar.menu(1).item(1))
        assertIs<JRadioButtonMenuItem>(bar.menu(1).item(2))
    }

    @Test fun theyHaveTheirStatesAndShortcuts() = runComposeUiTest {
        saveable = false
        val bar = start()
        val save = bar.menu(0).item(0)
        assertFalse(save.isEnabled)
        assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_S, primary), save.accelerator)
        assertNull(bar.menu(0).item(3).accelerator)
        assertTrue(bar.menu(0).item(3).isEnabled)
        assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_W, primary or InputEvent.SHIFT_DOWN_MASK), bar.menu(1).item(0).accelerator)
        assertEquals(listOf(false, true, false), List(3) { bar.menu(1).item(it).isSelected })
    }

    @Test fun choosingAnItemRunsItAndTheMenusFollow() = runComposeUiTest {
        val bar = start()
        bar.menu(0).item(3).doClick(0)
        (bar.menu(0).item(1) as JMenu).item(0).doClick(0)
        assertEquals(listOf("close", "a.bin"), runs)
        bar.menu(1).item(0).doClick(0)
        bar.menu(1).item(2).doClick(0)
        waitForIdle()
        assertTrue(wrap)
        assertEquals("Dark", theme)
        assertEquals(listOf(true, false, true), List(3) { bar.menu(1).item(it).isSelected })
    }

    @Test fun aChangeReachesTheBarThatIsShown() = runComposeUiTest {
        val bar = start()
        saveLabel = "Save all"
        saveable = false
        saveKey = Key.D
        recent = listOf("b.bin", "<html>c")
        viewEnabled = false
        document = "two"
        waitForIdle()
        val save = bar.menu(0).item(0)
        assertEquals("Save all", save.text)
        assertFalse(save.isEnabled)
        assertEquals(KeyStroke.getKeyStroke(KeyEvent.VK_D, primary), save.accelerator)
        assertEquals(listOf("b.bin", "\u200B<html>c"), (bar.menu(0).item(1) as JMenu).menuComponents.map { (it as JMenuItem).text })
        assertFalse(bar.menu(1).isEnabled)
        saveable = true
        waitForIdle()
        save.doClick(0)
        assertEquals(listOf("save two"), runs, "the action as it is now")
        assertSame(bar, handed.single(), "the same bar, not one for each change")
    }

    @Test fun aShortcutRunsItsItemOnce() = runComposeUiTest {
        start()
        assertTrue(press(KeyEvent.VK_S).isConsumed)
        assertEquals(listOf("save one"), runs)
        press(KeyEvent.VK_W, primary or InputEvent.SHIFT_DOWN_MASK)
        assertTrue(wrap)
        assertFalse(press(KeyEvent.VK_S, modifiers = 0).isConsumed, "S alone is not its shortcut")
        press(KeyEvent.VK_S, id = KeyEvent.KEY_RELEASED)
        press(KeyEvent.VK_UNDEFINED, id = KeyEvent.KEY_TYPED, char = 's')
        assertEquals(listOf("save one"), runs)
    }

    @Test fun aShortcutIsLeftToAnElementThatUsesItAndToAWindowWithItsOwnMenus() = runComposeUiTest {
        start()
        press(KeyEvent.VK_S, used = true)
        front = false
        assertFalse(press(KeyEvent.VK_S).isConsumed)
        assertEquals(emptyList(), runs)
    }

    @Test fun aShortcutOfADisabledItemOrMenuDoesNothing() = runComposeUiTest {
        saveable = false
        viewEnabled = false
        start()
        press(KeyEvent.VK_S)
        press(KeyEvent.VK_W, primary or InputEvent.SHIFT_DOWN_MASK)
        assertEquals(emptyList(), runs)
        assertFalse(wrap)
    }

    @Test fun theMenusAndTheirShortcutsGoWithTheComposable() = runComposeUiTest {
        start()
        shown = false
        waitForIdle()
        assertEquals(2, handed.size)
        assertNull(handed.last())
        press(KeyEvent.VK_S)
        assertEquals(emptyList(), runs)
        shown = true
        waitForIdle()
        press(KeyEvent.VK_S)
        assertEquals(listOf("save one"), runs, "once, by the bar that is there now")
    }

    /** AWT throws at a default menu bar in an application whose menus stay in its windows. */
    @Test fun nothingIsHandedOverWhereMenusStayInTheWindows() {
        val name = "apple.laf.useScreenMenuBar"
        menusGoToTheSystem() // loads Skiko, which sets the property once
        val before = System.getProperty(name)
        try {
            System.clearProperty(name)
            assertEquals(false, menusGoToTheSystem())
            System.setProperty(name, "true")
            assertEquals(true, menusGoToTheSystem())
        } finally {
            if (before == null) System.clearProperty(name) else System.setProperty(name, before)
        }
    }
}
