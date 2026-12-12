package org.boxtheta.ui.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import kotlin.math.max
import kotlin.math.min

/** A rectangle of cells, zero-based and inclusive. */
@Immutable
public data class TableRange(val top: Int, val left: Int, val bottom: Int, val right: Int) {
    public val rows: Int get() = bottom - top + 1
    public val columns: Int get() = right - left + 1
    public operator fun contains(cell: Pair<Int, Int>): Boolean = cell.first in top..bottom && cell.second in left..right
}

/**
 * The view state of a [TableEditor] that the application may hold, read and set: the active cell, the selection,
 * whether a cell is being edited, the scroll position and column widths set by dragging. None of it is part of
 * the table and none of it is undone.
 *
 * The active cell is ([row], [column]); [row] equals the row count on the "new row" line. The selection is the
 * rectangle from the active cell to ([extentRow], [extentColumn]).
 */
@Stable
public class TableEditorView(firstRowNumber: Int = 1) {
    /**
     * The number of the first row: the gutter's first number and the row of cell names (A0 when 0), used by the
     * status bar, the accessible names, the announcements and [TableEditorState.firstProblem]'s
     * [TableProblem.describe]. `TableEditor(firstRowNumber = …)`, when given, sets it.
     */
    public var firstRowNumber: Int by mutableIntStateOf(firstRowNumber)

    public var row: Int by mutableIntStateOf(0)
        internal set
    public var column: Int by mutableIntStateOf(0)
        internal set
    public var extentRow: Int by mutableIntStateOf(0)
        internal set
    public var extentColumn: Int by mutableIntStateOf(0)
        internal set

    /** The selected rectangle (the active cell alone when nothing more is selected). */
    public val selection: TableRange
        get() = TableRange(min(row, extentRow), min(column, extentColumn), max(row, extentRow), max(column, extentColumn))

    /** True while a cell is being edited in place. */
    public val editing: Boolean get() = draft != null

    /** Makes ([row], [column]) the active cell alone, scrolls it into view and moves keyboard focus to the grid. */
    public fun focusCell(row: Int, column: Int) {
        select(row, column, row, column)
        focusRequest++
    }

    /** Selects the rectangle from the active cell ([row], [column]) to ([toRow], [toColumn]) and scrolls it into view. */
    public fun select(row: Int, column: Int, toRow: Int = row, toColumn: Int = column) {
        draft = null
        this.row = row
        this.column = column
        extentRow = toRow
        extentColumn = toColumn
        revealRequest++
    }

    /**
     * Edits the active cell with [text] in its editor (as typing into it does), keeping the selection; the edit is
     * committed by Enter or Tab and cancelled by Esc as usual.
     */
    public fun edit(text: String) {
        draft = TextFieldValue(text, androidx.compose.ui.text.TextRange(text.length))
        draftByTyping = false
    }

    /** Opens the choice list of the active cell (when it is a choice cell). */
    public fun openChoices() {
        choiceOpen = true
    }

    /** Opens the context menu at [position] (window coordinates) for the selection. */
    public fun openMenu(position: DpOffset) {
        menuAt = position
    }

    /** The text being typed into the active cell, or null when not editing. */
    internal var draft: TextFieldValue? by mutableStateOf(null)

    /** Whether the draft started by typing (arrows then commit and move) or by F2, Enter or a double-click. */
    internal var draftByTyping: Boolean by mutableStateOf(false)

    /** The choice list of the active cell is open, with [choiceIndex] highlighted. */
    internal var choiceOpen: Boolean by mutableStateOf(false)
    internal var choiceIndex: Int by mutableIntStateOf(0)

    /** The context menu, at a position in window coordinates, or null. */
    internal var menuAt: DpOffset? by mutableStateOf(null)

    /** The column whose name is being edited in its header, and the name typed so far. */
    internal var renaming: Int? by mutableStateOf(null)
    internal var renameDraft: TextFieldValue by mutableStateOf(TextFieldValue(""))

    /** Scroll position of the body in px. */
    internal var scrollX: Float by mutableFloatStateOf(0f)
    internal var scrollY: Float by mutableFloatStateOf(0f)

    /** Widths set by dragging a header border, by column id. */
    internal val widths = mutableStateMapOf<String, Dp>()

    /** Bumped to ask the editor to focus the grid, and to scroll the active cell into view. */
    internal var focusRequest: Int by mutableIntStateOf(0)
    internal var revealRequest: Int by mutableIntStateOf(0)

    /** The last announcement (a polite live region) and the message the status bar shows, if any. */
    internal var announcement: String by mutableStateOf("")
    internal var message: String? by mutableStateOf(null)
}

/** Remembers a [TableEditorView]. */
@Composable
public fun rememberTableEditorView(firstRowNumber: Int = 1): TableEditorView = remember { TableEditorView(firstRowNumber) }

/**
 * The state form of [TableEditor]: a table the state owns. Edits from the editor go through [apply], which runs
 * [filter] (return null to refuse an edit, or another edit to apply instead), records the result in [history]
 * and applies it. [undo] and [redo] step through the history without the filter.
 *
 * [initial] is the table the state started with (or last [load]ed), [table] the current one. [hasChanges] is
 * true while the table is not the saved one ([markSaved]); [isValid] and [firstProblem] report the cells that
 * do not fit their columns. All of these are observable.
 */
@Stable
public class TableEditorState(
    initial: Table,
    private val filter: (table: Table, edit: TableEdit) -> TableEdit? = { _, e -> e },
    historyLimit: Int = TableHistory.DEFAULT_LIMIT,
    /** The active cell, selection, editing and scroll state. */
    public val view: TableEditorView = TableEditorView(),
) {
    /** The table the state started with, or the last one [load]ed. */
    public var initial: Table by mutableStateOf(initial)
        private set

    private var current by mutableStateOf(initial)

    /** The undo and redo steps. */
    public val history: TableHistory = TableHistory(historyLimit)

    /** The current table. Setting it replaces the content (not an edit) and clears the history. */
    public var table: Table
        get() = current
        set(value) {
            current = value
            history.clear()
        }

    /** The save point: [hasChanges] compares against it. */
    public var saved: Table by mutableStateOf(initial)
        private set

    private val hasChangesState = derivedStateOf { current != saved }
    private val problemState = derivedStateOf { current.firstProblem }

    /** True while the table is not the saved table. */
    public val hasChanges: Boolean get() = hasChangesState.value

    /** The first cell (row by row) that does not fit its column, or null. */
    public val firstProblem: TableProblem? get() = problemState.value?.let { p ->
        val first = view.firstRowNumber
        if (p.firstRowNumber == first) p else p.copy(firstRowNumber = first)
    }

    /** The number of the first row ([view]'s [TableEditorView.firstRowNumber]): [firstProblem] names cells by it. */
    public var firstRowNumber: Int
        get() = view.firstRowNumber
        set(value) {
            view.firstRowNumber = value
        }

    /** True when every cell fits its column. */
    public val isValid: Boolean get() = problemState.value == null

    public val canUndo: Boolean get() = history.canUndo
    public val canRedo: Boolean get() = history.canRedo

    /** Applies [edit] (after the filter) as one undo step; false when the filter refused it. */
    public fun apply(edit: TableEdit): Boolean {
        val e = filter(current, edit) ?: return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    public fun undo(): Boolean = step(history.undo())

    public fun redo(): Boolean = step(history.redo())

    private fun step(e: TableEdit?): Boolean {
        if (e == null) return false
        val next = current.apply(e)
        history.record(current, e)
        current = next
        return true
    }

    /** Makes the current table the save point. The history is kept. */
    public fun markSaved() {
        saved = current
    }

    /** Replaces the content with [table]: it becomes [initial] and the save point, the history is cleared. */
    public fun load(table: Table) {
        initial = table
        saved = table
        this.table = table
        view.select(0, 0)
        view.scrollX = 0f
        view.scrollY = 0f
    }

    /** Makes ([row], [column]) the active cell, scrolls to it and focuses the grid (as [TableEditorView.focusCell]). */
    public fun focusCell(row: Int, column: Int): Unit = view.focusCell(row, column)
}

/** Remembers a [TableEditorState] that owns [initial]. */
@Composable
public fun rememberTableEditorState(
    initial: Table,
    filter: (table: Table, edit: TableEdit) -> TableEdit? = { _, e -> e },
    firstRowNumber: Int = 1,
): TableEditorState = remember { TableEditorState(initial, filter, view = TableEditorView(firstRowNumber)) }
