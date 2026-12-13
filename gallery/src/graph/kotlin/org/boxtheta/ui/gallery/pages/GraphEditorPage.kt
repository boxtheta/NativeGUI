package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.GalleryVariant
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.graph.FieldKind
import org.boxtheta.ui.graph.GraphEdit
import org.boxtheta.ui.graph.GraphFrame
import org.boxtheta.ui.graph.Graph
import org.boxtheta.ui.graph.GraphConnection
import org.boxtheta.ui.graph.GraphEditor
import org.boxtheta.ui.graph.GraphEditorState
import org.boxtheta.ui.graph.GraphGeometry
import org.boxtheta.ui.graph.GraphPoint
import org.boxtheta.ui.graph.GraphPort
import org.boxtheta.ui.graph.GraphSchema
import org.boxtheta.ui.graph.GraphSelection
import org.boxtheta.ui.graph.GraphViewport
import org.boxtheta.ui.graph.JsonNumber
import org.boxtheta.ui.graph.JsonString
import org.boxtheta.ui.graph.JsonValue
import org.boxtheta.ui.graph.NodeField
import org.boxtheta.ui.graph.NodeType
import org.boxtheta.ui.graph.PortColorRole
import org.boxtheta.ui.graph.PortDirection
import org.boxtheta.ui.graph.PortKey
import org.boxtheta.ui.graph.PortRef
import org.boxtheta.ui.graph.PortShape
import org.boxtheta.ui.graph.PortType
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.theme.BtSpace

/**
 * GraphEditor has only a picture card in the design system (no web preview), so it is in [org.boxtheta.ui.gallery.GalleryPages.withoutBrowserReference]:
 * the reference section is this library's own representative graph, not a copy of a preview.html.
 */
val GraphEditorPage = GalleryPage(
    name = "GraphEditor",
    reference = { GraphEditorReference() },
    states = { GraphEditorStates() },
    statesInputs = listOf(GraphEditorExample.wireDragInput),
    variants = listOf(GalleryVariant("GraphEditor-add-node-menu", 480) { GraphEditorAddNodeMenu() }),
)

/** The add-node menu open on the canvas, as a variant capture of its own. */
@Composable
fun GraphEditorAddNodeMenu() {
    val ex = GraphEditorExample
    val state = remember { GraphEditorState(ex.dragGraph, ex.schema).apply { openAddNodeMenu(GraphPoint(232f, 16f)) } }
    BtStackLayout {
        GraphEditor(state, Modifier.fillMaxWidth().height(referenceHeight))
    }
}

/** A small data-flow schema: three port types (number, text, boolean), six node types. */
object GraphEditorExample {
    val number = PortType("number", "Number", PortColorRole.Signal, PortShape.Circle)
    val text = PortType("text", "Text", PortColorRole.Ink, PortShape.Square)
    val bool = PortType("bool", "Boolean", PortColorRole.Caution, PortShape.Diamond)

    val schema = GraphSchema(
        portTypes = listOf(number, text, bool),
        nodeTypes = listOf(
            NodeType(
                "constant", "Constant",
                outputs = listOf(GraphPort.output("value", "number")),
                fields = listOf(NodeField("value", "Value", FieldKind.Number)),
                defaults = mapOf("value" to JsonNumber.of(0)),
                category = "Source", accent = PortColorRole.Signal,
            ),
            NodeType(
                "add", "Add",
                inputs = listOf(GraphPort.input("a", "number"), GraphPort.input("b", "number")),
                outputs = listOf(GraphPort.output("result", "number")),
                category = "Math", accent = PortColorRole.Signal,
            ),
            NodeType(
                "format", "Format",
                inputs = listOf(GraphPort.input("value", "number")),
                outputs = listOf(GraphPort.output("text", "text")),
                fields = listOf(NodeField("template", "Template", FieldKind.Text)),
                defaults = mapOf("template" to JsonString("{}")),
                category = "Text", accent = PortColorRole.Ink,
            ),
            NodeType(
                "compare", "Compare",
                inputs = listOf(GraphPort.input("value", "number")),
                outputs = listOf(GraphPort.output("above", "bool")),
                fields = listOf(NodeField("limit", "Limit", FieldKind.Number)),
                defaults = mapOf("limit" to JsonNumber.of(10)),
                category = "Logic", accent = PortColorRole.Caution,
            ),
            NodeType(
                "log", "Log",
                inputs = listOf(GraphPort.input("message", "text"), GraphPort.input("when", "bool", multiple = true)),
                category = "Sink",
            ),
            NodeType(
                "gate", "Gate",
                inputs = listOf(GraphPort.input("open", "bool"), GraphPort.input("text", "text")),
                outputs = listOf(GraphPort.output("text", "text")),
                category = "Logic", accent = PortColorRole.Caution,
            ),
        ),
    )

    private fun node(type: String, id: String, x: Float, y: Float, vararg values: Pair<String, JsonValue>) =
        schema.newNode(type, id, GraphPoint(x, y)).let { it.copy(values = it.values + values) }

    private fun wire(id: String, from: String, out: String, to: String, inp: String) = GraphConnection(id, PortRef(from, out), PortRef(to, inp))

    /** Constants 2 and 40 → Add → Format and Compare → Log: six nodes, three port types, six wires. */
    val graph = Graph(
        nodes = listOf(
            node("constant", "c1", 24f, 32f, "value" to JsonNumber.of(2)),
            node("constant", "c2", 24f, 216f, "value" to JsonNumber.of(40)),
            node("add", "add", 272f, 128f),
            node("format", "fmt", 520f, 32f, "template" to JsonString("sum = {}")),
            node("compare", "cmp", 520f, 232f, "limit" to JsonNumber.of(10)),
            node("log", "log", 760f, 144f),
        ),
        connections = listOf(
            wire("w1", "c1", "value", "add", "a"),
            wire("w2", "c2", "value", "add", "b"),
            wire("w3", "add", "result", "fmt", "value"),
            wire("w4", "add", "result", "cmp", "value"),
            wire("w5", "fmt", "text", "log", "message"),
            wire("w6", "cmp", "above", "log", "when"),
        ),
    )

    /** The graph for the wire-drag state: a source, number inputs that would take it, and inputs that would not. */
    val dragGraph = Graph(
        nodes = listOf(
            node("constant", "k", 24f, 24f, "value" to JsonNumber.of(7)),
            node("add", "add", 392f, 16f),
            node("compare", "cmp", 392f, 112f),
            node("log", "log", 704f, 24f),
            node("gate", "gate", 704f, 128f),
        ),
        connections = listOf(wire("w1", "cmp", "above", "gate", "open")),
    )

    /** The example graph with a comment frame around its two sources. */
    val framedGraph = graph.copy(frames = listOf(GraphFrame("f1", "Inputs", GraphPoint(8f, -16f), 240f, 392f)))

    const val WIRE_DRAG_TAG = "graph-wire-drag"

    /** Holds the mouse button down mid-drag from the constant's output, so the capture shows the wire being dragged. */
    val wireDragInput: BtSceneInput = run {
        val from = GraphGeometry(dragGraph, schema).portCenter(PortKey(PortRef("k", "value"), PortDirection.Output))!!
        BtSceneInput.Drag(WIRE_DRAG_TAG, from, Offset(330f, 150f))
    }
}

private val referenceHeight = 448.dp
private val stateHeight = 240.dp

/** The example graph, editable, at a fixed height. */
@Composable
fun GraphEditorReference() {
    val state = remember { GraphEditorState(GraphEditorExample.graph, GraphEditorExample.schema) }
    BtStackLayout {
        GraphEditor(state, Modifier.fillMaxWidth().height(referenceHeight))
    }
}

/**
 * Selected, a wire being dragged (compatible and incompatible ports), undo and redo, the add-node menu, a comment
 * frame, the minimap, read-only, zoomed out (50 %, and 35 %: the drawn level of detail), empty, disabled.
 */
@Composable
fun GraphEditorStates() {
    val ex = GraphEditorExample
    BtStackLayout {
        StatesSection("Selected: two nodes and a wire") {
            val selection = remember { GraphSelection(setOf("add", "cmp"), setOf("w3")) }
            GraphEditor(ex.graph, {}, Modifier.fillMaxWidth().height(referenceHeight), ex.schema, selection = selection)
        }
        StatesSection("Dragging a wire: number inputs take it, the rest are dimmed") {
            GraphEditor(ex.dragGraph, {}, Modifier.fillMaxWidth().height(stateHeight).testTag(GraphEditorExample.WIRE_DRAG_TAG), ex.schema)
        }
        StatesSection("Undo and redo: one edit undone, so both are available") {
            val state = remember {
                GraphEditorState(ex.graph, ex.schema).apply {
                    apply(GraphEdit.RemoveNodes(setOf("cmp")))
                    apply(GraphEdit.MoveNodes(mapOf("log" to GraphPoint(760f, 96f))))
                    undo()
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                    Button("Undo", { state.undo() }, size = ButtonSize.Sm, enabled = state.canUndo)
                    Button("Redo", { state.redo() }, size = ButtonSize.Sm, enabled = state.canRedo)
                }
                GraphEditor(state, Modifier.fillMaxWidth().height(stateHeight))
            }
        }
        StatesSection("Add-node menu: Shift+A, a secondary click on the canvas, or from code") {
            // Opened by the button here; the open menu is captured as the GraphEditor-add-node-menu variant (a
            // focusable menu open on this page would take the wire drag above as a click outside).
            val state = remember { GraphEditorState(ex.dragGraph, ex.schema) }
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                Button("Open the add-node menu", { state.openAddNodeMenu(GraphPoint(232f, 16f)) }, size = ButtonSize.Sm)
                GraphEditor(state, Modifier.fillMaxWidth().height(stateHeight))
            }
        }
        StatesSection("A comment frame, selected, with the minimap") {
            val state = remember { GraphEditorState(ex.framedGraph, ex.schema, GraphViewport(Offset(16f, 32f), 1f), GraphSelection(frames = setOf("f1"))) }
            GraphEditor(state, Modifier.fillMaxWidth().height(referenceHeight), minimap = true)
        }
        StatesSection("Read-only") {
            GraphEditor(ex.graph, {}, Modifier.fillMaxWidth().height(referenceHeight), ex.schema, readOnly = true)
        }
        StatesSection("Zoomed out to 50 %") {
            val viewport = remember { GraphViewport(Offset(16f, 8f), 0.5f) }
            GraphEditor(ex.graph, {}, Modifier.fillMaxWidth().height(stateHeight), ex.schema, viewport = viewport)
        }
        StatesSection("Zoomed out to 35 %: nodes drawn with titles only") {
            val viewport = remember { GraphViewport(Offset(16f, 16f), 0.35f) }
            val selection = remember { GraphSelection(setOf("add")) }
            GraphEditor(ex.framedGraph, {}, Modifier.fillMaxWidth().height(stateHeight), ex.schema, viewport = viewport, selection = selection, minimap = true)
        }
        StatesSection("Empty") {
            GraphEditor(Graph.Empty, {}, Modifier.fillMaxWidth().height(stateHeight), ex.schema)
        }
        StatesSection("Disabled") {
            GraphEditor(ex.dragGraph, {}, Modifier.fillMaxWidth().height(stateHeight), ex.schema, enabled = false)
        }
    }
}
