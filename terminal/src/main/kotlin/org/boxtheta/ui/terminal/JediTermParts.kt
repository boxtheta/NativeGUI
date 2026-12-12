package org.boxtheta.ui.terminal

import com.jediterm.core.util.TermSize
import com.jediterm.terminal.HyperlinkStyle
import com.jediterm.terminal.TerminalColor
import com.jediterm.terminal.TextStyle
import com.jediterm.terminal.TtyConnector
import com.jediterm.terminal.emulator.ColorPalette
import com.jediterm.terminal.model.StyleState
import com.jediterm.terminal.model.TerminalTextBuffer
import com.jediterm.terminal.model.TerminalTypeAheadSettings
import com.jediterm.terminal.ui.JediTermWidget
import com.jediterm.terminal.ui.TerminalAction
import com.jediterm.terminal.ui.TerminalActionProvider
import com.jediterm.terminal.ui.TerminalPanel
import com.jediterm.terminal.ui.settings.DefaultSettingsProvider
import com.jediterm.terminal.ui.settings.SettingsProvider
import org.boxtheta.ui.theme.BtFontFiles
import java.awt.Color
import java.awt.Component
import java.awt.Container
import java.awt.Dimension
import java.awt.Font
import java.awt.FocusTraversalPolicy
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.FocusEvent
import java.awt.event.FocusListener
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JPopupMenu
import javax.swing.JScrollBar
import javax.swing.Timer
import javax.swing.plaf.basic.BasicScrollBarUI
import kotlin.concurrent.withLock
import kotlin.math.floor
import kotlin.math.roundToInt
import com.jediterm.core.Color as JtColor

/**
 * The one [TtyConnector] of a terminal, alive as long as the terminal: JediTerm's emulator thread reads what
 * [feed] queues (transport output and `write()`), and keystrokes JediTerm encodes go to [onWrite]. Connecting
 * and disconnecting transports does not restart JediTerm's session.
 */
internal class BridgeConnector(
    private val name: String,
    private val onWrite: (String) -> Unit,
    private val onResize: (TermSize) -> Unit,
) : TtyConnector {
    private val lock = ReentrantLock()
    private val changed = lock.newCondition()
    private val buffer = StringBuilder()
    private var waiting = false
    @Volatile private var closed = false

    /** Queues [text] for the emulator. Any thread. */
    fun feed(text: String) {
        if (text.isEmpty()) return
        lock.withLock {
            buffer.append(text)
            changed.signalAll()
        }
    }

    override fun read(buf: CharArray, offset: Int, length: Int): Int {
        lock.withLock {
            while (buffer.isEmpty()) {
                if (closed) return -1
                waiting = true
                changed.signalAll()
                try {
                    changed.await()
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw InterruptedIOException("terminal closed")
                } finally {
                    waiting = false
                }
            }
            val n = minOf(length, buffer.length)
            buffer.getChars(0, n, buf, offset)
            buffer.delete(0, n)
            return n
        }
    }

    /** Waits until the emulator has taken everything queued and waits for more (or [timeoutMs] passed). */
    fun awaitIdle(timeoutMs: Long): Boolean {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)
        lock.withLock {
            while (!closed && !(buffer.isEmpty() && waiting)) {
                val left = deadline - System.nanoTime()
                if (left <= 0) return false
                changed.awaitNanos(left)
            }
        }
        return true
    }

    override fun write(bytes: ByteArray) = write(String(bytes, Charsets.UTF_8))

    override fun write(string: String) {
        if (!closed) onWrite(string)
    }

    override fun isConnected(): Boolean = !closed

    override fun resize(termSize: TermSize) = onResize(termSize)

    override fun waitFor(): Int {
        lock.withLock { while (!closed) changed.await() }
        return 0
    }

    @Throws(IOException::class)
    override fun ready(): Boolean = lock.withLock { buffer.isNotEmpty() }

    override fun getName(): String = name

    override fun close() {
        lock.withLock {
            closed = true
            changed.signalAll()
        }
    }
}

/** The JediTerm colours of one theme, from the colour tokens (see [TerminalController.applyTheme]). */
internal class TerminalColors(
    val ink: JtColor,
    val background: JtColor,
    val cursor: java.awt.Color,
    val cursorAccent: java.awt.Color,
    val selectionBackground: JtColor,
    val link: JtColor,
    val scrollThumb: java.awt.Color,
    val scrollThumbHover: java.awt.Color,
    val ansi: Array<JtColor>,
)

/** The 16-colour palette (indices 0–15) of the `ansi-*` tokens. */
internal class TokenPalette(private val colors: Array<JtColor>) : ColorPalette() {
    override fun getForegroundByColorIndex(colorIndex: Int): JtColor = colors[colorIndex]
    override fun getBackgroundByColorIndex(colorIndex: Int): JtColor = colors[colorIndex]
}

/**
 * JediTerm settings read from the theme: palette, default colours and selection are read on every paint, so
 * replacing [colors] and repainting re-themes the screen. The font and line height match xterm.js as the web
 * version configures it (`lineHeight: 1.2`, the cell height floored to whole pixels).
 */
internal class TerminalSettings(colors: TerminalColors, fontSize: Int, private val scrollback: Int) : DefaultSettingsProvider() {
    @Volatile var colors: TerminalColors = colors
        private set
    @Volatile private var palette: TokenPalette = TokenPalette(colors.ansi)
    @Volatile var font: Font = monoFont(fontSize)
        private set
    @Volatile private var lineSpacing: Float = xtermLineSpacing(font)

    fun applyColors(c: TerminalColors) {
        colors = c
        palette = TokenPalette(c.ansi)
    }

    fun setFontSize(size: Int) {
        font = monoFont(size)
        lineSpacing = xtermLineSpacing(font)
    }

    override fun getTerminalColorPalette(): ColorPalette = palette
    override fun getTerminalFont(): Font = font
    override fun getTerminalFontSize(): Float = font.size2D
    override fun getLineSpacing(): Float = lineSpacing
    override fun getDefaultForeground(): TerminalColor = TerminalColor.fromColor(colors.ink)!!
    override fun getDefaultBackground(): TerminalColor = TerminalColor.fromColor(colors.background)!!
    // Cells keep no colour for "default": the screen follows the theme when it changes.
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getDefaultStyle(): TextStyle = TextStyle.EMPTY
    override fun getSelectionColor(): TextStyle = TextStyle(TerminalColor.fromColor(colors.ink), TerminalColor.fromColor(colors.selectionBackground))
    override fun getFoundPatternColor(): TextStyle = getSelectionColor()
    override fun getHyperlinkColor(): TextStyle = TextStyle(TerminalColor.fromColor(colors.link), null)
    override fun getHyperlinkHighlightingMode(): HyperlinkStyle.HighlightMode = HyperlinkStyle.HighlightMode.HOVER
    override fun useInverseSelectionColor(): Boolean = false
    override fun audibleBell(): Boolean = false
    override fun caretBlinkingMs(): Int = 0
    override fun enableTextBlinking(): Boolean = false
    override fun getBufferMaxLinesCount(): Int = scrollback
    override fun getTypeAheadSettings(): TerminalTypeAheadSettings = NO_TYPE_AHEAD

    companion object {
        private val NO_TYPE_AHEAD = TerminalTypeAheadSettings(false, 0, TextStyle.EMPTY)

        /** JetBrains Mono from the theme module's font resource (the file Compose loads), at [size] px. */
        private val mono: Font by lazy {
            val file = BtFontFiles.files.first { it.family == BtFontFiles.familyNames.getValue("mono") && !it.italic }
            val stream = TerminalSettings::class.java.classLoader.getResourceAsStream(file.resource)
                ?: error("font resource ${file.resource} is missing from the classpath")
            stream.use { Font.createFont(Font.TRUETYPE_FONT, it) }
        }

        fun monoFont(size: Int): Font = mono.deriveFont(Font.PLAIN, size.toFloat())

        /**
         * xterm.js's cell height is `floor(charHeight × 1.2)` with charHeight the font's rounded ascent plus
         * rounded descent (17 px for 13 px JetBrains Mono, 20 px cells); JediTerm's is `ceil(metricsHeight ×
         * lineSpacing)`. This returns the spacing that makes JediTerm's equal xterm's.
         */
        fun xtermLineSpacing(font: Font): Float {
            val frc = java.awt.font.FontRenderContext(null, true, false)
            val lm = font.getLineMetrics("Mg", frc)
            val charHeight = lm.ascent.roundToInt() + lm.descent.roundToInt()
            val cell = floor(charHeight * XTERM_LINE_HEIGHT).toInt()
            val img = java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_RGB)
            val g = img.createGraphics()
            val metricsHeight = g.getFontMetrics(font).height
            g.dispose()
            return (cell - CEIL_MARGIN) / metricsHeight
        }

        private const val XTERM_LINE_HEIGHT = 1.2f // bundle.js: new XT({ lineHeight: 1.2 })
        private const val CEIL_MARGIN = 0.001f
    }
}

/**
 * JediTerm's screen with BoxTheta behaviour: Shift+Esc leaves (calls [onLeave]) instead of reaching the
 * terminal; the cursor is drawn in the `signal` colour (a block, blinking unless [blink] is off) while the
 * screen has focus, and not at all without focus, as in the reference capture; no right-click menu; glyphs
 * JetBrains Mono lacks fall back to the platform monospace font; no left inset (the frame pads the screen).
 */
internal class BtTerminalPanel(
    private val settings: TerminalSettings,
    buffer: TerminalTextBuffer,
    styleState: StyleState,
) : TerminalPanel(settings, buffer, styleState) {
    @Volatile var onLeave: () -> Unit = {}
    @Volatile var onFocusChange: (Boolean) -> Unit = {}
    private var swallowTypedEsc = false
    @Volatile private var programShowsCursor = true
    @Volatile private var cursorX = 0
    @Volatile private var cursorY = 1
    private var blinkOn = true
    var blink: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            restartBlink()
        }
    private val blinkTimer = Timer(BLINK_MS) {
        blinkOn = !blinkOn
        repaint()
    }

    init {
        super.setCursorVisible(false) // JediTerm's own cursor: the one drawn below replaces it
        addFocusListener(object : FocusListener {
            override fun focusGained(e: FocusEvent) {
                restartBlink()
                onFocusChange(true)
            }

            override fun focusLost(e: FocusEvent) {
                blinkTimer.stop()
                onFocusChange(false)
            }
        })
    }

    private fun restartBlink() {
        blinkOn = true
        if (blink && isFocusOwner) blinkTimer.restart() else blinkTimer.stop()
        repaint()
    }

    override fun processKeyEvent(e: KeyEvent) {
        if (e.id == KeyEvent.KEY_PRESSED && e.keyCode == KeyEvent.VK_ESCAPE && e.isShiftDown) {
            e.consume()
            swallowTypedEsc = true
            onLeave()
            return
        }
        if (e.id == KeyEvent.KEY_TYPED && swallowTypedEsc && e.keyChar == ESC) {
            e.consume()
            swallowTypedEsc = false
            return
        }
        if (e.id == KeyEvent.KEY_PRESSED) swallowTypedEsc = false
        super.processKeyEvent(e)
    }

    override fun setCursorVisible(isCursorVisible: Boolean) {
        programShowsCursor = isCursorVisible
        repaint()
    }

    override fun setCursor(x: Int, y: Int) {
        cursorX = x
        cursorY = y
        super.setCursor(x, y)
        if (isFocusOwner) restartBlinkPhase()
    }

    private fun restartBlinkPhase() {
        blinkOn = true
        if (blinkTimer.isRunning) blinkTimer.restart()
    }

    override fun getInsetX(): Int = 0

    override fun createPopupMenu(actionProvider: TerminalActionProvider): JPopupMenu = SilentPopup

    override fun getFontToDisplay(text: CharArray, start: Int, end: Int, style: TextStyle): Font {
        val f = super.getFontToDisplay(text, start, end, style)
        if (f.canDisplayUpTo(text, start, end) == -1) return f
        return Font(Font.MONOSPACED, f.style, f.size)
    }

    /** Re-reads the font and line height from the settings and resizes the grid to the component. */
    fun reinit() = reinitFontAndResize()

    /** Cell size in user-space pixels. */
    val cellSize: Dimension get() = Dimension(myCharSize)

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        if (!programShowsCursor || !isFocusOwner || (blink && !blinkOn)) return
        val cell = myCharSize
        val row = cursorY - 1 - verticalScrollModel.value
        if (row < 0 || cell.width <= 0 || cell.height <= 0 || row * cell.height >= height) return
        val x = cursorX * cell.width
        val y = row * cell.height
        val g2 = g.create() as Graphics2D
        try {
            val c = settings.colors
            g2.color = c.cursor
            g2.fillRect(x, y, cell.width, cell.height)
            val buffer = terminalTextBuffer
            buffer.lock()
            val ch = try {
                if (cursorX < buffer.width && cursorY - 1 < buffer.height) buffer.getStyledCharAt(cursorX, cursorY - 1).first else ' '
            } finally {
                buffer.unlock()
            }
            if (ch != ' ' && ch != '\u0000') {
                val font = getFontToDisplay(charArrayOf(ch), 0, 1, TextStyle.EMPTY)
                g2.font = font
                g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
                val fm = g2.fontMetrics
                val spaceBetweenLines = maxOf(0, ((cell.height - fm.height) / 2) * 2)
                g2.color = c.cursorAccent
                g2.drawString(ch.toString(), x, y + cell.height - spaceBetweenLines / 2 - fm.descent)
            }
        } finally {
            g2.dispose()
        }
    }

    override fun dispose() {
        blinkTimer.stop()
        super.dispose()
    }

    private object SilentPopup : JPopupMenu() {
        private fun readResolve(): Any = SilentPopup
        override fun show(invoker: Component?, x: Int, y: Int) = Unit
    }

    private companion object {
        const val ESC = '\u001b'
        const val BLINK_MS = 600 // xterm.js cursor blink interval
    }
}

/** The thin scrollbar xterm.js draws: no arrows, a `line` thumb (`line-strong` on hover) only when there is history. */
internal class TerminalScrollBar(private val settings: TerminalSettings) : JScrollBar() {
    init {
        setUI(object : BasicScrollBarUI() {
            private var hover = false

            override fun installListeners() {
                super.installListeners()
                scrollbar.addMouseListener(object : MouseAdapter() {
                    override fun mouseEntered(e: MouseEvent) { hover = true; scrollbar.repaint() }
                    override fun mouseExited(e: MouseEvent) { hover = false; scrollbar.repaint() }
                })
            }

            override fun createDecreaseButton(orientation: Int): JButton = zeroButton()
            override fun createIncreaseButton(orientation: Int): JButton = zeroButton()

            override fun paintTrack(g: Graphics, c: JComponent, trackBounds: Rectangle) {
                g.color = c.background
                g.fillRect(trackBounds.x, trackBounds.y, trackBounds.width, trackBounds.height)
            }

            override fun paintThumb(g: Graphics, c: JComponent, thumbBounds: Rectangle) {
                val m = scrollbar.model
                if (m.extent >= m.maximum - m.minimum || thumbBounds.isEmpty) return
                g.color = if (hover || isDragging) settings.colors.scrollThumbHover else settings.colors.scrollThumb
                g.fillRect(thumbBounds.x, thumbBounds.y, thumbBounds.width, thumbBounds.height)
            }

            override fun getMinimumThumbSize(): Dimension = Dimension(WIDTH, WIDTH * 2)
        })
        isOpaque = true
        isFocusable = false
    }

    override fun getPreferredSize(): Dimension = Dimension(WIDTH, super.getPreferredSize().height)

    private fun zeroButton() = JButton().apply {
        preferredSize = Dimension(0, 0)
        minimumSize = Dimension(0, 0)
        maximumSize = Dimension(0, 0)
        isFocusable = false
    }

    private companion object {
        const val WIDTH = 10 // xterm.js's scrollbar is about this wide; there is no token for it
    }
}

/**
 * JediTermWidget with the BoxTheta screen ([BtTerminalPanel]), the thin scrollbar and no Find bar (its Swing
 * search field would not be themed). JediTerm calls the two factories from its constructor, so they take
 * everything from the settings passed in.
 */
internal class BtJediTermWidget(columns: Int, lines: Int, settings: TerminalSettings) : JediTermWidget(columns, lines, settings) {
    val panel: BtTerminalPanel get() = myTerminalPanel as BtTerminalPanel

    override fun createTerminalPanel(settingsProvider: SettingsProvider, styleState: StyleState, terminalTextBuffer: TerminalTextBuffer): TerminalPanel =
        BtTerminalPanel(settingsProvider as TerminalSettings, terminalTextBuffer, styleState)

    override fun createScrollBar(): JScrollBar = TerminalScrollBar(mySettingsProvider as TerminalSettings)

    override fun getActions(): List<TerminalAction> = emptyList()
}

/**
 * The Swing root handed to `SwingPanel`: it is a focus cycle root whose traversal policy has no components, so
 * Compose's SwingPanel sees nothing to Tab into (the frame stays one Tab stop) while the terminal can still
 * take focus on Enter or a click.
 */
internal class ScreenContainer(widget: Component) : javax.swing.JPanel(java.awt.BorderLayout()) {
    init {
        add(widget, java.awt.BorderLayout.CENTER)
        isFocusable = false
        isFocusCycleRoot = true
        focusTraversalPolicy = NoTraversal
    }

    private object NoTraversal : FocusTraversalPolicy() {
        override fun getComponentAfter(aContainer: Container?, aComponent: Component?): Component? = null
        override fun getComponentBefore(aContainer: Container?, aComponent: Component?): Component? = null
        override fun getFirstComponent(aContainer: Container?): Component? = null
        override fun getLastComponent(aContainer: Container?): Component? = null
        override fun getDefaultComponent(aContainer: Container?): Component? = null
    }
}

internal fun Color.toJediTerm(): JtColor = JtColor(red, green, blue)
