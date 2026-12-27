package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberDialogState
import androidx.compose.ui.window.rememberWindowState
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [ApplicationMenuBar] beside real windows on macOS (run by `./gradlew :components:windowTest`; skipped headless and
 * elsewhere): in which windows its shortcuts run, once each. The keys are posted to AWT ([WindowTestHarness]) and do
 * not pass through the system's menu bar, so what that shows is not checked here.
 */
class ApplicationMenuBarWindowTest {
    private lateinit var h: WindowTestHarness
    private val runs = CopyOnWriteArrayList<String>()

    @BeforeTest fun setUp() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        assumeTrue("macOS only", WindowTestHarness.isMac)
        h = WindowTestHarness()
    }

    @AfterTest fun tearDown() {
        if (::h.isInitialized) h.close()
    }

    private fun menus(owner: String) =
        listOf(MenuBarMenu("File", items = listOf(MenuBarItem.Action("Save", { runs += owner }, MenuShortcut(Key.S)))))

    /** The main window with menus of its own, the application's menus, and [others]. */
    private fun open(others: @Composable () -> Unit) {
        h.start {
            ApplicationMenuBar(menus("application"))
            TestBtWindow(h, size = DpSize(520.dp, 340.dp), title = "Main", menuBar = menus("main")) { Box { } }
            others()
        }
    }

    /** A window without menus, and [inside] it what it owns. */
    @Composable
    private fun Settings(inside: @Composable () -> Unit = {}) {
        var shown by remember { mutableStateOf(false) }
        BtWindow(
            {}, rememberWindowState(position = WindowPosition(640.dp, 80.dp), size = DpSize(480.dp, 320.dp)), "Settings",
            dark = false, visible = shown,
        ) {
            LaunchedEffect(Unit) {
                window.isAutoRequestFocus = false // the keyboard stays with whoever uses the machine
                shown = true
            }
            inside()
        }
    }

    @Composable
    private fun Question(modal: Boolean) {
        var shown by remember { mutableStateOf(false) }
        BtDialogWindow(
            {}, rememberDialogState(position = WindowPosition(700.dp, 160.dp), size = DpSize(300.dp, 160.dp)), "Question",
            dark = false, visible = shown, modal = modal,
        ) {
            LaunchedEffect(Unit) {
                window.isAutoRequestFocus = false
                shown = true
            }
            Box { }
        }
    }

    private fun named(title: String): Window {
        fun find() = Window.getWindows().firstOrNull { it.isShowing && ((it as? Frame)?.title ?: (it as? Dialog)?.title) == title }
        assertTrue(h.eventually(5000) { find() != null }, "$title opened")
        return h.onEdt { find()!! }
    }

    /**
     * Brings the window called [title] to the front, once it has drawn. Whether something in it then has the focus is not
     * the same in every run; without that the key goes to the window itself, which is as good here. A key that went to
     * another window would run the menus of that.
     */
    private fun toFront(title: String) {
        val window = named(title)
        h.settle(600)
        h.activate(window)
    }

    private fun saveIn(title: String) {
        toFront(title)
        h.key(KeyEvent.VK_S, WindowTestHarness.primaryMask, settleMs = 300)
    }

    @Test fun aShortcutRunsOnceFromTheMenusOfItsWindow() {
        open { Settings() }
        assertNotNull(h.onEdt { (named("Main") as Frame).menuBar }, "the main window has its own menu bar")
        assertNull(h.onEdt { (named("Settings") as Frame).menuBar })
        saveIn("Settings")
        assertEquals(listOf("application"), runs.toList())
        saveIn("Main")
        assertEquals(listOf("application", "main"), runs.toList())
    }

    @Test fun aDialogOfAWindowWithoutMenusHasTheApplicationsToo() {
        open { Settings { Question(modal = false) } }
        toFront("Settings") // from which one comes to its dialog
        saveIn("Question")
        assertEquals(listOf("application"), runs.toList())
    }

    @Test fun aModalDialogTakesNoShortcutOfTheApplication() {
        var asking by mutableStateOf(true)
        open { Settings { if (asking) Question(modal = true) } }
        saveIn("Question")
        assertEquals(emptyList(), runs.toList())
        val question = named("Question")
        h.onEdt { asking = false }
        assertTrue(h.eventually(5000) { !question.isShowing }, "the question is answered")
        saveIn("Settings")
        assertEquals(listOf("application"), runs.toList(), "the window that asked has the shortcuts again")
    }
}
