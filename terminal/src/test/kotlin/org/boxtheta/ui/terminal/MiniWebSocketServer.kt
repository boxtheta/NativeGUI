package org.boxtheta.ui.terminal

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * A minimal RFC 6455 server on 127.0.0.1 (ephemeral port) for the WebSocket transport tests: one connection
 * at a time, handshake with an optional subprotocol, unfragmented frames, client masking. The JDK's
 * `com.sun.net.httpserver` cannot hand over the socket after a 101 response, hence this.
 */
internal class MiniWebSocketServer : AutoCloseable {
    class Frame(val opcode: Int, val payload: ByteArray) {
        val text: String get() = String(payload, Charsets.UTF_8)
        val closeCode: Int get() = if (payload.size >= 2) ((payload[0].toInt() and 255) shl 8) or (payload[1].toInt() and 255) else -1
    }

    private val server = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
    val port: Int get() = server.localPort
    val url: String get() = "ws://127.0.0.1:$port/tty"

    /** Frames received from the client, in order (close frames included). */
    val received = LinkedBlockingQueue<Frame>()
    val connections = LinkedBlockingQueue<Connection>()
    @Volatile var lastOfferedProtocols: String? = null

    private val acceptor = Thread({
        while (!server.isClosed) {
            val s = try { server.accept() } catch (_: IOException) { break }
            val c = Connection(s)
            if (c.handshake()) {
                connections += c
                Thread(c::readLoop, "mini-ws-read").apply { isDaemon = true }.start()
            }
        }
    }, "mini-ws-accept").apply { isDaemon = true; start() }

    fun nextConnection(): Connection = connections.poll(5, TimeUnit.SECONDS) ?: error("no WebSocket connection")

    fun nextFrame(): Frame = received.poll(5, TimeUnit.SECONDS) ?: error("no frame received")

    override fun close() {
        server.close()
        acceptor.join(2000)
    }

    inner class Connection(private val socket: Socket) {
        private val input: InputStream = socket.getInputStream()
        private val output: OutputStream = socket.getOutputStream()

        fun handshake(): Boolean {
            val head = ByteArrayOutputStream()
            var tail = 0
            while (tail != 0x0d0a0d0a) {
                val b = input.read()
                if (b < 0) return false
                head.write(b)
                tail = (tail shl 8) or b
            }
            val lines = head.toString(Charsets.ISO_8859_1).split("\r\n")
            val headers = lines.drop(1).filter { ':' in it }.associate { it.substringBefore(':').trim().lowercase() to it.substringAfter(':').trim() }
            val key = headers["sec-websocket-key"] ?: return false
            lastOfferedProtocols = headers["sec-websocket-protocol"]
            val accept = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray(Charsets.ISO_8859_1)),
            )
            val protocol = lastOfferedProtocols?.split(',')?.first()?.trim()
            val response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                "Sec-WebSocket-Accept: $accept\r\n" + (if (protocol != null) "Sec-WebSocket-Protocol: $protocol\r\n" else "") + "\r\n"
            output.write(response.toByteArray(Charsets.ISO_8859_1))
            output.flush()
            return true
        }

        fun readLoop() {
            val data = DataInputStream(input)
            try {
                while (true) {
                    val b0 = data.readUnsignedByte()
                    val b1 = data.readUnsignedByte()
                    val opcode = b0 and 0x0f
                    var len = (b1 and 0x7f).toLong()
                    if (len == 126L) len = data.readUnsignedShort().toLong()
                    else if (len == 127L) len = data.readLong()
                    val mask = ByteArray(4).also { if (b1 and 0x80 != 0) data.readFully(it) }
                    val payload = ByteArray(len.toInt()).also { data.readFully(it) }
                    if (b1 and 0x80 != 0) for (i in payload.indices) payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                    received += Frame(opcode, payload)
                    when (opcode) {
                        OP_CLOSE -> {
                            runCatching { send(OP_CLOSE, payload) }
                            socket.close()
                            return
                        }
                        OP_PING -> send(OP_PONG, payload)
                    }
                }
            } catch (_: IOException) {
                // client went away
            }
        }

        @Synchronized
        fun send(opcode: Int, payload: ByteArray) {
            val out = ByteArrayOutputStream()
            out.write(0x80 or opcode)
            when {
                payload.size < 126 -> out.write(payload.size)
                payload.size < 65536 -> { out.write(126); out.write(payload.size shr 8); out.write(payload.size and 255) }
                else -> error("test frames are small")
            }
            out.write(payload)
            output.write(out.toByteArray())
            output.flush()
        }

        fun sendText(s: String) = send(OP_TEXT, s.toByteArray(Charsets.UTF_8))
        fun sendBinary(b: ByteArray) = send(OP_BINARY, b)

        /** Sends a close frame with [code] and [reason], then ends the connection. */
        fun close(code: Int, reason: String = "") {
            val r = reason.toByteArray(Charsets.UTF_8)
            send(OP_CLOSE, byteArrayOf((code shr 8).toByte(), code.toByte()) + r)
            Thread.sleep(50)
            socket.close()
        }

        /** Drops the TCP connection without a close frame. */
        fun drop() {
            socket.setSoLinger(true, 0)
            socket.close()
        }
    }

    companion object {
        const val OP_TEXT = 1
        const val OP_BINARY = 2
        const val OP_CLOSE = 8
        const val OP_PING = 9
        const val OP_PONG = 10
    }
}
