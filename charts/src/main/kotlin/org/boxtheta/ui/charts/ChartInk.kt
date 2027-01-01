package org.boxtheta.ui.charts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.components.Status
import org.boxtheta.ui.components.colors
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtColors
import org.boxtheta.ui.theme.BtLanguage
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtStroke
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** The colours and text styles of a chart, and drawing with them. All lengths are pixels, all places from the left. */
internal class ChartInk(
    val colors: BtColors,
    private val measurer: TextMeasurer,
    val tick: TextStyle,
    val name: TextStyle,
    val label: TextStyle,
    val states: Map<Status, Color>,
    val density: Density,
) {
    val hair: Float = with(density) { BtStroke.strokeHairline.toPx() }
    fun px(d: Dp): Float = with(density) { d.toPx() }

    fun layout(text: String, style: TextStyle, most: Float = Float.POSITIVE_INFINITY): TextLayoutResult = measurer.measure(
        text, style, TextOverflow.Ellipsis, softWrap = false, maxLines = 1,
        constraints = if (most == Float.POSITIVE_INFINITY) Constraints() else Constraints(maxWidth = max(0, ceil(most).toInt())),
        density = density,
    )

    fun width(text: String, style: TextStyle): Float = layout(text, style).size.width.toFloat()

    /**
     * Draws [text] on whole pixels, at most [most] wide. [ax], [ay]: which part of it stands at the place (0 left or top,
     * 0.5 the middle, 1 right or bottom).
     */
    fun put(
        d: DrawScope, text: String, style: TextStyle, x: Float, y: Float, ax: Float = 0f, ay: Float = 0f,
        color: Color = style.color, most: Float = Float.POSITIVE_INFINITY,
    ): Rect {
        val l = layout(text, style, most)
        val at = Offset((x - ax * l.size.width).roundToInt().toFloat(), (y - ay * l.size.height).roundToInt().toFloat())
        d.drawText(l, color, at)
        return Rect(at, Size(l.size.width.toFloat(), l.size.height.toFloat()))
    }

    /** A value on a filled ground, as the marker's on the axis: [left] is the ground's edge, [top] the text's. */
    fun flag(d: DrawScope, text: String, left: Float, top: Float, ground: Color, ink: Color) {
        val l = layout(text, tick)
        val pad = px(FlagPad)
        val radius = CornerRadius(px(BtRadius.radiusSm))
        d.drawRoundRect(ground, Offset(left, top - hair), Size(l.size.width + 2 * pad, l.size.height + 2 * hair), radius)
        d.drawText(l, ink, Offset((left + pad).roundToInt().toFloat(), top.roundToInt().toFloat()))
    }

    fun flagWidth(text: String): Float = width(text, tick) + 2 * px(FlagPad)

    companion object {
        private val FlagPad = Dp(5f)
    }
}

@Composable
internal fun rememberChartInk(): ChartInk {
    val c = Bt.colors
    val type = Bt.type
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(TEXTS_KEPT)
    val states = Status.entries.associateWith { it.colors().mark }
    // The language is a key, because a digit's form and the direction of a text may go with it.
    return remember(c, type, density, measurer, BtLanguage.current) {
        val direction = TextStyle(textDirection = TextDirection.ContentOrLtr)
        ChartInk(
            c, measurer,
            tick = type.data.merge(TextStyle(fontSize = ChartSpec.TickFontSize, lineHeight = ChartSpec.TickLineHeight, color = c.inkFaint)).merge(direction),
            name = type.data.merge(TextStyle(fontSize = ChartSpec.NameFontSize, lineHeight = ChartSpec.NameLineHeight, color = c.inkMuted)).merge(direction),
            label = type.label.merge(TextStyle(color = c.inkMuted)).merge(direction),
            states = states,
            density = density,
        )
    }
}

/** Texts a chart keeps laid out: two axes, legends and the values in the cells of a table. */
private const val TEXTS_KEPT = 1024

/** How a series is drawn beside others: its colour, its shape and its dashes. */
internal class SeriesLook(val color: Color, val shape: Int, val dash: FloatArray?) {
    fun effect(ink: ChartInk): PathEffect? = dash?.let { d -> PathEffect.dashPathEffect(FloatArray(d.size) { d[it] * ink.density.density }) }

    companion object {
        /** The colours in their order; a series that names its own takes that one away from nobody. */
        private val ORDER = ChartColor.entries

        /** Dashes and gaps in dp. The first is for a series that is to be dashed, the others are for colours that come again. */
        private val DASHES = listOf(floatArrayOf(8f, 4f), floatArrayOf(4f, 4f), floatArrayOf(2f, 4f), floatArrayOf(10f, 3f, 2f, 3f))

        fun of(series: ChartSeries, index: Int, colors: BtColors): SeriesLook {
            val dash = when {
                index >= ORDER.size -> DASHES[1 + (index / ORDER.size - 1) % (DASHES.size - 1)]
                series.dashed -> DASHES[0]
                else -> null
            }
            return SeriesLook((series.color ?: ORDER[index % ORDER.size]).of(colors), index % SHAPES, dash)
        }

        private const val SHAPES = 4
    }
}

/** A small filled shape (circle, square, diamond, triangle) with a ring of the ground around it. */
internal fun DrawScope.drawPoint(look: SeriesLook, at: Offset, radius: Float, ring: Float, ground: Color) {
    fun shape(k: Float) = Path().apply {
        when (look.shape) {
            0 -> addOval(Rect(at, k))
            1 -> addRect(Rect(at, k * 0.9f))
            2 -> corners(at, k * 1.25f, k * 1.25f, diamond = true)
            else -> corners(at, k * 1.2f, k * 1.1f, diamond = false)
        }
    }
    if (ring > 0f) drawPath(shape(radius + ring), ground)
    drawPath(shape(radius), look.color)
}

private fun Path.corners(at: Offset, w: Float, h: Float, diamond: Boolean) {
    moveTo(at.x, at.y - h)
    if (diamond) {
        lineTo(at.x + w, at.y)
        lineTo(at.x, at.y + h)
        lineTo(at.x - w, at.y)
    } else {
        lineTo(at.x + w, at.y + h * 0.85f)
        lineTo(at.x - w, at.y + h * 0.85f)
    }
    close()
}

/** The steps of a y axis from [left] to [right]: a hairline each, and its label where the last one leaves room. The axis itself is at [base]. */
internal fun DrawScope.drawSteps(ink: ChartInk, steps: List<AxisStep>, left: Float, right: Float, base: Float) {
    var last = Float.POSITIVE_INFINITY
    val axis = base.roundToInt() + 0.5f
    drawLine(ink.colors.lineStrong, Offset(left, axis), Offset(right, axis), ink.hair)
    for (s in steps) {
        val y = s.at.roundToInt() + 0.5f
        if (y != axis) drawLine(ink.colors.line, Offset(left, y), Offset(right, y), ink.hair)
        if (last - y >= ink.layout(s.text, ink.tick).size.height) {
            ink.put(this, s.text, ink.tick, left - ink.px(ChartSpec.LabelGap), y, 1f, 0.5f)
            last = y
        }
    }
}

/** A step of a y axis: its label and its height on the screen. */
internal class AxisStep(val text: String, val at: Float)

/** The steps of [scale] between [bottom] and [top], from the bottom. */
internal fun axisSteps(scale: AxisScale, top: Float, bottom: Float, ink: ChartInk, only: (Double) -> Boolean = { true }): List<AxisStep> {
    val most = ((bottom - top) / ink.px(ChartSpec.StepHeight)).toInt().coerceIn(1, ChartSpec.MAX_Y_PIECES)
    val steps = scale.steps(if (scale.axis.logarithmic) most + 2 else most).filter(only)
    return steps.zip(scale.labels(steps)) { v, text -> AxisStep(text, bottom - scale.place(v).toFloat() * (bottom - top)) }
}

/** Diagonal lines over a part whose values are missing, with [name] on the ground in its middle if it fits. */
internal fun DrawScope.drawHatched(ink: ChartInk, area: Rect, name: String) {
    if (area.width <= 0f) return
    clipRect(area.left, area.top, area.right, area.bottom) {
        val every = ink.px(ChartSpec.Hatch)
        var x = area.left - area.height
        while (x < area.right) {
            drawLine(ink.colors.line, Offset(x, area.bottom), Offset(x + area.height, area.top), ink.hair)
            x += every
        }
    }
    val w = ink.width(name, ink.tick)
    val pad = 5 * ink.hair
    if (w + 2 * pad > area.width) return
    val h = ink.layout(name, ink.tick).size.height
    drawRect(ink.colors.surface, Offset(area.center.x - w / 2 - pad, area.center.y - h / 2f - 2 * ink.hair), Size(w + 2 * pad, h + 4 * ink.hair))
    ink.put(this, name, ink.tick, area.center.x, area.center.y, 0.5f, 0.5f, ink.colors.inkMuted)
}
