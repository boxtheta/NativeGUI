package org.boxtheta.ui.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.FixedOverlay
import org.boxtheta.ui.components.primitives.OverlayLevel
import org.boxtheta.ui.components.primitives.btCssTextWidth
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.btUppercase
import org.boxtheta.ui.theme.rememberBtAnimationClock

/** Loader sizes (`index.d.ts` LoaderProps.size): `md` 48 px, `lg` 64 px, `xl` 96 px. */
public enum class LoaderSize { Md, Lg, Xl }

/** Loader variants: `Plain` (the mark in `ink`) or `Tile` (the mark in `surface` on an `ink` tile). */
public enum class LoaderVariant { Plain, Tile }

/** One path of the mark, in the SVG's `-50 -50 100 100` view box ([LoaderMarkShape] lists them). */
internal class LoaderPath(val cssClass: String, data: String, evenOdd: Boolean, val turns: Boolean) {
    val path: Path = PathParser().parsePathString(data).toPath().apply { if (evenOdd) fillType = PathFillType.EvenOdd }
    val bounds: Rect = path.getBounds()
}

/** Loader geometry and timing from bundle.css and bundle.js (no tokens exist for them); the mark's paths are in LoaderMark.kt. */
internal object LoaderSpec {
    /** `.bt-loader-md { --bt-ld-size: 48px }`, `-lg` 64px, `-xl` 96px (the svg's width and height). */
    fun size(size: LoaderSize): Dp = when (size) {
        LoaderSize.Md -> 48.dp
        LoaderSize.Lg -> 64.dp
        LoaderSize.Xl -> 96.dp
    }

    /** `<svg viewBox="-50 -50 100 100">`: the view box is 100 units square, centred on the mark. */
    const val VIEW_BOX = 100f
    const val VIEW_BOX_MIN = -50f

    /** `<rect class="bt-loader-bg" x="-50" y="-50" width="100" height="100" rx="8">` (tile variant). */
    const val TILE_RADIUS = 8f

    /** The mark's paths, in drawing order (LoaderMark.kt); the parts with `turns` turn. */
    val Paths: List<LoaderPath> get() = LoaderMarkShape.parts

    /** `.bt-loader { gap: var(--space-3) }` between the mark and the shown label. */
    val Gap = BtSpace.space3

    /** `.bt-loader-label { font-size: 12px; line-height: 16px; letter-spacing: .08em }` (weight normal, not `label`'s 500). */
    val LabelFontSize = 12.sp
    val LabelLineHeight = 16.sp
    const val LABEL_TRACKING_EM = 0.08f

    /** `.bt-loader-overlay-inline { min-height: 240px }`. */
    val InlineOverlayMinHeight = 240.dp

    /** bundle.js: `p.label || 'Loading'`. */
    val DEFAULT_LABEL: String get() = Texts.controls.loader.loading

    /** `animation: bt-loader-turn 1.2s cubic-bezier(.65, 0, .35, 1) infinite`. */
    const val TURN_PERIOD_MILLIS = 1200
    val TurnEasing = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
    /** `@keyframes bt-loader-turn { 0% { rotate(0deg) } 70%, 100% { rotate(180deg) } }`: turn for 70 %, then hold. */
    const val TURN_FRACTION = 0.7f
    const val TURN_DEGREES = 180f

    /** Reduced motion: `animation: bt-loader-calm 1.6s ease-in-out infinite` on the turning parts. */
    const val CALM_PERIOD_MILLIS = 1600
    /** CSS `ease-in-out`. */
    val CalmEasing = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
    /** `@keyframes bt-loader-calm { 0%, 100% { opacity: 1 } 50% { opacity: .35 } }`. */
    const val CALM_ALPHA = 0.35f

    /** The turning parts' rotation in degrees [elapsedMillis] into the animation (the timing function eases the 0–70 % key). */
    fun angle(elapsedMillis: Long): Float {
        val t = (elapsedMillis % TURN_PERIOD_MILLIS) / TURN_PERIOD_MILLIS.toFloat()
        if (t >= TURN_FRACTION) return TURN_DEGREES
        return TURN_DEGREES * TurnEasing.transform(t / TURN_FRACTION)
    }

    /** The turning parts' opacity under reduced motion (each half of the cycle eased in and out). */
    fun calmAlpha(elapsedMillis: Long): Float {
        val t = (elapsedMillis % CALM_PERIOD_MILLIS) / CALM_PERIOD_MILLIS.toFloat()
        // 0 at the 0 % and 100 % keys, 1 at the 50 % key; the timing function eases each interval.
        val k = if (t < 0.5f) CalmEasing.transform(t * 2f) else 1f - CalmEasing.transform((t - 0.5f) * 2f)
        return 1f + (CALM_ALPHA - 1f) * k
    }
}

/**
 * The mark in motion, for full-screen and whole-view loads (`.bt-loader`): its outer parts turn half a revolution
 * around its fixed centre part (1.2 s: ease in, ease out, a short hold), always in `ink`; under reduced motion they
 * stay still and fade. [variant] `Tile` sets the mark in the `ink` tile. [label] is the status text, announced politely
 * and reported busy; [showLabel] also shows it under the mark. [overlay] covers the window on `surface` at
 * `z-modal` with the mark centred (pointer input below it is blocked, keyboard focus is not); with [inline] the
 * overlay fills its container instead (at least 240 px tall). One Loader per screen; a
 * panel or a region that waits uses [MatrixSpinner], small waits use [Spinner].
 */
@Composable
public fun Loader(
    modifier: Modifier = Modifier,
    size: LoaderSize = LoaderSize.Lg,
    variant: LoaderVariant = LoaderVariant.Plain,
    label: String = LoaderSpec.DEFAULT_LABEL,
    showLabel: Boolean = false,
    overlay: Boolean = false,
    inline: Boolean = false,
) {
    if (!overlay) {
        LoaderMark(modifier.loaderStatus(label), size, variant, label, showLabel)
        return
    }
    val content: @Composable (Modifier) -> Unit = { m ->
        Box(
            m.btProbe("bt-loader-overlay").background(Bt.colors.surface).loaderStatus(label),
            contentAlignment = Alignment.Center,
        ) { LoaderMark(Modifier, size, variant, label, showLabel) }
    }
    if (inline) {
        content(modifier.fillMaxWidth().heightIn(min = LoaderSpec.InlineOverlayMinHeight))
    } else {
        FixedOverlay(
            open = true,
            position = DpOffset.Zero,
            onDismissRequest = {},
            focusable = false,
            level = OverlayLevel.Modal,
            dismissOnOutsideClick = false,
        ) {
            content(
                modifier
                    .fillMaxSize()
                    // `position: fixed; inset: 0` takes every pointer event over the window.
                    .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
            )
        }
    }
}

/** `role="status"` (a polite live region) with the label as its name, reported busy; the label text inside is not read twice. */
internal fun Modifier.loaderStatus(label: String): Modifier = clearAndSetSemantics {
    contentDescription = label
    liveRegion = LiveRegionMode.Polite
    progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
}

/** `.bt-loader`: the mark and, with [showLabel], the label under it. */
@Composable
private fun LoaderMark(modifier: Modifier, size: LoaderSize, variant: LoaderVariant, label: String, showLabel: Boolean) {
    val c = Bt.colors
    val tile = variant == LoaderVariant.Tile
    // `.bt-loader { color: var(--ink) }` sets the colour itself, so a parent's colour does not reach the mark.
    val ink = if (tile) c.surface else c.ink
    val reduced = Bt.reducedMotion
    val clock = rememberBtAnimationClock()
    Column(
        modifier.btProbe("bt-loader"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(LoaderSpec.Gap),
    ) {
        val side = LoaderSpec.size(size)
        // The mark is the same in either layout direction, as the letters of a name are: its parts are not mirrored.
        Box(Modifier.size(side), contentAlignment = AbsoluteAlignment.TopLeft) {
            if (tile) {
                val ground = c.ink
                Spacer(
                    Modifier.btProbe("bt-loader-bg").fillMaxSize().drawBehind {
                        val r = LoaderSpec.TILE_RADIUS * this.size.width / LoaderSpec.VIEW_BOX
                        drawRoundRect(ground, cornerRadius = CornerRadius(r))
                    },
                )
            }
            LoaderSpec.Paths.forEach { p -> LoaderPart(p, side, ink, clock, reduced) }
        }
        if (showLabel) {
            LoaderLabel(label, "bt-loader-label")
        }
    }
}

/** The label that stands under a [Loader]'s mark, and under a [MatrixSpinner] (`.bt-loader-label`, `.bt-matrix-label`). */
@Composable
internal fun LoaderLabel(label: String, cssClass: String) {
    val style = Bt.type.code.merge(
        TextStyle(
            fontSize = LoaderSpec.LabelFontSize,
            lineHeight = LoaderSpec.LabelLineHeight,
            letterSpacing = LoaderSpec.LABEL_TRACKING_EM.em,
        ),
    )
    // text-transform: uppercase, as the `label` style sets it.
    val shown = btUppercase("label", label)
    BtText(
        shown,
        Modifier.btProbe(cssClass).btCssTextWidth(shown, style),
        style = style,
        color = Bt.colors.inkMuted,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
    )
}

/**
 * One path of the mark, as an element the size of the path's bounds (the box the browser reports for it), drawn
 * in the svg's coordinates: the turning parts turn about the view box origin (`transform-box: view-box;
 * transform-origin: 0 0`) or, under reduced motion, fade. The drawing is not clipped (`overflow: visible`).
 */
@Composable
private fun LoaderPart(part: LoaderPath, side: Dp, color: Color, clock: State<Long>, reduced: Boolean) {
    val unit = side / LoaderSpec.VIEW_BOX
    val b = part.bounds
    val left = unit * (b.left - LoaderSpec.VIEW_BOX_MIN)
    val top = unit * (b.top - LoaderSpec.VIEW_BOX_MIN)
    val path = part.path
    Spacer(
        Modifier
            .absoluteOffset(left, top)
            .size(unit * b.width, unit * b.height)
            .btProbe(part.cssClass)
            .drawBehind {
                val k = unit.toPx()
                val t = clock.value
                val angle = if (part.turns && !reduced) LoaderSpec.angle(t) else 0f
                val alpha = if (part.turns && reduced) LoaderSpec.calmAlpha(t) else 1f
                // Back to the svg's origin: `offset` placed this element on whole pixels.
                translate(-left.roundToPx().toFloat(), -top.roundToPx().toFloat()) {
                    val centre = Offset(side.toPx() / 2f, side.toPx() / 2f)
                    rotate(angle, pivot = centre) {
                        translate(centre.x, centre.y) {
                            scale(k, k, pivot = Offset.Zero) { drawPath(path, color, alpha = alpha) }
                        }
                    }
                }
            },
    )
}
