package org.boxtheta.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.rememberBtAnimationClock

/**
 * A CSS width for a [Skeleton] line (`index.d.ts` `width?: string`): a fixed length or a percentage of the
 * skeleton's own width, which fills its container as the web version's block does.
 */
@Immutable
public sealed interface SkeletonWidth {
    /** A fixed width, e.g. `'120px'`. */
    public data class Fixed(val width: Dp) : SkeletonWidth

    /** A share of the container width, e.g. `'40%'` is `Percent(40f)`. */
    public data class Percent(val percent: Float) : SkeletonWidth

    public companion object {
        /** `'100%'`, the default. */
        public val Full: SkeletonWidth = Percent(100f)
    }
}

/** Skeleton values bundle.css and bundle.js set without a token. */
internal object SkeletonSpec {
    /** `.bt-skel { height: 12px }`. */
    val LineHeight = 12.dp
    /** `.bt-skel-group { gap: var(--space-2) }`. */
    val Gap = BtSpace.space2
    /** bundle.js: with more than one line, the last is `'60%'` wide. */
    val LastLine: SkeletonWidth = SkeletonWidth.Percent(60f)

    /** `animation: bt-pulse 1.4s ease-in-out infinite`. */
    const val PULSE_PERIOD_MILLIS = 1400
    /** CSS `ease-in-out`. */
    val PulseEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    /** `@keyframes bt-pulse { 50% { opacity: .5 } }` (0 % and 100 % are the element's own opacity, 1). */
    const val PULSE_ALPHA = 0.5f

    /** The pulse opacity [elapsedMillis] into the animation (each half of the cycle eased in and out). */
    fun pulseAlpha(elapsedMillis: Long): Float {
        val t = (elapsedMillis % PULSE_PERIOD_MILLIS) / PULSE_PERIOD_MILLIS.toFloat()
        val k = if (t < 0.5f) PulseEasing.transform(t * 2f) else 1f - PulseEasing.transform((t - 0.5f) * 2f)
        return 1f + (PULSE_ALPHA - 1f) * k
    }
}

/**
 * Placeholder blocks in the shape of loading content (`.bt-skel-group`): [lines] blocks of `line` colour with
 * `radius-sm` corners, [width] wide (the last of several lines is 60 %) and [height] tall (12 px by default),
 * `space-2` apart. It fills its container's width. They pulse slowly; under reduced motion they hold still.
 * Hidden from assistive technology: announce the wait with a Spinner or on the region.
 */
@Composable
public fun Skeleton(
    modifier: Modifier = Modifier,
    lines: Int = 1,
    width: SkeletonWidth = SkeletonWidth.Full,
    height: Dp = Dp.Unspecified,
) {
    val count = lines.coerceAtLeast(1) // bundle.js: `p.lines || 1`
    val ground = Bt.colors.line
    val pulsing = !Bt.reducedMotion // `@media (prefers-reduced-motion: reduce) { .bt-skel { animation: none } }`
    val clock = rememberBtAnimationClock(running = pulsing)
    Column(
        modifier
            .btProbe("bt-skel-group")
            .fillMaxWidth()
            .clearAndSetSemantics { hideFromAccessibility() }, // aria-hidden="true"
        verticalArrangement = Arrangement.spacedBy(SkeletonSpec.Gap),
    ) {
        repeat(count) { i ->
            val w = if (count > 1 && i == count - 1) SkeletonSpec.LastLine else width
            Spacer(
                Modifier
                    .btProbe("bt-skel")
                    .then(
                        when (w) {
                            is SkeletonWidth.Fixed -> Modifier.width(w.width)
                            is SkeletonWidth.Percent -> Modifier.fillMaxWidth(w.percent / 100f)
                        },
                    )
                    .height(if (height.isSpecified) height else SkeletonSpec.LineHeight)
                    .drawBehind {
                        val alpha = if (pulsing) SkeletonSpec.pulseAlpha(clock.value) else 1f
                        drawRoundRect(ground, cornerRadius = CornerRadius(BtRadius.radiusSm.toPx()), alpha = alpha)
                    },
            )
        }
    }
}
