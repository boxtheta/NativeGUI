package org.boxtheta.ui.terminal

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import kotlin.test.fail

/** Handlers that record what a transport reports, from any thread. */
internal class RecordingHandlers : TerminalHandlers {
    val statuses = CopyOnWriteArrayList<Pair<TerminalStatus, String>>()
    val text = StringBuffer()
    val bytes = CopyOnWriteArrayList<ByteArray>()
    private val decoder = Utf8StreamDecoder()

    override fun data(chunk: String) {
        text.append(chunk)
    }

    override fun data(chunk: ByteArray) {
        bytes += chunk
        text.append(decoder.decode(chunk))
    }

    override fun status(status: TerminalStatus, detail: String) {
        statuses += status to detail
    }

    fun statusList(): List<TerminalStatus> = statuses.map { it.first }
}

/** Polls [condition] until it holds or [timeoutMs] passed; fails with [message] then. */
internal fun eventually(message: String, timeoutMs: Long = 5000, condition: () -> Boolean) {
    val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
    while (!condition()) {
        if (System.nanoTime() > deadline) fail("timed out: $message")
        Thread.sleep(5)
    }
}

/** A transport that records what the terminal sends and lets the test report statuses and output. */
internal class FakeTransport : TerminalTransport {
    @Volatile var handlers: TerminalHandlers? = null
    val sent = CopyOnWriteArrayList<String>()
    val resizes = CopyOnWriteArrayList<Pair<Int, Int>>()
    @Volatile var connects = 0
    @Volatile var closes = 0

    override fun connect(handlers: TerminalHandlers) {
        this.handlers = handlers
        connects++
        handlers.status(TerminalStatus.Connecting)
    }

    override fun send(data: String) {
        sent += data
    }

    override fun resize(cols: Int, rows: Int) {
        resizes += cols to rows
    }

    override fun close() {
        closes++
    }

    fun open() = handlers!!.status(TerminalStatus.Open)
}
