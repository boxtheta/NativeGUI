package org.boxtheta.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.rememberBtAnimationClock
import kotlin.math.roundToInt

/** MatrixSpinner sizes: `Sm` 31 × 21, `Md` 62 × 42, `Lg` 93 × 63 dp. */
public enum class MatrixSpinnerSize { Sm, Md, Lg }

/** How the change crosses a [MatrixSpinner]: `Shuttle` row by row, `Sweep` diagonal by diagonal. They mean the same. */
public enum class MatrixSpinnerPattern { Shuttle, Sweep }

/** MatrixSpinner geometry and timing from bundle.css (no tokens exist for them). Every length is a multiple of [unit]. */
internal object MatrixSpinnerSpec {
    /** `.bt-matrix-sm { --bt-mx-u: 1px }`, `-md` 2px, `-lg` 3px. */
    fun unit(size: MatrixSpinnerSize): Dp = when (size) {
        MatrixSpinnerSize.Sm -> 1.dp
        MatrixSpinnerSize.Md -> 2.dp
        MatrixSpinnerSize.Lg -> 3.dp
    }

    /** Rows and columns of cells. */
    const val SIDE = 4
    /** `.bt-matrix-cell { width: 3u }` and `.bt-matrix-grid { gap: 1u }`. */
    const val CELL = 3
    const val PITCH = CELL + 1
    const val GRID = SIDE * PITCH - 1
    /** `.bt-matrix-frame { padding: 3u 8u }` around the grid. */
    const val FRAME_WIDTH = GRID + 2 * 8
    const val FRAME_HEIGHT = GRID + 2 * 3
    /** `.bt-matrix-frame::before { width: 6u; border: 2u solid }`, without its inner side. */
    const val ARM = 6
    const val STROKE = 2
    /** `--bt-mx-hollow: inset 0 0 0 1u`, `--bt-mx-filled: inset 0 0 0 1.5u`: a ring that has grown until its hole is closed. */
    const val HOLLOW_RING = 1f
    const val FILLED_RING = 1.5f

    /** bundle.js: `p.label || 'Loading'`. */
    val DEFAULT_LABEL: String get() = Texts.controls.matrixSpinner.loading

    /** `animation: 2s cubic-bezier(.2, 0, 0, 1) infinite`; a cell takes 15 % of it to change. */
    const val PERIOD_MILLIS = 2000
    const val CHANGE_MILLIS = 300
    val ChangeEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** When the way back begins, at the row or diagonal that changed last. */
    const val BACK_MILLIS = 1000

    /** Whether the cell rests filled: a plain weave, like a chessboard, with the first cell filled. */
    fun restsFilled(row: Int, column: Int): Boolean = (row + column) % 2 == 0

    /** Which step of the crossing changes the cell. */
    fun step(pattern: MatrixSpinnerPattern, row: Int, column: Int): Int = when (pattern) {
        MatrixSpinnerPattern.Shuttle -> row
        MatrixSpinnerPattern.Sweep -> row + column
    }

    private fun lastStep(pattern: MatrixSpinnerPattern): Int = step(pattern, SIDE - 1, SIDE - 1)

    private fun stepMillis(pattern: MatrixSpinnerPattern): Int = when (pattern) {
        MatrixSpinnerPattern.Shuttle -> 100
        MatrixSpinnerPattern.Sweep -> 60
    }

    /**
     * How far the cells of [step] have turned to the other kind [elapsedMillis] into the animation, 0 to 1 (the
     * keyframes `bt-matrix-shuttle-0` to `-3` and `bt-matrix-sweep-0` to `-6`): one step after the other on the way
     * out, and in the opposite order on the way back.
     */
    fun turned(pattern: MatrixSpinnerPattern, step: Int, elapsedMillis: Long): Float {
        val t = (elapsedMillis % PERIOD_MILLIS).toInt()
        val out = step * stepMillis(pattern)
        val back = BACK_MILLIS + (lastStep(pattern) - step) * stepMillis(pattern)
        fun change(from: Int) = ChangeEasing.transform(((t - from) / CHANGE_MILLIS.toFloat()).coerceIn(0f, 1f))
        return if (t < back) change(out) else 1f - change(back)
    }
}

/**
 * A panel or a region is loading, and nobody knows for how long (`.bt-matrix`): square brackets around a 4 × 4 weave of
 * filled cells (`signal`) and hollow ones. Every 2 s a change crosses the cells and inverts them, rests, and comes back
 * the way it went; [pattern] is by rows or by diagonals. Under reduced motion the cells hold still and fade gently.
 *
 * Use it where a [Spinner] is too small to be noticed and a [Loader] is too much: a panel, a card, a table or a pane
 * that waits for its data. Where progress is known use [ProgressBar].
 *
 * [label] is the status text, announced politely and reported busy; [showLabel] also shows it under the matrix.
 * [color] is that of the brackets and the hollow cells, `ink` unless it is given: like the [Loader] it does not take the
 * content colour around it. In a right-to-left layout it is mirrored, so the first cell is at the top right.
 */
@Composable
public fun MatrixSpinner(
    modifier: Modifier = Modifier,
    size: MatrixSpinnerSize = MatrixSpinnerSize.Md,
    pattern: MatrixSpinnerPattern = MatrixSpinnerPattern.Shuttle,
    label: String = MatrixSpinnerSpec.DEFAULT_LABEL,
    showLabel: Boolean = false,
    color: Color = Color.Unspecified,
) {
    val ink = color.takeOrElse { Bt.colors.ink }
    val unit = MatrixSpinnerSpec.unit(size)
    Column(
        modifier.btProbe("bt-matrix").loaderStatus(label),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BtSpace.space3),
    ) {
        Box(
            Modifier
                .btProbe("bt-matrix-frame")
                .size(unit * MatrixSpinnerSpec.FRAME_WIDTH, unit * MatrixSpinnerSpec.FRAME_HEIGHT)
                .drawBehind { drawBrackets(ink, unit.toPx()) },
            contentAlignment = Alignment.Center,
        ) { MatrixCells(unit, pattern, ink, Bt.colors.signal) }
        if (showLabel) LoaderLabel(label, "bt-matrix-label")
    }
}

/** The two brackets, each of three bars that do not overlap, so that a translucent colour is even. */
private fun DrawScope.drawBrackets(color: Color, unit: Float) {
    val stroke = (MatrixSpinnerSpec.STROKE * unit).roundToInt().toFloat()
    val arm = (MatrixSpinnerSpec.ARM * unit).roundToInt() - stroke
    for (x in listOf(0f, size.width - stroke)) drawRect(color, Offset(x, 0f), Size(stroke, size.height))
    for (x in listOf(stroke, size.width - stroke - arm)) for (y in listOf(0f, size.height - stroke)) drawRect(color, Offset(x, y), Size(arm, stroke))
}

/** `.bt-matrix-grid`: the cells. Each begins and ends on a whole pixel, so that they are sharp at any scale of the screen. */
@Composable
private fun MatrixCells(unit: Dp, pattern: MatrixSpinnerPattern, ink: Color, signal: Color) {
    val clock = rememberBtAnimationClock()
    val reduced = Bt.reducedMotion
    Layout(
        content = {
            for (row in 0 until MatrixSpinnerSpec.SIDE) for (column in 0 until MatrixSpinnerSpec.SIDE) {
                MatrixCell(unit, ink, signal, MatrixSpinnerSpec.restsFilled(row, column), MatrixSpinnerSpec.step(pattern, row, column), pattern, clock, reduced)
            }
        },
        modifier = Modifier
            .btProbe("bt-matrix-grid")
            .then(if (reduced) Modifier.graphicsLayer { alpha = LoaderSpec.calmAlpha(clock.value) } else Modifier),
    ) { cells, _ ->
        val u = unit.toPx()
        fun edge(units: Int) = (units * u).roundToInt()
        val starts = List(MatrixSpinnerSpec.SIDE) { edge(it * MatrixSpinnerSpec.PITCH) }
        val sizes = List(MatrixSpinnerSpec.SIDE) { edge(it * MatrixSpinnerSpec.PITCH + MatrixSpinnerSpec.CELL) - starts[it] }
        val placed = cells.mapIndexed { i, cell -> cell.measure(Constraints.fixed(sizes[i % MatrixSpinnerSpec.SIDE], sizes[i / MatrixSpinnerSpec.SIDE])) }
        val side = edge(MatrixSpinnerSpec.GRID)
        layout(side, side) {
            placed.forEachIndexed { i, cell -> cell.placeRelative(starts[i % MatrixSpinnerSpec.SIDE], starts[i / MatrixSpinnerSpec.SIDE]) }
        }
    }
}

@Composable
private fun MatrixCell(
    unit: Dp,
    ink: Color,
    signal: Color,
    restsFilled: Boolean,
    step: Int,
    pattern: MatrixSpinnerPattern,
    clock: State<Long>,
    reduced: Boolean,
) {
    Spacer(
        Modifier.btProbe("bt-matrix-cell").drawBehind {
            val turned = if (reduced) 0f else MatrixSpinnerSpec.turned(pattern, step, clock.value)
            drawCell(if (restsFilled) 1f - turned else turned, unit.toPx(), ink, signal)
        },
    )
}

/** A cell that is [filled] from 0 (a ring of [ink]) to 1 (a square of [signal]): the ring grows inwards and changes its colour. */
private fun DrawScope.drawCell(filled: Float, unit: Float, ink: Color, signal: Color) {
    val color = mixed(ink, signal, filled)
    val ring = unit * (MatrixSpinnerSpec.HOLLOW_RING + (MatrixSpinnerSpec.FILLED_RING - MatrixSpinnerSpec.HOLLOW_RING) * filled)
    val hole = Rect(Offset.Zero, size).deflate(ring)
    if (filled >= 1f || hole.width <= 0f || hole.height <= 0f) {
        drawRect(color)
        return
    }
    drawPath(
        Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addRect(hole)
        },
        color,
    )
}

/** Between two colours as CSS animates them, by their sRGB values (Compose's `lerp` goes through Oklab). */
private fun mixed(from: Color, to: Color, by: Float): Color {
    fun f(a: Float, b: Float) = a + (b - a) * by
    return Color(f(from.red, to.red), f(from.green, to.green), f(from.blue, to.blue), f(from.alpha, to.alpha))
}
