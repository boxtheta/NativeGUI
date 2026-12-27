package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import org.junit.Assume.assumeFalse
import java.awt.Component
import java.awt.Container
import java.awt.EventQueue
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import javax.accessibility.AccessibleContext
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * [BtWindow] with `decoration = Custom` in a real, undecorated window (run by `./gradlew :components:windowTest`;
 * skipped headless). As in [OnScreenKeyboardWindowTest], input is posted to the AWT event queue as mouse events
 * at places read from the accessibility tree; no java.awt.Robot, and the window never asks for key focus.
 * Compose's edge resizer reads the pointer from MouseInfo, which posted events do not move, so resizing is
 * checked by its thickness only.
 */
class CustomFrameWindowTest {
    private var open by mutableStateOf(false)
    private var app: Thread? = null
    @Volatile private var window: ComposeWindow? = null
    private val closeRequests = java.util.concurrent.atomic.AtomicInteger()

    @AfterTest fun close() {
        open = false
        app?.join(5000)
        assertTrue(app?.isAlive != true, "the application ended")
        assertTrue(onEdt { Window.getWindows().none { it is ComposeWindow && it.isShowing } }, "no window left open")
    }

    private fun settle(ms: Long) {
        Thread.sleep(ms)
        EventQueue.invokeAndWait { }
    }

    private fun <T> onEdt(block: () -> T): T {
        var r: Result<T>? = null
        EventQueue.invokeAndWait { r = runCatching(block) }
        return r!!.getOrThrow()
    }

    private fun start(placement: WindowPlacement = WindowPlacement.Floating): ComposeWindow {
        open = true
        app = thread(name = "bt-window-test") {
            application(exitProcessOnExit = false) {
                if (open) {
                    var shown by remember { mutableStateOf(false) }
                    BtWindow(
                        onCloseRequest = { closeRequests.incrementAndGet() },
                        state = rememberWindowState(placement, position = WindowPosition(80.dp, 80.dp), size = DpSize(720.dp, 480.dp)),
                        title = "Frame test",
                        menuBar = listOf(MenuBarMenu("File", 'F', listOf(MenuBarItem.Action("Quit", {}, MenuShortcut(Key.Q))))),
                        dark = false,
                        decoration = BtWindowDecoration.Custom,
                        visible = shown,
                    ) {
                        LaunchedEffect(Unit) {
                            window.isAutoRequestFocus = false // do not take the keyboard from whoever uses the machine
                            this@CustomFrameWindowTest.window = window
                            shown = true
                        }
                        Box { }
                    }
                }
            }
        }
        repeat(50) {
            settle(100)
            val w = window
            if (w != null && onEdt { w.isShowing } && named(w, WindowText.CLOSE) != null) return w
        }
        error("the window did not open: ${window?.let { w -> onEdt { "showing ${w.isShowing}, close ${named(w, WindowText.CLOSE) != null}" } }}")
    }

    private fun firstHeavyweight(c: Component): Component? {
        if (c !is Window && !c.isLightweight) return c
        if (c is Container) for (child in c.components) firstHeavyweight(child)?.let { return it }
        return null
    }

    private fun find(ctx: AccessibleContext, name: String): AccessibleContext? {
        if (ctx.accessibleName == name) return ctx
        for (i in 0 until ctx.accessibleChildrenCount) {
            val child = ctx.getAccessibleChild(i)?.accessibleContext ?: continue
            find(child, name)?.let { return it }
        }
        return null
    }

    private fun named(w: ComposeWindow, name: String): AccessibleContext? = onEdt { find(w.accessibleContext, name) }

    private fun awaitNamed(w: ComposeWindow, name: String): AccessibleContext {
        repeat(30) {
            named(w, name)?.let { return it }
            settle(100)
        }
        error("no element named $name")
    }

    /** The centre of the element named [name], in the canvas's coordinates. */
    private fun centreOf(w: ComposeWindow, name: String): Point {
        val target = awaitNamed(w, name)
        return onEdt {
            val canvas = firstHeavyweight(w) ?: w
            val comp = assertNotNull(target.accessibleComponent, "$name has no bounds")
            val at = comp.locationOnScreen
            val origin = canvas.locationOnScreen
            Point(at.x - origin.x + comp.size.width / 2, at.y - origin.y + comp.size.height / 2)
        }
    }

    /** A free point of the title bar: the middle of its height, a third of the way across. */
    private fun barPoint(w: ComposeWindow): Point {
        val close = centreOf(w, WindowText.CLOSE)
        return Point(onEdt { w.width } / 3, close.y)
    }

    private fun post(w: ComposeWindow, vararg events: (Component) -> MouseEvent) {
        onEdt {
            val canvas = firstHeavyweight(w) ?: w
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            events.forEach { q.postEvent(it(canvas)) }
        }
        settle(150)
    }

    private fun click(w: ComposeWindow, p: Point, count: Int = 1) {
        val now = System.currentTimeMillis()
        post(
            w,
            { MouseEvent(it, MouseEvent.MOUSE_MOVED, now, 0, p.x, p.y, 0, false, MouseEvent.NOBUTTON) },
            { MouseEvent(it, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, p.x, p.y, count, false, MouseEvent.BUTTON1) },
            { MouseEvent(it, MouseEvent.MOUSE_RELEASED, now, 0, p.x, p.y, count, false, MouseEvent.BUTTON1) },
            { MouseEvent(it, MouseEvent.MOUSE_CLICKED, now, 0, p.x, p.y, count, false, MouseEvent.BUTTON1) },
        )
    }

    private fun press(w: ComposeWindow, name: String) = click(w, centreOf(w, name))

    /** Waits until [check] holds, up to two seconds (window-manager changes are asynchronous). */
    private fun eventually(check: () -> Boolean): Boolean {
        repeat(20) {
            if (onEdt(check)) return true
            settle(100)
        }
        return false
    }

    @Test fun theWindowIsUndecoratedBorderedAndResizableAtItsEdges() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start()
        onEdt {
            assertTrue(w.isUndecorated)
            assertTrue(w.isResizable)
            assertEquals("Frame test", w.title)
            assertTrue(w.undecoratedResizerThickness > 0.dp, "Compose's edge resizer is on")
            assertTrue(w.minimumSize.width >= 480 && w.minimumSize.height >= 320, "minimum size ${w.minimumSize}")
        }
        assertNotNull(named(w, WindowText.MINIMIZE))
        assertNotNull(named(w, WindowText.MAXIMIZE))
        assertNotNull(named(w, "File"))
    }

    @Test fun aDragOnTheTitleBarMovesTheWindow() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start()
        val before = onEdt { w.location }
        drag(w, before)
        assertTrue(eventually { abs(w.x - (before.x + 60)) <= 2 && abs(w.y - (before.y + 30)) <= 2 }, "moved by (60, 30): from $before to ${onEdt { w.location }}")
    }

    /** Nobody has seen it smaller, so the size it gets is the one the application opened it with. */
    @Test fun aWindowThatOpensMaximisedIsRestoredByADragInItsOwnSize() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start(WindowPlacement.Maximized)
        assertTrue(eventually { w.width > 720 + 100 }, "maximised: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.RESTORE)
        drag(w, onEdt { w.location })
        assertTrue(eventually { w.width == 720 && w.height == 480 }, "restored: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.MAXIMIZE)
    }

    /** Drags the title bar of [w], which is at [before], by (60, 30). */
    private fun drag(w: ComposeWindow, before: Point) {
        val p = barPoint(w)
        val now = System.currentTimeMillis()
        post(
            w,
            { MouseEvent(it, MouseEvent.MOUSE_MOVED, now, 0, p.x, p.y, 0, false, MouseEvent.NOBUTTON) },
            { MouseEvent(it, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, p.x, p.y, 1, false, MouseEvent.BUTTON1) },
        )
        // Each drag event is relative to the canvas where the window now is, as the OS would report it.
        for (step in 1..6) {
            val origin = onEdt { (firstHeavyweight(w) ?: w).locationOnScreen }
            val screen = Point(before.x + p.x + 10 * step, before.y + p.y + 5 * step)
            post(w, { MouseEvent(it, MouseEvent.MOUSE_DRAGGED, now + step, InputEvent.BUTTON1_DOWN_MASK, screen.x - origin.x, screen.y - origin.y, 0, false, MouseEvent.NOBUTTON) })
        }
        val origin = onEdt { (firstHeavyweight(w) ?: w).locationOnScreen }
        post(w, { MouseEvent(it, MouseEvent.MOUSE_RELEASED, now + 10, 0, before.x + p.x + 60 - origin.x, before.y + p.y + 30 - origin.y, 1, false, MouseEvent.BUTTON1) })
    }

    @Test fun maximiseAndRestoreChangeTheFrameAndTheButton() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start()
        val normal = onEdt { Rectangle(w.bounds) }
        press(w, WindowText.MAXIMIZE)
        assertTrue(eventually { w.extendedState and Frame.MAXIMIZED_BOTH == Frame.MAXIMIZED_BOTH || w.width > normal.width + 100 }, "maximised: ${onEdt { w.bounds }}")
        val work = onEdt { AwtWindowControls.workArea(w.graphicsConfiguration, relative = false) }
        assertTrue(eventually { abs(w.width - work.width) <= 2 && abs(w.height - work.height) <= 2 }, "fills the work area $work: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.RESTORE) // the button now restores
        assertTrue(eventually { w.undecoratedResizerThickness == 0.dp }, "no edge resizer while maximised")
        onEdt { assertTrue(w.isUndecorated, "still undecorated after the resizer changed") }
        press(w, WindowText.RESTORE)
        assertTrue(eventually { w.bounds == normal }, "restored to $normal: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.MAXIMIZE)
        assertTrue(eventually { w.undecoratedResizerThickness > 0.dp })
    }

    /** As an application does that keeps its window's place: no window state event says that the window is maximised then. */
    @Test fun aWindowThatOpensMaximisedIsRestoredByItsButton() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start(WindowPlacement.Maximized)
        assertTrue(eventually { w.width > 720 + 100 }, "maximised: ${onEdt { w.bounds }}")
        assertNotNull(awaitNamed(w, WindowText.RESTORE))
        press(w, WindowText.RESTORE)
        assertTrue(eventually { w.width == 720 && w.height == 480 }, "restored: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.MAXIMIZE)
        press(w, WindowText.MAXIMIZE)
        assertTrue(eventually { w.width > 720 + 100 }, "maximised again: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.RESTORE)
    }

    @Test fun aDoubleClickOnTheTitleBarTogglesMaximise() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start()
        val normal = onEdt { Rectangle(w.bounds) }
        val p = barPoint(w)
        click(w, p, 1)
        click(w, p, 2)
        assertTrue(eventually { w.width > normal.width + 100 }, "maximised: ${onEdt { w.bounds }}")
        awaitNamed(w, WindowText.RESTORE)
        val q = barPoint(w)
        click(w, q, 1)
        click(w, q, 2)
        assertTrue(eventually { w.bounds == normal }, "restored to $normal: ${onEdt { w.bounds }}")
    }

    @Test fun closeAsksTheApplication() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start()
        press(w, WindowText.CLOSE)
        assertTrue(eventually { closeRequests.get() == 1 }, "onCloseRequest called")
        onEdt { assertTrue(w.isShowing, "the application decides: still open") }
    }

    /** Records what minimise does on this platform; a borderless macOS window cannot miniaturise itself. */
    @Test fun minimiseIconifiesWhereThePlatformCan() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val w = start()
        val supported = Toolkit.getDefaultToolkit().isFrameStateSupported(Frame.ICONIFIED)
        press(w, WindowText.MINIMIZE)
        val iconified = eventually { w.extendedState and Frame.ICONIFIED != 0 }
        println("bt-window-test: minimise on ${System.getProperty("os.name")}: frame state supported $supported, iconified $iconified")
        if (iconified) onEdt { w.extendedState = Frame.NORMAL }
        settle(300)
    }
}
