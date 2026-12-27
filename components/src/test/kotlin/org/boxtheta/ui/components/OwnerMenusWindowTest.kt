package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.Dialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Window
import java.awt.event.KeyEvent
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Shortcuts of a window's menus in the windows that it owns (real windows, `./gradlew :components:windowTest`; skipped
 * headless), once with the menus in the system's bar, where there is one, and once with drawn ones.
 */
class OwnerMenusWindowTest {
    private lateinit var h: WindowTestHarness
    private val runs = CopyOnWriteArrayList<String>()

    @BeforeTest fun setUp() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        h = WindowTestHarness()
    }

    @AfterTest fun tearDown() {
        if (::h.isInitialized) h.close()
    }

    private val menus = listOf(MenuBarMenu("File", items = listOf(MenuBarItem.Action("Save", { runs += "save" }, MenuShortcut(Key.S)))))

    private fun open(decoration: BtWindowDecoration, content: @Composable () -> Unit) {
        h.start { TestBtWindow(h, size = DpSize(520.dp, 340.dp), title = "Main", decoration = decoration, menuBar = menus) { content() } }
    }

    @Composable
    private fun Tool(modal: Boolean, uses: Boolean = false) {
        var shown by remember { mutableStateOf(false) }
        BtDialogWindow(
            {}, rememberDialogState(position = WindowPosition(640.dp, 120.dp), size = DpSize(300.dp, 160.dp)), "Tool", dark = false, visible = shown, modal = modal,
            onKeyEvent = { uses },
        ) {
            LaunchedEffect(Unit) {
                window.isAutoRequestFocus = false // the keyboard stays with whoever uses the machine
                shown = true
            }
            Box { }
        }
    }

    private fun saveIn(title: String): List<String> {
        fun find() = Window.getWindows().firstOrNull { it.isShowing && ((it as? Frame)?.title ?: (it as? Dialog)?.title) == title }
        assertTrue(h.eventually(5000) { find() != null }, "$title opened")
        h.settle(600)
        h.activate(h.onEdt { find()!! })
        assertNotNull(h.focusOwner(), "$title has the keyboard, or nothing would be the right answer for the wrong reason")
        runs.clear()
        h.key(KeyEvent.VK_S, WindowTestHarness.primaryMask, settleMs = 300)
        return runs.toList()
    }

    private fun floatingWindow(decoration: BtWindowDecoration) {
        val state = DockState(dockLayout {
            stack("editor")
            floating(DpOffset(640.dp, 120.dp), DpSize(300.dp, 160.dp)) { stack("list") }
        })
        open(decoration) {
            DockLayout(state, listOf(DockPanel("editor", "Editor") { Box(Modifier.fillMaxSize()) }, DockPanel("list", "List") { Column { Button("One", {}) } }), Modifier.fillMaxSize())
        }
        assertEquals(listOf("save"), saveIn("List"), "in the floating window")
        assertEquals(listOf("save"), saveIn("Main"), "in the window itself")
    }

    @Test fun inAFloatingDockWindow() = floatingWindow(BtWindowDecoration.Auto)

    @Test fun inAFloatingDockWindowOfOneWithDrawnMenus() = floatingWindow(BtWindowDecoration.Custom)

    @Test fun inADialogThatIsNotModal() {
        open(BtWindowDecoration.Auto) { Tool(modal = false) }
        assertEquals(listOf("save"), saveIn("Tool"))
    }

    @Test fun notWhenTheDialogUsesTheKeyItself() {
        open(BtWindowDecoration.Auto) { Tool(modal = false, uses = true) }
        assertEquals(emptyList(), saveIn("Tool"))
    }

    @Test fun notInAModalDialog() {
        open(BtWindowDecoration.Auto) { Tool(modal = true) }
        assertEquals(emptyList(), saveIn("Tool"))
    }
}
