package org.boxtheta.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.awt.ComposeWindow
import org.boxtheta.ui.theme.BtTheme
import org.junit.Assume.assumeFalse
import java.awt.Component
import java.awt.Container
import java.awt.EventQueue
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.InputEvent
import java.awt.event.MouseEvent
import java.awt.event.WindowEvent
import javax.accessibility.Accessible
import javax.accessibility.AccessibleContext
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The keyboard windows in a real window (run by `./gradlew :components:windowTest`; skipped headless). Input is
 * posted to the AWT event queue as mouse events at the keys' places, which are read from the dialog's
 * accessibility tree (Compose's semantics as AWT sees them); no java.awt.Robot. Mouse events need no key focus,
 * so unlike the terminal's WindowHarness this plays no part of the OS's focus handling.
 */
class OnScreenKeyboardWindowTest {
    private var window: ComposeWindow? = null

    @AfterTest fun close() {
        window?.let { w -> EventQueue.invokeAndWait { w.dispose() } }
        settle(200)
        assertTrue(onEdt { Window.getWindows().none { it is ComposeDialog && it.isShowing } }, "no keyboard window left open")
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

    /** Opens a main window whose content shows a [NumericKeypadWindow] while its `open` state is true. */
    private fun openMain(onConfirm: (Double?) -> Unit, onCancel: () -> Unit): ComposeWindow = openMain { close ->
        NumericKeypadWindow(
            open = true,
            title = "Measured voltage 1",
            value = 0.0,
            onConfirm = { close(); onConfirm(it) },
            onCancel = { close(); onCancel() },
        )
    }

    /** Opens a main window whose content shows [keyboard] until it calls `close`. */
    private fun openMain(keyboard: @androidx.compose.runtime.Composable (close: () -> Unit) -> Unit): ComposeWindow {
        var open by mutableStateOf(true)
        val w = onEdt {
            ComposeWindow().apply {
                title = "Owner"
                isAutoRequestFocus = false // do not take the keyboard from whoever uses the machine
                setContent {
                    BtTheme(dark = false) {
                        if (open) keyboard { open = false }
                    }
                }
                setSize(900, 700)
                setLocation(60, 60)
                isVisible = true
            }
        }
        window = w
        return w
    }

    private fun awaitDialog(): ComposeDialog {
        repeat(50) {
            settle(100)
            onEdt { Window.getWindows().filterIsInstance<ComposeDialog>().firstOrNull { it.isShowing } }?.let { return it }
        }
        error("the keyboard window did not open")
    }

    private fun firstHeavyweight(c: Component): Component? {
        if (c !is Window && !c.isLightweight) return c
        if (c is Container) for (child in c.components) firstHeavyweight(child)?.let { return it }
        return null
    }

    /** The accessible named [name] under [ctx] (depth first). */
    private fun find(ctx: AccessibleContext, name: String): AccessibleContext? {
        if (ctx.accessibleName == name) return ctx
        for (i in 0 until ctx.accessibleChildrenCount) {
            val child = ctx.getAccessibleChild(i)?.accessibleContext ?: continue
            find(child, name)?.let { return it }
        }
        return null
    }

    /** A primary click, as press, release and click events, at the centre of the element named [name]. */
    private fun press(dialog: ComposeDialog, name: String) {
        // While the keyboard's text field has focus, Compose's macOS accessibility (AccessibleFocusHelper) answers
        // for the canvas with that one field now and then, so a lookup can miss the keys (it failed every run once
        // the OS gave the keyboard window key focus). Retry, and keep the element once found.
        var found: AccessibleContext? = null
        for (attempt in 0 until 25) {
            found = onEdt { find(dialog.accessibleContext, name) }
            if (found != null) break
            settle(200)
        }
        onEdt {
            val canvas = firstHeavyweight(dialog) ?: dialog
            val target = assertNotNull(found, "no element named $name")
            val comp = assertNotNull(target.accessibleComponent, "$name has no bounds")
            val at = comp.locationOnScreen
            val size = comp.size
            val origin = canvas.locationOnScreen
            val p = Point(at.x - origin.x + size.width / 2, at.y - origin.y + size.height / 2)
            val q = Toolkit.getDefaultToolkit().systemEventQueue
            val now = System.currentTimeMillis()
            q.postEvent(MouseEvent(canvas, MouseEvent.MOUSE_MOVED, now, 0, p.x, p.y, 0, false, MouseEvent.NOBUTTON))
            q.postEvent(MouseEvent(canvas, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, p.x, p.y, 1, false, MouseEvent.BUTTON1))
            q.postEvent(MouseEvent(canvas, MouseEvent.MOUSE_RELEASED, now, 0, p.x, p.y, 1, false, MouseEvent.BUTTON1))
            q.postEvent(MouseEvent(canvas, MouseEvent.MOUSE_CLICKED, now, 0, p.x, p.y, 1, false, MouseEvent.BUTTON1))
        }
        settle(150)
    }

    @Test fun keysTypedByPointerAreConfirmedAndTheWindowCloses() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val results = mutableListOf<Double?>()
        var cancels = 0
        val main = openMain(onConfirm = { results += it }, onCancel = { cancels++ })
        val dialog = awaitDialog()
        onEdt {
            assertEquals("Measured voltage 1", dialog.title)
            assertSame(main, dialog.owner, "owned by the calling window, so it stays above it")
            assertFalse(dialog.isResizable)
            // BtDialogWindow: the native frame on macOS, BoxTheta's own title bar on Windows and Linux.
            assertEquals(BtWindowDecoration.Auto.resolve() == BtWindowDecoration.Custom, dialog.isUndecorated)
            assertFalse(dialog.isModal, "the keyboard must not block its owner window")
            val gap = main.y + main.height - (dialog.y + dialog.height)
            assertTrue(gap in 0..40, "at the owner's bottom: dialog ${dialog.bounds}, owner ${main.bounds}")
            assertTrue(kotlin.math.abs(dialog.x + dialog.width / 2 - (main.x + main.width / 2)) <= 2, "centred on the owner")
        }
        for (k in listOf("1", "Decimal point", "2", "Exponent e", "Minus", "3")) press(dialog, k)
        press(dialog, OnScreenKeyboardPanelSpec.USE_VALUE)
        settle(300)
        assertEquals(listOf<Double?>(0.0012), results)
        assertEquals(0, cancels)
        assertFalse(onEdt { dialog.isShowing }, "closed after confirm")
    }

    @Test fun aPasswordWindowStartsMaskedAndShowTogglesIt() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val results = mutableListOf<String>()
        var cancels = 0
        openMain { close ->
            TextKeyboardWindow(
                open = true,
                title = "Service password",
                value = "",
                onConfirm = { close(); results += it },
                onCancel = { close(); cancels++ },
                options = TextEntryOptions(password = true),
            )
        }
        val dialog = awaitDialog()
        // The accessibility tree fills in over the first frames: wait for the keys.
        fun named(name: String): AccessibleContext? {
            repeat(30) {
                onEdt { find(dialog.accessibleContext, name) }?.let { return it }
                settle(100)
            }
            return null
        }
        assertNotNull(named("Use text"))
        assertNotNull(named("Show password"), "starts masked: the key offers Show")
        for (k in listOf("a", "b", "Show password")) press(dialog, k)
        assertNotNull(named("Hide password"), "shown after Show")
        press(dialog, "Hide password")
        assertNotNull(named("Show password"), "masked again after Hide")
        press(dialog, OnScreenKeyboardPanelSpec.USE_TEXT)
        settle(300)
        assertEquals(listOf("ab"), results)
        assertEquals(0, cancels)
        assertFalse(onEdt { dialog.isShowing }, "closed after confirm")
    }

    @Test fun closingTheWindowCancels() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val results = mutableListOf<Double?>()
        var cancels = 0
        openMain(onConfirm = { results += it }, onCancel = { cancels++ })
        val dialog = awaitDialog()
        press(dialog, "7")
        onEdt { Toolkit.getDefaultToolkit().systemEventQueue.postEvent(WindowEvent(dialog, WindowEvent.WINDOW_CLOSING)) }
        settle(300)
        assertEquals(1, cancels)
        assertTrue(results.isEmpty())
        assertFalse(onEdt { dialog.isShowing })
    }
}
