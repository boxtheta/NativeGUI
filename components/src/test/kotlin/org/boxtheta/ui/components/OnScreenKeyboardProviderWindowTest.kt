package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.WindowEvent
import java.util.concurrent.atomic.AtomicInteger
import javax.accessibility.AccessibleRole
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * [OnScreenKeyboardProvider] with real keyboard windows (`./gradlew :components:windowTest`; skipped headless):
 * the keyboard window does not block its owner, and a tap on a second field while one keyboard is open does what
 * [OnScreenKeyboardWhileOpen] says. Input is posted (WindowTestHarness, no java.awt.Robot). The keyboard window is
 * the library's own and is shown as the library shows it.
 */
class OnScreenKeyboardProviderWindowTest {
    private var harness: WindowTestHarness? = null
    private val ownerClicks = AtomicInteger()
    private var first by mutableStateOf("one")
    private var second by mutableStateOf("two")

    @AfterTest fun close() {
        harness?.close()
    }

    private fun open(whileOpen: OnScreenKeyboardWhileOpen): WindowTestHarness {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val h = WindowTestHarness().also { harness = it }
        h.start {
            TestBtWindow(h, size = DpSize(640.dp, 480.dp), title = "Keyboard owner") {
                OnScreenKeyboardProvider(whileOpen = whileOpen) {
                    Column(Modifier.padding(16.dp)) {
                        TextField("First", Modifier.width(320.dp), value = first, onChange = { first = it })
                        TextField("Second", Modifier.width(320.dp), value = second, onChange = { second = it })
                        Button("Owner button", { ownerClicks.incrementAndGet() })
                    }
                }
            }
        }
        return h
    }

    /** The editable field labelled [label] (its label text carries the same name: the text-role element). */
    private fun field(h: WindowTestHarness, label: String): WindowTestHarness.Found {
        var f: WindowTestHarness.Found? = null
        assertTrue(h.eventually(3000) {
            val all = h.findAll { it == label }.filter { it.window === h.window }
            f = all.firstOrNull { it.context.accessibleRole == AccessibleRole.TEXT } ?: all.maxByOrNull { it.screen.y }
            f != null
        }, "the field $label")
        return f!!
    }

    private fun keyboards(h: WindowTestHarness): List<ComposeDialog> = h.onEdt {
        Window.getWindows().filterIsInstance<ComposeDialog>().filter { it.isShowing }
    }

    private fun cancel(h: WindowTestHarness, d: ComposeDialog) {
        h.onEdt { Toolkit.getDefaultToolkit().systemEventQueue.postEvent(WindowEvent(d, WindowEvent.WINDOW_CLOSING)) }
        assertTrue(h.eventually { !d.isShowing }, "the keyboard closed")
    }

    @Test fun theOwnerTakesClicksWhileAKeyboardIsOpenAndIgnoreKeepsTheFirstField() {
        val h = open(OnScreenKeyboardWhileOpen.Ignore)
        h.click(field(h, "First"))
        val d = h.awaitDialog()
        assertEquals("First", h.onEdt { d.title })
        assertFalse(h.onEdt { d.isModal }, "not modal")
        // A click in the owner window is delivered while the keyboard is open.
        h.activate(h.window)
        h.click(h.await("Owner button"))
        assertTrue(h.eventually { ownerClicks.get() == 1 }, "the owner's button took the click")
        assertTrue(h.onEdt { d.isShowing }, "the keyboard stays open")
        // Ignore: a tap on the second field opens nothing; the keyboard stays with First.
        h.click(field(h, "Second"))
        h.settle(400)
        assertEquals(listOf("First"), keyboards(h).map { h.onEdt { it.title } }, "one keyboard, still for First")
        cancel(h, d)
        assertEquals("one", first)
    }

    @Test fun replaceMovesTheKeyboardToTheSecondField() {
        val h = open(OnScreenKeyboardWhileOpen.Replace)
        h.click(field(h, "First"))
        val d = h.awaitDialog()
        assertEquals("First", h.onEdt { d.title })
        h.activate(h.window)
        h.click(field(h, "Second"))
        assertTrue(h.eventually { keyboards(h).map { it.title } == listOf("Second") }, "the keyboard moved to Second: ${keyboards(h).map { h.onEdt { it.title } }}")
        // Typing on it now edits Second (its value starts selected: the first key replaces it); "Use text" writes it back.
        val k = keyboards(h).single()
        h.activate(k)
        h.click(h.await("x"))
        h.click(h.await(OnScreenKeyboardPanelSpec.USE_TEXT))
        assertTrue(h.eventually { second == "x" }, "Second got the typed text: $second")
        assertEquals("one", first, "First unchanged")
        assertTrue(h.eventually { keyboards(h).isEmpty() }, "the keyboard closed after Use text")
    }
}
