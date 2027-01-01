package org.boxtheta.ui.charts

import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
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
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.isMetaPressed
import androidx.compose.ui.input.pointer.isPrimaryPressed
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.pointer.isTertiaryPressed
import androidx.compose.ui.layout.LayoutCoordinates
import org.boxtheta.ui.components.isContextMenuKey
import org.boxtheta.ui.theme.BtPlatform
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/** What the pointer is doing to a stack of charts. */
internal enum class StackDrag { Marker, Range, Move }

/** What the pointer would take hold of where it is. */
internal enum class StackHandle { Marker, RangeStart, RangeEnd }

/**
 * The behaviour of a [ChartStack]: places in pixels and on the axis, what a press, the wheel and a key do to the shared
 * [state], and what is said about it. The composable sets what the application gave before anything calls in.
 */
internal class StackController(val state: ChartState) {
    // Observed by the drawing. An equal value does not replace the one there is, which has its ranges worked out already.
    var plots: List<Plot> by mutableStateOf(emptyList())
    var axis: ChartAxis by mutableStateOf(ChartAxis.linear())
    var findings: List<ChartFinding> by mutableStateOf(emptyList())
    var gaps: List<ChartGap> by mutableStateOf(emptyList())
    var ink: ChartInk? by mutableStateOf(null)
    var enabled: Boolean = true
    var onMarkerMove: ((Double, Boolean) -> Unit)? = null
    var onRangeChosen: ((ClosedFloatingPointRange<Double>?) -> Unit)? = null
    var onOpen: ((Double) -> Unit)? = null
    var onContextMenu: ((Double, Int?, Offset) -> Unit)? = null

    val focus = FocusRequester()
    val columns = ColumnCache()
    var size: Size by mutableStateOf(Size.Zero)

    /** Where the pointer is in this stack; null when it is elsewhere or drags something. */
    var pointer: Offset? by mutableStateOf(null)
        private set
    var handle: StackHandle? by mutableStateOf(null)
        private set
    var drag: StackDrag? by mutableStateOf(null)
        private set
    var announcement: String by mutableStateOf("")

    /** By itself, so that what goes by it is not worked out again for each place the marker goes to. */
    private val hasMarker by derivedStateOf { state.marker != null }

    private var laid: StackLayout? = null
    private var laidFor: List<Any?> = emptyList()

    /** The layout for the size the stack has, worked out anew only when something it goes by has changed. */
    fun layout(size: Size = this.size): StackLayout? {
        val ink = ink ?: return null
        if (plots.isEmpty() || size.width <= 0f || size.height <= 0f) return null
        val key = listOf(size, plots, axis, ink, hasMarker, findings.isNotEmpty())
        laid?.let { if (laidFor == key) return it }
        return StackLayout.of(size, plots, axis, ink, hasMarker, findings.isNotEmpty()).also {
            laid = it
            laidFor = key
            columns.retain(plots.flatMap { p -> p.series.map { s -> s.data } })
        }
    }

    // Places on the axis.

    private val visible get() = state.visible
    private val span get() = visible.endInclusive - visible.start

    /** What one column of pixels is on the axis. */
    fun columnWidth(l: StackLayout): Double = span / l.columns

    fun x(l: StackLayout, at: Double): Float = l.left + ((at - visible.start) / span * l.columns).toFloat()

    private fun column(l: StackLayout, px: Float): Int = floor(px - l.left).toInt().coerceIn(0, l.columns - 1)

    /**
     * The places of a table, when tables are all that is shown: what is pointed at is then one of them, so that the
     * values shown are the table's own. Null when values lie at even steps.
     */
    private val tablePlaces: Places? get() = placesFor.let { (of, places) -> if (of === plots) places else findPlaces().also { placesFor = plots to it } }
    private var placesFor: Pair<List<Plot>?, Places?> = null to null

    private class Places(val at: DoubleArray) {
        /** Places behind the point that they have themselves: 812.5 is not 813. */
        val decimals: Int by lazy { at.asList().let { all -> ChartNumbers.decimalsOf(all, all.zipWithNext { a, b -> b - a }.minOrNull() ?: abs(all[0])) } }
    }

    private fun findPlaces(): Places? {
        val tables = plots.flatMap { it.series }.map { it.data as? SeriesData.Table ?: return null }
        val all = tables.map { it.x }.distinct().singleOrNull() ?: java.util.TreeSet<Double>().also { set -> tables.forEach { t -> t.x.forEach(set::add) } }.toDoubleArray()
        return if (all.isEmpty()) null else Places(all)
    }

    /** The first and the last place with a value, for Home and End: a value at even steps holds until the end of the axis, which has none of its own. */
    private val firstPlace: Double get() = settle(places { it.first }?.min() ?: state.extent.start)
    private val lastPlace: Double get() = settle(places { it.last }?.max() ?: state.extent.endInclusive)

    /** The last place that has a value once all are worked out: as far as the arrows go. */
    private val furthest: Double get() = settle(places { it.furthest }?.max() ?: state.extent.endInclusive)

    /** [of] each series that has any; null when the whole axis counts: of addresses all are places, and a source may not say. */
    private fun places(of: (SeriesData) -> Double?): List<Double>? {
        val all = plots.flatMap { it.series }.map { it.data }
        if (axis.kind == ChartAxis.Kind.Address || all.any { it is SeriesData.Source && it.extent == null }) return null
        return all.mapNotNull(of).ifEmpty { null }
    }

    /** [at] as a place that can be pointed at: one of a table's, a whole address, or itself. */
    fun settle(at: Double): Double {
        val e = state.extent
        tablePlaces?.at?.let { places ->
            val i = places.binarySearch(at).let { if (it >= 0) return places[it] else -it - 1 }
            return when {
                i == 0 -> places[0]
                i == places.size -> places.last()
                at - places[i - 1] <= places[i] - at -> places[i - 1]
                else -> places[i]
            }
        }
        val within = at.coerceIn(e.start, e.endInclusive)
        // The end of an extent of addresses is the first one that is no longer there.
        return if (axis.kind == ChartAxis.Kind.Address) floor(within).coerceIn(e.start, max(e.start, ceil(e.endInclusive) - 1)) else within
    }

    /** The place under [px]: the beginning of its column, whose values are the ones that are drawn there. */
    fun placeAt(l: StackLayout, px: Float): Double =
        settle(if (tablePlaces != null) visible.start + (px - l.left) / l.columns * span else visible.start + column(l, px) * columnWidth(l))

    /** All that the column under [px] stands for: to its end, or to the last address in it. */
    private fun placesAt(l: StackLayout, px: Float): ClosedFloatingPointRange<Double> {
        val from = placeAt(l, px)
        if (tablePlaces != null) return from..from
        val after = visible.start + (column(l, px) + 1) * columnWidth(l)
        return from..max(from, settle(if (axis.kind == ChartAxis.Kind.Address) ceil(after) - 1 else after))
    }

    /** From [begin] to the column under [px], on whichever side of it that is: both are in the range. */
    private fun rangeTo(l: StackLayout, begin: ClosedFloatingPointRange<Double>, px: Float): ClosedFloatingPointRange<Double> {
        val at = placesAt(l, px)
        return if (at.start < begin.start) at.start..begin.endInclusive else begin.start..max(begin.endInclusive, at.endInclusive)
    }

    fun value(l: StackLayout, series: ChartSeries, at: Double): Double = series.data.valueAt(at, columnWidth(l))

    /** The finding the pointer is at: a line near it, or else the shortest band it is in. */
    fun findingAt(l: StackLayout, p: Offset): ChartFinding? {
        val reach = ink!!.px(ChartSpec.FindingReach)
        findings.filter { it.to == null }.minByOrNull { abs(x(l, it.at) - p.x) }?.let { if (abs(x(l, it.at) - p.x) <= reach) return it }
        return findings.filter { it.to != null && p.x in x(l, it.at)..x(l, it.to) }.minByOrNull { it.to!! - it.at }
    }

    // The pointer.

    fun point(at: Offset?) {
        val l = layout()
        val over = at?.takeIf { enabled && l != null && l.over(it) }
        pointer = over
        state.pointed = over?.let { placeAt(l!!, it.x) }
        handle = over?.let { handleAt(l!!, it) }
    }

    private fun handleAt(l: StackLayout, p: Offset): StackHandle? {
        val ink = ink ?: return null
        state.marker?.let { if (abs(x(l, it) - p.x) <= ink.px(ChartSpec.MarkerReach)) return StackHandle.Marker }
        val r = state.range ?: return null
        val reach = ink.px(ChartSpec.EdgeReach)
        return when {
            abs(x(l, r.start) - p.x) <= reach -> StackHandle.RangeStart
            abs(x(l, r.endInclusive) - p.x) <= reach -> StackHandle.RangeEnd
            else -> null
        }
    }

    /** The wheel: along the axis, or with Ctrl or Cmd closer to the pointer. A chart that shows everything leaves it to the page around it. */
    fun wheel(e: PointerEvent) {
        val change = e.changes.firstOrNull() ?: return
        val d = change.scrollDelta
        val l = layout() ?: return
        if (d == Offset.Zero || change.isConsumed) return
        val mods = e.keyboardModifiers
        if (mods.isCtrlPressed || mods.isMetaPressed) {
            state.zoomBy(2.0.pow(-d.y * ChartSpec.ZOOM_WHEEL_PER_UNIT), visible.start + ((change.position.x - l.left) / l.columns).coerceIn(0f, 1f) * span)
        } else {
            if (!state.zoomed) return
            val along = if (abs(d.x) > abs(d.y)) d.x else d.y
            state.moveBy(along * ink!!.px(ChartSpec.ScrollPerUnit) / l.columns * span)
        }
        change.consume()
        point(change.position)
    }

    private var gesture = 0
    private var undo: () -> Unit = {}
    private var lastClick = Long.MIN_VALUE / 2
    private var lastClickAt = Offset.Zero

    /** One press until its release. */
    suspend fun AwaitPointerEventScope.press(down: PointerEvent) {
        val first = down.changes.first()
        val l = layout() ?: return
        if (first.isConsumed || !l.over(first.position)) return
        if (down.buttons.isSecondaryPressed) return openMenu(l, first)
        val touch = first.type == PointerType.Touch || first.type == PointerType.Stylus
        val along = down.buttons.isTertiaryPressed
        fun up(e: PointerEvent) = !touch && !(if (along) e.buttons.isTertiaryPressed else e.buttons.isPrimaryPressed)
        if (!along && !down.buttons.isPrimaryPressed && !touch) return
        runCatching { focus.requestFocus() }
        first.consume()
        val token = ++gesture
        val start = first.position
        val held = handleAt(l, start)
        // A drag from one end of the range moves that end, and the other one stays: where it is on the axis, which may be out of sight.
        val begin = when (held) {
            StackHandle.RangeStart -> state.range!!.endInclusive.let { it..it }
            StackHandle.RangeEnd -> state.range!!.start.let { it..it }
            else -> placesAt(l, start.x)
        }
        val slop = ink!!.px(ChartSpec.DragSlop)
        val extend = down.keyboardModifiers.isShiftPressed
        var last = start
        while (true) {
            val e = awaitPointerEvent()
            if (gesture != token) {
                e.changes.forEach { it.consume() }
                if (e.changes.none { it.pressed }) return
                continue
            }
            if (e.changes.count { it.pressed } >= 2) {
                if (drag != StackDrag.Move) {
                    if (drag != null) undo()
                    drag = StackDrag.Move
                    point(null)
                }
                val zoom = e.calculateZoom()
                val centre = e.calculateCentroid(useCurrent = true)
                if (zoom != 1f && centre != Offset.Unspecified) state.zoomBy(zoom.toDouble(), visible.start + ((centre.x - l.left) / l.columns).coerceIn(0f, 1f) * span)
                state.moveBy(-e.calculatePan().x / l.columns * span)
                e.changes.forEach { it.consume() }
                continue
            }
            val change = e.changes.firstOrNull { it.id == first.id } ?: e.changes.first()
            val at = change.position
            // Another button may be pressed and let go meanwhile.
            if (!change.pressed || up(e)) {
                change.consume()
                if (drag == null) {
                    if (!along) click(l, at, extend, change.uptimeMillis, viewConfiguration.doubleTapTimeoutMillis, slop)
                } else release()
                if (!touch) point(at)
                return
            }
            if (drag == null && (at - start).getDistance() > slop) begin(if (along) StackDrag.Move else if (held == StackHandle.Marker) StackDrag.Marker else StackDrag.Range)
            when (drag) {
                StackDrag.Marker -> moveMarker(placeAt(l, at.x), dragging = true)
                StackDrag.Range -> state.range = rangeTo(l, begin, at.x)
                StackDrag.Move -> state.moveBy(-(at.x - last.x) / l.columns * span)
                null -> {}
            }
            last = at
            change.consume()
        }
    }

    private fun begin(what: StackDrag) {
        val marker = state.marker
        val range = state.range
        val view = state.visible
        undo = {
            when (what) {
                StackDrag.Marker -> marker?.let { moveMarker(it, dragging = false) }
                StackDrag.Range -> state.range = range
                StackDrag.Move -> state.visible = view
            }
        }
        anchor = null
        drag = what
        pointer = null
        state.pointed = null
    }

    private fun release() {
        when (drag) {
            StackDrag.Marker -> state.marker?.let { moveMarker(it, dragging = false) }
            StackDrag.Range -> rangeChosen()
            else -> {}
        }
        drag = null
        undo = {}
    }

    /** The chart goes, or is not for use any more: a drag ends where it is, and nothing is pointed at. */
    fun leave() {
        if (drag != null) {
            gesture++
            release()
        }
        if (pointer != null) point(null)
        handle = null
    }

    /** Where the chart is in its window, for the place of a menu. */
    var coordinates: LayoutCoordinates? = null

    private fun openMenu(l: StackLayout, press: PointerInputChange) {
        val open = onContextMenu ?: return
        press.consume()
        runCatching { focus.requestFocus() }
        open(placeAt(l, press.position.x), l.plotAt(press.position).takeIf { it >= 0 }, inWindow(press.position))
    }

    private fun inWindow(at: Offset): Offset = coordinates?.takeIf { it.isAttached }?.localToWindow(at) ?: at

    private fun cancel() {
        gesture++
        undo()
        undo = {}
        drag = null
    }

    private fun click(l: StackLayout, at: Offset, extend: Boolean, time: Long, timeout: Long, slop: Float) {
        val place = placeAt(l, at.x)
        val twice = time - lastClick <= timeout && (at - lastClickAt).getDistance() <= 2 * slop
        lastClick = if (twice) Long.MIN_VALUE / 2 else time
        lastClickAt = at
        val range = state.range
        anchor = null
        when {
            twice -> {
                if (range != null && range.start < range.endInclusive && place in range) state.visible = range else state.showAll()
                sayVisible()
            }
            extend && state.marker != null -> {
                val from = state.marker!!
                state.range = min(from, place)..max(from, place)
                rangeChosen()
            }
            else -> {
                // A click in the range keeps it: the second one of a double-click zooms to it.
                if (range != null && place !in range) clearRange()
                moveMarker(place, dragging = false)
            }
        }
    }

    // The marker and the range.

    private fun moveMarker(to: Double, dragging: Boolean) {
        if (to == state.marker && dragging) return
        state.marker = to
        onMarkerMove?.invoke(to, dragging)
    }

    private fun rangeChosen() {
        val r = state.range
        onRangeChosen?.invoke(r)
        if (r != null) say(Texts.charts.spoken.range(from = text(r.start), to = text(r.endInclusive)))
    }

    private fun clearRange() {
        if (state.range == null) return
        state.range = null
        onRangeChosen?.invoke(null)
        say(Texts.charts.spoken.rangeCleared)
    }

    // The keyboard.

    /**
     * Where a range began that is being chosen with Shift and the arrows: [from], as long as the marker is where the last
     * key left it and the range still holds both. The application may have made more of it, whole blocks for example; when
     * it or the pointer has put them elsewhere, another range begins.
     */
    private class Anchor(val from: Double, val marker: Double)
    private var anchor: Anchor? = null
    private val begun: Double? get() = anchor?.takeIf { a -> a.marker == state.marker && state.range?.let { a.from in it && a.marker in it } == true }?.from
    private val onWindows = System.getProperty("os.name").startsWith("Windows")

    fun key(e: KeyEvent): Boolean {
        if (!enabled || e.type != KeyEventType.KeyDown) return false
        // Windows reports AltGr as Ctrl with Alt; no key here goes with Alt.
        if (e.isAltPressed || (onWindows && e.isCtrlPressed && e.isAltPressed)) return false
        val primary = if (BtPlatform.isMac) e.isMetaPressed else e.isCtrlPressed
        val l = layout() ?: return false
        if (e.key == Key.Escape) {
            if (drag != null) cancel() else if (state.range != null) clearRange() else return false
            return true
        }
        when {
            e.key == Key.DirectionRight && primary -> nextFinding(1)
            e.key == Key.DirectionLeft && primary -> nextFinding(-1)
            primary || e.isCtrlPressed || e.isMetaPressed -> return false
            e.key == Key.DirectionRight -> step(l, 1, e.isShiftPressed)
            e.key == Key.DirectionLeft -> step(l, -1, e.isShiftPressed)
            e.isContextMenuKey && onContextMenu != null ->
                onContextMenu?.invoke(settle(here), null, inWindow(Offset(x(l, here).coerceIn(l.left, l.left + l.columns), l.boxes.first().top)))
            e.key == Key.PageDown -> page(l, 1, e.isShiftPressed)
            e.key == Key.PageUp -> page(l, -1, e.isShiftPressed)
            e.key == Key.MoveHome -> go(firstPlace, e.isShiftPressed)
            e.key == Key.MoveEnd -> go(lastPlace, e.isShiftPressed)
            e.key == Key.Equals || e.key == Key.Plus || e.key == Key.NumPadAdd -> zoom(ChartSpec.ZOOM_KEY_FACTOR)
            e.key == Key.Minus || e.key == Key.NumPadSubtract -> zoom(1 / ChartSpec.ZOOM_KEY_FACTOR)
            e.key == Key.Zero || e.key == Key.NumPad0 -> {
                state.showAll()
                sayVisible()
            }
            e.key == Key.Enter || e.key == Key.NumPadEnter -> {
                val open = onOpen ?: return false
                open(state.marker ?: return false)
            }
            else -> return false
        }
        return true
    }

    /** The marker's place, or the middle of what is visible as long as there is none. */
    private val here: Double get() = state.marker ?: (visible.start + span / 2)

    /** The next place there is: a table's next, or the next column of pixels or the next value, whichever is further. */
    private fun step(l: StackLayout, by: Int, range: Boolean) {
        val from = here
        if (state.marker == null) return go(from, range)
        val places = tablePlaces?.at
        if (places != null) {
            val i = places.binarySearch(from)
            val next = if (i >= 0) i + by else if (by > 0) -i - 1 else -i - 2
            return go(places[next.coerceIn(0, places.lastIndex)], range)
        }
        val apart = plots.flatMap { it.series }.mapNotNull { s -> (s.data as? SeriesData.Even)?.step ?: (s.data as? SeriesData.Source)?.step }.minOrNull() ?: 0.0
        val stepBy = max(columnWidth(l), apart).let { if (axis.kind == ChartAxis.Kind.Address) max(1.0, it) else it }
        go(from + by * stepBy, range)
    }

    /** By a tenth of what is visible, or to the next place of a table that has none so near. */
    private fun page(l: StackLayout, by: Int, range: Boolean) {
        val to = here + by * span * ChartSpec.PAGE
        if (state.marker != null && settle(to) == settle(here)) step(l, by, range) else go(to, range)
    }

    private fun go(to: Double, range: Boolean) {
        val from = here
        // The pointer may have put the marker further on, and then an arrow to the right does not bring it back.
        val place = min(settle(to), max(from, furthest))
        if (range) {
            val begin = begun ?: from
            state.range = min(begin, place)..max(begin, place)
            anchor = Anchor(begin, place)
        }
        moveMarker(place, dragging = false)
        state.reveal(place)
        if (range) rangeChosen()
    }

    private fun nextFinding(by: Int) {
        val at = here
        val sorted = findings.sortedBy { it.at }
        val next = if (by > 0) sorted.firstOrNull { settle(it.at) > at } else sorted.lastOrNull { settle(it.at) < at }
        if (next == null) return say(Texts.charts.spoken.noFinding)
        val place = settle(next.at)
        moveMarker(place, dragging = false)
        state.reveal(place)
        say(Texts.charts.spoken.finding(name = next.name, place = text(next.at)))
    }

    private fun zoom(factor: Double) {
        val m = state.marker?.takeIf { it in visible }
        if (m == null) state.zoomBy(factor) else state.zoomBy(factor, m)
        sayVisible()
    }

    // What is said.

    /** The axis as a whole: its addresses have the digits of the last one, however close one looks. */
    private val scale: AxisScale get() = AxisScale(axis, state.extent.start, state.extent.endInclusive)

    /** [at] in words: exact to a column of pixels, so more so the closer one looks. A table's places are given in full. */
    fun text(at: Double): String {
        val l = layout()
        if (axis.kind == ChartAxis.Kind.Address || l == null) return scale.text(at)
        tablePlaces?.let { return scale.text(at, it.decimals, fixed = false) }
        return scale.text(at, ChartNumbers.decimalsBelow(columnWidth(l) * (ink?.density?.density ?: 1f)))
    }

    fun textWithUnit(at: Double): String = ChartNumbers.withUnit(text(at), axis.unit)

    private fun sayVisible() = say(Texts.charts.spoken.visible(from = text(visible.start), to = text(visible.endInclusive)))

    /** The marker's place at an announcement of another kind, which the marker's coming to rest there does not replace. */
    private var saidAt: Double? = null
    private var ofMarker = false

    private fun say(what: String) {
        announcement = what
        saidAt = state.marker
        ofMarker = false
    }

    /** The marker has rested at [at] for a moment. */
    fun rested(at: Double?) {
        if (at == null || at != saidAt) {
            announcement = atMarker().orEmpty()
            ofMarker = at != null
        }
        saidAt = null
    }

    /** There are other values: of the marker's the new ones are said, and what was said of a view or a range is over. */
    fun valuesChanged() {
        announcement = if (ofMarker) atMarker().orEmpty() else ""
    }

    /** The marker's place and every value there. */
    fun atMarker(): String? {
        val m = state.marker ?: return null
        val l = layout() ?: return null
        val values = plots.flatMap { p ->
            p.series.map { s ->
                val v = value(l, s, m)
                if (v.isNaN()) Texts.charts.spoken.noValue(name = s.name) else Texts.charts.spoken.value(name = s.name, value = p.withUnit(s, v))
            }
        }
        return Texts.charts.spoken.at(place = textWithUnit(m), values = values.joined())
    }

    /** What the charts show in all: titles, ends of the axis, the lowest and the highest value of each line, the findings. */
    fun summary(): String {
        val parts = mutableListOf(Texts.charts.spoken.extent(from = scale.text(state.extent.start, fixed = false), to = scale.text(state.extent.endInclusive, fixed = false)))
        for (p in plots) for (s in p.series) {
            val b = s.data.bounds ?: continue
            parts += Texts.charts.spoken.series(name = s.name, low = p.withUnit(s, b.start), high = p.withUnit(s, b.endInclusive))
        }
        if (findings.isNotEmpty()) parts += Texts.charts.counts.findings(findings.size)
        return parts.joinToString(Texts.charts.sentences)
    }
}
