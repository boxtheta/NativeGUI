package org.boxtheta.ui.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GraphSchemaTest {
    private val s = GraphFixtures.schema()
    private val g = GraphFixtures.sample(s)
    private fun r(n: String, p: String) = PortRef(n, p)

    @Test fun compatibleTypesConnect() {
        val free = g.apply(GraphEdit.RemoveConnections(setOf("w4")))
        assertEquals(ConnectCheck.Allowed, s.canConnect(free, r("c1", "value"), r("cmp", "value")))
        assertEquals(GraphEdit.AddConnection(GraphConnection("c1", r("c1", "value"), r("cmp", "value"))), s.connectEdit(free, r("c1", "value"), r("cmp", "value")))
    }

    @Test fun typeMismatchIsRefused() {
        assertEquals(ConnectCheck.Rejected(ConnectRejection.TypeMismatch), s.canConnect(g, r("fmt", "text"), r("add", "a")))
        assertEquals(ConnectCheck.Rejected(ConnectRejection.TypeMismatch), s.canConnect(g, r("cmp", "above"), r("log", "message")))
        assertEquals(null, s.connectEdit(g, r("fmt", "text"), r("add", "a")))
    }

    @Test fun anyAcceptsEveryTypeAndTheRuleCanBeReplaced() {
        val withProbe = g.apply(GraphEdit.AddNode(s.newNode("probe", "p", GraphPoint.Zero)))
        assertTrue(s.canConnect(withProbe, r("fmt", "text"), r("p", "in")).allowed)
        assertTrue(s.canConnect(withProbe, r("add", "result"), r("p", "in")).allowed)
        val strict = GraphSchema(s.portTypes, s.nodeTypes, compatible = { o, i -> o.id == i.id })
        assertEquals(ConnectCheck.Rejected(ConnectRejection.TypeMismatch), strict.canConnect(withProbe, r("fmt", "text"), r("p", "in")))
        val loose = GraphSchema(s.portTypes, s.nodeTypes, compatible = { _, _ -> true })
        assertTrue(loose.canConnect(g, r("fmt", "text"), r("cmp", "value")).allowed)
    }

    @Test fun aSecondConnectionToASingleInputReplacesOrIsRefused() {
        val existing = g.connection("w1")!!
        assertEquals(ConnectCheck.Replaces(existing), s.canConnect(g, r("c2", "value"), r("add", "a")))
        assertEquals(
            GraphEdit.Batch(listOf(GraphEdit.RemoveConnections(setOf("w1")), GraphEdit.AddConnection(GraphConnection("c1", r("c2", "value"), r("add", "a"))))),
            s.connectEdit(g, r("c2", "value"), r("add", "a")),
        )
        val reject = GraphFixtures.schema(policy = SingleInputPolicy.Reject)
        assertEquals(ConnectCheck.Rejected(ConnectRejection.InputOccupied), reject.canConnect(g, r("c2", "value"), r("add", "a")))
        // An input that takes many: Log.when.
        val twice = g.apply(GraphEdit.AddNode(s.newNode("compare", "cmp2", GraphPoint.Zero)))
        assertEquals(ConnectCheck.Allowed, reject.canConnect(twice, r("cmp2", "above"), r("log", "when")))
    }

    @Test fun duplicatesSameNodeAndDirectionAreRefused() {
        assertEquals(ConnectCheck.Rejected(ConnectRejection.Duplicate), s.canConnect(g, r("c1", "value"), r("add", "a")))
        val loop = g.apply(GraphEdit.AddNode(GraphNode("self", "x", GraphPoint.Zero, "x", listOf(GraphPort.input("i", "number")), listOf(GraphPort.output("o", "number")))))
        assertEquals(ConnectCheck.Rejected(ConnectRejection.SameNode), s.canConnect(loop, r("self", "o"), r("self", "i")))
        assertEquals(ConnectCheck.Rejected(ConnectRejection.WrongDirection), s.canConnect(g, r("add", "a"), r("c1", "value")))
        assertEquals(ConnectCheck.Rejected(ConnectRejection.MissingPort), s.canConnect(g, r("c1", "nope"), r("add", "a")))
    }

    @Test fun cyclePreventionOnAndOff() {
        // add.result → … → cmp; connecting cmp back into add would close a loop (needs a number output on cmp's side).
        val g2 = g.apply(GraphEdit.AddNode(s.newNode("add", "add2", GraphPoint.Zero)))
            .apply(GraphEdit.AddConnection(GraphConnection("x1", r("add", "result"), r("add2", "a"))))
        // add.b is occupied too, but the loop is reported first.
        assertEquals(ConnectCheck.Rejected(ConnectRejection.WouldCreateCycle), s.canConnect(g2, r("add2", "result"), r("add", "b")))
        val open = GraphFixtures.schema(preventCycles = false)
        assertEquals(ConnectCheck.Replaces(g2.connection("w2")!!), open.canConnect(g2, r("add2", "result"), r("add", "b")))
        val looped = g2.apply(open.connectEdit(g2, r("add2", "result"), r("add", "b"))!!)
        assertEquals(2, s.validate(looped).count { "loop" in it.message }) // both connections of the loop
        assertTrue(open.validate(looped).isEmpty())
    }

    @Test fun validateReportsBrokenRules() {
        val bad = Graph(
            g.nodes,
            g.connections + GraphConnection("x", r("fmt", "text"), r("add", "a")) + GraphConnection("y", r("c2", "value"), r("cmp", "value")),
        )
        val problems = s.validate(bad).map { it.message }
        assertTrue(problems.any { "text output fmt.text cannot feed number input add.a" in it }, problems.toString())
        assertTrue(problems.any { "input add.a takes one connection and has 2" in it }, problems.toString())
        assertTrue(problems.any { "input cmp.value takes one connection and has 2" in it }, problems.toString())
        assertTrue(s.validate(g).isEmpty())
    }

    @Test fun candidatesListEveryPortThatWouldTake() {
        val free = g.apply(GraphEdit.RemoveConnections(setOf("w4")))
        // Not add.a: c1 already feeds it. add.b and fmt.value are taken but would be replaced.
        assertEquals(listOf(r("add", "b"), r("fmt", "value"), r("cmp", "value")), s.candidates(free, r("c1", "value"), PortDirection.Output))
        // From an input: outputs that may feed it (not the node's own, not ones that would close a loop).
        assertEquals(listOf(r("c1", "value"), r("c2", "value"), r("add", "result")), s.candidates(free, r("cmp", "value"), PortDirection.Input))
        // The one text output already feeds Log.message.
        assertEquals(emptyList(), s.candidates(g, r("log", "message"), PortDirection.Input))
    }

    @Test fun newNodeTakesTheTypesDefaults() {
        val n = s.newNode("constant", "k", GraphPoint(1f, 2f))
        assertEquals("Constant", n.title)
        assertEquals(mapOf("value" to JsonNumber.of(0)), n.values)
        assertEquals(listOf(GraphPort("value", "value", "number", true)), n.outputs)
    }
}
