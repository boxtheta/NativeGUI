package org.boxtheta.ui.terminal

import java.awt.EventQueue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The loopback shell, against bundle.js `loopbackTransport`. */
class LoopbackTransportTest {
    private fun connected(
        prompt: String? = null,
        banner: String? = null,
        commands: Map<String, (List<String>) -> String> = emptyMap(),
    ): Pair<TerminalTransport, RecordingHandlers> {
        val t = TerminalTransports.loopback(prompt, banner, commands)
        val h = RecordingHandlers()
        t.connect(h)
        eventually("open") { h.statusList().contains(TerminalStatus.Open) }
        return t to h
    }

    private fun RecordingHandlers.after(block: () -> Unit): String {
        val start = text.length
        block()
        return text.substring(start)
    }

    @Test fun connectReportsConnectingAtOnceThenOpenWithBannerAndPrompt() {
        val t = TerminalTransports.loopback(banner = "hello\nworld", prompt = "> ")
        val h = RecordingHandlers()
        var sync: List<TerminalStatus> = emptyList()
        EventQueue.invokeAndWait {
            t.connect(h)
            sync = h.statusList()
        }
        assertEquals(listOf(TerminalStatus.Connecting), sync, "open comes one event later")
        eventually("open") { h.statusList().size == 2 }
        assertEquals(listOf(TerminalStatus.Connecting, TerminalStatus.Open), h.statusList())
        assertEquals("hello\r\nworld\r\n> ", h.text.toString())
    }

    @Test fun defaultPromptIsDollar() {
        val (_, h) = connected()
        assertEquals("$ ", h.text.toString())
    }

    @Test fun echoesTypingAndRunsBuiltIns() {
        val (t, h) = connected()
        assertEquals("echo hi  there", h.after { t.send("echo hi  there") })
        assertEquals("\r\nhi there\r\n$ ", h.after { t.send("\r") })
        assertEquals("help\r\nCommands: clear, echo, help\r\n$ ", h.after { t.send("help\r") })
        assertEquals("nope\r\nnope: command not found\r\n$ ", h.after { t.send("nope\r") })
        assertEquals("\r\n$ ", h.after { t.send("   \r") }.removePrefix("   "))
    }

    @Test fun clearErasesWithoutANewline() {
        val (t, h) = connected()
        assertEquals("clear\r\n\u001b[2J\u001b[3J\u001b[H$ ", h.after { t.send("clear\r") })
    }

    @Test fun customCommandsGetTheirArgumentsAndJoinHelp() {
        val (t, h) = connected(commands = mapOf("timing" to { args -> "Fmax 452.3 MHz\n" + args.joinToString("|") }))
        assertEquals("timing a b\r\nFmax 452.3 MHz\r\na|b\r\n$ ", h.after { t.send("timing a b\r") })
        assertTrue(h.after { t.send("help\r") }.contains("Commands: clear, echo, help, timing"))
    }

    @Test fun lineEditing() {
        val (t, h) = connected()
        assertEquals("ab\b \b", h.after { t.send("ab\u007f") })
        assertEquals("\b \b", h.after { t.send("\b") })
        assertEquals("", h.after { t.send("\b") }, "nothing left to erase")
        assertEquals("x^C\r\n$ ", h.after { t.send("x\u0003") })
        assertEquals("", h.after { t.send("\u001b[A") }, "escape sequences (arrow keys) are ignored")
        h.after { t.send("\u0003") }
        assertEquals("echo é\r\né\r\n$ ", h.after { t.send("echo é\r") })
        h.after { t.send("echo 🚀") }
        assertEquals("\b \b\r\n$ ", h.after { t.send("\u007f\r") }, "Backspace removes a whole surrogate pair")
    }

    @Test fun closeReportsClosedAndConnectWorksAgain() {
        val (t, h) = connected(banner = "b")
        t.close()
        assertEquals(TerminalStatus.Closed, h.statusList().last())
        val before = h.text.length
        t.send("x")
        assertEquals(before, h.text.length, "nothing is echoed after close")

        val h2 = RecordingHandlers()
        t.connect(h2)
        eventually("reopen") { h2.statusList().contains(TerminalStatus.Open) }
        assertEquals("b\r\n$ ", h2.text.toString())
        assertEquals(listOf(TerminalStatus.Connecting, TerminalStatus.Open, TerminalStatus.Closed), h.statusList(), "the old handlers hear nothing more")
    }

    @Test fun aSecondConnectReplacesTheFirstHandlers() {
        val t = TerminalTransports.loopback()
        val first = RecordingHandlers()
        val second = RecordingHandlers()
        EventQueue.invokeAndWait {
            t.connect(first)
            t.connect(second)
        }
        eventually("open") { second.statusList().contains(TerminalStatus.Open) }
        EventQueue.invokeAndWait { }
        assertEquals(listOf(TerminalStatus.Connecting), first.statusList(), "the replaced connection never opens")
    }
}
