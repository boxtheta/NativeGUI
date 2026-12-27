package org.boxtheta.ui.testkit

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.boxtheta.ui.components.BtWindow
import org.boxtheta.ui.components.BtWindowDecoration
import org.boxtheta.ui.components.MenuBarMenu
import org.boxtheta.ui.components.MenuBarState
import org.boxtheta.ui.components.rememberMenuBarState
import java.awt.Component
import java.awt.Container
import java.awt.Cursor
import java.awt.EventQueue
import java.awt.KeyboardFocusManager
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.FocusEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import java.awt.event.MouseWheelEvent
import java.awt.event.WindowEvent
import javax.accessibility.AccessibleContext
import kotlin.concurrent.thread

/**
 * Real windows for the `*WindowTest` tests (the `windowTest` tasks; never headless). The application runs in a
 * thread of its own (`application { }`), the window is shown without asking the OS for key focus (the tests must
 * not take the keyboard or the pointer from whoever uses the machine), and input is posted to the AWT event queue
 * as `MouseEvent`, `MouseWheelEvent` and `KeyEvent`s: no `java.awt.Robot`, so the real pointer never moves and no
 * key goes to another application.
 *
 * Key events need a focused window. As the terminal's WindowHarness does, the harness plays the OS's part: it tells
 * AWT's peer layer (`sun.lwawt.LWKeyboardFocusManagerPeer`, opened to the test JVM by the task) which window is
 * focused and which heavyweight owns native focus, then posts WINDOW_ACTIVATED and WINDOW_GAINED_FOCUS, as macOS
 * reports after a click ([activate]). Places are read from the accessibility tree (Compose's semantics as AWT sees
 * them) or computed by the test.
 *
 * [close] always disposes every window the test opened, also after a failure; use it in `@AfterTest` or `use { }`.
 */
public class WindowTestHarness : AutoCloseable {
    public val log: StringBuffer = StringBuffer()
    private var open by mutableStateOf(true)
    private var app: Thread? = null
    @Volatile private var main: ComposeWindow? = null
    @Volatile private var activeWindow: Window? = null
    private val before: Set<Window> = onEdt { Window.getWindows().toSet() }

    /** The main window, once [start] returned. */
    public val window: ComposeWindow get() = main ?: error("no window: call start first")

    /** Appends [line] to [log] (printed on [close]). */
    public fun trace(line: String) {
        log.append(line).append('\n')
    }

    /**
     * Runs [content] in `application { }` in a thread of its own; it must show one window and hand it to [attach]
     * ([TestBtWindow] does both). Returns that window once it shows, activated ([activate]).
     */
    public fun start(content: @Composable () -> Unit): ComposeWindow {
        app = thread(name = "bt-window-test", isDaemon = true) {
            application(exitProcessOnExit = false) { if (open) content() }
        }
        repeat(80) {
            settle(100)
            val w = main
            if (w != null && onEdt { w.isShowing && w.width > 0 }) {
                settle(300) // the first frames: the accessibility tree fills in
                activate(w)
                return w
            }
        }
        error("the window did not open")
    }

    /** Registers the window [start] waits for; it never asks the OS for key focus. */
    public fun attach(w: ComposeWindow) {
        w.isAutoRequestFocus = false
        main = w
    }

    // ---- threads and time ----

    public fun settle(ms: Long = 150) {
        Thread.sleep(ms)
        EventQueue.invokeAndWait { }
    }

    public fun <T> onEdt(block: () -> T): T {
        if (EventQueue.isDispatchThread()) return block()
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    /** Waits until [check] (run on the EDT) holds, up to [timeoutMs]; false if it never did. */
    public fun eventually(timeoutMs: Long = 2000, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (true) {
            if (onEdt(check)) return true
            if (System.currentTimeMillis() > end) return false
            settle(50)
        }
    }

    // ---- windows and focus ----

    /** The Compose windows and dialogs showing now, the newest first. */
    public fun composeWindows(): List<Window> = onEdt {
        Window.getWindows().filter { (it is ComposeWindow || it is ComposeDialog) && it.isShowing }.reversed()
    }

    /** The first showing [ComposeDialog] (waits up to [timeoutMs]). */
    public fun awaitDialog(timeoutMs: Long = 5000): ComposeDialog {
        var d: ComposeDialog? = null
        eventually(timeoutMs) { d = Window.getWindows().filterIsInstance<ComposeDialog>().firstOrNull { it.isShowing }; d != null }
        return d ?: error("no dialog opened")
    }

    /** The heavyweight component Compose draws into and takes input on. */
    public fun canvasOf(w: Window): Component = onEdt { firstHeavyweight(w) ?: w }

    private fun firstHeavyweight(c: Component): Component? {
        if (c !is Window && !c.isLightweight) return c
        if (c is Container) for (child in c.components) firstHeavyweight(child)?.let { return it }
        return null
    }

    /**
     * Activates [w] as the OS does after a click on it: native focus to its Compose canvas, then WINDOW_ACTIVATED
     * and WINDOW_GAINED_FOCUS (the window that had it first loses it). Never asks the OS.
     */
    public fun activate(w: Window) {
        val previous = activeWindow
        if (previous != null && previous !== w && onEdt { previous.isShowing }) {
            onEdt {
                val q = Toolkit.getDefaultToolkit().systemEventQueue
                q.postEvent(WindowEvent(previous, WindowEvent.WINDOW_LOST_FOCUS, w))
                q.postEvent(WindowEvent(previous, WindowEvent.WINDOW_DEACTIVATED, w))
            }
            settle(50)
        }
        onEdt {
            setPeerFocus(w, canvasOf(w))
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            q.postEvent(WindowEvent(w, WindowEvent.WINDOW_ACTIVATED, previous))
            q.postEvent(WindowEvent(w, WindowEvent.WINDOW_GAINED_FOCUS, previous))
        }
        activeWindow = w
        settle(250)
        onEdt { setPeerFocus(w, canvasOf(w)) }
        // AWT waits for the OS to answer each request for the focus, in order. One that was made by a window that has
        // closed since (a modal dialog) is never answered here, and would keep the focus from every window after it.
        repeat(5) {
            if (focusOwner() != null) return
            onEdt { Toolkit.getDefaultToolkit().systemEventQueue.postEvent(FocusEvent(canvasOf(w), FocusEvent.FOCUS_GAINED, false, null, FocusEvent.Cause.ACTIVATION)) }
            settle(100)
        }
    }

    /** As the OS reports when the focused window goes away. */
    public fun deactivate() {
        val w = activeWindow ?: return
        activeWindow = null
        onEdt {
            if (w.isShowing) {
                val q = Toolkit.getDefaultToolkit().systemEventQueue
                q.postEvent(WindowEvent(w, WindowEvent.WINDOW_LOST_FOCUS))
                q.postEvent(WindowEvent(w, WindowEvent.WINDOW_DEACTIVATED))
            }
        }
        settle(100)
        onEdt { setPeerFocus(null, null) }
    }

    private fun setPeerFocus(w: Window?, heavyweight: Component?) {
        val peer = Class.forName("sun.lwawt.LWKeyboardFocusManagerPeer")
        val inst = peer.getMethod("getInstance").invoke(null)
        peer.getMethod("setCurrentFocusedWindow", Window::class.java).invoke(inst, w)
        peer.getMethod("setCurrentFocusOwner", Component::class.java).invoke(inst, heavyweight)
    }

    public fun focusOwner(): Component? = onEdt { KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner }

    // ---- accessibility ----

    /** An element found in the accessibility tree: its window and its bounds on the screen. */
    public class Found(public val window: Window, public val name: String, public val screen: Rectangle, public val context: AccessibleContext)

    /** The first element (depth first, newest window first) whose name [matches]; null if none shows. */
    public fun find(matches: (String) -> Boolean): Found? = onEdt {
        for (w in Window.getWindows().filter { (it is ComposeWindow || it is ComposeDialog) && it.isShowing }.reversed()) {
            val ctx = search(w.accessibleContext, matches) ?: continue
            val comp = ctx.accessibleComponent ?: continue
            val at = runCatching { comp.locationOnScreen }.getOrNull() ?: continue
            return@onEdt Found(w, ctx.accessibleName, Rectangle(at.x, at.y, comp.size.width, comp.size.height), ctx)
        }
        null
    }

    /** Every element (all windows) whose name [matches]. */
    public fun findAll(matches: (String) -> Boolean): List<Found> = onEdt {
        val out = mutableListOf<Found>()
        for (w in Window.getWindows().filter { (it is ComposeWindow || it is ComposeDialog) && it.isShowing }.reversed()) {
            collect(w.accessibleContext, matches) { ctx ->
                val comp = ctx.accessibleComponent
                val at = comp?.let { runCatching { it.locationOnScreen }.getOrNull() }
                if (comp != null && at != null) out += Found(w, ctx.accessibleName, Rectangle(at.x, at.y, comp.size.width, comp.size.height), ctx)
            }
        }
        out
    }

    public fun find(name: String): Found? = find { n -> n == name }

    /** The element named [name] (exactly), waiting for it up to [timeoutMs]. */
    public fun await(name: String, timeoutMs: Long = 3000): Found = await(timeoutMs, name) { it == name }

    public fun await(timeoutMs: Long = 3000, what: String = "element", matches: (String) -> Boolean): Found {
        var f: Found? = null
        eventually(timeoutMs) { f = find(matches); f != null }
        return f ?: error("no $what in the accessibility tree")
    }

    private fun search(ctx: AccessibleContext, matches: (String) -> Boolean): AccessibleContext? {
        val n = ctx.accessibleName
        if (n != null && matches(n)) return ctx
        for (i in 0 until ctx.accessibleChildrenCount) {
            val child = ctx.getAccessibleChild(i)?.accessibleContext ?: continue
            search(child, matches)?.let { return it }
        }
        return null
    }

    private fun collect(ctx: AccessibleContext, matches: (String) -> Boolean, out: (AccessibleContext) -> Unit) {
        val n = ctx.accessibleName
        if (n != null && matches(n)) out(ctx)
        for (i in 0 until ctx.accessibleChildrenCount) {
            val child = ctx.getAccessibleChild(i)?.accessibleContext ?: continue
            collect(child, matches, out)
        }
    }

    /** [screen] in the coordinates of [w]'s canvas. */
    public fun toCanvas(w: Window, screen: Point): Point = onEdt {
        val o = canvasOf(w).locationOnScreen
        Point(screen.x - o.x, screen.y - o.y)
    }

    /** The centre of [f] in its window's canvas coordinates. */
    public fun centre(f: Found): Point = toCanvas(f.window, Point(f.screen.x + f.screen.width / 2, f.screen.y + f.screen.height / 2))

    // ---- pointer ----

    private fun buttonMask(button: Int) = when (button) {
        MouseEvent.BUTTON1 -> InputEvent.BUTTON1_DOWN_MASK
        MouseEvent.BUTTON2 -> InputEvent.BUTTON2_DOWN_MASK
        MouseEvent.BUTTON3 -> InputEvent.BUTTON3_DOWN_MASK
        else -> 0
    }

    /** Posts mouse events to [w]'s canvas and lets them settle. */
    public fun post(w: Window, vararg events: (Component) -> java.awt.AWTEvent, settleMs: Long = 120) {
        onEdt {
            val canvas = canvasOf(w)
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            events.forEach { q.postEvent(it(canvas)) }
        }
        settle(settleMs)
    }

    public fun move(w: Window, p: Point, mods: Int = 0) {
        val now = System.currentTimeMillis()
        post(w, { MouseEvent(it, MouseEvent.MOUSE_MOVED, now, mods, p.x, p.y, 0, false, MouseEvent.NOBUTTON) })
    }

    /** Leaves the canvas (hover ends). */
    public fun exit(w: Window, p: Point) {
        val now = System.currentTimeMillis()
        post(w, { MouseEvent(it, MouseEvent.MOUSE_EXITED, now, 0, p.x, p.y, 0, false, MouseEvent.NOBUTTON) })
    }

    /**
     * A click at [p] (canvas coordinates of [w]): moved, pressed, released, clicked, with [mods] (modifier masks)
     * held. [popupTrigger] marks the press as AWT's popup trigger (as macOS marks a Ctrl+click or a right click).
     */
    public fun click(w: Window, p: Point, mods: Int = 0, button: Int = MouseEvent.BUTTON1, count: Int = 1, popupTrigger: Boolean = false, settleMs: Long = 150) {
        val now = System.currentTimeMillis()
        val down = mods or buttonMask(button)
        post(
            w,
            { MouseEvent(it, MouseEvent.MOUSE_MOVED, now, mods, p.x, p.y, 0, false, MouseEvent.NOBUTTON) },
            { MouseEvent(it, MouseEvent.MOUSE_PRESSED, now, down, p.x, p.y, count, popupTrigger, button) },
            { MouseEvent(it, MouseEvent.MOUSE_RELEASED, now, mods, p.x, p.y, count, false, button) },
            { MouseEvent(it, MouseEvent.MOUSE_CLICKED, now, mods, p.x, p.y, count, false, button) },
            settleMs = settleMs,
        )
    }

    public fun click(f: Found, mods: Int = 0, button: Int = MouseEvent.BUTTON1, count: Int = 1): Unit = click(f.window, centre(f), mods, button, count)

    /** A double-click at [p]: a click with count 1, then one with count 2. */
    public fun doubleClick(w: Window, p: Point) {
        click(w, p, count = 1, settleMs = 30)
        click(w, p, count = 2)
    }

    /** A primary press at [from], drags through [steps] even steps to [to], and a release there. */
    public fun drag(w: Window, from: Point, to: Point, steps: Int = 6, mods: Int = 0) {
        val now = System.currentTimeMillis()
        post(
            w,
            { MouseEvent(it, MouseEvent.MOUSE_MOVED, now, mods, from.x, from.y, 0, false, MouseEvent.NOBUTTON) },
            { MouseEvent(it, MouseEvent.MOUSE_PRESSED, now, mods or InputEvent.BUTTON1_DOWN_MASK, from.x, from.y, 1, false, MouseEvent.BUTTON1) },
        )
        for (s in 1..steps) {
            val x = from.x + (to.x - from.x) * s / steps
            val y = from.y + (to.y - from.y) * s / steps
            post(w, { MouseEvent(it, MouseEvent.MOUSE_DRAGGED, now + s * 16, mods or InputEvent.BUTTON1_DOWN_MASK, x, y, 0, false, MouseEvent.NOBUTTON) }, settleMs = 40)
        }
        post(w, { MouseEvent(it, MouseEvent.MOUSE_RELEASED, now + steps * 16 + 16, mods, to.x, to.y, 1, false, MouseEvent.BUTTON1) })
    }

    /** A wheel turn of [rotation] units (positive: towards the user, content moves up) at [p]. */
    public fun wheel(w: Window, p: Point, rotation: Int, mods: Int = 0) {
        val now = System.currentTimeMillis()
        post(w, { MouseWheelEvent(it, MouseEvent.MOUSE_WHEEL, now, mods, p.x, p.y, 0, false, MouseWheelEvent.WHEEL_UNIT_SCROLL, 1, rotation) })
    }

    /** The cursor AWT shows over [w]'s canvas now. */
    public fun cursorOf(w: Window): Cursor = onEdt { canvasOf(w).cursor }

    // ---- keys ----

    /**
     * Posts a key press (and the typed [char], if any) and release to the focus owner, with [mods] (modifier
     * masks) held, as AWT reports a real key. Modifier keys themselves: use [modifierDown] and [modifierUp].
     */
    public fun key(code: Int, mods: Int = 0, char: Char = KeyEvent.CHAR_UNDEFINED, settleMs: Long = 120) {
        onEdt {
            val src: Component = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: activeWindow ?: window
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            val now = System.currentTimeMillis()
            q.postEvent(KeyEvent(src, KeyEvent.KEY_PRESSED, now, mods, code, char))
            if (char != KeyEvent.CHAR_UNDEFINED) q.postEvent(KeyEvent(src, KeyEvent.KEY_TYPED, now, mods, KeyEvent.VK_UNDEFINED, char))
            q.postEvent(KeyEvent(src, KeyEvent.KEY_RELEASED, now, mods, code, char))
        }
        settle(settleMs)
    }

    /** Types [text] as key presses (letters, digits, space and simple punctuation of a US layout). */
    public fun type(text: String) {
        for (ch in text) {
            val upper = ch.isLetter() && ch.isUpperCase()
            val code = when {
                ch.isLetter() -> KeyEvent.VK_A + (ch.lowercaseChar() - 'a')
                ch.isDigit() -> KeyEvent.VK_0 + (ch - '0')
                ch == ' ' -> KeyEvent.VK_SPACE
                ch == '.' -> KeyEvent.VK_PERIOD
                ch == ',' -> KeyEvent.VK_COMMA
                ch == '-' -> KeyEvent.VK_MINUS
                else -> KeyEvent.VK_UNDEFINED
            }
            key(code, if (upper) InputEvent.SHIFT_DOWN_MASK else 0, ch, settleMs = 60)
        }
        settle(100)
    }

    /** A modifier key ([code]: VK_ALT, VK_SHIFT, VK_CONTROL, VK_META) pressed alone (left), [mods] its mask. */
    public fun modifierDown(code: Int, mods: Int): Unit = postKey(KeyEvent.KEY_PRESSED, code, mods)

    /** The modifier key [code] released; [mods] what stays held (0 usually). */
    public fun modifierUp(code: Int, mods: Int = 0): Unit = postKey(KeyEvent.KEY_RELEASED, code, mods)

    private fun postKey(id: Int, code: Int, mods: Int) {
        onEdt {
            val src: Component = KeyboardFocusManager.getCurrentKeyboardFocusManager().focusOwner ?: activeWindow ?: window
            Toolkit.getDefaultToolkit().systemEventQueue.postEvent(
                KeyEvent(src, id, System.currentTimeMillis(), mods, code, KeyEvent.CHAR_UNDEFINED, KeyEvent.KEY_LOCATION_LEFT),
            )
        }
        settle(80)
    }

    // ---- end ----

    /** Leaves focus as the OS would, ends the application and disposes anything still open. Safe to call twice. */
    override fun close() {
        runCatching { deactivate() }
        open = false
        app?.join(5000)
        app = null
        // Anything the application did not close (a failure mid-way): dispose it here.
        onEdt {
            Window.getWindows().filter { it !in before && it.isDisplayable }.forEach { it.dispose() }
        }
        settle(100)
        if (log.isNotEmpty()) println(log)
    }

    public companion object {
        public val isMac: Boolean = System.getProperty("os.name").lowercase().startsWith("mac")

        /** The platform's primary shortcut modifier: Cmd on macOS, Ctrl elsewhere. */
        public val primaryMask: Int = if (isMac) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
    }
}

/**
 * A [BtWindow] for a [WindowTestHarness]: at ([x], [y]) dp, [size], never asking for key focus, handed to the
 * harness once it shows. Other parameters are [BtWindow]'s.
 */
@Composable
public fun TestBtWindow(
    h: WindowTestHarness,
    size: DpSize = DpSize(640.dp, 420.dp),
    title: String = "Window test",
    decoration: BtWindowDecoration = BtWindowDecoration.Auto,
    menuBar: List<MenuBarMenu> = emptyList(),
    menuBarState: MenuBarState = rememberMenuBarState(),
    x: Int = 80,
    y: Int = 80,
    onCloseRequest: () -> Unit = {},
    content: @Composable FrameWindowScope.() -> Unit,
) {
    var shown by remember { mutableStateOf(false) }
    BtWindow(
        onCloseRequest = onCloseRequest,
        state = rememberWindowState(position = WindowPosition(x.dp, y.dp), size = size),
        title = title,
        menuBar = menuBar,
        dark = false,
        decoration = decoration,
        visible = shown,
        menuBarState = menuBarState,
    ) {
        LaunchedEffect(Unit) {
            h.attach(window)
            shown = true
        }
        content()
    }
}
