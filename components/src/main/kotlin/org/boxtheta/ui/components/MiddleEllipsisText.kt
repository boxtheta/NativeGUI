package org.boxtheta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.components.primitives.hardBreak
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btContentColor
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt

/** MiddleEllipsisText's own values. */
internal object MiddleEllipsisSpec {
    /** Stands for what is left out. */
    const val ELLIPSIS = "…"

    /** Of a longer text this many characters are measured first, so that one that is far too long is never laid out whole. */
    const val PROBE = 256
}

/**
 * One line of [text] that gives way in its middle where there is no room for all of it: `/work/…/routed.bit`. For
 * paths and file names, whose ends say the most. (Compose's `TextOverflow.MiddleEllipsis` cuts at the end on the
 * desktop, as of Compose 1.13.)
 *
 * In a right-to-left layout it is a value: `/work/a.csv` begins with its slash there too, and stands at the right. It runs
 * in the direction of its first letter, from left to right when it has none or begins with a slash or a signed number. A
 * `textDirection` of the [style] is taken instead.
 *
 * With room enough it is drawn as [BtText][org.boxtheta.ui.theme.BtText] draws a value, and is as wide as the text. Else it
 * is as much of the text's start and of its end as there is room for around a "…". The end gets [endShare] of that
 * room, from 0 (nothing: the text is cut at its end) to 1 (all of it: cut at its start), and the start gets the rest.
 * Each gets half by default; two thirds keep more of a long last name in a path. What a reader takes for one
 * character (an emoji made of several, a letter with its accents) is never cut in two. Where there is no room for
 * anything of the text, it is the "…" alone.
 *
 * It takes the width it needs up to what its parent allows, so in a Row give it a weight (`weight(1f, fill = false)`
 * to be no wider than the text) for the other children to keep theirs. Its widest intrinsic width is that of the whole
 * text, its narrowest that of the "…". A line break in [text] is drawn as a space.
 *
 * Assistive technology is told the whole text. Where the middle matters to the eye too, put a [Tooltip] with the text
 * around it. Unlike BtText it is not selectable in a SelectionContainer: what is drawn is not what one would copy.
 */
@Composable
public fun MiddleEllipsisText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalBtTextStyle.current ?: Bt.type.body,
    color: Color = Color.Unspecified,
    endShare: Float = 0.5f,
) {
    val c = color.takeOrElse { style.color.takeOrElse { btContentColor() } }
    val measurer = rememberTextMeasurer(cacheSize = 0) // what is worth keeping is kept in the line
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Only what the widths depend on: a new colour draws the same line again.
    val line = remember(text, style, endShare, measurer, density, direction) {
        val own = if (style.textDirection == TextDirection.Unspecified) style.forValue(text, direction) else style
        MiddleEllipsisLine(text, own, endShare, measurer)
    }
    Layout(
        modifier.semantics { this.text = AnnotatedString(text) }.drawBehind { line.shown?.let { drawText(it, c) } },
        line,
    )
}

/** Measures the line of a [MiddleEllipsisText], and holds what of it is [shown] at the width it was last measured for. */
private class MiddleEllipsisLine(
    text: String,
    private val style: TextStyle,
    endShare: Float,
    private val measurer: TextMeasurer,
) : MeasurePolicy {
    private val line = if (hardBreak.containsMatchIn(text)) text.replace(hardBreak, " ") else text
    private val cut by lazy(LazyThreadSafetyMode.NONE) { MiddleCut(line, endShare, ::width) }

    /**
     * [style], in the direction of the whole line: the direction may follow from the text's first letters, and those
     * may be among what is left out.
     */
    private val directed by lazy(LazyThreadSafetyMode.NONE) {
        val start = layout(line.take(MiddleEllipsisSpec.PROBE), style).multiParagraph
        style.copy(textDirection = if (start.getParagraphDirection(0) == ResolvedTextDirection.Rtl) TextDirection.Rtl else TextDirection.Ltr)
    }

    /** What is drawn. State for the drawing, which a new one brings about; measuring reads [measured], or it would too. */
    var shown: TextLayoutResult? by mutableStateOf(null, referentialEqualityPolicy())
        private set
    private var measured: TextLayoutResult? = null
    private var measuredFor: Constraints? = null

    private fun layout(s: String, style: TextStyle, constraints: Constraints = Constraints()): TextLayoutResult =
        measurer.measure(s, style, softWrap = false, maxLines = 1, constraints = constraints)

    /** The width in whole pixels that [s] is given in a layout. */
    private fun width(s: String): Int = ceil(layout(s, directed).multiParagraph.maxIntrinsicWidth).toInt()

    private fun at(room: Int): String = if (room == Constraints.Infinity) line else cut.at(room)

    override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
        val result = measured?.takeIf { measuredFor == constraints }
            ?: layout(at(constraints.maxWidth), directed, constraints).also {
                measured = it
                measuredFor = constraints
                shown = it
            }
        val baselines = mapOf<AlignmentLine, Int>(
            FirstBaseline to result.firstBaseline.roundToInt(),
            LastBaseline to result.lastBaseline.roundToInt(),
        )
        return layout(result.size.width, result.size.height, baselines) {}
    }

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int = cut.whole
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
        minOf(cut.whole, cut.dots)
    override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int = height(width)
    override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int = height(width)

    private fun height(width: Int): Int = layout(at(width), directed).size.height
}

/** Cuts [line] in its middle, by what [width] says of the width of a string; [endShare] as for [MiddleEllipsisText]. */
internal class MiddleCut(private val line: String, private val endShare: Float, private val width: (String) -> Int) {
    init {
        require(endShare in 0f..1f) { "endShare is from 0 to 1, was $endShare" }
    }

    /** The width of the whole line. */
    val whole: Int by lazy(LazyThreadSafetyMode.NONE) { width(line) }

    /** The width of the "…". */
    val dots: Int by lazy(LazyThreadSafetyMode.NONE) { width(MiddleEllipsisSpec.ELLIPSIS) }

    /** Where the characters begin, as a reader counts them (an emoji of several is one, since JDK 20), and the line's end. */
    private val bounds: IntArray by lazy(LazyThreadSafetyMode.NONE) {
        val characters = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(line) }
        generateSequence(characters.first()) { characters.next().takeIf { it != BreakIterator.DONE } }.toList().toIntArray()
    }

    private var lastRoom = -1
    private var last = ""

    /**
     * The line as it is shown in [room] pixels: whole, or the most of its start and end that fit around a "…", which
     * is there in any case.
     */
    fun at(room: Int): String {
        if (room != lastRoom) {
            last = if (fits(room)) line else cut(room)
            lastRoom = room
        }
        return last
    }

    private fun cut(room: Int): String {
        val most = bounds.size - 2 // one character less than all
        fun ends(start: Int, end: Int) =
            line.substring(0, bounds[start]) + MiddleEllipsisSpec.ELLIPSIS + line.substring(bounds[bounds.lastIndex - end])
        if (most < 1 || dots >= room) return MiddleEllipsisSpec.ELLIPSIS
        val forEnd = ((room - dots) * endShare).toInt()
        var end = most(0, most) { width(line.substring(bounds[bounds.lastIndex - it])) <= forEnd }
        while (end > 0 && width(ends(0, end)) > room) end-- // the letters beside the "…" may stand otherwise than alone
        val start = if (endShare == 1f) 0 else most(0, most - end) { width(ends(it, end)) <= room }
        // What the start was too wide for may do for one more at the end.
        if (endShare > 0f) end = most(end, most - start) { width(ends(start, it)) <= room }
        return ends(start, end)
    }

    /** Whether the whole line fits into [room]. That of a very long one is not measured when its start is too wide. */
    private fun fits(room: Int): Boolean =
        (line.length <= MiddleEllipsisSpec.PROBE || width(line.take(MiddleEllipsisSpec.PROBE)) <= room) && whole <= room

    /**
     * The largest of [from]..[to] that [fits], as [from] does and as all below one that fits do. In steps that double and
     * then halve, so that nothing much longer than what fits is ever measured.
     */
    private inline fun most(from: Int, to: Int, fits: (Int) -> Boolean): Int {
        var good = from
        var bad = to + 1
        var step = 1
        while (good + step < bad) {
            if (fits(good + step)) good += step else bad = good + step
            step *= 2
        }
        while (bad - good > 1) {
            val middle = (good + bad) ushr 1
            if (fits(middle)) good = middle else bad = middle
        }
        return good
    }
}
