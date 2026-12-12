package org.boxtheta.ui.terminal

import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.toArgb
import com.jediterm.core.util.TermSize
import org.boxtheta.ui.theme.BtColors
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.event.HierarchyEvent
import java.awt.image.BufferedImage
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.nio.charset.CodingErrorAction
import java.util.concurrent.TimeUnit
import kotlin.math.floor

/**
 * Everything of one terminal that is not Compose: the JediTerm widget and its session (started once, ended by
 * [dispose]), the transport wiring of bundle.js `BtTerminal` (`connect`, `disconnect`, the handler identity
 * check, the resize on open), and the state the frame shows. Transport callbacks may come from any thread:
 * data goes to the emulator's queue at once; status reports and all Swing work run on the AWT event thread.
 */
internal class TerminalController(
    private val state: TerminalState,
    title: String,
    colors: TerminalColors,
    fontSize: Int,
    scrollback: Int,
    private val offscreen: Boolean,
) {
    @Volatile var transport: TerminalTransport? = null
    @Volatile var readOnly: Boolean = false
    @Volatile var onStatusChange: (TerminalStatus, String) -> Unit = { _, _ -> }
    @Volatile var onLeave: () -> Unit = {}

    @Volatile private var handlers: Handlers? = null
    @Volatile private var status: TerminalStatus = TerminalStatus.Idle
    @Volatile private var size: TermSize? = null
    private val decoder = Utf8StreamDecoder()

    /** True while the JediTerm screen has keyboard focus (the inset ring). */
    val screenFocused = mutableStateOf(false)

    /** Bumped when the screen content changes; read by the offscreen screen to redraw. */
    val renderVersion = mutableIntStateOf(0)

    val settings = TerminalSettings(colors, fontSize, scrollback)
    val connector = BridgeConnector(title, ::sendKeys, ::onResize)
    val widget: BtJediTermWidget
    val container: ScreenContainer

    init {
        var w: BtJediTermWidget? = null
        onEdtAndWait {
            w = BtJediTermWidget(INITIAL_COLUMNS, INITIAL_ROWS, settings).apply {
                panel.onLeave = { this@TerminalController.onLeave() }
                panel.onFocusChange = { screenFocused.value = it }
                panel.addHierarchyListener { e ->
                    if (e.changeFlags and HierarchyEvent.SHOWING_CHANGED.toLong() != 0L && e.component.isShowing) onScreenShowing()
                }
                setTtyConnector(connector)
                start()
            }
        }
        widget = w!!
        container = onEdtAndWait { ScreenContainer(widget) }
        applyColors(colors)
        if (offscreen) widget.terminalTextBuffer.addModelListener { renderVersion.intValue++ }
    }

    // ---- transport (bundle.js connect / disconnect)

    fun connect() {
        val tr = transport ?: return
        val h = Handlers(tr)
        handlers = h
        decoder.reset()
        tr.connect(h)
    }

    /** Detaches the current handlers, closes [tr] and reports `Closed` if a connection was attached. */
    fun disconnect(tr: TerminalTransport?) {
        val was = handlers
        handlers = null
        tr?.close()
        if (was != null) onEdt { report(TerminalStatus.Closed, "") }
    }

    private fun report(st: TerminalStatus, detail: String) {
        status = st
        state.status = st
        state.detail = detail
        onStatusChange(st, detail)
    }

    private inner class Handlers(private val tr: TerminalTransport) : TerminalHandlers {
        override fun data(chunk: String) {
            if (handlers === this) connector.feed(chunk)
        }

        override fun data(chunk: ByteArray) {
            if (handlers === this) connector.feed(decoder.decode(chunk))
        }

        override fun status(status: TerminalStatus, detail: String) {
            onEdt {
                if (handlers !== this) return@onEdt
                report(status, detail)
                // Resizes before the connection opened were dropped: send the current size now.
                if (status == TerminalStatus.Open) size?.let { tr.resize(it.columns, it.rows) }
            }
        }
    }

    /** Keystrokes JediTerm encoded (its executor thread): sent only while open and not read-only. */
    private fun sendKeys(data: String) {
        if (readOnly || status != TerminalStatus.Open) return
        transport?.send(data)
    }

    private fun onResize(newSize: TermSize) {
        size = newSize
        if (status == TerminalStatus.Open) transport?.resize(newSize.columns, newSize.rows)
    }

    // ---- the handle (TerminalState)

    fun write(data: String) = connector.feed(data)

    fun write(data: ByteArray) = connector.feed(decoder.decode(data))

    /** xterm.js `clear()`: drops the scrollback and the screen, keeping the cursor's line (the prompt) at the top. */
    fun clear() = onEdt {
        val buffer = widget.terminalTextBuffer
        buffer.lock()
        try {
            widget.panel.clearBuffer()
        } finally {
            buffer.unlock()
        }
        widget.panel.repaint()
    }

    /**
     * Moves keyboard focus into the screen. Before the screen is in a window (a `focus()` from code right after
     * the terminal appears, before SwingPanel has added it) AWT would drop the request, so it is kept and made
     * once the screen is showing.
     */
    fun focusScreen() = onEdt {
        val panel = widget.panel
        focusWhenShown = !panel.isShowing
        if (!focusWhenShown) panel.requestFocusInWindow()
    }

    /** A [focusScreen] that came before the screen was showing (AWT event thread only). */
    private var focusWhenShown = false

    private fun onScreenShowing() {
        if (!focusWhenShown) return
        focusWhenShown = false
        // After the hierarchy change, when the screen's window and layout are complete.
        EventQueue.invokeLater { if (widget.panel.isShowing) widget.panel.requestFocusInWindow() }
    }

    // ---- appearance

    fun applyColors(colors: TerminalColors) {
        settings.applyColors(colors)
        onEdt {
            val bg = java.awt.Color(colors.background.rgb)
            container.background = bg
            widget.background = bg
            widget.components.forEach { it.background = bg }
            (widget.panel.parent as? Container)?.components?.forEach { it.background = bg }
            widget.panel.repaint()
            widget.repaint()
        }
        renderVersion.intValue++
    }

    fun setFontSize(px: Int) {
        if (settings.font.size == px) return
        settings.setFontSize(px)
        onEdt { widget.panel.reinit() }
        renderVersion.intValue++
    }

    var blink: Boolean
        get() = widget.panel.blink
        set(value) = onEdt { widget.panel.blink = value }

    // ---- offscreen rendering (headless scenes, where a SwingPanel cannot exist)

    /**
     * Paints the JediTerm widget at [widthPx] × [heightPx] device pixels ([scale] per dp) into an image, after
     * sizing it to that box and letting pending output, status reports and resizes settle.
     */
    fun snapshot(widthPx: Int, heightPx: Int, scale: Float): BufferedImage? {
        val w = floor(widthPx / scale).toInt()
        val h = floor(heightPx / scale).toInt()
        if (w <= 0 || h <= 0) return null
        onEdtAndWait {
            if (widget.size != Dimension(w, h)) {
                widget.setSize(w, h)
                layoutTree(widget)
                widget.panel.reinit()
            }
        }
        settle()
        return onEdtAndWait {
            val img = BufferedImage(widthPx, heightPx, BufferedImage.TYPE_INT_ARGB)
            val g = img.createGraphics()
            try {
                g.scale(scale.toDouble(), scale.toDouble())
                widget.print(g)
            } finally {
                g.dispose()
            }
            img
        }
    }

    /** Lets queued AWT events (loopback output, status reports), JediTerm's resize job and the emulator finish. */
    fun settle(timeoutMs: Long = SETTLE_TIMEOUT_MS) {
        if (EventQueue.isDispatchThread()) return
        repeat(2) { EventQueue.invokeAndWait { } }
        runCatching {
            widget.executorServiceManager.singleThreadScheduledExecutor.submit { }.get(timeoutMs, TimeUnit.MILLISECONDS)
        }
        connector.awaitIdle(timeoutMs)
        EventQueue.invokeAndWait { }
    }

    private fun layoutTree(c: Component) {
        if (c is Container) {
            c.doLayout()
            c.components.forEach { layoutTree(it) }
        }
    }

    fun dispose() {
        handlers = null
        connector.close()
        onEdtAndWait { widget.close() }
    }

    companion object {
        private const val INITIAL_COLUMNS = 80
        private const val INITIAL_ROWS = 24
        private const val SETTLE_TIMEOUT_MS = 2000L

        /** The JediTerm colours of the theme [c] (bundle.js `termTheme`). */
        fun colorsOf(c: BtColors): TerminalColors {
            fun awt(x: androidx.compose.ui.graphics.Color) = java.awt.Color(x.toArgb(), true)
            fun jt(x: androidx.compose.ui.graphics.Color) = awt(x).toJediTerm()
            // Bright colours without a token fall back to the base colour (bundle.js: `v('ansi-bright-' + c) || t[c]`).
            val base = listOf(c.ansiBlack, c.ansiRed, c.ansiGreen, c.ansiYellow, c.ansiBlue, c.ansiMagenta, c.ansiCyan, c.ansiWhite)
            val bright = listOf(c.ansiBrightBlack, c.ansiRed, c.ansiGreen, c.ansiYellow, c.ansiBlue, c.ansiMagenta, c.ansiCyan, c.ansiBrightWhite)
            return TerminalColors(
                ink = jt(c.ink),
                background = jt(c.surfaceSunken),
                cursor = awt(c.signal),
                cursorAccent = awt(c.surfaceSunken),
                selectionBackground = jt(c.signalSoft),
                link = jt(c.link),
                scrollThumb = awt(c.line),
                scrollThumbHover = awt(c.lineStrong),
                ansi = (base + bright).map { jt(it) }.toTypedArray(),
            )
        }
    }
}

/** Runs [block] on the AWT event thread: now if already there, else later. */
internal fun onEdt(block: () -> Unit) {
    if (EventQueue.isDispatchThread()) block() else EventQueue.invokeLater(block)
}

/** Runs [block] on the AWT event thread and returns its result. */
internal fun <T> onEdtAndWait(block: () -> T): T {
    if (EventQueue.isDispatchThread()) return block()
    var result: Result<T>? = null
    EventQueue.invokeAndWait { result = runCatching(block) }
    return result!!.getOrThrow()
}

/** UTF-8 to text across chunk boundaries: an incomplete sequence at the end of a chunk waits for the next. */
internal class Utf8StreamDecoder {
    private val decoder = Charsets.UTF_8.newDecoder()
        .onMalformedInput(CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPLACE)
    private var pending = ByteArray(0)

    @Synchronized
    fun decode(bytes: ByteArray): String {
        val input = ByteBuffer.wrap(if (pending.isEmpty()) bytes else pending + bytes)
        val out = CharBuffer.allocate(input.remaining() + 1)
        decoder.decode(input, out, false)
        pending = ByteArray(input.remaining()).also { input.get(it) }
        out.flip()
        return out.toString()
    }

    @Synchronized
    fun reset() {
        decoder.reset()
        pending = ByteArray(0)
    }
}
