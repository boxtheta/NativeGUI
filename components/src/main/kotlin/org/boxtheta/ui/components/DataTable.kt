package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.isCtrlPressed as isPointerCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed as isPointerMetaPressed
import androidx.compose.ui.input.pointer.isShiftPressed as isPointerShiftPressed
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.coroutines.coroutineContext
import org.boxtheta.ui.components.primitives.BtCssInline
import org.boxtheta.ui.components.primitives.BtCssLineMetrics
import org.boxtheta.ui.components.primitives.BtCssStrut
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.btCssStrut
import org.boxtheta.ui.components.primitives.btCssTextAdvance
import org.boxtheta.ui.components.primitives.btCssTextMinContent
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.btSelectionMark
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.revealItem
import org.boxtheta.ui.components.primitives.startEdgeInWindow
import org.boxtheta.ui.components.primitives.startOffset
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btUppercase
import java.awt.Cursor
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.truncate

/** Sort direction (`index.d.ts` DataTableSort.dir `'asc' | 'desc'`). */
public enum class SortDirection { Asc, Desc }

/** The sorted column [key] and its direction (`index.d.ts` DataTableSort). */
public data class DataTableSort(val key: String, val dir: SortDirection = SortDirection.Asc)

/**
 * One column of a [DataTable] (`index.d.ts` DataTableColumn). [value] reads the cell (`row[key]`); [numeric]
 * right-aligns it in mono tabular figures, [mono] sets it in the code face; [render] replaces the cell's content
 * (it receives the value and the row); [sortable] gives the header a sort button, and [sortValue] is compared
 * instead of [value] when given. [text] is the cell as words for assistive technology (default: the value).
 *
 * In a right-to-left layout a [numeric] or [mono] cell still runs in the direction of its first letter, from left to
 * right when it has none (`-12.1`, `°C`, `2026-12-26 14:02`), and a [numeric] column with its header is aligned to the
 * right there too, so that the decimals line up. Any other cell is words, in the direction of the layout.
 *
 * Row height with [render]: the content sits on the cell's CSS line, the strut of the column's font on the
 * table's 20 px line (`LocalBtTextStyle` holds that style inside the cell). Content that declares a CSS baseline
 * (a [StatusPill], a [Link]) sits on the strut's baseline, as in the browser (a pill makes the line 24.5 px).
 * Any other content (a `Row`, a [Badge], text) is centred on the line, and the row grows only when that content
 * is taller than 20 px. So text in a rendered cell must keep the cell's style: [BtText] without a `style`, or
 * [DataTableCellText]. Text given its own style (`style = Bt.type.bodySm`, whose line is taller than 20 px)
 * makes every row taller; a `Row(verticalAlignment = Alignment.CenterVertically) { Badge(…); DataTableCellText(…) }`
 * keeps the plain row height (an 18 px badge fits the line).
 */
@Immutable
public class DataTableColumn<R>(
    public val key: String,
    public val label: String,
    public val value: (R) -> Any?,
    public val numeric: Boolean = false,
    public val mono: Boolean = false,
    public val sortable: Boolean = false,
    public val sortValue: ((R) -> Any?)? = null,
    public val text: (R) -> String = { value(it)?.toString() ?: "" },
    public val render: (@Composable (value: Any?, row: R) -> Unit)? = null,
)

/**
 * Text for a [DataTableColumn.render] cell (library extension): the cell's own style (its column's font on the
 * table's 20 px line, as the plain cells use) so the row keeps its height, in [color] (default: the row's ink)
 * and [fontWeight]; one line, cut with an ellipsis. Outside a table it uses the plain cell style.
 */
@Composable
public fun DataTableCellText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
) {
    val base = LocalBtTextStyle.current ?: Bt.type.bodySm.merge(TextStyle(lineHeight = DataTableSpec.LineHeight))
    val style = if (fontWeight != null) base.merge(TextStyle(fontWeight = fontWeight)) else base
    BtText(text, modifier, style = style, color = color, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

/** DataTable values bundle.css sets without a token, and its behaviour constants. */
internal object DataTableSpec {
    /** `.bt-table { font-size: 14px; line-height: 20px }`: every cell (and the 11 px th, the 12 px caption) has a 20 px line. */
    val LineHeight = 20.sp
    /** `.bt-table th { font-size: 11px }` (mono, 500, uppercase, .08em: the `label` style otherwise). */
    val HeaderFontSize = 11.sp
    /**
     * `.bt-table th, .bt-table td { padding: var(--space-2) var(--space-3) }`: `space-2` above and below a cell's
     * line, which with the 20 px line and the rule makes a row of 37 dp.
     */
    val RowPadding: Dp = BtSpace.space2
    /**
     * The same of a `dense` table (library extension): what is left of `space-6` (24 dp, the height of a row in a
     * tool panel's lists) after the line and the rule, 1.5 dp. The type keeps its size, so the padding gives way.
     */
    val DenseRowPadding: Dp = (BtSpace.space6 - BtStroke.strokeHairline - LineHeight.value.dp) / 2
    /** Tables with more rows than this are virtualised by default (a LazyColumn; the table then needs a bounded height). */
    const val VIRTUALIZE_ABOVE = 200
    /** A virtualised table sizes its columns from the header and this many first rows (the browser measures every row). */
    const val WIDTH_SAMPLE_ROWS = 100
    /** PageUp/PageDown step of a table that is not virtualised (it has no viewport of its own). */
    const val STATIC_PAGE_ROWS = 10
    /** Frames [DataTableScroller.scrollToRow] waits at most for its table to be shown (and laid out). */
    const val SCROLLER_WAIT_FRAMES = 3

    /** `aria-sort` in words. */
    val SORTED_ASC: String get() = Texts.table.sortedAscending
    val SORTED_DESC: String get() = Texts.table.sortedDescending
    val NOT_SORTED: String get() = Texts.table.notSorted

    /**
     * A row tone's leading marker (library extension): a `stroke-bracket` bar in the tone's ink, drawn one
     * `stroke-bracket` in from the row's start, so the first `stroke-bracket` stays the selection edge's and a
     * selected toned row shows both (the edge, then the marker).
     */
    val ToneMarkerInset: Dp = BtStroke.strokeBracket
    val ToneMarkerWidth: Dp = BtStroke.strokeBracket

    /** A styled row's state in words (its `stateDescription`) when [DataTableRowStyle.stateDescription] is null. */
    val TONE_SIGNAL: String get() = Texts.table.toneSignal
    val TONE_OK: String get() = Texts.table.toneOk
    val TONE_WARN: String get() = Texts.table.toneWarning
    val TONE_FAULT: String get() = Texts.table.toneFault
    val INK_MUTED: String get() = Texts.table.inkMuted
    val INK_FAINT: String get() = Texts.table.inkFaint
    val STRUCK_THROUGH: String get() = Texts.table.struckThrough

    /**
     * Resizable columns (library extension): the narrowest a column gets from a drag, a key or a width the
     * application sets (TableEditor's `MinColumnWidth`; `space-3` padding either side leaves 16 dp of content).
     * There is no maximum.
     */
    val MinColumnWidth: Dp = 40.dp
    /** How far either side of a header boundary the resize grab area reaches (SplitPane's `GrabOutset`, TableEditor's handle). */
    val ResizeGrab: Dp = 4.dp
    /** Alt+←/→ on a header cell: SplitPane's 16 dp step, and 64 dp with Shift. */
    val ResizeStep: Dp = 16.dp
    val ResizeShiftStep: Dp = 64.dp
    /** A resizable header's width in words (its `stateDescription`, after the sort state of a sortable column). */
    fun width(width: Any): String = Texts.table.columnWidth(width = width)
    fun sortAndWidth(sort: String, width: Any): String = Texts.table.sortAndWidth(sort = sort, width = width)
    /** A resizable header's actions for assistive technology. */
    val WIDEN: String get() = Texts.table.widenColumn
    val NARROW: String get() = Texts.table.narrowColumn
    val FIT: String get() = Texts.table.fitColumn

    /** A multi-selection table's state in words (its `stateDescription`; Compose has no multi-selectable property). */
    fun multiSelection(selected: Int): String = Texts.table.multipleSelection(selected, count = selected)
}

/**
 * How many rows a selectable [DataTable] holds (library extension): [Single] is the table's own model
 * (`selectedId`); [Multiple] keeps a set of rows (`selectedIds`) as a desktop file list does.
 */
public enum class DataTableSelectionMode { Single, Multiple }

/** The ink of a styled row's text cells (library extension): `ink`, `ink-muted` or `ink-faint`. */
public enum class DataTableRowInk { Default, Muted, Faint }

/**
 * The tone of a styled row (library extension), in the colours of the library's one status table
 * ([Status.colors]): [Signal] as Info, [Ok] as Nominal, [Warn] as Caution, [Fault] as Fault.
 */
public enum class DataTableRowTone { None, Signal, Ok, Warn, Fault }

/**
 * How one [DataTable] row is drawn (library extension; `DataTable(rowStyle = …)`): its text cells in the [ink]
 * role and, with [strikethrough], struck through; a [tone] tints the row's ground with the tone's soft colour
 * (`nominal-soft`, `caution-soft`, `fault-soft`; none for [DataTableRowTone.Signal], whose soft colour is the
 * selection's ground) and draws a `stroke-bracket` marker in the tone's colour at the row's start, just inside
 * the selection edge. Selection, hover and the focus ring draw as on any row: the selection and hover grounds
 * cover the tint, the marker stays. [stateDescription] is what assistive technology reads for the style; null
 * builds it from the parts ("Fault, Muted, Struck through").
 */
@Immutable
public data class DataTableRowStyle(
    val ink: DataTableRowInk = DataTableRowInk.Default,
    val strikethrough: Boolean = false,
    val tone: DataTableRowTone = DataTableRowTone.None,
    val stateDescription: String? = null,
)

/**
 * The [DataTableRowStyle] of the row a cell belongs to, for a [DataTableColumn.render] cell that draws its own
 * content (null on an unstyled row). Text the cell sets with `BtText` already follows the row's ink and
 * strikethrough through `LocalBtContentColor` and `LocalBtTextStyle`.
 */
public val LocalDataTableRowStyle: ProvidableCompositionLocal<DataTableRowStyle?> = compositionLocalOf { null }

private fun DataTableRowStyle.words(): String = stateDescription ?: buildList {
    when (tone) {
        DataTableRowTone.None -> {}
        DataTableRowTone.Signal -> add(DataTableSpec.TONE_SIGNAL)
        DataTableRowTone.Ok -> add(DataTableSpec.TONE_OK)
        DataTableRowTone.Warn -> add(DataTableSpec.TONE_WARN)
        DataTableRowTone.Fault -> add(DataTableSpec.TONE_FAULT)
    }
    when (ink) {
        DataTableRowInk.Default -> {}
        DataTableRowInk.Muted -> add(DataTableSpec.INK_MUTED)
        DataTableRowInk.Faint -> add(DataTableSpec.INK_FAINT)
    }
    if (strikethrough) add(DataTableSpec.STRUCK_THROUGH)
}.joinToString(", ")

@Composable
@ReadOnlyComposable
private fun DataTableRowTone.colors(): StatusColors? = when (this) {
    DataTableRowTone.None -> null
    DataTableRowTone.Signal -> Status.Info.colors()
    DataTableRowTone.Ok -> Status.Nominal.colors()
    DataTableRowTone.Warn -> Status.Caution.colors()
    DataTableRowTone.Fault -> Status.Fault.colors()
}

/** Orders [rows] by [sort] as bundle.js does: numbers as numbers, everything else as text, ties in their original order. */
internal fun <R> sortDataTableRows(rows: List<R>, columns: List<DataTableColumn<R>>, sort: DataTableSort?): List<R> {
    if (sort == null) return rows
    val by = columns.firstOrNull { it.key == sort.key } ?: return rows
    val get = by.sortValue ?: by.value
    val dir = if (sort.dir == SortDirection.Desc) -1 else 1
    return rows.map { it to get(it) }.sortedWith { a, b -> compareCells(a.second, b.second) * dir }.map { it.first }
}

private fun compareCells(x: Any?, y: Any?): Int =
    if (x is Number && y is Number) x.toDouble().compareTo(y.toDouble())
    else (x?.toString() ?: "").compareTo(y?.toString() ?: "")

/** The sort a click on [column]'s header sets, given the [current] one (bundle.js: unsorted or descending → ascending, ascending → descending). */
internal fun nextDataTableSort(column: String, current: DataTableSort?): DataTableSort {
    val asc = current?.key == column && current.dir == SortDirection.Asc
    return DataTableSort(column, if (asc) SortDirection.Desc else SortDirection.Asc)
}

/**
 * Column widths of a `width: 100%` table in CSS automatic layout: from each column's minimum and maximum content
 * width (padding included) and the [available] width. When the maximum widths fit, the spare width is shared in
 * proportion to them; when only the minimums fit, each column grows from its minimum in proportion to (max − min);
 * otherwise every column is at its minimum and the table is wider than [available].
 */
internal fun dataTableColumnWidths(min: FloatArray, max: FloatArray, available: Float): FloatArray {
    val n = max.size
    val sumMax = max.sum()
    val sumMin = min.sum()
    return when {
        n == 0 -> FloatArray(0)
        sumMax <= available && sumMax > 0f -> FloatArray(n) { max[it] + (available - sumMax) * max[it] / sumMax }
        sumMax <= available -> FloatArray(n) { available / n }
        sumMin <= available -> {
            val span = sumMax - sumMin
            FloatArray(n) { min[it] + if (span > 0f) (available - sumMin) * (max[it] - min[it]) / span else 0f }
        }
        else -> min.copyOf()
    }
}

/**
 * Column widths when some columns have a width set (resizable columns): [fixed] holds a column's whole-pixel width,
 * or −1 for a column sized automatically. The automatic columns share what the set ones leave of [available] by
 * [dataTableColumnWidths] (spare width in proportion to their content, down to their minimum content, below which
 * the table is wider than [available] and scrolls). When every column has a width and together they are narrower
 * than [available], the last column takes the slack (it is drawn wider than its set width, which is kept).
 */
internal fun dataTableColumnWidths(min: FloatArray, max: FloatArray, available: Float, fixed: IntArray): FloatArray {
    val n = max.size
    val auto = (0 until n).filter { fixed[it] < 0 }
    val fixedSum = (0 until n).sumOf { if (fixed[it] >= 0) fixed[it] else 0 }.toFloat()
    val out = FloatArray(n) { if (fixed[it] >= 0) fixed[it].toFloat() else 0f }
    if (auto.isEmpty()) {
        if (n > 0 && fixedSum < available) out[n - 1] += available - fixedSum
        return out
    }
    val rest = dataTableColumnWidths(
        FloatArray(auto.size) { min[auto[it]] },
        FloatArray(auto.size) { max[auto[it]] },
        max(0f, available - fixedSum),
    )
    auto.forEachIndexed { k, c -> out[c] = rest[k] }
    return out
}

/**
 * Rounds the fractional sizes [w] to whole pixels so that every edge is the rounded cumulative edge (no gap, no
 * overlap, no drift): column widths, and row heights when rows are a fraction of a pixel tall (41.5 px at 1x).
 */
internal fun roundCumulative(w: FloatArray): IntArray {
    var acc = 0f
    var prev = 0
    return IntArray(w.size) { i ->
        acc += w[i]
        val edge = acc.roundToInt()
        (edge - prev).also { prev = edge }
    }
}

/** Keeps the last width array, so an unchanged layout passes the same instance down (and the table skips recomposing). */
private class IntArrayCache {
    var last: IntArray = IntArray(0)
    fun of(w: IntArray): IntArray = if (w.contentEquals(last)) last else w.also { last = it }
}

private class FloatArrayCache {
    var last: FloatArray = FloatArray(0)
    fun of(w: FloatArray): FloatArray = if (w.contentEquals(last)) last else w.copyOf().also { last = it }
}

/**
 * A [DataTable]'s multi-selection (library extension) as the table body sees it: the selected [ids], the [anchor]
 * a Shift range starts from, the displayed index of an id ([indexOf], −1 when not displayed) and the setters.
 * [interactive] is false for a table that only shows a selection (no `onSelect`, `onSelectBy` or `onSelectionChange`).
 */
private class MultiSelect(
    val ids: Set<Any>,
    val anchor: Any?,
    val interactive: Boolean,
    val indexOf: (Any) -> Int,
    /** Makes a row the lead; the last says whether that selects it, or it is in the selection already (its menu). */
    val setLead: (Any, SelectionCause, Boolean) -> Unit,
    val setAnchor: (Any?) -> Unit,
    val setIds: (Set<Any>) -> Unit,
) {
    /** The lead row's displayed index, −1 when there is none. */
    var leadIndex: Int = -1
}

private enum class TableSlot { Measure, Table }

@Immutable
private class TableStyles(
    val plain: TextStyle,
    val mono: TextStyle,
    val num: TextStyle,
    val header: TextStyle,
    val caption: TextStyle,
    /** The struts of the three cell styles: a `td`'s line box starts from its own font and the table's 20 px line. */
    val plainStrut: BtCssStrut,
    val monoStrut: BtCssStrut,
    val numStrut: BtCssStrut,
    /** Above and below every cell's line: [DataTableSpec.RowPadding], dense [DataTableSpec.DenseRowPadding]. */
    val rowPadding: Dp,
)

/**
 * Scrolls a [DataTable] to a row by its id, whether its body is virtualised or not (library extension; the
 * [LazyListState] a DataTable takes scrolls a virtualised body only, and by displayed index, which sorting
 * changes). Create it with [rememberDataTableScroller], pass it as `DataTable(scroller = …)`, and call
 * [scrollToRow] from a coroutine (`LaunchedEffect`, `rememberCoroutineScope`).
 */
@Stable
public class DataTableScroller {
    internal var target: (suspend (id: Any) -> Boolean)? = null

    /**
     * Scrolls the least distance that shows the row whose `rowId` is [id]: the table's own body when it scrolls
     * (a bounded height, virtualised or not), else the scrolling containers around it, as the keyboard's
     * selection does. Returns false when no displayed row has that id or the table is not shown. Selection and
     * focus do not change.
     */
    public suspend fun scrollToRow(id: Any): Boolean {
        // Called from a composition's coroutine (it has a frame clock): wait for the table to be laid out, so a
        // call from a LaunchedEffect next to a new table works; elsewhere, only a table already shown scrolls.
        val clock = coroutineContext[MonotonicFrameClock]
        if (clock != null) {
            var frames = 0
            do clock.withFrameNanos { } while (target == null && ++frames < DataTableSpec.SCROLLER_WAIT_FRAMES)
        }
        return target?.invoke(id) ?: false
    }
}

/** A [DataTableScroller] for one [DataTable]. */
@Composable
public fun rememberDataTableScroller(): DataTableScroller = remember { DataTableScroller() }

/**
 * A dense, square table (`.bt-table`): `ink` header rule, `line` row rules, columns sized as the browser sizes an
 * automatic `width: 100%` table, a horizontal scroller when the columns do not fit, and [caption] below in
 * `ink-faint`. [selectedId] (compared with [rowId]) carries the selection mark.
 *
 * With [onSelect] (or [onSelectBy]) the rows become a single-selection list: a click selects, the body is one Tab
 * stop, and ↑/↓/Home/End/PageUp/PageDown move the selection (Space selects the focused row); [onActivate] adds Enter
 * and double-click. The app keeps [selectedId]. Sortable columns get a header button (its own Tab stop, as the
 * `<button>` of bundle.js) cycling ascending/descending; [sort] is controlled (null = uncontrolled, starting at
 * [defaultSort]) and [onSortChange] reports every change. Above [DataTableSpec.VIRTUALIZE_ABOVE] rows the body is
 * virtualised ([virtualize]); a virtualised table needs a bounded height and scrolls with [state].
 *
 * Scrolling: in a bounded height (a `Modifier.height`, a weight, [fillHeight], a dialog or pane that does not
 * scroll) the body scrolls by itself at any row count, virtualised or not: the header and the caption stay, the
 * body shows the library's 8 dp overlay [Scrollbar] when the rows do not fit, the keyboard's selection is scrolled into view,
 * and PageUp/PageDown move by the rows that fit in the view. When the rows fit, it draws exactly as it did. In an
 * unbounded height (the table inside a scrolling page) the table is as tall as its rows and the keyboard's
 * selection scrolls the page, as before. To scroll to a row from the application, by id and in either path, pass
 * a [scroller] ([rememberDataTableScroller]) and call [DataTableScroller.scrollToRow].
 *
 * [zebra] (a library extension: the design system's table has no zebra rows, and the default `false` draws
 * exactly what it specifies, with transparent rows) alternates two grounds in displayed order (after sorting, also
 * when virtualised): the 1st, 3rd, … row on `table-zebra-a` (equal to `surface`) and the 2nd, 4th, … on
 * `table-zebra-b`. Both are library tokens from `tokens-supplement.json`, not in the design system yet: it names
 * `surface-sunken` for table stripes, which does not show on black in the dark theme. `table-zebra-b` equals
 * `surface-sunken` in light and is lighter than the hover ground in dark. A row tone, hover (`surface-raised`) and
 * the selected row (`signal-soft` with its `signal` edge) paint over the stripe, and the row rules stay as they are.
 *
 * [dense] (library extension) lowers the rows for a table in a tool panel under a document, where the default `false`
 * draws the design system's 37 dp: the header row and every body row are 24 dp (`space-6`, the rule included). Only
 * the space above and below the cells goes, from `space-2` to 1.5 dp: the type and its 20 px line, the cells'
 * `space-3` at the sides, the column widths, the rules, the selection edge, the tone marker and the caption are the
 * same. A row is still as tall as its tallest cell needs, so nothing is cut: a 24 px [StatusPill] makes its row 28.5
 * dp (41.5 dp without [dense]), text that wraps makes it a line taller, an 18 px [Badge] fits. For rows that are all
 * 24 dp show a state as text with a [rowStyle] tone, or as a [Badge]. PageUp/PageDown move by the lower rows that fit
 * in the view.
 *
 * What a selection was made by (library extension). [onSelect] gives the row's id; [onSelectBy] gives it with its
 * [SelectionCause], for an application that acts on a click and not on the keys that move through the rows.
 * Give either or both ([onSelect] is called first); each makes the table selectable, and with either the application
 * keeps [selectedId].
 * - A click of the primary button is [SelectionCause.Click], each time, on the row that is selected already
 *   too. A double-click is two clicks and then [onActivate]. Assistive technology's click action is a click.
 * - ↑/↓, Home/End, PageUp/PageDown and Space are [SelectionCause.Keyboard], each time they select a row, the
 *   selected one too (Space, or End on the last row); ↑ on the first row and ↓ on the last select nothing. Enter does
 *   not select: it is [onActivate].
 * - A press of the secondary button, the context-menu key and Shift+F10 are [SelectionCause.ContextMenu]
 *   when they select the row before its menu opens ([onRowContextMenu] is given), and nothing on the row that is
 *   selected already.
 * - In a multi-selection it reports the lead row, by the same rules: a click or a key is told also when the lead
 *   stays (where [onSelect] is silent), whatever Ctrl, Cmd or Shift does to the set, and the row a Ctrl+click takes
 *   out of the set is still the lead. ↑ on the first row and ↓ on the last select that row alone there, which is told.
 *   The set itself is [onSelectionChange]'s, which is called first. Ctrl+A changes only the set.
 *
 * Library extensions for application lists (each off by default, which draws and behaves as without it):
 * - [onRowContextMenu] is called on a secondary-button press on a row, after the row is selected ([onSelect]) and
 *   the table focused, and on the context-menu key or Shift+F10 on the focused row (selected first as well; the
 *   keys need a selectable table, since only that is a Tab stop). The position is in window pixels, as
 *   [TreeView]'s `onContextMenu`: the pointer, or the row's lower corner at its start for the keys. Open the library's
 *   menu there by converting it to dp:
 *   ```
 *   var menuAt by remember { mutableStateOf<DpOffset?>(null) }
 *   val density = LocalDensity.current
 *   DataTable(columns, rows, rowId = { it.id }, selectedId = sel, onSelect = { sel = it },
 *       onRowContextMenu = { _, px -> menuAt = with(density) { DpOffset(px.x.toDp(), px.y.toDp()) } })
 *   ContextMenu(items, position = menuAt, onClose = { menuAt = null }, onSelect = { act(it, sel) })
 *   ```
 * - [onEmptyContextMenu] is called (window pixels) on a secondary-button press on the table below its last row
 *   (the caption included, the header not) and anywhere below the header of an empty table, and on the menu key
 *   in an empty selectable table. Nothing is selected. With [fillHeight] the table takes the whole height it is
 *   given: the rows at the top and the caption right under the last row (under the header when there are none),
 *   placed and spaced as without [fillHeight], and the rest of the height below the caption is the table's empty
 *   area, so that area is the rest of the view. Rows that do not fit scroll in the view above the caption, which
 *   then sits at the bottom. A virtualised body behaves the same. In an unbounded height (a scrolling page)
 *   [fillHeight] has no effect.
 * - [rowStyle] gives a row a [DataTableRowStyle] (ink role, strikethrough, tone), read as the row's state
 *   description; [DataTableColumn.render] cells read it from [LocalDataTableRowStyle].
 * - [captionInset] insets the caption by the cells' horizontal padding (`space-3`) on both sides, so that it starts
 *   level with the text of the first column, as a caption under a list of values often reads better. The design
 *   system's caption has vertical padding only, which the default `false` keeps (it draws exactly as before).
 *
 * Column widths (library extension). [columnWidths] sets a column's width by its [DataTableColumn.key]
 * (controlled; null = uncontrolled, kept by the table and starting at [defaultColumnWidths]); a column without an
 * entry keeps the automatic width. A set width is whole pixels and at least [DataTableSpec.MinColumnWidth] (40 dp),
 * with no maximum, and its plain-text cells and header stay on one line, cut with an ellipsis (rendered cells get
 * that width; use [DataTableCellText] to cut their text the same way). The automatic columns share what the set
 * ones leave, as before (in proportion to their content, down to their minimum content); when every column has a
 * width and they do not fill the table, the last column takes the rest. A table wider than its container scrolls
 * horizontally, as it always has. Widths apply whether or not [resizableColumns] is on.
 *
 * [resizableColumns] lets the reader change them; [onColumnWidthsChange] reports every change with the whole map:
 * - Drag the boundary between two header cells (a resize cursor over a grab area of 4 dp either side; a hairline
 *   in `ink` on hover, `signal` while dragging) to set the width of the column before it (on its left; on its right in
 *   a right-to-left layout). The last column has no handle: it ends at the table's edge. A drag on a boundary never
 *   sorts.
 * - Double-click a boundary to fit the column before it to its content: the widest of its header and cells, as
 *   the table measures them for its automatic layout (a virtualised table: the header and the first
 *   [DataTableSpec.WIDTH_SAMPLE_ROWS] rows).
 * - Keyboard: with focus on a header cell, Alt+→ widens and Alt+← narrows its column by 16 dp, by 64 dp with
 *   Shift; in a right-to-left layout, where a column ends at its left, Alt+← widens it. Every header cell but the
 *   last's is then a Tab stop (a sortable one already is; Enter and Space still sort, and the body's keys are
 *   unchanged). The header's state description gives its width in dp ("Sorted ascending, width 120"), and it offers the
 *   actions "Widen column", "Narrow column" and "Fit column to content".
 *
 * Rows that the application sorts (library extension). With [sortsRows] false the table shows [rows] in the order they are given, and
 * never goes over all of them to sort: the headers show [sort] and report clicks to [onSortChange] as ever, and the application gives
 * the rows in that order, when it has them. This is for very many rows, which are better sorted off the UI thread, and for an order that
 * comes from elsewhere (a database). [rows] can then be a list that makes each row when it is asked for one. For the selection the table
 * still looks for [selectedId] among the rows, once for each change of either.
 *
 * [rowsFocus] (library extension) lets the application give the rows of a selectable table the keyboard focus, from a filter field above
 * the table say: `rowsFocus.requestFocus()`.
 *
 * Multi-selection (library extension). With [selectionMode] [DataTableSelectionMode.Multiple] the selection is a set
 * of row ids: [selectedIds] (controlled; null = uncontrolled, kept by the table and starting empty), every change
 * reported to [onSelectionChange]. [selectedId] and [onSelect] keep their meaning for the *lead* row: the row with
 * keyboard focus, which a click, an arrow key or a toggle moves; the table calls [onSelect] when the lead changes
 * (without [onSelect] and [onSelectBy] it keeps the lead itself). [onActivate] (Enter, double-click) and the
 * context-menu keys act on the lead. The table is selectable when [onSelect], [onSelectBy] or [onSelectionChange] is
 * given. As in a desktop file list:
 * - A click selects that row only; Ctrl+click (or Cmd+click) toggles it; Shift+click selects the range from the
 *   anchor (the last row clicked or toggled without Shift) to it, Ctrl+Shift+click adds that range. On macOS a
 *   Ctrl+click is the secondary click (Compose reports it so, as the platform does): it opens the context menu as a
 *   right click does, and Cmd+click toggles (checked in a real window, DataTableWindowTest).
 * - ↑/↓, Home/End, PageUp/PageDown move the lead and select it only; with Shift they select the range from the anchor;
 *   with Ctrl (or Cmd) they move the lead without changing the selection; Ctrl+Space (or Cmd+Space) toggles the
 *   lead, Space selects it only, Shift+Space extends to it; Ctrl+A (or Cmd+A) selects every row. Esc is left to
 *   the parent (a dialog closes, the selection stays). Ranges follow the displayed (sorted) order, also across rows
 *   a virtualised body has not composed.
 * - A secondary press on a selected row keeps the selection and makes that row the lead; on a row outside the
 *   selection it selects that row only; then [onRowContextMenu] is called (read the selection from your own state).
 * - Each selected row has the selection look and the `selected` semantics; adjacent selected rows read as one
 *   block (no row rule between them, the `signal` edge on each). The table's state description says "Multiple
 *   selection, n selected"; it is not a live region, so moving the selection announces nothing more than the row.
 */
@Composable
public fun <R> DataTable(
    columns: List<DataTableColumn<R>>,
    rows: List<R>,
    rowId: (R) -> Any,
    modifier: Modifier = Modifier,
    selectedId: Any? = null,
    caption: String? = null,
    onSelect: ((Any) -> Unit)? = null,
    onActivate: ((Any) -> Unit)? = null,
    sort: DataTableSort? = null,
    defaultSort: DataTableSort? = null,
    onSortChange: ((DataTableSort) -> Unit)? = null,
    virtualize: Boolean = rows.size > DataTableSpec.VIRTUALIZE_ABOVE,
    state: LazyListState = rememberLazyListState(),
    zebra: Boolean = false,
    onRowContextMenu: ((rowId: Any, position: Offset) -> Unit)? = null,
    onEmptyContextMenu: ((position: Offset) -> Unit)? = null,
    fillHeight: Boolean = false,
    rowStyle: ((R) -> DataTableRowStyle?)? = null,
    scroller: DataTableScroller? = null,
    resizableColumns: Boolean = false,
    columnWidths: Map<String, Dp>? = null,
    defaultColumnWidths: Map<String, Dp> = emptyMap(),
    onColumnWidthsChange: ((Map<String, Dp>) -> Unit)? = null,
    selectionMode: DataTableSelectionMode = DataTableSelectionMode.Single,
    selectedIds: Set<Any>? = null,
    onSelectionChange: ((Set<Any>) -> Unit)? = null,
    captionInset: Boolean = false,
    sortsRows: Boolean = true,
    rowsFocus: FocusRequester? = null,
    onSelectBy: ((id: Any, by: SelectionCause) -> Unit)? = null,
    dense: Boolean = false,
) {
    var innerSort by remember { mutableStateOf(defaultSort) }
    val currentSort = sort ?: innerSort
    val setSort: (DataTableSort) -> Unit = { s ->
        if (sort == null) innerSort = s
        onSortChange?.invoke(s)
    }
    val sorted = if (sortsRows) remember(rows, columns, currentSort) { sortDataTableRows(rows, columns, currentSort) } else rows
    val selectedIndex = remember(sorted, selectedId) { if (selectedId == null) -1 else sorted.indexOfFirst { rowId(it) == selectedId } }

    // Multi-selection (library extension): the set, the lead (selectedId, or kept here without onSelect) and the anchor.
    val multiple = selectionMode == DataTableSelectionMode.Multiple
    var innerIds by remember { mutableStateOf<Set<Any>>(emptySet()) }
    var innerLead by remember { mutableStateOf<Any?>(null) }
    var anchorId by remember { mutableStateOf<Any?>(null) }
    val multi: MultiSelect? = if (!multiple) null else {
        // Displayed index by id, built once per order: ranges and the lead's index without a scan per frame.
        val indexById = remember(sorted) { HashMap<Any, Int>(sorted.size * 2).also { m -> sorted.forEachIndexed { i, r -> m.putIfAbsent(rowId(r), i) } } }
        val ids = selectedIds ?: innerIds
        val ownsLead = onSelect == null && onSelectBy == null
        val lead = if (ownsLead) innerLead ?: selectedId else selectedId
        MultiSelect(
            ids = ids,
            anchor = anchorId,
            interactive = !ownsLead || onSelectionChange != null,
            indexOf = { id -> indexById[id] ?: -1 },
            setLead = { id, by, selects ->
                val moved = id != lead
                if (moved) { if (ownsLead) innerLead = id else onSelect?.invoke(id) }
                // A click or a key on the lead row is told too; the menu of a selected row that is the lead selects nothing.
                if (moved || selects) onSelectBy?.invoke(id, by)
            },
            setAnchor = { anchorId = it },
            setIds = { s ->
                if (s != ids) {
                    if (selectedIds == null) innerIds = s
                    onSelectionChange?.invoke(s)
                }
            },
        ).also { m -> m.leadIndex = lead?.let(m.indexOf) ?: -1 }
    }

    // Column widths (library extension): set by key, controlled or kept here; null when none applies.
    var innerWidths by remember { mutableStateOf(defaultColumnWidths) }
    val setWidths = columnWidths ?: innerWidths
    val fixedCols: List<Boolean>? = if (setWidths.isEmpty()) null else columns.map { it.key in setWidths }.takeIf { true in it }

    val type = Bt.type
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val layout = LocalLayoutDirection.current
    val styles = remember(type, measurer, density.fontScale, dense, layout) {
        val line = TextStyle(lineHeight = DataTableSpec.LineHeight)
        val plain = type.bodySm.merge(line)
        val mono = type.code.merge(line).forValue(layout)
        val num = type.data.merge(line).let { if (layout == LayoutDirection.Rtl) it.copy(textDirection = TextDirection.ContentOrLtr) else it }
        TableStyles(
            plain = plain,
            mono = mono,
            num = num,
            header = type.label.merge(TextStyle(fontSize = DataTableSpec.HeaderFontSize, lineHeight = DataTableSpec.LineHeight)),
            caption = type.caption.merge(line),
            plainStrut = btCssStrut(measurer, plain, density.fontScale),
            monoStrut = btCssStrut(measurer, mono, density.fontScale),
            numStrut = btCssStrut(measurer, num, density.fontScale),
            rowPadding = if (dense) DataTableSpec.DenseRowPadding else DataTableSpec.RowPadding,
        )
    }

    val sample = remember(sorted, virtualize) { if (virtualize) sorted.take(DataTableSpec.WIDTH_SAMPLE_ROWS) else sorted }
    // One line-box record per sampled cell: the measuring pass reads each cell's exact (fractional) height from it.
    val sampleMetrics = remember(sample.size, columns.size) { List(sample.size * columns.size) { BtCssLineMetrics() } }
    // The measuring pass is composed but never placed: each measured node clears its semantics, so the hidden copy
    // of the header and the sampled cells stays out of the semantics tree (tests matched the copy by text, and it
    // reported as not displayed). A semantics modifier has no effect on layout.
    val measureContent: @Composable () -> Unit = remember(columns, sample, currentSort, styles, sampleMetrics, rowStyle, fixedCols) {
        {
            columns.forEach { col -> Box(Modifier.clearAndSetSemantics { }) { HeaderContent(col, sortDirOf(col, currentSort), styles.header) } }
            sample.forEachIndexed { ri, r ->
                val rs = rowStyle?.invoke(r)
                columns.forEachIndexed { ci, col ->
                    BodyCell(col, r, styles, sampleMetrics[ri * columns.size + ci], rs, Modifier.clearAndSetSemantics { }, oneLine = fixedCols?.get(ci) == true)
                }
            }
        }
    }
    val textWidths = remember(columns, sample, styles, density, measurer) { textContentWidths(columns, sample, styles, measurer, density) }
    val widthCache = remember { IntArrayCache() }
    val heightCache = remember { IntArrayCache() }
    val fitCache = remember { FloatArrayCache() }
    val hScroll = rememberScrollState()
    val bodyScroll = rememberScrollState()
    // Sets column [col] to [px] whole pixels (a drag, a key, a fit), reported as dp by key with the other widths.
    val resizeColumn: ((Int, Int) -> Unit)? = if (!resizableColumns) null else { col, px ->
        val key = columns[col].key
        val dp = (px / density.density).dp
        if (setWidths[key]?.let { with(density) { it.toPx() }.roundToInt() == px } != true) {
            val next = setWidths + (key to dp)
            if (columnWidths == null) innerWidths = next
            onColumnWidthsChange?.invoke(next)
        }
    }
    val tableContent: @Composable (IntArray, IntArray?, Boolean, Boolean, Boolean, FloatArray?) -> Unit = { widths, rowHeights, fill, bounded, overflow, fit ->
        TableBox(
            widths, rowHeights, columns, sorted, rowId, multi?.leadIndex ?: selectedIndex, caption, onSelect, onActivate, currentSort, setSort,
            virtualize, state, styles, Modifier.horizontalScroll(hScroll), zebra,
            onRowContextMenu, onEmptyContextMenu, fill, rowStyle, bounded, bodyScroll, scroller, overflow,
            fixedCols, resizeColumn, fit, multi, captionInset, rowsFocus, onSelectBy,
        )
    }

    SubcomposeLayout(modifier.btProbe("bt-table-wrap")) { constraints ->
        val n = columns.size
        val minW = FloatArray(n)
        val maxW = FloatArray(n)
        val pad = (BtSpace.space3 * 2).toPx()
        val measured = subcompose(TableSlot.Measure, measureContent)
        measured.forEachIndexed { i, m ->
            val c = i % n
            // Text cells and headers use their unrounded advance (the browser's max-content width); Compose's
            // intrinsic widths are rounded up to whole pixels, which over-weights narrow columns at 1x.
            val textMax = textWidths.max[i]
            val mx = (if (textMax.isNaN()) m.maxIntrinsicWidth(Constraints.Infinity).toFloat() else textMax) + pad
            // th { white-space: nowrap }: a header never wraps; body cells may.
            val textMin = textWidths.min[i]
            val mn = if (i < n) mx else (if (textMin.isNaN()) m.minIntrinsicWidth(Constraints.Infinity).toFloat() else textMin) + pad
            maxW[c] = max(maxW[c], mx)
            minW[c] = max(minW[c], mn)
        }
        // Set widths (library extension): whole pixels, at least the minimum; −1 for an automatic column.
        val fixedPx = if (fixedCols == null) null else {
            val least = DataTableSpec.MinColumnWidth.toPx()
            IntArray(n) { c -> setWidths[columns[c].key]?.let { max(least, it.toPx()).roundToInt() } ?: -1 }
        }
        val available = when {
            constraints.hasBoundedWidth -> constraints.maxWidth.toFloat()
            fixedPx == null -> maxW.sum()
            else -> (0 until n).sumOf { c -> if (fixedPx[c] >= 0) fixedPx[c].toDouble() else maxW[c].toDouble() }.toFloat()
        }
        val raw = if (fixedPx == null) dataTableColumnWidths(minW, maxW, available) else dataTableColumnWidths(minW, maxW, available, fixedPx)
        val widths = widthCache.of(roundCumulative(raw))
        // What a double-click on a boundary fits a column to: its max-content width, padding included.
        val fit = if (resizableColumns) fitCache.of(maxW) else null
        // Row heights of a table that is not virtualised: every row's exact height (a line box can be a fraction
        // of a pixel taller than its strut), rounded so that each row edge is the rounded cumulative edge. A row of
        // 41.5 px is then 42, 41, 42, … at 1x (as the browser snaps them) and 83 px at 2x, with no drift.
        val rowHeights = if (virtualize || sample.isEmpty()) null else heightCache.of(
            roundCumulative(dataTableRowHeights(measured.drop(n), sampleMetrics, widths, sample.size, styles.rowPadding)),
        )
        val viewWidth = if (constraints.hasBoundedWidth) constraints.maxWidth else widths.sum()
        // fillHeight needs a height to fill: in an unbounded one the table stays as tall as its content.
        val fill = fillHeight && constraints.hasBoundedHeight
        // A bounded height: the body scrolls inside it (an unbounded one keeps the table as tall as its rows).
        val bounded = constraints.hasBoundedHeight
        // Rows taller than the whole height surely scroll (geometry probes are then left out of the body: rows
        // scrolled out of view have no place in a reference capture).
        val overflow = bounded && rowHeights != null && rowHeights.sum() > constraints.maxHeight
        val placeables = subcompose(TableSlot.Table) { tableContent(widths, rowHeights, fill, bounded, overflow, fit) }
            .map { it.measure(constraints.copy(minWidth = viewWidth, maxWidth = viewWidth)) }
        layout(viewWidth, placeables.maxOfOrNull { it.height } ?: constraints.minHeight) { placeables.forEach { it.place(0, 0) } }
    }
}

/** Min and max content widths (px, padding excluded) per measured cell, header first; NaN where Compose measures. */
private class TextWidths(val min: FloatArray, val max: FloatArray)

/**
 * The unrounded min/max content widths of the cells the table sets as text: the header labels (with the sort
 * glyph's `space-1` gap and 1ch slot) and cells without [DataTableColumn.render]. Rendered cells are NaN: their
 * widths come from Compose's intrinsic measurement.
 */
private fun <R> textContentWidths(
    columns: List<DataTableColumn<R>>,
    sample: List<R>,
    styles: TableStyles,
    measurer: TextMeasurer,
    density: Density,
): TextWidths {
    val n = columns.size
    val min = FloatArray(n + sample.size * n) { Float.NaN }
    val max = FloatArray(min.size) { Float.NaN }
    columns.forEachIndexed { c, col ->
        var w = btCssTextAdvance(measurer, btUppercase("label", col.label), styles.header, density)
        if (col.sortable) {
            val zero = btCssTextAdvance(measurer, "0", styles.header.merge(TextStyle(letterSpacing = 0.em)), density)
            w += with(density) { BtSpace.space1.toPx() } + zero
        }
        min[c] = w
        max[c] = w
    }
    sample.forEachIndexed { r, row ->
        columns.forEachIndexed { c, col ->
            if (col.render == null) {
                val text = col.value(row)?.toString() ?: ""
                val style = cellStyle(col, styles)
                max[n + r * n + c] = btCssTextAdvance(measurer, text, style, density)
                min[n + r * n + c] = btCssTextMinContent(measurer, text, style, density)
            }
        }
    }
    return TextWidths(min, max)
}

/**
 * The exact height in px of each of [rows] body rows: [padding] above and below the tallest cell's line
 * box (as [BtCssInline] measured it into [metrics]; a cell without one counts its measured height) and the rule.
 * [cells] are the measuring pass's body cells, row by row, measured here at the column [widths].
 */
private fun MeasureScope.dataTableRowHeights(
    cells: List<Measurable>,
    metrics: List<BtCssLineMetrics>,
    widths: IntArray,
    rows: Int,
    padding: Dp,
): FloatArray {
    val n = widths.size
    val padH = BtSpace.space3.roundToPx()
    // Unrounded: the caller rounds the cumulative row edges once (rounding the padding and the rule apart made a
    // 37 dp row 59.25 px at 1.5625x: 13 + 31.25 + 13 + 2, instead of 57.8125).
    val chrome = padding.toPx() * 2 + BtStroke.strokeHairline.toPx()
    return FloatArray(rows) { r ->
        var tallest = 0f
        for (c in 0 until n) {
            val w = max(0, widths[c] - 2 * padH)
            val p = cells[r * n + c].measure(Constraints(minWidth = w, maxWidth = w))
            val m = metrics[r * n + c]
            tallest = max(tallest, if (m.isMeasured) m.height else p.height.toFloat())
        }
        tallest + chrome
    }
}

private fun <R> sortDirOf(col: DataTableColumn<R>, sort: DataTableSort?): SortDirection? =
    if (col.sortable && sort?.key == col.key) sort.dir else null

@Composable
private fun <R> TableBox(
    widths: IntArray,
    rowHeights: IntArray?,
    columns: List<DataTableColumn<R>>,
    rows: List<R>,
    rowId: (R) -> Any,
    selectedIndex: Int,
    caption: String?,
    onSelect: ((Any) -> Unit)?,
    onActivate: ((Any) -> Unit)?,
    sort: DataTableSort?,
    setSort: (DataTableSort) -> Unit,
    virtualize: Boolean,
    state: LazyListState,
    styles: TableStyles,
    scrollModifier: Modifier,
    zebra: Boolean,
    onRowContextMenu: ((rowId: Any, position: Offset) -> Unit)?,
    onEmptyContextMenu: ((position: Offset) -> Unit)?,
    fill: Boolean,
    rowStyle: ((R) -> DataTableRowStyle?)?,
    bounded: Boolean,
    bodyScroll: ScrollState,
    scroller: DataTableScroller?,
    overflow: Boolean,
    fixedCols: List<Boolean>?,
    resizeColumn: ((Int, Int) -> Unit)?,
    fit: FloatArray?,
    multi: MultiSelect?,
    captionInset: Boolean,
    rowsFocus: FocusRequester?,
    onSelectBy: ((id: Any, by: SelectionCause) -> Unit)?,
) {
    val c = Bt.colors
    val density = LocalDensity.current
    val tableWidth = with(density) { widths.sum().toDp() }
    val scope = rememberCoroutineScope()
    val selectable = onSelect != null || onSelectBy != null || multi?.interactive == true
    val bodySource = remember { MutableInteractionSource() }
    val bodyFocused by bodySource.collectIsFocusedAsState()
    val bodyRequester = remember { FocusRequester() }
    val rowRequesters = remember { HashMap<Int, BringIntoViewRequester>() }
    val focusIndex = if (selectedIndex >= 0) selectedIndex else 0
    // Layout coordinates the context menus need (kept only while a menu hook is given).
    val rowCoords = remember { HashMap<Int, LayoutCoordinates>() }
    val bodyCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val rowsCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }

    fun reveal(i: Int) {
        if (virtualize) scope.launch { state.revealItem(i) }
        else rowRequesters[i]?.let { r -> scope.launch { r.bringIntoView() } }
    }
    /** Tells the application of a selection of the single-selection model, the one that is there already included. */
    fun pick(id: Any, by: SelectionCause) {
        onSelect?.invoke(id)
        onSelectBy?.invoke(id, by)
    }
    fun select(i: Int, by: SelectionCause) {
        if (!selectable || i !in rows.indices) return
        pick(rowId(rows[i]), by)
        reveal(i)
    }
    // Multi-selection (library extension): each takes a displayed index in range.
    fun selectOnly(m: MultiSelect, i: Int, by: SelectionCause) {
        val id = rowId(rows[i])
        m.setIds(setOf(id))
        m.setLead(id, by, true)
        m.setAnchor(id)
        reveal(i)
    }
    fun toggle(m: MultiSelect, i: Int, by: SelectionCause) {
        val id = rowId(rows[i])
        m.setIds(if (id in m.ids) m.ids - id else m.ids + id)
        m.setLead(id, by, true)
        m.setAnchor(id)
        reveal(i)
    }
    /** Selects the displayed rows from the anchor (else the lead) to [i], replacing the selection or [add]ing to it. */
    fun extendTo(m: MultiSelect, i: Int, add: Boolean, by: SelectionCause) {
        val known = m.anchor?.let(m.indexOf) ?: -1
        val a = if (known >= 0) known else focusIndex.coerceIn(rows.indices)
        if (known < 0) m.setAnchor(rowId(rows[a]))
        val range = LinkedHashSet<Any>()
        for (k in min(a, i)..max(a, i)) range += rowId(rows[k])
        m.setIds(if (add) m.ids + range else range)
        m.setLead(rowId(rows[i]), by, true)
        reveal(i)
    }
    fun moveLead(m: MultiSelect, i: Int) {
        m.setLead(rowId(rows[i]), SelectionCause.Keyboard, true)
        reveal(i)
    }
    fun multiClick(m: MultiSelect, i: Int, shift: Boolean, toggle: Boolean) = when {
        shift -> extendTo(m, i, add = toggle, SelectionCause.Click)
        toggle -> toggle(m, i, SelectionCause.Click)
        else -> selectOnly(m, i, SelectionCause.Click)
    }
    fun pageRows(): Int {
        if (!virtualize) {
            // A body that scrolls by itself pages by the rows that fit in its view, as a virtualised one does.
            val heights = rowHeights
            if (!bounded || heights == null || bodyScroll.maxValue <= 0 || bodyScroll.maxValue == Int.MAX_VALUE) {
                return DataTableSpec.STATIC_PAGE_ROWS
            }
            val top = bodyScroll.value
            val bottom = top + bodyScroll.viewportSize
            var y = 0
            var full = 0
            for (h in heights) {
                if (y >= top && y + h <= bottom) full++
                y += h
            }
            return max(1, full - 1)
        }
        val info = state.layoutInfo
        val full = info.visibleItemsInfo.count { it.offset >= info.viewportStartOffset && it.offset + it.size <= info.viewportEndOffset }
        return max(1, full - 1)
    }
    val layout = LocalLayoutDirection.current
    fun bodyCornerInWindow(): Offset = bodyCoords[0]?.takeIf { it.isAttached }?.startEdgeInWindow(0f, layout) ?: Offset.Zero
    fun rowCornerInWindow(i: Int): Offset =
        rowCoords[i]?.takeIf { it.isAttached }?.let { it.startEdgeInWindow(it.size.height.toFloat(), layout) } ?: bodyCornerInWindow()
    // The context-menu key or Shift+F10: the focused row's menu (selected first), or an empty table's.
    fun keyboardMenu(): Boolean {
        if (rows.isEmpty()) {
            val menu = onEmptyContextMenu ?: return false
            menu(bodyCornerInWindow())
            return true
        }
        val menu = onRowContextMenu ?: return false
        val cur = focusIndex.coerceIn(rows.indices)
        if (multi != null) {
            // The lead's menu: kept in the selection when it is in it, else selected alone.
            val id = rowId(rows[cur])
            if (id !in multi.ids) selectOnly(multi, cur, SelectionCause.ContextMenu)
            else { multi.setLead(id, SelectionCause.ContextMenu, false); reveal(cur) }
        } else if (cur != selectedIndex) select(cur, SelectionCause.ContextMenu) else reveal(cur)
        menu(rowId(rows[cur]), rowCornerInWindow(cur))
        return true
    }
    fun onMultiKey(m: MultiSelect, e: KeyEvent): Boolean {
        if (e.type != KeyEventType.KeyDown || e.isAltPressed) return false
        val primary = e.isCtrlPressed || e.isMetaPressed
        if (!primary && (e.key == Key.Menu || (e.key == Key.F10 && e.isShiftPressed))) return keyboardMenu()
        if (rows.isEmpty()) return false
        val cur = focusIndex.coerceIn(rows.indices)
        val target = when (e.key) {
            Key.DirectionDown -> cur + 1
            Key.DirectionUp -> cur - 1
            Key.MoveHome -> 0
            Key.MoveEnd -> rows.lastIndex
            Key.PageDown -> cur + pageRows()
            Key.PageUp -> cur - pageRows()
            else -> null
        }
        if (target != null) {
            val t = target.coerceIn(rows.indices)
            when {
                e.isShiftPressed -> extendTo(m, t, add = false, SelectionCause.Keyboard)
                primary -> moveLead(m, t)
                else -> selectOnly(m, t, SelectionCause.Keyboard)
            }
            return true
        }
        when (e.key) {
            Key.A -> if (primary && !e.isShiftPressed) m.setIds(rows.mapTo(LinkedHashSet()) { rowId(it) }) else return false
            Key.Spacebar -> when {
                primary -> toggle(m, cur, SelectionCause.Keyboard)
                e.isShiftPressed -> extendTo(m, cur, add = false, SelectionCause.Keyboard)
                else -> selectOnly(m, cur, SelectionCause.Keyboard)
            }
            Key.Enter, Key.NumPadEnter -> if (primary || e.isShiftPressed) return false else (onActivate ?: return false).invoke(rowId(rows[cur]))
            else -> return false
        }
        return true
    }
    fun onBodyKey(e: KeyEvent): Boolean {
        if (multi != null) return onMultiKey(multi, e)
        if (e.type != KeyEventType.KeyDown || e.isCtrlPressed || e.isMetaPressed || e.isAltPressed) return false
        if (e.key == Key.Menu || (e.key == Key.F10 && e.isShiftPressed)) return keyboardMenu()
        if (rows.isEmpty()) return false
        val cur = focusIndex.coerceIn(rows.indices)
        fun go(i: Int) = select(i, SelectionCause.Keyboard)
        when (e.key) {
            Key.DirectionDown -> go(cur + 1)
            Key.DirectionUp -> go(cur - 1)
            Key.MoveHome -> go(0)
            Key.MoveEnd -> go(rows.lastIndex)
            Key.PageDown -> go(min(cur + pageRows(), rows.lastIndex))
            Key.PageUp -> go(max(cur - pageRows(), 0))
            Key.Enter, Key.NumPadEnter -> (onActivate ?: return false).invoke(rowId(rows[cur]))
            Key.Spacebar -> go(cur)
            else -> return false
        }
        return true
    }
    /** Where the rows end, in the coordinates of [table]: below it lies the table's empty area. */
    fun rowsBottom(table: LayoutCoordinates): Float? {
        val body = rowsCoords[0]?.takeIf { it.isAttached } ?: return null
        val top = table.localPositionOf(body, Offset.Zero).y
        if (rows.isEmpty()) return top
        if (!virtualize) {
            // A scrolling body: the rows end at the view's bottom when they run past it.
            val view = bodyCoords[0]?.takeIf { it.isAttached }
            val viewBottom = if (view != null) table.localPositionOf(view, Offset.Zero).y + view.size.height else Float.MAX_VALUE
            return min(top + body.size.height, viewBottom)
        }
        val last = state.layoutInfo.visibleItemsInfo.lastOrNull() ?: return top
        return top + if (last.index == rows.lastIndex) (last.offset + last.size).toFloat() else body.size.height.toFloat()
    }

    if (scroller != null) {
        val currentRows by rememberUpdatedState(rows)
        val currentRowId by rememberUpdatedState(rowId)
        DisposableEffect(scroller, virtualize) {
            val target: suspend (Any) -> Boolean = { id ->
                val i = currentRows.indexOfFirst { currentRowId(it) == id }
                when {
                    i < 0 -> false
                    virtualize -> { state.revealItem(i); true }
                    else -> rowRequesters[i]?.let { it.bringIntoView(); true } ?: false
                }
            }
            scroller.target = target
            onDispose { if (scroller.target === target) scroller.target = null }
        }
    }

    val bodyFocus = if (selectable) {
        Modifier.focusRequester(bodyRequester).then(if (rowsFocus != null) Modifier.focusRequester(rowsFocus) else Modifier)
            .onKeyEvent(::onBodyKey).focusable(interactionSource = bodySource)
    } else Modifier
    val trackBody = if (onRowContextMenu != null || onEmptyContextMenu != null) Modifier.onGloballyPositioned { bodyCoords[0] = it } else Modifier
    val trackRows = if (onEmptyContextMenu != null) Modifier.onGloballyPositioned { rowsCoords[0] = it } else Modifier

    @Composable
    fun row(i: Int, r: R, extra: Modifier) {
        val id = rowId(r)
        val menu = if (onRowContextMenu != null) Modifier.onGloballyPositioned { rowCoords[i] = it } else Modifier
        val selected = if (multi != null) id in multi.ids else i == selectedIndex
        BodyRow(
            r, i, columns, widths, rowHeights?.getOrNull(i), styles,
            selected = selected,
            zebra = zebra,
            selectable = selectable,
            focusRing = selectable && bodyFocused && i == focusIndex,
            onPress = if (selectable) ({ runCatching { bodyRequester.requestFocus() } }) else null,
            onClick = if (selectable) { shift, toggle ->
                if (multi != null) multiClick(multi, i, shift, toggle) else pick(id, SelectionCause.Click)
            } else null,
            onDoubleClick = if (selectable && onActivate != null) ({ onActivate(id) }) else null,
            onContextMenu = if (onRowContextMenu != null) { position ->
                if (selectable) runCatching { bodyRequester.requestFocus() }
                if (multi != null) {
                    if (id in multi.ids) multi.setLead(id, SelectionCause.ContextMenu, false)
                    else if (selectable) selectOnly(multi, i, SelectionCause.ContextMenu)
                } else if (i != selectedIndex) pick(id, SelectionCause.ContextMenu)
                onRowContextMenu(id, position)
            } else null,
            style = rowStyle?.invoke(r),
            modifier = extra.then(menu),
            // Adjacent selected rows read as one block: no rule between them.
            joinBelow = multi != null && selected && i < rows.lastIndex && rowId(rows[i + 1]) in multi.ids,
            oneLine = fixedCols,
        )
    }

    Box(scrollModifier) {
        Column(
            Modifier
                .width(tableWidth)
                .then(if (fill) Modifier.fillMaxHeight() else Modifier)
                .btProbe("bt-table")
                .semantics {
                    collectionInfo = CollectionInfo(rowCount = rows.size, columnCount = columns.size)
                    if (multi != null) stateDescription = DataTableSpec.multiSelection(multi.ids.size)
                }
                .then(
                    if (onEmptyContextMenu != null) Modifier.secondaryPress(
                        accept = { table, p -> rowsBottom(table)?.let { p.y >= it } == true },
                        onPress = onEmptyContextMenu,
                    ) else Modifier,
                ),
        ) {
            HeaderRow(columns, widths, sort, setSort, styles, fixedCols, resizeColumn, fit)
            @Composable
            fun body(modifier: Modifier) {
                Column(modifier) {
                    rows.forEachIndexed { i, r ->
                        key(rowId(r)) {
                            val requester = remember { BringIntoViewRequester() }
                            rowRequesters[i] = requester
                            row(i, r, Modifier.bringIntoViewRequester(requester))
                        }
                    }
                }
            }
            @Composable
            fun captionText() {
                // The design system's caption: vertical padding only. captionInset (library extension) adds the cells'
                // horizontal padding, so the caption starts level with the first column's text.
                val padding = if (captionInset) Modifier.padding(horizontal = BtSpace.space3, vertical = BtSpace.space2) else Modifier.padding(vertical = BtSpace.space2)
                if (caption != null) BtText(caption, padding, style = styles.caption, color = c.inkFaint)
            }
            if (fill) {
                // fillHeight: the rows (a scrolling body when they do not fit) and the caption right under them, as
                // without fillHeight; the rest of the height is the table's empty area, below the caption.
                Column(Modifier.weight(1f).fillMaxWidth()) {
                    // The focusable body is the LazyColumn when virtualised, else this box (as without fillHeight).
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth().then(if (virtualize) Modifier else bodyFocus).then(trackBody)) {
                        if (virtualize) {
                            LazyColumn(state = state, modifier = bodyFocus.then(trackRows)) {
                                itemsIndexed(rows, key = { _, r -> rowId(r) }) { i, r -> row(i, r, Modifier) }
                            }
                        } else {
                            if (overflow) CompositionLocalProvider(LocalProbeRecorder provides null) { body(Modifier.verticalScroll(bodyScroll).then(trackRows)) }
                            else body(Modifier.verticalScroll(bodyScroll).then(trackRows))
                        }
                        Box(Modifier.matchParentSize()) {
                            val bar = Modifier.align(Alignment.CenterEnd).fillMaxHeight()
                            if (virtualize) Scrollbar(state, Orientation.Vertical, bar) else Scrollbar(bodyScroll, Orientation.Vertical, bar)
                        }
                    }
                    captionText()
                }
            } else if (virtualize) {
                Box(Modifier.weight(1f, fill = false).then(trackBody)) {
                    LazyColumn(state = state, modifier = bodyFocus.then(trackRows)) {
                        itemsIndexed(rows, key = { _, r -> rowId(r) }) { i, r -> row(i, r, Modifier) }
                    }
                    Scrollbar(state, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                }
                captionText()
            } else {
                if (bounded) {
                    // A bounded height: the body scrolls inside what is left under the header and above the caption,
                    // taking only what its rows need.
                    Box(Modifier.weight(1f, fill = false).fillMaxWidth().then(bodyFocus).then(trackBody)) {
                        if (overflow) CompositionLocalProvider(LocalProbeRecorder provides null) { body(Modifier.verticalScroll(bodyScroll).then(trackRows)) }
                        else body(Modifier.verticalScroll(bodyScroll).then(trackRows))
                        Box(Modifier.matchParentSize()) {
                            Scrollbar(bodyScroll, Orientation.Vertical, Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                        }
                    }
                } else {
                    body(bodyFocus.then(trackBody).then(trackRows))
                }
                captionText()
            }
        }
    }
}

/**
 * Calls [onPress] with the window position of a secondary-button press inside this element that nothing
 * consumed and that [accept] takes (given this element's coordinates and the local position), and consumes it.
 */
@Composable
internal fun Modifier.secondaryPress(
    accept: (LayoutCoordinates, Offset) -> Boolean = { _, _ -> true },
    onPress: (Offset) -> Unit,
): Modifier {
    val take by rememberUpdatedState(accept)
    val press by rememberUpdatedState(onPress)
    val coords = remember { arrayOfNulls<LayoutCoordinates>(1) }
    return onGloballyPositioned { coords[0] = it }.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                // Raw press events: a secondary-button press is not a "down" change for awaitFirstDown on desktop.
                val e = awaitPointerEvent()
                if (e.type != PointerEventType.Press || !e.buttons.isSecondaryPressed) continue
                val change = e.changes.firstOrNull() ?: continue
                if (change.isConsumed) continue
                val c = coords[0]?.takeIf { it.isAttached } ?: continue
                if (!take(c, change.position)) continue
                change.consume()
                press(c.localToWindow(change.position))
            }
        }
    }
}

@Composable
private fun <R> HeaderRow(
    columns: List<DataTableColumn<R>>,
    widths: IntArray,
    sort: DataTableSort?,
    setSort: (DataTableSort) -> Unit,
    styles: TableStyles,
    fixedCols: List<Boolean>?,
    resizeColumn: ((Int, Int) -> Unit)?,
    fit: FloatArray?,
) {
    val c = Bt.colors
    val rule = c.ink
    val density = LocalDensity.current
    // A resizable column (every one but the last): its width in steps, its fit, its keys and words.
    fun sizer(i: Int): ColumnSizer? {
        val set = resizeColumn ?: return null
        if (i >= columns.lastIndex) return null
        val least = with(density) { DataTableSpec.MinColumnWidth.toPx() }
        fun to(px: Float) = set(i, max(least, px).roundToInt())
        return ColumnSizer(
            widthDp = (widths[i] / density.density).roundToInt(),
            step = { dir, big -> to(widths[i] + dir * with(density) { (if (big) DataTableSpec.ResizeShiftStep else DataTableSpec.ResizeStep).toPx() }) },
            fit = { fit?.getOrNull(i)?.let { to(ceil(it)) } },
        )
    }
    val header: @Composable () -> Unit = {
        TableRowLayout(
            widths,
            probes = columns.map { if (it.numeric) "bt-num" else null },
            height = null,
            padding = styles.rowPadding,
            modifier = Modifier
                .background(c.surfaceRaised)
                .drawWithContent {
                    drawContent()
                    val w = BtStroke.strokeHairline.roundToPx().toFloat() // whole pixels: crisp at any density
                    drawRect(rule, Offset(0f, size.height - w), Size(size.width, w))
                },
        ) { i, _ ->
            val col = columns[i]
            val oneLine = fixedCols?.get(i) == true
            val sizer = sizer(i)
            Box(Modifier.semantics { heading() }, contentAlignment = if (col.numeric) AbsoluteAlignment.TopRight else Alignment.TopStart) {
                if (col.sortable) SortButton(col, sortDirOf(col, sort), styles.header, oneLine, sizer) { setSort(nextDataTableSort(col.key, sort)) }
                else if (sizer != null) SizableHeader(col, styles.header, oneLine, sizer)
                else HeaderContent(col, null, styles.header, oneLine = oneLine)
            }
        }
    }
    if (resizeColumn == null) {
        header()
        return
    }
    // Resizable columns: a grab handle over each boundary between two header cells, above the header.
    Layout(
        content = {
            header()
            for (i in 0 until columns.lastIndex) ResizeHandle(widths[i], { sizer(i) }) { px -> resizeColumn(i, px) }
        },
    ) { measurables, constraints ->
        val row = measurables[0].measure(constraints)
        val grab = DataTableSpec.ResizeGrab.roundToPx()
        val handles = measurables.drop(1).map { it.measure(Constraints.fixed(2 * grab, row.height)) }
        layout(row.width, row.height) {
            row.place(0, 0)
            var x = 0
            handles.forEachIndexed { i, h ->
                x += widths[i]
                h.placeRelative(x - grab, 0, zIndex = 1f)
            }
        }
    }
}

/** A resizable header's width (dp, for its words) and its keyboard and accessibility actions. */
private class ColumnSizer(val widthDp: Int, val step: (dir: Int, big: Boolean) -> Unit, val fit: () -> Unit)

/**
 * Alt+←/→ (Shift: the larger step) on a resizable header cell; nothing else, so Enter and Space still sort. The arrow
 * moves the boundary at the column's end the way it points, so in a right-to-left layout ([rtl]) ← widens the column.
 */
private fun Modifier.columnSizeKeys(s: ColumnSizer, rtl: Boolean): Modifier = onKeyEvent { e ->
    if (e.type != KeyEventType.KeyDown || !e.isAltPressed || e.isCtrlPressed || e.isMetaPressed) return@onKeyEvent false
    when (e.key) {
        Key.DirectionRight -> s.step(if (rtl) -1 else 1, e.isShiftPressed)
        Key.DirectionLeft -> s.step(if (rtl) 1 else -1, e.isShiftPressed)
        else -> return@onKeyEvent false
    }
    true
}

private fun ColumnSizer.actions(): List<CustomAccessibilityAction> = listOf(
    CustomAccessibilityAction(DataTableSpec.WIDEN) { step(1, false); true },
    CustomAccessibilityAction(DataTableSpec.NARROW) { step(-1, false); true },
    CustomAccessibilityAction(DataTableSpec.FIT) { fit(); true },
)

/** A header cell that is not a sort button in a resizable table: a Tab stop for the resize keys. */
@Composable
private fun <R> SizableHeader(col: DataTableColumn<R>, style: TextStyle, oneLine: Boolean, sizer: ColumnSizer) {
    val source = remember { MutableInteractionSource() }
    HeaderContent(
        col, null, style, oneLine = oneLine,
        modifier = Modifier
            .btFocusRing(source, BtRadius.radius0)
            .columnSizeKeys(sizer, LocalLayoutDirection.current == LayoutDirection.Rtl)
            .focusable(interactionSource = source)
            .semantics {
                stateDescription = DataTableSpec.width(sizer.widthDp)
                customActions = sizer.actions()
            },
    )
}

/**
 * The grab area over one header boundary (library extension): a resize cursor; a hairline on the boundary in
 * `ink` on hover and `signal` while dragging (the last pixel of the column before it, crisp at any density); a drag
 * sets that column's width ([set], whole pixels, from the [width] it had when pressed): away from the column's start
 * widens it, to the left in a right-to-left layout; a double-click fits it to its content. It consumes its presses, so
 * the sort button beside it never sees them.
 */
@Composable
private fun ResizeHandle(width: Int, sizer: () -> ColumnSizer?, set: (Int) -> Unit) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    var dragging by remember { mutableStateOf(false) }
    val currentWidth by rememberUpdatedState(width)
    val currentSet by rememberUpdatedState(set)
    val currentSizer by rememberUpdatedState(sizer)
    val rtl by rememberUpdatedState(LocalLayoutDirection.current == LayoutDirection.Rtl)
    val color = if (dragging) c.signal else c.ink
    Box(
        Modifier
            .hoverable(source)
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
            .drawBehind {
                if (!hovered && !dragging) return@drawBehind
                val w = BtStroke.strokeHairline.roundToPx().toFloat()
                drawRect(color, startOffset(DataTableSpec.ResizeGrab.roundToPx() - w, w), Size(w, size.height))
            }
            .pointerInput(Unit) {
                var lastUp = Long.MIN_VALUE / 2
                awaitEachGesture {
                    val down = awaitFirstDown()
                    if (!currentEvent.buttons.isPrimaryPressed) return@awaitEachGesture
                    down.consume()
                    val second = down.uptimeMillis - lastUp <= viewConfiguration.doubleTapTimeoutMillis
                    val least = DataTableSpec.MinColumnWidth.toPx()
                    val start = currentWidth
                    var travel = 0f
                    dragging = true
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUp() || !change.pressed) {
                                change.consume()
                                // Two clicks without a drag in between are a double-click; a drag starts over.
                                lastUp = when {
                                    travel != 0f -> Long.MIN_VALUE / 2
                                    second -> { currentSizer()?.fit?.invoke(); Long.MIN_VALUE / 2 }
                                    else -> change.uptimeMillis
                                }
                                break
                            }
                            // The handle moves with the boundary; the change is the pointer's own movement.
                            val d = if (rtl) -change.positionChange().x else change.positionChange().x
                            if (d != 0f) {
                                travel += d
                                currentSet(max(least, start + travel).roundToInt())
                                change.consume()
                            }
                        }
                    } finally {
                        dragging = false
                    }
                }
            }
            .clearAndSetSemantics { },
    )
}

/**
 * One `tr`: cells [widths] px wide with [padding] above and below and `space-3` at the sides, as tall as the tallest
 * cell's line box plus the 1 px rule, or [height] px when the table sets it (rows carrying a fraction of a pixel).
 * The vertical padding and the rule are added unrounded and the row rounded once, so a row is the rounded CSS height
 * at any density (37 dp is 57.8125 px at 1.5625x, not 13 + 31.25 + 13 + 2 = 59.25); the rule is drawn in whole pixels
 * at the row's bottom. Each cell's box (probed as [probes]) spans the row; its content is centred in it
 * (`vertical-align: middle`). [cell] emits one layout that fills the width it is given and aligns its content in it;
 * a [BtCssInline] cell records its exact line box in the [BtCssLineMetrics] it is handed, and is centred on that, not
 * on its rounded height.
 */
@Composable
private fun TableRowLayout(
    widths: IntArray,
    probes: List<String?>,
    height: Int?,
    padding: Dp,
    modifier: Modifier,
    cell: @Composable (Int, BtCssLineMetrics) -> Unit,
) {
    val metrics = remember(widths.size) { List(widths.size) { BtCssLineMetrics() } }
    Layout(
        content = {
            for (i in widths.indices) cell(i, metrics[i])
            for (i in widths.indices) Box(probes[i]?.let { Modifier.btProbe(it) } ?: Modifier)
        },
        modifier = modifier,
    ) { measurables, _ ->
        val n = widths.size
        val padH = BtSpace.space3.roundToPx()
        // Unrounded (whole numbers at 1x and 2x, where this is the integer arithmetic it replaced).
        val padV = padding.toPx()
        val rule = BtStroke.strokeHairline.toPx()
        val contents = List(n) {
            val w = max(0, widths[it] - 2 * padH)
            measurables[it].measure(Constraints(minWidth = w, maxWidth = w))
        }
        val exact = FloatArray(n) { if (metrics[it].isMeasured) metrics[it].height else contents[it].height.toFloat() }
        val rowHeight = height ?: ((exact.maxOrNull() ?: 0f) + 2 * padV + rule).roundToInt()
        val area = rowHeight - rule - 2 * padV
        val boxes = List(n) { measurables[n + it].measure(Constraints.fixed(widths[it], rowHeight)) }
        layout(widths.sum(), rowHeight) {
            var x = 0
            for (i in 0 until n) {
                boxes[i].placeRelative(x, 0)
                val m = metrics[i]
                // A line box of fractional height is centred exactly, and its child lands on the nearest pixel
                // to where the browser puts it (the cell placed its child at the rounded childTop already).
                val y = if (m.isMeasured) (padV + (area - exact[i]) / 2f + m.childTop).roundToInt() - m.childTop.roundToInt()
                else (padV + truncate((area - contents[i].height) / 2f)).roundToInt() // the halving truncates, as Int division did
                contents[i].placeRelative(x + padH, y)
                x += widths[i]
            }
        }
    }
}

/** The th content: the label, and for a sortable column the 1ch glyph slot (`.bt-table-sort` without its button behaviour). */
@Composable
private fun <R> HeaderContent(
    col: DataTableColumn<R>,
    dir: SortDirection?,
    style: TextStyle,
    modifier: Modifier = Modifier,
    hot: Boolean = false,
    oneLine: Boolean = false,
) {
    val c = Bt.colors
    // `th[aria-sort=ascending|descending] { color: ink }`, `.bt-table-sort:hover { color: ink }`, else `th { color: ink-muted }`.
    val ink = if (dir != null || hot) c.ink else c.inkMuted
    // A column with a set width (library extension) cuts its label with an ellipsis, keeping the sort glyph's slot.
    val overflow = if (oneLine) TextOverflow.Ellipsis else TextOverflow.Clip
    CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides ink) {
        val label = btUppercase("label", col.label)
        if (!col.sortable) {
            BtText(label, modifier, maxLines = 1, softWrap = false, overflow = overflow)
        } else {
            Row(modifier, horizontalArrangement = Arrangement.spacedBy(BtSpace.space1), verticalAlignment = Alignment.CenterVertically) {
                BtText(label, if (oneLine) Modifier.weight(1f, fill = false) else Modifier, maxLines = 1, softWrap = false, overflow = overflow)
                SortGlyph(dir, style)
            }
        }
    }
}

/**
 * `.bt-table-sort-glyph { display: inline-block; width: 1ch; color: ink }`: one `0` wide (without the header's
 * tracking, which an inline-block's fixed width ignores) and, when the column is not sorted, empty and 0 high.
 */
@Composable
private fun SortGlyph(dir: SortDirection?, style: TextStyle) {
    val ink = Bt.colors.ink
    Layout(
        content = {
            BtText("0", style = style.merge(TextStyle(letterSpacing = 0.em)), maxLines = 1)
            if (dir != null) BtText(if (dir == SortDirection.Asc) BtGlyphs.ARROW_UP else BtGlyphs.ARROW_DOWN, style = style, color = ink, maxLines = 1, softWrap = false)
        },
        modifier = Modifier.btProbe("bt-table-sort-glyph").clearAndSetSemantics { },
    ) { measurables, _ ->
        val zero = measurables[0].measure(Constraints())
        val glyph = measurables.getOrNull(1)?.measure(Constraints())
        layout(zero.width, if (glyph != null) zero.height else 0) { glyph?.place(0, 0) }
    }
}

@Composable
private fun <R> SortButton(
    col: DataTableColumn<R>,
    dir: SortDirection?,
    style: TextStyle,
    oneLine: Boolean = false,
    sizer: ColumnSizer? = null,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    HeaderContent(
        col, dir, style,
        modifier = Modifier
            .btProbe("bt-table-sort")
            .btFocusRing(source, BtRadius.radius0)
            .hoverable(source)
            .pointerHoverIcon(PointerIcon.Hand)
            .then(if (sizer != null) Modifier.columnSizeKeys(sizer, LocalLayoutDirection.current == LayoutDirection.Rtl) else Modifier)
            .clickable(source, indication = null, role = Role.Button, onClick = onClick)
            .semantics {
                val words = when (dir) {
                    SortDirection.Asc -> DataTableSpec.SORTED_ASC
                    SortDirection.Desc -> DataTableSpec.SORTED_DESC
                    null -> DataTableSpec.NOT_SORTED
                }
                stateDescription = if (sizer == null) words else DataTableSpec.sortAndWidth(words, sizer.widthDp)
                if (sizer != null) customActions = sizer.actions()
            },
        hot = hovered,
        oneLine = oneLine,
    )
}

private fun <R> cellStyle(col: DataTableColumn<R>, styles: TableStyles): TextStyle = when {
    col.numeric -> styles.num
    col.mono -> styles.mono
    else -> styles.plain
}

/**
 * One `td`'s content on its CSS line: the cell's strut (its font, the table's 20 px line) and the value or the
 * rendered content on it, baseline-aligned, so a StatusPill makes the line 24.5 px as in the browser; numeric
 * cells are right-aligned.
 */
@Composable
private fun <R> BodyCell(
    col: DataTableColumn<R>,
    row: R,
    styles: TableStyles,
    metrics: BtCssLineMetrics,
    rowStyle: DataTableRowStyle?,
    modifier: Modifier = Modifier,
    oneLine: Boolean = false,
) {
    val strut = when {
        col.numeric -> styles.numStrut
        col.mono -> styles.monoStrut
        else -> styles.plainStrut
    }
    BtCssInline(strut, modifier, horizontalAlignment = if (col.numeric) AbsoluteAlignment.Right else Alignment.Start, metrics = metrics) {
        CellContent(col, row, styles, rowStyle, oneLine)
    }
}

/** [oneLine]: a column with a set width (library extension) sets its text on one line, cut with an ellipsis. */
@Composable
private fun <R> CellContent(col: DataTableColumn<R>, row: R, styles: TableStyles, rowStyle: DataTableRowStyle?, oneLine: Boolean = false) {
    val c = Bt.colors
    val base = cellStyle(col, styles)
    val style = if (rowStyle?.strikethrough == true) base.merge(TextStyle(textDecoration = TextDecoration.LineThrough)) else base
    val ink = when (rowStyle?.ink) {
        DataTableRowInk.Muted -> c.inkMuted
        DataTableRowInk.Faint -> c.inkFaint
        else -> c.ink
    }
    CompositionLocalProvider(LocalBtTextStyle provides style, LocalBtContentColor provides ink, LocalDataTableRowStyle provides rowStyle) {
        val render = col.render
        if (render != null) render(col.value(row), row)
        else {
            // Right, not End: in a right-to-left layout too the decimals are to stand under one another.
            val align = if (col.numeric) TextAlign.Right else TextAlign.Unspecified
            val text = col.value(row)?.toString() ?: ""
            if (oneLine) BtText(text, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = align) else BtText(text, textAlign = align)
        }
    }
}

@Composable
private fun <R> BodyRow(
    row: R,
    index: Int,
    columns: List<DataTableColumn<R>>,
    widths: IntArray,
    height: Int?,
    styles: TableStyles,
    selected: Boolean,
    zebra: Boolean,
    selectable: Boolean,
    focusRing: Boolean,
    onPress: (() -> Unit)?,
    onClick: ((shift: Boolean, toggle: Boolean) -> Unit)?,
    onDoubleClick: (() -> Unit)?,
    onContextMenu: ((Offset) -> Unit)?,
    style: DataTableRowStyle?,
    modifier: Modifier,
    joinBelow: Boolean = false,
    oneLine: List<Boolean>? = null,
) {
    val c = Bt.colors
    val tone = style?.tone?.colors()
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val raised = c.surfaceRaised
    val rule = c.line
    // Derived: a cell whose value is state shows a change at once, and is read as it is shown.
    val description = remember(row, columns) { derivedStateOf { columns.joinToString(", ") { "${it.label}: ${it.text(row)}" } } }.value
    TableRowLayout(
        widths,
        probes = columns.map { col ->
            when {
                col.numeric -> "bt-num"
                col.mono -> "bt-mono"
                else -> null
            }
        },
        height = height,
        padding = styles.rowPadding,
        modifier = modifier
            .then(if (selected) Modifier.btProbe("bt-row-selected") else Modifier)
            // Zebra stripe (library extension): `table-zebra-a` on the 1st, 3rd, … displayed row, `table-zebra-b` on
            // the 2nd, 4th, …; under the row tone, the selection mark and the hover ground, which cover it.
            .then(if (zebra) Modifier.background(if (index % 2 == 0) c.tableZebraA else c.tableZebraB) else Modifier)
            // Row tone (library extension): its soft ground over the stripe, under selection and hover. Signal has
            // none: signal-soft is the selection's ground.
            .then(if (tone != null && style.tone != DataTableRowTone.Signal) Modifier.background(tone.soft) else Modifier)
            .btSelectionMark(selected)
            // `.bt-table tbody tr:hover` outranks `.bt-row-selected` for the ground; the inset signal edge stays.
            .then(
                if (hovered) Modifier.drawBehind {
                    val edge = if (selected) BtStroke.strokeBracket.toPx() else 0f
                    drawRect(raised, startOffset(edge, size.width - edge), Size(size.width - edge, size.height))
                } else Modifier,
            )
            // The tone's marker, over every ground, just inside the selection edge's slot.
            .then(
                if (tone != null) Modifier.drawBehind {
                    val w = DataTableSpec.ToneMarkerWidth.roundToPx().toFloat()
                    drawRect(tone.ink, startOffset(DataTableSpec.ToneMarkerInset.roundToPx().toFloat(), w), Size(w, size.height))
                } else Modifier,
            )
            .btFocusRing(focusRing, BtRadius.radius0, inset = true)
            .drawWithContent {
                drawContent()
                // A selected row followed by a selected row (multi-selection) has no rule: the block reads as one.
                if (joinBelow) return@drawWithContent
                val w = BtStroke.strokeHairline.roundToPx().toFloat() // whole pixels: crisp at any density
                drawRect(rule, Offset(0f, size.height - w), Size(size.width, w))
            }
            .hoverable(hover)
            .then(if (onClick != null) Modifier.rowClicks(onPress, onClick, onDoubleClick) else Modifier)
            .then(if (onContextMenu != null) Modifier.secondaryPress(onPress = onContextMenu) else Modifier)
            .clearAndSetSemantics {
                contentDescription = description
                collectionItemInfo = CollectionItemInfo(rowIndex = index, rowSpan = 1, columnIndex = 0, columnSpan = 1)
                if (style != null) stateDescription = style.words()
                if (selectable) {
                    this.selected = selected
                    if (onClick != null) onClick { onClick(false, false); true }
                }
            },
    ) { i, metrics -> BodyCell(columns[i], row, styles, metrics, style, oneLine = oneLine?.get(i) == true) }
}

/**
 * Primary-button clicks as the browser reports them: [onPress] on press (the row takes focus on mousedown),
 * [onClick] on a release over the row, [onDoubleClick] when a second click follows within the double-tap
 * timeout. Secondary and middle buttons are ignored (`click` is a primary-button event). [onClick] gets whether
 * Shift and whether Ctrl or Cmd were held at the press (a multi-selection's range and toggle).
 */
@Composable
private fun Modifier.rowClicks(onPress: (() -> Unit)?, onClick: (shift: Boolean, toggle: Boolean) -> Unit, onDoubleClick: (() -> Unit)?): Modifier {
    val press by rememberUpdatedState(onPress)
    val click by rememberUpdatedState(onClick)
    val double by rememberUpdatedState(onDoubleClick)
    return pointerInput(Unit) {
        var lastUp = Long.MIN_VALUE
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (currentEvent.buttons.isSecondaryPressed || currentEvent.buttons.isTertiaryPressed) return@awaitEachGesture
            val mods = currentEvent.keyboardModifiers
            val shift = mods.isPointerShiftPressed
            val toggle = mods.isPointerCtrlPressed || mods.isPointerMetaPressed
            press?.invoke()
            val second = lastUp != Long.MIN_VALUE && down.uptimeMillis - lastUp <= viewConfiguration.doubleTapTimeoutMillis
            val up = waitForUpOrCancellation() ?: return@awaitEachGesture
            up.consume()
            click(shift, toggle)
            if (second) {
                lastUp = Long.MIN_VALUE
                double?.invoke()
            } else {
                lastUp = up.uptimeMillis
            }
        }
    }
}
