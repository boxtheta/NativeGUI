package org.boxtheta.ui.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Undo and redo on [GraphEditorState] and the reusable [GraphHistory]. */
class GraphHistoryTest {
    private val schema = GraphFixtures.schema()
    private val frame = GraphFrame("f1", "Inputs", GraphPoint(0f, 0f), 300f, 400f)
    private fun sample() = GraphFixtures.sample(schema).copy(frames = listOf(frame))

    /** Applies [edit], then undoes and redoes it: each step lands exactly on the graph before or after. */
    private fun roundTrip(edit: GraphEdit) {
        val state = GraphEditorState(sample(), schema)
        val before = state.graph
        assertTrue(state.apply(edit), "applied $edit")
        val after = state.graph
        assertNotEquals(before, after, "$edit changes the graph")
        assertTrue(state.canUndo)
        assertTrue(state.undo())
        assertEquals(before, state.graph, "undo of $edit")
        assertTrue(state.canRedo)
        assertTrue(state.redo())
        assertEquals(after, state.graph, "redo of $edit")
        assertTrue(state.undo())
        assertEquals(before, state.graph)
    }

    @Test fun everyEditKindUndoesAndRedoes() {
        val n = schema.newNode("probe", "p1", GraphPoint(10f, 10f))
        listOf(
            GraphEdit.AddNode(n),
            GraphEdit.AddNode(n, 0),
            GraphEdit.RemoveNodes(setOf("add")), // takes its four wires along
            GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(1f, 2f), "fmt" to GraphPoint(3f, 4f))),
            GraphEdit.SetNodeValue("c1", "value", JsonNumber.of(7)),
            GraphEdit.SetNodeValue("c1", "value", null),
            GraphEdit.SetNodeTitle("add", "Sum"),
            GraphEdit.AddConnection(GraphConnection("w9", PortRef("c1", "value"), PortRef("cmp", "value")), 0),
            GraphEdit.RemoveConnections(setOf("w1", "w6")),
            GraphEdit.AddPort("add", PortDirection.Input, GraphPort.input("c", "number"), 1),
            GraphEdit.RemovePort("add", PortDirection.Input, "a"), // takes w1 along
            GraphEdit.SetPort("add", PortDirection.Input, "a", GraphPort.input("x", "number", label = "X")), // renames w1's end
            GraphEdit.AddFrame(GraphFrame("f2", "More", GraphPoint(500f, 0f), 200f, 200f), 0),
            GraphEdit.RemoveFrames(setOf("f1")),
            GraphEdit.SetFrameBounds("f1", GraphPoint(-16f, -16f), 320f, 480f),
            GraphEdit.SetFrameTitle("f1", "Sources"),
            GraphEdit.Batch(listOf(GraphEdit.RemoveConnections(setOf("w5")), GraphEdit.SetNodeTitle("log", "Out"), GraphEdit.RemoveFrames(setOf("f1")))),
        ).forEach(::roundTrip)
    }

    @Test fun portEditsKeepWiresRight() {
        val g = sample()
        val renamed = g.apply(GraphEdit.SetPort("add", PortDirection.Input, "a", GraphPort.input("x", "number")))
        assertEquals(PortRef("add", "x"), renamed.connection("w1")!!.to)
        val removed = g.apply(GraphEdit.RemovePort("add", PortDirection.Output, "result"))
        assertNull(removed.connection("w3"))
        assertNull(removed.connection("w4"))
        // The inverse puts the port back at its place and its wires at theirs.
        assertEquals(g, removed.apply(GraphEdit.RemovePort("add", PortDirection.Output, "result").inverse(g)))
    }

    @Test fun typingInOneFieldIsOneStepUntilSealed() {
        val state = GraphEditorState(sample(), schema)
        val before = state.graph
        for (v in listOf(4, 42, 420)) state.apply(GraphEdit.SetNodeValue("c1", "value", JsonNumber.of(v)))
        assertEquals(1, state.history.undoCount)
        state.history.seal()
        state.apply(GraphEdit.SetNodeValue("c1", "value", JsonNumber.of(1)))
        assertEquals(2, state.history.undoCount)
        state.undo()
        assertEquals(JsonNumber.of(420), state.graph.node("c1")!!.values["value"])
        state.undo()
        assertEquals(before, state.graph)
        // Another key or another node is its own step even unsealed.
        state.apply(GraphEdit.SetNodeTitle("c1", "A"))
        state.apply(GraphEdit.SetNodeTitle("c1", "AB"))
        state.apply(GraphEdit.SetNodeTitle("c2", "C"))
        state.apply(GraphEdit.SetFrameTitle("f1", "I"))
        state.apply(GraphEdit.SetFrameTitle("f1", "In"))
        assertEquals(3, state.history.undoCount)
    }

    @Test fun aNewEditDropsTheRedoStepsAndTheLimitHolds() {
        val state = GraphEditorState(sample(), schema, historyLimit = 3)
        for (i in 1..5) state.apply(GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(i.toFloat(), 0f))))
        assertEquals(3, state.history.undoCount)
        assertTrue(state.undo())
        assertEquals(1, state.history.redoCount)
        state.apply(GraphEdit.SetNodeTitle("c2", "B"))
        assertFalse(state.canRedo)
        while (state.undo()) Unit
        // The oldest steps were dropped: three undos reach the position after the second move.
        assertEquals(GraphPoint(2f, 0f), state.graph.node("c1")!!.position)
        assertFalse(state.canUndo)
    }

    @Test fun loadingOrReplacingTheGraphClearsTheHistory() {
        val state = GraphEditorState(sample(), schema)
        state.apply(GraphEdit.SetNodeTitle("c1", "A"))
        assertTrue(state.canUndo)
        assertNull(state.loadJson(GraphFixtures.sample(schema).toJson()))
        assertFalse(state.canUndo)
        state.apply(GraphEdit.SetNodeTitle("c1", "A"))
        state.graph = sample()
        assertFalse(state.canUndo)
        assertFalse(state.undo())
        assertFalse(state.redo())
    }

    @Test fun undoBypassesTheFilterAndRefusedEditsAreNotRecorded() {
        var refuse = false
        val state = GraphEditorState(sample(), schema, filter = { _, e -> if (refuse) null else e })
        state.apply(GraphEdit.SetNodeTitle("c1", "A"))
        refuse = true
        assertFalse(state.apply(GraphEdit.SetNodeTitle("c2", "B")))
        assertEquals(1, state.history.undoCount)
        assertTrue(state.undo()) // the filter does not see undo
        assertEquals("Constant", state.graph.node("c1")!!.title)
    }

    @Test fun controlledModeRecordsWhatTheOwnerApplies() {
        val history = GraphHistory()
        var g = sample()
        fun apply(e: GraphEdit) {
            history.record(g, e)
            g = g.apply(e)
        }
        val start = g
        apply(GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(0f, 0f))))
        apply(GraphEdit.RemoveNodes(setOf("cmp")))
        val end = g
        apply(history.undo()!!)
        apply(history.undo()!!)
        assertEquals(start, g)
        assertNull(history.undo())
        assertEquals(2, history.redoCount)
        apply(history.redo()!!)
        apply(history.redo()!!)
        assertEquals(end, g)
        assertEquals(2, history.undoCount)
        history.clear()
        assertFalse(history.canUndo || history.canRedo)
    }
}
