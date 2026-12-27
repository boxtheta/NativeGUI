package org.boxtheta.ui.terminal

import org.boxtheta.ui.components.Status

/**
 * The connection state of a [Terminal] (`index.d.ts` TerminalStatus), with the word and StatusPill state the
 * header shows for it (bundle.js `TERM_STATE`).
 */
public enum class TerminalStatus(private val said: () -> String, public val pill: Status) {
    /** No connection was made yet (`idle`). Only the terminal reports it; transports never do. */
    Idle({ Texts.terminal.status.notConnected }, Status.Standby),
    Connecting({ Texts.terminal.status.connecting }, Status.Info),
    /** Connected (`open`): keystrokes are sent only in this state. */
    Open({ Texts.terminal.status.connected }, Status.Nominal),
    Closed({ Texts.terminal.status.disconnected }, Status.Standby),
    Error({ Texts.terminal.status.error }, Status.Fault);

    /** The word for this state, in the language of the program. */
    public val word: String get() = said()
}

/**
 * What a [TerminalTransport] reports to the terminal (`index.d.ts` TerminalHandlers). Every method may be
 * called from any thread.
 */
public interface TerminalHandlers {
    /** Terminal output as text. */
    public fun data(chunk: String)

    /** Terminal output as UTF-8 bytes; a character split across two chunks is decoded correctly. */
    public fun data(chunk: ByteArray)

    /**
     * A change of the connection state (never [TerminalStatus.Idle]). [detail] is one line for errors and
     * abnormal closes ("Closed with code 1006"), otherwise empty.
     */
    public fun status(status: TerminalStatus, detail: String = "")
}

/**
 * Anything that carries terminal data (`index.d.ts` TerminalTransport): a socket, a serial port, a process.
 * [connect] may be called again after [close]. Create a transport once (remember it): giving the terminal a
 * new transport object disconnects the old one and connects the new one.
 */
public interface TerminalTransport {
    /** Starts a connection that reports to [handlers]. Reports from an earlier connection must stop. */
    public fun connect(handlers: TerminalHandlers)

    /** Sends keyboard input (as the terminal encodes it: text, control characters, escape sequences). */
    public fun send(data: String)

    /** The terminal's size changed (and once when a connection opens). Optional: the default ignores it. */
    public fun resize(cols: Int, rows: Int) {}

    /** Ends the connection. Its handlers may report `Closed`, which the terminal no longer listens to. */
    public fun close()
}

/** A frame a [TerminalTransports.webSocket] transport sends for a resize (the web version's string or bytes). */
public sealed interface WebSocketFrame {
    public class Text(public val text: String) : WebSocketFrame
    public class Binary(public val bytes: ByteArray) : WebSocketFrame
}

/** The transports that come with the terminal (bundle.js `Terminal.webSocket` and `Terminal.loopback`). */
public object TerminalTransports {
    /**
     * A local echo shell, for previews, demos and tests: the optional [banner] and [prompt] (default `$ `) on
     * connect, line editing (printable characters, Backspace, Ctrl+C, Enter; escape sequences are ignored) and
     * the commands `help`, `echo`, `clear` and [commands] (which replace a built-in of the same name). A
     * command gets the words after its name and returns its output (`\n` is sent as `\r\n`).
     */
    public fun loopback(
        prompt: String? = null,
        banner: String? = null,
        commands: Map<String, (List<String>) -> String> = emptyMap(),
    ): TerminalTransport = LoopbackTransport(prompt, banner, commands)

    /**
     * A raw stream over a WebSocket (the JDK client): every frame is terminal data in both directions. Text
     * frames arrive as text; binary frames as bytes, so UTF-8 split across frames decodes correctly. [binary]
     * sends keystrokes as UTF-8 binary frames instead of text frames. [encodeResize], if given, turns a resize
     * into a frame for services that accept one (e.g. a JSON message). [protocols] are the offered
     * subprotocols. Each [TerminalTransport.connect] opens a new socket; events of an older one are ignored.
     */
    public fun webSocket(
        url: String,
        protocols: List<String> = emptyList(),
        binary: Boolean = false,
        encodeResize: ((cols: Int, rows: Int) -> WebSocketFrame)? = null,
    ): TerminalTransport = WebSocketTransport(url, protocols, binary, encodeResize)
}
