package org.boxtheta.ui.charts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.abs

/**
 * What charts over the same x axis share: the part that is [visible], the [marker] and the chosen [range]. One state given
 * to charts in different panels keeps them together. The application may set all of it at any time (the marker follows the
 * cursor of an editor, for example); no callback is called for that.
 *
 * [extent] is all there is of the axis, all of it visible at first unless another part is given, and [minSpan] the shortest
 * part that can be zoomed to: a hundred-thousandth of the axis unless it is given, and at least some whole addresses.
 */
@Stable
public class ChartState(
    extent: ClosedFloatingPointRange<Double>,
    marker: Double? = null,
    range: ClosedFloatingPointRange<Double>? = null,
    visible: ClosedFloatingPointRange<Double>? = null,
    private val minSpan: Double? = null,
) {
    private var extentState by mutableStateOf(checked(extent))
    private var visibleState by mutableStateOf(checked(extent))
    private var markerState by mutableStateOf(marker)
    private var rangeState by mutableStateOf(range)

    /** All of the x axis. Set to a longer one while a file grows: a chart that showed everything goes on doing so. */
    public var extent: ClosedFloatingPointRange<Double>
        get() = extentState
        set(value) {
            val whole = !zoomed
            extentState = checked(value)
            visible = if (whole) value else visibleState
        }

    /** The part of [extent] that the charts show. */
    public var visible: ClosedFloatingPointRange<Double>
        get() = visibleState
        set(value) {
            val all = extentState.endInclusive - extentState.start
            val span = (value.endInclusive - value.start).let { if (it.isFinite()) it else all }.coerceIn(smallest(all), all)
            // The middle stays in its place as far as the ends of the axis allow.
            val from = ((value.start + value.endInclusive - span) / 2).let { if (it.isFinite()) it else extentState.start }
            val start = from.coerceIn(extentState.start, (extentState.endInclusive - span).coerceAtLeast(extentState.start))
            visibleState = if (span >= all * (1 - 1e-9)) extentState else start..start + span
        }

    /** The marker's place, null without one. A place outside of [extent] is kept, and not drawn. */
    public var marker: Double?
        get() = markerState
        set(value) { markerState = value }

    /** The chosen range, null without one. */
    public var range: ClosedFloatingPointRange<Double>?
        get() = rangeState
        set(value) { rangeState = value }

    /** Where the pointer is over one of the charts, null when it is elsewhere. */
    public var pointed: Double? by mutableStateOf(null)
        internal set

    /** Whether less than everything is visible. */
    public val zoomed: Boolean get() = visibleState != extentState

    /** Shows [factor] times as much detail, or less below 1. [around] stays where it is. */
    public fun zoomBy(factor: Double, around: Double = (visible.start + visible.endInclusive) / 2) {
        require(factor > 0.0 && factor.isFinite()) { "a zoom factor of $factor" }
        val v = visibleState
        val all = extentState.endInclusive - extentState.start
        val span = ((v.endInclusive - v.start) / factor).coerceIn(smallest(all), all)
        val place = (around - v.start) / (v.endInclusive - v.start)
        val start = around - place * span
        visible = start..start + span
    }

    /** Moves the visible part along the axis by [by], as far as there is something. */
    public fun moveBy(by: Double) {
        val v = visibleState
        visible = v.start + by..v.endInclusive + by
    }

    /** Shows everything. */
    public fun showAll() {
        visibleState = extentState
    }

    /** Moves the visible part as little as needed for [at] to be in it, with some room to the side it is on. */
    public fun reveal(at: Double) {
        val v = visibleState
        val room = (v.endInclusive - v.start) * REVEAL_ROOM
        when {
            at < v.start -> moveBy(at - room - v.start)
            at > v.endInclusive -> moveBy(at + room - v.endInclusive)
        }
    }

    init {
        if (visible != null) this.visible = visible
    }

    /** Set by a chart whose places are whole: there is nothing to be seen closer than a few of them. */
    internal var wholePlaces: Boolean = false

    private fun smallest(all: Double): Double {
        // Closer than this, the places of two columns would be the same number.
        val apart = Math.ulp(maxOf(abs(extentState.start), abs(extentState.endInclusive))) * COLUMNS
        return maxOf(minSpan ?: maxOf(all / MAX_ZOOM, if (wholePlaces) MIN_WHOLE else 0.0), apart).coerceAtMost(all)
    }

    internal companion object {
        /** How much closer than everything one can go unless the application says otherwise. */
        const val MAX_ZOOM = 100_000.0
        private const val MIN_WHOLE = 16.0
        private const val COLUMNS = 16_384
        private const val REVEAL_ROOM = 0.1

        private fun checked(r: ClosedFloatingPointRange<Double>): ClosedFloatingPointRange<Double> {
            require(r.start.isFinite() && r.endInclusive.isFinite() && r.start < r.endInclusive) { "the axis of a chart needs some length, not $r" }
            return r
        }
    }
}

/**
 * Remembers a [ChartState] for an axis from the start to the end of [extent], and follows it when that changes. The
 * other values are those it begins with.
 */
@Composable
public fun rememberChartState(
    extent: ClosedFloatingPointRange<Double>,
    marker: Double? = null,
    range: ClosedFloatingPointRange<Double>? = null,
    visible: ClosedFloatingPointRange<Double>? = null,
    minSpan: Double? = null,
): ChartState {
    val state = remember { ChartState(extent, marker, range, visible, minSpan) }
    remember(extent) { if (state.extent != extent) state.extent = extent }
    return state
}
