package org.boxtheta.ui.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.MouseButton
import androidx.compose.ui.test.MouseInjectionScope
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import org.boxtheta.ui.testkit.MenuKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Undo, the clipboard, the add-node and context menus, snapping and wire re-grabbing, with keys and the pointer. */
@OptIn(ExperimentalTestApi::class)
class GraphEditingTest {
    private val schema = GraphFixtures.schema()

    private fun Harness.port(node: String, port: String, dir: PortDirection): Offset =
        viewport.worldToView(GraphGeometry(graph, schema).portCenter(PortKey(PortRef(node, port), dir))!!)

    private fun Harness.header(id: String): Offset = graph.node(id)!!.position.let { viewport.worldToView(Offset(it.x + 60f, it.y + 12f)) }

    private fun ComposeUiTest.mouse(block: MouseInjectionScope.() -> Unit) {
        canvas().performMouseInput(block)
        waitForIdle()
    }

    private fun MouseInjectionScope.drag(from: Offset, to: Offset, steps: Int = 8) {
        moveTo(from)
        press()
        for (i in 1..steps) moveTo(from + (to - from) * (i / steps.toFloat()))
        release()
    }

    private fun ComposeUiTest.select(h: Harness, vararg ids: String) {
        runOnIdle { h.selection.set(nodes = ids.toSet()) }
        canvas().requestFocus()
        waitForIdle()
    }

    private val inAddMenu = hasAnyAncestor(hasContentDescription(GraphMenuText.ADD_NODE_MENU))

    // ------------------------------------------------------------------ undo and redo

    @Test fun undoAndRedoKeys() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.Z, primaryKey)
        assertTrue("Nothing to undo" in announced(), announced())
        press(Key.DirectionRight) // c1 at (40, 40)
        press(Key.DirectionRight, Key.AltLeft)
        assertEquals(GraphPoint(56f, 40f), h.graph.node("c1")!!.position)
        press(Key.Z, primaryKey)
        assertEquals(GraphPoint(40f, 40f), h.graph.node("c1")!!.position)
        assertTrue("Undone" in announced())
        press(Key.Z, primaryKey, Key.ShiftLeft)
        assertEquals(GraphPoint(56f, 40f), h.graph.node("c1")!!.position)
        press(Key.Z, primaryKey)
        press(Key.Y, Key.CtrlLeft) // Ctrl+Y redoes on every platform
        assertEquals(GraphPoint(56f, 40f), h.graph.node("c1")!!.position)
        press(Key.Y, primaryKey)
        assertTrue("Nothing to redo" in announced())
        // Undo and redo do not go through the filter: it saw the one move.
        assertEquals(1, h.edits.size)
    }

    @Test fun aDragIsOneUndoStep() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { drag(h.header("add"), h.header("add") + Offset(70f, 30f), steps = 12) }
        assertEquals(GraphPoint(370f, 150f), h.graph.node("add")!!.position)
        assertEquals(1, h.state.history.undoCount)
        press(Key.Z, primaryKey)
        assertEquals(GraphPoint(300f, 120f), h.graph.node("add")!!.position)
    }

    @Test fun typingInAFieldIsOneStepPerVisit() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        pressAll(Key.DirectionRight, Key.DirectionRight, Key.DirectionRight) // Format
        pressAll(Key.Enter, Key.Tab, Key.Tab) // into the Template field
        val field = onNode(hasSetTextAction() and isFocused())
        field.performTextInput("a")
        field.performTextInput("b")
        field.performTextInput("c")
        waitForIdle()
        assertEquals(JsonString("abcsum = {}"), h.graph.node("fmt")!!.values["template"])
        assertEquals(1, h.state.history.undoCount)
        field.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        canvas().assertIsFocused()
        press(Key.Enter) // back into the field: a new visit
        onNode(hasSetTextAction() and isFocused()).performTextInput("d")
        waitForIdle()
        assertEquals(2, h.state.history.undoCount)
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        press(Key.Z, primaryKey)
        assertEquals(JsonString("abcsum = {}"), h.graph.node("fmt")!!.values["template"])
        press(Key.Z, primaryKey)
        assertEquals(JsonString("sum = {}"), h.graph.node("fmt")!!.values["template"])
    }

    // ------------------------------------------------------------------ clipboard

    @Test fun copyThenPasteAddsACopyWithNewIdsAndItsInnerWires() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        select(h, "c1", "add")
        press(Key.C, primaryKey)
        val text = assertNotNull(h.clipboard.text)
        val piece = Graph.fromJson(text, schema).graphOrNull()!!
        assertEquals(setOf("c1", "add"), piece.nodes.map { it.id }.toSet())
        assertEquals(listOf("w1"), piece.connections.map { it.id }) // only the wire between them
        press(Key.V, primaryKey)
        assertEquals(8, h.graph.nodes.size)
        val added = h.selection.nodes
        assertEquals(2, added.size)
        assertTrue(added.none { it == "c1" || it == "add" })
        val copyOfC1 = h.graph.nodes.single { it.id in added && it.type == "constant" }
        val copyOfAdd = h.graph.nodes.single { it.id in added && it.type == "add" }
        // Offset by two grid steps from the original; values kept.
        assertEquals(GraphPoint(72f, 72f), copyOfC1.position)
        assertEquals(JsonNumber.of(2), copyOfC1.values["value"])
        val wire = h.graph.connectionsInto(PortRef(copyOfAdd.id, "a")).single()
        assertEquals(PortRef(copyOfC1.id, "value"), wire.from)
        assertTrue(wire.id != "w1")
        // One undo step takes the whole paste back.
        press(Key.Z, primaryKey)
        assertEquals(6, h.graph.nodes.size)
    }

    @Test fun pasteGoesToThePointer() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        select(h, "c2")
        press(Key.C, primaryKey)
        mouse { moveTo(Offset(700f, 460f)) }
        press(Key.V, primaryKey)
        val pasted = h.graph.node(h.selection.nodes.single())!!
        assertEquals(GraphPoint(700f, 460f), pasted.position)
    }

    @Test fun cutRemovesAndPasteBringsBackAndDuplicateCopies() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        select(h, "cmp")
        press(Key.X, primaryKey)
        assertNull(h.graph.node("cmp"))
        assertTrue("Cut 1 node" in announced(), announced())
        press(Key.V, primaryKey)
        assertEquals(GraphPoint(572f, 282f), h.graph.node("cmp")!!.position) // its id was free again
        press(Key.D, primaryKey)
        assertEquals(7, h.graph.nodes.size)
        val dup = h.graph.node(h.selection.nodes.single())!!
        assertEquals("compare", dup.type)
        assertEquals(GraphPoint(604f, 314f), dup.position)
    }

    @Test fun foreignOrBrokenClipboardTextIsIgnored() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        for (garbage in listOf("hello", "{\"format\":\"boxtheta.graph\"", "{\"format\":\"other\",\"version\":1}", "[1,2,3]", "")) {
            h.clipboard.text = garbage
            press(Key.V, primaryKey)
            assertTrue("Nothing to paste" in announced(), "$garbage: ${announced()}")
        }
        h.clipboard.entry = null
        press(Key.V, primaryKey)
        assertTrue(h.edits.isEmpty())
        // Copy with nothing selected says so and leaves the clipboard alone.
        h.clipboard.text = "keep"
        press(Key.C, primaryKey)
        assertEquals("keep", h.clipboard.text)
    }

    @Test fun readOnlyCopiesButDoesNotPasteOrCut() = runComposeUiTest {
        val h = Harness()
        showEditor(h, readOnly = true)
        select(h, "c1")
        press(Key.C, primaryKey)
        assertNotNull(h.clipboard.text)
        pressAll(Key.V, Key.X, Key.D)
        press(Key.V, primaryKey)
        press(Key.X, primaryKey)
        press(Key.D, primaryKey)
        assertTrue(h.edits.isEmpty())
    }

    // ------------------------------------------------------------------ add-node menu

    @Test fun shiftAOpensTheMenuTypingFiltersAndEnterAdds() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.A, Key.ShiftLeft)
        val search = onNode(hasSetTextAction() and isFocused())
        search.assertExists()
        // Grouped by category, in the schema's order.
        onAllNodes(hasText("Math", ignoreCase = true) and inAddMenu, useUnmergedTree = true).assertCountEquals(1)
        search.performTextInput("comp")
        waitForIdle()
        onAllNodes(hasText("Constant") and inAddMenu, useUnmergedTree = true).assertCountEquals(0)
        search.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        val added = assertIs<GraphEdit.AddNode>(h.edits.single()).node
        assertEquals("compare", added.type)
        assertEquals(setOf(added.id), h.selection.nodes)
        onAllNodes(inAddMenu).assertCountEquals(0)
        canvas().assertIsFocused()
    }

    @Test fun arrowsPickTheTypeAndEscapeCloses() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.A, Key.ShiftLeft)
        val search = onNode(hasSetTextAction() and isFocused())
        search.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onAllNodes(inAddMenu).assertCountEquals(0)
        canvas().assertIsFocused()
        assertTrue(h.edits.isEmpty())
        press(Key.A, Key.ShiftLeft)
        onNode(hasSetTextAction() and isFocused()).performKeyInput {
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionDown)
            pressKey(Key.DirectionUp)
            pressKey(Key.Enter)
        }
        waitForIdle()
        assertEquals("add", assertIs<GraphEdit.AddNode>(h.edits.single()).node.type)
        // Page Down goes a page on (here: to the last type), Page Up back to the first; Tab closes.
        canvas().requestFocus()
        press(Key.A, Key.ShiftLeft)
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.PageDown) }
        assertTrue(onAllNodes(hasStateDescription("Probe")).fetchSemanticsNodes().isNotEmpty())
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.PageUp) }
        assertTrue(onAllNodes(hasStateDescription("Constant")).fetchSemanticsNodes().isNotEmpty())
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onAllNodes(inAddMenu).assertCountEquals(0)
        assertEquals(1, h.edits.size)
    }

    @Test fun secondaryClickOnTheCanvasAddsWhereItWasClicked() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { moveTo(Offset(880f, 470f)); press(MouseButton.Secondary); release(MouseButton.Secondary) }
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        val added = assertIs<GraphEdit.AddNode>(h.edits.single()).node
        assertEquals("constant", added.type)
        assertEquals(GraphPoint(880f, 470f), added.position)
    }

    @Test fun aWireDroppedOnTheCanvasOffersOnlyTypesThatTakeIt() = runComposeUiTest {
        val h = Harness()
        showEditor(h, hook = false)
        mouse { drag(h.port("cmp", "above", PortDirection.Output), Offset(860f, 470f)) }
        // A Boolean output: Log (its "when" input) and Probe (any) take it; Constant, Add, Format, Compare do not.
        for (t in listOf("Constant", "Add", "Format", "Compare")) onAllNodes(hasText(t) and inAddMenu, useUnmergedTree = true).assertCountEquals(0)
        onAllNodes(hasText("Log") and inAddMenu, useUnmergedTree = true).assertCountEquals(1)
        onAllNodes(hasText("Probe") and inAddMenu, useUnmergedTree = true).assertCountEquals(1)
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        val batch = assertIs<GraphEdit.Batch>(h.edits.single())
        val node = assertIs<GraphEdit.AddNode>(batch.edits[0]).node
        assertEquals("log", node.type)
        val wire = h.graph.connectionsInto(PortRef(node.id, "when")).single()
        assertEquals(PortRef("cmp", "above"), wire.from)
        // The new node's port sits where the wire was dropped.
        val at = GraphGeometry(h.graph, schema).portCenter(PortKey(PortRef(node.id, "when"), PortDirection.Input))!!
        assertEquals(Offset(860f, 470f), at)
    }

    @Test fun addNodeMenuCanBeOpenedFromCode() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        runOnIdle { h.state.openAddNodeMenu(GraphPoint(100f, 420f)) }
        waitForIdle()
        onNode(hasSetTextAction() and isFocused()).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(GraphPoint(100f, 420f), assertIs<GraphEdit.AddNode>(h.edits.single()).node.position)
    }

    // ------------------------------------------------------------------ context menus

    @Test fun nodeContextMenuDuplicatesAndDeletes() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        mouse { moveTo(h.header("cmp")); press(MouseButton.Secondary); release(MouseButton.Secondary) }
        assertEquals(setOf("cmp"), h.selection.nodes)
        onNode(hasText(GraphMenuText.DUPLICATE)).performClick()
        waitForIdle()
        assertEquals(7, h.graph.nodes.size)
        mouse { moveTo(h.header("cmp")); press(MouseButton.Secondary); release(MouseButton.Secondary) }
        onNode(hasText(GraphMenuText.DELETE)).performClick()
        waitForIdle()
        assertNull(h.graph.node("cmp"))
    }

    @Test fun wireContextMenuDisconnects() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        val geo = GraphGeometry(h.graph, schema)
        val mid = geo.wire(h.graph.connection("w5")!!)!!.point(0.5f)
        mouse { moveTo(h.viewport.worldToView(mid)); press(MouseButton.Secondary); release(MouseButton.Secondary) }
        onNode(hasText(GraphMenuText.DISCONNECT)).performClick()
        waitForIdle()
        assertNull(h.graph.connection("w5"))
    }

    @Test fun theMenuKeyOpensTheMenuOfTheFocusedNode() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.DirectionRight) // c1
        press(MenuKey)
        onNode(hasText(GraphMenuText.COPY)).assertExists()
        onNode(hasText(GraphMenuText.COPY)).performClick()
        waitForIdle()
        assertNotNull(h.clipboard.text)
    }

    @Test fun shiftF10WithNothingFocusedOpensTheAddNodeMenu() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        canvas().requestFocus()
        press(Key.F10, Key.ShiftLeft)
        onNode(hasSetTextAction() and isFocused()).assertExists()
    }

    // ------------------------------------------------------------------ snapping

    @Test fun draggingSnapsToTheGridAndAltInvertsIt() = runComposeUiTest {
        val h = Harness()
        showEditor(h, snapToGrid = true)
        mouse { drag(h.header("add"), h.header("add") + Offset(23f, 5f)) }
        assertEquals(GraphPoint(320f, 128f), h.graph.node("add")!!.position)
        canvas().performKeyInput { keyDown(Key.AltLeft) }
        mouse { drag(h.header("add"), h.header("add") + Offset(23f, 5f)) }
        canvas().performKeyInput { keyUp(Key.AltLeft) }
        assertEquals(GraphPoint(343f, 133f), h.graph.node("add")!!.position)
    }

    @Test fun keyboardMovesGoToTheNextGridLine() = runComposeUiTest {
        val h = Harness()
        showEditor(h, snapToGrid = true)
        canvas().requestFocus()
        press(Key.DirectionRight) // c1 at (40, 40): between lines
        press(Key.DirectionRight, Key.AltLeft)
        assertEquals(GraphPoint(48f, 40f), h.graph.node("c1")!!.position)
        press(Key.DirectionRight, Key.AltLeft)
        assertEquals(GraphPoint(64f, 40f), h.graph.node("c1")!!.position)
        press(Key.DirectionDown, Key.AltLeft, Key.ShiftLeft) // the next major line (64)
        assertEquals(GraphPoint(64f, 64f), h.graph.node("c1")!!.position)
        press(Key.DirectionUp, Key.AltLeft, Key.ShiftLeft)
        assertEquals(GraphPoint(64f, 0f), h.graph.node("c1")!!.position)
    }

    // ------------------------------------------------------------------ re-grabbing wires

    @Test fun pressingAConnectedInputPicksUpItsWire() = runComposeUiTest {
        val h = Harness()
        showEditor(h)
        val original = h.graph
        // Back where it was: nothing changes.
        mouse { drag(h.port("add", "a", PortDirection.Input), h.port("add", "a", PortDirection.Input) + Offset(0.5f, 0.5f), steps = 1) }
        mouse { drag(h.port("add", "a", PortDirection.Input), h.port("add", "a", PortDirection.Input)) }
        assertTrue(h.edits.isEmpty())
        // Onto another input: the same wire (same id) now ends there; the input it replaced lost its wire.
        mouse { drag(h.port("add", "a", PortDirection.Input), h.port("cmp", "value", PortDirection.Input)) }
        val w1 = h.graph.connection("w1")!!
        assertEquals(PortRef("c1", "value"), w1.from)
        assertEquals(PortRef("cmp", "value"), w1.to)
        assertNull(h.graph.connection("w4"))
        press(Key.Z, primaryKey)
        assertEquals(original, h.graph)
        // Onto empty canvas: disconnected, and the hook is not called.
        mouse { drag(h.port("add", "b", PortDirection.Input), Offset(860f, 470f)) }
        assertNull(h.graph.connection("w2"))
        assertTrue(h.drops.isEmpty())
    }

    // ------------------------------------------------------------------ node widths

    @Test fun nodeTypesCanSetTheirWidth() {
        val wide = NodeType("wide", "Wide", inputs = listOf(GraphPort.input("in", "number")), width = 320f)
        val s = GraphSchema(GraphFixtures.schema().portTypes, listOf(wide))
        val g = Graph(listOf(s.newNode("wide", "w", GraphPoint(0f, 0f))))
        val geo = GraphGeometry(g, s)
        assertEquals(320f, geo.nodeBounds(g.node("w")!!).width)
        assertEquals(GraphEditorSpec.NodeWidth.value, GraphGeometry(GraphFixtures.sample(), schema).nodeBounds(GraphFixtures.sample().node("c1")!!).width)
        assertFalse(runCatching { NodeType("x", "X", width = 0f) }.isSuccess)
    }
}
