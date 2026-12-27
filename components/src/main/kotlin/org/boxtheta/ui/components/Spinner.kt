package org.boxtheta.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import org.boxtheta.ui.theme.btContentColor

/** Spinner sizes (`sm` is the one inside a loading Button). */
public enum class SpinnerSize { Sm, Md, Lg }

/** Spinner geometry and timing from bundle.css (no tokens exist for them). */
internal object SpinnerSpec {
    /** `.bt-spinner-sm .bt-spinner-cell` 3×8, `.bt-spinner-cell` 4×10, `.bt-spinner-lg .bt-spinner-cell` 6×16. */
    fun cell(size: SpinnerSize): DpSize = when (size) {
        SpinnerSize.Sm -> DpSize(3.dp, 8.dp)
        SpinnerSize.Md -> DpSize(4.dp, 10.dp)
        SpinnerSize.Lg -> DpSize(6.dp, 16.dp)
    }

    /** bundle.js: `p.label || 'Loading'`, in a visually hidden `.bt-vh` span. */
    val DEFAULT_LABEL: String get() = Texts.controls.spinner.loading

    /** `.bt-spinner { gap: 2px }`; the `gap: 3px` of `.bt-spinner-lg .bt-spinner-cell` sits on a non-flex cell and has no effect. */
    val Gap = 2.dp
    /** `.bt-spinner-cell { opacity: .25 }` and `@keyframes bt-step { 33% { opacity: .25 } }`. */
    const val DIM_ALPHA = 0.25f
    /** `animation: bt-step 900ms steps(1) infinite`. */
    const val PERIOD_MILLIS = 900
    /** `@media (prefers-reduced-motion: reduce) { .bt-spinner-cell { animation-duration: 2.7s } }`. */
    const val REDUCED_PERIOD_MILLIS = 2700
    /** `@keyframes bt-step { 0% { opacity: 1 } 33% { opacity: .25 } }` with `steps(1)`: lit for the first 33 %. */
    const val LIT_FRACTION = 0.33
    /** `:nth-child(2) { animation-delay: 300ms }`, `:nth-child(3) { animation-delay: 600ms }`. */
    val DELAYS_MILLIS = longArrayOf(0, 300, 600)

    /** Whether [cell] is lit [elapsedMillis] after the animation started (before its delay a cell is dim). */
    fun lit(cell: Int, elapsedMillis: Long, periodMillis: Int): Boolean {
        val t = elapsedMillis - DELAYS_MILLIS[cell]
        if (t < 0) return false
        return (t % periodMillis) < LIT_FRACTION * periodMillis
    }

    fun mask(elapsedMillis: Long, periodMillis: Int): Int =
        (0..2).fold(0) { m, i -> if (lit(i, elapsedMillis, periodMillis)) m or (1 shl i) else m }

    /** The next time after [elapsedMillis] at which any cell changes. */
    fun nextChange(elapsedMillis: Long, periodMillis: Int): Long {
        val litMillis = Math.ceil(LIT_FRACTION * periodMillis).toLong()
        return DELAYS_MILLIS.minOf { d ->
            if (elapsedMillis < d) d else {
                val cycleStart = d + (elapsedMillis - d) / periodMillis * periodMillis
                val off = cycleStart + litMillis
                if (off > elapsedMillis) off else cycleStart + periodMillis
            }
        }
    }
}

/**
 * Three cells stepping in sequence, like a busy register (`.bt-spinner`), for short or unknown inline waits.
 * Inherits the content colour (CSS `currentColor`) unless [color] is given. [label] is the status text for
 * assistive technology: the spinner is a polite live region (`role="status"`) and reports itself busy (an
 * indeterminate progress indicator). Under reduced motion it steps three times slower, as bundle.css does; in
 * frozen renders it shows the t = 0 frame (first cell lit, the others at 25 %). For a panel or a region that is loading
 * use [MatrixSpinner], for a full screen or a whole view [Loader].
 */
@Composable
public fun Spinner(
    modifier: Modifier = Modifier,
    size: SpinnerSize = SpinnerSize.Md,
    label: String = SpinnerSpec.DEFAULT_LABEL,
    color: Color = Color.Unspecified,
) {
    SpinnerCells(modifier, size, label, color, busySemantics = true)
}

/**
 * The spinner's cells. [busySemantics] adds the indeterminate progress state; a loading Button leaves it out, so
 * the button stays a button for assistive technology and reports busy through its own state description.
 */
@Composable
internal fun SpinnerCells(modifier: Modifier, size: SpinnerSize, label: String, color: Color, busySemantics: Boolean) {
    val fill = color.takeOrElse { btContentColor() }
    val period = if (Bt.reducedMotion) SpinnerSpec.REDUCED_PERIOD_MILLIS else SpinnerSpec.PERIOD_MILLIS
    val mask = remember { mutableIntStateOf(SpinnerSpec.mask(0, period)) }
    if (!LocalBtFrozenAnimations.current) {
        LaunchedEffect(period) {
            val start = withInfiniteAnimationFrameMillis { it }
            while (true) {
                val elapsed = withInfiniteAnimationFrameMillis { it } - start
                mask.intValue = SpinnerSpec.mask(elapsed, period)
                delay((SpinnerSpec.nextChange(elapsed, period) - elapsed).coerceAtLeast(1))
            }
        }
    }
    val cell = SpinnerSpec.cell(size)
    Row(
        modifier
            .btProbe("bt-spinner")
            .semantics {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
                if (busySemantics) progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
            },
        horizontalArrangement = Arrangement.spacedBy(SpinnerSpec.Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) { i ->
            Spacer(
                Modifier
                    .btProbe("bt-spinner-cell")
                    .size(cell)
                    .drawBehind { drawRect(fill, alpha = if (mask.intValue and (1 shl i) != 0) 1f else SpinnerSpec.DIM_ALPHA) },
            )
        }
    }
}
