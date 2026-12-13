package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import org.boxtheta.ui.components.Alert
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.CodeBlock
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.SplitPane
import org.boxtheta.ui.components.TabItem
import org.boxtheta.ui.components.Tabs
import org.boxtheta.ui.components.Textarea
import org.boxtheta.ui.components.TextField
import org.boxtheta.ui.components.Tone
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.graph.GraphEdit
import org.boxtheta.ui.graph.GraphEditor
import org.boxtheta.ui.graph.GraphEditorState
import org.boxtheta.ui.graph.GraphGeometry
import org.boxtheta.ui.graph.GraphNodeFields
import org.boxtheta.ui.graph.GraphNodeScope
import org.boxtheta.ui.graph.JsonNumber
import org.boxtheta.ui.graph.JsonSyntaxException
import org.boxtheta.ui.graph.JsonValue
import org.boxtheta.ui.graph.JsonWriter
import org.boxtheta.ui.graph.PortDirection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

/**
 * A visual JSON document editor made only of the library's public API: the document as a graph
 * ([JsonGraph]), the live JSON beside it with what is wrong with it, and the JSON text editable and applied
 * back as a new graph. Like GraphEditor it has no design-system page.
 *
 * Two different JSONs meet here: the arbitrary document the page edits (the "JSON" tab), and the graph's own storage
 * format, `boxtheta.graph` (the second tab, [org.boxtheta.ui.graph.toJson]): version 3, the JER of the ASN.1 module
 * graph/schema/boxtheta-graph.asn, where the document's literals are tagged values such as `{"number": 1.5}`.
 */
val JsonGraphEditorPage = GalleryPage(
    name = "JsonGraphEditor",
    reference = { JsonGraphEditorReference() },
    states = { JsonGraphEditorStates() },
)

/** The example document: every kind of value, nesting, escapes and numbers written as their text. */
object JsonGraphExample {
    val text = """
        {
          "name": "boxtheta",
          "version": 2,
          "ratio": 1.50,
          "tags": ["graph", "json"],
          "enabled": true,
          "owner": null,
          "limits": {"min": -1e3, "note": "tab\there \"quoted\""}
        }
    """.trimIndent()

    val value: JsonValue = JsonValue.parse(text)
}

private val editorHeight = 560.dp
/** The graph pane's width at first (the first pane is the sized one); the JSON panel takes the rest. */
private val graphPaneSize = 600.dp
private val graphPaneMax = 760.dp
private const val TEXT_ROWS = 14

/** The least zoom a rebuilt graph is shown at: above the editor's level-of-detail threshold, so fields show. */
private const val MIN_START_ZOOM = 0.6f

/** Words of the page. */
private object JsonPageText {
    const val JSON_TAB = "JSON"
    const val GRAPH_TAB = "boxtheta.graph"
    const val TEXT_LABEL = "JSON text"
    const val APPLY = "Apply"
    const val REVERT = "Revert"
    const val VALID = "Valid document"
    const val NOT_A_NUMBER = "Not a JSON number"
}

/** The page's state: the graph, the draft text (null: showing the live JSON), and the last parse error. */
class JsonGraphPageState(value: JsonValue) {
    val editor = GraphEditorState(JsonGraph.fromJson(value), JsonGraph.schema)
    var draft by mutableStateOf<String?>(null)
    var parseError by mutableStateOf<String?>(null)
    var tab by mutableStateOf("json")

    /** Bumped when the graph is rebuilt, so the view fits the new graph. */
    var rebuilt by mutableIntStateOf(0)
        private set

    /** Parses [text] and rebuilds the graph from it; a syntax error is kept for the text field instead. */
    fun apply(text: String) {
        val v = try {
            JsonValue.parse(text)
        } catch (e: JsonSyntaxException) {
            parseError = e.message
            return
        }
        editor.graph = JsonGraph.fromJson(v)
        editor.selection.clear()
        draft = null
        parseError = null
        rebuilt++
    }
}

@Composable
fun JsonGraphEditorReference() {
    val state = remember { JsonGraphPageState(JsonGraphExample.value) }
    BtStackLayout { JsonGraphEditor(state) }
}

/**
 * A key without a value (a validation issue) and a parse error in the text. (The graph-document tab is not a
 * state here: its CodeBlock is taller than the page, and the capture would grow to the renderer's limit.)
 */
@Composable
fun JsonGraphEditorStates() {
    BtStackLayout {
        StatesSection("An object key with no value: written as null, and flagged") {
            val state = remember {
                JsonGraphPageState(JsonGraphExample.value).apply {
                    val obj = editor.graph.nodes.first { it.type == JsonGraph.OBJECT }
                    editor.apply(GraphEdit.AddPort(obj.id, PortDirection.Input, JsonGraph.keyPort(JsonGraph.freshPortId(obj, JsonGraph.KEY_PREFIX), "license")))
                }
            }
            JsonGraphEditor(state)
        }
        StatesSection("A syntax error in the text, with its line and column") {
            val state = remember {
                JsonGraphPageState(JsonGraphExample.value).apply {
                    val broken = JsonGraphExample.text.replace("\"version\": 2,", "\"version\": 2")
                    draft = broken
                    apply(broken)
                }
            }
            JsonGraphEditor(state)
        }
    }
}

/** The editor and its side panel, split. */
@Composable
fun JsonGraphEditor(state: JsonGraphPageState, height: Dp = editorHeight) {
    val editor = state.editor
    LaunchedEffect(state.rebuilt) {
        snapshotFlow { editor.viewport.viewSize }.first { it.width > 0f }
        val bounds = GraphGeometry(editor.graph, editor.schema).bounds() ?: return@LaunchedEffect
        val v = editor.viewport
        v.fit(bounds)
        // A big document would fit only zoomed out to boxes without fields: show its root end readable instead.
        if (v.zoom < MIN_START_ZOOM) {
            v.zoom = MIN_START_ZOOM
            val pad = BtSpace.space6.value
            v.pan = Offset(v.viewSize.width - pad - bounds.right * v.zoom, pad - bounds.top * v.zoom)
        }
    }
    SplitPane(Modifier.fillMaxWidth().height(height), size = null, defaultSize = graphPaneSize, max = graphPaneMax, label = "Graph and JSON", first = {
        GraphEditor(editor, Modifier.fillMaxSize(), label = "JSON document graph", minimap = true) { JsonNodeContent() }
    }, second = {
        JsonPanel(state)
    })
}

/** The panel: the live (or draft) JSON with its validation, or the graph's own document (format version 3). */
@Composable
private fun JsonPanel(state: JsonGraphPageState) {
    val editor = state.editor
    val result = remember(editor.graph) { JsonGraph.toJson(editor.graph) }
    val live = remember(result) { result.value?.let { JsonWriter.write(it, pretty = true) } ?: "" }
    Box(Modifier.fillMaxSize().padding(BtSpace.space3)) {
        Tabs(
            listOf(
                TabItem("json", JsonPageText.JSON_TAB) {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = BtSpace.space3), verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                        Validation(result)
                        Textarea(
                            JsonPageText.TEXT_LABEL,
                            Modifier.fillMaxWidth(),
                            value = state.draft ?: live,
                            onChange = {
                                state.draft = it
                                state.parseError = null
                            },
                            rows = TEXT_ROWS,
                            error = state.parseError,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                            Button(JsonPageText.APPLY, { state.draft?.let(state::apply) }, variant = ButtonVariant.Primary, size = ButtonSize.Sm, enabled = state.draft != null)
                            Button(JsonPageText.REVERT, {
                                state.draft = null
                                state.parseError = null
                            }, size = ButtonSize.Sm, enabled = state.draft != null)
                        }
                    }
                },
                TabItem("graph", JsonPageText.GRAPH_TAB) {
                    Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = BtSpace.space3)) {
                        CodeBlock(editor.toJson(), filename = "document.graph.json", language = "json")
                    }
                },
            ),
            value = state.tab,
            onChange = { state.tab = it },
            label = "JSON views",
        )
    }
}

@Composable
private fun Validation(result: JsonGraph.Result) {
    val fatal = result.issues.firstOrNull { it.fatal }
    when {
        fatal != null -> Alert("Not a document", fatal.message, tone = Tone.Fault)
        result.issues.isNotEmpty() -> Alert(
            if (result.issues.size == 1) "1 issue" else "${result.issues.size} issues",
            result.issues.joinToString("\n") { it.message },
            tone = Tone.Caution,
        )
        else -> Alert(JsonPageText.VALID, "Every input is connected and nothing loops.", tone = Tone.Nominal)
    }
}

/** What each node shows under its ports: key fields for objects, item buttons for arrays, a literal's field. */
@Composable
private fun GraphNodeScope.JsonNodeContent() {
    val visit = Modifier.onFocusChanged { if (it.hasFocus) newUndoStep() }
    when (node.type) {
        JsonGraph.OBJECT -> Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
            node.inputs.forEachIndexed { i, p ->
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(BtSpace.space1)) {
                    TextField(
                        "Key ${i + 1}",
                        visit.weight(1f),
                        value = p.label,
                        onChange = { edit(GraphEdit.SetPort(node.id, PortDirection.Input, p.id, p.copy(label = it))) },
                        enabled = !readOnly,
                    )
                    IconButton("Remove key \"${p.label}\"", { edit(GraphEdit.RemovePort(node.id, PortDirection.Input, p.id)) }, size = ButtonSize.Md, enabled = !readOnly) {
                        BtText(BtGlyphs.TIMES)
                    }
                }
            }
            Button("Add key", {
                newUndoStep()
                edit(GraphEdit.AddPort(node.id, PortDirection.Input, JsonGraph.keyPort(JsonGraph.freshPortId(node, JsonGraph.KEY_PREFIX), "key${node.inputs.size + 1}")))
            }, size = ButtonSize.Sm, enabled = !readOnly)
        }
        JsonGraph.ARRAY -> Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
            Button("Add item", {
                newUndoStep()
                edit(GraphEdit.AddPort(node.id, PortDirection.Input, JsonGraph.itemPort(JsonGraph.freshPortId(node, JsonGraph.ITEM_PREFIX), node.inputs.size)))
            }, size = ButtonSize.Sm, enabled = !readOnly)
            Button("Remove last", {
                newUndoStep()
                node.inputs.lastOrNull()?.let { edit(GraphEdit.RemovePort(node.id, PortDirection.Input, it.id)) }
            }, size = ButtonSize.Sm, enabled = !readOnly && node.inputs.isNotEmpty())
        }
        JsonGraph.NUMBER -> NumberText(visit)
        JsonGraph.NULL -> BtText("null", style = Bt.type.code, color = Bt.colors.inkMuted)
        JsonGraph.DOCUMENT -> BtText("The root value goes in here.", style = Bt.type.bodySm, color = Bt.colors.inkMuted)
        else -> GraphNodeFields()
    }
}

/** A number as its JSON text: kept exactly as typed while it is a valid JSON number, flagged otherwise. */
@Composable
private fun GraphNodeScope.NumberText(modifier: Modifier) {
    val stored = (node.values[JsonGraph.VALUE] as? JsonNumber)?.text ?: "0"
    // Follows the stored text (typing a valid number stores exactly that text; undo brings another back).
    var text by remember(node.id, stored) { mutableStateOf(stored) }
    TextField(
        "Number",
        modifier.fillMaxWidth(),
        value = text,
        onChange = {
            text = it
            // Sent even when numerically equal ("1.5" to "1.50"): the text is what the document keeps.
            if (JsonGraph.isNumber(it) && it != stored) edit(GraphEdit.SetNodeValue(node.id, JsonGraph.VALUE, JsonNumber(it)))
        },
        error = if (JsonGraph.isNumber(text)) null else JsonPageText.NOT_A_NUMBER,
        enabled = !readOnly,
    )
}
