package org.boxtheta.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.jediterm.core.util.TermSize
import com.jediterm.terminal.TtyConnector
import com.jediterm.terminal.model.StyleState
import com.jediterm.terminal.model.TerminalTextBuffer
import com.jediterm.terminal.ui.JediTermWidget
import com.jediterm.terminal.ui.TerminalPanel
import com.jediterm.terminal.ui.settings.DefaultSettingsProvider
import com.jediterm.terminal.ui.settings.SettingsProvider
import org.junit.Assume.assumeFalse
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Container
import java.awt.EventQueue
import java.awt.FocusTraversalPolicy
import java.awt.GraphicsEnvironment
import java.awt.KeyboardFocusManager
import java.awt.Toolkit
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.swing.JPanel
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Step-2 prototype, kept as a test: a bare JediTerm widget in a SwingPanel inside a focusable Compose frame,
 * with nothing of the Terminal component. Proves the focus mechanism the component uses.
 */
class FocusPrototypeWindowTest {
    private class EchoConnector : TtyConnector {
        val written = LinkedBlockingQueue<String>()
        private val input = LinkedBlockingQueue<String>()
        @Volatile private var closed = false
        override fun read(buf: CharArray, offset: Int, length: Int): Int {
            while (true) {
                if (closed) return -1
                val s = input.poll(50, TimeUnit.MILLISECONDS) ?: continue
                s.toCharArray().copyInto(buf, offset, 0, minOf(length, s.length))
                return minOf(length, s.length)
            }
        }
        override fun write(bytes: ByteArray) { written += String(bytes, Charsets.UTF_8) }
        override fun write(string: String) { written += string }
        override fun isConnected() = !closed
        override fun resize(termSize: TermSize) = Unit
        override fun waitFor(): Int = 0
        override fun ready() = input.isNotEmpty()
        override fun getName() = "proto"
        override fun close() { closed = true }
    }

    /** Leaves on Shift+Esc; everything else goes to JediTerm. */
    private class ProtoPanel(s: SettingsProvider, b: TerminalTextBuffer, st: StyleState, val onLeave: () -> Unit) : TerminalPanel(s, b, st) {
        private var swallowTyped = false
        override fun processKeyEvent(e: KeyEvent) {
            if (e.id == KeyEvent.KEY_PRESSED && e.keyCode == KeyEvent.VK_ESCAPE && e.isShiftDown) {
                e.consume(); swallowTyped = true; onLeave(); return
            }
            if (e.id == KeyEvent.KEY_TYPED && swallowTyped && e.keyChar == '\u001b') { e.consume(); swallowTyped = false; return }
            swallowTyped = false
            super.processKeyEvent(e)
        }
    }

    @Test
    fun focusKeysInARealWindow() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val composeFocus = java.util.concurrent.atomic.AtomicReference("none")
        val before = FocusRequester()
        val frameReq = FocusRequester()
        val connector = EchoConnector()
        lateinit var panel: ProtoPanel
        lateinit var widget: JediTermWidget
        lateinit var container: JPanel
        EventQueue.invokeAndWait {
            widget = object : JediTermWidget(80, 24, DefaultSettingsProvider()) {
                override fun createTerminalPanel(s: SettingsProvider, st: StyleState, b: TerminalTextBuffer): TerminalPanel =
                    ProtoPanel(s, b, st) { frameReq.requestFocus() }.also { panel = it }
            }
            widget.setTtyConnector(connector)
            widget.start()
            container = JPanel(BorderLayout()).apply {
                add(widget, BorderLayout.CENTER)
                isFocusable = false
                isFocusCycleRoot = true
                focusTraversalPolicy = NoTraversal
            }
        }
        lateinit var h: WindowHarness
        h = WindowHarness("focus prototype", 700, 500) {
            Column {
                Box(Modifier.size(200.dp, 40.dp).background(Color.Gray).focusRequester(before)
                    .onFocusChanged { if (it.isFocused) composeFocus.set("before") }.focusable())
                Box(
                    Modifier.size(600.dp, 300.dp).background(Color.DarkGray).focusRequester(frameReq)
                        .onFocusChanged { if (it.isFocused) composeFocus.set("frame") }
                        .onKeyEvent {
                            if (it.type == KeyEventType.KeyDown && it.key == Key.Enter && composeFocus.get() == "frame") {
                                val before = h.describe(panel)
                                val granted = panel.requestFocusInWindow()
                                h.trace("Enter: panel.requestFocusInWindow() = $granted; at request: $before"); true
                            } else false
                        }
                        .focusable(),
                ) {
                    SwingPanel(factory = { container }, modifier = Modifier.fillMaxSize().padding(12.dp))
                }
                Box(Modifier.size(200.dp, 40.dp).background(Color.Gray)
                    .onFocusChanged { if (it.isFocused) composeFocus.set("after") }.focusable())
            }
        }
        try {
            h.grantCompose()
            h.onEdt { before.requestFocus() }
            h.settle(300)
            assertEquals("before", composeFocus.get(), "Compose focus at start")

            // Keys are posted AWT events (WindowHarness.robotKey explains why Robot is not used).
            val robot = h.robotKey(KeyEvent.VK_TAB) { composeFocus.get() == "frame" }
            h.log.appendLine("robot: not used (see WindowHarness.robotKey); keys are posted AWT events")
            if (!robot) h.key(KeyEvent.VK_TAB)
            assertEquals("frame", composeFocus.get(), "Tab from 'before' lands on the frame")
            h.key(KeyEvent.VK_TAB)
            assertEquals("after", composeFocus.get(), "next Tab skips the terminal (frame is one Tab stop)")
            h.key(KeyEvent.VK_TAB, InputEvent.SHIFT_DOWN_MASK)
            assertEquals("frame", composeFocus.get(), "Shift+Tab comes back to the frame, not into the terminal")

            h.grantSwing()
            h.key(KeyEvent.VK_ENTER, char = '\n')
            assertSame(panel, h.focusOwner(), "Enter moves AWT focus into the JediTerm panel")
            connector.written.clear()
            h.key(KeyEvent.VK_TAB, char = '\t')
            assertSame(panel, h.focusOwner(), "Tab stays in the terminal")
            val sent = generateSequence { connector.written.poll(500, TimeUnit.MILLISECONDS) }.take(1).joinToString("")
            assertEquals("\t", sent, "the terminal receives Tab as data")

            h.grantCompose()
            h.key(KeyEvent.VK_ESCAPE, InputEvent.SHIFT_DOWN_MASK, char = '\u001b')
            assertEquals("frame", composeFocus.get(), "Shift+Esc hands focus back to the frame")
            assertTrue(h.focusOwner() !== panel, "AWT focus left the terminal")
            assertTrue(connector.written.isEmpty(), "Shift+Esc sends nothing to the terminal: ${connector.written}")
            h.key(KeyEvent.VK_TAB)
            assertEquals("after", composeFocus.get(), "the next Tab moves on")

            h.grantSwing()
            h.click(panel, 20, 20)
            assertSame(panel, h.focusOwner(), "a click on the screen focuses the terminal")
            h.log.appendLine("focus prototype: all steps passed")
        } finally {
            EventQueue.invokeAndWait { widget.close() }
            h.close()
        }
    }

    private object NoTraversal : FocusTraversalPolicy() {
        override fun getComponentAfter(aContainer: Container?, aComponent: Component?): Component? = null
        override fun getComponentBefore(aContainer: Container?, aComponent: Component?): Component? = null
        override fun getFirstComponent(aContainer: Container?): Component? = null
        override fun getLastComponent(aContainer: Container?): Component? = null
        override fun getDefaultComponent(aContainer: Container?): Component? = null
    }
}
