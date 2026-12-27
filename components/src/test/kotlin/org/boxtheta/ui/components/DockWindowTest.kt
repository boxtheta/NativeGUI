package org.boxtheta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeDialog
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.boundsInWindow
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseEvent
import org.boxtheta.ui.components.SplitPaneOrientation.Horizontal
import org.boxtheta.ui.components.SplitPaneOrientation.Vertical
import org.boxtheta.ui.testkit.TestBtWindow
import org.boxtheta.ui.testkit.WindowTestHarness
import org.boxtheta.ui.theme.BtText
import org.junit.Assume.assumeFalse
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Toolkit
import java.awt.Window
import java.awt.event.WindowEvent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Floating dock windows as real windows (run by `./gradlew :components:windowTest`; skipped headless): floating by
 * the button and by dragging out, what a panel keeps across the window boundary, dragging back to dock and between
 * floating windows, closing a floating window, and its bounds written back into the model. Input is posted to the
 * AWT event queue ([WindowTestHarness]); a drag is posted to the window it starts in, as AWT delivers it while the
 * button is held, also outside that window.
 */
class DockWindowTest {
    private lateinit var h: WindowTestHarness

    @BeforeTest fun setUp() {
        assumeFalse("needs a display", GraphicsEnvironment.isHeadless())
        h = WindowTestHarness()
    }

    @AfterTest fun tearDown() {
        if (::h.isInitialized) h.close()
    }

    private fun ide() = dockLayout {
        split(Horizontal) {
            stack("explorer")
            split(Vertical, weight = 2f) {
                stack("editor", weight = 2f)
                stack("log", "terminal")
            }
        }
    }

    /**
     * A panel with two counters a click increments: `saved` (`rememberSaveable`) and `plain` (`remember`); its
     * accessible name is "<id> saved <n> plain <m>".
     */
    private fun panel(id: String, closable: Boolean = true) = DockPanel(id, id.replaceFirstChar { it.uppercase() }, closable = closable) {
        var saved by rememberSaveable { mutableIntStateOf(0) }
        var plain by remember { mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxWidth().height(40.dp).clickable { saved++; plain++ }) {
                BtText("$id saved $saved plain $plain")
            }
        }
    }

    private fun open(state: DockState, panels: List<DockPanel> = listOf("explorer", "editor", "log", "terminal").map { panel(it) }) {
        h.start {
            TestBtWindow(h, size = DpSize(800.dp, 500.dp), x = 80, y = 80) {
                DockLayout(state, panels, Modifier.fillMaxSize())
            }
        }
    }

    private fun dialogs(): List<ComposeDialog> = h.onEdt { Window.getWindows().filterIsInstance<ComposeDialog>().filter { it.isShowing } }

    private fun awaitDialogs(n: Int): List<ComposeDialog> {
        assertTrue(h.eventually(5000) { Window.getWindows().count { it is ComposeDialog && it.isShowing } == n }, "expected $n floating windows, have ${dialogs().size}")
        h.settle(300)
        return dialogs()
    }

    /** The tab [title] (an element of its name no taller than a tab strip; a window titled alike is larger). */
    private fun tab(title: String, inWindow: Window? = null): WindowTestHarness.Found {
        var f: WindowTestHarness.Found? = null
        h.eventually(3000) {
            f = h.findAll { it == title }.firstOrNull { it.screen.height in 1..40 && (inWindow == null || it.window === inWindow) }
            f != null
        }
        return f ?: error("no tab $title")
    }

    private fun counter(id: String): WindowTestHarness.Found = h.await(3000, "$id counter") { it.startsWith("$id saved") }

    /** The counters of [id] in [w] ("saved <n> plain <m>"), or null when its content is not there. */
    private fun shownIn(w: Window, id: String): String? =
        h.findAll { it.startsWith("$id saved") }.firstOrNull { it.window === w }?.name?.removePrefix("$id ")

    private fun assertShownIn(w: Window, id: String, counters: String, what: String) {
        assertTrue(h.eventually(3000) { shownIn(w, id) == counters }, "$what: ${shownIn(w, id)}")
    }

    /**
     * Has [windows] compose and draw in this order, within one event: nothing that Compose leaves for later runs in
     * between. The system draws windows in either order, so that the one a panel leaves is now first, now last.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun drawInOneEvent(vararg windows: Window) {
        Snapshot.sendApplyNotifications()
        for (w in windows) if (w is ComposeDialog) w.renderImmediately() else (w as ComposeWindow).renderImmediately()
    }

    private fun centreOnScreen(f: WindowTestHarness.Found) = Point(f.screen.x + f.screen.width / 2, f.screen.y + f.screen.height / 2)

    /** A drag in [w] from the screen point [from] to the screen point [to]. */
    private fun dragOnScreen(w: Window, from: Point, to: Point) {
        h.drag(w, h.toCanvas(w, from), h.toCanvas(w, to), steps = 10)
        h.settle(300)
    }

    @Test fun theFloatButtonOpensAnOwnedWindowTitledWithThePanel() {
        val state = DockState(ide())
        open(state)
        h.click(h.await("Float Log"))
        val d = awaitDialogs(1).single()
        assertTrue(state.isFloating("log"))
        assertSame(h.window, h.onEdt { d.owner }, "owned by the main window")
        assertEquals("Log", h.onEdt { d.title })
        tab("Log", d)
        counter("log")
        // The window title follows its active panel.
        h.onEdt { state.move("terminal", DockTarget.Tab(state.layout.stackOf("log")!!.id)) }
        assertTrue(h.eventually { d.title == "Terminal" }, "title ${h.onEdt { d.title }}")
        // Dock from the window's button.
        h.click(h.await("Dock Terminal"))
        assertFalse(state.isFloating("terminal"))
        assertTrue(state.isFloating("log"))
    }

    @Test fun draggingATabOutFloatsItAndItKeepsItsSaveableState() {
        val state = DockState(ide())
        open(state)
        repeat(3) { h.click(counter("log")) }
        assertEquals("log saved 3 plain 3", counter("log").name)
        val main = h.onEdt { h.window.bounds }
        val drop = Point(main.x + main.width + 120, main.y + 200)
        val group = stackArea(state, "log")
        dragOnScreen(h.window, centreOnScreen(tab("Log")), drop)
        val d = awaitDialogs(1).single()
        assertTrue(state.isFloating("log"))
        // At the pointer, less the grab offset.
        val f = state.layout.floating.single()
        assertEquals(drop.x - DockSpec.FloatGrab.x.value, f.position.x.value, 2f)
        assertEquals(drop.y - DockSpec.FloatGrab.y.value, f.position.y.value, 2f)
        // Review 2: the model's bounds are the window's dock area, which is as large as the group was, and the
        // pointer is over the first tab (FloatGrab).
        assertTrue(h.eventually(3000) { sameBounds(area(state, d), f.position, f.size) }, "area ${h.onEdt { area(state, d) }} model ${f.position} ${f.size}")
        assertEquals(group.width, f.size.width.value, 1.5f)
        assertEquals(group.height, f.size.height.value, 1.5f)
        assertTrue(tab("Log", d).screen.contains(drop), "pointer over the tab: ${tab("Log", d).screen} $drop")
        // Another window, another composition: rememberSaveable survives, remember starts again.
        assertTrue(h.eventually { h.findAll { it.startsWith("log saved") }.any { it.window === d } })
        assertEquals("log saved 3 plain 0", counter("log").name)
    }

    @Test fun draggingAFloatingTabBackOntoTheMainLayoutDocksIt() {
        val state = DockState(ide())
        open(state)
        h.click(tab("Terminal"))
        h.click(counter("terminal"))
        h.onEdt { state.float("terminal", DpOffset(980.dp, 160.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        val editor = counter("editor")
        dragOnScreen(d, centreOnScreen(tab("Terminal", d)), Point(editor.screen.x + editor.screen.width / 2, editor.screen.y + 120))
        awaitDialogs(0)
        assertFalse(state.isFloating("terminal"))
        assertEquals(listOf("editor", "terminal"), state.layout.stackOf("editor")!!.panels)
        assertTrue(h.eventually { h.findAll { it.startsWith("terminal saved 1") }.isNotEmpty() }, "the saved count came back")
    }

    @Test fun draggingBetweenFloatingWindowsAndOntoAFloatingWindowsSide() {
        val state = DockState(ide())
        open(state)
        h.onEdt {
            state.float("log", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp))
            state.float("terminal", DpOffset(980.dp, 420.dp), DpSize(320.dp, 220.dp))
        }
        awaitDialogs(2)
        val logWindow = tab("Log").window
        val termWindow = tab("Terminal").window
        val logTab = tab("Log", logWindow)
        // Onto the other window's tab strip, after its tab.
        dragOnScreen(termWindow, centreOnScreen(tab("Terminal", termWindow)), Point(logTab.screen.x + logTab.screen.width + 30, logTab.screen.y + logTab.screen.height / 2))
        awaitDialogs(1)
        assertEquals(listOf("log", "terminal"), state.layout.stackOf("log")!!.panels)
        assertTrue(state.isFloating("terminal"))
        // Then onto that window's lower side band: a split inside the floating window.
        val w = dialogs().single()
        val b = h.onEdt { w.contentPane.let { c -> java.awt.Rectangle(c.locationOnScreen, c.size) } }
        dragOnScreen(w, centreOnScreen(tab("Terminal", w)), Point(b.x + b.width / 2, b.y + b.height - 12))
        h.settle(300)
        val root = state.layout.floating.single().root
        assertTrue(root is DockSplit && root.orientation == Vertical, "split in the window: $root")
        assertEquals(1, dialogs().size)
    }

    @Test fun closingAFloatingWindowHidesClosablePanelsAndDocksTheOthers() {
        val state = DockState(ide())
        open(state, listOf("explorer", "editor", "log", "terminal").map { panel(it, closable = it != "terminal") })
        h.onEdt {
            state.float("log", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp))
            state.move("terminal", DockTarget.Tab(state.layout.stackOf("log")!!.id))
        }
        val d = awaitDialogs(1).single()
        h.onEdt { Toolkit.getDefaultToolkit().systemEventQueue.postEvent(WindowEvent(d, WindowEvent.WINDOW_CLOSING)) }
        awaitDialogs(0)
        assertFalse(state.isVisible("log"))
        assertTrue(state.isVisible("terminal") && !state.isFloating("terminal"))
        // Shown again, log joins the panel it was with.
        h.onEdt { state.show("log") }
        h.settle(300)
        assertEquals(listOf("log", "terminal"), state.layout.stackOf("terminal")!!.panels)
        // A panel that was alone in its window comes back in a window where that one was.
        h.onEdt { state.float("explorer", DpOffset(990.dp, 110.dp), DpSize(300.dp, 200.dp)) }
        val e = awaitDialogs(1).single()
        h.onEdt { Toolkit.getDefaultToolkit().systemEventQueue.postEvent(WindowEvent(e, WindowEvent.WINDOW_CLOSING)) }
        awaitDialogs(0)
        h.onEdt { state.show("explorer") }
        awaitDialogs(1)
        assertTrue(state.isFloating("explorer"))
        assertEquals(990f, state.layout.floating.single().position.x.value, 1f)
    }

    @Test fun thePanelOfAWindowIsDockedByItsButtonAndShownAgain() {
        val state = DockState(dockLayout { stack("editor") })
        open(state, listOf(panel("editor")))
        for (round in 1..3) {
            h.click(counter("editor"))
            h.click(h.await("Float Editor"))
            assertShownIn(awaitDialogs(1).single(), "editor", "saved $round plain 0", "floated, round $round")
            h.click(h.await("Dock Editor"))
            awaitDialogs(0)
            assertShownIn(h.window, "editor", "saved $round plain 0", "docked, round $round")
        }
    }

    @Test fun aPanelIsShownAgainWhicheverWindowDrawsFirstAsItIsDocked() {
        for (first in listOf("the floating window", "the main window")) {
            val state = DockState(dockLayout { stack("editor") })
            open(state, listOf(panel("editor")))
            repeat(2) { h.click(counter("editor")) }
            h.onEdt { state.float("editor", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }
            val d = awaitDialogs(1).single()
            assertShownIn(d, "editor", "saved 2 plain 0", "floated")
            h.onEdt {
                state.dock("editor")
                if (first == "the main window") drawInOneEvent(h.window) else drawInOneEvent(d, h.window) // the first closes d
            }
            awaitDialogs(0)
            assertShownIn(h.window, "editor", "saved 2 plain 0", "docked, $first first")
            h.close()
            h = WindowTestHarness()
        }
    }

    @Test fun aPanelClosedWithItsWindowComesBackWithItsSaveableState() {
        val state = DockState(ide())
        open(state)
        h.click(counter("editor"))
        h.onEdt { state.float("editor", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        assertShownIn(d, "editor", "saved 1 plain 0", "floated")
        h.onEdt {
            state.closeFloating(state.layout.floating.single().id)
            drawInOneEvent(d, h.window)
        }
        awaitDialogs(0)
        h.onEdt { state.show("editor") }
        assertShownIn(awaitDialogs(1).single(), "editor", "saved 1 plain 0", "shown again")
    }

    @Test fun aClosedWindowWithTwoGroupsOpensAgainAsOneWithTheirShares() {
        val state = DockState(ide())
        open(state)
        h.onEdt {
            state.float("log", DpOffset(980.dp, 100.dp), DpSize(320.dp, 400.dp))
            state.move("terminal", DockTarget.Split(state.layout.stackOf("log")!!.id, DockSide.Bottom))
            state.setWeights(state.layout.floating.single().root.id, listOf(0.7f, 0.3f))
        }
        val d = awaitDialogs(1).single()
        val before = tab("Terminal", d).screen
        h.onEdt { Toolkit.getDefaultToolkit().systemEventQueue.postEvent(WindowEvent(d, WindowEvent.WINDOW_CLOSING)) }
        awaitDialogs(0)
        h.onEdt { state.show("log") }
        awaitDialogs(1)
        h.onEdt { state.show("terminal") }
        h.settle(300)
        val again = awaitDialogs(1).single()
        assertEquals(before.y.toFloat(), tab("Terminal", again).screen.y.toFloat(), 2f)
        assertEquals(before.x.toFloat(), tab("Terminal", again).screen.x.toFloat(), 2f)
    }

    @Test fun aTabInAFloatingWindowIsToldOf() {
        val state = DockState(ide())
        val told = java.util.concurrent.CopyOnWriteArrayList<String>()
        val panels = listOf("explorer", "editor", "terminal").map { panel(it) } + DockPanel("log", "● Log", accessibleName = "Log, changed") { BtText("log") }
        h.start {
            TestBtWindow(h, size = DpSize(800.dp, 500.dp), x = 80, y = 80) {
                DockLayout(state, panels, Modifier.fillMaxSize(), onTabFocus = { told += it })
            }
        }
        h.onEdt { state.float("log", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        assertEquals("● Log", h.onEdt { d.title }, "the window is titled as the tab is drawn")
        assertEquals(emptyList(), told.toList(), "the application floated it")
        h.click(tab("Log, changed", d))
        assertTrue(h.eventually { told.toList() == listOf("log") }, "$told")
        h.click(tab("Editor", h.window))
        assertTrue(h.eventually { told.toList() == listOf("log", "editor") }, "$told")
    }

    @Test fun noPanelWaitsForAWindowThatIsGone() {
        // The window composes without the first panel, and closes with the second before Compose has disposed of the first.
        val state = DockState(ide())
        open(state)
        h.onEdt {
            state.float("explorer", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp))
            state.move("editor", DockTarget.Tab(state.layout.stackOf("explorer")!!.id))
        }
        val d = awaitDialogs(1).single()
        h.click(counter("editor"))
        assertShownIn(d, "editor", "saved 1 plain 1", "floated")
        h.onEdt {
            state.dock("explorer")
            drawInOneEvent(d)
            state.dock("editor")
            drawInOneEvent(h.window)
        }
        awaitDialogs(0)
        assertShownIn(h.window, "editor", "saved 1 plain 0", "the second")
        assertTrue(h.eventually(3000) { shownIn(h.window, "explorer") != null }, "the first is shown")
    }

    @Test fun aPanelTakenOutWithItsWindowIsDisposedOfAndForgotten() {
        val state = DockState(ide())
        var isInTheList by mutableStateOf(true)
        var alive = 0
        val editor = DockPanel("editor", "Editor") {
            DisposableEffect(Unit) {
                alive++
                onDispose { alive-- }
            }
            val shown by rememberSaveable { mutableIntStateOf(1) }
            BtText("editor $shown")
        }
        val others = listOf("explorer", "log", "terminal").map { panel(it) }
        h.start {
            TestBtWindow(h, size = DpSize(800.dp, 500.dp), x = 80, y = 80) {
                DockLayout(state, if (isInTheList) others + editor else others, Modifier.fillMaxSize())
            }
        }
        h.onEdt { state.float("editor", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        assertEquals(1, h.onEdt { alive }, "in its window")
        h.onEdt {
            isInTheList = false
            state.layout = state.layout.close("editor")
            drawInOneEvent(d, h.window)
        }
        awaitDialogs(0)
        assertEquals(0, h.onEdt { alive }, "disposed of with its window")
        assertTrue(h.onEdt { "editor" !in state.owners && "editor" !in state.saved }, "nothing is kept of it")
    }

    @Test fun movingAndResizingAFloatingWindowUpdatesTheModel() {
        val state = DockState(ide())
        open(state)
        h.onEdt { state.float("explorer", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        // The model holds the window's dock area: the window is that plus its frame.
        assertTrue(h.eventually(3000) { sameBounds(area(state, d), DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }, "area ${h.onEdt { area(state, d) }}")
        h.onEdt { d.setLocation(1010, 140); d.setSize(360, 260) }
        assertTrue(h.eventually(3000) { model(state).let { (p, z) -> sameBounds(area(state, d), p, z) } && d.x == 1010 && d.y == 140 }, "model ${model(state)} area ${h.onEdt { area(state, d) }}")
        // And the model moves the window.
        h.onEdt { state.layout = state.layout.setFloatingBounds(state.layout.floating.single().id, DpOffset(1000.dp, 120.dp), DpSize(340.dp, 240.dp)) }
        assertTrue(h.eventually(3000) { sameBounds(area(state, d), DpOffset(1000.dp, 120.dp), DpSize(340.dp, 240.dp)) }, "area ${h.onEdt { area(state, d) }} window ${h.onEdt { d.bounds }} model ${model(state)}")
    }

    @Test fun movesInQuickSuccessionEndAtTheLastAndTheModelAgrees() {
        // Review 3: a stale model value written back to the window could snap it back.
        val state = DockState(ide())
        open(state)
        h.onEdt { state.float("explorer", DpOffset(980.dp, 100.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        h.settle(400)
        for (i in 1..15) {
            h.onEdt { d.setLocation(1000 + i * 7, 120 + i * 3); d.setSize(320 + i * 2, 220 + i) }
            Thread.sleep(6)
        }
        val last = java.awt.Rectangle(1000 + 15 * 7, 120 + 15 * 3, 320 + 30, 220 + 15)
        assertTrue(h.eventually(3000) { d.bounds == last }, "window ${h.onEdt { d.bounds }}")
        repeat(10) {
            h.settle(100)
            assertEquals(last, h.onEdt { d.bounds }, "the window stays where it was put")
        }
        assertTrue(h.eventually(2000) { model(state).let { (p, z) -> sameBounds(area(state, d), p, z) } }, "model ${model(state)} area ${h.onEdt { area(state, d) }}")
    }

    @Test fun aDropOnAWindowButOnNoZoneDoesNothing() {
        // Review 4c: a floating window's title bar, and the main window's, are no place to open a window.
        val state = DockState(ide())
        open(state)
        h.onEdt { state.float("log", DpOffset(980.dp, 160.dp), DpSize(320.dp, 220.dp)) }
        val d = awaitDialogs(1).single()
        h.settle(300)
        val before = state.layout
        val db = h.onEdt { d.bounds }
        dragOnScreen(d, centreOnScreen(tab("Log", d)), Point(db.x + db.width / 2, db.y + 6))
        assertEquals(before, state.layout)
        assertEquals(1, dialogs().size)
        val m = h.onEdt { h.window.bounds }
        dragOnScreen(h.window, centreOnScreen(tab("Editor")), Point(m.x + m.width / 2, m.y + 6))
        assertEquals(before, state.layout)
        assertEquals(1, dialogs().size)
    }

    @Test fun escCancelsAWholeGroupDragOutsideTheWindow() {
        // Review 9: the press on the strip's empty part leaves the focus where it was.
        val state = DockState(ide())
        open(state)
        val before = state.layout
        val term = tab("Terminal")
        val from = h.toCanvas(h.window, Point(term.screen.x + term.screen.width + 30, term.screen.y + term.screen.height / 2))
        val outside = h.toCanvas(h.window, h.onEdt { h.window.bounds }.let { Point(it.x + it.width + 150, it.y + 200) })
        val now = System.currentTimeMillis()
        h.post(
            h.window,
            { MouseEvent(it, MouseEvent.MOUSE_MOVED, now, 0, from.x, from.y, 0, false, MouseEvent.NOBUTTON) },
            { MouseEvent(it, MouseEvent.MOUSE_PRESSED, now, InputEvent.BUTTON1_DOWN_MASK, from.x, from.y, 1, false, MouseEvent.BUTTON1) },
        )
        for (i in 1..8) {
            val x = from.x + (outside.x - from.x) * i / 8
            val y = from.y + (outside.y - from.y) * i / 8
            h.post(h.window, { MouseEvent(it, MouseEvent.MOUSE_DRAGGED, now + i * 16, InputEvent.BUTTON1_DOWN_MASK, x, y, 0, false, MouseEvent.NOBUTTON) }, settleMs = 40)
        }
        assertTrue(state.isDragging)
        h.key(KeyEvent.VK_ESCAPE)
        assertTrue(h.eventually { !state.isDragging }, "Esc ended the drag")
        h.post(h.window, { MouseEvent(it, MouseEvent.MOUSE_RELEASED, now + 400, 0, outside.x, outside.y, 1, false, MouseEvent.BUTTON1) })
        h.settle(300)
        assertEquals(before, state.layout)
        assertEquals(0, dialogs().size)
    }

    @Test fun aLayoutInAComposePanelBesideOtherSwingContentHitTestsWhereItIs() {
        // Review 10: the layout's screen position came from its window's content pane, not from the layout.
        val state = DockState(dockLayout { split(Horizontal) { stack("explorer"); stack("editor") } })
        val panels = listOf("explorer", "editor").map { panel(it) }
        val frame = h.onEdt {
            javax.swing.JFrame("Embedded").apply {
                isAutoRequestFocus = false
                contentPane.layout = java.awt.BorderLayout()
                contentPane.add(javax.swing.JPanel().apply { preferredSize = java.awt.Dimension(150, 10) }, java.awt.BorderLayout.WEST)
                contentPane.add(
                    androidx.compose.ui.awt.ComposePanel().apply {
                        setContent { org.boxtheta.ui.theme.BtTheme(dark = false) { DockLayout(state, panels, Modifier.fillMaxSize()) } }
                    },
                    java.awt.BorderLayout.CENTER,
                )
                setBounds(80, 80, 800, 500)
                isVisible = true
            }
        }
        try {
            assertTrue(h.eventually(5000) { state.hosts.singleOrNull()?.stacks?.size == 2 && state.hosts.single().stacks.values.all { it.body?.isAttached == true } })
            h.settle(400)
            val host = state.hosts.single()
            val panel = h.onEdt { findComposePanel(frame)!! }
            fun inPanel(c: androidx.compose.ui.layout.LayoutCoordinates): Point = h.onEdt {
                val r = c.boundsInWindow()
                Point(((r.left + r.right) / 2 / host.density).toInt(), ((r.top + r.bottom) / 2 / host.density).toInt())
            }
            val from = inPanel(host.stacks.values.first().let { g -> g.tabs["explorer"]!! })
            val to = inPanel(state.layout.stackOf("editor")!!.id.let { host.stacks[it]!!.body!! })
            postDrag(panel, from, to)
            assertEquals(listOf("editor", "explorer"), state.layout.stackOf("editor")!!.panels)
            // Out of the frame: the window opens under the pointer, which needs the layout's true place on the screen.
            h.settle(300)
            val tabNow = inPanel(host.stacks[state.layout.stackOf("explorer")!!.id]!!.tabs["explorer"]!!)
            val origin = h.onEdt { panel.locationOnScreen }
            val drop = h.onEdt { frame.bounds }.let { Point(it.x + it.width + 150, it.y + 200) }
            postDrag(panel, tabNow, Point(drop.x - origin.x, drop.y - origin.y))
            assertTrue(state.isFloating("explorer"), "floated")
            val f = state.layout.floating.single()
            assertEquals(drop.x - DockSpec.FloatGrab.x.value, f.position.x.value, 2f)
            assertEquals(drop.y - DockSpec.FloatGrab.y.value, f.position.y.value, 2f)
        } finally {
            h.onEdt { frame.dispose() }
        }
    }

    private fun findComposePanel(c: java.awt.Container): androidx.compose.ui.awt.ComposePanel? {
        if (c is androidx.compose.ui.awt.ComposePanel) return c
        for (k in c.components) if (k is java.awt.Container) findComposePanel(k)?.let { return it }
        return null
    }

    /** A primary drag posted to the component under each point of [panel] (points in [panel]'s coordinates). */
    private fun postDrag(panel: java.awt.Component, from: Point, to: Point) {
        val now = System.currentTimeMillis()
        fun post(id: Int, p: Point, mods: Int, t: Long, count: Int, button: Int) = h.onEdt {
            val target = javax.swing.SwingUtilities.getDeepestComponentAt(panel, from.x, from.y) ?: panel
            val q = javax.swing.SwingUtilities.convertPoint(panel, p, target)
            Toolkit.getDefaultToolkit().systemEventQueue.postEvent(MouseEvent(target, id, t, mods, q.x, q.y, count, false, button))
        }
        post(MouseEvent.MOUSE_MOVED, from, 0, now, 0, MouseEvent.NOBUTTON)
        post(MouseEvent.MOUSE_PRESSED, from, InputEvent.BUTTON1_DOWN_MASK, now, 1, MouseEvent.BUTTON1)
        h.settle(60)
        for (i in 1..10) {
            post(MouseEvent.MOUSE_DRAGGED, Point(from.x + (to.x - from.x) * i / 10, from.y + (to.y - from.y) * i / 10), InputEvent.BUTTON1_DOWN_MASK, now + i * 16, 0, MouseEvent.NOBUTTON)
            h.settle(40)
        }
        post(MouseEvent.MOUSE_RELEASED, to, 0, now + 200, 1, MouseEvent.BUTTON1)
        h.settle(300)
    }

    /** The model's bounds of the only floating window. */
    private fun model(state: DockState): Pair<DpOffset, DpSize> = state.layout.floating.single().let { it.position to it.size }

    /**
     * The dock area of the floating window [d] (the main layout's when null) on the screen, in dp: from its
     * coordinates in its window's canvas and the canvas's place on the screen. Read on the EDT.
     */
    private fun area(state: DockState, d: Window?): java.awt.geom.Rectangle2D.Float {
        val host = state.hosts.first { if (d == null) it.floatingId == null else it.window === d }
        val k = (host.frame ?: host.root)!!
        val r = k.boundsInWindow()
        val o = h.canvasOf(d ?: h.window).locationOnScreen
        return java.awt.geom.Rectangle2D.Float(o.x + r.left / host.density, o.y + r.top / host.density, r.width / host.density, r.height / host.density)
    }

    /** The size of the group (strip and body) holding [panel] in the main layout, in dp. */
    private fun stackArea(state: DockState, panel: String): java.awt.geom.Rectangle2D.Float = h.onEdt {
        val host = state.hosts.first { it.floatingId == null }
        val g = host.stacks[state.layout.stackOf(panel)!!.id]!!
        val s = g.strip!!.boundsInWindow()
        val b = g.body!!.boundsInWindow()
        java.awt.geom.Rectangle2D.Float(0f, 0f, b.width / host.density, (b.bottom - s.top) / host.density)
    }

    private fun sameBounds(a: java.awt.geom.Rectangle2D.Float, p: DpOffset, z: DpSize): Boolean =
        kotlin.math.abs(a.x - p.x.value) <= 1.5f && kotlin.math.abs(a.y - p.y.value) <= 1.5f &&
            kotlin.math.abs(a.width - z.width.value) <= 1.5f && kotlin.math.abs(a.height - z.height.value) <= 1.5f
}
