package org.boxtheta.ui.editors

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable

/**
 * A change to a [Table], as a value: the application receives it through `onEdit`, may change or refuse it, and
 * applies it with [Table.apply]. Every edit has an [inverse] (computed from the table before it), which undo applies.
 */
@Immutable
public sealed interface TableEdit {
    /** The edit that takes the table after this edit back to [before]. */
    public fun inverse(before: Table): TableEdit

    /** Sets a rectangle of cells: [values] row by row, starting at [row], [column]. */
    public data class SetCells(val row: Int, val column: Int, val values: List<List<String>>) : TableEdit {
        override fun inverse(before: Table): TableEdit =
            SetCells(row, column, values.mapIndexed { r, line -> List(line.size) { c -> before.cell(row + r, column + c) } })
    }

    /** Inserts [rows] (each a full row of cells) before row [at] ([at] = the row count appends). */
    public data class InsertRows(val at: Int, val rows: List<List<String>>) : TableEdit {
        override fun inverse(before: Table): TableEdit = RemoveRows(at, rows.size)
    }

    /** Removes [count] rows from [at]. */
    public data class RemoveRows(val at: Int, val count: Int) : TableEdit {
        override fun inverse(before: Table): TableEdit = InsertRows(at, before.rows.subList(at, at + count).toList())
    }

    /** Moves the [count] rows from [from] so the first of them ends up at index [to] (indices after the move). */
    public data class MoveRows(val from: Int, val count: Int, val to: Int) : TableEdit {
        override fun inverse(before: Table): TableEdit = MoveRows(to, count, from)
    }

    /** Inserts [columns] before column [at], with their cells ([cells][row][k], or empty when [cells] is null). */
    public data class InsertColumns(val at: Int, val columns: List<TableColumn>, val cells: List<List<String>>? = null) : TableEdit {
        override fun inverse(before: Table): TableEdit = RemoveColumns(at, columns.size)
    }

    /** Removes [count] columns from [at], with their cells. */
    public data class RemoveColumns(val at: Int, val count: Int) : TableEdit {
        override fun inverse(before: Table): TableEdit =
            InsertColumns(at, before.columns.subList(at, at + count).toList(), before.rows.map { it.subList(at, at + count).toList() })
    }

    /** Replaces column [index]'s definition (name, type, width, …) with [column]; the cells keep their text. */
    public data class SetColumn(val index: Int, val column: TableColumn) : TableEdit {
        override fun inverse(before: Table): TableEdit = SetColumn(index, before.columns[index])
    }

    /** Several edits as one, applied in order. */
    public data class Batch(val edits: List<TableEdit>) : TableEdit {
        override fun inverse(before: Table): TableEdit {
            var t = before
            val inverses = ArrayList<TableEdit>(edits.size)
            for (e in edits) {
                inverses += e.inverse(t)
                t = t.apply(e)
            }
            return Batch(inverses.asReversed().toList())
        }
    }

    /** Whether the edit changes the table's shape (rows or columns) rather than only cell text. */
    public val isStructural: Boolean
        get() = when (this) {
            is SetCells -> false
            is Batch -> edits.any { it.isStructural }
            else -> true
        }
}

/** This table with [edit] applied. Throws [IllegalArgumentException] when the edit does not fit the table. */
public fun Table.apply(edit: TableEdit): Table = when (edit) {
    is TableEdit.SetCells -> {
        require(edit.row >= 0 && edit.column >= 0 && edit.row + edit.values.size <= rowCount) { "cells outside the table: $edit" }
        val out = rows.toMutableList()
        for ((r, line) in edit.values.withIndex()) {
            require(edit.column + line.size <= columnCount) { "cells outside the table: $edit" }
            val row = out[edit.row + r].toMutableList()
            for ((c, v) in line.withIndex()) row[edit.column + c] = v
            out[edit.row + r] = row
        }
        Table(columns, out)
    }
    is TableEdit.InsertRows -> {
        require(edit.at in 0..rowCount) { "row ${edit.at} outside 0..$rowCount" }
        for (r in edit.rows) require(r.size == columnCount) { "a row of ${r.size} cells for $columnCount columns" }
        Table(columns, rows.subList(0, edit.at) + edit.rows + rows.subList(edit.at, rowCount))
    }
    is TableEdit.RemoveRows -> {
        require(edit.count >= 0 && edit.at >= 0 && edit.at + edit.count <= rowCount) { "rows outside the table: $edit" }
        Table(columns, rows.subList(0, edit.at) + rows.subList(edit.at + edit.count, rowCount))
    }
    is TableEdit.MoveRows -> {
        require(edit.count >= 0 && edit.from >= 0 && edit.from + edit.count <= rowCount) { "rows outside the table: $edit" }
        require(edit.to >= 0 && edit.to + edit.count <= rowCount) { "target outside the table: $edit" }
        val moving = rows.subList(edit.from, edit.from + edit.count)
        val rest = rows.subList(0, edit.from) + rows.subList(edit.from + edit.count, rowCount)
        Table(columns, rest.subList(0, edit.to) + moving + rest.subList(edit.to, rest.size))
    }
    is TableEdit.InsertColumns -> {
        require(edit.at in 0..columnCount) { "column ${edit.at} outside 0..$columnCount" }
        val cells = edit.cells
        require(cells == null || cells.size == rowCount) { "cells for ${cells?.size} rows, the table has $rowCount" }
        val cols = columns.subList(0, edit.at) + edit.columns + columns.subList(edit.at, columnCount)
        val out = rows.mapIndexed { r, row ->
            val add = cells?.get(r) ?: List(edit.columns.size) { "" }
            require(add.size == edit.columns.size) { "row $r has ${add.size} new cells for ${edit.columns.size} columns" }
            row.subList(0, edit.at) + add + row.subList(edit.at, columnCount)
        }
        Table(cols, out)
    }
    is TableEdit.RemoveColumns -> {
        require(edit.count >= 0 && edit.at >= 0 && edit.at + edit.count <= columnCount) { "columns outside the table: $edit" }
        Table(
            columns.subList(0, edit.at) + columns.subList(edit.at + edit.count, columnCount),
            rows.map { it.subList(0, edit.at) + it.subList(edit.at + edit.count, columnCount) },
        )
    }
    is TableEdit.SetColumn -> {
        require(edit.index in 0 until columnCount) { "column ${edit.index} outside the table" }
        Table(columns.toMutableList().also { it[edit.index] = edit.column }, rows)
    }
    is TableEdit.Batch -> edit.edits.fold(this) { t, e -> t.apply(e) }
}

/**
 * Undo and redo for a [TableEditor] the application drives: [record] every edit it applies (before applying it),
 * and apply what [undo] and [redo] return. Each edit is one step (a paste, a fill, a row move: one step each).
 */
@Stable
public class TableHistory(limit: Int = DEFAULT_LIMIT) {
    private val steps = EditHistory<Table, TableEdit>(limit, { e, before -> e.inverse(before) }, { TableEdit.Batch(it) }, { _, _ -> false })

    /** Records [edit], about to be applied to [before]. */
    public fun record(before: Table, edit: TableEdit): Unit = steps.record(before, edit)

    /** The edit that undoes the last step (apply it and [record] it), or null. */
    public fun undo(): TableEdit? = steps.undo()

    /** The edit that redoes the last undone step, or null. */
    public fun redo(): TableEdit? = steps.redo()

    public fun clear(): Unit = steps.clear()

    public val canUndo: Boolean get() = steps.canUndo
    public val canRedo: Boolean get() = steps.canRedo
    public val undoCount: Int get() = steps.undoCount
    public val redoCount: Int get() = steps.redoCount

    public companion object {
        public const val DEFAULT_LIMIT: Int = 500
    }
}
