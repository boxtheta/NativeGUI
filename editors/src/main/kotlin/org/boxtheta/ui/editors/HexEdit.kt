package org.boxtheta.ui.editors

import androidx.compose.runtime.Stable

/**
 * One change to the bytes of a [HexEditor]. The editor never changes the bytes itself: every key and gesture that
 * would becomes one HexEdit delivered to `onEdit`; the owner applies it ([HexBytes.apply]), changes it, or ignores
 * it (a veto). [inverse] gives the edit that undoes it, computed against the bytes it applies to; the inverse of a
 * removal or an overwrite carries the very slice it removed, so undoing restores the original bytes (and their
 * "unchanged" mark, see [HexChanges]).
 *
 * An edit that does not fit the bytes (an offset past the end, an overwrite that runs past it) throws
 * [IllegalArgumentException] when applied.
 */
public sealed interface HexEdit {
    /** Writes [bytes] over the bytes from [offset]; the size does not change. */
    public data class Overwrite(val offset: Int, val bytes: HexBytes) : HexEdit

    /** Inserts [bytes] at [offset] (0 to size). */
    public data class Insert(val offset: Int, val bytes: HexBytes) : HexEdit

    /** Removes [length] bytes from [offset]. */
    public data class Delete(val offset: Int, val length: Int) : HexEdit

    /** [edits] in order, as one change (one undo step). */
    public data class Batch(val edits: List<HexEdit>) : HexEdit

    /** The edit that undoes this one when applied to `before.apply(this)`. */
    public fun inverse(before: HexBytes): HexEdit = when (this) {
        is Overwrite -> Overwrite(offset, before.slice(offset, offset + bytes.size))
        is Insert -> Delete(offset, bytes.size)
        is Delete -> Insert(offset, before.slice(offset, offset + length))
        is Batch -> {
            var b = before
            val inverses = ArrayList<HexEdit>(edits.size)
            for (e in edits) {
                inverses += e.inverse(b)
                b = b.apply(e)
            }
            Batch(inverses.asReversed().toList())
        }
    }

    /** How many bytes this edit adds (negative: removes). */
    public val sizeDelta: Int
        get() = when (this) {
            is Overwrite -> 0
            is Insert -> bytes.size
            is Delete -> -length
            is Batch -> edits.sumOf { it.sizeDelta }
        }
}

/** These bytes with [edit] applied. Throws [IllegalArgumentException] for an edit that does not fit. */
public fun HexBytes.apply(edit: HexEdit): HexBytes = when (edit) {
    is HexEdit.Overwrite -> {
        require(edit.offset >= 0 && edit.offset + edit.bytes.size <= size) { "overwrite of ${edit.bytes.size} bytes at ${edit.offset} runs past the end ($size)" }
        overwrite(edit.offset, edit.bytes)
    }
    is HexEdit.Insert -> {
        require(edit.offset in 0..size) { "insert at ${edit.offset} is outside 0..$size" }
        insert(edit.offset, edit.bytes)
    }
    is HexEdit.Delete -> {
        require(edit.length >= 0 && edit.offset >= 0 && edit.offset + edit.length <= size) { "delete of ${edit.length} bytes at ${edit.offset} runs past the end ($size)" }
        delete(edit.offset, edit.offset + edit.length)
    }
    is HexEdit.Batch -> edit.edits.fold(this) { b, e -> b.apply(e) }
}

/**
 * Undo and redo for a [HexEditor], built on [HexEdit.inverse]. The state form ([HexEditorState]) has one; a
 * controlled editor can use one too:
 *
 * ```kotlin
 * val history = remember { HexHistory() }
 * HexEditor(bytes, onEdit = { e -> history.record(bytes, e); bytes = bytes.apply(e) }, history = history)
 * ```
 *
 * With the history passed to the editor, Cmd/Ctrl+Z asks [undo] for the edit and sends it through `onEdit`; when
 * [record] then sees that very edit, it completes the undo. A run of typing is one step: consecutive edits that
 * continue each other (bytes written or inserted right after the previous ones, Backspace and Delete runs) join
 * the step until [seal]; the editor seals when the cursor moves by any other means, on a mode change and when it
 * gains focus. At most [limit] steps are kept.
 */
@Stable
public class HexHistory(public val limit: Int = DEFAULT_LIMIT) {
    internal val core = EditHistory<HexBytes, HexEdit>(limit, { e, b -> e.inverse(b) }, { HexEdit.Batch(it) }, ::continues)

    public val canUndo: Boolean get() = core.canUndo
    public val canRedo: Boolean get() = core.canRedo
    public val undoCount: Int get() = core.undoCount
    public val redoCount: Int get() = core.redoCount

    /** Records [edit], about to be applied to [before] (call it before applying). */
    public fun record(before: HexBytes, edit: HexEdit): Unit = core.record(before, edit)

    /** The edit that undoes the last step, to apply and then pass to [record]; null when there is none. */
    public fun undo(): HexEdit? = core.undo()

    /** The edit that redoes the last undone step; null when there is none. */
    public fun redo(): HexEdit? = core.redo()

    /** Ends the current run of typing: the next edit starts a new step. */
    public fun seal(): Unit = core.seal()

    /** Forgets every step. */
    public fun clear(): Unit = core.clear()

    public companion object {
        /** Steps kept by default. */
        public const val DEFAULT_LIMIT: Int = 500

        private fun continues(last: HexEdit, next: HexEdit): Boolean = when {
            last is HexEdit.Overwrite && next is HexEdit.Overwrite -> next.offset == last.offset + last.bytes.size
            last is HexEdit.Insert && next is HexEdit.Insert -> next.offset == last.offset + last.bytes.size
            // Backspace: each removal ends where the previous one began. Delete: each starts at the same place.
            last is HexEdit.Delete && next is HexEdit.Delete -> next.offset + next.length == last.offset || next.offset == last.offset
            else -> false
        }
    }
}
