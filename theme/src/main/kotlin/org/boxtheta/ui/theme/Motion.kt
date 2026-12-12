package org.boxtheta.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * True in headless renders: infinite animations (Spinner, Skeleton, …) hold their t = 0 frame, as the browser
 * reference pauses its CSS animations at currentTime 0. Transitions still run to their end state.
 */
public val LocalBtFrozenAnimations: ProvidableCompositionLocal<Boolean> = staticCompositionLocalOf { false }

/** A tween of [durationMillis] (default `duration-fast`) that snaps to its end under reduced motion. Linear, as bundle.css colour transitions are. */
@Composable
public fun <T> btTween(durationMillis: Int = BtMotion.durationFast, easing: Easing = LinearEasing): FiniteAnimationSpec<T> =
    if (Bt.reducedMotion) snap() else tween(durationMillis, easing = easing)

/** `duration-base` with the design system's easing curve, for things that move; snaps under reduced motion. */
@Composable
public fun <T> btMoveTween(durationMillis: Int = BtMotion.durationBase): FiniteAnimationSpec<T> = btTween(durationMillis, BtMotion.easing)

/** A colour that follows [target] with a `duration-fast` linear transition (none under reduced motion). */
@Composable
public fun animateBtColor(target: Color, durationMillis: Int = BtMotion.durationFast, label: String = "btColor"): State<Color> =
    animateColorAsState(target, btTween(durationMillis), label = label)

/** A float that follows [target] with a `duration-base` eased transition (none under reduced motion). */
@Composable
public fun animateBtFloat(target: Float, durationMillis: Int = BtMotion.durationBase, label: String = "btFloat"): State<Float> =
    animateFloatAsState(target, btMoveTween(durationMillis), label = label)

/**
 * The clock of an infinite CSS animation (`animation: … infinite`): milliseconds since it started, advancing every
 * frame while [running]. It holds 0 (the t = 0 frame) in frozen renders ([LocalBtFrozenAnimations]) and while not
 * running, and restarts from 0 when [running] turns on. Read it in a draw or layer block, so a frame only redraws.
 */
@Composable
public fun rememberBtAnimationClock(running: Boolean = true): State<Long> {
    val elapsed = remember { mutableLongStateOf(0L) }
    val active = running && !LocalBtFrozenAnimations.current
    LaunchedEffect(active) {
        elapsed.longValue = 0L
        if (!active) return@LaunchedEffect
        val start = withInfiniteAnimationFrameMillis { it }
        while (true) elapsed.longValue = withInfiniteAnimationFrameMillis { it } - start
    }
    return elapsed
}
