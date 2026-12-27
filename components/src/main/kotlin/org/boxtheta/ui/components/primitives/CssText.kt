package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.layout
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ParentDataModifierNode
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A CSS line box of [lineHeight] for text whose line height is below its font's ascent + descent (e.g.
 * `line-height: 1`): the box is exactly [lineHeight] tall with the glyphs centred, as CSS's negative half-leading
 * does. Skia keeps the font's full height in that case, so without this the box comes out taller. Also works
 * when [lineHeight] is larger (the glyph box is centred in it). The baseline moves with the text.
 */
public fun Modifier.btCssLineBox(lineHeight: TextUnit): Modifier = layout { measurable, constraints ->
    val p = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
    val h = lineHeight.roundToPx()
    layout(p.width, h) { p.place(0, (h - p.height) / 2) }
}

/** Where a text layout starts a new line whatever its width (CR LF is one break; a CR alone is none). */
internal val hardBreak: Regex = Regex("\r\n|[\n\u000B\u000C\u2028\u2029]")

/**
 * The unrounded advance width of [text] in [style], in px at [density], trailing spaces and the last letter's
 * tracking included (CSS counts both), the same in either direction of the paragraph. Compose's text intrinsic widths
 * are this value rounded up to a whole pixel. A line break in [text] starts a new line, as the text layout does; the
 * widest line counts.
 */
public fun btCssTextAdvance(measurer: TextMeasurer, text: String, style: TextStyle, density: Density): Float =
    if (hardBreak.containsMatchIn(text)) text.split(hardBreak).maxOf { lineAdvance(measurer, it, style, density) }
    else lineAdvance(measurer, text, style, density)

private fun lineAdvance(measurer: TextMeasurer, line: String, style: TextStyle, density: Density): Float {
    // From the start of its box, where the caret and the edges below are counted from, wherever the style aligns it.
    val p = measurer.measure(line, style.copy(textAlign = TextAlign.Start), softWrap = false, maxLines = 1, density = density).multiParagraph
    val caret = p.getHorizontalPosition(line.length, true)
    // A right-to-left line starts at the right edge of its paragraph and is measured to its left end: the caret after
    // the last character, or the line's left edge where the text ends left to right.
    if (p.getParagraphDirection(0) == ResolvedTextDirection.Rtl) {
        val left = p.getLineLeft(0)
        return p.width - if (left < caret - 0.5f) left else caret
    }
    // Right-to-left words at the end of a left-to-right line: the caret stands before them, the line's right edge
    // after them. Else the caret: that edge leaves trailing spaces out, and can be a rounding error off.
    val right = p.getLineRight(0)
    return if (right > caret + 0.5f) right else caret
}

/**
 * The CSS min-content width of [text] in [style], in px at [density], unrounded: its widest space-separated word
 * (a space at a line end hangs). Compose's min intrinsic width is the same rounded up to a whole pixel.
 */
public fun btCssTextMinContent(measurer: TextMeasurer, text: String, style: TextStyle, density: Density): Float =
    text.split(' ', '\n', '\t').maxOfOrNull { if (it.isEmpty()) 0f else btCssTextAdvance(measurer, it, style, density) } ?: 0f

/**
 * The width the browser gives one line of [text] in [style] (the widest one, when it has line breaks): the fractional
 * advance sum ([btCssTextAdvance]) snapped to the nearest device pixel. Compose rounds every text box up to a whole
 * pixel, which makes labels with several text runs (pill, tag, key caps) up to 1–2 px wider than the reference at 1x.
 */
@Composable
public fun rememberBtTextWidth(text: String, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(text, style, density, measurer) {
        with(density) { btCssTextAdvance(measurer, text, style, density).roundToInt().toDp() }
    }
}

/**
 * Sizes a one-line text element to [rememberBtTextWidth] of [text] in [style] (pass the same text and style the
 * element draws, and `TextOverflow.Visible` so a glyph's last fraction of a pixel is not clipped).
 */
@Composable
public fun Modifier.btCssTextWidth(text: String, style: TextStyle): Modifier = this.width(rememberBtTextWidth(text, style))

// ── CSS inline formatting: strut, baselines, one line box ─────────────────────────────────────────────────────
//
// How Chrome (Blink LayoutNG, macOS) sizes a line box, which is what the reference renders:
//  1. Font metrics are rounded to whole CSS px: ascent = round(hhea.ascender × size / upm), descent likewise
//     (FontMetrics::AscentDescentWithHacks; on macOS no other adjustment applies to these fonts). Both fonts set
//     OS/2 USE_TYPO_METRICS and their typo and hhea values are identical, so the choice of table does not matter.
//  2. Every inline box, including the strut (the block's own font and line-height), gets the half-leading
//     floor((line-height − (ascent + descent)) / 2) above; the rest of the leading goes below
//     (CalculateLeadingSpace in inline_box_state.cc floors the half-leading to a whole px).
//  3. An atomic inline (inline-block, inline-flex) is aligned on its own baseline (`vertical-align: baseline`).
//     An inline-flex box's baseline is its first flex item's baseline when no item is baseline-aligned.
//  4. The line box spans from the highest top to the lowest bottom of the strut and the inline boxes: it is
//     max(above) + max(below), which can be fractional (the strut and the atomic inline do not share a half px).
//
// Worked example, the reference DataTable's StatusPill rows (captures.json, DataTable dark @1x: tr 41.5 tall,
// pill y − cell y = 61.5 − 52.5 = 9 = 0.5 half rule + 8 padding + 0.5):
//  - strut: Public Sans 14 px / 20 px. upm 2000, ascender 1900, descender −450: ascent 13.3 → 13, descent
//    3.15 → 3; half-leading floor((20 − 16) / 2) = 2 → 15 above the baseline, 5 below.
//  - pill: 24 px outer (22 + 2 × 1 border). First item `.bt-pill-glyph`: JetBrains Mono 9 px, `line-height: 1`.
//    upm 1000, ascender 1020, descender −300: ascent 9.18 → 9, descent 2.7 → 3; half-leading
//    floor((9 − 12) / 2) = floor(−1.5) = −2 → baseline 7 px into the 9 px glyph box. The glyph box is centred
//    in the 22 px content box (6.5) under the 1 px border: pill baseline 1 + 6.5 + 7 = 14.5 from its top,
//    24 − 14.5 = 9.5 below.
//  - line box: max(15, 14.5) + max(5, 9.5) = 24.5; the pill's top is 15 − 14.5 = 0.5 below the line's top.
//  - row: 0.5 + 8 + 24.5 + 8 + 0.5 (half rules, collapsed borders) = 41.5, exactly the reference.
// Without the floor in step 2 the pill would sit at 15 and the line box be 24; with unrounded metrics
// (15.075 above) it would be 24.575: only this model gives the reference's 24.5 and 0.5.

/**
 * A strut (the line box an inline formatting context starts with), in CSS px (= dp): [lineHeight] split into
 * [above] and [below] the baseline as Blink splits it (see the model above). [above] is also the baseline of one
 * line of text in this style, from the top of its line box.
 */
@Immutable
public class BtCssStrut(public val lineHeight: Float, public val above: Float) {
    public val below: Float get() = lineHeight - above

    /** The line box of this strut holding one atomic inline [childHeight] tall with its baseline [childBaseline] from its top. */
    public fun lineBox(childHeight: Float, childBaseline: Float): BtCssLineBox {
        val a = max(above, childBaseline)
        val b = max(below, childHeight - childBaseline)
        return BtCssLineBox(a + b, a)
    }

    override fun equals(other: Any?): Boolean = other is BtCssStrut && other.lineHeight == lineHeight && other.above == above
    override fun hashCode(): Int = 31 * lineHeight.hashCode() + above.hashCode()
    override fun toString(): String = "BtCssStrut(lineHeight=$lineHeight, above=$above)"
}

/** A line box [height] tall with its baseline [baseline] from its top (CSS px, fractional). */
@Immutable
public data class BtCssLineBox(val height: Float, val baseline: Float)

/** Font size at which the font's ascent and descent are read (Skia reports a whole-pixel line bottom). */
private const val METRICS_SIZE = 1000f

/**
 * The [BtCssStrut] of [style]: its font's ascent and descent at the style's size, rounded as Blink rounds them,
 * and its line height (CSS `normal`, ascent + descent, when the style has none). Reads the metrics through
 * [measurer] at 1000 px, where Skia's whole-pixel line bottom costs less than 0.001 px at text sizes.
 */
public fun btCssStrut(measurer: TextMeasurer, style: TextStyle, fontScale: Float = 1f): BtCssStrut {
    val css = Density(1f, fontScale)
    val size = with(css) { style.fontSize.toPx() }
    val probe = measurer.measure(
        "",
        style.copy(fontSize = (METRICS_SIZE / fontScale).sp, lineHeight = TextUnit.Unspecified),
        density = css,
    )
    val ascentEm = probe.firstBaseline / METRICS_SIZE
    val descentEm = (probe.multiParagraph.getLineBottom(0) - probe.firstBaseline) / METRICS_SIZE
    val ascent = (ascentEm * size).roundToInt().toFloat()
    val descent = (descentEm * size).roundToInt().toFloat()
    val lh = style.lineHeight
    val lineHeight = when {
        !lh.isSpecified -> ascent + descent
        lh.isSp -> with(css) { lh.toPx() }
        else -> lh.value * size
    }
    return BtCssStrut(lineHeight, ascent + floor((lineHeight - (ascent + descent)) / 2f))
}

/** [btCssStrut] of [style] (it must set `fontSize`; `lineHeight` as the CSS rule sets it). */
@Composable
public fun rememberBtCssStrut(style: TextStyle): BtCssStrut {
    val measurer = rememberTextMeasurer()
    val fontScale = LocalDensity.current.fontScale
    return remember(style, fontScale, measurer) { btCssStrut(measurer, style, fontScale) }
}

/**
 * Declares this element's CSS baseline, [baseline] below its top (an inline-block's or inline-flex's alignment
 * baseline), for a [BtCssInline] parent. The element must be the parent's direct layout child; a parent-data
 * modifier applied outside this one (e.g. a Row weight) replaces it.
 */
@Stable
public fun Modifier.btCssBaseline(baseline: Dp): Modifier = this then BtCssBaselineElement(baseline)

private class BtCssBaselineData(val baseline: Dp)

private class BtCssBaselineElement(val baseline: Dp) : ModifierNodeElement<BtCssBaselineNode>() {
    override fun create() = BtCssBaselineNode(baseline)
    override fun update(node: BtCssBaselineNode) { node.baseline = baseline }
    override fun equals(other: Any?) = other is BtCssBaselineElement && other.baseline == baseline
    override fun hashCode() = baseline.hashCode()
    override fun InspectorInfo.inspectableProperties() { name = "btCssBaseline"; value = baseline }
}

private class BtCssBaselineNode(var baseline: Dp) : Modifier.Node(), ParentDataModifierNode {
    override fun Density.modifyParentData(parentData: Any?): Any = BtCssBaselineData(baseline)
}

/** The CSS baseline a child declared with [btCssBaseline], in px, or null. */
private fun IntrinsicMeasurable.cssBaselinePx(density: Density): Float? =
    (parentData as? BtCssBaselineData)?.baseline?.let { with(density) { it.toPx() } }

/**
 * The exact (fractional) line box a [BtCssInline] laid out in its last measurement, in px: [height] and the top
 * of its first child, [childTop]. NaN until measured. A parent reads it right after measuring the inline, to
 * place it on a fractional position (a table carrying half pixels from row to row) or to add exact heights.
 */
@Stable
public class BtCssLineMetrics {
    public var height: Float = Float.NaN
        internal set
    public var childTop: Float = Float.NaN
        internal set
    public val isMeasured: Boolean get() = !height.isNaN()
}

/**
 * One CSS line: the strut of [strut] (its font and `lineHeight`) and the inline [content] on it, from the layout's
 * start, each child aligned on the line's baseline (`vertical-align: baseline`). A child that declares its CSS baseline
 * ([btCssBaseline]: a pill, a badge, a tag) sits on it and can make the line taller than the strut, by a fraction of a
 * pixel when the two baselines do not share a half pixel, as in the browser. A child that declares none is taken as
 * text set on the strut: centred on it, and the line is max(line height, child height).
 *
 * The line is as wide as its content (or the minimum width, the content placed by [horizontalAlignment]), and its
 * height is the exact line box rounded to whole pixels; [metrics] receives the exact values. No value here is
 * fixed: everything comes from the fonts' metrics and the child's declared baseline.
 */
@Composable
public fun BtCssInline(
    strut: TextStyle,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    metrics: BtCssLineMetrics? = null,
    content: @Composable () -> Unit,
) {
    BtCssInline(rememberBtCssStrut(strut), modifier, horizontalAlignment, metrics, content)
}

/** [BtCssInline] on a strut computed once by the caller (many lines in one style: table cells, list rows). */
@Composable
public fun BtCssInline(
    strut: BtCssStrut,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    metrics: BtCssLineMetrics? = null,
    content: @Composable () -> Unit,
) {
    val policy = remember(strut, horizontalAlignment, metrics) { BtCssInlinePolicy(strut, horizontalAlignment, metrics) }
    Layout(content, modifier, policy)
}

private class BtCssInlinePolicy(
    val strut: BtCssStrut,
    val align: Alignment.Horizontal,
    val metrics: BtCssLineMetrics?,
) : MeasurePolicy {
    /** Baseline of a child [h] px tall: declared, or centred on the strut as a line of text. */
    private fun Density.baselineOf(m: IntrinsicMeasurable, h: Float): Float =
        m.cssBaselinePx(this) ?: (strut.above * density - (strut.lineHeight * density - h) / 2f)

    /** The exact line box in px (height, baseline) of children [heights] tall. */
    private fun Density.line(children: List<IntrinsicMeasurable>, heights: List<Float>): BtCssLineBox {
        var above = strut.above * density
        var below = strut.below * density
        children.forEachIndexed { i, m ->
            val b = baselineOf(m, heights[i])
            above = max(above, b)
            below = max(below, heights[i] - b)
        }
        return BtCssLineBox(above + below, above)
    }

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        var remaining = constraints.maxWidth
        val placeables = measurables.map { m ->
            m.measure(Constraints(maxWidth = remaining, maxHeight = constraints.maxHeight)).also {
                if (remaining != Constraints.Infinity) remaining = max(0, remaining - it.width)
            }
        }
        val heights = placeables.map { it.height.toFloat() }
        val line = line(measurables, heights)
        val tops = List(placeables.size) { line.baseline - baselineOf(measurables[it], heights[it]) }
        metrics?.let {
            it.height = line.height
            it.childTop = tops.firstOrNull() ?: 0f
        }
        val contentWidth = placeables.sumOf { it.width }
        val width = contentWidth.coerceIn(constraints.minWidth, constraints.maxWidth)
        val height = line.height.roundToInt().coerceIn(constraints.minHeight, constraints.maxHeight)
        return layout(width, height) {
            val left = align.align(contentWidth, width, layoutDirection)
            // from the layout's start: x counts from the right in a right-to-left one, as placeRelative does
            var x = if (layoutDirection == LayoutDirection.Ltr) left else width - left - contentWidth
            placeables.forEachIndexed { i, p ->
                p.placeRelative(x, tops[i].roundToInt())
                x += p.width
            }
        }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.sumOf { it.minIntrinsicWidth(height) }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        measurables.sumOf { it.maxIntrinsicWidth(height) }

    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        line(measurables, measurables.map { it.minIntrinsicHeight(width).toFloat() }).height.roundToInt()

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
        line(measurables, measurables.map { it.maxIntrinsicHeight(width).toFloat() }).height.roundToInt()
}
