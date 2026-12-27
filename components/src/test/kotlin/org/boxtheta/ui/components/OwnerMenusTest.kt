package org.boxtheta.ui.components

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.window.setContent
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtPlatform
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import javax.swing.JLabel
import javax.swing.JMenuBar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** What a window that does not block its owner does with a shortcut of the owner's menus, in no window (headless). */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class OwnerMenusTest {
    private val runs = mutableListOf<String>()
    private var wrap by mutableStateOf(false)
    private var theme by mutableStateOf("light")
    private var saveable by mutableStateOf(true)
    private var viewEnabled by mutableStateOf(true)

    private fun menus() = listOf(
        MenuBarMenu("File", items = listOf(
            MenuBarItem.Action("Save", { runs += "save" }, MenuShortcut(Key.S), enabled = saveable),
            MenuBarItem.Submenu("Export", listOf(MenuBarItem.Action("As text", { runs += "text" }, MenuShortcut(Key.E, shift = true)))),
            MenuBarItem.Separator,
            MenuBarItem.Action("Quit", { runs += "quit" }),
        )),
        MenuBarMenu("View", enabled = viewEnabled, items = listOf(
            MenuBarItem.Toggle("Wrap", wrap, { wrap = it; runs += "wrap $it" }, MenuShortcut(Key.W)),
            MenuBarItem.Radio("Dark", theme == "dark", { theme = "dark"; runs += "dark" }, MenuShortcut(Key.D)),
        )),
    )

    private val primary = if (BtPlatform.isMac) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
    private fun awt(code: Int, modifiers: Int = primary) = KeyEvent(JLabel(), KeyEvent.KEY_PRESSED, 0L, modifiers, code, KeyEvent.CHAR_UNDEFINED)

    private fun ComposeUiTest.swingBar(): JMenuBar {
        val bar = JMenuBar()
        setBtContent {
            val parent = rememberCompositionContext()
            DisposableEffect(Unit) {
                val composition = bar.setContent(parent) { NativeMenus(menus()) }
                onDispose { composition.dispose() }
            }
        }
        waitForIdle()
        return bar
    }

    private fun ComposeUiTest.press(bar: JMenuBar, code: Int, modifiers: Int = primary): Boolean {
        val ran = runOnUiThread { bar.runShortcut(awt(code, modifiers)) }
        waitForIdle()
        return ran
    }

    @Test fun aShortcutRunsItsItemInSwingsMenusOnce() = runComposeUiTest {
        val bar = swingBar()
        assertTrue(press(bar, KeyEvent.VK_S))
        assertTrue(press(bar, KeyEvent.VK_E, primary or InputEvent.SHIFT_DOWN_MASK))
        assertTrue(press(bar, KeyEvent.VK_W))
        assertTrue(press(bar, KeyEvent.VK_W))
        assertTrue(press(bar, KeyEvent.VK_D))
        assertEquals(listOf("save", "text", "wrap true", "wrap false", "dark"), runs)
    }

    @Test fun aKeyThatIsNoShortcutIsLeft() = runComposeUiTest {
        val bar = swingBar()
        assertFalse(press(bar, KeyEvent.VK_X))
        assertFalse(press(bar, KeyEvent.VK_S, 0))
        assertFalse(press(bar, KeyEvent.VK_S, primary or InputEvent.SHIFT_DOWN_MASK))
        assertEquals(emptyList(), runs)
    }

    @Test fun whatIsDisabledDoesNotRun() = runComposeUiTest {
        val bar = swingBar()
        saveable = false
        viewEnabled = false
        waitForIdle()
        assertFalse(press(bar, KeyEvent.VK_S))
        assertFalse(press(bar, KeyEvent.VK_W), "in a menu that is disabled")
        assertEquals(emptyList(), runs)
    }

    @Test fun withoutMenusOfSwingTheDrawnOnesAreAsked() {
        val state = MenuBarState().apply { menus = menus() }
        fun key(key: Key, type: KeyEventType = KeyEventType.KeyDown) = androidx.compose.ui.input.key.KeyEvent(key, type, isMetaPressed = BtPlatform.isMac, isCtrlPressed = !BtPlatform.isMac)
        assertTrue(runOwnerShortcut(null, state, key(Key.S)))
        assertFalse(runOwnerShortcut(null, state, key(Key.S, KeyEventType.KeyUp)))
        assertFalse(runOwnerShortcut(null, state, key(Key.X)))
        assertFalse(runOwnerShortcut(null, null, key(Key.S)))
        assertEquals(listOf("save"), runs)
    }
}
