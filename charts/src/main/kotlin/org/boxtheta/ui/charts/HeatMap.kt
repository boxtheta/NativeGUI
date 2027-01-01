package org.boxtheta.ui.charts

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.components.isContextMenuKey
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btFocusRingVisible
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A cell of a [HeatMap], counted from 0: columns from the left, rows from the top. */
@Immutable
public data class ChartCell(val column: Int, val row: Int)

/**
 * A table with two axes, each cell in a shade of its value: a map of an engine's control unit, or how often each byte
 * follows each other one. It fills the size it is given. The values stand in the cells as long as they fit; without them
 * the box at the pointer says them.
 *
 * ```
 * HeatMap("Ignition advance", ChartBins.named(speeds, "Engine speed", "rpm"), ChartBins.named(loads, "Load", "%"), values, unit = "°")
 * ```
 *
 * [values] has the first row from the left, then the second one: `values[row * columns + column]`. NaN, or anything
 * infinite, is an empty cell. They are told apart by which array they are, not by what is in it: for other values pass
 * another one.
 * The shades go from the lowest to the highest value, or over [range]; what lies outside of it has the shade of its end.
 * [selected] is the cell the application shows as chosen, [onSelect] is called with another one, or null, and [onOpen] is
 * for Enter and a double-click. [onContextMenu] gets a cell and the window position (px) of a secondary click on it, or of
 * the context-menu key and Shift+F10. README.md of this module has all of the pointer and the keyboard.
 */
@Composable
public fun HeatMap(
    title: String,
    columns: ChartBins,
    rows: ChartBins,
    values: DoubleArray,
    modifier: Modifier = Modifier,
    unit: String? = null,
    range: ClosedFloatingPointRange<Double>? = null,
    format: ((Double) -> String)? = null,
    selected: ChartCell? = null,
    onSelect: ((ChartCell?) -> Unit)? = null,
    onOpen: ((ChartCell) -> Unit)? = null,
    onContextMenu: ((cell: ChartCell, position: Offset) -> Unit)? = null,
    label: String? = null,
    status: ChartStatus = ChartStatus.Ready,
    emptyText: String? = null,
    enabled: Boolean = true,
) {
    if (status is ChartStatus.Failed) return ChartFailed(status, modifier)
    val ink = rememberChartInk()
    val ctl = remember { CellController() }
    // Only written here, never read in this composable: see ChartStack.
    ctl.ink = ink
    ctl.cells = Cells.of(title, columns, rows, values, unit, range, format)
    ctl.working = (status as? ChartStatus.Working)?.text
    ctl.onSelect = onSelect
    ctl.onOpen = onOpen
    ctl.onContextMenu = onContextMenu
    ctl.show(selected)
    ctl.enabled = enabled
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    ctl.showCursor = btFocusRingVisible(focused)
    // Not while something is pointed at that is not there any more, nor in the middle of a drag.
    DisposableEffect(ctl, enabled) { onDispose { ctl.leave() } }

    Box(
        modifier
            .btProbe("bt-chart")
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .btFocusRing(focused)
            .onSizeChanged { ctl.size = Size(it.width.toFloat(), it.height.toFloat()) }
            .onGloballyPositioned { ctl.coordinates = it }
            .semantics {
                contentDescription = label ?: title
                stateDescription = ctl.announcement.ifEmpty { ctl.summary() }
                liveRegion = LiveRegionMode.Polite
                if (!enabled) disabled()
            }
            .focusRequester(ctl.focus)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { ctl.key(it) }
            .focusable(enabled, source)
            .pointerInput(ctl, enabled) { if (enabled) choosing(ctl) },
    ) {
        Spacer(Modifier.fillMaxSize().graphicsLayer().drawBehind { drawCells(ctl, rtl) })
        Spacer(Modifier.fillMaxSize().drawBehind { drawCellsOverlay(ctl) })
        CellsEmpty(ctl, emptyText)
        CellBox(ctl)
    }
}

/** The data of a [HeatMap]. The values are compared by identity: another array is other data. */
internal data class Cells(
    val title: String, val columns: ChartBins, val rows: ChartBins, val across: Int, val down: Int,
    val values: DoubleArray, val unit: String?, val range: ClosedFloatingPointRange<Double>?, val format: ((Double) -> String)?,
) {
    val heading: String get() = title.uppercase().let { t -> unit?.let { Texts.charts.titled(title = t, unit = it) } ?: t }
    val low: Double by lazy { values.filter { it.isFinite() }.minOrNull() ?: Double.NaN }
    val high: Double by lazy { values.filter { it.isFinite() }.maxOrNull() ?: Double.NaN }

    /** From the round number below the lowest value to the one above the highest, not from 0: the shades are to differ. */
    val scale: AxisScale by lazy {
        val axis = ChartAxis.linear(range, format = format)
        when {
            range != null -> AxisScale(axis, range.start, range.endInclusive)
            low.isNaN() -> AxisScale(axis, 0.0, 1.0)
            // Of equal values, as much around them as they are themselves: 0.003 is not to be written as 0.00.
            low == high -> (if (low == 0.0) 1.0 else abs(low) / 2).let { AxisScale(axis, low - it, high + it) }
            else -> ChartNumbers.roundStep(high - low, SCALE_PIECES).let { AxisScale(axis, floor(low / it + 1e-9) * it, ceil(high / it - 1e-9) * it) }
        }
    }

    /** The value in a cell, NaN without one: something infinite is none either. */
    fun at(column: Int, row: Int): Double = values[row * across + column].let { if (it.isFinite()) it else Double.NaN }
    fun text(v: Double): String = if (v.isNaN()) ChartNumbers.DASH else scale.text(v)
    fun withUnit(v: Double): String = if (v.isNaN()) text(v) else ChartNumbers.withUnit(text(v), unit)
    fun place(cell: ChartCell): String = listOf(columns.name(cell.column, across), rows.name(cell.row, down)).joined()

    override fun equals(other: Any?): Boolean = other is Cells && title == other.title && columns == other.columns && rows == other.rows &&
        values === other.values && unit == other.unit && range == other.range && format == other.format
    override fun hashCode(): Int = System.identityHashCode(values)

    companion object {
        private const val SCALE_PIECES = 5

        fun of(title: String, columns: ChartBins, rows: ChartBins, values: DoubleArray, unit: String?, range: ClosedFloatingPointRange<Double>?, format: ((Double) -> String)?): Cells {
            require(range == null || range.start < range.endInclusive) { "shades need a range of some length, not $range" }
            // One of them may be parts of a range, whose number the values give.
            val across = columns.count ?: rows.count?.takeIf { it > 0 }?.let { values.size / it }
            val down = rows.count ?: across?.takeIf { it > 0 }?.let { values.size / it }
            require(across != null && down != null) { "neither the columns nor the rows say how many there are" }
            require(across * down == values.size) { "${values.size} values for $across columns and $down rows" }
            return Cells(title, columns, rows, across, down, values, unit, range, format)
        }
    }
}

/** Where everything of a [HeatMap] is, in pixels. */
internal class CellLayout(val left: Float, val right: Float, val top: Float, val bottom: Float, val across: Int, val down: Int, val texts: Boolean, val gap: Float) {
    val width: Float = (right - left) / across
    val height: Float = (bottom - top) / down

    /** On whole pixels, so that no seam between two cells is wider than another. */
    fun x(column: Int): Float = (left + column * width).roundToInt().toFloat()
    fun y(row: Int): Float = (top + row * height).roundToInt().toFloat()
    fun area(c: ChartCell): Rect = Rect(x(c.column), y(c.row), max(x(c.column + 1) - gap, x(c.column) + 1), max(y(c.row + 1) - gap, y(c.row) + 1))
    fun cellAt(p: Offset): ChartCell? = if (p.x < left || p.x >= right || p.y < top || p.y >= bottom) null
    else ChartCell(floor((p.x - left) / width).toInt().coerceIn(0, across - 1), floor((p.y - top) / height).toInt().coerceIn(0, down - 1))
}

/** What a [HeatMap] does with the pointer and the keys, and what it says. */
internal class CellController : Choosing() {
    var cells: Cells by mutableStateOf(NONE)
    var ink: ChartInk? by mutableStateOf(null)
    var selected: ChartCell? by mutableStateOf(null)
        private set
    var working: String? by mutableStateOf(null)
    var showCursor: Boolean by mutableStateOf(false)
    var size: Size by mutableStateOf(Size.Zero)
    var enabled = true
    var onSelect: ((ChartCell?) -> Unit)? = null
    var onOpen: ((ChartCell) -> Unit)? = null
    var onContextMenu: ((ChartCell, Offset) -> Unit)? = null
    private var pointer: Offset? by mutableStateOf(null)
    private var cursor: ChartCell? by mutableStateOf(null)

    private val told = Told<ChartCell>()

    /** The application shows [cell] as chosen. When that is its own choice, the keyboard goes on from there. */
    fun show(cell: ChartCell?) {
        if (cell == selected) return
        selected = cell
        if (onSelect == null || told.answeredBy(cell)) return
        spoken = null
        words = ""
        if (cell != null) cursor = cell
    }

    private fun tell(cell: ChartCell?) {
        val on = onSelect ?: return
        told.add(cell)
        on(cell)
    }

    private fun clear() {
        tell(null)
        spoken = null
        words = Texts.charts.spoken.choiceCleared
    }

    private var laid: CellLayout? = null
    private var laidFor: List<Any?> = emptyList()

    fun layout(size: Size = this.size): CellLayout? {
        val ink = ink ?: return null
        val t = cells
        if (size.width <= 0f || size.height <= 0f || t.values.isEmpty()) return null
        val key = listOf(size, t, ink)
        laid?.let { if (laidFor == key) return it }
        val px = ink::px
        val head = px(ChartSpec.HeadLine) + if (t.rows.fullTitle != null) px(ChartSpec.HeadLine) else 0f
        val top = head + px(ChartSpec.HeadGap)
        val bottom = max(top + 1, size.height - px(ChartSpec.AxisLabels) - if (t.columns.fullTitle != null) px(ChartSpec.AxisTitle) else 0f)
        val names = t.rows.steps(t.down, max(1, ((bottom - top) / px(ChartSpec.RowLabel)).toInt())).maxOfOrNull { ink.width(it.second, ink.tick) } ?: 0f
        val left = floor(names + px(ChartSpec.LabelGap))
        val scale = px(ChartSpec.ScaleRoom) + px(ChartSpec.ScaleWidth) + px(ChartSpec.TickLength) + (scaleSteps(t, top, bottom, ink).maxOfOrNull { ink.width(it.text, ink.tick) } ?: 0f)
        val right = max(left + 1, size.width - scale)
        val width = (right - left) / t.across
        val height = (bottom - top) / t.down
        val gap = if (min(width, height) >= px(ChartSpec.CellGapFrom)) ink.hair else 0f
        // All values are in their cells or none: a table with some of its numbers would be read wrongly.
        val texts = height >= px(ChartSpec.CellText) && width >= px(ChartSpec.CellText) && t.values.maxOf { ink.width(t.text(if (it.isFinite()) it else Double.NaN), ink.tick) } + 6 * ink.hair <= width
        return CellLayout(left, right, top, bottom, t.across, t.down, texts, gap).also { laid = it; laidFor = key }
    }

    /** The cell that is pointed at, or that the keyboard is at. */
    val current: ChartCell? get() = pointer?.let { layout()?.cellAt(it) } ?: cursor?.takeIf { showCursor && there(it) }

    /** The table may have got smaller since a cell was chosen or gone to. */
    private fun there(c: ChartCell): Boolean = c.column in 0 until cells.across && c.row in 0 until cells.down

    /** What is chosen, if there is such a cell. */
    val chosen: ChartCell? get() = selected?.takeIf(::there)

    // The pointer.

    override val dragsChoose: Boolean get() = false
    override fun point(at: Offset?) { pointer = at?.takeIf { layout()?.cellAt(it) != null } }
    override fun canPress(at: Offset): Boolean = layout()?.cellAt(at) != null
    override fun press(at: Offset, extend: Boolean) {}
    override fun dragTo(at: Offset) {}
    override fun dragged() {}
    override fun cancel() {}

    override fun click(at: Offset, extend: Boolean, twice: Boolean) {
        val cell = layout()?.cellAt(at) ?: return
        cursor = cell
        if (twice) {
            if (selected != cell) tell(cell)
            spoken = cell
            onOpen?.invoke(cell)
        } else if (selected == cell && onSelect != null) clear()
        else {
            tell(cell)
            spoken = cell
        }
    }

    override fun menu(at: Offset): Boolean {
        val open = onContextMenu ?: return false
        open(layout()?.cellAt(at) ?: return false, inWindow(at))
        return true
    }

    private fun menu(cell: ChartCell): Boolean {
        val open = onContextMenu ?: return false
        open(cell, inWindow((layout() ?: return false).area(cell).bottomLeft))
        return true
    }

    // The keyboard.

    fun key(e: KeyEvent): Boolean {
        if (!enabled || e.type != KeyEventType.KeyDown || e.isAltPressed || e.isCtrlPressed || e.isMetaPressed || cells.values.isEmpty()) return false
        val at = cursor?.takeIf(::there) ?: chosen
        fun by(columns: Int, rows: Int) = go(at?.let { ChartCell(it.column + columns, it.row + rows) } ?: ChartCell(0, 0))
        if (e.isContextMenuKey) return menu(at ?: ChartCell(0, 0))
        when (e.key) {
            Key.DirectionRight -> by(1, 0)
            Key.DirectionLeft -> by(-1, 0)
            Key.DirectionDown -> by(0, 1)
            Key.DirectionUp -> by(0, -1)
            Key.MoveHome -> go(ChartCell(0, at?.row ?: 0))
            Key.MoveEnd -> go(ChartCell(cells.across - 1, at?.row ?: 0))
            Key.PageUp -> go(ChartCell(at?.column ?: 0, 0))
            Key.PageDown -> go(ChartCell(at?.column ?: 0, cells.down - 1))
            Key.Enter, Key.NumPadEnter -> (onOpen ?: return false)(at ?: return false)
            Key.Escape -> {
                if (selected == null || onSelect == null) return false
                clear()
            }
            else -> return false
        }
        return true
    }

    private fun go(to: ChartCell) {
        val cell = ChartCell(to.column.coerceIn(0, cells.across - 1), to.row.coerceIn(0, cells.down - 1))
        cursor = cell
        if (cell != selected) tell(cell)
        spoken = cell
    }

    // What is said.

    /** The cell that was spoken of last, or other [words]. Of a cell it is worked out anew, so it keeps up with its value. */
    private var spoken: ChartCell? by mutableStateOf(null)
    private var words: String by mutableStateOf("")
    val announcement: String get() = spoken?.let { if (there(it)) describe(it) else "" } ?: words

    private fun describe(c: ChartCell): String {
        val v = cells.at(c.column, c.row)
        return Texts.charts.spoken.at(place = cells.place(c), values = if (v.isNaN()) Texts.charts.spoken.emptyCell else cells.withUnit(v))
    }

    fun summary(): String {
        val t = cells
        if (t.high.isNaN()) return Texts.charts.noData
        fun axis(b: ChartBins, n: Int): String {
            val from = b.name(0, n)
            val to = b.name(n - 1, n)
            return b.title?.let { Texts.charts.spoken.series(name = it, low = from, high = to) } ?: Texts.charts.spoken.extent(from = from, to = to)
        }
        val top = t.values.indices.maxBy { t.values[it].let { v -> if (v.isFinite()) v else Double.NEGATIVE_INFINITY } }
        val values = Texts.charts.spoken.series(name = t.title, low = t.withUnit(t.low), high = t.withUnit(t.high))
        return listOfNotNull(
            axis(t.columns, t.across), axis(t.rows, t.down), values,
            Texts.charts.spoken.highest(place = describe(ChartCell(top % t.across, top / t.across))),
            chosen?.let { Texts.charts.spoken.selected(what = describe(it)) },
        ).joinToString(Texts.charts.sentences)
    }

    private companion object {
        val NONE = Cells("", ChartBins.named(emptyList()), ChartBins.named(emptyList()), 0, 0, DoubleArray(0), null, null, null)
    }
}

/** The steps of the scale at the side. */
private fun scaleSteps(t: Cells, top: Float, bottom: Float, ink: ChartInk): List<AxisStep> = axisSteps(t.scale, top, bottom, ink)

/** One hue, from the ground of raised surfaces to the signal colour. */
private class Shades(ink: ChartInk, private val scale: AxisScale) {
    private val c = ink.colors
    fun of(v: Double): Color = lerp(c.surfaceRaised, c.signal, scale.place(v).toFloat().coerceIn(0f, 1f))

    /** Whichever of ink and ground is better to read on [ground]. */
    fun on(ground: Color): Color = if (contrast(ground, c.ink) >= contrast(ground, c.surface)) c.ink else c.surface

    private fun contrast(a: Color, b: Color): Float {
        val p = a.luminance() + 0.05f
        val q = b.luminance() + 0.05f
        return max(p, q) / min(p, q)
    }
}

private fun DrawScope.drawCells(ctl: CellController, rtl: Boolean) {
    val l = ctl.layout(size) ?: return
    val ink = ctl.ink ?: return
    val c = ink.colors
    val t = ctl.cells
    val head = min(ink.width(t.heading, ink.label), size.width)
    ink.put(this, t.heading, ink.label, if (rtl) size.width - head else 0f, 0f, color = c.inkMuted, most = size.width)
    // The rows' title stands over their names, where nothing has to be turned to be read: at the left, as they do.
    t.rows.fullTitle?.let { ink.put(this, it, ink.tick, 0f, ink.px(ChartSpec.HeadLine) + 2 * ink.hair, color = c.inkMuted, most = size.width) }

    val shades = Shades(ink, t.scale)
    // No more cells than pixels: of several in one the highest is drawn, so that none is lost.
    val across = min(l.across, max(1, floor(l.right - l.left).toInt()))
    val down = min(l.down, max(1, floor(l.bottom - l.top).toInt()))
    for (r in 0 until down) for (q in 0 until across) {
        val area: Rect
        val v: Double
        if (across == l.across && down == l.down) {
            area = l.area(ChartCell(q, r))
            v = t.at(q, r)
        } else {
            val w = (l.right - l.left) / across
            val h = (l.bottom - l.top) / down
            area = Rect(Offset(l.left + q * w, l.top + r * h), Size(w + 1, h + 1))
            v = highest(t, (q.toLong() * l.across / across).toInt(), ((q + 1L) * l.across / across).toInt(), (r.toLong() * l.down / down).toInt(), ((r + 1L) * l.down / down).toInt())
        }
        if (v.isNaN()) {
            if (l.gap > 0f) drawRect(c.line, area.topLeft + Offset(ink.hair / 2, ink.hair / 2), Size(area.width - ink.hair, area.height - ink.hair), style = Stroke(ink.hair))
            continue
        }
        val ground = shades.of(v)
        drawRect(ground, area.topLeft, area.size)
        if (l.texts) ink.put(this, t.text(v), ink.tick, area.center.x, area.center.y, 0.5f, 0.5f, shades.on(ground))
    }

    // The scale at the side.
    val x = l.right + ink.px(ChartSpec.ScaleRoom)
    val w = ink.px(ChartSpec.ScaleWidth)
    val rows = (l.bottom - l.top).toInt()
    for (y in 0 until rows) drawRect(shades.of(t.scale.value(1.0 - y / rows.toDouble())), Offset(x, l.top + y), Size(w, 1f))
    drawRect(c.line, Offset(x, l.top), Size(w, l.bottom - l.top), style = Stroke(ink.hair))
    var last = Float.POSITIVE_INFINITY
    for (s in scaleSteps(t, l.top, l.bottom, ink)) {
        val h = ink.layout(s.text, ink.tick).size.height
        // Within the height of the cells, unless that is less than a line.
        val highest = l.top + h / 2f - 2 * ink.hair
        val y = s.at.coerceIn(highest, max(highest, l.bottom - h / 2f + 2 * ink.hair))
        if (last - y < h) continue
        ink.put(this, s.text, ink.tick, x + w + ink.px(ChartSpec.TickLength), y, 0f, 0.5f)
        last = y
    }
}

private fun highest(t: Cells, x0: Int, x1: Int, y0: Int, y1: Int): Double {
    var most = Double.NaN
    for (r in y0 until max(y1, y0 + 1)) for (q in x0 until max(x1, x0 + 1)) t.at(q, r).let { if (!it.isNaN() && !(it <= most)) most = it }
    return most
}

private fun DrawScope.drawCellsOverlay(ctl: CellController) {
    val l = ctl.layout(size) ?: return
    val ink = ctl.ink ?: return
    val c = ink.colors
    val t = ctl.cells
    fun frame(cell: ChartCell, width: Float) {
        val a = l.area(cell)
        fun rect(out: Float, color: Color, w: Float) = drawRect(color, a.topLeft - Offset(out, out), Size(a.width + 2 * out, a.height + 2 * out), style = Stroke(w))
        rect(ink.hair / 2, c.surface, width + 2 * ink.hair)
        rect(ink.hair / 2, c.ink, width)
    }
    val chosen = ctl.chosen
    val current = ctl.current
    if (current != null && current != chosen) frame(current, 1.25f * ink.hair)
    chosen?.let { frame(it, ink.px(ChartSpec.MarkerWidth)) }

    // Its names on both axes, on the ground of a marker's place; the others make room.
    val named = current ?: chosen
    val top = l.bottom + 6 * ink.hair
    val bars = BarLayout(l.left, l.right, l.top, l.bottom, emptyList(), l.across)
    fun flag(text: String, middle: Float): AxisText {
        val w = ink.flagWidth(text)
        return AxisText(text, (middle - w / 2).coerceIn(0f, max(0f, size.width - w)), w)
    }
    val column = named?.let { flag(t.columns.short(it.column, l.across), (l.x(it.column) + l.x(it.column + 1)) / 2) }
    val (_, labels) = binTexts(t.columns, bars, size.width, ink, column)
    for (label in labels) ink.put(this, label.text, ink.tick, label.left, top)
    column?.let { ink.flag(this, it.text, it.left, top, c.ink, c.surface) }
    t.columns.fullTitle?.let { ink.put(this, it, ink.tick, (l.left + l.right) / 2, top + 17 * ink.hair, 0.5f, color = c.inkMuted, most = size.width) }

    val line = ink.px(ChartSpec.RowLabel)
    val row = named?.let { (l.y(it.row) + l.y(it.row + 1)) / 2 }
    val end = l.left - ink.px(ChartSpec.LabelGap)
    for ((at, text) in t.rows.steps(l.down, max(1, ((l.bottom - l.top) / line).toInt()))) {
        val y = l.top + (at * l.height).toFloat()
        if (row == null || abs(y - row) >= line) ink.put(this, text, ink.tick, end, y, 1f, 0.5f)
    }
    if (named != null) {
        val text = t.rows.short(named.row, l.down)
        val h = ink.layout(text, ink.tick).size.height
        ink.flag(this, text, max(0f, end - ink.flagWidth(text) + 4 * ink.hair), row!! - h / 2f, c.ink, c.surface)
    }

    ctl.working?.let { note ->
        val w = ink.width(note, ink.name)
        if (ink.width(t.heading, ink.label) + ink.px(ChartSpec.KeyApart) + w <= size.width) ink.put(this, note, ink.name, if (layoutDirection == LayoutDirection.Rtl) 0f else size.width - w, 0f, color = c.ink)
    }
}

@Composable
private fun CellsEmpty(ctl: CellController, text: String?) {
    if (ctl.cells.high.isNaN() && ctl.working == null) ChartEmpty(text ?: Texts.charts.noData, ctl.ink ?: return)
}

/** The box at the pointer, where the cells have no room for their values. */
@Composable
private fun CellBox(ctl: CellController) {
    val cell = ctl.current ?: return
    val l = ctl.layout() ?: return
    if (l.texts) return
    val ink = ctl.ink ?: return
    val t = ctl.cells
    ChartBox(l.area(cell).center, l.top, l.bottom, ink, t.withUnit(t.at(cell.column, cell.row)), listOf(BoxLine("", t.columns.titled(cell.column, l.across)), BoxLine("", t.rows.titled(cell.row, l.down))))
}
