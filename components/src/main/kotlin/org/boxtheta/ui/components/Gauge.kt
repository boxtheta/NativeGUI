package org.boxtheta.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.btCssLineBox
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forValue
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtLabel
import org.boxtheta.ui.theme.BtMotion
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations
import org.boxtheta.ui.theme.btTween
import kotlin.math.cos
import kotlin.math.sin

/** Gauge sizes: dial width 96 / 144 / 192 px (half dials 128 / 176 / 240 px). */
public enum class GaugeSize { Sm, Md, Lg }

/** Gauge sweeps (`index.d.ts` GaugeProps.sweep): the 270° dial or the 180° half dial. */
public enum class GaugeSweep(public val degrees: Int) { Full(270), Half(180) }

/** A limit band drawn outside the scale from [from] to [to] (`index.d.ts` GaugeZone); [state] is nominal, caution or fault. */
@Immutable
public data class GaugeZone(val from: Double, val to: Double, val state: Status) {
    init {
        require(state == Status.Nominal || state == Status.Caution || state == Status.Fault) { "a gauge zone is nominal, caution or fault, not $state" }
    }
}

/** Gauge geometry and timing from bundle.js (`GAUGE`, `GAUGE_HALF`, `GAUGE_PAD`, `GAUGE_FOOT`) and bundle.css (`.bt-gauge-*`). */
internal object GaugeSpec {
    /** Dial width in px and value band width: bundle.js `GAUGE` / `GAUGE_HALF`. */
    fun dial(size: GaugeSize, sweep: GaugeSweep): Int = when (sweep) {
        GaugeSweep.Full -> when (size) { GaugeSize.Sm -> 96; GaugeSize.Md -> 144; GaugeSize.Lg -> 192 }
        GaugeSweep.Half -> when (size) { GaugeSize.Sm -> 128; GaugeSize.Md -> 176; GaugeSize.Lg -> 240 }
    }

    fun band(size: GaugeSize): Int = when (size) { GaugeSize.Sm -> 6; GaugeSize.Md -> 8; GaugeSize.Lg -> 10 }

    /** `GAUGE_PAD`: space between the dial edge and the band. */
    const val PAD = 8f
    /** `GAUGE_FOOT`: the half dial's extra height under the arch, for the range figures. */
    const val FOOT = 20
    /** Zones sit 4px outside the band; ticks and the target mark start 3px inside it (bundle.js). */
    const val ZONE_OUT = 4f
    const val MARK_IN = 3f
    const val TARGET_OUT = 3f
    /** bundle.js `tickLen = size === 'sm' ? 3 : 4`. */
    fun tickLength(size: GaugeSize): Float = if (size == GaugeSize.Sm) 3f else 4f
    /** `.bt-gauge-zone-caution { stroke-dasharray: 3 3 }`. */
    const val DASH = 3f
    /** Range figures: `dy = half ? 14 : band / 2 + 12` below the arc end, as the SVG text baseline. */
    fun rangeDy(size: GaugeSize, sweep: GaugeSweep): Float = if (sweep == GaugeSweep.Half) 14f else band(size) / 2f + 12f
    /** `.bt-gauge-range { font-size: 11px }`. */
    val RangeFontSize = 11.sp

    /** `.bt-gauge-value` 24/28 (`sm` 16/20, `lg` 32/36); `.bt-gauge-lost .bt-gauge-value` 40/40 (`sm` 28, `lg` 56). */
    fun valueSize(size: GaugeSize, lost: Boolean): Pair<TextUnit, TextUnit> = if (lost) {
        when (size) { GaugeSize.Sm -> 28.sp to 28.sp; GaugeSize.Md -> 40.sp to 40.sp; GaugeSize.Lg -> 56.sp to 56.sp }
    } else {
        when (size) { GaugeSize.Sm -> 16.sp to 20.sp; GaugeSize.Md -> 24.sp to 28.sp; GaugeSize.Lg -> 32.sp to 36.sp }
    }

    /** `.bt-gauge-unit` 12/16 (`sm` 11/12, `lg` 14/20). */
    fun unitSize(size: GaugeSize): Pair<TextUnit, TextUnit> = when (size) {
        GaugeSize.Sm -> 11.sp to 12.sp
        GaugeSize.Md -> 12.sp to 16.sp
        GaugeSize.Lg -> 14.sp to 20.sp
    }

    /** `.bt-gauge-lost .bt-gauge-value { font-weight: 700; letter-spacing: 0 }`; `.bt-gauge-alarm-off { font-weight: 500 }`. */
    val LostWeight = FontWeight(700)
    val DashWeight = FontWeight(500)
    /** `.bt-gauge-detail { font-size: 12px; line-height: 16px }`. */
    val DetailFontSize = 12.sp
    val DetailLineHeight = 16.sp

    /** `@keyframes bt-gauge-alarm-on`: 1.6 s `step-end` cycle, the `!` visible for the first 62.5 % (1 s), then the dash. */
    const val ALARM_PERIOD_MILLIS = 1600L
    const val ALARM_ON_MILLIS = 1000L

    /** Whether the alarm shows the `!` (rather than the dash) [elapsedMillis] after it started. */
    fun alarmOn(elapsedMillis: Long): Boolean = elapsedMillis % ALARM_PERIOD_MILLIS < ALARM_ON_MILLIS

    const val DASH_FIGURE = "—"
    val NO_SIGNAL: String get() = Texts.gauge.noSignal
}

/** The figure the gauge currently shows ("61.4", "—", "!"); a test hook, not read by assistive technology. */
internal val GaugeFigureKey: SemanticsPropertyKey<String> = SemanticsPropertyKey("BtGaugeFigure")
internal var SemanticsPropertyReceiver.gaugeFigure: String by GaugeFigureKey

/** A number as JavaScript's `String(n)` writes it: no trailing ".0" on whole numbers. */
internal fun jsNumber(v: Double): String =
    if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()

/**
 * An arc dial for one live [value] read against its range [min]..[max]: a 2 px `line-strong` scale line, a thick
 * band for the value, and the figure ([valueText], or the value) with its [unit] in the centre. [label] is shown
 * in uppercase under the dial and is the dial's accessible name.
 *
 * [zones] draw limit bands outside the scale (fault solid, caution dashed); the zone the value is in sets the
 * state unless [state] overrides it, and a state colours the band and adds a [StatusPill]. [target] marks a set
 * point across the band; [ticks] divides the scale; [showRange] prints [minText] / [maxText] (default: the
 * numbers) at the ends. [live] puts the band and the figure in `signal`. Without a [value] the band is empty and
 * the figure is a dash; a [critical] gauge without a value is a lost sensor: the figure alternates `!` and the
 * dash in `fault` (1.6 s; held on `!` under reduced motion or once [acknowledged]), the scale turns `fault` and
 * the pill reads "No signal". [detail] is a line of context under it all.
 */
@Composable
public fun Gauge(
    label: String,
    modifier: Modifier = Modifier,
    value: Double? = null,
    min: Double = 0.0,
    max: Double = 100.0,
    unit: String? = null,
    valueText: String? = null,
    sweep: GaugeSweep = GaugeSweep.Full,
    size: GaugeSize = GaugeSize.Md,
    zones: List<GaugeZone> = emptyList(),
    state: Status? = null,
    target: Double? = null,
    ticks: Int = 0,
    showRange: Boolean = true,
    minText: String? = null,
    maxText: String? = null,
    live: Boolean = false,
    critical: Boolean = false,
    acknowledged: Boolean = false,
    detail: String? = null,
) {
    val c = Bt.colors
    val half = sweep == GaugeSweep.Half
    val a0 = if (half) 180f else 135f
    val sweepDeg = sweep.degrees.toFloat()
    val span = (max - min).takeIf { it != 0.0 } ?: 1.0
    fun frac(v: Double) = ((v - min) / span).coerceIn(0.0, 1.0).toFloat()
    fun ang(v: Double) = a0 + frac(v) * sweepDeg
    val has = value != null
    val lost = !has && critical
    // bundle.js: explicit state, else fault when lost, else the (last) zone holding the value.
    val shownState: Status? = state ?: when {
        lost -> Status.Fault
        value != null -> zones.lastOrNull { value >= it.from && value <= it.to }?.state
        else -> null
    }
    val shown = valueText ?: when {
        value != null -> jsNumber(value)
        lost -> BtGlyphs.ALARM
        else -> GaugeSpec.DASH_FIGURE
    }
    val blinking = lost && !acknowledged && valueText == null
    val animate = blinking && !Bt.reducedMotion && !LocalBtFrozenAnimations.current
    var alarmPhaseOn by remember { mutableStateOf(true) }
    if (animate) {
        LaunchedEffect(Unit) {
            val start = withInfiniteAnimationFrameMillis { it }
            while (true) {
                val elapsed = withInfiniteAnimationFrameMillis { it } - start
                alarmPhaseOn = GaugeSpec.alarmOn(elapsed)
                val phase = elapsed % GaugeSpec.ALARM_PERIOD_MILLIS
                val next = if (phase < GaugeSpec.ALARM_ON_MILLIS) GaugeSpec.ALARM_ON_MILLIS - phase else GaugeSpec.ALARM_PERIOD_MILLIS - phase
                delay(next.coerceAtLeast(1))
            }
        }
    }
    val alarmOn = !animate || alarmPhaseOn
    val figureNow = if (blinking && !alarmOn) GaugeSpec.DASH_FIGURE else shown

    // `--bt-tone`: ink, signal when live; a state's mark colour wins (it comes later in bundle.css).
    val tone = shownState?.colors()?.mark ?: if (live) c.signal else c.ink
    // `.bt-gauge-value` is ink, signal when live; `.bt-gauge-lost` (later in bundle.css) makes it fault.
    val figureColor = when {
        lost -> c.fault
        live -> c.signal
        else -> c.ink
    }
    // `.bt-gauge-fill { transition: stroke-dasharray var(--duration-base) linear }`, none under reduced motion.
    val fillFrac by animateFloatAsState(if (value != null) frac(value) else 0f, btTween(BtMotion.durationBase), label = "gaugeFill")

    val s = GaugeSpec.dial(size, sweep)
    val dialW = s.dp
    val dialH = (if (half) s / 2 + GaugeSpec.FOOT else s).dp
    val valueText11y = when {
        value != null -> shown + (unit?.let { " $it" } ?: "") + (shownState?.let { ", ${it.word}" } ?: "")
        lost -> if (acknowledged) Texts.gauge.noSignalCriticalAcknowledged else Texts.gauge.noSignalCritical
        else -> Texts.gauge.noReading
    }
    val measurer = rememberTextMeasurer()
    val rangeStyle = Bt.type.data.merge(TextStyle(fontSize = GaugeSpec.RangeFontSize, color = c.inkFaint)).forValue()
    val track = if (lost) c.fault else c.lineStrong
    val zoneColors = mapOf(Status.Nominal to Status.Nominal.colors().mark, Status.Caution to Status.Caution.colors().mark, Status.Fault to Status.Fault.colors().mark)
    val rangeMin = minText ?: jsNumber(min)
    val rangeMax = maxText ?: jsNumber(max)

    Column(
        modifier.btProbe("bt-gauge"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
    ) {
        Box(
            Modifier
                .btProbe("bt-gauge-dial")
                .size(dialW, dialH)
                // role="meter": the label is the name, aria-valuetext the state; the figure itself is aria-hidden.
                .clearAndSetSemantics {
                    contentDescription = label
                    stateDescription = valueText11y
                    if (value != null) {
                        progressBarRangeInfo = ProgressBarRangeInfo(
                            value.toFloat().coerceIn(minOf(min, max).toFloat(), maxOf(min, max).toFloat()),
                            minOf(min, max).toFloat()..maxOf(min, max).toFloat(),
                        )
                    }
                    gaugeFigure = figureNow
                },
        ) {
            Canvas(Modifier.btProbe("bt-gauge-svg").matchParentSize()) {
                val u = density // CSS px → device px
                val ox = s / 2f * u
                val oy = s / 2f * u
                val bandW = GaugeSpec.band(size) * u
                val r = (s / 2f - GaugeSpec.PAD - GaugeSpec.band(size) / 2f) * u
                val inner = r - bandW / 2
                val outer = r + bandW / 2
                val thin = BtStroke.strokeBracket.toPx()
                fun pt(rad: Float, a: Float): Offset {
                    val t = Math.toRadians(a.toDouble())
                    return Offset(ox + rad * cos(t).toFloat(), oy + rad * sin(t).toFloat())
                }
                fun DrawScope.arc(rad: Float, from: Float, sweepAngle: Float, color: Color, width: Float, effect: PathEffect? = null) {
                    if (sweepAngle <= 0f) return
                    drawArc(
                        color, from, sweepAngle, useCenter = false,
                        topLeft = Offset(ox - rad, oy - rad), size = Size(rad * 2, rad * 2),
                        style = Stroke(width, cap = StrokeCap.Butt, pathEffect = effect),
                    )
                }
                arc(r, a0, sweepDeg, track, thin) // .bt-gauge-track
                zones.forEach { z ->
                    val zc = zoneColors.getValue(z.state)
                    val dash = if (z.state == Status.Caution) PathEffect.dashPathEffect(floatArrayOf(GaugeSpec.DASH * u, GaugeSpec.DASH * u)) else null
                    arc(outer + GaugeSpec.ZONE_OUT * u, ang(z.from), ang(z.to) - ang(z.from), zc, thin, dash)
                }
                if (ticks > 0) {
                    val tickLen = GaugeSpec.tickLength(size) * u
                    for (i in 0..ticks) {
                        val a = a0 + i.toFloat() / ticks * sweepDeg
                        drawLine(c.inkFaint, pt(inner - GaugeSpec.MARK_IN * u, a), pt(inner - GaugeSpec.MARK_IN * u - tickLen, a), BtStroke.strokeHairline.toPx())
                    }
                }
                arc(r, a0, fillFrac * sweepDeg, tone, bandW) // .bt-gauge-fill, square ends
                if (target != null) {
                    val a = ang(target)
                    drawLine(c.ink, pt(inner - GaugeSpec.MARK_IN * u, a), pt(outer + GaugeSpec.TARGET_OUT * u, a), thin)
                }
                if (showRange) {
                    val dy = GaugeSpec.rangeDy(size, sweep) * u
                    listOf(a0 to rangeMin, (a0 + sweepDeg) to rangeMax).forEach { (a, t) ->
                        val p = pt(r, a)
                        val m = measurer.measure(t, rangeStyle)
                        // SVG text: x is the centre (text-anchor: middle), y the baseline.
                        drawText(m, topLeft = Offset(p.x - m.size.width / 2f, p.y + dy - m.firstBaseline))
                    }
                }
            }
            GaugeReadout(
                // `.bt-gauge-readout { inset: 0 }`; half dial: `inset: auto 0 20px 0`.
                (if (half) Modifier.align(Alignment.BottomCenter).padding(bottom = GaugeSpec.FOOT.dp).fillMaxWidth() else Modifier.matchParentSize())
                    .btProbe("bt-gauge-readout"),
                size, lost, blinking, alarmOn, shown, unit, figureColor,
            )
        }
        BtLabel(label, Modifier.btProbe("bt-gauge-label").clearAndSetSemantics { }, maxLines = Int.MAX_VALUE)
        if (shownState != null) StatusPill(shownState, text = if (lost && state == null) GaugeSpec.NO_SIGNAL else null)
        if (detail != null) {
            BtText(
                detail,
                Modifier.btProbe("bt-gauge-detail"),
                style = Bt.type.code.merge(TextStyle(fontSize = GaugeSpec.DetailFontSize, lineHeight = GaugeSpec.DetailLineHeight)).forValue(),
                color = c.inkFaint,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** `.bt-gauge-readout`: the figure over its unit, centred (`place-content: center; justify-items: center`). */
@Composable
private fun GaugeReadout(
    modifier: Modifier,
    size: GaugeSize,
    lost: Boolean,
    blinking: Boolean,
    alarmOn: Boolean,
    shown: String,
    unit: String?,
    figureColor: Color,
) {
    val (vSize, vLine) = GaugeSpec.valueSize(size, lost)
    val valueStyle = Bt.type.dataLg.merge(
        TextStyle(
            fontSize = vSize,
            lineHeight = vLine,
            fontWeight = if (lost) GaugeSpec.LostWeight else null,
            letterSpacing = if (lost) 0.em else TextUnit.Unspecified,
        ),
    ).forValue()
    val (uSize, uLine) = GaugeSpec.unitSize(size)
    Column(
        modifier.clearAndSetSemantics { },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // line-height may be below the font's height (40/40 when lost): keep the CSS line box.
        Box(Modifier.btProbe("bt-gauge-value").btCssLineBox(vLine), contentAlignment = Alignment.TopCenter) {
            if (blinking) {
                // `.bt-gauge-alarm`: "!" and the dash share one cell and take turns (visibility, so the cell keeps its size).
                BtText(shown, Modifier.alpha(if (alarmOn) 1f else 0f), style = valueStyle, color = figureColor, maxLines = 1, softWrap = false)
                BtText(
                    GaugeSpec.DASH_FIGURE,
                    Modifier.alpha(if (alarmOn) 0f else 1f),
                    style = valueStyle.merge(TextStyle(fontWeight = GaugeSpec.DashWeight)),
                    color = figureColor,
                    maxLines = 1,
                    softWrap = false,
                )
            } else {
                BtText(shown, style = valueStyle, color = figureColor, maxLines = 1, softWrap = false)
            }
        }
        if (unit != null) {
            BtText(
                unit,
                Modifier.btProbe("bt-gauge-unit").btCssLineBox(uLine),
                style = Bt.type.code.merge(TextStyle(fontSize = uSize, lineHeight = uLine)).forValue(),
                color = Bt.colors.inkFaint,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}
