package org.boxtheta.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.SplitPaneOrientation.Horizontal
import org.boxtheta.ui.components.SplitPaneOrientation.Vertical
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DockLayoutTest {
    private fun ide() = dockLayout {
        split(Horizontal) {
            stack("explorer", weight = 1f)
            split(Vertical, weight = 3f) {
                stack("editor", weight = 2f)
                stack("log", "terminal", weight = 1f)
            }
            stack("properties", weight = 1f)
        }
    }

    /** A panel showing a counter (plain `remember`) that a click on it increments. */
    private fun panel(id: String, closable: Boolean = true, movable: Boolean = true, floatable: Boolean = true) =
        DockPanel(id, id.replaceFirstChar { it.uppercase() }, closable = closable, floatable = floatable, movable = movable) {
            var n by remember { mutableIntStateOf(0) }
            Box(Modifier.fillMaxSize().testTag("content-$id").clickable { n++ }) {
                BtText("$id $n", Modifier.testTag("count-$id"))
            }
        }

    private val ids = listOf("explorer", "editor", "log", "terminal", "properties")

    /** An 800 × 500 layout in a 900 × 600 scene (the margin is outside every drop zone). */
    private fun ComposeUiTest.host(state: DockState, panels: List<DockPanel> = ids.map { panel(it) }, size: DpSize = DpSize(800.dp, 500.dp)) {
        setBtContent {
            Box(Modifier.size(900.dp, 600.dp)) {
                DockLayout(state, panels, Modifier.size(size))
            }
        }
        waitForIdle()
    }

    private fun ComposeUiTest.tab(title: String): SemanticsNodeInteraction =
        onNode(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and hasContentDescription(title))

    private fun ComposeUiTest.bounds(n: SemanticsNodeInteraction): Rect = n.getUnclippedBoundsInRoot().let {
        Rect(it.left.value * density.density, it.top.value * density.density, it.right.value * density.density, it.bottom.value * density.density)
    }

    private fun ComposeUiTest.root() = onAllNodes(isRoot()).onFirst()

    /** Drags from [from] to [to] (root px) in small steps; releases unless [release] is false. */
    private fun ComposeUiTest.drag(from: Offset, to: Offset, release: Boolean = true) {
        root().performMouseInput {
            moveTo(from)
            press()
            for (i in 1..10) moveTo(from + (to - from) * (i / 10f))
            if (release) release()
        }
        waitForIdle()
    }

    private fun ComposeUiTest.dragTab(title: String, to: Offset) = drag(bounds(tab(title)).center, to)

    private fun ComposeUiTest.body(panel: String): Rect = bounds(onNodeWithTag("content-$panel"))

    private fun ComposeUiTest.keys(n: SemanticsNodeInteraction, key: Key, shift: Boolean = false) {
        n.performKeyInput { if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key) }
        waitForIdle()
    }

    private fun DockState.shape(): String {
        fun s(n: DockNode?): String = when (n) {
            null -> "-"
            is DockStack -> n.panels.joinToString(",")
            is DockSplit -> (if (n.orientation == Horizontal) "H" else "V") + n.children.joinToString("|", "[", "]") { s(it) }
        }
        return s(layout.root)
    }

    // ---- showing ----

    @Test fun everyPanelHasATabAndOnlyActivePanelsShow() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        for (t in listOf("Explorer", "Editor", "Log", "Terminal", "Properties")) tab(t).assertExists()
        tab("Log").assertIsSelected()
        onNodeWithTag("content-log").assertIsDisplayed()
        onNodeWithTag("content-terminal").assertIsNotDisplayed()
        // explorer 1/5 of 800 less the dividers' share; editor above log, 2:1.
        val explorer = body("explorer")
        assertTrue(explorer.width in 155f..161f, "explorer width ${explorer.width}")
        assertTrue(body("editor").height > body("log").height * 1.8f)
    }

    @Test fun pressingATabActivatesIt() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        tab("Terminal").performClick()
        waitForIdle()
        assertEquals("terminal", state.layout.stackOf("log")!!.active)
        onNodeWithTag("content-terminal").assertIsDisplayed()
        onNodeWithTag("content-log").assertIsNotDisplayed()
    }

    @Test fun theCloseButtonHidesThePanelAndShowBringsItBack() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        onNode(hasContentDescription("Close Log") and hasClickAction()).performClick()
        waitForIdle()
        assertFalse(state.isVisible("log"))
        tab("Log").assertDoesNotExist()
        assertEquals("H[explorer|V[editor|terminal]|properties]", state.shape())
        state.show("log")
        waitForIdle()
        tab("Log").assertIsSelected()
        assertEquals("H[explorer|V[editor|log,terminal]|properties]", state.shape())
    }

    @Test fun aPanelThatIsNotClosableHasNoClose() = runComposeUiTest {
        val state = DockState(ide())
        host(state, ids.map { panel(it, closable = it != "editor") })
        onNode(hasContentDescription("Close Editor")).assertDoesNotExist()
        tab("Editor").performClick()
        keys(tab("Editor"), Key.Delete)
        assertTrue(state.isVisible("editor"))
        root().performMouseInput { val c = bounds(tab("Editor")).center; moveTo(c); press(MouseButton.Tertiary); release(MouseButton.Tertiary) }
        waitForIdle()
        assertTrue(state.isVisible("editor"))
    }

    // ---- keys ----

    @Test fun arrowsHomeAndEndMoveAlongTheStripAndActivate() = runComposeUiTest {
        val state = DockState(dockLayout { stack("a", "b", "c") })
        host(state, listOf(panel("a"), panel("b"), panel("c")))
        tab("A").performClick()
        waitForIdle()
        tab("A").assertIsFocused()
        keys(tab("A"), Key.DirectionRight)
        tab("B").assertIsFocused()
        assertEquals("b", state.layout.stackOf("a")!!.active)
        keys(tab("B"), Key.MoveEnd)
        assertEquals("c", state.layout.stackOf("a")!!.active)
        keys(tab("C"), Key.MoveHome)
        assertEquals("a", state.layout.stackOf("a")!!.active)
        keys(tab("A"), Key.DirectionLeft) // wraps
        assertEquals("c", state.layout.stackOf("a")!!.active)
    }

    @Test fun deleteAndMiddleClickClose() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        tab("Terminal").performClick()
        keys(tab("Terminal"), Key.Delete)
        assertFalse(state.isVisible("terminal"))
        root().performMouseInput { val c = bounds(tab("Explorer")).center; moveTo(c); press(MouseButton.Tertiary); release(MouseButton.Tertiary) }
        waitForIdle()
        assertFalse(state.isVisible("explorer"))
        assertEquals("H[V[editor|log]|properties]", state.shape())
    }

    @Test fun shiftF10OpensThePanelMenuAndMoveToLeftDocksAlongTheEdge() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        tab("Properties").performClick()
        keys(tab("Properties"), Key.F10, shift = true)
        onNode(hasText("Move to Left") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals("H[properties|explorer|V[editor|log,terminal]]", state.shape())
        onNode(hasText("Move to Left")).assertDoesNotExist()
    }

    @Test fun theMenuKeyOpensItToo() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        tab("Explorer").performClick()
        keys(tab("Explorer"), MenuKey)
        onNode(hasText("Move to Bottom") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals("V[H[V[editor|log,terminal]|properties]|explorer]", state.shape())
    }

    @Test fun secondaryClickOpensTheMenuWithEveryEntry() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        tab("Explorer").performMouseInput { rightClick(center) }
        waitForIdle()
        for (label in listOf("Close", "Float", "Move to Left", "Move to Right", "Move to Top", "Move to Bottom", "Move to Next Group", "Move to Previous Group")) {
            onNode(hasText(label) and hasClickAction()).assertExists()
        }
        onNode(hasText("Move to Next Group") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals("H[V[editor,explorer|log,terminal]|properties]", state.shape())
        assertEquals("explorer", state.layout.stackOf("editor")!!.active)
    }

    @Test fun menuMovesThenCloseAndFloat() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        tab("Log").performMouseInput { rightClick(center) }
        waitForIdle()
        onNode(hasText("Move to Previous Group") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals("H[explorer|V[editor,log|terminal]|properties]", state.shape())
        tab("Log").performMouseInput { rightClick(center) }
        waitForIdle()
        onNode(hasText("Float") and hasClickAction()).performClick()
        waitForIdle()
        assertTrue(state.isFloating("log"))
        tab("Log").assertDoesNotExist() // headless: the model has the window, nothing draws it
        state.dock("log")
        waitForIdle()
        tab("Log").assertExists()
        assertEquals("H[explorer|V[editor,log|terminal]|properties]", state.shape())
    }

    @Test fun aPanelThatIsNotMovableHasItsMoveEntriesDisabledAndDoesNotDrag() = runComposeUiTest {
        val state = DockState(ide())
        host(state, ids.map { panel(it, movable = it != "explorer") })
        tab("Explorer").performMouseInput { rightClick(center) }
        waitForIdle()
        onNode(hasText("Move to Left") and hasClickAction()).assertIsNotEnabled()
        onNode(hasText("Move to Next Group") and hasClickAction()).assertIsNotEnabled()
        keys(onNode(hasText("Close") and hasClickAction()), Key.Escape)
        val before = state.layout
        dragTab("Explorer", body("editor").center)
        assertEquals(before, state.layout)
    }

    // ---- splitters ----

    @Test fun dividerKeysAndDoubleClickChangeTheWeights() = runComposeUiTest {
        val state = DockState(dockLayout { split(Horizontal) { stack("a"); stack("b", weight = 3f) } })
        host(state, listOf(panel("a"), panel("b")))
        val handle = onNode(hasContentDescription("Resize panes"))
        val w0 = body("a").width
        handle.performClick()
        keys(handle, Key.DirectionRight)
        assertEquals(w0 + 16f * density.density, body("a").width, 1.5f)
        keys(handle, Key.DirectionRight, shift = true)
        assertEquals(w0 + 80f * density.density, body("a").width, 1.5f)
        keys(handle, Key.MoveHome)
        assertEquals(64f * density.density, body("a").width, 1.5f)
        handle.performMouseInput { doubleClick(center) }
        waitForIdle()
        val w = (state.layout.root as DockSplit).weights
        assertEquals(0.5f, w[0], 0.01f)
        assertEquals(body("a").width, body("b").width, 1.5f)
    }

    @Test fun dividerDragResizesAndKeepsTheMinimum() = runComposeUiTest {
        val state = DockState(dockLayout { split(Horizontal) { stack("a"); stack("b") } })
        host(state, listOf(panel("a"), panel("b")))
        val h = bounds(onNode(hasContentDescription("Resize panes"))).center
        drag(h, Offset(10f, h.y))
        assertEquals(64f * density.density, body("a").width, 1.5f)
    }

    // ---- dragging ----

    @Test fun dragATabOntoAnotherStripInsertsItThere() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val log = bounds(tab("Log"))
        dragTab("Explorer", Offset(log.left + 3f, log.center.y))
        assertEquals("H[V[editor|explorer,log,terminal]|properties]", state.shape())
        assertEquals("explorer", state.layout.stackOf("log")!!.active)
    }

    @Test fun dragATabWithinItsStripReorders() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val terminal = bounds(tab("Terminal"))
        dragTab("Log", Offset(terminal.right - 2f, terminal.center.y))
        assertEquals("H[explorer|V[editor|terminal,log]|properties]", state.shape())
    }

    @Test fun dragOntoAStackCentreAddsATab() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        dragTab("Properties", body("editor").center)
        assertEquals("H[explorer|V[editor,properties|log,terminal]]", state.shape())
    }

    @Test fun dragOntoEachSideOfAStackSplitsIt() = runComposeUiTest {
        for ((side, expected) in listOf(
            "start" to "H[explorer|V[H[properties|editor]|log,terminal]]",
            "end" to "H[explorer|V[H[editor|properties]|log,terminal]]",
            "top" to "H[explorer|V[properties|editor|log,terminal]]",
            "bottom" to "H[explorer|V[editor|properties|log,terminal]]",
        )) {
            val state = DockState(ide())
            host(state)
            val b = body("editor")
            val at = when (side) {
                "start" -> Offset(b.left + b.width * 0.1f, b.center.y)
                "end" -> Offset(b.right - b.width * 0.1f, b.center.y)
                "top" -> Offset(b.center.x, b.top + b.height * 0.1f)
                else -> Offset(b.center.x, b.bottom - b.height * 0.1f)
            }
            dragTab("Properties", at)
            assertEquals(expected, state.shape(), side)
        }
    }

    @Test fun dragToTheRootEdgeDocksAlongIt() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val d = density.density
        dragTab("Explorer", Offset(400f * d, 497f * d))
        assertEquals("V[H[V[editor|log,terminal]|properties]|explorer]", state.shape())
        dragTab("Terminal", Offset(797f * d, 250f * d))
        assertEquals("H[V[H[V[editor|log]|properties]|explorer]|terminal]", state.shape())
    }

    @Test fun dropOutsideEveryZoneFloatsAFloatablePanel() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val d = density.density
        dragTab("Properties", Offset(850f * d, 560f * d))
        assertTrue(state.isFloating("properties"))
        val f = state.layout.floating.single()
        // At the pointer, less the grab offset (no window: screen = scene, in dp).
        assertEquals(850f - DockSpec.FloatGrab.x.value, f.position.x.value, 1f)
        assertEquals(560f - DockSpec.FloatGrab.y.value, f.position.y.value, 1f)
    }

    @Test fun dropOutsideCancelsForAPanelThatIsNotFloatable() = runComposeUiTest {
        val state = DockState(ide())
        val panels = ids.map { if (it == "properties") DockPanel(it, "Properties", floatable = false) { } else panel(it) }
        host(state, panels)
        onNode(hasContentDescription("Float Properties")).assertDoesNotExist()
        val before = state.layout
        val d = density.density
        dragTab("Properties", Offset(850f * d, 560f * d))
        assertEquals(before, state.layout)
    }

    @Test fun midDragShowsTheGhostAndEscCancels() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val before = state.layout
        drag(bounds(tab("Explorer")).center, body("editor").center, release = false)
        assertTrue(state.isDragging)
        onNode(hasText("Explorer") and SemanticsMatcher.keyNotDefined(SemanticsProperties.Role)).assertExists()
        assertTrue(state.drag?.hover?.target is DockTarget.Tab)
        keys(tab("Explorer"), Key.Escape)
        assertFalse(state.isDragging)
        root().performMouseInput { release() }
        waitForIdle()
        assertEquals(before, state.layout)
    }

    @Test fun droppingOntoTheOwnPlaceChangesNothing() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val before = state.layout
        dragTab("Editor", body("editor").center)
        assertEquals(before, state.layout)
        // Review 6: also in a group of several tabs (before, the tab went to the end).
        dragTab("Log", body("log").center)
        assertEquals(before, state.layout)
    }

    // ---- review findings ----

    @Test fun aDropOnAScrolledStripCountsTheTabsScrolledOut() = runComposeUiTest {
        // Review 1: ten tabs in a narrow strip scrolled to the last; drop P9 just inside P7.
        val ten = (0..9).map { "p$it" }
        val state = DockState(dockLayout { stack(*ten.toTypedArray(), active = "p9") })
        host(state, ten.map { panel(it) }, DpSize(300.dp, 200.dp))
        val p7 = bounds(tab("P7"))
        assertTrue(bounds(tab("P0")).right < 0f || bounds(tab("P0")).left < p7.left, "scrolled")
        dragTab("P9", Offset(p7.left + 2f, p7.center.y))
        assertEquals(listOf("p0", "p1", "p2", "p3", "p4", "p5", "p6", "p9", "p7", "p8"), state.layout.stackOf("p0")!!.panels)
    }

    @Test fun aTabIndexCountsPanelsTheLayoutHasNoDefinitionFor() = runComposeUiTest {
        // Review 1: "ghost" is in the model but not in panels, so it has no tab.
        val state = DockState(dockLayout { split(Horizontal) { stack("a", "ghost", "b"); stack("c") } })
        host(state, listOf(panel("a"), panel("b"), panel("c")))
        val b = bounds(tab("B"))
        dragTab("C", Offset(b.left + 2f, b.center.y))
        assertEquals(listOf("a", "ghost", "c", "b"), state.layout.stackOf("a")!!.panels)
    }

    @Test fun aDropAnywhereInAnEmptyLayoutDocksThePanelAsItsRoot() = runComposeUiTest {
        // Review 4a.
        val state = DockState(DockLayoutModel())
        host(state, listOf(panel("x")))
        state.beginDrag(DockDrag(listOf("x"), null, "X", true, DpSize(200.dp, 100.dp)))
        state.dragTo(Offset(400f, 250f))
        state.drop()
        waitForIdle()
        assertEquals("x", state.shape())
        assertFalse(state.isFloating("x"))
    }

    @Test fun aDropOnADividerLineGoesToANeighbour() = runComposeUiTest {
        // Review 4b: the 1 px line between two groups was a dead spot, so the panel floated.
        val state = DockState(ide())
        host(state)
        val e = body("explorer")
        dragTab("Properties", Offset(e.right + 0.5f, e.center.y))
        assertFalse(state.isFloating("properties"))
        assertTrue(state.isVisible("properties"))
        assertTrue(state.shape() != "H[explorer|V[editor|log,terminal]|properties]", state.shape())
    }

    @Test fun moveToNextGroupSkipsFloatingWindowsForAPanelThatIsNotFloatable() = runComposeUiTest {
        // Review 5.
        val state = DockState(
            dockLayout {
                split(Horizontal) { stack("a"); stack("b") }
                floating(DpOffset(900.dp, 100.dp), DpSize(200.dp, 100.dp)) { stack("f") }
            },
        )
        host(state, listOf(panel("a"), panel("b", floatable = false), panel("f")))
        tab("B").performMouseInput { rightClick(center) }
        waitForIdle()
        onNode(hasText("Move to Next Group") and hasClickAction()).performClick()
        waitForIdle()
        assertFalse(state.isFloating("b"))
        assertEquals(listOf("a", "b"), state.layout.stackOf("a")!!.panels)
    }

    @Test fun theStateRefusesWhatAPanelDoesNotAllow() = runComposeUiTest {
        // Review 5: the state API goes through the same rules as the gestures.
        val state = DockState(
            dockLayout {
                split(Horizontal) { stack("fixed"); stack("pinned"); stack("grounded") }
                floating(DpOffset(900.dp, 100.dp), DpSize(200.dp, 100.dp)) { stack("f") }
            },
        )
        host(state, listOf(panel("fixed", movable = false), panel("pinned", closable = false), panel("grounded", floatable = false), panel("f")))
        val before = state.layout
        state.move("fixed", DockTarget.Edge(DockSide.Bottom))
        state.close("pinned")
        state.float("grounded")
        state.move("grounded", DockTarget.Tab(state.layout.stackOf("f")!!.id))
        state.move("grounded", DockTarget.Edge(DockSide.Top, state.layout.floating.single().id))
        waitForIdle()
        assertEquals(before, state.layout)
        // What they do allow still works.
        state.close("fixed")
        state.move("pinned", DockTarget.Edge(DockSide.Bottom))
        state.close("grounded")
        assertFalse(state.isVisible("fixed"))
        assertFalse(state.isVisible("grounded"))
        assertEquals("pinned", state.shape())
    }

    @Test fun escCancelsAWholeGroupDragWhateverHasTheFocus() = runComposeUiTest {
        // Review 9: a press on the strip's empty part focused nothing, so Esc went nowhere.
        val state = DockState(ide())
        host(state)
        val before = state.layout
        val terminal = bounds(tab("Terminal"))
        val d = density.density
        drag(Offset(terminal.right + 20f * d, terminal.center.y), Offset(3f * d, 250f * d), release = false)
        assertTrue(state.isDragging)
        root().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertFalse(state.isDragging)
        root().performMouseInput { release() }
        waitForIdle()
        assertEquals(before, state.layout)
    }

    @Test fun aDragEndsWhenItsPanelIsClosedOrTheLayoutIsReplaced() = runComposeUiTest {
        // Review 12.
        val state = DockState(ide())
        host(state)
        drag(bounds(tab("Explorer")).center, body("editor").center, release = false)
        assertTrue(state.isDragging)
        state.close("explorer")
        waitForIdle()
        assertFalse(state.isDragging)
        root().performMouseInput { release() }
        waitForIdle()
        assertFalse(state.isVisible("explorer"), "the drop did not bring it back")

        drag(bounds(tab("Editor")).center, body("log").center, release = false)
        assertTrue(state.isDragging)
        state.layout = ide()
        waitForIdle()
        assertFalse(state.isDragging)
        root().performMouseInput { release() }
        waitForIdle()
        assertEquals(ide(), state.layout)
    }

    @Test fun panelsLeftOutOfThePanelListAreForgotten() = runComposeUiTest {
        // Review 12: their movable content and saved state are dropped.
        val state = DockState(ide())
        var list by mutableStateOf(ids.map { panel(it) })
        setBtContent {
            Box(Modifier.size(900.dp, 600.dp)) { DockLayout(state, list, Modifier.size(800.dp, 500.dp)) }
        }
        waitForIdle()
        state.close("terminal") // its saved state is kept for show
        waitForIdle()
        val main = state.hosts.single()
        assertTrue("terminal" in main.slots.ids())
        list = ids.filter { it != "terminal" }.map { panel(it) }
        waitForIdle()
        assertFalse("terminal" in main.slots.ids())
        assertFalse("terminal" in state.saved)
    }

    @Test fun draggingTheEmptyStripMovesTheWholeStack() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        val terminal = bounds(tab("Terminal"))
        val d = density.density
        drag(Offset(terminal.right + 20f * d, terminal.center.y), Offset(3f * d, 250f * d))
        assertEquals("H[log,terminal|explorer|editor|properties]", state.shape())
    }

    @Test fun aPanelKeepsItsStateWhenDraggedToAnotherStack() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        onNodeWithTag("content-log").performClick()
        onNodeWithTag("content-log").performClick()
        waitForIdle()
        onNodeWithTag("count-log", useUnmergedTree = true).assertTextEquals("log 2")
        dragTab("Log", body("explorer").center)
        assertEquals("H[explorer,log|V[editor|terminal]|properties]", state.shape())
        onNodeWithTag("count-log", useUnmergedTree = true).assertTextEquals("log 2")
        // And through the menu, to a new split along the edge.
        tab("Log").performMouseInput { rightClick(center) }
        waitForIdle()
        onNode(hasText("Move to Top") and hasClickAction()).performClick()
        waitForIdle()
        onNodeWithTag("count-log", useUnmergedTree = true).assertTextEquals("log 2")
        // An inactive tab keeps its state as well.
        tab("Explorer").performClick()
        state.activate("log")
        waitForIdle()
        onNodeWithTag("count-log", useUnmergedTree = true).assertTextEquals("log 2")
    }

    @Test fun theFloatButtonFloatsAtTheStateLevelAndDockReturns() = runComposeUiTest {
        val state = DockState(ide())
        host(state)
        onNode(hasContentDescription("Float Editor") and hasClickAction()).performClick()
        waitForIdle()
        assertTrue(state.isFloating("editor"))
        val f = state.layout.floating.single()
        assertTrue(f.size.width.value >= DockSpec.FloatMin.width.value)
        state.dock("editor")
        waitForIdle()
        assertEquals("H[explorer|V[editor|log,terminal]|properties]", state.shape())
    }

    @Test fun rightToLeftMirrorsTheGroupsTheMenuAndTheEdges() = runComposeUiTest {
        val state = DockState(dockLayout { split(Horizontal) { stack("a"); stack("b") } })
        setBtContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(Modifier.size(900.dp, 600.dp)) { DockLayout(state, listOf(panel("a"), panel("b"), panel("c")), Modifier.size(800.dp, 500.dp)) }
            }
        }
        waitForIdle()
        // The first group is on the right.
        assertTrue(body("a").left > body("b").left)
        // "Move to Left" docks at the end side, which is on the left.
        tab("A").performMouseInput { rightClick(center) }
        waitForIdle()
        onNode(hasText("Move to Left") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals("H[b|a]", state.shape())
        assertTrue(body("a").left < body("b").left)
        // Dragging to the physical right edge docks at the start side.
        val d = density.density
        dragTab("A", Offset(797f * d, 250f * d))
        assertEquals("H[a|b]", state.shape())
    }

    @Test fun anEmptyLayoutShowsTheEmptyContent() = runComposeUiTest {
        val state = DockState(DockLayoutModel())
        host(state, emptyList())
        onNode(hasText("No panels open")).assertExists()
        state.show("a")
        waitForIdle()
        onNode(hasText("No panels open")).assertDoesNotExist()
    }

    // ---- long titles ----

    /** 200 characters, no spaces: the name of a file. */
    private val longTitle = "firmware_board_rev_c_".repeat(10).take(196) + ".bin"

    private fun file(title: String = longTitle) = DockPanel("file", title) { Box(Modifier.fillMaxSize().testTag("content-file")) }

    /** The bubble of the tooltip that says [text], if it shows (the tab itself says it by its content description, not as text). */
    private fun ComposeUiTest.tooltip(text: String) = onNode(hasText(text) and SemanticsMatcher.keyNotDefined(SemanticsProperties.ContentDescription))

    private fun ComposeUiTest.restOn(n: SemanticsNodeInteraction) {
        n.performMouseInput { moveTo(center) }
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
    }

    @Test fun aVeryLongTitleTakesNoMoreThanTheGreatestWidth() = runComposeUiTest {
        val stack = dockLayout { stack("file", "log", "terminal") }
        var title by mutableStateOf("File")
        val state = DockState(stack)
        setBtContent {
            Box(Modifier.size(900.dp, 600.dp)) { DockLayout(state, listOf(file(title), panel("log"), panel("terminal")), Modifier.size(500.dp, 300.dp)) }
        }
        waitForIdle()
        fun buttons() = listOf("Float $title", "Close $title").map { bounds(onNode(hasContentDescription(it) and hasClickAction())) }
        val before = buttons()
        title = longTitle
        waitForIdle()
        val d = density.density
        val tab = bounds(tab(longTitle)) // assistive technology is told the whole title
        assertEquals(240f * d, tab.width, 0.5f)
        // The other tabs follow it, whole and inside the strip, and the buttons are where they were.
        val log = bounds(tab("Log"))
        val terminal = bounds(tab("Terminal"))
        assertEquals(tab.right, log.left, 0.5f)
        assertEquals(log.right, terminal.left, 0.5f)
        assertTrue(terminal.right <= before[0].left, "Terminal ends at ${terminal.right}, Float starts at ${before[0].left}")
        assertEquals(before, buttons())
        // Its own controls work.
        onNode(hasContentDescription("Close $longTitle") and hasClickAction()).performClick()
        waitForIdle()
        assertFalse(state.isVisible("file"))
    }

    @Test fun aCutTitleIsWholeInItsTabsTooltip() = runComposeUiTest {
        host(DockState(dockLayout { stack("file", "log") }), listOf(file(), panel("log")))
        tooltip(longTitle).assertDoesNotExist()
        restOn(tab(longTitle))
        tooltip(longTitle).assertExists()
        assertTrue(bounds(tooltip(longTitle)).top > bounds(tab(longTitle)).bottom, "below the tab")
        restOn(tab("Log")) // a title that shows whole needs none
        tooltip(longTitle).assertDoesNotExist()
        tooltip("Log").assertDoesNotExist()
    }

    @Test fun aTitleGetsATooltipExactlyWhenItIsCut() = runComposeUiTest {
        // 240 less 2 × 12 padding is 216 px: 30 cells of 7.2.
        for (n in 28..33) {
            val title = longTitle.take(n)
            host(DockState(dockLayout { stack("file", "log") }), listOf(file(title), panel("log")))
            restOn(tab("Log"))
            restOn(tab(title))
            assertEquals(minOf(n * 7.2f + 24f, 240f), bounds(tab(title)).width / density.density, 1f, "$n letters")
            if (n > 30) tooltip(title).assertExists("$n letters") else tooltip(title).assertDoesNotExist()
        }
    }

    @Test fun aLongRightToLeftTitleIsWholeInItsTooltip() = runComposeUiTest {
        val title = List(5) { "\u0645\u0644\u0641 \u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A" }.joinToString(" ")
        host(DockState(dockLayout { stack("file", "log") }), listOf(file(title), panel("log")))
        assertEquals(240f, bounds(tab(title)).width / density.density, 0.5f)
        restOn(tab(title))
        // Longer than a line of the tooltip, so it stands on lines of the greatest width. How many it takes, and how high they
        // are, is up to the font that the machine has for these letters.
        val b = bounds(tooltip(title))
        assertEquals(240f, b.width / density.density, 0.5f)
        val layouts = mutableListOf<TextLayoutResult>()
        tooltip(title).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val text = layouts.single()
        val lines = 0 until text.lineCount
        fun width(line: Int) = text.getLineRight(line) - text.getLineLeft(line)
        val said = lines.joinToString { "${text.getLineStart(it)} to ${text.getLineEnd(it)}: ${text.getLineLeft(it)}..${text.getLineRight(it)}" }
        assertTrue(text.lineCount > 1, said)
        assertEquals(title.length, text.getLineEnd(lines.last), said)
        assertFalse(text.hasVisualOverflow || lines.any(text::isLineEllipsized), said)
        // Each line stands inside the bubble and is filled (it and the next would not fit on one), and all of them make its height.
        val space = text.getBoundingBox(title.indexOf(' ')).width
        for (i in lines) assertTrue(text.getLineLeft(i) >= -0.5f && text.getLineRight(i) <= b.width + 0.5f, said)
        for (i in lines.drop(1)) assertTrue(width(i - 1) + space + width(i) > b.width, said)
        assertEquals(text.getLineBottom(lines.last), b.height, 1f, said)
    }

    @Test fun aLineBreakInATitleIsASpaceInTheTab() = runComposeUiTest {
        fun strip(title: String) = BtRenderer.render(500, dark = false, scale = 2, heightDp = 120) {
            DockLayout(remember { DockState(dockLayout { stack("file", "log") }) }, listOf(DockPanel("file", title) { }, DockPanel("log", "Log") { }), Modifier.size(500.dp, 120.dp))
        }.png
        for (end in listOf("second line", "second line, too long for a tab")) for (br in listOf("\n", "\r\n", "\u2028")) {
            assertContentEquals(strip("first line $end"), strip("first line$br$end"), end)
        }
        // Assistive technology and the tooltip of a cut title have the title as it is.
        val title = "first line\nsecond line, too long for a tab"
        host(DockState(dockLayout { stack("file", "log") }), listOf(file(title), panel("log")))
        restOn(tab(title))
        assertEquals(32f, bounds(tooltip(title)).height / density.density, 0.5f)
    }

    @Test fun theKeyboardReachesTheWholeTitleToo() = runComposeUiTest {
        host(DockState(dockLayout { stack("log", "file") }), listOf(file(), panel("log")))
        tab("Log").performClick()
        root().performMouseInput { moveTo(Offset(880f, 580f)) }
        waitForIdle()
        keys(tab("Log"), Key.DirectionRight)
        tab(longTitle).assertIsFocused()
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        tooltip(longTitle).assertExists()
        keys(tab(longTitle), Key.Escape) // hides it and leaves the focus
        tooltip(longTitle).assertDoesNotExist()
        tab(longTitle).assertIsFocused()
        keys(tab(longTitle), Key.DirectionRight) // wraps
        keys(tab("Log"), Key.DirectionLeft)
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        tooltip(longTitle).assertExists()
        // It gives way to the panel menu.
        keys(tab(longTitle), Key.F10, shift = true)
        onNode(hasText("Move to Left") and hasClickAction()).assertExists()
        tooltip(longTitle).assertDoesNotExist()
        keys(onNode(hasText("Close") and hasClickAction()), Key.Escape)
        keys(tab(longTitle), Key.Delete)
        tab(longTitle).assertDoesNotExist()
        tooltip(longTitle).assertDoesNotExist()
    }

    @Test fun aTabWithACutTitleIsPressedAndDraggedAsAnyOther() = runComposeUiTest {
        val state = DockState(dockLayout { split(Horizontal) { stack("log", "file"); stack("editor") } })
        host(state, listOf(file(), panel("log"), panel("editor")))
        restOn(tab(longTitle))
        tooltip(longTitle).assertExists()
        // A press closes the tooltip (it does not come back while the pointer stays) and activates the panel.
        root().performMouseInput { press(); release() }
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        assertEquals("file", state.layout.stackOf("file")!!.active)
        tooltip(longTitle).assertDoesNotExist()
        // The drag shows its chip, and no tooltip.
        val from = bounds(tab(longTitle)).center
        val to = body("editor").center
        drag(from, to, release = false)
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        assertTrue(state.isDragging)
        tooltip(longTitle).assertExists() // one node with this text: the chip
        root().performMouseInput { release() }
        waitForIdle()
        assertEquals("H[log|editor,file]", state.shape())
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        tooltip(longTitle).assertDoesNotExist()
    }

    @Test fun theActiveTabIsScrolledIntoViewPastTabsWithLongTitles() = runComposeUiTest {
        val titles = (0..5).map { "$it$longTitle" }
        val state = DockState(dockLayout { stack(*titles.indices.map { "p$it" }.toTypedArray(), active = "p0") })
        host(state, titles.mapIndexed { i, t -> DockPanel("p$i", t) { } }, DpSize(400.dp, 200.dp))
        val d = density.density
        val float = bounds(onNode(hasContentDescription("Float ${titles[0]}") and hasClickAction())).left
        for (i in listOf(5, 2, 0, 3)) {
            state.activate("p$i")
            waitForIdle()
            val t = bounds(tab(titles[i]))
            assertEquals(240f * d, t.width, 0.5f)
            assertTrue(t.left >= -0.5f && t.right <= float + 0.5f, "tab $i from ${t.left} to ${t.right}, the buttons from $float")
        }
    }

    // ---- a tab's own tooltip and accessible name ----

    private fun changedFile(tooltip: String? = "/home/work/firmware/main.c", accessibleName: String? = "main.c, changed") =
        DockPanel("file", "● main.c", tooltip = tooltip, accessibleName = accessibleName) { Box(Modifier.fillMaxSize().testTag("content-file")) }

    @Test fun aTabsOwnTooltipShowsAlthoughTheTitleIsNotCut() = runComposeUiTest {
        host(DockState(dockLayout { stack("file", "log") }), listOf(changedFile(), panel("log")))
        restOn(tab("main.c, changed"))
        tooltip("/home/work/firmware/main.c").assertExists()
        restOn(tab("Log"))
        tooltip("/home/work/firmware/main.c").assertDoesNotExist()
        // By keyboard, and away from it with Esc, as a cut title's.
        tab("Log").performClick()
        root().performMouseInput { moveTo(Offset(880f, 580f)) }
        keys(tab("Log"), Key.DirectionLeft)
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        tooltip("/home/work/firmware/main.c").assertExists()
        keys(tab("main.c, changed"), Key.Escape)
        tooltip("/home/work/firmware/main.c").assertDoesNotExist()
    }

    @Test fun aTabsOwnTooltipTakesThePlaceOfACutTitle() = runComposeUiTest {
        host(DockState(dockLayout { stack("file", "log") }), listOf(DockPanel("file", longTitle, tooltip = "/tmp/$longTitle") { }, panel("log")))
        restOn(tab(longTitle))
        tooltip("/tmp/$longTitle").assertExists()
        tooltip(longTitle).assertDoesNotExist()
    }

    @Test fun aBlankTooltipIsNone() = runComposeUiTest {
        host(DockState(dockLayout { stack("file", "cut") }), listOf(changedFile(tooltip = " "), DockPanel("cut", longTitle, tooltip = "") { }))
        restOn(tab("main.c, changed"))
        tooltip(" ").assertDoesNotExist()
        restOn(tab(longTitle)) // cut, so its title is there
        tooltip(longTitle).assertExists()
    }

    @Test fun assistiveTechnologyIsToldTheAccessibleNameWhereverItWasToldTheTitle() = runComposeUiTest {
        val state = DockState(dockLayout { stack("file", "log") })
        host(state, listOf(changedFile(), panel("log")))
        tab("main.c, changed").assertIsSelected()
        for (name in listOf("main.c, changed group", "Float main.c, changed", "Close main.c, changed")) onNode(hasContentDescription(name)).assertExists(name)
        onAllNodes(hasContentDescription("●", substring = true)).assertCountEquals(0)
        // The chip of a drag is drawn, and has the title.
        drag(bounds(tab("main.c, changed")).center, body("file").center, release = false)
        assertEquals("● main.c", state.drag?.title)
        onNode(hasText("● main.c") and SemanticsMatcher.keyNotDefined(SemanticsProperties.Role)).assertExists()
        root().performMouseInput { release() }
        waitForIdle()
        // Without one, the title is the name.
        host(DockState(dockLayout { stack("file") }), listOf(changedFile(accessibleName = null)))
        tab("● main.c").assertExists()
        onNode(hasContentDescription("Close ● main.c")).assertExists()
    }

    @Test fun aTabsOwnTooltipAndNameDrawTheTabAsItWas() = runComposeUiTest {
        fun strip(p: DockPanel) = BtRenderer.render(500, dark = false, scale = 2, heightDp = 120) {
            DockLayout(remember { DockState(dockLayout { stack("file") }) }, listOf(p), Modifier.size(500.dp, 120.dp))
        }.png
        assertContentEquals(strip(DockPanel("file", "● main.c") { }), strip(DockPanel("file", "● main.c", tooltip = "/tmp/main.c", accessibleName = "main.c, changed") { }))
    }

    @Test fun callsThatCompiledWithVersionTwoStillDo() {
        val content: @androidx.compose.runtime.Composable () -> Unit = { }
        val all = listOf(
            DockPanel("a", "A") { },
            DockPanel("a", "A", true, false) { },
            DockPanel("a", "A", true, false, true) { },
            DockPanel("a", "A", true, false, true, content),
            DockPanel("a", "A", true, false, true, { }),
            DockPanel("a", "A", content = content),
            DockPanel(id = "a", title = "A", closable = true, floatable = false, movable = true, content = content),
        )
        assertTrue(all.all { it.title == "A" && it.closable && it.movable && it.tooltip == null && it.accessibleName == null })
    }

    // ---- which panel the user means ----

    /** Hosts ide() and returns the ids the layout tells of, each with the panel that is in front in its group then. */
    private fun ComposeUiTest.told(state: DockState, panels: List<DockPanel> = ids.map { panel(it) }): MutableList<String> {
        val told = mutableListOf<String>()
        setBtContent {
            Box(Modifier.size(900.dp, 600.dp)) {
                DockLayout(state, panels, Modifier.size(800.dp, 500.dp), onTabFocus = {
                    told += it
                    assertEquals(it, state.layout.stackOf(it)?.active, "in front when it is told of")
                })
            }
        }
        waitForIdle()
        return told
    }

    private fun MutableList<String>.take(): List<String> = toList().also { clear() }

    @Test fun aPressOnATabIsToldOfOnceAlsoOnTheOneInFront() = runComposeUiTest {
        val told = told(DockState(ide()))
        assertEquals(emptyList(), told.take(), "nothing by itself")
        tab("Log").performClick() // in front in its group
        waitForIdle()
        assertEquals(listOf("log"), told.take())
        tab("Log").performClick() // and has the focus now
        waitForIdle()
        assertEquals(listOf("log"), told.take())
        tab("Terminal").performClick()
        waitForIdle()
        assertEquals(listOf("terminal"), told.take())
        tab("Editor").performClick() // in front in another group
        waitForIdle()
        assertEquals(listOf("editor"), told.take())
        // With the secondary button, which brings it to the front and opens its menu.
        tab("Log").performMouseInput { rightClick(center) }
        waitForIdle()
        assertEquals(listOf("log"), told.take())
        keys(onNode(hasText("Close") and hasClickAction()), Key.Escape)
        assertEquals(emptyList(), told.take(), "the menu closed")
    }

    @Test fun aClickByAssistiveTechnologyIsToldOfOnce() = runComposeUiTest {
        val told = told(DockState(ide()))
        tab("Terminal").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(listOf("terminal"), told.take())
        tab("Editor").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(listOf("editor"), told.take())
    }

    @Test fun theKeyboardIsToldOfOnceForEachTabItComesTo() = runComposeUiTest {
        val told = told(DockState(ide()))
        tab("Log").performClick()
        waitForIdle()
        told.clear()
        keys(tab("Log"), Key.DirectionRight)
        assertEquals(listOf("terminal"), told.take())
        keys(tab("Terminal"), Key.MoveEnd) // there already
        assertEquals(emptyList(), told.take())
        keys(tab("Terminal"), Key.DirectionLeft)
        assertEquals(listOf("log"), told.take())
        // Two before the layout composes again.
        tab("Log").performKeyInput { pressKey(Key.DirectionRight); pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertEquals(listOf("terminal", "log"), told.take())
        keys(tab("Log"), Key.F10, shift = true) // the panel menu, and back
        keys(onNode(hasText("Close") and hasClickAction()), Key.Escape)
        tab("Log").assertIsFocused()
        assertEquals(emptyList(), told.take(), "the menu")
    }

    @Test fun tabIntoAStripIsToldOf() = runComposeUiTest {
        val state = DockState(dockLayout { split(Horizontal) { stack("a", "b", active = "b"); stack("c") } })
        val told = told(state, listOf(panel("a"), panel("b"), panel("c")))
        tab("B").performClick()
        waitForIdle()
        told.clear()
        // Float, Close, the content, the divider, and what else there is, up to the next strip.
        var n = 0
        while (told.isEmpty() && n++ < 12) root().performKeyInput { pressKey(Key.Tab) }.also { waitForIdle() }
        tab("C").assertIsFocused()
        assertEquals(listOf("c"), told.take())
        n = 0
        while (told.isEmpty() && n++ < 12) root().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }.also { waitForIdle() }
        tab("B").assertIsFocused()
        assertEquals(listOf("b"), told.take())
    }

    @Test fun aPressOnTheStripBesideTheTabsMeansThePanelInFront() = runComposeUiTest {
        val state = DockState(ide().activate("terminal"))
        val told = told(state)
        val beside = bounds(tab("Terminal")).let { Offset(it.right + 20f * density.density, it.center.y) }
        repeat(2) {
            root().performMouseInput { moveTo(beside); press(); release() }
            waitForIdle()
            assertEquals(listOf("terminal"), told.take())
        }
    }

    @Test fun aDragIsToldOfAsTheOnePressItStartsWith() = runComposeUiTest {
        val state = DockState(ide())
        val told = told(state)
        dragTab("Properties", body("editor").center)
        assertEquals("H[explorer|V[editor,properties|log,terminal]]", state.shape())
        assertEquals(listOf("properties"), told.take())
        val terminal = bounds(tab("Terminal"))
        val d = density.density
        drag(Offset(terminal.right + 20f * d, terminal.center.y), Offset(3f * d, 250f * d)) // the whole group
        assertEquals(listOf("log"), told.take())
    }

    @Test fun whatTheApplicationDoesIsNotToldOfNorIsAPanelLeftInFront() = runComposeUiTest {
        val state = DockState(ide())
        val told = told(state)
        state.activate("terminal")
        waitForIdle()
        state.close("terminal")
        waitForIdle()
        state.show("terminal")
        waitForIdle()
        state.move("terminal", DockTarget.Edge(DockSide.Bottom))
        waitForIdle()
        onNode(hasContentDescription("Close Explorer") and hasClickAction()).performClick()
        waitForIdle()
        root().performMouseInput { val c = bounds(tab("Properties")).center; moveTo(c); press(MouseButton.Tertiary); release(MouseButton.Tertiary) }
        waitForIdle()
        onNodeWithTag("content-editor").performClick() // the application sees this itself
        waitForIdle()
        assertEquals(emptyList(), told.take())
    }

    @Test fun tabsInAFloatingWindowAreToldOfToo() = runComposeUiTest {
        // As a floating window shows its tree (DockFloatingWindow): a host and slots of its own, with the layout's state.
        val state = DockState(
            dockLayout {
                stack("editor")
                floating(DpOffset(900.dp, 100.dp), DpSize(300.dp, 200.dp)) { stack("log", "terminal") }
            },
        )
        val panels = listOf("editor", "log", "terminal").map { panel(it) }
        val told = mutableListOf<String>()
        setBtContent {
            Row(Modifier.size(900.dp, 300.dp)) {
                DockLayout(state, panels, Modifier.size(400.dp, 300.dp), onTabFocus = { told += it })
                Box(Modifier.size(400.dp, 300.dp)) {
                    val f = state.layout.floating.single()
                    val slots = remember { DockSlots(state, mutableStateOf(panels.associateBy { it.id })) }
                    DockNodeView(state, slots, remember { DockHost(f.id, slots) }, f.root)
                }
            }
        }
        waitForIdle()
        tab("Log").performClick()
        waitForIdle()
        keys(tab("Log"), Key.DirectionRight)
        assertEquals(listOf("log", "terminal"), told)
    }

    @Test fun theCallbackOfTheLatestCompositionIsCalled() = runComposeUiTest {
        val told = mutableListOf<String>()
        var name by mutableStateOf("first")
        val state = DockState(ide())
        setBtContent { DockLayout(state, ids.map { panel(it) }, Modifier.size(800.dp, 500.dp), onTabFocus = { told += "$name $it" }) }
        waitForIdle()
        tab("Editor").performClick()
        name = "second"
        waitForIdle()
        tab("Editor").performClick()
        waitForIdle()
        assertEquals(listOf("first editor", "second editor"), told)
    }
}
