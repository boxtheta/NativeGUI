package org.boxtheta.ui.terminal

import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletionStage
import java.util.concurrent.TimeUnit

/**
 * bundle.js `webSocketTransport` on the JDK's `java.net.http.WebSocket`: a raw stream, every frame is terminal
 * data both ways. Each [connect] opens a new socket (and its own HttpClient, shut down when the socket ends);
 * events from an older socket are ignored.
 *
 * Status mapping, as a browser reports it to the web version: `Connecting` on connect; `Open` on the
 * handshake; a failed handshake is `Error` "Connection failed: <url>"; a close frame is `Closed` with no detail
 * for code 1000, else "Closed with code <n>[: reason]"; a connection lost without a close frame is `Closed`
 * "Closed with code 1006" (the code a browser reports then).
 */
internal class WebSocketTransport(
    private val url: String,
    private val protocols: List<String>,
    private val binary: Boolean,
    private val encodeResize: ((Int, Int) -> WebSocketFrame)?,
) : TerminalTransport {
    private val lock = Any()
    private var current: Connection? = null

    override fun connect(handlers: TerminalHandlers) {
        val old: Connection?
        val conn = Connection(handlers)
        synchronized(lock) {
            old = current
            current = conn
        }
        old?.shutdown()
        handlers.status(TerminalStatus.Connecting)
        conn.open()
    }

    override fun send(data: String) {
        val c = synchronized(lock) { current } ?: return
        if (binary) c.send(WebSocketFrame.Binary(data.toByteArray(Charsets.UTF_8))) else c.send(WebSocketFrame.Text(data))
    }

    override fun resize(cols: Int, rows: Int) {
        val encode = encodeResize ?: return
        val c = synchronized(lock) { current } ?: return
        c.send(encode(cols, rows))
    }

    override fun close() {
        val c = synchronized(lock) { current.also { current = null } }
        c?.shutdown()
    }

    private inner class Connection(private val on: TerminalHandlers) : WebSocket.Listener {
        private val client: HttpClient = HttpClient.newHttpClient()
        @Volatile private var socket: WebSocket? = null
        @Volatile private var ended = false
        /** The JDK allows one outstanding send at a time: sends are chained. */
        private var sending: CompletableFuture<*> = CompletableFuture.completedFuture(null)

        private fun live() = synchronized(lock) { current === this }

        fun open() {
            val builder = client.newWebSocketBuilder()
            if (protocols.isNotEmpty()) builder.subprotocols(protocols[0], *protocols.drop(1).toTypedArray())
            val uri = runCatching { URI(url) }.getOrNull()
            if (uri == null) {
                fail()
                return
            }
            builder.buildAsync(uri, this).whenComplete { ws, error ->
                if (error != null || ws == null) {
                    fail()
                } else if (!live() || ended) {
                    ws.abort() // closed or replaced while connecting
                }
            }
        }

        private fun fail() {
            ended = true
            client.shutdownNow()
            if (live()) {
                synchronized(lock) { if (current === this) current = null }
                on.status(TerminalStatus.Error, Texts.terminal.connectionFailed(url = url))
            }
        }

        /** Sends [frame] if the socket is open (the web version's `readyState === 1` check). */
        fun send(frame: WebSocketFrame) {
            val ws = socket ?: return
            if (ended) return
            synchronized(this) {
                sending = sending.handle { _, _ -> null }.thenCompose {
                    when (frame) {
                        is WebSocketFrame.Text -> ws.sendText(frame.text, true)
                        is WebSocketFrame.Binary -> ws.sendBinary(ByteBuffer.wrap(frame.bytes), true)
                    }
                }
            }
        }

        /** Closes with 1000 (or drops a socket still connecting) and releases the client; reports nothing. */
        fun shutdown() {
            if (ended) return
            ended = true
            val ws = socket
            if (ws == null) {
                client.shutdownNow()
                return
            }
            ws.sendClose(WebSocket.NORMAL_CLOSURE, "")
                .orTimeout(CLOSE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                .whenComplete { _, _ ->
                    ws.abort()
                    client.shutdownNow()
                }
        }

        private fun ended(webSocket: WebSocket, status: TerminalStatus, detail: String) {
            if (ended) return
            ended = true
            webSocket.abort()
            client.shutdownNow()
            if (live()) {
                synchronized(lock) { if (current === this) current = null }
                on.status(status, detail)
            }
        }

        override fun onOpen(webSocket: WebSocket) {
            socket = webSocket
            webSocket.request(1)
            if (live() && !ended) on.status(TerminalStatus.Open)
        }

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            if (live() && !ended) on.data(data.toString())
            webSocket.request(1)
            return null
        }

        override fun onBinary(webSocket: WebSocket, data: ByteBuffer, last: Boolean): CompletionStage<*>? {
            val bytes = ByteArray(data.remaining())
            data.get(bytes)
            if (live() && !ended) on.data(bytes)
            webSocket.request(1)
            return null
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            ended(
                webSocket,
                TerminalStatus.Closed,
                when {
                    statusCode == WebSocket.NORMAL_CLOSURE -> ""
                    reason.isEmpty() -> Texts.terminal.closedWithCode(code = statusCode)
                    else -> Texts.terminal.closedWithReason(code = statusCode, reason = reason)
                },
            )
            return null
        }

        override fun onError(webSocket: WebSocket, error: Throwable) {
            ended(webSocket, TerminalStatus.Closed, Texts.terminal.closedWithCode(code = ABNORMAL_CLOSURE))
        }
    }

    private companion object {
        const val ABNORMAL_CLOSURE = 1006
        const val CLOSE_TIMEOUT_MS = 2000L
    }
}
