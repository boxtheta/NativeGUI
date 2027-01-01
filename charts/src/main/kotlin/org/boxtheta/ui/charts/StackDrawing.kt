package org.boxtheta.ui.charts

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import org.boxtheta.ui.theme.BtRadius
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * What a ChartStack draws, in three layers: the ground of the chosen range, the values with their axes and findings, and
 * over them what follows the pointer and the marker. These can then move without the values being drawn again.
 */

/** The ground of the chosen range, under the values. */
internal fun DrawScope.drawRangeGround(ctl: StackController) {
    val range = ctl.state.range ?: return
    val l = ctl.layout(size) ?: return
    val c = ctl.ink?.colors ?: return
    val from = max(ctl.x(l, range.start), l.left)
    val to = min(ctl.x(l, range.endInclusive), l.left + l.columns)
    if (to > from) for (box in l.boxes) drawRect(c.signalSoft, Offset(from, box.top), Size(to - from, box.bottom - box.top))
}

/** The values: titles, legends, steps, gaps, lines and areas, findings. */
internal fun DrawScope.drawStack(ctl: StackController, rtl: Boolean) {
    val l = ctl.layout(size) ?: return
    val ink = ctl.ink ?: return
    val c = ink.colors
    val right = l.left + l.columns
    fun inside(from: Double, to: Double) = max(ctl.x(l, from), l.left) to min(ctl.x(l, to), right)
    for (box in l.boxes) {
        drawHead(box, l, ink, rtl)
        for (f in ctl.findings) {
            if (f.to == null) continue
            val (a, z) = inside(f.at, f.to)
            if (z > a) drawRect(c.line.copy(alpha = ChartSpec.FINDING_ALPHA), Offset(a, box.top), Size(z - a, box.bottom - box.top))
        }
        drawSteps(ink, box.steps, l.left, right, box.bottom)
        for (g in ctl.gaps) {
            val (a, z) = inside(g.from, g.to)
            drawHatched(ink, box.area(a, z), g.name ?: Texts.charts.notRead)
        }
        // Points may stand out by half their width; the lines of tables are cut off at the ends of the axis once more.
        val out = if (box.plot.series.any { it.points }) 5 * ink.hair else 0f
        clipRect(l.left - out, box.top - 5 * ink.hair, right + out, box.bottom + if (box.plot.stacked) 0f else max(out, ink.hair)) {
            if (box.plot.stacked) drawAreas(ctl, l, box, ink) else box.plot.series.forEachIndexed { i, s -> drawSeries(ctl, l, box, s, box.looks[i], ink) }
        }
        if (l.namesAtEnds && box.plot.nameLines && !box.plot.stacked) drawEndNames(ctl, l, box, ink)
    }
    drawFindings(ctl, l, ink)
}

private fun DrawScope.drawHead(box: PlotBox, l: StackLayout, ink: ChartInk, rtl: Boolean) {
    fun mirrored(x: Float, w: Float) = if (rtl) l.size.width - x - w else x
    val title = box.plot.heading
    val w = min(ink.width(title, ink.label), l.size.width)
    ink.put(this, title, ink.label, mirrored(0f, w), box.head, most = l.size.width)
    for (k in box.keys) {
        if (!k.shown) continue
        val y = box.head + k.line * ink.px(ChartSpec.HeadLine)
        val mark = StackLayout.keyMark(k.series, box.plot.stacked, ink)
        val from = mirrored(k.x, mark)
        val middle = y + ink.px(ChartSpec.HeadLine) / 2 - ink.hair
        when {
            box.plot.stacked -> drawRect(k.look.color, Offset(from, middle - mark / 2), Size(mark, mark))
            else -> {
                drawLine(k.look.color, Offset(from, middle), Offset(from + mark, middle), ink.px(ChartSpec.TableLineWidth), pathEffect = k.look.effect(ink))
                if (k.series.points) drawPoint(k.look, Offset(from + mark / 2, middle), ink.px(ChartSpec.Point), ink.px(ChartSpec.PointRing), ink.colors.surface)
            }
        }
        val at = k.x + mark + ink.px(ChartSpec.KeyGap)
        val room = (k.x + k.width - at).coerceAtLeast(0f)
        val name = min(ink.width(k.series.name, ink.name), room)
        ink.put(this, k.series.name, ink.name, mirrored(at, name), y, most = room)
    }
}

/** The marker's values in the legend. */
private fun DrawScope.drawLegendValues(ctl: StackController, l: StackLayout, ink: ChartInk, rtl: Boolean) {
    val marker = ctl.state.marker ?: return
    for (box in l.boxes) for (k in box.keys) {
        val text = box.plot.text(k.series, ctl.value(l, k.series, marker))
        val before = if (!k.shown) 0f else StackLayout.keyMark(k.series, box.plot.stacked, ink) + ink.width(k.series.name, ink.name) + 2 * ink.px(ChartSpec.KeyGap)
        val x = k.x + before
        val w = ink.width(text, ink.name)
        if (x + w > l.size.width + 1) continue
        ink.put(this, text, ink.name, if (rtl) l.size.width - x - w else x, box.head + k.line * ink.px(ChartSpec.HeadLine), color = ink.colors.ink)
    }
}

/** Calls [draw] with the first and the last column of each part without a gap. */
private inline fun parts(values: FloatArray, draw: (Int, Int) -> Unit) {
    var from = -1
    for (i in 0..values.size) {
        val there = i < values.size && !values[i].isNaN()
        if (there && from < 0) from = i
        if (!there && from >= 0) {
            draw(from, i - 1)
            from = -1
        }
    }
}

private fun DrawScope.drawSeries(ctl: StackController, l: StackLayout, box: PlotBox, s: ChartSeries, look: SeriesLook, ink: ChartInk) {
    val table = s.data as? SeriesData.Table
    if (table != null) return drawTable(ctl, l, box, s, table, look, ink)
    val v = ctl.state.visible
    val r = ctl.columns.of(s.data, v.start, v.endInclusive, l.columns)
    val y = { value: Float -> box.y(value.toDouble()) }
    if (s.data.shares(ctl.columnWidth(l))) parts(r.mean) { a, z ->
        val band = Path()
        for (i in a..z) if (i == a) band.moveTo(l.left + i, y(r.high[i])) else band.lineTo(l.left + i, y(r.high[i]))
        band.lineTo(l.left + z + 1, y(r.high[z]))
        band.lineTo(l.left + z + 1, max(y(r.low[z]), y(r.high[z]) + ink.hair))
        for (i in z downTo a) band.lineTo(l.left + i, max(y(r.low[i]), y(r.high[i]) + ink.hair))
        band.close()
        drawPath(band, look.color.copy(alpha = ChartSpec.BAND_ALPHA))
    }
    parts(r.mean) { a, z ->
        val line = Path()
        // From edge to edge of its columns, so that a single one is seen too.
        line.moveTo(l.left + a, y(r.mean[a]))
        for (i in a..z) line.lineTo(l.left + i + 0.5f, y(r.mean[i]))
        line.lineTo(l.left + z + 1, y(r.mean[z]))
        if (s.fill) drawPath(filled(line, l.left + a, l.left + z + 1, box.bottom), look.color.copy(alpha = ChartSpec.FILL_ALPHA))
        drawPath(line, look.color, style = Stroke(ink.px(ChartSpec.LineWidth), join = StrokeJoin.Round, pathEffect = look.effect(ink)))
    }
}

private fun filled(line: Path, from: Float, to: Float, bottom: Float) = Path().apply {
    addPath(line)
    lineTo(to, bottom)
    lineTo(from, bottom)
    close()
}

private fun DrawScope.drawTable(ctl: StackController, l: StackLayout, box: PlotBox, s: ChartSeries, t: SeriesData.Table, look: SeriesLook, ink: ChartInk) {
    val v = ctl.state.visible
    if (t.x.isEmpty()) return
    // What is visible, and one more on each side, to which the lines run on.
    val first = t.before(v.start).coerceAtLeast(0)
    val last = (t.before(v.endInclusive) + 1).coerceAtMost(t.x.lastIndex)
    if (first > last) return
    // Of a table with more places than there are columns each column has its lowest and its highest value: as many lines
    // as places would take for ever, and look the same.
    if (last - first > MANY_PLACES * l.columns) return drawReduced(ctl, l, box, s, look, ink)
    val x = FloatArray(last - first + 1) { ctl.x(l, t.x[first + it]) }
    val y = FloatArray(last - first + 1) { box.y(t.y[first + it]) }
    fun runs(draw: (Int, Int) -> Unit) = parts(FloatArray(x.size) { t.y[first + it].toFloat() }) { a, z -> draw(a, z) }
    runs { a, z ->
        val line = Path()
        line.moveTo(x[a], y[a])
        for (i in a + 1..z) {
            if (t.line == ChartLine.Steps) line.lineTo(x[i], y[i - 1])
            line.lineTo(x[i], y[i])
        }
        clipRect(l.left - ink.hair, 0f, l.left + l.columns + ink.hair, size.height) {
            if (s.fill) drawPath(filled(line, x[a], x[z], box.bottom), look.color.copy(alpha = ChartSpec.FILL_ALPHA))
            drawPath(line, look.color, style = Stroke(ink.px(ChartSpec.TableLineWidth), cap = StrokeCap.Round, join = StrokeJoin.Round, pathEffect = look.effect(ink)))
        }
        // A single value between two gaps has no line: its point stands for it.
        if (s.points || a == z) for (i in a..z) {
            if (t.x[first + i] !in v) continue
            val near = min(if (i > 0) x[i] - x[i - 1] else Float.MAX_VALUE, if (i < x.lastIndex) x[i + 1] - x[i] else Float.MAX_VALUE)
            val tight = near < ink.px(ChartSpec.PointsTight)
            drawPoint(
                look, Offset(x[i], y[i]), ink.px(if (tight) ChartSpec.PointTight else ChartSpec.Point),
                ink.px(if (tight) ChartSpec.PointTightRing else ChartSpec.PointRing), ink.colors.surface,
            )
        }
    }
}

private const val MANY_PLACES = 2

private fun DrawScope.drawReduced(ctl: StackController, l: StackLayout, box: PlotBox, s: ChartSeries, look: SeriesLook, ink: ChartInk) {
    val v = ctl.state.visible
    val r = ctl.columns.of(s.data, v.start, v.endInclusive, l.columns)
    parts(r.mean) { a, z ->
        val line = Path()
        line.moveTo(l.left + a, box.y(r.mean[a].toDouble()))
        for (i in a..z) {
            line.lineTo(l.left + i + 0.5f, box.y(r.low[i].toDouble()))
            line.lineTo(l.left + i + 0.5f, box.y(r.high[i].toDouble()))
        }
        line.lineTo(l.left + z + 1, box.y(r.mean[z].toDouble()))
        if (s.fill) drawPath(filled(line, l.left + a, l.left + z + 1, box.bottom), look.color.copy(alpha = ChartSpec.FILL_ALPHA))
        drawPath(line, look.color, style = Stroke(ink.px(ChartSpec.LineWidth), join = StrokeJoin.Round, pathEffect = look.effect(ink)))
    }
}

/** Series one on top of the other, parted by a line in the colour of the ground. */
private fun DrawScope.drawAreas(ctl: StackController, l: StackLayout, box: PlotBox, ink: ChartInk) {
    val v = ctl.state.visible
    val each = box.plot.series.map { ctl.columns.of(it.data, v.start, v.endInclusive, l.columns).mean }
    // Where no series has a value there is a gap; where only some have, the others count as nothing.
    val there = FloatArray(l.columns) { i -> if (each.all { it[i].isNaN() }) Float.NaN else 0f }
    parts(there) { a, z ->
        var below = FloatArray(z - a + 1)
        each.forEachIndexed { s, values ->
            val above = FloatArray(below.size) { below[it] + values[a + it].let { v -> if (v.isNaN()) 0f else v } }
            val top = Path()
            top.moveTo(l.left + a, box.y(above[0].toDouble()))
            for (i in above.indices) top.lineTo(l.left + a + i + 0.5f, box.y(above[i].toDouble()))
            top.lineTo(l.left + z + 1, box.y(above.last().toDouble()))
            val area = Path().apply {
                addPath(top)
                lineTo(l.left + z + 1, box.y(below.last().toDouble()))
                for (i in below.indices.reversed()) lineTo(l.left + a + i + 0.5f, box.y(below[i].toDouble()))
                lineTo(l.left + a, box.y(below[0].toDouble()))
                close()
            }
            drawPath(area, box.looks[s].color.copy(alpha = ChartSpec.STACK_ALPHA))
            if (s < each.lastIndex) drawPath(top, ink.colors.surface, style = Stroke(ink.hair))
            below = above
        }
    }
}

/** The names of the lines where they leave the chart, kept apart where the lines come close. */
private fun DrawScope.drawEndNames(ctl: StackController, l: StackLayout, box: PlotBox, ink: ChartInk) {
    val end = ctl.state.visible.endInclusive
    val height = ink.px(androidx.compose.ui.unit.Dp(ChartSpec.TickLineHeight.value))
    class Name(val text: String, var y: Float)
    val names = box.plot.series.mapNotNull { s ->
        val v = ctl.value(l, s, end).let { if (it.isNaN()) (s.data as? SeriesData.Table)?.y?.lastOrNull() ?: it else it }
        if (v.isNaN()) null else Name(s.name, box.y(v))
    }.sortedBy { it.y }
    for (i in 1 until names.size) names[i].y = max(names[i].y, names[i - 1].y + height)
    names.lastOrNull()?.let { it.y = min(it.y, box.bottom) }
    for (i in names.size - 2 downTo 0) names[i].y = min(names[i].y, names[i + 1].y - height)
    for (n in names) ink.put(this, n.text, ink.tick, l.left + l.columns + ink.px(ChartSpec.LabelGap) + 2 * ink.hair, n.y, 0f, 0.5f, ink.colors.inkMuted)
}

/** The findings' lines through all charts, and in the lane over them their signs and, where there is room, their names. */
private fun DrawScope.drawFindings(ctl: StackController, l: StackLayout, ink: ChartInk) {
    if (l.lane == 0f) return
    val c = ink.colors
    val right = l.left + l.columns
    val top = l.boxes.first().top
    val lane = top - l.lane
    val gap = ink.px(ChartSpec.LabelGap)
    val seen = ctl.findings.filter { ctl.x(l, it.at) <= right && ctl.x(l, it.to ?: it.at) >= l.left }.sortedBy { it.at }
    // Lines closer than a pixel are one line: a thousand findings are drawn as fast as a few.
    var lastLine = Float.NEGATIVE_INFINITY
    var taken = Float.NEGATIVE_INFINITY
    seen.forEachIndexed { i, f ->
        val color = f.state?.let(ink.states::getValue)
        val at = ctl.x(l, f.at)
        val next = seen.getOrNull(i + 1)?.let { ctl.x(l, it.at) - gap } ?: right
        val width = ink.width(f.name, ink.tick)
        if (f.to != null) {
            val a = max(at, l.left)
            val z = min(ctl.x(l, f.to), right)
            drawLine(color ?: c.inkMuted, Offset(a, top - 2 * ink.hair), Offset(max(z, a + ink.hair), top - 2 * ink.hair), 2 * ink.hair)
            // The name over the middle; it may stand out on both sides as far as nothing else is there.
            val from = ((a + z - width) / 2).coerceIn(max(l.left, min(taken + gap, right)), max(l.left, max(taken + gap, right - width)))
            if (from + width <= max(next, z)) {
                ink.put(this, f.name, ink.tick, from, lane - ink.hair, color = c.inkMuted)
                taken = from + width
            } else taken = max(taken, z)
            return@forEachIndexed
        }
        val x = at.roundToInt() + 0.5f
        if (x < l.left || abs(x - lastLine) < 1f) return@forEachIndexed
        lastLine = x
        for ((n, box) in l.boxes.withIndex()) drawLine(color ?: c.inkFaint, Offset(x, if (n == 0) top - 3 * ink.hair else box.top), Offset(x, box.bottom), ink.hair)
        val half = 4 * ink.hair
        if (f.state == null) {
            val sign = Path().apply {
                moveTo(x - half, lane + 5 * ink.hair)
                lineTo(x + half, lane + 5 * ink.hair)
                lineTo(x, lane + 13 * ink.hair)
                close()
            }
            drawPath(sign, c.inkMuted)
        } else ink.put(this, f.state.glyph, ink.tick, x, lane + 9 * ink.hair, 0.5f, 0.5f, color!!)
        // The name stands after the sign, or before it where the next finding or the end of the chart leaves no room.
        val beside = 7 * ink.hair
        val from = when {
            x - half <= taken -> null
            x + beside + width < next -> x + beside
            x - beside - width > max(l.left, taken + gap) -> x - beside - width
            else -> null
        }
        if (from != null) ink.put(this, f.name, ink.tick, from, lane + 1.5f * ink.hair, color = c.inkMuted)
        taken = max(taken, max(x + half, (from ?: x) + if (from != null) width else 0f))
    }
}

/** What moves: the range's ends, the pointer's line, the marker, and the x axis, whose labels make room for them. */
internal fun DrawScope.drawStackOverlay(ctl: StackController, rtl: Boolean) {
    val l = ctl.layout(size) ?: return
    val ink = ctl.ink ?: return
    val c = ink.colors
    val state = ctl.state
    val right = l.left + l.columns
    drawLegendValues(ctl, l, ink, rtl)

    val range = state.range
    if (range != null) for (box in l.boxes) {
        // What is outside fades, so that the range is seen over filled charts too.
        val a = ctl.x(l, range.start).coerceIn(l.left, right)
        val z = ctl.x(l, range.endInclusive).coerceIn(l.left, right)
        val fade = c.surface.copy(alpha = ChartSpec.OUTSIDE_ALPHA)
        drawRect(fade, Offset(l.left, box.top - ink.hair), Size(a - l.left, box.bottom - box.top + ink.hair))
        drawRect(fade, Offset(z, box.top - ink.hair), Size(right - z, box.bottom - box.top + ink.hair))
        for (end in listOf(range.start, range.endInclusive)) if (end in state.visible) {
            val x = ctl.x(l, end)
            drawLine(c.signal, Offset(x, box.top), Offset(x, box.bottom), 1.5f * ink.hair)
        }
    }

    val pointed = state.pointed?.takeIf { it in state.visible }
    if (pointed != null) for (box in l.boxes) {
        val x = ctl.x(l, pointed)
        drawLine(c.inkMuted, Offset(x, box.top), Offset(x, box.bottom), ink.hair)
        if (!box.plot.stacked) drawValuesAt(ctl, l, box, pointed, x, ink, all = true)
    }

    val marker = state.marker?.takeIf { it in state.visible }
    if (marker != null) {
        val x = ctl.x(l, marker)
        val w = ink.px(ChartSpec.MarkerWidth)
        l.boxes.forEachIndexed { i, box ->
            drawLine(c.ink, Offset(x, if (i == 0) box.top - 2 * ink.hair else box.top), Offset(x, box.bottom + if (i == l.boxes.lastIndex) 5 * ink.hair else 0f), w)
            if (!box.plot.stacked) drawValuesAt(ctl, l, box, marker, x, ink, all = false)
        }
        drawHandle(x, l.boxes.first().top - 2 * ink.hair, ink)
    }
    drawAxis(ctl, l, ink, marker, range)
}

/** The points of the lines at [at]: of every series under the pointer, and of the tables' at the marker, whose own points its line would hide. */
private fun DrawScope.drawValuesAt(ctl: StackController, l: StackLayout, box: PlotBox, at: Double, x: Float, ink: ChartInk, all: Boolean) {
    box.plot.series.forEachIndexed { i, s ->
        if (!all && !s.points) return@forEachIndexed
        val v = ctl.value(l, s, at)
        val y = if (v.isNaN()) return@forEachIndexed else box.y(v)
        if (y in box.top - 1..box.bottom + 1) drawPoint(box.looks[i], Offset(x, y), ink.px(ChartSpec.PointHover), ink.px(ChartSpec.PointRing), ink.colors.surface)
    }
}

private fun DrawScope.drawHandle(x: Float, top: Float, ink: ChartInk) {
    val w = ink.px(ChartSpec.HandleWidth)
    val h = ink.px(ChartSpec.HandleHeight)
    drawRoundRect(ink.colors.ink, Offset(x - w / 2, top), Size(w, h), CornerRadius(ink.px(BtRadius.radiusSm)))
    for (side in listOf(-1.5f, 1.5f)) drawLine(ink.colors.surface, Offset(x + side * ink.hair, top + 4 * ink.hair), Offset(x + side * ink.hair, top + h - 4 * ink.hair), ink.hair)
}

/** A text on the x axis: a step's label, or a value on a ground of its own. */
internal class AxisText(val text: String, val left: Float, val width: Float) {
    fun near(from: Float, to: Float, apart: Float) = from < left + width + apart && to > left - apart
}

/** What stands on the x axis: its steps with the labels there is room for, the marker's place and the ends of the range. */
internal class AxisTexts(val ticks: List<Float>, val labels: List<AxisText>, val marker: AxisText?, val range: AxisText?)

internal fun axisTexts(ctl: StackController, l: StackLayout, ink: ChartInk, marker: Double?, range: ClosedFloatingPointRange<Double>?): AxisTexts {
    val state = ctl.state
    val leftEnd = l.left - 6 * ink.hair
    val apart = 6 * ink.hair
    fun flag(text: String, at: Float): AxisText {
        val w = ink.flagWidth(text)
        return AxisText(text, (at - w / 2).coerceIn(leftEnd, max(leftEnd, l.size.width - w)), w)
    }
    val markerFlag = marker?.let { flag(ctl.text(it), ctl.x(l, it)) }
    // The range's ends stand under its middle, beside the marker's place where the two would meet, or else not at all.
    val rangeFlag = range?.takeIf { it.endInclusive >= state.visible.start && it.start <= state.visible.endInclusive }?.let { r ->
        val a = max(ctl.x(l, r.start), l.left)
        val z = min(ctl.x(l, r.endInclusive), l.left + l.columns)
        val f = flag(Texts.charts.range(from = ctl.text(r.start), to = ctl.text(r.endInclusive)), (a + z) / 2)
        when {
            f.left + f.width > l.size.width + ink.hair -> null
            markerFlag == null || !markerFlag.near(f.left, f.left + f.width, apart) -> f
            else -> listOf(markerFlag.left + markerFlag.width + apart, markerFlag.left - apart - f.width)
                .filter { it >= leftEnd && it + f.width <= l.size.width }
                .minByOrNull { abs(it - f.left) }?.let { AxisText(f.text, it, f.width) }
        }
    }
    val flags = listOfNotNull(markerFlag, rangeFlag)

    val view = AxisScale(ctl.axis, state.visible.start, state.visible.endInclusive)
    val address = ctl.axis.kind == ChartAxis.Kind.Address
    // As many as have room by the width of the labels that these steps have: fewer digits make room for more steps.
    var most = (l.columns / ink.px(ChartSpec.LabelApart)).toInt().coerceIn(1, ChartSpec.MAX_X_PIECES)
    var steps: List<Double>
    var texts: List<String>
    while (true) {
        steps = view.steps(most)
        texts = if (address) steps.map(ctl::text) else view.labels(steps)
        val widest = texts.maxOfOrNull { ink.width(it, ink.tick) } ?: 0f
        val fit = (l.columns / (widest + ink.px(ChartSpec.LabelApart))).toInt().coerceAtLeast(1)
        if (most == 1 || steps.size - 1 <= fit) break
        most = min(most - 1, max(fit, most / 2))
    }
    val ticks = steps.map { ctl.x(l, it).roundToInt() + 0.5f }
    val labels = mutableListOf<AxisText>()
    steps.forEachIndexed { i, _ ->
        val w = ink.width(texts[i], ink.tick)
        val from = l.left - 8 * ink.hair
        val left = (ticks[i] - w / 2).coerceIn(from, max(from, l.size.width - w))
        val last = labels.lastOrNull()
        if ((last != null && left < last.left + last.width + 10 * ink.hair) || flags.any { it.near(left, left + w, apart) }) return@forEachIndexed
        labels += AxisText(texts[i], left, w)
    }
    return AxisTexts(ticks, labels, markerFlag, rangeFlag)
}

private fun DrawScope.drawAxis(ctl: StackController, l: StackLayout, ink: ChartInk, marker: Double?, range: ClosedFloatingPointRange<Double>?) {
    val c = ink.colors
    val base = l.base
    val top = base + 6 * ink.hair
    val texts = axisTexts(ctl, l, ink, marker, range)
    for (x in texts.ticks) drawLine(c.lineStrong, Offset(x, base), Offset(x, base + ink.px(ChartSpec.TickLength)), ink.hair)
    for (t in texts.labels) ink.put(this, t.text, ink.tick, t.left, top)
    texts.range?.let { ink.flag(this, it.text, it.left, top, c.signalSoft, c.signal) }
    texts.marker?.let {
        val x = ctl.x(l, marker!!)
        val tip = Path().apply {
            moveTo(x - 4 * ink.hair, top)
            lineTo(x, top - 5 * ink.hair)
            lineTo(x + 4 * ink.hair, top)
            close()
        }
        drawPath(tip, c.ink)
        ink.flag(this, it.text, it.left, top, c.ink, c.surface)
    }
    ctl.axis.fullTitle?.let { ink.put(this, it, ink.tick, l.left + l.columns / 2f, top + 17 * ink.hair, 0.5f, color = c.inkMuted, most = l.size.width) }
}

/** The free space beside the lines of [box] under columns [from] to [to], for the box at the pointer: null for stacked series, which fill all. */
internal fun PlotBox.linesBetween(ctl: StackController, l: StackLayout, from: Float, to: Float): ClosedFloatingPointRange<Float>? {
    if (plot.stacked) return null
    var top = Float.POSITIVE_INFINITY
    var bottom = Float.NEGATIVE_INFINITY
    val a = (from - l.left).toInt().coerceIn(0, l.columns - 1)
    val z = (to - l.left).toInt().coerceIn(a, l.columns - 1)
    val v = ctl.state.visible
    for (s in plot.series) {
        val r = ctl.columns.of(s.data, v.start, v.endInclusive, l.columns)
        for (i in a..z) {
            if (r.mean[i].isNaN()) continue
            top = min(top, y(r.high[i].toDouble()))
            bottom = max(bottom, y(r.low[i].toDouble()))
        }
    }
    return if (top > bottom) null else top..bottom
}

