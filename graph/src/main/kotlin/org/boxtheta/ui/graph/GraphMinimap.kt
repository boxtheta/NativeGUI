package org.boxtheta.ui.graph

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import kotlin.math.max
import kotlin.math.min

/**
 * How the minimap maps the world into its box: the graph's bounds (padded) scaled to fit and centred. [scale] is
 * px per world dp, [origin] the px position of world (0, 0).
 */
internal class MinimapMapping(val world: Rect, val box: Size, pad: Float) {
    val scale: Float = min((box.width - 2 * pad) / max(world.width, 1f), (box.height - 2 * pad) / max(world.height, 1f))
    val origin: Offset = Offset(
        (box.width - world.width * scale) / 2 - world.left * scale,
        (box.height - world.height * scale) / 2 - world.top * scale,
    )

    fun toBox(p: Offset): Offset = origin + p * scale
    fun toBox(r: Rect): Rect = Rect(toBox(r.topLeft), toBox(r.bottomRight))
    fun toWorld(p: Offset): Offset = (p - origin) / scale
}

/**
 * The minimap: every frame (outline) and node (a `line-strong` box, `signal` when selected) on `surface-raised`
 * with a `line` hairline, and the view as a `signal` frame. A press or drag centres the view on that point. It
 * takes no keyboard focus (the canvas's arrows and F do the same) and is one image for assistive technology.
 */
@Composable
internal fun GraphMinimap(ctl: GraphController, geometryState: State<GraphGeometry>, modifier: Modifier) {
    val c = Bt.colors
    val shape = RoundedCornerShape(BtRadius.radiusMd)
    val mapping = androidx.compose.runtime.remember { arrayOfNulls<MinimapMapping>(1) }
    val label = GraphMenuText.MINIMAP
    Box(
        modifier
            .size(GraphEditorSpec.MinimapWidth, GraphEditorSpec.MinimapHeight)
            .clearAndSetSemantics {
                contentDescription = label
                role = Role.Image
            }
            .background(c.surfaceRaised, shape)
            .border(BtStroke.strokeHairline, c.line, shape)
            .clip(shape)
            .pointerInput(ctl) {
                awaitPointerEventScope {
                    var pressed = false
                    while (true) {
                        val e = awaitPointerEvent()
                        val ch = e.changes.firstOrNull() ?: continue
                        when (e.type) {
                            PointerEventType.Press -> pressed = true
                            PointerEventType.Release -> pressed = false
                        }
                        if (e.type == PointerEventType.Scroll) continue
                        if (pressed || e.type == PointerEventType.Release) {
                            val m = mapping[0]
                            if (m != null && (e.type == PointerEventType.Press || e.type == PointerEventType.Move)) {
                                centreOn(ctl.viewport, m.toWorld(ch.position))
                            }
                            e.changes.forEach { it.consume() }
                        }
                    }
                }
            }
            .drawWithCache {
                val geo = geometryState.value
                val pad = BtSpace.space2.toPx()
                val world = geo.bounds() ?: Rect(Offset.Zero, Size(1f, 1f))
                val m = MinimapMapping(world, size, pad)
                mapping[0] = m
                val hair = BtStroke.strokeHairline.toPx()
                val selected = ctl.selection.nodes
                val layer = obtainGraphicsLayer()
                layer.record {
                    for (f in geo.graph.frames) {
                        val r = m.toBox(geo.frameBounds(f))
                        drawRect(c.line, r.topLeft, r.size, style = Stroke(hair))
                    }
                    for (n in geo.graph.nodes) {
                        val r = m.toBox(geo.nodeBounds(n))
                        drawRect(if (n.id in selected) c.signal else c.lineStrong, r.topLeft, Size(max(r.width, hair), max(r.height, hair)))
                    }
                }
                onDrawBehind {
                    drawLayer(layer)
                    // The view, clipped by the box.
                    val v = m.toBox(ctl.viewport.visibleWorld)
                    drawRect(c.signal, v.topLeft, v.size, style = Stroke(BtStroke.strokeBracket.toPx()))
                }
            },
    )
}

/** Pans [viewport] so world point [p] is at the centre of the view. */
private fun centreOn(viewport: GraphViewport, p: Offset) {
    val s = viewport.viewSize
    viewport.pan = Offset(s.width / 2, s.height / 2) - p * viewport.zoom
}
