package org.boxtheta.ui.charts

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.v2.ScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import org.boxtheta.ui.components.Alert
import org.boxtheta.ui.components.Scrollbar
import org.boxtheta.ui.components.ScrollbarSpec
import org.boxtheta.ui.components.Tone
import org.boxtheta.ui.components.primitives.BtStates
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btFocusRing
import java.awt.Cursor
import kotlin.math.min

/** The charts of a [ChartStack], from the top. */
public class ChartStackScope internal constructor() {
    internal val plots = mutableListOf<Plot>()

    /**
     * A chart with [series] as lines, or with [stacked] as areas one on top of the other (for parts of a whole).
     * [weight]: its part of the height beside the other charts. [nameLines] puts the names at the ends of the lines too,
     * where they leave enough of the chart: for a few lines that do not all end at the same height.
     */
    public fun lines(
        title: String,
        series: List<ChartSeries>,
        y: ChartAxis = ChartAxis.linear(),
        weight: Float = 1f,
        stacked: Boolean = false,
        nameLines: Boolean = false,
    ) {
        require(weight > 0f) { "the weight of a chart is $weight" }
        require(!stacked || !y.logarithmic) { "areas cannot be added up on a logarithmic axis" }
        plots += Plot(title, y, series.toList(), weight, stacked, nameLines)
    }
}

/**
 * Charts one above the other over the same x axis, with one marker, one chosen range and one crosshair through all of
 * them: the values along a file, or several measures of the same run. It fills the height it is given.
 *
 * ```
 * val state = rememberChartState(0.0..file.size.toDouble())
 * ChartStack(state, ChartAxis.address(), findings = findings, onMarkerMove = { at, dragging -> show(at.toLong(), dragging) }) {
 *     lines("Kinds of bytes", kinds, ChartAxis.percent(), stacked = true)
 *     lines("Entropy", listOf(entropy), ChartAxis.linear(0.0..1.0))
 * }
 * ```
 *
 * [state] holds the marker, the range and what is visible; charts in other panels may have the same one. The chart changes
 * it by itself, and calls [onMarkerMove] for each place the marker goes to (`dragging` is true until the last one) and
 * [onRangeChosen] when a range is chosen, or with null when it is taken back. [onOpen] is for Enter: go to the marker.
 * [onContextMenu] gets a place on the axis, the chart that was clicked there with the secondary button (counted from the top,
 * from 0; null between them and for the context-menu key and Shift+F10, which are for the marker), and the position in the
 * window (px): pass that to a [org.boxtheta.ui.components.ContextMenu].
 *
 * A click puts the marker there; a drag chooses a range; a double-click shows the range closer, or everything again.
 * README.md of this module lists the rest of the pointer and the keyboard.
 *
 * [findings] are marked over all charts, [gaps] are hatched parts without values. [label] is the chart's name for a
 * screen reader; without it the titles stand for it.
 */
@Composable
public fun ChartStack(
    state: ChartState,
    x: ChartAxis,
    modifier: Modifier = Modifier,
    label: String? = null,
    findings: List<ChartFinding> = emptyList(),
    gaps: List<ChartGap> = emptyList(),
    status: ChartStatus = ChartStatus.Ready,
    emptyText: String? = null,
    enabled: Boolean = true,
    onMarkerMove: ((at: Double, dragging: Boolean) -> Unit)? = null,
    onRangeChosen: ((ClosedFloatingPointRange<Double>?) -> Unit)? = null,
    onOpen: ((at: Double) -> Unit)? = null,
    onContextMenu: ((at: Double, chart: Int?, position: Offset) -> Unit)? = null,
    content: ChartStackScope.() -> Unit,
) {
    require(!x.logarithmic) { "the x axis of a chart is evenly laid, not logarithmic" }
    val plots = ChartStackScope().apply(content).plots
    val name = label ?: plots.map { it.title }.joined().ifEmpty { Texts.charts.label }
    if (status is ChartStatus.Failed) return ChartFailed(status, modifier)

    val ink = rememberChartInk()
    val ctl = remember(state) { StackController(state) }
    // Only written here, never read in this composable: an application that makes new arrays each time it is composed would
    // otherwise have it composed again and again.
    ctl.ink = ink
    ctl.plots = plots
    ctl.axis = x
    ctl.findings = findings.toList()
    ctl.gaps = if (status is ChartStatus.Working) gaps + state.unfinished(status) else gaps.toList()
    ctl.enabled = enabled
    ctl.onMarkerMove = onMarkerMove
    ctl.onRangeChosen = onRangeChosen
    ctl.onOpen = onOpen
    ctl.onContextMenu = onContextMenu
    state.wholePlaces = x.kind == ChartAxis.Kind.Address

    // Read out when the marker has rested for a moment, not at each step on its way.
    LaunchedEffect(ctl) {
        snapshotFlow { state.marker }.drop(1).collectLatest {
            delay(ChartSpec.ANNOUNCE_MILLIS)
            ctl.rested(it)
        }
    }
    LaunchedEffect(ctl) {
        snapshotFlow { ctl.plots }.drop(1).collectLatest {
            delay(ChartSpec.ANNOUNCE_MILLIS)
            ctl.valuesChanged()
        }
    }
    // Not while something is pointed at that is not there any more, nor in the middle of a drag.
    DisposableEffect(ctl, enabled) { onDispose { ctl.leave() } }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val source = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }

    Box(
        modifier
            .btProbe("bt-chart")
            .alpha(if (enabled) 1f else BtStates.DISABLED_ALPHA)
            .btFocusRing(focused)
            .onSizeChanged { ctl.size = Size(it.width.toFloat(), it.height.toFloat()) }
            .onGloballyPositioned { ctl.coordinates = it }
            .semantics {
                contentDescription = name
                stateDescription = ctl.announcement.ifEmpty { ctl.summary() }
                liveRegion = LiveRegionMode.Polite
                if (!enabled) disabled()
            }
            .focusRequester(ctl.focus)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { ctl.key(it) }
            .focusable(enabled, source)
            // Always there: a modifier that comes and goes would have the pointer's one begin anew, in the middle of a press.
            .pointerHoverIcon(if (ctl.handle != null || ctl.drag == StackDrag.Marker) SidewaysIcon else PointerIcon.Default)
            .pointerInput(ctl, enabled) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val e = awaitPointerEvent()
                        when (e.type) {
                            PointerEventType.Scroll -> ctl.wheel(e)
                            PointerEventType.Press -> if (e.changes.none { it.isConsumed }) with(ctl) { press(e) }
                            PointerEventType.Exit -> ctl.point(null)
                            else -> if (ctl.drag == null) ctl.point(e.changes.first().position)
                        }
                    }
                }
            },
    ) {
        Spacer(Modifier.fillMaxSize().drawBehind { drawRangeGround(ctl) })
        // A layer of its own: what is drawn over it moves without the values being drawn again.
        Spacer(Modifier.fillMaxSize().graphicsLayer().drawBehind { drawStack(ctl, rtl) })
        Spacer(Modifier.fillMaxSize().drawBehind { drawStackOverlay(ctl, rtl) })
        NoValues(ctl, emptyText)
        PointerBox(ctl)
        if (state.zoomed) AxisScrollbar(ctl)
    }
}

/**
 * One chart alone: lines over an axis, for a table with an axis of its own or for many values at even steps.
 *
 * ```
 * LineChart("Ignition advance", listOf(ChartSeries.table("Full load", rpm, advance), ChartSeries.table("Overrun", rpm, overrun)),
 *     x = ChartAxis.linear(title = "Engine speed", unit = "rpm"), y = ChartAxis.linear(unit = "°"))
 * ```
 *
 * [state] is needed only by an application that sets or shares the marker, the range or what is visible; without it the
 * axis goes from the first to the last value of [series]. With two to four tables their names stand at the ends of the
 * lines too ([nameLines]). Everything else is as in a [ChartStack], which this is with one chart in it.
 */
@Composable
public fun LineChart(
    title: String,
    series: List<ChartSeries>,
    x: ChartAxis,
    modifier: Modifier = Modifier,
    y: ChartAxis = ChartAxis.linear(),
    state: ChartState = rememberChartState(extentOf(series)),
    label: String? = null,
    stacked: Boolean = false,
    nameLines: Boolean = !stacked && series.size in 2..4 && series.all { it.data is SeriesData.Table },
    findings: List<ChartFinding> = emptyList(),
    gaps: List<ChartGap> = emptyList(),
    status: ChartStatus = ChartStatus.Ready,
    emptyText: String? = null,
    enabled: Boolean = true,
    onMarkerMove: ((at: Double, dragging: Boolean) -> Unit)? = null,
    onRangeChosen: ((ClosedFloatingPointRange<Double>?) -> Unit)? = null,
    onOpen: ((at: Double) -> Unit)? = null,
    onContextMenu: ((at: Double, position: Offset) -> Unit)? = null,
) {
    ChartStack(state, x, modifier, label, findings, gaps, status, emptyText, enabled, onMarkerMove, onRangeChosen, onOpen, onContextMenu?.let { open -> { at, _, position -> open(at, position) } }) {
        lines(title, series, y, stacked = stacked, nameLines = nameLines)
    }
}

/** From the first to the last value of all [series]; 0 to 1 when there is none, or not two of them. */
private fun extentOf(series: List<ChartSeries>): ClosedFloatingPointRange<Double> {
    val each = series.mapNotNull { it.data.extent }
    val from = each.minOfOrNull { it.start } ?: 0.0
    val to = each.maxOfOrNull { it.endInclusive } ?: 1.0
    return if (from < to) from..to else from - 0.5..from + 0.5
}

/** The part that is still being worked out, with how much is done. */
private fun ChartState.unfinished(status: ChartStatus.Working): ChartGap =
    // Of all of it, a hair may be left to do by the reckoning.
    ChartGap(min(extent.start + status.done * (extent.endInclusive - extent.start), extent.endInclusive), extent.endInclusive, status.text)

/** The marker's and the ends' pointer. */
private val SidewaysIcon = PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR))

/** The box at the pointer, with the value of each series there; nothing while something is dragged. */
@Composable
private fun PointerBox(ctl: StackController) {
    val p = ctl.pointer ?: return
    val at = ctl.state.pointed ?: return
    val l = ctl.layout() ?: return
    val ink = ctl.ink ?: return
    val box = l.boxes[l.plotAt(p).takeIf { it >= 0 } ?: return]
    val width = ctl.columnWidth(l)
    val single = box.plot.series.size == 1
    val lines = box.plot.series.mapIndexed { i, s ->
        BoxLine(box.plot.withUnit(s, ctl.value(l, s, at)), if (single) "" else s.name, if (single) null else box.looks[i], box.plot.stacked, s.points)
    }
    // Where one column stands for many values, the lowest and the highest of them, if they are not the same.
    val note = box.plot.series.singleOrNull()?.takeIf { it.data.shares(width) }?.let { s ->
        val one = ChartColumns(1).also { s.data.reduce(at, at + width, it) }
        val low = box.plot.text(s, SeriesData.exact(one.low[0]))
        val high = box.plot.text(s, SeriesData.exact(one.high[0]))
        if (low == high) null else Texts.charts.between(low = low, high = high)
    } ?: ctl.gaps.firstOrNull { at >= it.from && at < it.to }?.let { it.name ?: Texts.charts.notRead }
    ChartBox(
        p.copy(x = ctl.x(l, at)), l.boxes.first().top, l.base, ink, ctl.textWithUnit(at), lines, note, ctl.findingAt(l, p),
        busy = { from, to -> box.linesBetween(ctl, l, from, to) },
    )
}

/** The scrollbar under the axis of a chart that shows less than everything. From left to right, as the axis. */
@Composable
private fun BoxScope.AxisScrollbar(ctl: StackController) {
    val l = ctl.layout() ?: return
    val density = LocalDensity.current
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.matchParentSize(), Alignment.BottomStart) {
            val end = with(density) { (l.size.width - l.left - l.columns).coerceAtLeast(0f).toDp() }
            Scrollbar(
                remember(ctl) { AxisAdapter(ctl) }, Orientation.Horizontal,
                Modifier.fillMaxWidth().padding(start = with(density) { l.left.toDp() }, end = end).height(ScrollbarSpec.Thickness),
            )
        }
    }
}

/** The visible part of the axis as a scrolled content: as long as the whole axis would be in the size it is seen in. */
private class AxisAdapter(private val ctl: StackController) : ScrollbarAdapter {
    private val state = ctl.state
    private val all get() = state.extent.endInclusive - state.extent.start
    private val span get() = state.visible.endInclusive - state.visible.start
    override val viewportSize: Double get() = (ctl.layout()?.columns ?: 1).toDouble()
    override val contentSize: Double get() = viewportSize * all / span
    override val scrollOffset: Double get() = (state.visible.start - state.extent.start) / span * viewportSize
    override suspend fun scrollTo(scrollOffset: Double) {
        val from = state.extent.start + scrollOffset / viewportSize * span
        state.visible = from..from + span
    }
}

@Composable
private fun NoValues(ctl: StackController, text: String?) {
    val none = ctl.plots.all { p -> p.series.all { it.data !is SeriesData.Source && it.data.bounds == null } } && ctl.gaps.isEmpty()
    if (none) ChartEmpty(text ?: Texts.charts.noData, ctl.ink ?: return)
}

/** What stands in a chart without values: in its middle, over the axes. */
@Composable
internal fun ChartEmpty(text: String, ink: ChartInk) {
    Box(Modifier.fillMaxSize().padding(start = 32.dp, bottom = 16.dp), Alignment.Center) {
        BtText(text, Modifier.background(ink.colors.surface).padding(horizontal = 8.dp, vertical = 2.dp), style = Bt.type.bodySm, color = ink.colors.inkMuted)
    }
}

/** What stands instead of a chart whose values could not be had. */
@Composable
internal fun ChartFailed(status: ChartStatus.Failed, modifier: Modifier) {
    Box(modifier.btProbe("bt-chart")) {
        Alert(status.title, Modifier.fillMaxWidth(), Tone.Fault, content = status.text?.let { text -> { BtText(text, style = Bt.type.bodySm) } })
    }
}
