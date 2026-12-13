package org.boxtheta.ui.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * The selected nodes, connections and frames of a [GraphEditor]. Selection is view state, not a [GraphEdit]: it
 * is not part of the graph and is not undone. Ids that leave the graph are dropped by the editor.
 */
@Stable
public class GraphSelection(nodes: Set<String> = emptySet(), connections: Set<String> = emptySet(), frames: Set<String> = emptySet()) {
    public var nodes: Set<String> by mutableStateOf(nodes)
    public var connections: Set<String> by mutableStateOf(connections)
    public var frames: Set<String> by mutableStateOf(frames)

    public val isEmpty: Boolean get() = nodes.isEmpty() && connections.isEmpty() && frames.isEmpty()

    public fun clear() {
        nodes = emptySet()
        connections = emptySet()
        frames = emptySet()
    }

    /** Selects exactly [nodes], [connections] and [frames]. */
    public fun set(nodes: Set<String> = emptySet(), connections: Set<String> = emptySet(), frames: Set<String> = emptySet()) {
        this.nodes = nodes
        this.connections = connections
        this.frames = frames
    }

    internal fun retain(graph: Graph) {
        if (nodes.any { graph.node(it) == null }) nodes = nodes.filterTo(LinkedHashSet()) { graph.node(it) != null }
        if (connections.any { graph.connection(it) == null }) connections = connections.filterTo(LinkedHashSet()) { graph.connection(it) != null }
        if (frames.any { graph.frame(it) == null }) frames = frames.filterTo(LinkedHashSet()) { graph.frame(it) != null }
    }
}

/** Remembers a [GraphSelection], empty or with [nodes], [connections] and [frames] selected. */
@Composable
public fun rememberGraphSelection(nodes: Set<String> = emptySet(), connections: Set<String> = emptySet(), frames: Set<String> = emptySet()): GraphSelection =
    remember { GraphSelection(nodes, connections, frames) }

/**
 * The default mode of [GraphEditor]: a graph the state owns. Edits from the editor go through [apply], which runs
 * [filter] (return null to refuse an edit, or another edit to change it), records the result in [history] and
 * applies it. [undo] and [redo] step through the history (they do not pass the filter: they only return to a
 * graph the filter accepted). [toJson] and [loadJson] read and write the `boxtheta.graph` format ([toXml] and
 * [loadXml] its XML encoding); [loadError] holds the last load's error.
 */
@Stable
public class GraphEditorState(
    initial: Graph,
    public val schema: GraphSchema = GraphSchema.Default,
    public val viewport: GraphViewport = GraphViewport(),
    public val selection: GraphSelection = GraphSelection(),
    private val filter: (graph: Graph, edit: GraphEdit) -> GraphEdit? = { _, e -> e },
    /** Steps kept for undo ([GraphHistory.DEFAULT_LIMIT] by default). */
    historyLimit: Int = GraphHistory.DEFAULT_LIMIT,
) {
    private var current by mutableStateOf(initial)

    /** The undo and redo steps of this state. */
    public val history: GraphHistory = GraphHistory(historyLimit)

    /** The current graph. Setting it replaces the graph (not an edit) and clears the history. */
    public var graph: Graph
        get() = current
        set(value) {
            current = value
            history.clear()
        }

    /** The error of the last [loadJson] that failed, or null after a successful one. */
    public var loadError: GraphJsonError? by mutableStateOf(null)
        private set

    /** Whether [undo] would change something. Observable. */
    public val canUndo: Boolean get() = history.canUndo

    /** Whether [redo] would change something. Observable. */
    public val canRedo: Boolean get() = history.canRedo

    /** Applies [edit] (after [filter]) as one undo step; returns false if the filter refused it. */
    public fun apply(edit: GraphEdit): Boolean {
        val e = filter(current, edit) ?: return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    /** Undoes the last step; false when there is none. */
    public fun undo(): Boolean {
        val e = history.undo() ?: return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    /** Redoes the last undone step; false when there is none. */
    public fun redo(): Boolean {
        val e = history.redo() ?: return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    public fun toJson(pretty: Boolean = true): String = current.toJson(pretty)

    /** The graph as the XML (XER) of the document format, version 3 ([Graph.toXml]). */
    public fun toXml(pretty: Boolean = true): String = current.toXml(pretty)

    /**
     * Replaces the graph with the document [text], clearing the selection and the history. On an error the graph
     * is kept and [loadError] says what is wrong and where; returns the error, or null on success.
     */
    public fun loadJson(text: String): GraphJsonError? = load(Graph.fromJson(text, schema))

    /** As [loadJson], for the XML (XER) of a version 3 document ([Graph.fromXml]). */
    public fun loadXml(text: String): GraphJsonError? = load(Graph.fromXml(text, schema))

    private fun load(result: GraphJsonResult): GraphJsonError? {
        return when (val r = result) {
            is GraphJsonResult.Success -> {
                graph = r.graph
                selection.clear()
                loadError = null
                null
            }
            is GraphJsonResult.Failure -> {
                loadError = r.error
                r.error
            }
        }
    }

    /** A request from code to open the add-node menu, taken by the editor showing this state. */
    internal var addNodeMenuRequest: GraphPoint? by mutableStateOf(null)

    /**
     * Opens the editor's add-node menu with its top-left corner at world point [at] (the centre of the view when
     * null); a type chosen there is added at that point. For an "Add node" button outside the canvas.
     */
    public fun openAddNodeMenu(at: GraphPoint? = null) {
        addNodeMenuRequest = at ?: viewport.visibleWorld.let { GraphPoint(it.center.x, it.center.y) }
    }
}

/** Remembers a [GraphEditorState] that owns [initial]. */
@Composable
public fun rememberGraphEditorState(
    initial: Graph,
    schema: GraphSchema = GraphSchema.Default,
    filter: (graph: Graph, edit: GraphEdit) -> GraphEdit? = { _, e -> e },
): GraphEditorState = remember { GraphEditorState(initial, schema, filter = filter) }

/**
 * Remembers a [GraphEditorState] that starts from the `boxtheta.graph` document [json]. A document that cannot be
 * read gives an empty graph with [GraphEditorState.loadError] set; it never throws.
 */
@Composable
public fun rememberGraphEditorState(
    json: String,
    schema: GraphSchema = GraphSchema.Default,
    filter: (graph: Graph, edit: GraphEdit) -> GraphEdit? = { _, e -> e },
): GraphEditorState = remember {
    GraphEditorState(Graph.Empty, schema, filter = filter).also { it.loadJson(json) }
}
