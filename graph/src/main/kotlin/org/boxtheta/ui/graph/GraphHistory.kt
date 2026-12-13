package org.boxtheta.ui.graph

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Undo and redo for a graph, built on [GraphEdit.inverse]: each step stores an edit and its inverse. The
 * default editor state ([GraphEditorState]) has one; a controlled editor can use one too:
 *
 * ```kotlin
 * val history = remember { GraphHistory() }
 * GraphEditor(graph, onEdit = { e -> history.record(graph, e); graph = graph.apply(e) }, history = history)
 * ```
 *
 * With [history][GraphEditor] passed to the editor, Cmd/Ctrl+Z asks [undo] for the edit to apply and sends it
 * through `onEdit`; when [record] then sees that very edit (the same instance), it completes the undo instead of
 * recording a new step. An undo the owner refuses (never records) changes nothing.
 *
 * Steps: one per [record], except that consecutive changes of the same value (the same field of the same node,
 * the same node or frame title, the same port) merge into one until [seal] is called; the editor seals whenever
 * a field gains focus, so typing in a field is one step per visit. At most [limit] steps are kept (the oldest go
 * first). Recording a new step clears the redo steps.
 */
@Stable
public class GraphHistory(public val limit: Int = DEFAULT_LIMIT) {
    init {
        require(limit > 0) { "the history limit must be positive" }
    }

    private class Step(val edit: GraphEdit, val inverse: GraphEdit, val key: Any?)

    private enum class Kind { Undo, Redo }

    private class Pending(val edit: GraphEdit, val kind: Kind)

    private val undoSteps = ArrayDeque<Step>()
    private val redoSteps = ArrayDeque<Step>()
    private var pending: Pending? = null
    private var sealed = true
    private var version by mutableIntStateOf(0)

    /** Whether there is a step to undo. Observable: reading it in composition recomposes when it changes. */
    public val canUndo: Boolean get() = version.let { undoSteps.isNotEmpty() }

    /** Whether there is an undone step to redo. Observable. */
    public val canRedo: Boolean get() = version.let { redoSteps.isNotEmpty() }

    /** Steps that can be undone (at most [limit]). */
    public val undoCount: Int get() = version.let { undoSteps.size }

    /** Steps that can be redone. */
    public val redoCount: Int get() = version.let { redoSteps.size }

    /**
     * Records [edit], about to be applied to [before] (call it before applying). An edit returned by the last
     * [undo] or [redo] completes that undo or redo instead.
     */
    public fun record(before: Graph, edit: GraphEdit) {
        val p = pending
        pending = null
        if (p != null && p.edit === edit) {
            when (p.kind) {
                Kind.Undo -> redoSteps.addLast(undoSteps.removeLast())
                Kind.Redo -> undoSteps.addLast(redoSteps.removeLast())
            }
            sealed = true
            version++
            return
        }
        val inverse = edit.inverse(before)
        val key = coalesceKey(edit)
        val top = undoSteps.lastOrNull()
        if (!sealed && key != null && top != null && top.key == key) {
            // Both set the same one value: the later edit alone redoes the pair, the earlier inverse undoes it.
            undoSteps[undoSteps.lastIndex] = Step(edit, top.inverse, key)
        } else {
            undoSteps.addLast(Step(edit, inverse, key))
            while (undoSteps.size > limit) undoSteps.removeFirst()
        }
        sealed = key == null
        redoSteps.clear()
        version++
    }

    /** The edit that undoes the last step, to be applied and then passed to [record]; null when there is none. */
    public fun undo(): GraphEdit? {
        val step = undoSteps.lastOrNull() ?: return null
        return step.inverse.also { pending = Pending(it, Kind.Undo) }
    }

    /** The edit that redoes the last undone step, to be applied and then passed to [record]; null when there is none. */
    public fun redo(): GraphEdit? {
        val step = redoSteps.lastOrNull() ?: return null
        return step.edit.also { pending = Pending(it, Kind.Redo) }
    }

    /** Ends the current run of merging edits: the next change starts a new step. */
    public fun seal() {
        sealed = true
    }

    /** Forgets every step (after loading another graph, say). */
    public fun clear() {
        undoSteps.clear()
        redoSteps.clear()
        pending = null
        sealed = true
        version++
    }

    public companion object {
        /** Steps kept by default: enough for a long session, small enough that memory never matters. */
        public const val DEFAULT_LIMIT: Int = 200

        /** What makes two consecutive edits one step: they set the same value. Null: never merged. */
        private fun coalesceKey(e: GraphEdit): Any? = when (e) {
            is GraphEdit.SetNodeValue -> listOf("value", e.nodeId, e.key)
            is GraphEdit.SetNodeTitle -> listOf("title", e.nodeId)
            is GraphEdit.SetPort -> if (e.port.id == e.portId) listOf("port", e.nodeId, e.direction, e.portId) else null
            is GraphEdit.SetFrameTitle -> listOf("frame", e.frameId)
            else -> null
        }
    }
}
