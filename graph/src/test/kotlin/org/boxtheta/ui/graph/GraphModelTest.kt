package org.boxtheta.ui.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GraphModelTest {
    private val s = GraphFixtures.schema()
    private val g = GraphFixtures.sample(s)

    @Test fun lookupsAndIndices() {
        assertEquals("Add", g.node("add")!!.title)
        assertEquals(2, g.indexOfNode("add"))
        assertEquals(listOf("w3", "w4"), g.connectionsFrom(PortRef("add", "result")).map { it.id })
        assertEquals(listOf("w1"), g.connectionsInto(PortRef("add", "a")).map { it.id })
        assertEquals(listOf("w1", "w2", "w3", "w4"), g.connectionsOf("add").map { it.id })
        assertTrue(g.reaches("c1", "log"))
        assertFalse(g.reaches("log", "c1"))
        assertTrue(g.reaches("add", "add"))
        assertEquals(2, g.node("add")!!.portRows)
    }

    @Test fun constructionRefusesBrokenGraphs() {
        val n = g.node("c1")!!
        assertFailsWith<IllegalArgumentException> { Graph(listOf(n, n)) }
        assertFailsWith<IllegalArgumentException> { Graph(listOf(n), listOf(GraphConnection("x", PortRef("c1", "value"), PortRef("nope", "a")))) }
        assertFailsWith<IllegalArgumentException> { Graph(listOf(n, g.node("add")!!), listOf(GraphConnection("x", PortRef("add", "a"), PortRef("c1", "value")))) }
        assertFailsWith<IllegalArgumentException> { GraphPoint(Float.NaN, 0f) }
        assertFailsWith<IllegalArgumentException> { GraphNode("", "t", GraphPoint.Zero, "t") }
        assertFailsWith<IllegalArgumentException> { GraphNode("a", "t", GraphPoint.Zero, "t", inputs = listOf(GraphPort.input("x", "n"), GraphPort.input("x", "n"))) }
    }

    @Test fun newIdsAreStableAndUnused() {
        assertEquals("n1", g.newNodeId())
        assertEquals("w7", g.newConnectionId("w"))
        assertEquals("c3", g.newNodeId("c"))
        assertEquals("c1", Graph.Empty.newConnectionId())
    }

    @Test fun renameIdsFollowsConnections() {
        val r = g.renameIds(mapOf("add" to "add2", "c1" to "k1"), mapOf("w1" to "v1"))
        assertEquals(listOf("k1", "c2", "add2", "fmt", "cmp", "log"), r.nodes.map { it.id })
        assertEquals(GraphConnection("v1", PortRef("k1", "value"), PortRef("add2", "a")), r.connection("v1"))
        assertEquals(PortRef("add2", "result"), r.connection("w3")!!.from)
    }

    @Test fun eachEditAppliesAndItsInverseRestoresTheGraph() {
        val newNode = s.newNode("add", "n9", GraphPoint(10f, 20f))
        val edits = listOf(
            GraphEdit.AddNode(newNode),
            GraphEdit.AddNode(newNode, index = 0),
            GraphEdit.RemoveNodes(setOf("add", "fmt")),
            GraphEdit.MoveNodes(mapOf("c1" to GraphPoint(1f, 2f), "log" to GraphPoint(-5f, 7.5f))),
            GraphEdit.AddConnection(GraphConnection("w9", PortRef("c1", "value"), PortRef("cmp", "value"))),
            GraphEdit.RemoveConnections(setOf("w2", "w5")),
            GraphEdit.SetNodeValue("c1", "value", JsonNumber.of(7)),
            GraphEdit.SetNodeValue("c1", "value", null),
            GraphEdit.SetNodeValue("add", "note", JsonString("new key")),
            GraphEdit.SetNodeTitle("add", "Sum"),
            GraphEdit.Batch(listOf(
                GraphEdit.RemoveConnections(setOf("w1")),
                GraphEdit.AddNode(newNode),
                GraphEdit.AddConnection(GraphConnection("w1", PortRef("c1", "value"), PortRef("n9", "a"))),
                GraphEdit.RemoveNodes(setOf("c2")),
            )),
        )
        for (e in edits) {
            val after = g.apply(e)
            val inverse = e.inverse(g)
            assertEquals(g, after.apply(inverse), "inverse of $e")
            // An inverse's inverse redoes the edit.
            assertEquals(after, g.apply(inverse.inverse(after)), "redo of $e")
        }
    }

    @Test fun removingNodesRemovesTheirConnections() {
        val r = g.apply(GraphEdit.RemoveNodes(setOf("add")))
        assertEquals(listOf("w5", "w6"), r.connections.map { it.id })
        assertNull(r.node("add"))
    }

    @Test fun editsThatDoNotFitThrow() {
        assertFailsWith<IllegalArgumentException> { g.apply(GraphEdit.AddNode(g.node("c1")!!)) }
        assertFailsWith<IllegalArgumentException> { g.apply(GraphEdit.RemoveNodes(setOf("nope"))) }
        assertFailsWith<IllegalArgumentException> { g.apply(GraphEdit.MoveNodes(mapOf("nope" to GraphPoint.Zero))) }
        assertFailsWith<IllegalArgumentException> { g.apply(GraphEdit.AddConnection(GraphConnection("w1", PortRef("c1", "value"), PortRef("cmp", "value")))) }
        assertFailsWith<IllegalArgumentException> { g.apply(GraphEdit.RemoveConnections(setOf("nope"))) }
        assertFailsWith<IllegalArgumentException> { g.apply(GraphEdit.SetNodeValue("nope", "k", null)) }
    }

    @Test fun deleteEditCombinesNodesAndLooseWires() {
        assertEquals(GraphEdit.RemoveNodes(setOf("add")), g.deleteEdit(setOf("add"), setOf("w1")))
        assertEquals(
            GraphEdit.Batch(listOf(GraphEdit.RemoveConnections(setOf("w5")), GraphEdit.RemoveNodes(setOf("add")))),
            g.deleteEdit(setOf("add", "gone"), setOf("w1", "w5")),
        )
        assertEquals(GraphEdit.RemoveConnections(setOf("w6")), g.deleteEdit(emptySet(), setOf("w6")))
        assertNull(g.deleteEdit(emptySet(), setOf("gone")))
    }
}
