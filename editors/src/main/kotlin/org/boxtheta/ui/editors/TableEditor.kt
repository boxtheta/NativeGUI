package org.boxtheta.ui.editors

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed as pointerShift
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.components.ButtonSize
import org.boxtheta.ui.components.ButtonVariant
import org.boxtheta.ui.components.CheckboxMark
import org.boxtheta.ui.components.ContextMenu
import org.boxtheta.ui.components.EmptyState
import org.boxtheta.ui.components.IconButton
import org.boxtheta.ui.components.MenuItem
import org.boxtheta.ui.components.Scrollbar
import org.boxtheta.ui.components.StatusBar
import org.boxtheta.ui.components.StatusBarAlign
import org.boxtheta.ui.components.StatusBarItem
import org.boxtheta.ui.components.Toolbar
import org.boxtheta.ui.components.primitives.AnchoredOverlay
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.btOverlayEnter
import org.boxtheta.ui.components.primitives.btOverlaySurface
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtColors
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRingVisible
import org.boxtheta.ui.theme.drawInsetRing
import java.awt.Cursor
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * A table editor (controlled): the application owns [table] and receives every change as a [TableEdit] through
 * [onEdit]; it applies it (`table = table.apply(edit)`), changes it, or ignores it to refuse it (the editor then
 * announces "Edit refused"). A spreadsheet-like grid in the DataTable look: row numbers, a header with each
 * column's name and type, typed cells edited in place, a "new row" line. Cells are text; text that does not fit
 * its column is kept and marked. [view] holds the active cell, selection and editing state.
 *
 * [history]: with a [TableHistory] the application records into, undo and redo work. [columnsEditable] false
 * locks the columns (no add, delete, rename or retype), [rowsEditable] false the rows (no add, delete or move);
 * [maxRows] caps the row count. [firstRowNumber] is the gutter's first number (and the row of cell names: A0 when
 * 0); null (the default) uses the view's [TableEditorView.firstRowNumber] (1 unless set), and a number given here
 * is written to the view, so a state's [TableEditorState.firstProblem] describes cells the same way. [onImportRequest] and [onExportRequest] show the toolbar's Import CSV and Export buttons. The grid grows with
 * its rows up to [maxVisibleRows] and then scrolls, unless the modifier sets its height. Keys: `editors/README.md`.
 */
@Composable
public fun TableEditor(
    table: Table,
    onEdit: (TableEdit) -> Unit,
    modifier: Modifier = Modifier,
    history: TableHistory? = null,
    label: String = TableEditorDefaults.LABEL,
    toolbar: Boolean = true,
    statusBar: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    columnsEditable: Boolean = true,
    rowsEditable: Boolean = true,
    maxRows: Int = Int.MAX_VALUE,
    firstRowNumber: Int? = null,
    zebra: Boolean = false,
    maxVisibleRows: Int = TableEditorDefaults.MAX_VISIBLE_ROWS,
    onImportRequest: (() -> Unit)? = null,
    onExportRequest: (() -> Unit)? = null,
    view: TableEditorView = rememberTableEditorView(),
) {
    TableEditorImpl(
        table, onEdit, modifier, view, label, toolbar, statusBar, enabled, readOnly, columnsEditable, rowsEditable, maxRows,
        firstRowNumber, zebra, maxVisibleRows, onImportRequest, onExportRequest,
        onUndo = history?.let { h -> { h.undo()?.let { onEdit(it); true } ?: false } },
        onRedo = history?.let { h -> { h.redo()?.let { onEdit(it); true } ?: false } },
        canUndo = history?.canUndo ?: false,
        canRedo = history?.canRedo ?: false,
    )
}

/** The state form: the editor on a [TableEditorState] that owns the table and the history. */
@Composable
public fun TableEditor(
    state: TableEditorState,
    modifier: Modifier = Modifier,
    label: String = TableEditorDefaults.LABEL,
    toolbar: Boolean = true,
    statusBar: Boolean = true,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    columnsEditable: Boolean = true,
    rowsEditable: Boolean = true,
    maxRows: Int = Int.MAX_VALUE,
    firstRowNumber: Int? = null,
    zebra: Boolean = false,
    maxVisibleRows: Int = TableEditorDefaults.MAX_VISIBLE_ROWS,
    onImportRequest: (() -> Unit)? = null,
    onExportRequest: (() -> Unit)? = null,
) {
    TableEditorImpl(
        state.table, { state.apply(it) }, modifier, state.view, label, toolbar, statusBar, enabled, readOnly, columnsEditable,
        rowsEditable, maxRows, firstRowNumber, zebra, maxVisibleRows, onImportRequest, onExportRequest,
        onUndo = { state.undo() },
        onRedo = { state.redo() },
        canUndo = state.canUndo,
        canRedo = state.canRedo,
    )
}

private enum class TablePart { Toolbar, Grid, Status }

/** Text styles of the grid. */
private class TableStyles(val plain: TextStyle, val mono: TextStyle, val num: TextStyle, val header: TextStyle, val type: TextStyle, val gutter: TextStyle) {
    fun of(type: TableColumnType): TextStyle = when {
        type is TableColumnType.Number -> num
        type.monospace -> mono
        else -> plain
    }
}

@Composable
private fun TableEditorImpl(
    table: Table,
    onEdit: (TableEdit) -> Unit,
    modifier: Modifier,
    view: TableEditorView,
    label: String,
    toolbar: Boolean,
    statusBar: Boolean,
    enabled: Boolean,
    readOnly: Boolean,
    columnsEditable: Boolean,
    rowsEditable: Boolean,
    maxRows: Int,
    firstRowNumber: Int?,
    zebra: Boolean,
    maxVisibleRows: Int,
    onImportRequest: (() -> Unit)?,
    onExportRequest: (() -> Unit)?,
    onUndo: (() -> Boolean)?,
    onRedo: (() -> Boolean)?,
    canUndo: Boolean,
    canRedo: Boolean,
) {
    val ctl = remember(view) { TableController(view) }
    ctl.table = table
    ctl.onEdit = onEdit
    ctl.readOnly = readOnly
    ctl.enabled = enabled
    ctl.columnsEditable = columnsEditable
    ctl.rowsEditable = rowsEditable
    ctl.maxRows = maxRows
    // The parameter, when given, is the view's numbering (so the state's firstProblem agrees); else the view's.
    ctl.firstRowNumber = firstRowNumber ?: view.firstRowNumber
    if (firstRowNumber != null) SideEffect { view.firstRowNumber = firstRowNumber }
    ctl.onUndo = onUndo
    ctl.onRedo = onRedo
    ctl.clipboard = LocalClipboard.current
    ctl.scope = rememberCoroutineScope()
    ctl.focusManager = LocalFocusManager.current
    SideEffect { ctl.clamp() }
    LaunchedEffect(view.focusRequest) { if (view.focusRequest > 0) runCatching { ctl.gridRequester.requestFocus() } }
    LaunchedEffect(view.revealRequest, ctl.viewportH > 0) { if (view.revealRequest > 0 && ctl.viewportH > 0) ctl.reveal() }

    val density = LocalDensity.current
    val rowPx = with(density) { TableEditorSpec.RowHeight.roundToPx() }
    val headerPx = with(density) { TableEditorSpec.HeaderHeight.roundToPx() }
    Layout(
        content = {
            // A toolbar with nothing in it (read-only without Export) is left out.
            if (toolbar && (!ctl.readOnly || onExportRequest != null)) Box(Modifier.layoutId(TablePart.Toolbar)) { TableToolbar(ctl, label, canUndo, canRedo, onImportRequest, onExportRequest) }
            Box(Modifier.layoutId(TablePart.Grid)) {
                if (table.columnCount == 0) TableEmpty(ctl)
                else TableGrid(ctl, label, zebra)
            }
            if (statusBar) Box(Modifier.layoutId(TablePart.Status)) { TableStatus(ctl) }
        },
        modifier = modifier.alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA),
    ) { measurables, c ->
        val w = if (c.hasBoundedWidth) c.maxWidth else with(density) { 640.dp.roundToPx() }
        val chrome = measurables.filter { it.layoutId != TablePart.Grid }.associate { it.layoutId to it.measure(Constraints(minWidth = w, maxWidth = w)) }
        val chromeH = chrome.values.sumOf { it.height }
        val gridM = measurables.first { it.layoutId == TablePart.Grid }
        val grid = if (table.columnCount == 0) {
            gridM.measure(Constraints(minWidth = w, maxWidth = w))
        } else {
            val lines = max(1, min(ctl.lines, maxVisibleRows))
            var h = headerPx + lines * rowPx
            if (c.hasBoundedHeight) h = min(h, c.maxHeight - chromeH)
            h = max(h, c.minHeight - chromeH)
            h = max(h, headerPx + rowPx)
            gridM.measure(Constraints.fixed(w, h))
        }
        val total = chromeH + grid.height
        layout(w, if (c.hasBoundedHeight) min(total, c.maxHeight) else total) {
            var y = 0
            for (part in TablePart.entries) {
                val p = if (part == TablePart.Grid) grid else chrome[part] ?: continue
                p.place(0, y)
                y += p.height
            }
        }
    }
}

/** A table without columns: an empty state, with Add column when columns may be added. */
@Composable
private fun TableEmpty(ctl: TableController) {
    Box(Modifier.fillMaxWidth().padding(org.boxtheta.ui.theme.BtSpace.space3)) {
        EmptyState(
            Texts.table.empty.title,
            if (ctl.structureColumns) Texts.table.empty.addHint else Texts.table.empty.lockedHint,
            action = if (ctl.structureColumns) ({ Button(Texts.table.toolbar.addColumn, { ctl.insertColumn(0) }, size = ButtonSize.Sm) }) else null,
        )
    }
}

/** Column geometry in px: gutter width, each column's left (from the first column) and width. */
private class TableGeometry(val gutter: Float, val header: Float, val row: Float, val x: FloatArray, val w: FloatArray, val pad: Float, val hair: Float) {
    val contentW: Float get() = if (x.isEmpty()) 0f else x.last() + w.last()

    /** The column under body x (from the first column's left), or −1. */
    fun columnAt(bx: Float): Int {
        if (x.isEmpty() || bx < 0) return if (x.isEmpty()) -1 else 0
        for (i in x.indices) if (bx < x[i] + w[i]) return i
        return x.size - 1
    }
}

@Composable
private fun TableGrid(ctl: TableController, label: String, zebra: Boolean) {
    val c = Bt.colors
    val view = ctl.view
    val table = ctl.table
    val density = LocalDensity.current
    val type = Bt.type
    val styles = remember(type) {
        TableStyles(
            plain = type.bodySm.merge(TextStyle(lineHeight = type.data.lineHeight)),
            mono = type.code,
            num = type.data,
            header = type.label.merge(TextStyle(fontSize = TableEditorSpec.HeaderFontSize)),
            type = type.label.merge(TextStyle(fontSize = TableEditorSpec.HeaderFontSize)),
            gutter = type.data,
        )
    }
    val measurer = rememberTextMeasurer(TableEditorSpec.LAYOUT_CACHE)
    val digitW = remember(styles, density) { measurer.measure("0000000000", styles.gutter).size.width / 10f }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val rowPx = with(density) { TableEditorSpec.RowHeight.roundToPx().toFloat() }
        val headerPx = with(density) { TableEditorSpec.HeaderHeight.roundToPx().toFloat() }
        val pad = with(density) { TableEditorSpec.CellPaddingH.toPx() }
        val hair = with(density) { BtStroke.strokeHairline.toPx() }
        val bar = with(density) { TableEditorSpec.ScrollbarThickness.toPx() }
        val digits = max(TableEditorSpec.GUTTER_MIN_DIGITS, (max(0, table.rowCount - 1) + ctl.firstRowNumber).toString().length)
        val gutter = ceil(digits * digitW + 2 * pad + hair)
        val needsV = ctl.lines * rowPx > heightPx - headerPx + 0.5f
        val avail = widthPx - gutter - if (needsV) bar else 0f
        val geo = remember(table.columns, view.widths.toMap(), avail, gutter, rowPx, headerPx, density) {
            val fixed = table.columns.map { col -> (view.widths[col.id] ?: col.width)?.let { with(density) { it.roundToPx().toFloat() } } }
            val autos = fixed.count { it == null }
            val minAuto = with(density) { TableEditorSpec.MinAutoWidth.toPx() }
            val share = if (autos == 0) 0f else max(minAuto, floor((avail - fixed.sumOf { (it ?: 0f).toDouble() }.toFloat()) / autos))
            val w = FloatArray(table.columnCount) { fixed[it] ?: share }
            // The last auto column takes up the pixels the rounding left over, so the columns meet the right edge.
            val lastAuto = fixed.indexOfLast { it == null }
            val left = avail - w.sum()
            if (lastAuto >= 0 && left in 0f..autos.toFloat()) w[lastAuto] += left
            val x = FloatArray(w.size)
            for (i in 1 until w.size) x[i] = x[i - 1] + w[i - 1]
            TableGeometry(gutter, headerPx, rowPx, x, w, pad, hair)
        }
        SideEffect {
            ctl.rowPx = rowPx
            ctl.viewportH = heightPx - headerPx
            ctl.viewportW = widthPx - gutter
            ctl.colX = geo.x
            ctl.colW = geo.w
        }
        TableGridBody(ctl, label, zebra, geo, styles, measurer, widthPx, heightPx)
    }
}

/** What a press started: selecting cells, rows or columns, or resizing the column whose id is [column]. */
private class TableDrag(val kind: Kind, val column: String = "", val startX: Float = 0f, val startW: Float = 0f) {
    enum class Kind { Cells, Rows, Columns, Resize }
}

@Composable
private fun TableGridBody(
    ctl: TableController,
    label: String,
    zebra: Boolean,
    geo: TableGeometry,
    styles: TableStyles,
    measurer: TextMeasurer,
    widthPx: Float,
    heightPx: Float,
) {
    val c = Bt.colors
    val view = ctl.view
    val table = ctl.table
    val density = LocalDensity.current
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val ring = btFocusRingVisible(focused)
    val focusColor = c.focus
    var coords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var resizeHover by remember { mutableStateOf(false) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

    val sel = view.selection
    val activeName = ctl.cellName(view.row, view.column)
    val activeCol = table.columns.getOrNull(view.column)
    val activeText = if (view.row < table.rowCount && activeCol != null) table.cell(view.row, view.column) else ""
    val activeProblem = if (view.row < table.rowCount && activeCol != null) table.problemAt(view.row, view.column) else null
    val summary = buildString {
        append("${TableWords.rows(table.rowCount)}, ${TableWords.columns(table.columnCount)}; ")
        if (view.row >= table.rowCount) append(Texts.table.summary.newRowLine(column = activeCol?.name ?: ""))
        else if (activeText.isEmpty()) append(Texts.table.summary.emptyCell(cell = activeName, column = activeCol?.name.toString()))
        else append("$activeName, ${activeCol?.name}: $activeText")
        if (activeProblem != null) append(", " + Texts.table.summary.invalid(problem = activeProblem))
        if (view.editing) append(", " + Texts.table.summary.editing)
        if (sel.rows > 1 || sel.columns > 1) append("; " + Texts.table.summary.selected(cells = TableWords.cells(sel.rows, sel.columns)))
    }
    val announcement = view.announcement

    // The pointer's handler lives as long as the table is shown, so it asks for the layout and the rows as they are now:
    // started anew with each layout it would lose the drag that changes it, a column's resizing at its first movement.
    val currentGeo by rememberUpdatedState(geo)

    fun cellAt(p: Offset): Pair<Int, Int> {
        val geo = currentGeo
        val r = floor((p.y - geo.header + view.scrollY) / geo.row).toInt().coerceIn(0, ctl.lastLine)
        val k = geo.columnAt(p.x - geo.gutter + view.scrollX).coerceAtLeast(0)
        return r to k
    }

    fun borderAt(p: Offset): Int {
        val geo = currentGeo
        if (p.y >= geo.header || p.x < geo.gutter) return -1
        val handle = with(density) { TableEditorSpec.ResizeHandle.toPx() }
        val bx = p.x - geo.gutter + view.scrollX
        for (i in geo.x.indices) if (abs(bx - (geo.x[i] + geo.w[i])) <= handle) return i
        return -1
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { coords = it }
            .semantics {
                contentDescription = label
                stateDescription = if (announcement.isEmpty()) summary else "$summary. $announcement"
                liveRegion = LiveRegionMode.Polite
                collectionInfo = CollectionInfo(rowCount = table.rowCount + 1, columnCount = table.columnCount)
                if (!ctl.enabled) disabled()
            }
            .focusRequester(ctl.gridRequester)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent {
                when {
                    view.renaming != null -> false
                    view.draft != null -> if (ctl.editFocused) false else ctl.onEarlyEditKey(it)
                    else -> ctl.onKey(it)
                }
            }
            .focusable(ctl.enabled, source)
            .pointerHoverIcon(if (resizeHover) PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)) else PointerIcon.Default)
            .pointerInput(ctl, rtl) {
                var drag: TableDrag? = null
                var choiceOnRelease = false
                var anchorLine = 0
                var lastPress = 0L
                var lastCell = -1 to -1
                // A button went down on a scrollbar and is still down: the bar has the pointer, wherever it goes.
                var barHeld = false
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        val ch = e.changes.firstOrNull() ?: continue
                        val geo = currentGeo
                        val table = ctl.table
                        val p = ch.position
                        val shift = e.keyboardModifiers.pointerShift
                        // Any event without the button ends them: a release outside the window may never come, and a drag
                        // left over from one would select under a held bar.
                        if (!e.buttons.isPrimaryPressed) { barHeld = false; drag = null }
                        val bar = TableEditorSpec.ScrollbarThickness.toPx()
                        val overBar = ctl.scrollsV && p.y >= geo.header && (if (rtl) p.x < bar else p.x >= size.width - bar) ||
                            ctl.scrollsH && p.y >= size.height - bar && p.x >= geo.gutter
                        when (e.type) {
                            PointerEventType.Scroll -> {
                                val unit = TableEditorSpec.ScrollPerUnit.toPx()
                                val d = ch.scrollDelta
                                if (shift && d.x == 0f) ctl.scrollBy(d.y * unit, 0f) else ctl.scrollBy(d.x * unit, d.y * unit)
                                ch.consume()
                            }
                            PointerEventType.Press -> {
                                if (barHeld || (overBar && drag == null)) {
                                    // It only scrolls: the selection, an open cell and the focus stay as they are.
                                    barHeld = e.buttons.isPrimaryPressed
                                    lastCell = -1 to -1 // a click on a cell before and after is no double click
                                    continue
                                }
                                if (!ctl.enabled) continue
                                if (ctl.isInOpenCell(p.x, p.y, geo.gutter, geo.header)) {
                                    // The cell editor's own: it places the cursor, selects text and has its menu. With
                                    // the cursor placed, ← and → move it, in a cell begun by typing too.
                                    view.draftByTyping = false
                                    continue
                                }
                                // So is the field that renames a column.
                                if (ctl.isInNameField(p.x, p.y, geo.gutter, geo.header)) continue
                                if (view.draft != null) ctl.commit()
                                if (view.renaming != null) ctl.commitRename()
                                runCatching { ctl.gridRequester.requestFocus() }
                                val inHeader = p.y < geo.header
                                val inGutter = p.x < geo.gutter
                                val t = ch.uptimeMillis
                                val (r, k) = cellAt(p)
                                val double = t - lastPress <= viewConfiguration.doubleTapTimeoutMillis && lastCell == (if (inHeader) -1 else r) to k
                                lastPress = t
                                lastCell = (if (inHeader) -1 else r) to k
                                if (e.buttons.isSecondaryPressed) {
                                    if (!inHeader && !inGutter && (r to k) !in view.selection) ctl.moveTo(r, k)
                                    else if (inHeader && !inGutter && k !in view.selection.left..view.selection.right) ctl.selectColumns(k, k)
                                    else if (inGutter && !inHeader && r !in view.selection.top..view.selection.bottom) ctl.selectRows(r, r)
                                    val origin = coords?.positionInWindow() ?: Offset.Zero
                                    view.menuAt = with(density) { DpOffset((origin.x + p.x).toDp(), (origin.y + p.y).toDp()) }
                                    ch.consume()
                                    continue
                                }
                                if (!e.buttons.isPrimaryPressed) continue
                                val border = borderAt(p)
                                drag = when {
                                    border >= 0 -> TableDrag(TableDrag.Kind.Resize, table.columns[border].id, p.x, geo.w[border])
                                    inHeader && inGutter -> { ctl.selectAll(); null }
                                    inHeader -> {
                                        if (double) { ctl.startRename(k); null } else {
                                            anchorLine = if (shift) view.column else k
                                            ctl.selectColumns(anchorLine, k)
                                            TableDrag(TableDrag.Kind.Columns)
                                        }
                                    }
                                    inGutter -> {
                                        if (r >= table.rowCount) { ctl.moveTo(r, view.column); null } else {
                                            anchorLine = if (shift && view.row < table.rowCount) view.row else r
                                            ctl.selectRows(anchorLine, r)
                                            TableDrag(TableDrag.Kind.Rows)
                                        }
                                    }
                                    else -> {
                                        if (shift) ctl.moveTo(r, k, extend = true)
                                        else {
                                            val wasActive = view.row == r && view.column == k
                                            ctl.moveTo(r, k)
                                            val choice = table.columns[k].type is TableColumnType.Choice
                                            // A choice list opens on release: opened on press, the release
                                            // would land outside it and close it again.
                                            if (choice && (double || wasActive)) choiceOnRelease = true
                                            else if (double) ctl.activate()
                                            else if (table.columns[k].type is TableColumnType.Boolean && r < table.rowCount) {
                                                // A click on the box itself toggles it.
                                                val box = with(density) { 16.dp.toPx() }
                                                val bx = p.x - geo.gutter + view.scrollX - geo.x[k] - geo.pad
                                                if (bx in 0f..box && TableColumnType.Boolean.check(table.cell(r, k)) == null) ctl.toggle()
                                            }
                                        }
                                        TableDrag(TableDrag.Kind.Cells)
                                    }
                                }
                                ch.consume()
                            }
                            PointerEventType.Move, PointerEventType.Enter -> {
                                val d = drag
                                if (d != null && e.buttons.isPrimaryPressed) {
                                    if (d.kind != TableDrag.Kind.Resize) {
                                        // Dragging past an edge scrolls.
                                        if (p.y < geo.header && d.kind != TableDrag.Kind.Columns) ctl.scrollBy(0f, -geo.row)
                                        else if (p.y > size.height) ctl.scrollBy(0f, geo.row)
                                        if (p.x < geo.gutter && d.kind != TableDrag.Kind.Rows) ctl.scrollBy(-geo.pad * 4, 0f)
                                        else if (p.x > size.width) ctl.scrollBy(geo.pad * 4, 0f)
                                    }
                                    val (r, k) = cellAt(p)
                                    when (d.kind) {
                                        TableDrag.Kind.Cells -> if (view.row < table.rowCount) ctl.moveTo(r, k, extend = true)
                                        TableDrag.Kind.Rows -> ctl.selectRows(anchorLine, r)
                                        TableDrag.Kind.Columns -> ctl.selectColumns(anchorLine, k)
                                        TableDrag.Kind.Resize -> if (table.columns.any { it.id == d.column }) {
                                            val min = TableEditorSpec.MinColumnWidth.toPx()
                                            view.widths[d.column] = max(min, d.startW + p.x - d.startX).toDp()
                                        }
                                    }
                                } else {
                                    resizeHover = !barHeld && borderAt(p) >= 0
                                }
                            }
                            PointerEventType.Release -> {
                                drag = null
                                if (choiceOnRelease) {
                                    choiceOnRelease = false
                                    ctl.openChoice()
                                }
                            }
                            PointerEventType.Exit -> resizeHover = false
                        }
                    }
                }
            }
            .drawBehind { drawTable(ctl, geo, styles, measurer, c, zebra) }
            .drawWithContent {
                drawContent()
                drawActive(ctl, geo, c)
                if (ring) drawFocusFrame(focusColor)
            },
    ) {
        val wDp = with(density) { (widthPx - geo.gutter).toDp() }
        val hDp = with(density) { (heightPx - geo.header).toDp() }
        val gutterDp = with(density) { geo.gutter.toDp() }
        val headerDp = with(density) { geo.header.toDp() }
        // The body: the cells' semantics, checkbox marks, the cell editor and the choice list.
        Box(Modifier.offset(gutterDp, headerDp).requiredSize(wDp, hDp).clipToBounds()) {
            TableCells(ctl, geo, styles)
            TableCellEditor(ctl, geo, styles)
        }
        Box(Modifier.offset(gutterDp, 0.dp).requiredSize(wDp, headerDp).clipToBounds()) {
            TableHeaders(ctl, geo, styles)
        }
        if (ctl.scrollsV) {
            val adapter = remember(ctl) { TableScrollbar(ctl, vertical = true) }
            Box(Modifier.offset(0.dp, headerDp).requiredSize(with(density) { widthPx.toDp() }, hDp)) {
                Scrollbar(adapter, Orientation.Vertical, Modifier.align(Alignment.CenterEnd))
            }
        }
        if (ctl.scrollsH) {
            val adapter = remember(ctl) { TableScrollbar(ctl, vertical = false) }
            Box(Modifier.offset(gutterDp, headerDp).requiredSize(wDp, hDp)) {
                Scrollbar(adapter, Orientation.Horizontal, Modifier.align(Alignment.BottomStart))
            }
        }
        TableMenu(ctl)
    }
}

private class TableScrollbar(private val ctl: TableController, private val vertical: Boolean) : androidx.compose.foundation.v2.ScrollbarAdapter {
    override val scrollOffset: Double get() = (if (vertical) ctl.view.scrollY else ctl.view.scrollX).toDouble()
    override val contentSize: Double get() = (if (vertical) ctl.contentH else ctl.contentW).toDouble()
    override val viewportSize: Double get() = (if (vertical) ctl.viewportH else ctl.viewportW).toDouble()
    override suspend fun scrollTo(scrollOffset: Double) {
        if (vertical) ctl.view.scrollY = scrollOffset.toFloat().coerceIn(0f, ctl.maxScrollY)
        else ctl.view.scrollX = scrollOffset.toFloat().coerceIn(0f, ctl.maxScrollX)
    }
}

/** The visible rows and columns of the body. */
private fun visibleRows(ctl: TableController, geo: TableGeometry): IntRange {
    val first = floor(ctl.view.scrollY / geo.row).toInt().coerceAtLeast(0)
    val last = min(ctl.lines - 1, floor((ctl.view.scrollY + ctl.viewportH) / geo.row).toInt())
    return first..last
}

private fun visibleColumns(ctl: TableController, geo: TableGeometry): IntRange {
    if (geo.x.isEmpty()) return IntRange.EMPTY
    val l = ctl.view.scrollX
    val r = l + ctl.viewportW
    var first = 0
    while (first < geo.x.size - 1 && geo.x[first] + geo.w[first] <= l) first++
    var last = first
    while (last < geo.x.size - 1 && geo.x[last + 1] < r) last++
    return first..last
}

/** A cell's text as one line: line breaks shown as ⏎. */
private fun oneLine(text: String): String =
    if (text.indexOf('\n') < 0 && text.indexOf('\r') < 0) text else text.replace("\r\n", TableEditorSpec.LINE_BREAK).replace('\n', '⏎').replace('\r', '⏎')

private fun DrawScope.drawTable(ctl: TableController, geo: TableGeometry, styles: TableStyles, measurer: TextMeasurer, c: BtColors, zebra: Boolean) {
    val view = ctl.view
    val table = ctl.table
    val sel = view.selection
    val multi = sel.rows > 1 || sel.columns > 1
    val rows = visibleRows(ctl, geo)
    val cols = visibleColumns(ctl, geo)
    val sx = view.scrollX
    val sy = view.scrollY
    val hair = geo.hair
    val w = size.width
    val h = size.height
    val bodyTop = geo.header
    val left = geo.gutter
    drawRect(c.surface)

    // Body.
    clipRect(left, bodyTop, w, h) {
        for (r in rows) {
            val top = (bodyTop + r * geo.row - sy).roundToInt().toFloat()
            val bottom = top + geo.row
            // Zebra (library tokens from tokens-supplement.json): row 0, 2, … on table-zebra-a, 1, 3, … on table-zebra-b.
            if (zebra) drawRect(if (r % 2 == 0) c.tableZebraA else c.tableZebraB, Offset(left, top), Size(w - left, geo.row))
            val isNew = r >= table.rowCount
            for (k in cols) {
                val x = (left + geo.x[k] - sx).roundToInt().toFloat()
                val cw = geo.w[k].roundToInt().toFloat()
                val col = table.columns[k]
                if (multi && !isNew && r in sel.top..sel.bottom && k in sel.left..sel.right) drawRect(c.signalSoft, Offset(x, top), Size(cw, geo.row))
                val editingHere = view.draft != null && view.row == r && view.column == k
                if (!editingHere) {
                    val text = if (isNew) null else table.cell(r, k)
                    val problem = if (isNew) null else col.check(text!!)
                    val showMark = col.type is TableColumnType.Boolean && problem == null && !isNew
                    val shown: String?
                    val color: Color
                    when {
                        isNew -> { shown = if (k == 0) Texts.table.cell.newRow else null; color = c.inkFaint }
                        showMark -> { shown = null; color = c.ink }
                        text!!.isEmpty() -> { shown = col.type.placeholder; color = c.inkFaint }
                        problem != null -> { shown = oneLine(text); color = c.fault }
                        else -> { shown = oneLine(text); color = c.ink }
                    }
                    if (!shown.isNullOrEmpty()) {
                        val style = if (isNew) styles.plain else styles.of(col.type)
                        val max = max(0, (cw - 2 * geo.pad).toInt())
                        val layout = measurer.measure(shown, style.copy(color = color), TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = max))
                        val tx = if (col.type.align == TableAlign.End && !isNew) x + cw - geo.pad - layout.size.width else x + geo.pad
                        drawText(layout, topLeft = Offset(tx, top + ((geo.row - hair - layout.size.height) / 2).roundToInt()))
                    }
                    if (problem != null) outline(x, top, x + cw - hair, bottom - hair, ceil(TableEditorSpec.InvalidStroke.toPx()), c.fault)
                }
                drawRect(c.line, Offset(x + cw - hair, top), Size(hair, geo.row))
            }
            drawRect(c.line, Offset(left, bottom - hair), Size(w - left, hair))
        }
        if (ctl.lines == 0) {
            val layout = measurer.measure(Texts.table.empty.noRows, styles.plain.copy(color = c.inkFaint))
            drawText(layout, topLeft = Offset(left + geo.pad, bodyTop + ((geo.row - layout.size.height) / 2).roundToInt()))
        }
    }

    // Header: names and types, the selected columns marked.
    drawRect(c.surfaceRaised, Offset(0f, 0f), Size(w, geo.header))
    clipRect(left, 0f, w, geo.header) {
        val columnsSelected = ctl.columnsSelected
        for (k in cols) {
            val x = (left + geo.x[k] - sx).roundToInt().toFloat()
            val cw = geo.w[k].roundToInt().toFloat()
            val col = table.columns[k]
            if (columnsSelected && k in sel.left..sel.right) drawRect(c.signalSoft, Offset(x, 0f), Size(cw, geo.header))
            if (view.renaming != k) {
                // The name, then the type in `ink-faint`; when both do not fit, the name alone (ellipsised).
                val name = col.name.uppercase()
                val avail = max(0, (cw - 2 * geo.pad).toInt())
                val nameStyle = styles.header.copy(color = c.inkMuted)
                val full = measurer.measure(name, nameStyle, maxLines = 1, softWrap = false)
                val typeLayout = measurer.measure(col.type.typeName, styles.type.copy(color = c.inkFaint), maxLines = 1, softWrap = false)
                val gap = geo.pad.roundToInt()
                val ty = ((geo.header - hair - full.size.height) / 2).roundToInt().toFloat()
                val end = col.type.align == TableAlign.End
                val both = full.size.width + gap + typeLayout.size.width
                if (both <= avail) {
                    val x0 = if (end) x + cw - geo.pad - both else x + geo.pad
                    drawText(full, topLeft = Offset(x0, ty))
                    drawText(typeLayout, topLeft = Offset(x0 + full.size.width + gap, ty))
                } else {
                    val only = measurer.measure(name, nameStyle, TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = avail))
                    drawText(only, topLeft = Offset(if (end) x + cw - geo.pad - only.size.width else x + geo.pad, ty))
                }
            }
            drawRect(c.line, Offset(x + cw - hair, 0f), Size(hair, geo.header))
        }
    }
    drawRect(c.ink, Offset(0f, geo.header - hair), Size(w, hair))

    // Gutter: row numbers, the selected rows marked, "+" on the new-row line.
    clipRect(0f, bodyTop, left, h) {
        drawRect(c.surfaceRaised, Offset(0f, bodyTop), Size(left, h - bodyTop))
        val rowsSelected = ctl.rowsSelected
        for (r in rows) {
            val top = (bodyTop + r * geo.row - sy).roundToInt().toFloat()
            val inSel = r in sel.top..sel.bottom && r < table.rowCount
            if (inSel && (rowsSelected || multi)) drawRect(c.signalSoft, Offset(0f, top), Size(left - hair, geo.row))
            val label = if (r >= table.rowCount) BtGlyphs.PLUS else (r + ctl.firstRowNumber).toString()
            val layout = measurer.measure(label, styles.gutter.copy(color = if (inSel || r == view.row) c.ink else c.inkFaint), maxLines = 1, softWrap = false)
            drawText(layout, topLeft = Offset(left - hair - geo.pad - layout.size.width, top + ((geo.row - hair - layout.size.height) / 2).roundToInt()))
            drawRect(c.line, Offset(0f, top + geo.row - hair), Size(left, hair))
        }
    }
    drawRect(c.line, Offset(left - hair, 0f), Size(hair, h))
}

/** The active cell's `signal` outline (over the cell editor). */
private fun DrawScope.drawActive(ctl: TableController, geo: TableGeometry, c: BtColors) {
    val view = ctl.view
    if (ctl.table.columnCount == 0 || ctl.lines == 0) return
    val k = view.column.coerceIn(0, geo.x.size - 1)
    val x = (geo.gutter + geo.x[k] - view.scrollX).roundToInt().toFloat()
    val top = (geo.header + view.row * geo.row - view.scrollY).roundToInt().toFloat()
    val cw = geo.w[k].roundToInt().toFloat()
    clipRect(geo.gutter, geo.header, size.width, size.height) {
        outline(x, top, x + cw, top + geo.row, TableEditorSpec.ActiveStroke.toPx(), c.signal)
    }
}

private fun DrawScope.drawFocusFrame(color: Color) {
    val w = BtStroke.strokeBracket.toPx()
    outline(0f, 0f, size.width, size.height, w, color)
}

/** A rectangle outline inside l..r × t..b, as four bars [w] thick. */
private fun DrawScope.outline(l: Float, t: Float, r: Float, b: Float, w: Float, color: Color) {
    drawRect(color, Offset(l, t), Size(r - l, w))
    drawRect(color, Offset(l, b - w), Size(r - l, w))
    drawRect(color, Offset(l, t), Size(w, b - t))
    drawRect(color, Offset(r - w, t), Size(w, b - t))
}

/** One node per visible cell for assistive technology, and the checkbox marks. */
@Composable
private fun TableCells(ctl: TableController, geo: TableGeometry, styles: TableStyles) {
    val view = ctl.view
    val table = ctl.table
    val rows = visibleRows(ctl, geo)
    val cols = visibleColumns(ctl, geo)
    val sel = view.selection
    val cells = ArrayList<Pair<Int, Int>>()
    for (r in rows) for (k in cols) cells += r to k
    Layout(
        content = {
            for ((r, k) in cells) {
                val col = table.columns[k]
                val isNew = r >= table.rowCount
                val text = if (isNew) "" else table.cell(r, k)
                val problem = if (isNew) null else col.check(text)
                val bool = col.type is TableColumnType.Boolean && problem == null && !isNew
                // Asked for here, while composing, so that a change of language reaches the node.
                val name = if (isNew) Texts.table.cell.newRowNamed(column = col.name) else "${ctl.cellName(r, k)}, ${col.name}"
                val said = when {
                    bool -> name
                    text.isEmpty() -> Texts.table.cell.empty(name = name)
                    else -> "$name: $text"
                }
                Box(
                    Modifier.clearAndSetSemantics {
                        contentDescription = said
                        collectionItemInfo = CollectionItemInfo(rowIndex = r + 1, rowSpan = 1, columnIndex = k, columnSpan = 1)
                        selected = !isNew && r in sel.top..sel.bottom && k in sel.left..sel.right
                        if (bool) toggleableState = ToggleableState(TableColumnType.Boolean.isChecked(text))
                        if (problem != null) error(problem)
                    },
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (bool && !(view.draft != null && view.row == r && view.column == k)) {
                        CheckboxMark(TableColumnType.Boolean.isChecked(text), Modifier.padding(start = TableEditorSpec.CellPaddingH))
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, cs ->
        val h = geo.row.roundToInt()
        val ps = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(geo.w[cells[i].second].roundToInt(), h - geo.hair.roundToInt())) }
        layout(cs.maxWidth, cs.maxHeight) {
            ps.forEachIndexed { i, p ->
                val (r, k) = cells[i]
                p.place((geo.x[k] - view.scrollX).roundToInt(), (r * geo.row - view.scrollY).roundToInt())
            }
        }
    }
}

/** The text field over the cell being edited, and the choice list under the active cell. */
@Composable
private fun TableCellEditor(ctl: TableController, geo: TableGeometry, styles: TableStyles) {
    val c = Bt.colors
    val view = ctl.view
    val table = ctl.table
    val k = view.column
    if (k !in geo.x.indices) return
    val density = LocalDensity.current
    val x = (geo.x[k] - view.scrollX).roundToInt()
    val y = (view.row * geo.row - view.scrollY).roundToInt()
    val cw = with(density) { geo.w[k].roundToInt().toDp() }
    val ch = with(density) { geo.row.roundToInt().toDp() }
    val col = table.columns[k]
    val draft = view.draft
    if (draft != null) {
        LaunchedEffect(Unit) { runCatching { ctl.editRequester.requestFocus() } }
        val style = styles.of(col.type).copy(color = c.ink, textAlign = if (col.type.align == TableAlign.End) androidx.compose.ui.text.style.TextAlign.End else androidx.compose.ui.text.style.TextAlign.Start)
        Box(
            Modifier.offset { IntOffset(x, y) }.requiredSize(cw, ch).background(c.surface),
        ) {
            BasicTextField(
                draft,
                onValueChange = { view.draft = it },
                modifier = Modifier
                    .fillMaxSize()
                    .focusRequester(ctl.editRequester)
                    .onFocusChanged {
                        val was = ctl.editFocused
                        ctl.editFocused = it.isFocused
                        // Focus leaving the cell editor for anything else (a dialog's button) commits the edit.
                        if (was && !it.isFocused && view.draft != null) ctl.commit()
                    }
                    .onPreviewKeyEvent { ctl.onEditKey(it) }
                    .semantics { contentDescription = "${ctl.cellName(view.row, k)}, ${col.name}" },
                textStyle = style,
                singleLine = true,
                cursorBrush = SolidColor(c.signal),
                // The field is as large as the cell, so that a press on the cell's padding goes to the text too. The text
                // is as wide as the room between the paddings: a number stands at its right.
                decorationBox = { text ->
                    Box(Modifier.fillMaxSize().padding(horizontal = TableEditorSpec.CellPaddingH), contentAlignment = Alignment.CenterStart) {
                        Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { text() }
                    }
                },
            )
        }
    }
    if (col.type is TableColumnType.Choice) {
        val type = col.type
        val current = if (view.row < table.rowCount) table.cell(view.row, k) else ""
        val listLabel = Texts.table.choiceListLabel(column = col.name)
        Box(Modifier.offset { IntOffset(x, y) }.requiredSize(cw, ch)) {
            AnchoredOverlay(
                open = view.choiceOpen,
                onDismissRequest = { view.choiceOpen = false },
            ) {
                Column(
                    Modifier
                        .btOverlayEnter()
                        .btOverlaySurface()
                        .widthIn(min = max(cw.value, TableEditorSpec.ChoiceMinWidth.value).dp)
                        .width(IntrinsicSize.Max)
                        .padding(vertical = org.boxtheta.ui.theme.BtSpace.space1)
                        .semantics { contentDescription = listLabel },
                ) {
                    type.options.forEachIndexed { i, o ->
                        ListBoxRow(
                            o,
                            active = i == view.choiceIndex,
                            selected = o == current,
                            onClick = { ctl.pickChoice(o) },
                            onHover = { view.choiceIndex = i },
                        )
                    }
                }
            }
        }
    }
}

/** The header cells' semantics, and the name field while a column is renamed. */
@Composable
private fun TableHeaders(ctl: TableController, geo: TableGeometry, styles: TableStyles) {
    val c = Bt.colors
    val view = ctl.view
    val table = ctl.table
    val cols = visibleColumns(ctl, geo)
    val density = LocalDensity.current
    Layout(
        content = {
            for (k in cols) {
                val col = table.columns[k]
                val required = if (col.required) ", " + Texts.table.header.required else ""
                val locked = if (!col.editable) ", " + Texts.table.header.readOnly else ""
                val said = "${col.name}, ${col.type.typeName}$required$locked"
                Box(
                    Modifier.clearAndSetSemantics {
                        heading()
                        contentDescription = said
                        collectionItemInfo = CollectionItemInfo(rowIndex = 0, rowSpan = 1, columnIndex = k, columnSpan = 1)
                    },
                )
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, cs ->
        val ps = measurables.mapIndexed { i, m -> m.measure(Constraints.fixed(geo.w[cols.first + i].roundToInt(), geo.header.roundToInt())) }
        layout(cs.maxWidth, cs.maxHeight) { ps.forEachIndexed { i, p -> p.place((geo.x[cols.first + i] - view.scrollX).roundToInt(), 0) } }
    }
    val k = view.renaming ?: return
    if (k !in geo.x.indices) return
    val requester = remember { androidx.compose.ui.focus.FocusRequester() }
    val nameFieldLabel = Texts.table.header.nameFieldLabel
    LaunchedEffect(k) { runCatching { requester.requestFocus() } }
    Box(
        Modifier
            .offset { IntOffset((geo.x[k] - view.scrollX).roundToInt(), 0) }
            .requiredSize(with(density) { geo.w[k].roundToInt().toDp() }, with(density) { (geo.header - geo.hair).roundToInt().toDp() })
            .background(c.surface)
            .drawWithContent {
                drawContent()
                outline(0f, 0f, size.width, size.height, TableEditorSpec.ActiveStroke.toPx(), c.signal)
            },
    ) {
        BasicTextField(
            view.renameDraft,
            onValueChange = { view.renameDraft = it },
            modifier = Modifier
                .fillMaxSize()
                .focusRequester(requester)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.Enter, Key.NumPadEnter, Key.Tab -> { ctl.commitRename(); true }
                        Key.Escape -> { ctl.cancelRename(); true }
                        else -> false
                    }
                }
                .semantics { contentDescription = nameFieldLabel },
            textStyle = styles.plain.copy(color = c.ink),
            singleLine = true,
            cursorBrush = SolidColor(c.signal),
            // As large as the header's cell, as the cell editor is as large as its cell.
            decorationBox = { text ->
                Box(Modifier.fillMaxSize().padding(horizontal = TableEditorSpec.CellPaddingH), contentAlignment = Alignment.CenterStart) {
                    Box(Modifier.fillMaxWidth(), propagateMinConstraints = true) { text() }
                }
            },
        )
    }
}

/** The context menu: rows, columns, move, rename, type; entries the locks forbid are left out. */
@Composable
private fun TableMenu(ctl: TableController) {
    val view = ctl.view
    val at = view.menuAt ?: return
    val items = buildList {
        val rows = ctl.structureRows
        val cols = ctl.structureColumns
        val onData = view.row < ctl.table.rowCount
        if (rows) {
            add(MenuItem.Action("insert-above", Texts.table.menu.insertRowAbove, enabled = onData && ctl.canAddRows))
            add(MenuItem.Action("insert-below", Texts.table.menu.insertRowBelow, enabled = ctl.canAddRows))
        }
        if (cols) {
            add(MenuItem.Action("insert-left", Texts.table.menu.insertColumnLeft))
            add(MenuItem.Action("insert-right", Texts.table.menu.insertColumnRight))
        }
        if (rows || cols) add(MenuItem.Separator)
        if (rows) {
            add(MenuItem.Action("move-up", Texts.table.menu.moveRowsUp, shortcut = "Alt+↑", enabled = onData && view.selection.top > 0))
            add(MenuItem.Action(
                "move-down",
                Texts.table.menu.moveRowsDown,
                shortcut = "Alt+↓",
                enabled = onData && view.selection.bottom < ctl.table.rowCount - 1,
            ))
            add(MenuItem.Separator)
        }
        if (ctl.editable) {
            add(MenuItem.Action("copy", Texts.table.menu.copy, enabled = onData))
            add(MenuItem.Action("paste", Texts.table.menu.paste))
            add(MenuItem.Action("clear", Texts.table.menu.clearCells, enabled = onData))
        } else {
            add(MenuItem.Action("copy", Texts.table.menu.copy, enabled = onData))
        }
        if (cols) {
            add(MenuItem.Separator)
            add(MenuItem.Action("rename", Texts.table.menu.renameColumn))
            val current = ctl.table.columns.getOrNull(view.column)?.type
            val types = listOf(
                Triple("text", Texts.table.menu.typeText, current is TableColumnType.Text),
                Triple("number", Texts.table.menu.typeNumber, current is TableColumnType.Number),
                Triple("choice", Texts.table.menu.typeChoice, current is TableColumnType.Choice),
                Triple("checkbox", Texts.table.menu.typeCheckbox, current is TableColumnType.Boolean),
            )
            for ((id, name, isCurrent) in types) {
                add(MenuItem.Action("type-$id", name, enabled = current !is TableColumnType.Custom && !isCurrent))
            }
        }
        if (rows || cols) add(MenuItem.Separator)
        if (rows) add(MenuItem.Action("delete-rows", Texts.table.menu.deleteRows, danger = true, enabled = onData))
        if (cols) add(MenuItem.Action("delete-columns", Texts.table.menu.deleteColumns, danger = true))
    }.dropLastWhile { it is MenuItem.Separator }
    ContextMenu(
        items,
        position = at,
        onClose = {
            view.menuAt = null
            runCatching { ctl.gridRequester.requestFocus() }
        },
        onSelect = { id ->
            val sel = view.selection
            when (id) {
                "insert-above" -> ctl.insertRows(sel.top)
                "insert-below" -> ctl.insertRows(min(sel.bottom, ctl.table.rowCount - 1) + 1)
                "insert-left" -> ctl.insertColumn(sel.left)
                "insert-right" -> ctl.insertColumn(sel.right + 1)
                "move-up" -> ctl.moveRows(-1)
                "move-down" -> ctl.moveRows(1)
                "copy" -> ctl.copy()
                "paste" -> ctl.paste()
                "clear" -> ctl.clear()
                "rename" -> ctl.startRename(view.column)
                "delete-rows" -> ctl.removeRows()
                "delete-columns" -> ctl.removeColumns()
                else -> if (id.startsWith("type-")) ctl.retype(view.column, id.removePrefix("type-"))
            }
        },
        label = Texts.table.menu.label,
    )
}

/** The toolbar: undo, redo; add row, add column, delete, move rows; Import CSV and Export when asked for. */
@Composable
private fun TableToolbar(
    ctl: TableController,
    label: String,
    canUndo: Boolean,
    canRedo: Boolean,
    onImportRequest: (() -> Unit)?,
    onExportRequest: (() -> Unit)?,
) {
    val view = ctl.view
    val onData = view.row < ctl.table.rowCount
    Toolbar(Texts.table.toolbar.toolsLabel(label = label)) {
        // Read-only hides the editing controls; disabled keeps them (dimmed with the editor, and the controller
        // refuses every edit while disabled) so the layout does not jump.
        if (!ctl.readOnly) {
            IconButton(Texts.table.toolbar.undo, { ctl.undo() }, size = ButtonSize.Sm, enabled = canUndo) { BtText("↩") }
            IconButton(Texts.table.toolbar.redo, { ctl.redo() }, size = ButtonSize.Sm, enabled = canRedo) { BtText("↪") }
            if (ctl.rowsEditable || ctl.columnsEditable) Separator()
            if (ctl.rowsEditable) Button(
                Texts.table.toolbar.addRow,
                { ctl.insertRows(if (onData) min(view.selection.bottom, ctl.table.rowCount - 1) + 1 else ctl.table.rowCount) },
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Sm,
                enabled = ctl.canAddRows,
            )
            if (ctl.columnsEditable) Button(
                Texts.table.toolbar.addColumn,
                { ctl.insertColumn(if (ctl.table.columnCount == 0) 0 else view.selection.right + 1) },
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Sm,
            )
            if (ctl.rowsEditable || ctl.columnsEditable) Button(
                Texts.table.toolbar.delete,
                { ctl.deleteSelection() },
                variant = ButtonVariant.Ghost,
                size = ButtonSize.Sm,
                enabled = ctl.table.columnCount > 0 && (onData || ctl.columnsSelected),
            )
            if (ctl.rowsEditable) {
                IconButton(
                    Texts.table.toolbar.moveRowsUp,
                    { ctl.moveRows(-1) },
                    size = ButtonSize.Sm,
                    enabled = onData && view.selection.top > 0,
                ) { BtText(BtGlyphs.ARROW_UP) }
                IconButton(
                    Texts.table.toolbar.moveRowsDown,
                    { ctl.moveRows(1) },
                    size = ButtonSize.Sm,
                    enabled = onData && view.selection.bottom < ctl.table.rowCount - 1,
                ) { BtText(BtGlyphs.ARROW_DOWN) }
            }
        }
        Spacer()
        if (onImportRequest != null && !ctl.readOnly) Button(
            Texts.table.toolbar.importCsv,
            onImportRequest,
            variant = ButtonVariant.Ghost,
            size = ButtonSize.Sm,
        )
        if (onExportRequest != null) Button(Texts.table.toolbar.export, onExportRequest, variant = ButtonVariant.Ghost, size = ButtonSize.Sm)
    }
}

/** The status bar: active cell (and editing), selection, first invalid cell, message, size. */
@Composable
private fun TableStatus(ctl: TableController) {
    val view = ctl.view
    val table = ctl.table
    val sel = view.selection
    val problem = table.firstProblem
    val items = buildList {
        val cell = if (table.columnCount == 0) "—" else if (view.row >= table.rowCount) Texts.table.status.newRow else ctl.cellName(view.row, view.column)
        add(StatusBarItem(Texts.table.status.cell, if (view.editing) Texts.table.status.editing(cell = cell) else cell, id = "cell"))
        add(StatusBarItem(Texts.table.status.selection, TableWords.cells(sel.rows, sel.columns), id = "selection"))
        if (problem != null) add(StatusBarItem(
            Texts.table.status.invalid,
            { BtText(problem.describe(ctl.firstRowNumber), color = Bt.colors.fault, maxLines = 1) },
            id = "invalid",
        ))
        view.message?.let { m -> add(StatusBarItem(null, { BtText(m, color = Bt.colors.fault, maxLines = 1) }, id = "message")) }
        add(StatusBarItem(null, "${TableWords.rows(table.rowCount)}, ${TableWords.columns(table.columnCount)}", id = "size", align = StatusBarAlign.End))
    }
    StatusBar(items, label = Texts.table.status.label)
}
