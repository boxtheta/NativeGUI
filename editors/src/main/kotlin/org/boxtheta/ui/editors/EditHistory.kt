package org.boxtheta.ui.editors

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/**
 * Undo and redo over edits with inverses, shared by [HexHistory] and [TableHistory] (the same rules as the graph
 * editor's GraphHistory): each step keeps the edits it is made of and their inverses. [record] is called before
 * an edit is applied to [D]; an edit returned by the last [undo] or [redo] (the same instance) completes that
 * undo or redo instead of recording a step. While not sealed, an edit that [continues] the last one of the top
 * step joins that step (typing a run of bytes is one step); [seal] ends the run. At most [limit] steps are kept.
 */
internal class EditHistory<D, E : Any>(
    val limit: Int,
    private val inverseOf: (edit: E, before: D) -> E,
    private val batch: (List<E>) -> E,
    private val continues: (last: E, next: E) -> Boolean,
) {
    init {
        require(limit > 0) { "the history limit must be positive" }
    }

    private class Step<E>(val edits: MutableList<E>, val inverses: MutableList<E>)

    private enum class Kind { Undo, Redo }

    private class Pending<E>(val edit: E, val kind: Kind)

    private val undoSteps = ArrayDeque<Step<E>>()
    private val redoSteps = ArrayDeque<Step<E>>()
    private var pending: Pending<E>? = null
    private var sealed = true
    var version by mutableIntStateOf(0)
        private set

    val canUndo: Boolean get() = version.let { undoSteps.isNotEmpty() }
    val canRedo: Boolean get() = version.let { redoSteps.isNotEmpty() }
    val undoCount: Int get() = version.let { undoSteps.size }
    val redoCount: Int get() = version.let { redoSteps.size }

    fun record(before: D, edit: E) {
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
        val inverse = inverseOf(edit, before)
        val top = undoSteps.lastOrNull()
        if (!sealed && top != null && continues(top.edits.last(), edit)) {
            top.edits += edit
            top.inverses += inverse
        } else {
            undoSteps.addLast(Step(mutableListOf(edit), mutableListOf(inverse)))
            while (undoSteps.size > limit) undoSteps.removeFirst()
        }
        sealed = false
        redoSteps.clear()
        version++
    }

    fun undo(): E? {
        val step = undoSteps.lastOrNull() ?: return null
        val e = if (step.inverses.size == 1) step.inverses[0] else batch(step.inverses.asReversed().toList())
        pending = Pending(e, Kind.Undo)
        return e
    }

    fun redo(): E? {
        val step = redoSteps.lastOrNull() ?: return null
        val e = if (step.edits.size == 1) step.edits[0] else batch(step.edits.toList())
        pending = Pending(e, Kind.Redo)
        return e
    }

    fun seal() {
        sealed = true
    }

    fun clear() {
        undoSteps.clear()
        redoSteps.clear()
        pending = null
        sealed = true
        version++
    }
}
