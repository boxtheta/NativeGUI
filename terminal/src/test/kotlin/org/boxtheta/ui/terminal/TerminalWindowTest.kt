package org.boxtheta.ui.terminal

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtSceneRoot
import org.junit.Assume.assumeFalse
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The Terminal's focus keys in a real window (run by `:terminal:windowTest`): the frame is one Tab stop; Enter
 * or a click moves AWT focus into JediTerm, which then takes every key including Tab; Shift+Esc comes back to
 * the frame and sends nothing; the next Tab moves on. See [WindowHarness] for how input is delivered.
 */
class TerminalWindowTest {
    @Test
    fun focusKeysWithTheRealTerminal() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val focus = AtomicReference("none")
        val before = FocusRequester()
        val fake = FakeTransport()
        lateinit var state: TerminalState
        val h = WindowHarness("terminal focus", 900, 520) {
            BtSceneRoot(dark = false) {
                state = rememberTerminalState()
                Column(Modifier.padding(16.dp)) {
                    Box(Modifier.size(120.dp, 24.dp).focusRequester(before).onFocusChanged { if (it.isFocused) focus.set("before") }.focusable())
                    Box(Modifier.onFocusChanged { if (it.isFocused) focus.set("frame") else if (focus.get() == "frame") focus.set("left-frame") }) {
                        Terminal(fake, title = "focus test", height = 300.dp, state = remember { state })
                    }
                    Box(Modifier.size(120.dp, 24.dp).onFocusChanged { if (it.isFocused) focus.set("after") }.focusable())
                }
            }
        }
        try {
            h.settle(300)
            fake.open()
            h.settle(300)
            assertEquals(TerminalStatus.Open, state.status)
            val panel = state.controller!!.widget.panel
            assertTrue(h.onEdt { panel.isShowing }, "the JediTerm screen is in the window (SwingPanel)")

            h.grantCompose()
            h.onEdt { before.requestFocus() }
            h.settle(300)
            assertEquals("before", focus.get())
            h.key(KeyEvent.VK_TAB)
            assertEquals("frame", focus.get(), "Tab lands on the frame")
            h.key(KeyEvent.VK_TAB)
            assertEquals("after", focus.get(), "the next Tab moves past the terminal (no Connect button while open)")
            h.key(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK)
            assertEquals("frame", focus.get(), "Shift+Tab comes back to the frame")

            h.grantSwing()
            h.key(KeyEvent.VK_ENTER, char = '\n')
            assertSame(panel, h.focusOwner(), "Enter moves focus into the JediTerm screen")
            assertTrue(state.controller!!.screenFocused.value, "the inset focus ring shows")
            fake.sent.clear()
            h.key(KeyEvent.VK_TAB, char = '\t')
            assertSame(panel, h.focusOwner(), "Tab stays in the screen")
            h.key(KeyEvent.VK_L, char = 'l')
            eventually("keys sent") { fake.sent.joinToString("") == "\tl" }

            h.grantCompose()
            h.key(KeyEvent.VK_ESCAPE, InputEvent.SHIFT_DOWN_MASK, char = '\u001b')
            assertEquals("frame", focus.get(), "Shift+Esc returns focus to the frame")
            assertTrue(h.focusOwner() !== panel)
            assertEquals("\tl", fake.sent.joinToString(""), "Shift+Esc sent nothing")
            h.settle(100)
            assertTrue(!state.controller!!.screenFocused.value, "the inset ring is gone")
            h.key(KeyEvent.VK_TAB)
            assertEquals("after", focus.get(), "the next Tab moves on")

            h.grantSwing()
            h.click(panel, 30, 30)
            assertSame(panel, h.focusOwner(), "a click on the screen focuses it")
            h.grantCompose()
            h.key(KeyEvent.VK_ESCAPE, InputEvent.SHIFT_DOWN_MASK, char = '\u001b')
            h.grantSwing()
            EventQueue.invokeAndWait { state.focus() }
            h.settle(200)
            assertSame(panel, h.focusOwner(), "state.focus() focuses the screen")
            h.log.appendLine("terminal focus: all steps passed")
        } finally {
            h.close()
        }
        assertEquals(1, fake.closes, "closing the window disposed the terminal and closed the transport")
    }

    /**
     * `state.focus()` as an application calls it when the terminal appears: at first composition the screen is
     * not in the window yet (SwingPanel adds it later), so AWT alone would drop the request.
     */
    @Test
    fun focusFromCodeBeforeTheScreenIsShown() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val fake = FakeTransport()
        val showingAtCall = AtomicReference<Boolean?>(null)
        lateinit var state: TerminalState
        val h = WindowHarness("terminal early focus", 700, 420) {
            BtSceneRoot(dark = false) {
                state = rememberTerminalState()
                Column(Modifier.padding(16.dp)) {
                    Terminal(fake, title = "early focus", height = 240.dp, state = remember { state })
                    LaunchedEffect(Unit) {
                        showingAtCall.set(state.controller!!.widget.panel.isShowing)
                        state.focus()
                    }
                }
            }
        }
        try {
            h.settle(300)
            val panel = state.controller!!.widget.panel
            assertEquals(false, showingAtCall.get(), "focus() came before the screen was showing")
            assertSame(panel, h.focusOwner(), "the screen took focus once it was showing")
            assertTrue(state.controller!!.screenFocused.value, "the inset focus ring shows")
            h.log.appendLine("terminal early focus: passed")
        } finally {
            h.close()
        }
    }
}
