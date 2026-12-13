package org.boxtheta.ui.graph

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import kotlin.math.max
import kotlin.math.min

/**
 * The view onto the world: [pan] (where the world origin is in the view, dp) and [zoom] (clamped to
 * [GraphEditorSpec.ZOOM_MIN]..[GraphEditorSpec.ZOOM_MAX]). The one place world and view coordinates are
 * converted: view = world × zoom + pan, all in dp. [viewSize] is set by the editor when it is laid out.
 */
@Stable
public class GraphViewport(pan: Offset = Offset.Zero, zoom: Float = 1f) {
    public var pan: Offset by mutableStateOf(pan)
    private var zoomState by mutableFloatStateOf(clampZoom(zoom))
    public var zoom: Float
        get() = zoomState
        set(value) { zoomState = clampZoom(value) }

    /** The size of the editor's canvas in dp (zero before it is laid out). */
    public var viewSize: Size by mutableStateOf(Size.Zero)
        internal set

    public fun worldToView(world: Offset): Offset = world * zoom + pan
    public fun viewToWorld(view: Offset): Offset = (view - pan) / zoom
    public fun worldToView(r: Rect): Rect = Rect(worldToView(r.topLeft), worldToView(r.bottomRight))
    public fun viewToWorld(r: Rect): Rect = Rect(viewToWorld(r.topLeft), viewToWorld(r.bottomRight))

    /** The part of the world the canvas shows. */
    public val visibleWorld: Rect get() = viewToWorld(Rect(Offset.Zero, viewSize))

    public fun panBy(delta: Offset) {
        pan += delta
    }

    /** Sets the zoom to [target] (clamped), keeping the world point under [anchor] (view dp) in place. */
    public fun zoomTo(target: Float, anchor: Offset = viewSize.center) {
        val world = viewToWorld(anchor)
        zoom = target
        pan = anchor - world * zoom
    }

    /** Multiplies the zoom by [factor] around [anchor] (view dp). */
    public fun zoomBy(factor: Float, anchor: Offset = viewSize.center): Unit = zoomTo(zoom * factor, anchor)

    /** Zoom and pan so [world] fills the view with [padding] dp around it, at most 100 %. Does nothing before layout. */
    public fun fit(world: Rect, padding: Float = GraphEditorSpec.FitPadding.value) {
        if (viewSize.width <= 0f || viewSize.height <= 0f) return
        val zx = (viewSize.width - 2 * padding) / max(world.width, 1f)
        val zy = (viewSize.height - 2 * padding) / max(world.height, 1f)
        zoom = min(1f, min(zx, zy))
        pan = viewSize.center - world.center * zoom
    }

    /** Pans as little as needed so [world] is inside the view with [margin] dp to spare (if it fits). */
    public fun reveal(world: Rect, margin: Float = GraphEditorSpec.RevealMargin.value) {
        if (viewSize.width <= 0f) return
        val r = worldToView(world)
        var dx = 0f
        var dy = 0f
        if (r.left < margin) dx = margin - r.left else if (r.right > viewSize.width - margin) dx = (viewSize.width - margin) - r.right
        if (r.top < margin) dy = margin - r.top else if (r.bottom > viewSize.height - margin) dy = (viewSize.height - margin) - r.bottom
        // A rectangle larger than the view keeps its top-left corner in view.
        if (r.width > viewSize.width - 2 * margin) dx = margin - r.left
        if (r.height > viewSize.height - 2 * margin) dy = margin - r.top
        if (dx != 0f || dy != 0f) pan += Offset(dx, dy)
    }

    public companion object {
        public fun clampZoom(z: Float): Float = if (z.isNaN()) 1f else z.coerceIn(GraphEditorSpec.ZOOM_MIN, GraphEditorSpec.ZOOM_MAX)
    }
}

/** Remembers a [GraphViewport] starting at [pan] and [zoom]. */
@Composable
public fun rememberGraphViewport(pan: Offset = Offset.Zero, zoom: Float = 1f): GraphViewport = remember { GraphViewport(pan, zoom) }
