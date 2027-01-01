package org.boxtheta.ui.charts

import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * How often each value occurs, as a bar for each: the 256 values of a byte, or the parts of a range. It fills the size it
 * is given; bars that would be too narrow run together under one outline, and of several in one column of pixels the
 * highest is drawn, so that none is lost.
 *
 * ```
 * Histogram("Byte values", counts, ChartBins.bytes(), y = ChartAxis.logarithmic(), selected = marked, onSelect = { marked = it })
 * ```
 *
 * [y] is linear unless it is given; on a logarithmic one the rare values are seen beside the frequent ones, and those that
 * never occur have no bar. [selected] are the bars the application shows as chosen; [onSelect] is called with others when
 * the user clicks a bar, drags over several or uses the keyboard, and with null when they take the choice back.
 * [onOpen] is for Enter and a double-click on a bar, and [onContextMenu] gets a bar and the window position (px) of a
 * secondary click on it, or of the context-menu key and Shift+F10. README.md of this module has all of the pointer and the
 * keyboard. [counts] are told apart by which array they are, not by what is in it: for other counts pass another one.
 */
@Composable
public fun Histogram(
    title: String,
    counts: LongArray,
    bins: ChartBins,
    modifier: Modifier = Modifier,
    y: ChartAxis = ChartAxis.linear(),
    selected: IntRange? = null,
    onSelect: ((IntRange?) -> Unit)? = null,
    onOpen: ((Int) -> Unit)? = null,
    onContextMenu: ((bar: Int, position: Offset) -> Unit)? = null,
    label: String? = null,
    color: ChartColor = ChartColor.Series1,
    status: ChartStatus = ChartStatus.Ready,
    emptyText: String? = null,
    enabled: Boolean = true,
) {
    require(bins.count == null || bins.count == counts.size) { "${counts.size} bars for ${bins.count} values" }
    if (status is ChartStatus.Failed) return ChartFailed(status, modifier)
    val ink = rememberChartInk()
    val ctl = remember { BarController() }
    // Only written here, never read in this composable: see ChartStack.
    ctl.ink = ink
    ctl.bars = Bars(title, counts, bins, y, color)
    ctl.working = (status as? ChartStatus.Working)?.text
    ctl.onSelect = onSelect
    ctl.onOpen = onOpen
    ctl.onContextMenu = onContextMenu
    ctl.show(selected?.takeIf { counts.isNotEmpty() && it.last >= 0 && it.first <= counts.lastIndex && !it.isEmpty() }?.let { max(it.first, 0)..min(it.last, counts.lastIndex) })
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
        Spacer(Modifier.fillMaxSize().graphicsLayer().drawBehind { drawBars(ctl, rtl) })
        Spacer(Modifier.fillMaxSize().drawBehind { drawBarsOverlay(ctl, rtl) })
        BarsEmpty(ctl, emptyText)
        BarBox(ctl)
    }
}

/** The data of a [Histogram]. The counts are compared by identity: another array is other data. */
internal data class Bars(val title: String, val counts: LongArray, val bins: ChartBins, val y: ChartAxis, val color: ChartColor) {
    val total: Long by lazy { counts.sum() }
    val most: Long by lazy { counts.maxOrNull() ?: 0 }
    val heading: String get() = title.uppercase().let { t -> y.unit?.let { Texts.charts.titled(title = t, unit = it) } ?: t }

    val scale: AxisScale by lazy {
        if (!y.logarithmic || y.range != null) AxisScale.of(y, 0.0, most.toDouble())
        // From half on, so that a value that occurs once has a bar too.
        else AxisScale(y, 0.5, 10.0.pow(kotlin.math.ceil(log10(max(most, 2).toDouble()))))
    }

    override fun equals(other: Any?): Boolean =
        other is Bars && title == other.title && counts === other.counts && bins == other.bins && y == other.y && color == other.color
    override fun hashCode(): Int = System.identityHashCode(counts)
}

/** Where everything of a [Histogram] is, in pixels. */
internal class BarLayout(val left: Float, val right: Float, val top: Float, val bottom: Float, val steps: List<AxisStep>, val n: Int) {
    val slot: Float = (right - left) / n
    fun x(i: Int): Float = left + i * slot
    fun barAt(x: Float): Int = floor((x - left) / slot).toInt().coerceIn(0, n - 1)
    fun over(p: Offset): Boolean = p.x >= left && p.x < right && p.y in top..bottom
}

/** What a [Histogram] does with the pointer and the keys, and what it says. */
internal class BarController : Choosing() {
    var bars: Bars by mutableStateOf(Bars("", LongArray(0), ChartBins.whole(), ChartAxis.linear(), ChartColor.Series1))
    var ink: ChartInk? by mutableStateOf(null)
    var selected: IntRange? by mutableStateOf(null)
        private set
    var working: String? by mutableStateOf(null)
    var showCursor: Boolean by mutableStateOf(false)
    var size: Size by mutableStateOf(Size.Zero)
    var enabled = true
    var onSelect: ((IntRange?) -> Unit)? = null
    var onOpen: ((Int) -> Unit)? = null
    var onContextMenu: ((Int, Offset) -> Unit)? = null
    var pointer: Offset? by mutableStateOf(null)
        private set

    /** The bar the keyboard is at. It goes along with what is chosen, by the pointer or by the application. */
    var cursor: Int? by mutableStateOf(null)
        private set
    private var anchor = 0

    private val told = Told<IntRange>()

    /** The application shows [chosen]. What it chose itself, or made of what it was told, is where the keyboard goes on. */
    fun show(chosen: IntRange?) {
        if (chosen == selected) return
        selected = chosen
        // In the middle of a drag its beginning stays: an application may round each step of it.
        if (onSelect == null || told.answeredBy(chosen) || choosing) return
        spoken = null
        words = ""
        val leftwards = (cursor ?: anchor) < anchor
        when {
            chosen == null -> anchor = cursor ?: 0
            leftwards && cursor in chosen -> {
                anchor = chosen.last
                cursor = chosen.first
            }
            else -> {
                anchor = chosen.first
                cursor = chosen.last
            }
        }
    }

    private fun tell(chosen: IntRange?) {
        val on = onSelect ?: return
        told.add(chosen)
        on(chosen)
    }

    private var laid: BarLayout? = null
    private var laidFor: List<Any?> = emptyList()

    fun layout(size: Size = this.size): BarLayout? {
        val ink = ink ?: return null
        val b = bars
        if (size.width <= 0f || size.height <= 0f) return null
        val key = listOf(size, b, ink)
        laid?.let { if (laidFor == key) return it }
        val top = ink.px(ChartSpec.HeadLine) + ink.px(ChartSpec.HeadGap)
        val bottom = max(top + 1, size.height - ink.px(ChartSpec.AxisLabels) - if (b.bins.fullTitle != null) ink.px(ChartSpec.AxisTitle) else 0f)
        // How often something occurs is a whole number.
        val steps = axisSteps(b.scale, top, bottom, ink) { it == floor(it) }
        val left = floor((steps.maxOfOrNull { ink.width(it.text, ink.tick) } ?: 0f) + ink.px(ChartSpec.LabelGap))
        val right = max(left + 1, size.width - ink.px(ChartSpec.EndRoom))
        return BarLayout(left, right, top, bottom, steps, max(1, b.counts.size)).also { laid = it; laidFor = key }
    }

    /** The bar that is shown in ink with its box: the pointer's, or the keyboard's. */
    val current: Int? get() {
        if (bars.counts.isEmpty()) return null
        val l = layout() ?: return null
        return (pointer?.let { l.barAt(it.x) } ?: cursor?.takeIf { showCursor })?.coerceIn(0, bars.counts.lastIndex)
    }

    // The pointer.

    override fun point(at: Offset?) {
        pointer = at?.takeIf { bars.counts.isNotEmpty() && layout()?.over(it) == true }
    }

    override fun canPress(at: Offset): Boolean = bars.counts.isNotEmpty() && layout()?.over(at) == true
    override val dragsChoose: Boolean get() = onSelect != null

    /** What a drag that is taken back goes back to. */
    private class Before(val selected: IntRange?, val anchor: Int, val cursor: Int?)
    private var before = Before(null, 0, null)

    override fun press(at: Offset, extend: Boolean) {
        before = Before(selected, anchor, cursor)
        val i = layout()?.barAt(at.x) ?: return
        if (!extend || cursor == null) anchor = i
    }

    // The application may have taken the bars away since the press.
    override fun dragTo(at: Offset) {
        if (bars.counts.isNotEmpty()) layout()?.let { choose(it.barAt(at.x)) }
    }

    override fun dragged() = say()

    override fun click(at: Offset, extend: Boolean, twice: Boolean) {
        if (bars.counts.isEmpty()) return
        val i = layout()?.barAt(at.x) ?: return
        if (twice) {
            cursor = i
            // The first click may have taken the choice of this bar back.
            if (selected != i..i) tell(i..i)
            say()
            onOpen?.invoke(i)
        } else if (!extend && selected == i..i && onSelect != null) {
            cursor = i
            clear()
        } else {
            choose(i)
            say()
        }
    }

    override fun cancel() {
        // The keyboard goes on from there too, not from where the drag had come to.
        anchor = before.anchor
        cursor = before.cursor
        tell(before.selected)
    }

    override fun menu(at: Offset): Boolean {
        val open = onContextMenu ?: return false
        open(layout()?.barAt(at.x) ?: return false, inWindow(at))
        return true
    }

    private fun menu(): Boolean {
        val open = onContextMenu ?: return false
        val l = layout() ?: return false
        val i = (cursor ?: selected?.last ?: 0).coerceIn(0, bars.counts.lastIndex)
        open(i, inWindow(Offset(l.x(i) + l.slot / 2, height(l, bars, bars.counts[i]))))
        return true
    }

    private fun choose(i: Int) {
        cursor = i
        // There may be fewer bars than when it was set.
        anchor = anchor.coerceIn(0, bars.counts.lastIndex)
        val to = min(anchor, i)..max(anchor, i)
        if (to != selected) tell(to)
    }

    private fun clear() {
        anchor = cursor ?: 0
        tell(null)
        spoken = null
        words = Texts.charts.spoken.choiceCleared
    }

    // The keyboard.

    fun key(e: KeyEvent): Boolean {
        if (!enabled || e.type != KeyEventType.KeyDown || e.isAltPressed || e.isCtrlPressed || e.isMetaPressed || bars.counts.isEmpty()) return false
        val last = bars.counts.lastIndex
        val at = (cursor ?: selected?.last)?.coerceIn(0, last)
        val page = max(1, ((last + 1) * ChartSpec.PAGE).roundToInt())
        if (e.isContextMenuKey) return menu()
        when (e.key) {
            Key.DirectionRight -> go(at?.plus(1) ?: 0, e.isShiftPressed)
            Key.DirectionLeft -> go(at?.minus(1) ?: 0, e.isShiftPressed)
            Key.PageDown -> go((at ?: 0) + page, e.isShiftPressed)
            Key.PageUp -> go((at ?: 0) - page, e.isShiftPressed)
            Key.MoveHome -> go(0, e.isShiftPressed)
            Key.MoveEnd -> go(last, e.isShiftPressed)
            Key.Enter, Key.NumPadEnter -> (onOpen ?: return false)(at ?: return false)
            Key.Escape -> {
                if (choosing) return true.also { choosing = false; cancel() }
                if (selected == null || onSelect == null) return false
                clear()
            }
            else -> return false
        }
        return true
    }

    private fun go(to: Int, extend: Boolean) {
        val i = to.coerceIn(0, bars.counts.lastIndex)
        if (!extend) anchor = i else if (cursor == null) anchor = selected?.first ?: i
        choose(i)
        say()
    }

    // What is said.

    fun times(n: Long): String = Texts.charts.counts.times(n)
    fun share(n: Long): String? = if (bars.total == 0L) null else Texts.charts.share(percent = ChartNumbers.percent(n / bars.total.toDouble()))
    fun sum(of: IntRange): Long = of.sumOf { bars.counts[it] }

    /** The bars that were spoken of last, or other [words]. Of bars it is worked out anew, so it keeps up with their counts. */
    private var spoken: IntRange? by mutableStateOf(null)
    private var words: String by mutableStateOf("")
    val announcement: String get() {
        val of = spoken ?: return words
        // The application may have made more of it: then that is what is chosen.
        val all = selected?.takeIf { onSelect != null && of.first in it && of.last in it } ?: of
        return if (all.last < bars.counts.size) describe(all) else ""
    }

    private fun say() {
        val c = cursor ?: return
        spoken = if (onSelect != null && anchor != c) min(anchor, c)..max(anchor, c) else c..c
    }

    private fun describe(of: IntRange): String {
        val n = sum(of)
        return Texts.charts.spoken.at(place = bars.bins.range(of, bars.counts.size), values = listOfNotNull(times(n), share(n)).joined())
    }

    fun summary(): String {
        val b = bars
        if (b.total == 0L) return Texts.charts.noData
        val ends = Texts.charts.spoken.extent(from = b.bins.name(0, b.counts.size), to = b.bins.name(b.counts.lastIndex, b.counts.size))
        val i = b.counts.indices.maxBy { b.counts[it] }
        return listOfNotNull(ends, Texts.charts.spoken.highest(place = describe(i..i)), selected?.let { Texts.charts.spoken.selected(what = describe(it)) }).joinToString(Texts.charts.sentences)
    }
}

private fun DrawScope.drawBars(ctl: BarController, rtl: Boolean) {
    val l = ctl.layout(size) ?: return
    val ink = ctl.ink ?: return
    val b = ctl.bars
    val color = b.color.of(ink.colors)
    val w = min(ink.width(b.heading, ink.label), size.width)
    ink.put(this, b.heading, ink.label, if (rtl) size.width - w else 0f, 0f, most = size.width)
    ctl.selected?.let { drawRect(ink.colors.signalSoft, Offset(l.x(it.first), l.top), Size(l.x(it.last + 1) - l.x(it.first), l.bottom - l.top)) }
    drawSteps(ink, l.steps, l.left, l.right, l.bottom)
    if (b.total == 0L) return
    fun top(n: Long) = height(l, b, n)
    if (l.slot >= ink.px(ChartSpec.BarSeparate)) {
        val gap = barGap(l, ink)
        b.counts.forEachIndexed { i, n -> if (n > 0) drawRect(color, Offset(l.x(i) + gap / 2, top(n)), Size(l.slot - gap, l.bottom - top(n))) }
        return
    }
    val columns = floor(l.right - l.left).toInt()
    val area = Path()
    val edge = Path()
    area.moveTo(l.left, l.bottom)
    for (q in 0 until columns) {
        val from = (q.toLong() * l.n / columns).toInt()
        val to = max(from + 1, ((q + 1L) * l.n / columns).toInt())
        var n = 0L
        for (i in from until min(to, b.counts.size)) n = max(n, b.counts[i])
        val y = top(n)
        area.lineTo(l.left + q, y)
        area.lineTo(l.left + q + 1, y)
        if (q == 0) edge.moveTo(l.left, y) else edge.lineTo(l.left + q, y)
        edge.lineTo(l.left + q + 1, y)
    }
    area.lineTo(l.left + columns, l.bottom)
    area.close()
    drawPath(area, color.copy(alpha = ChartSpec.BAND_ALPHA))
    drawPath(edge, color, style = Stroke(ink.px(ChartSpec.OutlineWidth), join = StrokeJoin.Miter))
}

private fun barGap(l: BarLayout, ink: ChartInk): Float = (if (l.slot >= ink.px(ChartSpec.BarWide)) 2 else 1) * ink.hair

/** The top of a bar for [n]: at least a hairline over the axis, for what occurs at all. */
private fun height(l: BarLayout, b: Bars, n: Long): Float {
    if (n <= 0) return l.bottom
    val place = b.scale.place(n.toDouble()).let { if (it.isNaN()) 0.0 else it }.toFloat()
    return (l.bottom - place * (l.bottom - l.top)).coerceIn(l.top, l.bottom - 1)
}

private fun DrawScope.drawBarsOverlay(ctl: BarController, rtl: Boolean) {
    val l = ctl.layout(size) ?: return
    val ink = ctl.ink ?: return
    val c = ink.colors
    val b = ctl.bars
    val chosen = ctl.selected
    if (chosen != null) {
        val a = l.x(chosen.first)
        val z = l.x(chosen.last + 1)
        val fade = c.surface.copy(alpha = ChartSpec.OUTSIDE_ALPHA)
        val from = l.top - ink.hair
        drawRect(fade, Offset(l.left - ink.hair, from), Size(a - l.left + ink.hair, l.bottom - from))
        drawRect(fade, Offset(z, from), Size(l.right - z, l.bottom - from))
        for (x in listOf(a, z)) drawLine(c.signal, Offset(x, l.top), Offset(x, l.bottom), 1.5f * ink.hair)
    }
    ctl.current?.let { i ->
        val gap = if (l.slot >= ink.px(ChartSpec.BarSeparate)) barGap(l, ink) else 0f
        val w = max(l.slot - gap, 2 * ink.hair)
        val y = height(l, b, b.counts[i])
        drawRect(c.ink, Offset(l.x(i) + (l.slot - w) / 2, y), Size(w, max(l.bottom - y, ink.hair)))
    }

    // At the end of the title's line: how much is done, or what the chosen bars come to.
    val note = ctl.working ?: chosen?.let { r -> ctl.sum(r).let { n -> listOfNotNull(ctl.times(n), ctl.share(n)).joined() } }
    if (note != null) {
        val w = ink.width(note, ink.name)
        if (ink.width(b.heading, ink.label) + ink.px(ChartSpec.KeyApart) + w <= size.width) ink.put(this, note, ink.name, if (rtl) 0f else size.width - w, 0f, color = c.ink)
    }
    drawBinAxis(ctl, l, ink, chosen)
}

private fun DrawScope.drawBinAxis(ctl: BarController, l: BarLayout, ink: ChartInk, chosen: IntRange?) {
    val b = ctl.bars
    val top = l.bottom + 6 * ink.hair
    if (b.counts.isNotEmpty()) {
        val flag = chosen?.let { r ->
            val text = b.bins.range(r, l.n)
            val w = ink.flagWidth(text)
            val from = l.left - 6 * ink.hair
            AxisText(text, ((l.x(r.first) + l.x(r.last + 1) - w) / 2).coerceIn(from, max(from, size.width - w)), w)
        }
        val (ticks, labels) = binTexts(b.bins, l, size.width, ink, flag)
        for (x in ticks) drawLine(ink.colors.lineStrong, Offset(x, l.bottom), Offset(x, l.bottom + ink.px(ChartSpec.TickLength)), ink.hair)
        for (t in labels) ink.put(this, t.text, ink.tick, t.left, top)
        flag?.let { ink.flag(this, it.text, it.left, top, ink.colors.signalSoft, ink.colors.signal) }
    }
    b.bins.fullTitle?.let { ink.put(this, it, ink.tick, (l.left + l.right) / 2, top + 17 * ink.hair, 0.5f, color = ink.colors.inkMuted, most = size.width) }
}

/** The ticks under the bars, and their labels as far as they have room beside one another and [flag]. */
internal fun binTexts(bins: ChartBins, l: BarLayout, width: Float, ink: ChartInk, flag: AxisText?): Pair<List<Float>, List<AxisText>> {
    var most = ((l.right - l.left) / ink.px(ChartSpec.BinLabelApart)).toInt().coerceIn(1, ChartSpec.MAX_BIN_PIECES)
    var steps: List<Pair<Double, String>>
    while (true) {
        steps = bins.steps(l.n, most)
        val widest = steps.maxOfOrNull { ink.width(it.second, ink.tick) } ?: 0f
        val fit = ((l.right - l.left) / (widest + ink.px(ChartSpec.BinLabelApart))).toInt().coerceAtLeast(1)
        if (most == 1 || steps.size - 1 <= fit) break
        most = min(most - 1, max(fit, most / 2))
    }
    val ticks = steps.map { (l.left + it.first * l.slot).toFloat().roundToInt() + 0.5f }
    val labels = mutableListOf<AxisText>()
    steps.forEachIndexed { i, (_, text) ->
        val w = ink.width(text, ink.tick)
        val from = l.left - 8 * ink.hair
        val left = (ticks[i] - w / 2).coerceIn(from, max(from, width - w))
        val last = labels.lastOrNull()
        if ((last == null || left >= last.left + last.width + 8 * ink.hair) && flag?.near(left, left + w, 6 * ink.hair) != true) labels += AxisText(text, left, w)
    }
    return ticks to labels
}

@Composable
private fun BarsEmpty(ctl: BarController, text: String?) {
    if (ctl.bars.total == 0L && ctl.working == null) ChartEmpty(text ?: Texts.charts.noData, ctl.ink ?: return)
}

@Composable
private fun BarBox(ctl: BarController) {
    val i = ctl.current ?: return
    if (ctl.choosing) return
    val l = ctl.layout() ?: return
    val ink = ctl.ink ?: return
    val b = ctl.bars
    val n = b.counts[i]
    val x = l.x(i) + l.slot / 2
    // At the pointer, or for the keyboard beside the top of the bar.
    val at = ctl.pointer?.copy(x = x) ?: Offset(x, height(l, b, n))
    ChartBox(
        at, l.top, l.bottom, ink, b.bins.name(i, b.counts.size), listOf(BoxLine(ctl.times(n))), ctl.share(n),
        busy = { from, to ->
            // Over the bars there; under them is nothing.
            val under = max(0, l.barAt(from))..l.barAt(to)
            height(l, b, under.maxOf { b.counts[it] })..l.bottom
        },
    )
}
