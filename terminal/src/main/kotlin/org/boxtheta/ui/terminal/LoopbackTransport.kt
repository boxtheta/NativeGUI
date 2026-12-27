package org.boxtheta.ui.terminal

import java.awt.EventQueue

/**
 * bundle.js `loopbackTransport`: a local line-echo shell with a few commands; no network. Safe to call from any
 * thread. As in the web version, `connect` reports `Connecting` at once and `Open`, the banner and the prompt
 * one event later (the web version's `setTimeout(0)`; here the next AWT event).
 */
internal class LoopbackTransport(
    prompt: String?,
    private val banner: String?,
    commands: Map<String, (List<String>) -> String>,
) : TerminalTransport {
    private val prompt = if (prompt.isNullOrEmpty()) DEFAULT_PROMPT else prompt
    private val lock = Any()
    private var on: TerminalHandlers? = null
    private val line = StringBuilder()

    private val commands: Map<String, (List<String>) -> String> = LinkedHashMap<String, (List<String>) -> String>().apply {
        put("help") { _ -> Texts.terminal.commands(names = this.keys.sorted().joinToString(", ")) }
        put("echo") { args -> args.joinToString(" ") }
        put("clear") { _ -> CLEAR }
        putAll(commands)
    }

    override fun connect(handlers: TerminalHandlers) {
        synchronized(lock) {
            on = handlers
            line.setLength(0)
        }
        handlers.status(TerminalStatus.Connecting)
        EventQueue.invokeLater {
            synchronized(lock) {
                if (on !== handlers) return@invokeLater
                handlers.status(TerminalStatus.Open)
                handlers.data((if (!banner.isNullOrEmpty()) crlf(banner) + "\r\n" else "") + prompt)
            }
        }
    }

    override fun send(data: String) {
        synchronized(lock) {
            val h = on ?: return
            if (data.isNotEmpty() && data[0] == ESC) return // arrow keys and other escape sequences
            var i = 0
            while (i < data.length) {
                val ch = data[i]
                when {
                    ch == '\r' -> {
                        val out = run(line.toString())
                        line.setLength(0)
                        // No newline after `clear`: the screen was just erased.
                        h.data("\r\n" + (if (out.isNotEmpty()) crlf(out) + (if (out.startsWith(ERASE)) "" else "\r\n") else "") + prompt)
                    }
                    ch == DEL || ch == '\b' -> if (line.isNotEmpty()) {
                        // One character, not half of a surrogate pair.
                        val cut = if (line.length >= 2 && Character.isLowSurrogate(line[line.length - 1]) && Character.isHighSurrogate(line[line.length - 2])) 2 else 1
                        line.setLength(line.length - cut)
                        h.data("\b \b")
                    }
                    ch == ETX -> {
                        line.setLength(0)
                        h.data("^C\r\n$prompt")
                    }
                    ch >= ' ' -> {
                        line.append(ch)
                        h.data(ch.toString())
                    }
                }
                i++
            }
        }
    }

    override fun close() {
        val h = synchronized(lock) { on.also { on = null } }
        h?.status(TerminalStatus.Closed)
    }

    private fun run(input: String): String {
        val parts = input.trim().split(WHITESPACE).filter { it.isNotEmpty() }
        val name = parts.firstOrNull() ?: return ""
        val command = commands[name] ?: return Texts.terminal.commandNotFound(name = name)
        return command(parts.drop(1))
    }

    private companion object {
        const val DEFAULT_PROMPT = "$ "
        const val ESC = '\u001b'
        const val DEL = '\u007f'
        const val ETX = '\u0003'
        const val ERASE = "\u001b[2J"
        const val CLEAR = "\u001b[2J\u001b[3J\u001b[H"
        val WHITESPACE = Regex("\\s+")
        fun crlf(s: String) = s.replace(Regex("\r?\n"), "\r\n")
    }
}
