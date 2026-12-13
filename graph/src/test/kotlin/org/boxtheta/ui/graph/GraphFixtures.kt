package org.boxtheta.ui.graph

import java.io.File

/** A small data-flow schema and graph used across the tests (the gallery has its own copy). */
object GraphFixtures {
    val number = PortType("number", "Number", PortColorRole.Signal, PortShape.Circle)
    val text = PortType("text", "Text", PortColorRole.Ink, PortShape.Square)
    val bool = PortType("bool", "Boolean", PortColorRole.Caution, PortShape.Diamond)

    val constant = NodeType(
        "constant", "Constant",
        outputs = listOf(GraphPort.output("value", "number")),
        fields = listOf(NodeField("value", "Value", FieldKind.Number)),
        defaults = mapOf("value" to JsonNumber.of(0)),
        category = "Source", accent = PortColorRole.Signal,
    )
    val add = NodeType(
        "add", "Add",
        inputs = listOf(GraphPort.input("a", "number"), GraphPort.input("b", "number")),
        outputs = listOf(GraphPort.output("result", "number")),
        category = "Math", accent = PortColorRole.Signal,
    )
    val format = NodeType(
        "format", "Format",
        inputs = listOf(GraphPort.input("value", "number")),
        outputs = listOf(GraphPort.output("text", "text")),
        fields = listOf(NodeField("template", "Template", FieldKind.Text)),
        defaults = mapOf("template" to JsonString("{}")),
        category = "Text", accent = PortColorRole.Ink,
    )
    val compare = NodeType(
        "compare", "Compare",
        inputs = listOf(GraphPort.input("value", "number")),
        outputs = listOf(GraphPort.output("above", "bool")),
        fields = listOf(NodeField("limit", "Limit", FieldKind.Number)),
        defaults = mapOf("limit" to JsonNumber.of(10)),
        category = "Logic", accent = PortColorRole.Caution,
    )
    val log = NodeType(
        "log", "Log",
        inputs = listOf(GraphPort.input("message", "text"), GraphPort.input("when", "bool", multiple = true)),
        category = "Sink",
    )
    val any = NodeType("probe", "Probe", inputs = listOf(GraphPort.input("in", GraphSchema.ANY)))

    fun schema(preventCycles: Boolean = true, policy: SingleInputPolicy = SingleInputPolicy.Replace) = GraphSchema(
        portTypes = listOf(number, text, bool),
        nodeTypes = listOf(constant, add, format, compare, log, any),
        preventCycles = preventCycles,
        singleInputPolicy = policy,
    )

    private fun node(s: GraphSchema, type: String, id: String, x: Float, y: Float, values: Map<String, JsonValue> = emptyMap()) =
        s.newNode(type, id, GraphPoint(x, y)).let { it.copy(values = it.values + values) }

    /** Constant 2 and 40 → Add → Format → Log; Add → Compare → Log.when. */
    fun sample(s: GraphSchema = schema()): Graph = Graph(
        nodes = listOf(
            node(s, "constant", "c1", 40f, 40f, mapOf("value" to JsonNumber.of(2))),
            node(s, "constant", "c2", 40f, 200f, mapOf("value" to JsonNumber.of(40))),
            node(s, "add", "add", 300f, 120f),
            node(s, "format", "fmt", 540f, 40f, mapOf("template" to JsonString("sum = {}"))),
            node(s, "compare", "cmp", 540f, 250f),
            node(s, "log", "log", 780f, 160f),
        ),
        connections = listOf(
            GraphConnection("w1", PortRef("c1", "value"), PortRef("add", "a")),
            GraphConnection("w2", PortRef("c2", "value"), PortRef("add", "b")),
            GraphConnection("w3", PortRef("add", "result"), PortRef("fmt", "value")),
            GraphConnection("w4", PortRef("add", "result"), PortRef("cmp", "value")),
            GraphConnection("w5", PortRef("fmt", "text"), PortRef("log", "message")),
            GraphConnection("w6", PortRef("cmp", "above"), PortRef("log", "when")),
        ),
    )

    /** Where render tests may write what they rendered. */
    fun scratch(name: String): File = File(System.getProperty("boxtheta.scratch") ?: "build/test-renders", name)
}
