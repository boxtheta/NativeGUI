package org.boxtheta.ui.terminal

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import java.awt.EventQueue
import java.awt.event.KeyEvent
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TerminalTest {
    private fun jediTermThreads() = Thread.getAllStackTraces().keys.count { it.isAlive && it.name.startsWith("JediTerm") }

    private fun screenText(state: TerminalState): String {
        val c = state.controller!!
        c.settle()
        val buffer = c.widget.terminalTextBuffer
        buffer.lock()
        try {
            return buffer.getScreenLines()
        } finally {
            buffer.unlock()
        }
    }

    /** A key typed into the JediTerm screen, as AWT delivers it to the focused screen (headless: no focus owner). */
    private fun typeIntoScreen(state: TerminalState, ch: Char) {
        val panel = state.controller!!.widget.panel
        EventQueue.invokeAndWait {
            val now = System.currentTimeMillis()
            panel.processKeyEvent(KeyEvent(panel, KeyEvent.KEY_PRESSED, now, 0, KeyEvent.getExtendedKeyCodeForChar(ch.code), ch))
            panel.processKeyEvent(KeyEvent(panel, KeyEvent.KEY_TYPED, now, 0, KeyEvent.VK_UNDEFINED, ch))
        }
        state.controller!!.settle()
    }

    @Test fun statusTransitionsReachOnStatusChange() = runComposeUiTest {
        val seen = CopyOnWriteArrayList<Pair<TerminalStatus, String>>()
        val fake = FakeTransport()
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(fake, height = 120.dp, state = state, onStatusChange = { s, d -> seen += s to d })
        }
        waitForIdle()
        eventually("connecting") { seen.isNotEmpty() }
        assertEquals(TerminalStatus.Connecting, state.status)
        fake.open()
        eventually("open") { state.status == TerminalStatus.Open }
        fake.handlers!!.status(TerminalStatus.Error, "Connection failed: ws://x")
        eventually("error") { state.status == TerminalStatus.Error }
        assertEquals("Connection failed: ws://x", state.detail)
        waitForIdle()
        onNodeWithText("Connection failed: ws://x").assertExists()
        onNodeWithText("Reconnect").assertExists()

        state.connect()
        eventually("second connect") { fake.connects == 2 && state.status == TerminalStatus.Connecting }
        fake.open()
        eventually("open again") { state.status == TerminalStatus.Open }
        state.disconnect()
        eventually("closed") { state.status == TerminalStatus.Closed }
        assertEquals(1, fake.closes)
        assertEquals(
            listOf(TerminalStatus.Connecting, TerminalStatus.Open, TerminalStatus.Error, TerminalStatus.Connecting, TerminalStatus.Open, TerminalStatus.Closed),
            seen.map { it.first },
        )
        assertEquals("", state.detail, "a status without detail clears it")
    }

    @Test fun staleHandlersAreIgnored() = runComposeUiTest {
        val fake = FakeTransport()
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(fake, height = 120.dp, state = state)
        }
        waitForIdle()
        val first = fake.handlers!!
        state.connect()
        eventually("reconnect") { fake.connects == 2 }
        first.status(TerminalStatus.Error, "old")
        first.data("stale output")
        fake.open()
        eventually("open") { state.status == TerminalStatus.Open }
        assertTrue("stale" !in screenText(state))
        assertEquals("", state.detail)
    }

    @Test fun keystrokesGoToTheTransportOnlyWhenOpenAndNotReadOnly() = runComposeUiTest {
        val fake = FakeTransport()
        var readOnly by mutableStateOf(false)
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(fake, height = 120.dp, state = state, readOnly = readOnly)
        }
        waitForIdle()
        typeIntoScreen(state, 'a')
        assertEquals(emptyList(), fake.sent, "not open yet: nothing is sent")
        fake.open()
        eventually("open") { state.status == TerminalStatus.Open }
        typeIntoScreen(state, 'b')
        eventually("sent") { fake.sent.isNotEmpty() }
        assertEquals(listOf("b"), fake.sent)

        readOnly = true
        waitForIdle()
        typeIntoScreen(state, 'c')
        typeIntoScreen(state, '\t')
        Thread.sleep(100)
        assertEquals(listOf("b"), fake.sent, "read-only sends nothing")
    }

    @Test fun resizeIsForwardedOnOpen() = runComposeUiTest {
        val fake = FakeTransport()
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(fake, height = 240.dp, state = state)
        }
        waitForIdle()
        state.controller!!.settle()
        fake.open()
        eventually("resize on open") { fake.resizes.isNotEmpty() }
        val (cols, rows) = fake.resizes.last()
        assertEquals(11, rows, "240 − 16 px padding = 224 px of 20 px rows")
        assertTrue(cols in 100..125, "about 940 px of 8 px cells ($cols)")
    }

    @Test fun writeAndClearWorkOnTheScreen() = runComposeUiTest {
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(null, height = 120.dp, state = state)
        }
        waitForIdle()
        state.write("first line\r\n")
        state.write(byteArrayOf('x'.code.toByte(), 0xE2.toByte(), 0x82.toByte()))
        state.write(byteArrayOf(0xAC.toByte(), '\r'.code.toByte(), '\n'.code.toByte()))
        state.write("prompt $ ")
        val text = screenText(state)
        assertTrue("first line" in text && "x€" in text && "prompt $" in text, text)
        state.clear()
        val after = screenText(state)
        assertTrue("first line" !in after && "prompt $" in after, "clear keeps the cursor's line: $after")
    }

    @Test fun scrollbackKeepsTheConfiguredNumberOfLines() = runComposeUiTest {
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(null, height = 120.dp, scrollback = 50, state = state)
        }
        waitForIdle()
        state.write((1..200).joinToString("") { "line $it\r\n" })
        state.controller!!.settle()
        val history = state.controller!!.widget.terminalTextBuffer.historyLinesCount
        assertEquals(50, history)
    }

    @Test fun frameIsOneTabStopAndHeaderReadsTitleAndStatus() = runComposeUiTest {
        val fake = FakeTransport()
        setBtContent {
            Column {
                Box(Modifier.size(10.dp).testTag("before").focusable())
                Terminal(fake, Modifier.testTag("term"), title = "dma_core · sim", height = 120.dp)
                Box(Modifier.size(10.dp).testTag("after").focusable())
            }
        }
        waitForIdle()
        onNodeWithTag("term")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("dma_core · sim")))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Connecting"))
        onNodeWithText("dma_core · sim").assertExists()
        onNodeWithText("Connecting", substring = true, ignoreCase = true).assertExists()
        onNodeWithText("Enter").assertExists()
        onNodeWithText("Shift+Esc").assertExists()
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("term").assertIsFocused()
        onNodeWithTag("term").performKeyInput { pressKey(Key.Tab) }
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun connectButtonConnectsWhenAutoConnectIsOff() = runComposeUiTest {
        val fake = FakeTransport()
        lateinit var state: TerminalState
        setBtContent {
            state = rememberTerminalState()
            Terminal(fake, Modifier.testTag("term"), height = 120.dp, autoConnect = false, state = state)
        }
        waitForIdle()
        assertEquals(0, fake.connects)
        assertEquals(TerminalStatus.Idle, state.status)
        onNodeWithText("Not connected", substring = true, ignoreCase = true).assertExists()
        // The button is the frame's second Tab stop.
        onNodeWithTag("term").requestFocus()
        onNodeWithTag("term").performKeyInput { pressKey(Key.Tab) }
        onNode(hasText("Connect") and hasClickAction()).assertIsFocused().performClick()
        waitForIdle()
        eventually("connect") { fake.connects == 1 }
        fake.open()
        eventually("open") { state.status == TerminalStatus.Open }
        waitForIdle()
        onNode(hasText("Connect") and hasClickAction()).assertDoesNotExist()
    }

    @Test fun newTransportDisconnectsTheOldOne() = runComposeUiTest {
        val a = FakeTransport()
        val b = FakeTransport()
        var current by mutableStateOf(a)
        setBtContent { Terminal(current, height = 120.dp) }
        waitForIdle()
        current = b
        waitForIdle()
        assertEquals(1, a.closes)
        assertEquals(1, b.connects)
    }

    @Test fun themeSwitchReappliesTheColours() = runComposeUiTest {
        var dark by mutableStateOf(false)
        lateinit var state: TerminalState
        setContent {
            org.boxtheta.ui.testkit.BtSceneRoot(dark) {
                state = rememberTerminalState()
                Terminal(null, height = 120.dp, state = state)
            }
        }
        waitForIdle()
        val light = state.controller!!.settings.colors.background
        dark = true
        waitForIdle()
        val darkBg = state.controller!!.settings.colors.background
        assertTrue(light != darkBg, "background follows surface-sunken")
        val expected = org.boxtheta.ui.theme.BtColorTokens.dark.surfaceSunken
        assertEquals(
            listOf((expected.red * 255).toInt(), (expected.green * 255).toInt(), (expected.blue * 255).toInt()),
            listOf(darkBg.red, darkBg.green, darkBg.blue),
        )
    }

    @Test fun disposeClosesTheTransportAndStopsJediTermThreads() = runComposeUiTest {
        val before = jediTermThreads()
        val fake = FakeTransport()
        var shown by mutableStateOf(true)
        setBtContent { if (shown) Terminal(fake, height = 120.dp) }
        waitForIdle()
        fake.open()
        eventually("emulator thread") { jediTermThreads() > before }
        shown = false
        waitForIdle()
        assertEquals(1, fake.closes)
        eventually("threads gone") { jediTermThreads() <= before }
    }
}
