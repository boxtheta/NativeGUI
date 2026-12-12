package org.boxtheta.ui.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue

/**
 * The state form of [HexEditor]: bytes the state owns. Edits from the editor go through [apply], which runs
 * [filter] (return null to refuse an edit, or another edit to apply instead), records the result in [history] and
 * applies it. [undo] and [redo] step through the history without the filter.
 *
 * [initial] is the content the state started with (or last [load]ed), [bytes] the current one. The save point
 * ([saved], moved by [markSaved]) is what the changed-byte marks compare against: [changedCount] bytes differ
 * from it, and [hasChanges] is true while the content is not the saved content. All of these are observable.
 */
@Stable
public class HexEditorState(
    initial: HexBytes,
    private val filter: (bytes: HexBytes, edit: HexEdit) -> HexEdit? = { _, e -> e },
    historyLimit: Int = HexHistory.DEFAULT_LIMIT,
    /** The cursor, selection, mode, row width and byte order. */
    public val view: HexEditorView = HexEditorView(),
) {
    /** The content the state started with, or the last one [load]ed. */
    public var initial: HexBytes by mutableStateOf(initial)
        private set

    private var current by mutableStateOf(initial)

    /** The undo and redo steps. */
    public val history: HexHistory = HexHistory(historyLimit)

    /** The current bytes. Setting them replaces the content (not an edit) and clears the history. */
    public var bytes: HexBytes
        get() = current
        set(value) {
            current = value
            history.clear()
        }

    /** The save point: what [changedCount] and the changed-byte marks compare against. */
    public var saved: HexBytes by mutableStateOf(initial)
        private set

    internal val changes: HexChanges by derivedStateOf { HexChanges(saved) }

    private val changedState = derivedStateOf { changes.count(current) }
    private val hasChangesState = derivedStateOf { changes.differs(current) }

    /** Bytes written since the save point (see [HexChanges]). */
    public val changedCount: Int get() = changedState.value

    /** True while the bytes are not the saved bytes. */
    public val hasChanges: Boolean get() = hasChangesState.value

    /**
     * Overwrite or insert ([view]'s mode, observable and settable here). Insert takes effect only where the bytes
     * may grow (`HexEditor(resizable = true)`); a fixed-size editor stays in overwrite.
     */
    public var mode: HexMode
        get() = view.mode
        set(value) {
            view.mode = value
        }

    public val canUndo: Boolean get() = history.canUndo
    public val canRedo: Boolean get() = history.canRedo

    /** Applies [edit] (after the filter) as one undo step; false when the filter refused it. */
    public fun apply(edit: HexEdit): Boolean {
        val e = filter(current, edit) ?: return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    public fun undo(): Boolean = step(history.undo())

    public fun redo(): Boolean = step(history.redo())

    private fun step(e: HexEdit?): Boolean {
        if (e == null) return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    /** Makes the current bytes the save point: the changed marks clear. The history is kept. */
    public fun markSaved() {
        saved = current
    }

    /** Replaces the content with [bytes]: it becomes [initial] and the save point, the history is cleared. */
    public fun load(bytes: HexBytes) {
        initial = bytes
        saved = bytes
        this.bytes = bytes
        view.moveTo(0)
        view.scrollPx = 0f
    }

    /** The current bytes as a new array. */
    public fun toByteArray(): ByteArray = current.toByteArray()
}

/** Remembers a [HexEditorState] that owns [initial], starting in [mode]. */
@Composable
public fun rememberHexEditorState(
    initial: ByteArray,
    bytesPerRow: Int = HexEditorDefaults.BYTES_PER_ROW_AUTO,
    defaultEndianness: Endianness = Endianness.Little,
    filter: (bytes: HexBytes, edit: HexEdit) -> HexEdit? = { _, e -> e },
    mode: HexMode = HexMode.Overwrite,
): HexEditorState = remember { HexEditorState(HexBytes.of(initial), filter, view = HexEditorView(bytesPerRow, defaultEndianness, mode)) }
