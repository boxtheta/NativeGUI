package org.boxtheta.ui.terminal

import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The WebSocket transport against a local RFC 6455 server on 127.0.0.1. */
class WebSocketTransportTest {
    private val server = MiniWebSocketServer()

    @AfterTest fun stop() = server.close()

    private fun open(
        transport: TerminalTransport = TerminalTransports.webSocket(server.url),
    ): Triple<TerminalTransport, RecordingHandlers, MiniWebSocketServer.Connection> {
        val h = RecordingHandlers()
        transport.connect(h)
        val c = server.nextConnection()
        eventually("open") { h.statusList().contains(TerminalStatus.Open) }
        return Triple(transport, h, c)
    }

    @Test fun opensAndReceivesTextAndBinaryFrames() {
        val (t, h, c) = open()
        assertEquals(listOf(TerminalStatus.Connecting, TerminalStatus.Open), h.statusList())
        c.sendText("hello ")
        c.sendBinary("wörld".toByteArray())
        eventually("data") { h.text.toString() == "hello wörld" }
        t.close()
    }

    @Test fun utf8SplitAcrossTwoBinaryFramesDecodesToOneCharacter() {
        val (t, h, c) = open()
        val euro = "€".toByteArray() // E2 82 AC
        c.sendBinary(byteArrayOf('a'.code.toByte(), euro[0], euro[1]))
        eventually("first frame") { h.bytes.size == 1 && h.text.isNotEmpty() }
        assertEquals("a", h.text.toString(), "the incomplete sequence waits for the next frame")
        c.sendBinary(byteArrayOf(euro[2], 'b'.code.toByte()))
        // The recording handler adds to `bytes` before it appends the decoded text, so wait for the text itself.
        eventually("second frame") { h.bytes.size == 2 && h.text.length == 3 }
        assertEquals("a€b", h.text.toString())
        assertTrue(h.text.indexOf("�") < 0, "no replacement character")
        t.close()
    }

    @Test fun sendsKeystrokesAsTextOrBinaryFrames() {
        val (t, _, _) = open()
        t.send("ls -l\r")
        val f = server.nextFrame()
        assertEquals(MiniWebSocketServer.OP_TEXT, f.opcode)
        assertEquals("ls -l\r", f.text)
        t.close()

        val (b, _, _) = open(TerminalTransports.webSocket(server.url, binary = true))
        server.received.clear()
        b.send("é")
        val g = server.nextFrame()
        assertEquals(MiniWebSocketServer.OP_BINARY, g.opcode)
        assertContentEquals("é".toByteArray(), g.payload)
        b.close()
    }

    @Test fun resizeIsSentOnlyWithAnEncoder() {
        val (plain, _, _) = open()
        plain.resize(80, 24)
        plain.send("x")
        assertEquals("x", server.nextFrame().text, "no frame for a resize without encodeResize")
        plain.close()
        server.received.clear()

        val t = TerminalTransports.webSocket(server.url, encodeResize = { c, r -> WebSocketFrame.Text("""{"cols":$c,"rows":$r}""") })
        val (enc, _, _) = open(t)
        enc.resize(120, 30)
        assertEquals("""{"cols":120,"rows":30}""", server.nextFrame().text)
        enc.close()
    }

    @Test fun offersTheSubprotocols() {
        val (t, _, _) = open(TerminalTransports.webSocket(server.url, protocols = listOf("tty", "binary")))
        assertEquals(listOf("tty", "binary"), server.lastOfferedProtocols?.split(',')?.map { it.trim() })
        t.close()
    }

    @Test fun closeSendsNormalClosureAndReportsNothing() {
        val (t, h, _) = open()
        server.received.clear()
        t.close()
        val f = server.nextFrame()
        assertEquals(MiniWebSocketServer.OP_CLOSE, f.opcode)
        assertEquals(1000, f.closeCode)
        Thread.sleep(200)
        assertEquals(listOf(TerminalStatus.Connecting, TerminalStatus.Open), h.statusList(), "the terminal reports its own Closed")
    }

    @Test fun serverCloseMapsToClosedWithDetail() {
        val (_, h, c) = open()
        c.close(4001, "session ended")
        eventually("closed") { h.statusList().size == 3 }
        assertEquals(TerminalStatus.Closed to "Closed with code 4001: session ended", h.statuses.last())

        val (_, h2, c2) = open()
        c2.close(1000)
        eventually("closed") { h2.statusList().size == 3 }
        assertEquals(TerminalStatus.Closed to "", h2.statuses.last(), "a normal close has no detail")
    }

    @Test fun droppedConnectionIsAbnormalClosure() {
        val (_, h, c) = open()
        c.drop()
        eventually("closed") { h.statusList().size == 3 }
        assertEquals(TerminalStatus.Closed to "Closed with code 1006", h.statuses.last())
    }

    @Test fun refusedConnectionIsAnError() {
        val port = ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { it.localPort } // free, nobody listens
        val url = "ws://127.0.0.1:$port/tty"
        val h = RecordingHandlers()
        TerminalTransports.webSocket(url).connect(h)
        eventually("error") { h.statusList().size == 2 }
        assertEquals(TerminalStatus.Connecting to "", h.statuses[0])
        assertEquals(TerminalStatus.Error to "Connection failed: $url", h.statuses[1])
    }

    @Test fun reconnectAfterCloseOpensANewSocketAndIgnoresTheOldOne() {
        val t = TerminalTransports.webSocket(server.url)
        val (_, h1, c1) = open(t)
        t.close()
        val (_, h2, c2) = open(t)
        runCatching { c1.sendText("stale") }
        c2.sendText("fresh")
        eventually("fresh data") { h2.text.toString() == "fresh" }
        Thread.sleep(100)
        assertTrue("stale" !in h1.text && "stale" !in h2.text)
        assertNull(h1.statuses.firstOrNull { it.first == TerminalStatus.Closed }, "the closed connection reports nothing")
        t.close()
    }
}
