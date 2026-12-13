package org.boxtheta.ui.graph

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import org.boxtheta.ui.components.primitives.BtStates
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtColors
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtShadowLayer
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtTypography
import kotlin.math.ceil
import kotlin.math.floor

/** The colour token a [PortColorRole] names. */
internal fun BtColors.port(role: PortColorRole): Color = when (role) {
    PortColorRole.Ink -> ink
    PortColorRole.InkMuted -> inkMuted
    PortColorRole.Signal -> signal
    PortColorRole.Nominal -> nominal
    PortColorRole.Caution -> caution
    PortColorRole.Fault -> fault
}

/** View dp → this draw scope's px. */
private fun DrawScope.px(viewDp: Offset): Offset = viewDp * density

/**
 * The dot grid: a dot every grid step in world units (minor dots in `line`, every 4th in `line-strong`); minor
 * dots are left out when they would be closer than [GraphEditorSpec.GridMinScreenSpacing] on screen.
 */
internal fun DrawScope.drawGrid(viewport: GraphViewport, minor: Color, major: Color) {
    val zoom = viewport.zoom
    val step = GraphEditorSpec.GridStep.value
    val world = viewport.viewToWorld(Rect(Offset.Zero, Size(size.width / density, size.height / density)))
    val dot = GraphEditorSpec.GridDot.toPx()
    val showMinor = step * zoom >= GraphEditorSpec.GridMinScreenSpacing.value
    val every = GraphEditorSpec.GRID_MAJOR_EVERY
    val i0 = floor(world.left / step).toInt()
    val i1 = ceil(world.right / step).toInt()
    val j0 = floor(world.top / step).toInt()
    val j1 = ceil(world.bottom / step).toInt()
    val minorPts = ArrayList<Offset>()
    val majorPts = ArrayList<Offset>()
    for (i in i0..i1) {
        val isMajorX = Math.floorMod(i, every) == 0
        if (!showMinor && !isMajorX) continue
        for (j in j0..j1) {
            val isMajor = isMajorX && Math.floorMod(j, every) == 0
            if (!showMinor && !isMajor) continue
            val p = px(viewport.worldToView(Offset(i * step, j * step)))
            if (isMajor) majorPts += p else minorPts += p
        }
    }
    if (minorPts.isNotEmpty()) drawPoints(minorPts, PointMode.Points, minor, strokeWidth = dot, cap = StrokeCap.Square)
    if (majorPts.isNotEmpty()) drawPoints(majorPts, PointMode.Points, major, strokeWidth = dot, cap = StrokeCap.Square)
}

/** The path of [curve] (world) in this scope's px. */
internal fun DrawScope.wirePath(curve: WireCurve, viewport: GraphViewport): Path {
    val a = px(viewport.worldToView(curve.p0))
    val b = px(viewport.worldToView(curve.c1))
    val c = px(viewport.worldToView(curve.c2))
    val d = px(viewport.worldToView(curve.p3))
    return Path().apply {
        moveTo(a.x, a.y)
        cubicTo(b.x, b.y, c.x, c.y, d.x, d.y)
    }
}

/** Colours the wire layer needs, resolved once per draw. */
internal class WireColors(val colors: BtColors, val schema: GraphSchema) {
    private val cache = HashMap<String, Color>()
    fun of(typeId: String): Color = cache.getOrPut(typeId) { colors.port(schema.portType(typeId).color) }
}

/**
 * Every visible wire, in the type colour of its output, `stroke-bracket` wide; hovered wires are wider, selected
 * ones sit on a `signal-soft` halo in `signal`. Widths are on screen: they do not scale with zoom.
 */
internal fun DrawScope.drawWires(
    geometry: GraphGeometry,
    ids: List<String>,
    viewport: GraphViewport,
    colors: WireColors,
    selected: Set<String>,
    hovered: String?,
    hidden: String? = null,
) {
    val g = geometry.graph
    val rest = GraphEditorSpec.WireWidth.toPx()
    val hover = GraphEditorSpec.WireHoverWidth.toPx()
    val halo = GraphEditorSpec.WireHaloWidth.toPx()
    for (id in ids) {
        if (id == hidden) continue
        val c = g.connection(id) ?: continue
        val curve = geometry.wire(c) ?: continue
        val path = wirePath(curve, viewport)
        val type = g.port(c.from, PortDirection.Output)?.type ?: continue
        when {
            id in selected -> {
                drawPath(path, colors.colors.signalSoft, style = Stroke(halo, cap = StrokeCap.Round))
                drawPath(path, colors.colors.signal, style = Stroke(hover, cap = StrokeCap.Round))
            }
            id == hovered -> drawPath(path, colors.of(type), style = Stroke(hover, cap = StrokeCap.Round))
            else -> drawPath(path, colors.of(type), style = Stroke(rest, cap = StrokeCap.Round))
        }
    }
}

/**
 * The wire being made: from [from] to [to] (world), solid when it ends on a port that takes it ([snapped]),
 * dashed otherwise.
 */
internal fun DrawScope.drawPreviewWire(from: PortKey, fromPoint: Offset, to: Offset, snapped: Boolean, color: Color, viewport: GraphViewport) {
    val curve = if (from.direction == PortDirection.Output) WireCurve.between(fromPoint, to) else WireCurve.between(to, fromPoint)
    val dash = GraphEditorSpec.PreviewDash.toPx()
    drawPath(
        wirePath(curve, viewport),
        color,
        style = Stroke(
            GraphEditorSpec.WireWidth.toPx(),
            cap = StrokeCap.Round,
            pathEffect = if (snapped) null else PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
        ),
    )
}

/** The marquee: a `signal-soft` wash with a hairline `signal` edge. */
internal fun DrawScope.drawMarquee(world: Rect, viewport: GraphViewport, fill: Color, edge: Color, hairline: Float) {
    val a = px(viewport.worldToView(world.topLeft))
    val b = px(viewport.worldToView(world.bottomRight))
    val tl = Offset(minOf(a.x, b.x), minOf(a.y, b.y))
    val sz = Size(kotlin.math.abs(b.x - a.x), kotlin.math.abs(b.y - a.y))
    drawRect(fill, tl, sz, alpha = MARQUEE_FILL_ALPHA)
    drawRect(edge, tl, sz, style = Stroke(hairline))
}

/** The marquee's `signal-soft` wash is translucent so grid and wires stay readable under it. */
private const val MARQUEE_FILL_ALPHA = 0.6f

/**
 * One port handle centred at [center] (px of the node's own scope): a ring in [color] when free, filled when
 * [connected]; [mark] adds the compatibility state of a wire being made, [focused] the focus ring (a [ground]
 * gap then [focusRing] layers, as the `focus-ring` token), [hovered] grows it a little.
 */
internal fun DrawScope.drawPortHandle(
    center: Offset,
    shape: PortShape,
    color: Color,
    ground: Color,
    connected: Boolean,
    mark: PortMark,
    hovered: Boolean,
    focused: Boolean,
    focusRing: List<BtShadowLayer>,
) {
    val base = GraphEditorSpec.PortSize.toPx() / 2
    val r = if (hovered || mark == PortMark.Target || mark == PortMark.Source) base + density else base
    val stroke = GraphEditorSpec.PortStroke.toPx()
    val alpha = if (mark == PortMark.Incompatible) BtStates.DISABLED_ALPHA else 1f
    val filled = connected || mark == PortMark.Source || mark == PortMark.Target
    // Compatible ports while a wire is made: a hairline ring of the type colour around the handle.
    if (mark == PortMark.Compatible) {
        drawShape(shape, center, r + 3 * density, color, Stroke(density))
    }
    if (focused || mark == PortMark.Target) {
        // The focus-ring token: 2 px of ground, then 2 px of signal, outside the handle.
        for (layer in focusRing.asReversed()) {
            drawShape(shape, center, r + layer.spread.toPx(), layer.color, null)
        }
        drawShape(shape, center, r, ground, null)
    }
    drawShape(shape, center, r, ground, null, alpha)
    if (filled) {
        drawShape(shape, center, r, color, null, alpha)
    } else {
        drawShape(shape, center, r - stroke / 2, color, Stroke(stroke), alpha)
    }
}

private fun DrawScope.drawShape(shape: PortShape, c: Offset, r: Float, color: Color, stroke: Stroke?, alpha: Float = 1f) {
    val style = stroke ?: androidx.compose.ui.graphics.drawscope.Fill
    when (shape) {
        PortShape.Circle -> drawCircle(color, r, c, alpha, style)
        PortShape.Square -> {
            val s = r * SQUARE_SCALE
            drawRect(color, Offset(c.x - s, c.y - s), Size(2 * s, 2 * s), alpha, style)
        }
        PortShape.Diamond -> {
            val path = Path().apply {
                moveTo(c.x, c.y - r * DIAMOND_SCALE)
                lineTo(c.x + r * DIAMOND_SCALE, c.y)
                lineTo(c.x, c.y + r * DIAMOND_SCALE)
                lineTo(c.x - r * DIAMOND_SCALE, c.y)
                close()
            }
            drawPath(path, color, alpha, style)
        }
    }
}

/** A square of the same visual weight as the circle (slightly smaller half-side), and a diamond slightly larger. */
private const val SQUARE_SCALE = 0.88f
private const val DIAMOND_SCALE = 1.2f

/**
 * A node's drawn parts over its `surface-raised` box of [box] px (at 100 % zoom): the header rule, the accent
 * along the top edge, the border ([borderColor], [borderWidth] px) and the port handles on the edges. Shared by
 * the composed node and the zoomed-out level of detail, so both look the same.
 */
internal fun DrawScope.drawNodeChrome(
    node: GraphNode,
    box: Size,
    ctl: GraphController,
    colors: BtColors,
    portColors: WireColors,
    borderColor: Color,
    borderWidth: Float,
    accent: Color,
    ground: Color,
    focusRing: List<BtShadowLayer>,
    connected: (PortDirection, String) -> Boolean,
) {
    val r = BtRadius.radiusMd.toPx()
    val hair = BtStroke.strokeHairline.toPx()
    // Header rule.
    drawRect(colors.line, Offset(0f, GraphEditorSpec.HeaderHeight.toPx() - hair), Size(box.width, hair))
    // Accent along the top edge, inside the rounded corners.
    clipPath(Path().apply { addRoundRect(RoundRect(0f, 0f, box.width, box.height, CornerRadius(r))) }) {
        drawRect(accent, Offset.Zero, Size(box.width, BtStroke.strokeBracket.toPx()))
    }
    drawRoundRect(borderColor, Offset(borderWidth / 2, borderWidth / 2), Size(box.width - borderWidth, box.height - borderWidth), CornerRadius((r - borderWidth / 2).coerceAtLeast(0f)), style = Stroke(borderWidth))
    // Port handles on the edges.
    val cursor = ctl.cursorPort
    val hoverPort = ctl.hoverPort
    val schema = ctl.schema
    for (dir in PortDirection.entries) {
        val ports = if (dir == PortDirection.Input) node.inputs else node.outputs
        ports.forEachIndexed { i, p ->
            val key = PortKey(PortRef(node.id, p.id), dir)
            val cy = (GraphEditorSpec.HeaderHeight + GraphEditorSpec.PortsPadding).toPx() + (i + 0.5f) * GraphEditorSpec.PortRowHeight.toPx()
            val cx = if (dir == PortDirection.Input) 0f else box.width
            drawPortHandle(
                Offset(cx, cy), schema.portType(p.type).shape, portColors.of(p.type), ground,
                connected = connected(dir, p.id), mark = ctl.portMark(key), hovered = key == hoverPort,
                focused = key == cursor && ctl.canvasFocused, focusRing = focusRing,
            )
        }
    }
}

/** What the zoomed-out level of detail draws with, resolved once per theme: colours, the title style and laid-out titles. */
internal class LodStyle(val colors: BtColors, val schema: GraphSchema, val title: TextStyle, val focusRing: List<BtShadowLayer>) {
    private val layouts = HashMap<Pair<String, Int>, TextLayoutResult>()

    fun title(measurer: TextMeasurer, text: String, maxWidth: Int): TextLayoutResult {
        if (layouts.size > GraphEditorSpec.LOD_TITLE_CACHE) layouts.clear()
        return layouts.getOrPut(text to maxWidth) {
            measurer.measure(text, title, TextOverflow.Ellipsis, softWrap = false, maxLines = 1, constraints = Constraints(maxWidth = maxWidth.coerceAtLeast(0)))
        }
    }

    companion object {
        fun of(colors: BtColors, schema: GraphSchema, type: BtTypography, focusRing: List<BtShadowLayer>): LodStyle =
            LodStyle(colors, schema, type.code.merge(TextStyle(fontWeight = GraphEditorSpec.TitleWeight, color = colors.ink)), focusRing)
    }
}

/**
 * The nodes [ids] (except those in [composed]) at the zoomed-out level of detail: box, accent, border, header
 * with the title, and the port handles; no category, port labels or fields. Each node is drawn at its 100 %
 * size and scaled, so it matches the composed node it replaces.
 */
internal fun DrawScope.drawLodNodes(
    geometry: GraphGeometry,
    ids: List<String>,
    composed: Set<String>,
    viewport: GraphViewport,
    ctl: GraphController,
    style: LodStyle,
    measurer: TextMeasurer,
) {
    val g = geometry.graph
    val c = style.colors
    val portColors = WireColors(c, style.schema)
    val zoom = viewport.zoom
    val r = BtRadius.radiusMd.toPx()
    val pad = BtSpace.space3.toPx()
    val header = GraphEditorSpec.HeaderHeight.toPx()
    val hair = BtStroke.strokeHairline.toPx()
    val bracket = BtStroke.strokeBracket.toPx()
    val selected = ctl.selection.nodes
    val hover = ctl.hoverNode.takeIf { ctl.drag == null }
    val cursor = ctl.focusNode.takeIf { ctl.canvasFocused }
    for (id in ids) {
        if (id in composed) continue
        val n = g.node(id) ?: continue
        val b = geometry.nodeBounds(n)
        val topLeft = px(viewport.worldToView(b.topLeft))
        val box = Size(b.width * density, b.height * density)
        val type = style.schema.nodeType(n.type)
        val isSelected = id in selected
        withTransform({
            translate(topLeft.x, topLeft.y)
            scale(zoom, zoom, Offset.Zero)
        }) {
            if (id == cursor) {
                for (layer in style.focusRing.asReversed()) {
                    val s = layer.spread.toPx()
                    drawRoundRect(layer.color, Offset(-s, -s), Size(box.width + 2 * s, box.height + 2 * s), CornerRadius(r + s))
                }
            }
            drawRoundRect(c.surfaceRaised, Offset.Zero, box, CornerRadius(r))
            drawNodeChrome(
                n, box, ctl, c, portColors,
                borderColor = when {
                    isSelected -> c.signal
                    id == hover -> c.lineStrong
                    else -> c.line
                },
                borderWidth = if (isSelected) bracket else hair,
                accent = c.port(type?.accent ?: PortColorRole.InkMuted),
                ground = c.surfaceRaised,
                focusRing = style.focusRing,
                connected = { dir, port -> if (dir == PortDirection.Input) g.connectionsInto(PortRef(id, port)).isNotEmpty() else g.connectionsFrom(PortRef(id, port)).isNotEmpty() },
            )
            val t = style.title(measurer, n.title, (box.width - 2 * pad).toInt())
            drawText(t, topLeft = Offset(pad, (header - t.size.height) / 2))
        }
    }
}
