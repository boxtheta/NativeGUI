package org.boxtheta.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.Alignment
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.boxtheta.ui.components.Dialog
import org.boxtheta.ui.components.Menu
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.components.Tooltip
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeBox
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.BtSceneRoot
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtText
import org.junit.Assume.assumeFalse
import java.awt.Component
import java.awt.GraphicsEnvironment
import java.awt.Rectangle
import java.awt.Window
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Measurements of the Swing screen inside Compose, in a real window (run by `:terminal:windowTest` with
 * `compose.interop.blending=true`, and by `:terminal:windowTestNoBlending` without it). They record what happens rather than
 * assert a wish: the results go to the test log and `build/window-test/interop-<mode>.txt`.
 */
class InteropWindowTest {
    private val blending = System.getProperty("compose.interop.blending").toBoolean()
    private val mode = if (blending) "blending" else "default"
    private val outDir = File(System.getProperty("boxtheta.windowTest.out") ?: "build/window-test").also { it.mkdirs() }
    private val report = StringBuilder()

    private fun note(line: String) {
        report.appendLine(line)
        println("interop[$mode]: $line")
    }

    private fun save(name: String) {
        File(outDir, "interop-$mode-$name.txt").writeText(report.toString())
    }

    private val light = BtColorTokens.light
    private fun argb(c: Color) = java.awt.Color(c.red, c.green, c.blue).rgb and 0xffffff

    private fun near(a: Int, b: Int, tol: Int = 6) =
        abs(((a shr 16) and 255) - ((b shr 16) and 255)) <= tol &&
            abs(((a shr 8) and 255) - ((b shr 8) and 255)) <= tol &&
            abs((a and 255) - (b and 255)) <= tol

    private fun hex(c: Int) = "#%06x".format(c and 0xffffff)

    /** The Swing group SwingPanel adds to the window for [panel] (the interop container's child holding it). */
    private fun interopGroup(panel: Component): Component =
        generateSequence(panel) { it.parent }.firstOrNull { it.javaClass.simpleName == "SwingInteropViewGroup" } ?: panel

    /**
     * (a) Does the Swing screen draw over Compose overlays (Menu list, Tooltip, Dialog) placed over it?
     * Screen pixels (java.awt.Robot) inside each overlay where it overlaps the screen are compared with the
     * overlay's colour and the screen's background; the component structure is recorded too.
     */
    @Test
    fun overlaysOverTheSwingScreen() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val probes = ProbeRecorder()
        lateinit var state: TerminalState
        var dialog by mutableStateOf(false)
        val windowsBefore = Window.getWindows().count { it.isShowing }
        val h = WindowHarness("terminal overlays ($mode)", 900, 640) {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                BtSceneRoot(dark = false) {
                    state = rememberTerminalState()
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp)) {
                            Terminal(null, title = "overlays", height = 480.dp, state = state)
                            // A magenta block outside the terminal: shows whether screen capture sees this window.
                            Box(Modifier.padding(top = 8.dp).size(60.dp, 30.dp).background(Color(0xFFFF00FF)))
                        }
                        // A Menu whose trigger sits on the header (Compose) and whose list opens over the screen.
                        Box(Modifier.offset(x = 60.dp, y = 18.dp)) {
                            Menu("Actions", (1..6).map { MenuItem.Action("a$it", "Action $it") }, open = true)
                        }
                        // A Tooltip opening downwards from an anchor at the header's bottom edge, onto the screen.
                        Box(Modifier.offset(x = 520.dp, y = 30.dp)) {
                            Tooltip("Tooltip over the screen", open = true, side = org.boxtheta.ui.components.TooltipSide.Bottom) {
                                Box(Modifier.size(24.dp).focusable())
                            }
                        }
                        Dialog("Dialog over the screen", open = dialog) { BtText("The dialog card overlaps the terminal screen.") }
                    }
                }
            }
        }
        try {
            state.write("\u001b[2J" + (1..30).joinToString("\r\n") { "screen row $it ".repeat(6) })
            h.settle(800)
            val panel = state.controller!!.widget.panel
            val group = h.onEdt { interopGroup(panel) }
            note("compose.layers.type=${System.getProperty("compose.layers.type") ?: "(default)"}, compose.interop.blending=$blending")
            note("windows showing: before ${windowsBefore}, with Menu + Tooltip open ${Window.getWindows().count { it.isShowing }}")
            h.onEdt {
                note("ancestors of the JediTerm panel: " + generateSequence<Component>(panel) { it.parent }.joinToString(" < ") { "${it.javaClass.name.substringAfterLast('.')}${it.bounds.let { b -> "[${b.x},${b.y} ${b.width}x${b.height}]" }}" })
                val parent = group.parent
                val order = parent.components.mapIndexed { i, c -> "$i:${c.javaClass.simpleName}${if (c === group) "(terminal)" else ""}" }
                note("interop group parent ${parent.javaClass.name}; children by z-order (0 = front): $order")
            }

            val sunken = argb(light.surfaceSunken)
            val capture = h.captureScreen()
            val captureWorks = capture != null && (0 until capture.height step 2).any { y -> (0 until capture.width step 2).any { x -> (capture.getRGB(x, y) and 0xffffff) == 0xff00ff } }
            note("screen capture sees the window: $captureWorks" + if (capture == null) " (Robot capture refused)" else "")
            capture?.let { ImageIO.write(it, "png", File(outDir, "interop-$mode-overlays.png")) }

            fun sample(what: String, box: ProbeBox?, overlayColour: Int) {
                if (box == null) { note("$what: no probe box (not shown)"); return }
                val screenBox = probes.boxes().first { it.cls == "bt-term-screen" }
                // A point inside the overlay that is also inside the screen area, away from text.
                val x = (box.x + 6).coerceIn(screenBox.x + 1, screenBox.x + screenBox.w - 2)
                val y = (maxOf(box.y, screenBox.y) + minOf(box.y + box.h, screenBox.y + screenBox.h)) / 2
                val inScreen = y > screenBox.y && y < screenBox.y + screenBox.h && x > box.x && x < box.x + box.w
                if (!inScreen) { note("$what: does not overlap the screen area (box $box)"); return }
                if (capture == null || !captureWorks) { note("$what overlaps the screen at ($x, $y); no usable capture to tell which is on top"); return }
                val px = capture.getRGB(x.toInt(), y.toInt()) and 0xffffff
                val verdict = when {
                    near(px, overlayColour) -> "the OVERLAY is drawn on top"
                    near(px, sunken) -> "the SWING SCREEN is drawn on top (overlay hidden there)"
                    else -> "neither colour (${hex(px)})"
                }
                note("$what at ($x, $y): pixel ${hex(px)}, overlay ${hex(overlayColour)}, screen ${hex(sunken)} → $verdict")
            }

            val boxes = probes.boxes()
            sample("Menu list", boxes.firstOrNull { it.cls == "bt-menu-list" }, argb(light.surfaceRaised))
            sample("Tooltip", boxes.firstOrNull { it.cls == "bt-tip" }, argb(light.ink))

            h.onEdt { dialog = true }
            h.settle(800)
            val capture2 = h.captureScreen()
            capture2?.let { ImageIO.write(it, "png", File(outDir, "interop-$mode-dialog.png")) }
            val dialogBox = probes.boxes().firstOrNull { it.cls == "bt-dialog" }
            if (dialogBox != null && capture2 != null && captureWorks) {
                val x = (dialogBox.x + dialogBox.w / 2).toInt()
                val y = (dialogBox.y + dialogBox.h - 6).toInt()
                val px = capture2.getRGB(x, y) and 0xffffff
                val card = argb(light.surfaceRaised)
                val cardAlt = argb(light.surface)
                note("Dialog card at ($x, $y): pixel ${hex(px)}, card ${hex(card)}/${hex(cardAlt)}, screen ${hex(sunken)} → " + when {
                    near(px, card) || near(px, cardAlt) -> "the OVERLAY is drawn on top"
                    near(px, sunken) -> "the SWING SCREEN is drawn on top"
                    else -> "neither colour (scrim over the screen?)"
                })
            } else {
                note("Dialog: box $dialogBox; no usable capture to tell which is on top")
            }
        } finally {
            save("overlays")
            h.close()
        }
    }

    /** (b) The screen inside a clipping box and inside a scrolled column: where Swing draws. */
    @Test
    fun clippedAndScrolledContainers() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val probes = ProbeRecorder()
        lateinit var clipped: TerminalState
        lateinit var scrolled: TerminalState
        val scroll = androidx.compose.foundation.ScrollState(0)
        val h = WindowHarness("terminal clipping ($mode)", 900, 640) {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                BtSceneRoot(dark = false) {
                    clipped = rememberTerminalState()
                    scrolled = rememberTerminalState()
                    Column(Modifier.padding(16.dp)) {
                        // 400 × 150 clip around a 700 × 300 terminal.
                        Box(Modifier.size(400.dp, 150.dp).clipToBounds()) {
                            Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredWidth(700.dp)) {
                                Terminal(null, title = "clipped", height = 300.dp, state = clipped)
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        // A 250 px viewport scrolled by 150 px over a 100 px spacer and a 300 px terminal.
                        Column(Modifier.size(700.dp, 250.dp).verticalScroll(scroll)) {
                            Spacer(Modifier.height(100.dp))
                            Terminal(null, title = "scrolled", height = 300.dp, state = scrolled)
                        }
                    }
                }
            }
        }
        try {
            h.settle(500)
            val density = h.onEdt { h.window.graphicsConfiguration.defaultTransform.scaleY }
            h.onEdt { runBlocking { scroll.scrollTo((150 * density).toInt()) } } // ScrollState counts pixels
            h.settle(500)
            fun report(name: String, state: TerminalState) = h.onEdt {
                val panel = state.controller!!.widget.panel
                val group = interopGroup(panel)
                val g = SwingUtilities.convertRectangle(group.parent, group.bounds, h.window.contentPane)
                val p = SwingUtilities.convertRectangle(panel.parent, panel.bounds, h.window.contentPane)
                note("$name: Swing group (what Swing may draw into) $g, visible=${group.isVisible}; JediTerm panel $p")
                g
            }
            clipped.write((1..20).joinToString("\r\n") { "clipped row $it ".repeat(8) })
            scrolled.write((1..20).joinToString("\r\n") { "scrolled row $it ".repeat(8) })
            h.settle(400)
            val c = report("clipped (400×150 clip at 16,16; terminal 700×343)", clipped)
            assertTrue(c.x + c.width <= 416 && c.y + c.height <= 166, "Swing is clipped to the clip box: $c")
            val s = report("scrolled (viewport 700×250 at 16,190; scrolled by 150)", scrolled)
            assertTrue(s.y >= 190 && s.y + s.height <= 190 + 250, "Swing is clipped to the scroll viewport: $s")
            h.captureScreen()?.let { ImageIO.write(it, "png", File(outDir, "interop-$mode-clipping.png")) }
            note("rounded corners: Compose clips the Swing group to a rectangle (bounding box); a rounded clip is not applied to Swing")
        } finally {
            save("clipping")
            h.close()
        }
    }

    /** (c) What one terminal costs: time to show it and the threads it adds, and that they go when it does. */
    @Test
    fun startUpCostAndThreads() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        var count by mutableIntStateOf(0)
        val states = mutableListOf<TerminalState>()
        val h = WindowHarness("terminal cost ($mode)", 900, 640) {
            BtSceneRoot(dark = false) {
                Column(Modifier.padding(16.dp)) {
                    repeat(count) { i ->
                        val s = rememberTerminalState()
                        if (states.size <= i) states += s
                        Terminal(remember { TerminalTransports.loopback() }, title = "t$i", height = 120.dp, state = s)
                    }
                }
            }
        }
        fun threads() = Thread.getAllStackTraces().keys.filter { it.isAlive }
        try {
            h.settle(500)
            val base = threads().map { it.name }.toSet()
            for (n in 1..2) {
                val t0 = System.nanoTime()
                h.onEdt { count = n }
                eventually("terminal $n shown", 10_000) {
                    h.onEdt { states.size >= n && states[n - 1].controller?.widget?.panel?.isShowing == true && states[n - 1].status == TerminalStatus.Open }
                }
                val ms = (System.nanoTime() - t0) / 1e6
                h.settle(300)
                val added = threads().map { it.name }.filter { it !in base }
                note("terminal $n: shown, connected (loopback) after %.0f ms; threads added since none: ${added.size} ${added.sorted()}".format(ms))
            }
            h.onEdt { count = 0 }
            h.settle(500)
            eventually("JediTerm threads stop", 5000) { threads().none { it.name.startsWith("JediTerm") } }
            val left = threads().map { it.name }.filter { it !in base }
            note("after removing both: threads left beyond the start: ${left.sorted()}")
        } finally {
            save("cost")
            h.close()
        }
    }

    /**
     * (d) The costs of the mode, measured: with a Menu open over the screen, does the screen still repaint on
     * output (and the Menu stay above it); where does a click on a Menu item go where the item covers the screen
     * (sent where macOS would send it: to the component whose AWT peer is under the point,
     * `LWWindowPeer.findPeerAt`); does selecting text by mouse still work; how long does a window resize take to
     * reach the terminal, and is the screen ever blank or black just after it?
     */
    @Test
    fun outputInputAndResizeWithAnOverlay() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        val probes = ProbeRecorder()
        lateinit var state: TerminalState
        var menuOpen by mutableStateOf(true)
        val selected = java.util.concurrent.atomic.AtomicReference<String?>(null)
        val h = WindowHarness("terminal input ($mode)", 900, 640) {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                BtSceneRoot(dark = false) {
                    state = rememberTerminalState()
                    Box(Modifier.fillMaxSize()) {
                        Column(Modifier.padding(16.dp)) { Terminal(null, title = "input", height = 480.dp, state = state) }
                        Box(Modifier.offset(x = 60.dp, y = 18.dp)) {
                            Menu("Actions", (1..6).map { MenuItem.Action("a$it", "Action $it") }, open = menuOpen, onSelect = { selected.set(it) })
                        }
                    }
                }
            }
        }
        try {
            state.write("\u001b[2J\u001b[H")
            h.settle(800)
            val panel = state.controller!!.widget.panel
            val sunken = argb(light.surfaceSunken)
            val screen = probes.boxes().first { it.cls == "bt-term-screen" }
            val list = probes.boxes().firstOrNull { it.cls == "bt-menu-list" }
            if (list == null) { note("input: no Menu list probe"); return }
            // A strip of the screen right of the Menu list, and a point of the list over the screen.
            val strip = Rectangle((list.x + list.w + 40).toInt(), (screen.y + 20).toInt(), 200, (screen.h / 2).toInt())
            val menuPoint = java.awt.Point((list.x + 6).toInt(), ((list.y + minOf(list.y + list.h, screen.y + screen.h)) / 2).toInt())
            fun inkIn(img: BufferedImage, r: Rectangle) = (r.y until r.y + r.height).sumOf { y -> (r.x until r.x + r.width).count { x -> !near(img.getRGB(x, y) and 0xffffff, sunken) } }

            // 1. Output while the Menu is open.
            val before = h.captureScreen()
            if (before == null) { note("input: no screen capture"); return }
            val t0 = System.nanoTime()
            state.write((1..30).joinToString("\r\n") { "output row $it ".repeat(8) })
            var after: BufferedImage? = null
            var repaintMs = -1.0
            while ((System.nanoTime() - t0) / 1e6 < 2000) {
                after = h.captureScreen() ?: break
                if (inkIn(after, strip) > 50) { repaintMs = (System.nanoTime() - t0) / 1e6; break }
            }
            val menuPx = after?.getRGB(menuPoint.x, menuPoint.y)?.and(0xffffff)
            note("output with the Menu open: screen strip ink pixels ${inkIn(before, strip)} → ${after?.let { inkIn(it, strip) }}" +
                (if (repaintMs >= 0) " (repainted, seen after %.0f ms incl. capture)".format(repaintMs) else " (NOT repainted within 2 s)") +
                "; Menu pixel at $menuPoint ${menuPx?.let { hex(it) }} → " +
                if (menuPx != null && near(menuPx, argb(light.surfaceRaised))) "Menu still on top" else "Menu NOT on top")
            after?.let { ImageIO.write(it, "png", File(outDir, "interop-$mode-output-under-menu.png")) }

            // 2. A click on a Menu item where it covers the screen.
            val item = probes.boxes().filter { it.cls == "bt-menu-item" }.firstOrNull { it.y > screen.y + 4 && it.y + it.h < screen.y + screen.h }
            if (item != null) {
                val p = java.awt.Point((item.x + item.w / 2).toInt(), (item.y + item.h / 2).toInt())
                val (hitTarget, pt) = h.onEdt {
                    val inWindow = SwingUtilities.convertPoint(h.window.contentPane, p, h.window)
                    val accessor = Class.forName("sun.awt.AWTAccessor").getMethod("getComponentAccessor").invoke(null)
                    val windowPeer = Class.forName("sun.awt.AWTAccessor\$ComponentAccessor").getMethod("getPeer", Component::class.java).invoke(accessor, h.window)
                    // LWWindowPeer.notifyMouseEvent: the target is findPeerAt(window bounds + point), in parent coordinates.
                    val hit = Class.forName("sun.lwawt.LWContainerPeer").getDeclaredMethod("findPeerAt", Int::class.java, Int::class.java)
                        .also { it.isAccessible = true }.invoke(windowPeer, h.window.x + inWindow.x, h.window.y + inWindow.y)
                    val t = (hit?.let { Class.forName("sun.lwawt.LWComponentPeer").getMethod("getTarget").invoke(it) } as? Component) ?: h.window
                    t to SwingUtilities.convertPoint(h.window, inWindow, t)
                }
                val got = java.util.Collections.synchronizedList(mutableListOf<String>())
                val listener = java.awt.event.AWTEventListener { e -> if (e.id == java.awt.event.MouseEvent.MOUSE_PRESSED) got += (e.source as Component).javaClass.simpleName }
                h.onEdt { java.awt.Toolkit.getDefaultToolkit().addAWTEventListener(listener, java.awt.AWTEvent.MOUSE_EVENT_MASK) }
                h.click(hitTarget, pt.x, pt.y)
                h.onEdt { java.awt.Toolkit.getDefaultToolkit().removeAWTEventListener(listener) }
                val target = hitTarget.javaClass.simpleName.ifEmpty { hitTarget.javaClass.name }
                // For comparison: the same lookup on the header (Compose only, no Swing under it).
                val header = h.onEdt {
                    val inWindow = SwingUtilities.convertPoint(h.window.contentPane, java.awt.Point((screen.x + screen.w / 2).toInt(), (screen.y - 20).toInt()), h.window)
                    val accessor = Class.forName("sun.awt.AWTAccessor").getMethod("getComponentAccessor").invoke(null)
                    val windowPeer = Class.forName("sun.awt.AWTAccessor\$ComponentAccessor").getMethod("getPeer", Component::class.java).invoke(accessor, h.window)
                    val hit = Class.forName("sun.lwawt.LWContainerPeer").getDeclaredMethod("findPeerAt", Int::class.java, Int::class.java)
                        .also { it.isAccessible = true }.invoke(windowPeer, h.window.x + inWindow.x, h.window.y + inWindow.y)
                    ((hit?.let { Class.forName("sun.lwawt.LWComponentPeer").getMethod("getTarget").invoke(it) } as? Component) ?: h.window).javaClass.name.substringAfterLast('.')
                }
                note("(for comparison, a click on the header goes to $header)")
                val delivered = got.distinct().joinToString(", ")
                h.settle(300)
                note("click on Menu item '${item.index}' over the screen at $p: macOS sends it to $target; mouse press seen by [$delivered]; " +
                    "Menu onSelect: ${selected.get() ?: "not called"}; terminal focused: ${h.focusOwner() === panel}")
            } else {
                note("click: no Menu item lies over the screen")
            }

            // 3. Mouse selection on the screen (Menu closed).
            h.onEdt { menuOpen = false }
            h.settle(300)
            h.onEdt {
                val q = java.awt.Toolkit.getDefaultToolkit().systemEventQueue
                val now = System.currentTimeMillis()
                val y = panel.cellSize.height / 2
                q.postEvent(java.awt.event.MouseEvent(panel, java.awt.event.MouseEvent.MOUSE_PRESSED, now, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, 2, y, 1, false, java.awt.event.MouseEvent.BUTTON1))
                for (x in listOf(40, 80, 120, 160)) q.postEvent(java.awt.event.MouseEvent(panel, java.awt.event.MouseEvent.MOUSE_DRAGGED, now + x, java.awt.event.InputEvent.BUTTON1_DOWN_MASK, x, y, 0, false, java.awt.event.MouseEvent.NOBUTTON))
                q.postEvent(java.awt.event.MouseEvent(panel, java.awt.event.MouseEvent.MOUSE_RELEASED, now + 200, 0, 160, y, 1, false, java.awt.event.MouseEvent.BUTTON1))
            }
            h.settle(300)
            val sel = h.onEdt { panel.selection?.let { "${it.start} – ${it.end}" } }
            note("mouse selection by drag on the screen: ${sel ?: "none"}")

            // 4. Resize: time until the terminal has the new column count; and whether the screen is blank/black right after.
            val buffer = state.controller!!.widget.terminalTextBuffer
            val cols0 = buffer.width
            val r0 = System.nanoTime()
            h.onEdt { h.window.setSize(1100, 640) }
            var resizeMs = -1.0
            while ((System.nanoTime() - r0) / 1e6 < 3000) {
                if (buffer.width != cols0) { resizeMs = (System.nanoTime() - r0) / 1e6; break }
                Thread.sleep(5)
            }
            val shot = h.captureScreen()
            h.settle(600)
            val settled = h.captureScreen()
            // Pixels of the old screen area that differ between the capture right after the resize and the settled
            // one: what was shown blank, black, stale or half-drawn in between.
            val changed = if (shot == null || settled == null) null else {
                val r = Rectangle(screen.x.toInt() + 2, screen.y.toInt() + 2, screen.w.toInt() - 4, screen.h.toInt() - 4)
                (r.y until r.y + r.height).sumOf { y -> (r.x until r.x + r.width).count { x -> !near(shot.getRGB(x, y) and 0xffffff, settled.getRGB(x, y) and 0xffffff, 2) } }
            }
            note("resize 900→1100 wide: columns $cols0 → ${buffer.width} after %.0f ms; screen pixels that changed between the capture just after and 600 ms later: ${changed ?: "no capture"} of ${(screen.w * screen.h).toInt()}".format(resizeMs))
            shot?.let { ImageIO.write(it, "png", File(outDir, "interop-$mode-just-after-resize.png")) }
        } finally {
            save("input")
            h.close()
        }
    }
}
