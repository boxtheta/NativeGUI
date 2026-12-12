package org.boxtheta.ui.terminal

import androidx.compose.runtime.Composable
import androidx.compose.ui.awt.ComposeWindow
import java.awt.AWTEvent
import java.awt.Component
import java.awt.Container
import java.awt.EventQueue
import java.awt.KeyboardFocusManager
import java.awt.Rectangle
import java.awt.Robot
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.AWTEventListener
import java.awt.event.FocusEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.WindowEvent
import java.awt.image.BufferedImage
import java.beans.PropertyChangeListener
import javax.swing.SwingUtilities

/**
 * A real Compose window for the *WindowTest tests (run by `:terminal:windowTest`, never headless).
 *
 * Input is posted as AWT events to the event queue, so it goes through the real AWT, Compose and SwingPanel
 * dispatch. Keyboard focus between windows is the OS's business, and the OS can change it at any moment
 * (another application, or the user, takes key focus); when it took it away mid-test, AWT cleared the focus
 * owner and the next step failed with a null focus owner. So by default the window is shown without asking the
 * OS for key focus (it is ordered to the front for screen captures, not made key; the tests then also leave the
 * user's keyboard alone), and the harness plays the OS's part ([osGrants]): it tells AWT's peer layer
 * (`sun.lwawt.LWKeyboardFocusManagerPeer`) which window is focused and which heavyweight component owns native
 * focus, which is what macOS reports after a click or an activation. The component under test still decides by
 * itself which component requests focus; a grant only lets such a request succeed. With `-PosFocus` the OS is
 * asked for key focus as an application would; if it gives it, grants are only recorded, and if it takes it
 * away later the harness takes over (traced in [log]) before the next key or click.
 */
internal class WindowHarness(
    title: String,
    width: Int,
    height: Int,
    content: @Composable () -> Unit,
) : AutoCloseable {
    val log = StringBuffer()
    lateinit var window: ComposeWindow
        private set

    private val t0 = System.nanoTime()
    private fun stamp() = "%6d".format((System.nanoTime() - t0) / 1_000_000)

    /** Appends a time-stamped line to [log] (any thread). */
    fun trace(line: String) {
        log.append(stamp()).append(' ').append(line).append('\n')
    }

    /** Every AWT focus and window-focus event and focus-manager change, time-stamped, in [log]. */
    private val focusTrace = AWTEventListener { e ->
        when (e) {
            is FocusEvent -> trace("${focusId(e.id)} ${name(e.component)} opposite=${name(e.oppositeComponent)} temp=${e.isTemporary} cause=${e.cause}")
            is WindowEvent -> if (e.id != WindowEvent.WINDOW_OPENED && e.id != WindowEvent.WINDOW_CLOSED) {
                trace("${windowId(e.id)} ${name(e.window)} opposite=${name(e.oppositeWindow)}")
            }
        }
    }
    private val kfmTrace = PropertyChangeListener { e ->
        if (e.propertyName in TRACED) trace("kfm.${e.propertyName} ${name(e.oldValue)} -> ${name(e.newValue)}")
    }

    /** True when the OS gave the window key focus by itself (only with `-PosFocus`). */
    val nativeFocus: Boolean

    /** True while the harness plays the OS's part: the OS gave the window no key focus, or took it away. */
    @Volatile private var playing = false

    /** The heavyweight the last grant was for; re-applied when the harness restores the window's focus. */
    @Volatile private var granted: Component? = null

    init {
        EventQueue.invokeAndWait {
            Toolkit.getDefaultToolkit().addAWTEventListener(focusTrace, AWTEvent.FOCUS_EVENT_MASK or AWTEvent.WINDOW_FOCUS_EVENT_MASK or AWTEvent.WINDOW_EVENT_MASK)
            KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener(kfmTrace)
            window = ComposeWindow()
            window.title = title
            window.setContent { content() }
            window.setSize(width, height)
            window.setLocation(40, 40)
            // Without autoRequestFocus, macOS orders the window to the front without making it key (CPlatformWindow).
            window.isAutoRequestFocus = OS_FOCUS
            window.isVisible = true
            window.toFront()
        }
        // No requestForeground: the tests must not take the keyboard from whoever is using the machine.
        settle(700)
        nativeFocus = onEdt { window.isFocused }
        trace("window: key focus from the OS: $nativeFocus (asked: $OS_FOCUS)")
        if (!nativeFocus) {
            log.appendLine("window: AWT's peer focus state is set by the test (see WindowHarness)")
            playing = true
            activate()
        }
    }

    /** The heavyweight component Compose draws into and takes key input on. */
    fun composeCanvas(): Component = onEdt { firstHeavyweight(window) ?: window }

    private fun firstHeavyweight(c: Component): Component? {
        if (c !is Window && !c.isLightweight) return c
        if (c is Container) for (child in c.components) firstHeavyweight(child)?.let { return it }
        return null
    }

    /** The component that owns native focus while [c] has focus: [c] itself, or its nearest heavyweight ancestor. */
    private fun heavyweightOf(c: Component): Component {
        var x = c
        while (x !is Window && x.isLightweight) x = x.parent ?: return window
        return x
    }

    /**
     * Activates the window as the OS does: native focus to the heavyweight of the component AWT will restore focus
     * to, then WINDOW_ACTIVATED and WINDOW_GAINED_FOCUS; then the last grant again, for the step that follows.
     */
    private fun activate() {
        onEdt {
            setPeerFocus(heavyweightOf(window.mostRecentFocusOwner ?: composeCanvas()))
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            q.postEvent(WindowEvent(window, WindowEvent.WINDOW_ACTIVATED))
            q.postEvent(WindowEvent(window, WindowEvent.WINDOW_GAINED_FOCUS))
        }
        settle(300)
        granted?.let { onEdt { setPeerFocus(it) } }
    }

    /** Before each input: if the OS took focus away from the window mid-test, the harness takes over (see the class comment). */
    private fun keepWindowFocused() {
        if (onEdt { window.isFocused }) return
        trace("window: lost key focus to the OS (another application?); the harness plays the OS's part from here")
        playing = true
        activate()
    }

    private fun setPeerFocus(heavyweight: Component?) {
        trace("peer: native focus to ${name(heavyweight)}")
        val peer = Class.forName("sun.lwawt.LWKeyboardFocusManagerPeer")
        val inst = peer.getMethod("getInstance").invoke(null)
        peer.getMethod("setCurrentFocusedWindow", Window::class.java).invoke(inst, if (heavyweight == null) null else window)
        peer.getMethod("setCurrentFocusOwner", Component::class.java).invoke(inst, heavyweight)
    }

    /** Plays the OS's part (see the class comment): native focus goes to [heavyweight] in this window. Only recorded while the OS gives real focus. */
    fun osGrants(heavyweight: Component) {
        granted = heavyweight
        if (playing) onEdt { setPeerFocus(heavyweight) }
    }

    /** Native focus to the Compose canvas (a focus request from Swing back to Compose can then succeed). */
    fun grantCompose() = osGrants(composeCanvas())

    /** Native focus to the window, which hosts the lightweight Swing components of SwingPanel. */
    fun grantSwing() = osGrants(window)

    fun focusOwner(): Component? = onEdt { KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner }

    /** [c]'s focus-relevant state, for the trace. */
    fun describe(c: Component?): String = onEdt {
        if (c == null) return@onEdt "null"
        val kfm = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        "${name(c)} showing=${c.isShowing} displayable=${c.isDisplayable} visible=${c.isVisible} focusable=${c.isFocusable} " +
            "windowFocused=${window.isFocused} owner=${name(kfm.focusOwner)} focusedWindow=${name(kfm.focusedWindow)}"
    }

    /** Posts a key press (and typed [char], if any) and release to the focus owner, then lets it settle. */
    fun key(code: Int, mods: Int = 0, char: Char = KeyEvent.CHAR_UNDEFINED) {
        keepWindowFocused()
        onEdt {
            val src: Component = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: window
            trace("key ${KeyEvent.getKeyText(code)} mods=$mods -> ${name(src)}")
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            val now = System.currentTimeMillis()
            // As AWT reports a real key: pressed and released carry the character too.
            q.postEvent(KeyEvent(src, KeyEvent.KEY_PRESSED, now, mods, code, char))
            if (char != KeyEvent.CHAR_UNDEFINED) q.postEvent(KeyEvent(src, KeyEvent.KEY_TYPED, now, mods, KeyEvent.VK_UNDEFINED, char))
            q.postEvent(KeyEvent(src, KeyEvent.KEY_RELEASED, now, mods, code, char))
        }
        settle(250)
    }

    /** A primary click at ([x], [y]) in [target]'s coordinates, posted as press, release and click. */
    fun click(target: Component, x: Int, y: Int) {
        keepWindowFocused()
        onEdt {
            trace("click ($x,$y) on ${name(target)}")
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            val now = System.currentTimeMillis()
            q.postEvent(MouseEvent(target, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, x, y, 1, false, MouseEvent.BUTTON1))
            q.postEvent(MouseEvent(target, MouseEvent.MOUSE_RELEASED, now, 0, x, y, 1, false, MouseEvent.BUTTON1))
            q.postEvent(MouseEvent(target, MouseEvent.MOUSE_CLICKED, now, 0, x, y, 1, false, MouseEvent.BUTTON1))
        }
        settle(250)
    }

    /**
     * Robot key input is not used: a Robot key goes to whatever window is in front at that moment, which may
     * be another application if the user clicks elsewhere during the test. Kept so the call sites read the
     * same; always false.
     */
    @Suppress("UNUSED_PARAMETER")
    fun robotKey(code: Int, delivered: () -> Boolean): Boolean = false

    /** The window's content area as the screen shows it (java.awt.Robot), or null if capturing is refused. */
    fun captureScreen(): BufferedImage? = runCatching {
        val r = onEdt {
            val c = window.contentPane
            val p = c.locationOnScreen
            Rectangle(p.x, p.y, c.width, c.height)
        }
        Robot().createScreenCapture(r)
    }.getOrNull()

    fun settle(ms: Long) {
        Thread.sleep(ms)
        EventQueue.invokeAndWait { }
    }

    fun <T> onEdt(block: () -> T): T {
        if (EventQueue.isDispatchThread()) return block()
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    override fun close() {
        if (playing) {
            // As the OS reports when a key window closes, so the next test does not start with this one still focused.
            onEdt {
                val q = Toolkit.getDefaultToolkit().systemEventQueue
                q.postEvent(WindowEvent(window, WindowEvent.WINDOW_LOST_FOCUS))
                q.postEvent(WindowEvent(window, WindowEvent.WINDOW_DEACTIVATED))
            }
            settle(50)
            onEdt { setPeerFocus(null) }
        }
        EventQueue.invokeAndWait { window.dispose() }
        settle(100)
        EventQueue.invokeAndWait {
            Toolkit.getDefaultToolkit().removeAWTEventListener(focusTrace)
            KeyboardFocusManager.getCurrentKeyboardFocusManager().removePropertyChangeListener(kfmTrace)
        }
        println(log)
    }

    companion object {
        /** `-PosFocus` (boxtheta.windowTest.osFocus): ask the OS for key focus, as an application does. */
        private val OS_FOCUS = System.getProperty("boxtheta.windowTest.osFocus").toBoolean()
        private val TRACED = setOf("focusOwner", "permanentFocusOwner", "focusedWindow", "activeWindow")

        fun name(o: Any?): String = when (o) {
            null -> "null"
            is Component -> (o.name?.let { "$it:" } ?: "") + o.javaClass.name.substringAfterLast('.') + "@" + Integer.toHexString(System.identityHashCode(o))
            else -> o.toString()
        }

        private fun focusId(id: Int) = when (id) {
            FocusEvent.FOCUS_GAINED -> "FOCUS_GAINED"
            FocusEvent.FOCUS_LOST -> "FOCUS_LOST"
            else -> "FOCUS_$id"
        }

        private fun windowId(id: Int) = when (id) {
            WindowEvent.WINDOW_ACTIVATED -> "WINDOW_ACTIVATED"
            WindowEvent.WINDOW_DEACTIVATED -> "WINDOW_DEACTIVATED"
            WindowEvent.WINDOW_GAINED_FOCUS -> "WINDOW_GAINED_FOCUS"
            WindowEvent.WINDOW_LOST_FOCUS -> "WINDOW_LOST_FOCUS"
            else -> "WINDOW_$id"
        }

        /** Converts a point of [c] to window-content coordinates. */
        fun pointIn(c: Component, x: Int, y: Int, window: ComposeWindow) = SwingUtilities.convertPoint(c, x, y, window.contentPane)
    }
}
