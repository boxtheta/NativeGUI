package org.boxtheta.ui.editors

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.asAwtTransferable
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import kotlin.math.max
import kotlin.math.min

/** The words of the table editor's announcements and messages. */
internal object TableWords {
    val READ_ONLY: String get() = Texts.table.readOnly
    val REFUSED: String get() = Texts.table.refused.edit
    val NOTHING_TO_PASTE: String get() = Texts.table.refused.nothingToPaste
    val ROWS_LOCKED: String get() = Texts.table.refused.rowsLocked
    val COLUMNS_LOCKED: String get() = Texts.table.refused.columnsLocked
    val NO_COLUMNS: String get() = Texts.table.refused.noColumns
    fun notEditable(name: String) = Texts.table.refused.notEditable(name = name)
    fun maxRows(n: Int) = Texts.table.refused.maxRows(rows = rows(n))
    fun rows(n: Int) = Texts.table.counts.rows(n)
    fun columns(n: Int) = Texts.table.counts.columns(n)
    fun cells(r: Int, c: Int) = if (r == 1 && c == 1) Texts.table.counts.oneCell else "$r × $c"
}

/**
 * The table editor's behaviour: navigation, editing, clipboard, structure, announcements. The composables read it
 * and the key and pointer handlers call into it; everything the application sees goes out as a [TableEdit]
 * through [onEdit] or as a change of the [view].
 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
internal class TableController(val view: TableEditorView) {
    var table: Table by mutableStateOf(Table.Empty)
    var onEdit: (TableEdit) -> Unit = {}
    var readOnly = false
    var enabled = true
    var columnsEditable = true
    var rowsEditable = true
    var maxRows = Int.MAX_VALUE
    var firstRowNumber = 1
    var onUndo: (() -> Boolean)? = null
    var onRedo: (() -> Boolean)? = null
    var clipboard: Clipboard? = null
    var scope: CoroutineScope? = null
    var focusManager: FocusManager? = null
    var system = KeySystem.current
    val gridRequester = FocusRequester()
    val editRequester = FocusRequester()

    /** Whether the cell editor has keyboard focus (it gets it a frame after editing starts). */
    var editFocused = false

    /** Geometry from the last layout, in px: row height, body viewport, column lefts (from 0) and widths. */
    var rowPx by mutableFloatStateOf(28f)
    var viewportH by mutableFloatStateOf(0f)
    var viewportW by mutableFloatStateOf(0f)
    var colX: FloatArray by mutableStateOf(FloatArray(0))
    var colW: FloatArray by mutableStateOf(FloatArray(0))

    val editable: Boolean get() = enabled && !readOnly
    val structureRows: Boolean get() = editable && rowsEditable
    val structureColumns: Boolean get() = editable && columnsEditable
    val canAddRows: Boolean get() = structureRows && table.rowCount < maxRows && table.columnCount > 0

    /** The "new row" line is shown (as the last line) while rows may be added. */
    val newRowLine: Boolean get() = canAddRows
    val lines: Int get() = table.rowCount + if (newRowLine) 1 else 0
    val lastLine: Int get() = max(0, lines - 1)
    val lastColumn: Int get() = max(0, table.columnCount - 1)
    val contentH: Float get() = lines * rowPx
    val contentW: Float get() = if (colX.isEmpty()) 0f else colX.last() + colW.last()
    val maxScrollY: Float get() = max(0f, contentH - viewportH)
    val maxScrollX: Float get() = max(0f, contentW - viewportW)

    /** Whether the table is too high or too wide for its place, so that it has a scrollbar. */
    val scrollsV: Boolean get() = contentH > viewportH + 0.5f
    val scrollsH: Boolean get() = contentW > viewportW + 0.5f
    val pageRows: Int get() = max(1, (viewportH / rowPx).toInt() - 1)

    fun cellName(row: Int, column: Int) = Table.cellName(row, column, firstRowNumber)

    // ------------------------------------------------------------------ announcements

    fun announce(text: String) {
        view.announcement = text
    }

    fun refuse(text: String) {
        view.message = text
        announce(text)
    }

    // ------------------------------------------------------------------ navigation

    /** Keeps the active cell and the extent inside the table (after the table changed under them). */
    fun clamp() {
        val lr = lastLine
        val lc = lastColumn
        if (view.row > lr) view.row = lr
        if (view.column > lc) view.column = lc
        if (view.extentRow > lr) view.extentRow = lr
        if (view.extentColumn > lc) view.extentColumn = lc
        if (view.draft != null && (table.columnCount == 0 || view.row > lr)) view.draft = null
        if (view.renaming?.let { it >= table.columnCount } == true) view.renaming = null
        view.scrollY = view.scrollY.coerceIn(0f, maxScrollY)
        view.scrollX = view.scrollX.coerceIn(0f, maxScrollX)
    }

    /** Moves the active cell (or with [extend] the selection's other corner) to [row], [column]. */
    fun moveTo(row: Int, column: Int, extend: Boolean = false) {
        if (table.columnCount == 0) return
        val c = column.coerceIn(0, lastColumn)
        if (extend) {
            // The selection never takes in the "new row" line.
            val r = row.coerceIn(0, max(0, table.rowCount - 1))
            if (view.row >= table.rowCount) return
            view.extentRow = r
            view.extentColumn = c
            reveal(r, c)
        } else {
            val r = row.coerceIn(0, lastLine)
            view.row = r
            view.column = c
            view.extentRow = r
            view.extentColumn = c
            reveal(r, c)
        }
        view.message = null
        view.choiceOpen = false
    }

    fun reveal(row: Int = view.row, column: Int = view.column) {
        if (viewportH <= 0f) return // not laid out yet: the editor reveals once it is
        val top = row * rowPx
        if (top < view.scrollY) view.scrollY = top
        else if (top + rowPx > view.scrollY + viewportH) view.scrollY = min(maxScrollY, top + rowPx - viewportH).coerceAtLeast(0f)
        if (column in colX.indices) {
            val l = colX[column]
            val r = l + colW[column]
            if (l < view.scrollX) view.scrollX = l
            else if (r > view.scrollX + viewportW) view.scrollX = min(maxScrollX, max(l, r - viewportW))
        }
    }

    fun scrollBy(dx: Float, dy: Float) {
        view.scrollX = (view.scrollX + dx).coerceIn(0f, maxScrollX)
        view.scrollY = (view.scrollY + dy).coerceIn(0f, maxScrollY)
    }

    fun selectRows(from: Int, to: Int) {
        if (table.columnCount == 0 || table.rowCount == 0) return
        val a = from.coerceIn(0, table.rowCount - 1)
        val b = to.coerceIn(0, table.rowCount - 1)
        view.draft = null
        view.row = a
        view.column = 0
        view.extentRow = b
        view.extentColumn = lastColumn
        view.choiceOpen = false
        announce(Texts.table.announce.rowsSelected(kotlin.math.abs(b - a) + 1))
    }

    fun selectColumns(from: Int, to: Int) {
        if (table.columnCount == 0) return
        val a = from.coerceIn(0, lastColumn)
        val b = to.coerceIn(0, lastColumn)
        view.draft = null
        view.row = 0
        view.column = a
        view.extentRow = max(0, table.rowCount - 1)
        view.extentColumn = b
        view.choiceOpen = false
        reveal(view.row, a)
        announce(Texts.table.announce.columnsSelected(kotlin.math.abs(b - a) + 1))
    }

    fun selectAll() {
        if (table.columnCount == 0 || table.rowCount == 0) return
        view.row = 0
        view.column = 0
        view.extentRow = table.rowCount - 1
        view.extentColumn = lastColumn
        val one = table.rowCount == 1 && table.columnCount == 1
        val cells = TableWords.cells(table.rowCount, table.columnCount)
        announce(if (one) Texts.table.announce.allOneCellSelected else Texts.table.announce.allSelected(cells = cells))
    }

    /** True when the selection covers whole rows / whole columns. */
    val rowsSelected: Boolean get() = view.selection.let { it.left == 0 && it.right == lastColumn && table.columnCount > 0 && view.row < table.rowCount }
    val columnsSelected: Boolean get() = view.selection.let { it.top == 0 && it.bottom == table.rowCount - 1 && table.rowCount > 0 }

    // ------------------------------------------------------------------ keys

    private fun isPrimary(e: KeyEvent) = if (system == KeySystem.Mac) e.isMetaPressed else e.isCtrlPressed

    /** Keys on the grid while no cell is being edited. */
    fun onKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || !enabled) return false
        val shift = e.isShiftPressed
        // What AltGr or Option types is typed, and no shortcut.
        val typing = typesWithAlt(e, system)
        val primary = isPrimary(e) && !typing
        val alt = e.isAltPressed && !typing
        val sel = view.selection
        if (view.choiceOpen) return choiceKey(e)
        if (table.columnCount == 0) {
            if (primary && !alt && e.key == Key.Z) return if (shift) redo() else undo()
            return false
        }
        if (alt && !primary) when (e.key) {
            Key.DirectionUp -> { moveRows(-1); return true }
            Key.DirectionDown -> { moveRows(1); return true }
        }
        // Not with Alt: on Windows that is also AltGr with a key that types nothing, such as X on a German keyboard.
        if (primary && !alt) when (e.key) {
            Key.Z -> return if (shift) redo() else undo()
            Key.Y -> return redo()
            Key.A -> { selectAll(); return true }
            Key.C -> { copy(); return true }
            Key.X -> { cut(); return true }
            Key.V -> { paste(); return true }
        }
        if (primary) when (e.key) {
            Key.DirectionUp -> { moveTo(0, if (shift) view.extentColumn else view.column, shift); return true }
            Key.DirectionDown -> { moveTo(if (shift) table.rowCount - 1 else lastLine, if (shift) view.extentColumn else view.column, shift); return true }
            Key.DirectionLeft -> { moveTo(if (shift) view.extentRow else view.row, 0, shift); return true }
            Key.DirectionRight -> { moveTo(if (shift) view.extentRow else view.row, lastColumn, shift); return true }
            Key.MoveHome -> { moveTo(0, 0, shift); return true }
            Key.MoveEnd -> { moveTo(table.rowCount - 1, lastColumn, shift); return true }
            Key.Enter, Key.NumPadEnter -> return false
        }
        val r = if (shift) view.extentRow else view.row
        val c = if (shift) view.extentColumn else view.column
        when (e.key) {
            Key.DirectionUp -> { moveTo(r - 1, c, shift); return true }
            Key.DirectionDown -> { moveTo(r + 1, c, shift); return true }
            Key.DirectionLeft -> { moveTo(r, c - 1, shift); return true }
            Key.DirectionRight -> { moveTo(r, c + 1, shift); return true }
            Key.MoveHome -> { moveTo(r, 0, shift); return true }
            Key.MoveEnd -> { moveTo(r, lastColumn, shift); return true }
            Key.PageUp -> { moveTo(r - pageRows, c, shift); return true }
            Key.PageDown -> { moveTo(r + pageRows, c, shift); return true }
            Key.Tab -> return false // leaves the grid: the grid is one Tab stop
            Key.Enter, Key.NumPadEnter, Key.F2 -> { activate(); return true }
            Key.Escape -> {
                if (sel.rows > 1 || sel.columns > 1) { moveTo(view.row, view.column); return true }
                return false // nothing to cancel: let a dialog close
            }
            Key.Delete, Key.Backspace -> { clear(); return true }
            Key.Spacebar -> if (!primary && !alt) {
                val type = table.columns[view.column].type
                if (type is TableColumnType.Boolean) { toggle(); return true }
                if (type is TableColumnType.Choice) { openChoice(); return true }
            }
        }
        if (!primary && !alt) {
            typedCharacter(e)?.let {
                startEdit(String(Character.toChars(it)), byTyping = true)
                return true
            }
        }
        return false
    }

    /** Keys while the choice list is open: arrows move, Enter or Space picks, Esc or Tab closes. */
    private fun choiceKey(e: KeyEvent): Boolean {
        val type = table.columns.getOrNull(view.column)?.type as? TableColumnType.Choice ?: run { view.choiceOpen = false; return false }
        val n = type.options.size
        when (e.key) {
            Key.DirectionUp -> view.choiceIndex = max(0, view.choiceIndex - 1)
            Key.DirectionDown -> view.choiceIndex = min(n - 1, view.choiceIndex + 1)
            Key.MoveHome -> view.choiceIndex = 0
            Key.MoveEnd -> view.choiceIndex = n - 1
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> type.options.getOrNull(view.choiceIndex)?.let { pickChoice(it) }
            Key.Escape -> view.choiceOpen = false
            Key.Tab -> { view.choiceOpen = false; return false }
            else -> return true
        }
        return true
    }

    /** Enter, F2 or a double-click: edits the cell keeping its text, opens a choice list, toggles a checkbox. */
    fun activate() {
        when (table.columns.getOrNull(view.column)?.type) {
            null -> return
            is TableColumnType.Choice -> openChoice()
            is TableColumnType.Boolean -> toggle()
            else -> startEdit(null, byTyping = false)
        }
    }

    private fun checkEditable(column: Int): Boolean {
        if (!editable) { refuse(TableWords.READ_ONLY); return false }
        val col = table.columns.getOrNull(column) ?: return false
        if (!col.editable) { refuse(TableWords.notEditable(col.name)); return false }
        return true
    }

    /** Starts editing the active cell with [text] (typing replaces) or its own text (F2, Enter). */
    fun startEdit(text: String?, byTyping: Boolean) {
        if (!checkEditable(view.column)) return
        if (view.row >= table.rowCount && !canAddRows) { refuse(TableWords.maxRows(maxRows)); return }
        val current = if (view.row < table.rowCount) table.cell(view.row, view.column) else ""
        val t = text ?: current
        view.extentRow = view.row
        view.extentColumn = view.column
        view.draft = TextFieldValue(t, TextRange(t.length))
        view.draftByTyping = byTyping
        view.message = null
        reveal()
        announce(Texts.table.announce.editing(cell = cellName(view.row, view.column)))
    }

    /** Keys inside the cell editor. */
    fun onEditKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        val shift = e.isShiftPressed
        when (e.key) {
            Key.Enter, Key.NumPadEnter -> { commitAndMove(if (shift) -1 else 1, 0); return true }
            Key.Tab -> { commitAndMove(0, if (shift) -1 else 1); return true }
            Key.Escape -> { cancelEdit(); return true }
            Key.DirectionUp -> { commitAndMove(-1, 0); return true }
            Key.DirectionDown -> { commitAndMove(1, 0); return true }
            Key.DirectionLeft, Key.DirectionRight -> {
                // Typed into: the arrows leave the cell; opened with F2 or Enter: they move the caret.
                if (view.draftByTyping) { commitAndMove(0, if (e.key == Key.DirectionLeft) -1 else 1); return true }
            }
        }
        return false
    }

    /**
     * Keys that reach the grid while a cell is being edited but before the cell editor has focus (typing fast
     * after the first character): characters go into the draft, Enter, Tab and Esc work as in the editor.
     */
    fun onEarlyEditKey(e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown) return false
        if (onEditKey(e)) return true
        val d = view.draft ?: return false
        if ((isPrimary(e) || e.isAltPressed) && !typesWithAlt(e, system)) return false
        val t = d.text + String(Character.toChars(typedCharacter(e) ?: return false))
        view.draft = TextFieldValue(t, TextRange(t.length))
        return true
    }

    /** Whether [x], [y], in px from the grid's corner, is in the cell that is being edited, below the header and beside the gutter. */
    fun isInOpenCell(x: Float, y: Float, gutter: Float, header: Float): Boolean {
        if (view.draft == null || view.column !in colX.indices || x < gutter || y < header) return false
        val left = gutter + colX[view.column] - view.scrollX
        val top = header + view.row * rowPx - view.scrollY
        return x >= left && x < left + colW[view.column] && y >= top && y < top + rowPx
    }

    /** Whether [x], [y], in px from the grid's corner, is in the field that renames a column, in the header and beside the gutter. */
    fun isInNameField(x: Float, y: Float, gutter: Float, header: Float): Boolean {
        val k = view.renaming ?: return false
        if (k !in colX.indices || x < gutter || y >= header) return false
        val left = gutter + colX[k] - view.scrollX
        return x >= left && x < left + colW[k]
    }

    fun commit() {
        val d = view.draft ?: return
        view.draft = null
        setCell(view.row, view.column, d.text)
    }

    fun cancelEdit() {
        view.draft = null
        announce(Texts.table.announce.editCancelled)
        runCatching { gridRequester.requestFocus() }
    }

    /** Commits, then moves by rows and columns; Tab past the last column goes on to the next row's first. */
    fun commitAndMove(dr: Int, dc: Int) {
        val wasNew = view.row >= table.rowCount
        val text = view.draft?.text
        commit()
        var r = view.row + dr
        var c = view.column + dc
        if (dc != 0 && c > lastColumn) { c = 0; r++ }
        if (dc != 0 && c < 0) { c = lastColumn; r-- }
        // An appended row arrives with the next composition: allow the line after it now, clamp later.
        val appended = wasNew && !text.isNullOrEmpty()
        val limit = if (appended) lastLine + 1 else lastLine
        r = r.coerceIn(0, limit)
        view.row = r
        view.column = c.coerceIn(0, lastColumn)
        view.extentRow = view.row
        view.extentColumn = view.column
        reveal()
        runCatching { gridRequester.requestFocus() }
    }

    fun setCell(row: Int, column: Int, text: String) {
        if (row >= table.rowCount) {
            if (text.isEmpty()) return
            if (!canAddRows) { refuse(TableWords.maxRows(maxRows)); return }
            val line = table.blankRow().toMutableList().also { it[column] = text }
            send(TableEdit.InsertRows(table.rowCount, listOf(line)))
            announce(Texts.table.announce.rowAdded(row = table.rowCount + firstRowNumber))
        } else if (table.cell(row, column) != text) {
            send(TableEdit.SetCells(row, column, listOf(listOf(text))))
            table.columns[column].check(text)?.let { announce("${cellName(row, column)}: $it") }
        }
    }

    // ------------------------------------------------------------------ choice and checkbox

    fun openChoice() {
        if (!checkEditable(view.column)) return
        if (view.row >= table.rowCount && !canAddRows) return
        val type = table.columns[view.column].type as? TableColumnType.Choice ?: return
        val current = if (view.row < table.rowCount) table.cell(view.row, view.column) else ""
        view.choiceIndex = max(0, type.options.indexOf(current))
        view.choiceOpen = true
        reveal()
        announce(Texts.table.announce.options(type.options.size))
    }

    fun pickChoice(option: String) {
        view.choiceOpen = false
        setCell(view.row, view.column, option)
        runCatching { gridRequester.requestFocus() }
    }

    /** Space on a checkbox cell: sets every checkbox cell of the selection to the opposite of the active one. */
    fun toggle() {
        if (!checkEditable(view.column)) return
        val sel = view.selection
        if (view.row >= table.rowCount) {
            setCell(view.row, view.column, "true")
            return
        }
        val next = (!TableColumnType.Boolean.isChecked(table.cell(view.row, view.column))).toString()
        val values = (sel.top..min(sel.bottom, table.rowCount - 1)).map { r ->
            (sel.left..sel.right).map { c ->
                val col = table.columns[c]
                if (col.type is TableColumnType.Boolean && col.editable) next else table.cell(r, c)
            }
        }
        if (values.isEmpty()) return
        send(TableEdit.SetCells(sel.top, sel.left, values))
        announce(if (next == "true") Texts.table.announce.checked else Texts.table.announce.unchecked)
    }

    // ------------------------------------------------------------------ cells

    /** Delete, Backspace: empties the selected cells of editable columns. */
    fun clear() {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        val sel = view.selection
        val bottom = min(sel.bottom, table.rowCount - 1)
        if (bottom < sel.top) return
        val values = (sel.top..bottom).map { r -> (sel.left..sel.right).map { c -> if (table.columns[c].editable) "" else table.cell(r, c) } }
        val before = (sel.top..bottom).map { r -> (sel.left..sel.right).map { c -> table.cell(r, c) } }
        if (values == before) return
        send(TableEdit.SetCells(sel.top, sel.left, values))
        announce(Texts.table.announce.cleared(cells = TableWords.cells(bottom - sel.top + 1, sel.columns)))
    }

    private fun selectedCells(): List<List<String>>? {
        val sel = view.selection
        val bottom = min(sel.bottom, table.rowCount - 1)
        if (bottom < sel.top || table.columnCount == 0) return null
        return (sel.top..bottom).map { r -> (sel.left..sel.right).map { c -> table.cell(r, c) } }
    }

    fun copy(): Boolean {
        val cells = selectedCells() ?: return false
        val text = TableCsv.toTsv(cells)
        val cb = clipboard
        scope?.launch { runCatching { cb?.setClipEntry(ClipEntry(StringSelection(text))) } }
        announce(Texts.table.announce.copied(cells = TableWords.cells(cells.size, cells[0].size)))
        return true
    }

    fun cut() {
        if (!copy()) return
        if (editable) clear()
    }

    fun paste() {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        val cb = clipboard ?: return
        val s = scope ?: return
        s.launch {
            val text = runCatching { cb.getClipEntry()?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String? }.getOrNull()
            if (text.isNullOrEmpty()) refuse(TableWords.NOTHING_TO_PASTE) else pasteCells(TableCsv.fromTsv(text))
        }
    }

    /**
     * Pastes [cells] at the selection: one value into a larger selection fills it; a block goes from the
     * selection's top-left corner, adding rows past the last one when rows may be added (up to [maxRows]); columns
     * past the last one are dropped (and announced). Cells of columns that are not editable keep their text.
     */
    fun pasteCells(cells: List<List<String>>) {
        if (table.columnCount == 0) { refuse(TableWords.NO_COLUMNS); return }
        val sel = view.selection
        val single = cells.size == 1 && cells[0].size == 1
        val block = if (single && (sel.rows > 1 || sel.columns > 1) && sel.bottom < table.rowCount) List(sel.rows) { List(sel.columns) { cells[0][0] } } else cells
        val top = min(sel.top, table.rowCount)
        val left = sel.left
        val width = min(block[0].size, table.columnCount - left)
        val notes = ArrayList<String>()
        if (width < block[0].size) notes += Texts.table.announce.columnsDidNotFit(block[0].size - width)
        val existing = min(block.size, table.rowCount - top)
        var extra = block.size - existing
        if (extra > 0 && !structureRows) { notes += Texts.table.announce.rowsDidNotFit(extra); extra = 0 }
        if (extra > 0 && table.rowCount + extra > maxRows) {
            val fit = max(0, maxRows - table.rowCount)
            notes += Texts.table.announce.rowsPastMaximum(extra - fit, max = TableWords.rows(maxRows))
            extra = fit
        }
        val edits = ArrayList<TableEdit>()
        if (existing > 0) {
            val values = (0 until existing).map { r ->
                (0 until width).map { k -> if (table.columns[left + k].editable) block[r][k] else table.cell(top + r, left + k) }
            }
            edits += TableEdit.SetCells(top, left, values)
        }
        if (extra > 0) {
            val rows = (existing until existing + extra).map { r ->
                table.blankRow().toMutableList().also { line -> for (k in 0 until width) if (table.columns[left + k].editable) line[left + k] = block[r][k] }
            }
            edits += TableEdit.InsertRows(table.rowCount, rows)
        }
        if (edits.isEmpty()) { refuse(notes.joinToString("; ").ifEmpty { TableWords.NOTHING_TO_PASTE }); return }
        send(if (edits.size == 1) edits[0] else TableEdit.Batch(edits))
        view.row = top
        view.column = left
        view.extentRow = top + existing + extra - 1
        view.extentColumn = left + width - 1
        val pasted = Texts.table.announce.pasted(cells = TableWords.cells(existing + extra, width))
        val text = pasted + if (notes.isEmpty()) "" else "; " + notes.joinToString("; ")
        if (notes.isEmpty()) announce(text) else refuse(text)
    }

    // ------------------------------------------------------------------ structure

    fun insertRows(at: Int, count: Int = 1) {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!rowsEditable) { refuse(TableWords.ROWS_LOCKED); return }
        if (table.columnCount == 0) { refuse(TableWords.NO_COLUMNS); return }
        if (table.rowCount + count > maxRows) { refuse(TableWords.maxRows(maxRows)); return }
        val a = at.coerceIn(0, table.rowCount)
        send(TableEdit.InsertRows(a, List(count) { table.blankRow() }))
        view.row = a
        view.extentRow = a
        view.extentColumn = view.column
        announce(Texts.table.announce.rowInserted(row = a + firstRowNumber))
    }

    fun removeRows() {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!rowsEditable) { refuse(TableWords.ROWS_LOCKED); return }
        val sel = view.selection
        val bottom = min(sel.bottom, table.rowCount - 1)
        if (bottom < sel.top) return
        val n = bottom - sel.top + 1
        send(TableEdit.RemoveRows(sel.top, n))
        view.row = sel.top
        view.extentRow = sel.top
        view.column = view.column.coerceIn(0, lastColumn)
        view.extentColumn = view.column
        announce(Texts.table.announce.rowsDeleted(n))
    }

    /** Alt+Up / Alt+Down: moves the selected rows by [delta]. */
    fun moveRows(delta: Int) {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!rowsEditable) { refuse(TableWords.ROWS_LOCKED); return }
        val sel = view.selection
        val bottom = min(sel.bottom, table.rowCount - 1)
        if (bottom < sel.top) return
        val n = bottom - sel.top + 1
        val to = sel.top + delta
        if (to < 0 || to + n > table.rowCount) return
        send(TableEdit.MoveRows(sel.top, n, to))
        view.row += delta
        view.extentRow += delta
        reveal()
        announce(Texts.table.announce.rowsMoved(n, row = to + firstRowNumber))
    }

    fun insertColumn(at: Int) {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!columnsEditable) { refuse(TableWords.COLUMNS_LOCKED); return }
        val a = at.coerceIn(0, table.columnCount)
        val col = TableColumn(table.newColumnId(), Texts.table.columnName(number = table.columnCount + 1))
        send(TableEdit.InsertColumns(a, listOf(col)))
        view.column = a
        view.extentColumn = a
        view.extentRow = view.row
        announce(Texts.table.announce.columnInserted(column = Table.columnName(a)))
    }

    fun removeColumns() {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!columnsEditable) { refuse(TableWords.COLUMNS_LOCKED); return }
        if (table.columnCount == 0) return
        val sel = view.selection
        val n = sel.right - sel.left + 1
        send(TableEdit.RemoveColumns(sel.left, n))
        view.column = sel.left
        view.extentColumn = sel.left
        view.extentRow = view.row
        announce(Texts.table.announce.columnsDeleted(n))
    }

    /** The toolbar's Delete: whole columns when columns are selected, else the selected rows. */
    fun deleteSelection() {
        if (columnsSelected && !rowsSelected && columnsEditable) removeColumns()
        else if (rowsEditable) removeRows()
        else clear()
    }

    fun startRename(column: Int) {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!columnsEditable) { refuse(TableWords.COLUMNS_LOCKED); return }
        val col = table.columns.getOrNull(column) ?: return
        view.draft = null
        view.renaming = column
        view.renameDraft = TextFieldValue(col.name, TextRange(0, col.name.length))
        announce(Texts.table.announce.renaming(name = col.name))
    }

    fun commitRename() {
        val c = view.renaming ?: return
        view.renaming = null
        val name = view.renameDraft.text.trim()
        val col = table.columns.getOrNull(c)
        if (col != null && name.isNotEmpty() && name != col.name) send(TableEdit.SetColumn(c, col.copy(name = name)))
        runCatching { gridRequester.requestFocus() }
    }

    fun cancelRename() {
        view.renaming = null
        runCatching { gridRequester.requestFocus() }
    }

    /**
     * Changes column [column]'s type; the cells keep their text and the ones that do not fit are marked. A new
     * Choice column offers the column's distinct non-empty values, in order of first appearance.
     */
    fun retype(column: Int, kind: String) {
        if (!editable) { refuse(TableWords.READ_ONLY); return }
        if (!columnsEditable) { refuse(TableWords.COLUMNS_LOCKED); return }
        val col = table.columns.getOrNull(column) ?: return
        val type = when (kind) {
            "text" -> TableColumnType.Text
            "number" -> TableColumnType.Number()
            "choice" -> TableColumnType.Choice(table.rows.map { it[column] }.filter { it.isNotEmpty() }.distinct().take(TableEditorSpec.CHOICE_FROM_VALUES_MAX))
            "checkbox" -> TableColumnType.Boolean
            else -> return
        }
        if (col.type == type) return
        send(TableEdit.SetColumn(column, col.copy(type = type)))
        val misfits = table.rows.count { it[column].isNotEmpty() && type.check(it[column]) != null }
        val changed = when (kind) {
            "text" -> Texts.table.announce.nowText(name = col.name)
            "number" -> Texts.table.announce.nowNumber(name = col.name)
            "choice" -> Texts.table.announce.nowChoice(name = col.name)
            else -> Texts.table.announce.nowCheckbox(name = col.name)
        }
        announce(changed + if (misfits > 0) "; " + Texts.table.announce.misfits(misfits) else "")
    }

    // ------------------------------------------------------------------ edits

    fun undo(): Boolean {
        if (!editable) return false
        val u = onUndo ?: return false
        view.draft = null
        if (u()) announce(Texts.table.announce.undone) else announce(Texts.table.announce.nothingToUndo)
        return true
    }

    fun redo(): Boolean {
        if (!editable) return false
        val r = onRedo ?: return false
        view.draft = null
        if (r()) announce(Texts.table.announce.redone) else announce(Texts.table.announce.nothingToRedo)
        return true
    }

    /** Sends [edit]; when the table has not changed two frames later, the application refused it: say so. */
    private fun send(edit: TableEdit) {
        if (!editable) return
        val before = table
        onEdit(edit)
        scope?.launch {
            withFrameNanos { }
            withFrameNanos { }
            if (table === before) refuse(TableWords.REFUSED)
        }
    }
}
