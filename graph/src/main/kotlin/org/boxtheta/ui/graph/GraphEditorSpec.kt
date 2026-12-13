package org.boxtheta.ui.graph

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke

/**
 * GraphEditor values the design system has no token for. Everything else (colours, type, radii, strokes,
 * spacing, durations) comes from the tokens. World lengths are dp at 100 % zoom.
 */
public object GraphEditorSpec {
    /** The grid: one dot every `space-4` in world units; also the keyboard move step (Alt+arrow). */
    public val GridStep: Dp = BtSpace.space4
    /** Every 4th grid dot is a major dot (`line-strong`); Shift+Alt+arrow moves nodes by one major step. */
    public const val GRID_MAJOR_EVERY: Int = 4
    /** Minor grid dots are hidden when they would be closer than this on screen (below 50 % zoom). */
    public val GridMinScreenSpacing: Dp = BtSpace.space2
    /** Size of a grid dot on screen (it does not scale with zoom, so the grid stays a texture, not a pattern). */
    public val GridDot: Dp = BtStroke.strokeHairline * 1.5f

    /** Zoom limits (25 % to 200 %), the factor of one +/− key press, and 100 %. */
    public const val ZOOM_MIN: Float = 0.25f
    public const val ZOOM_MAX: Float = 2f
    public const val ZOOM_KEY_FACTOR: Float = 1.25f

    /** Zoom per unit of Ctrl/Cmd+wheel: 2^(−delta × this); a mouse notch (1 unit) is about 10 %. */
    public const val ZOOM_WHEEL_PER_UNIT: Float = 0.15f
    /**
     * Pan per unit of wheel or two-finger scroll, as Compose's own scroll containers use: macOS reports precise
     * trackpad deltas in small units (10 dp each); a wheel notch elsewhere is one unit (64 dp).
     */
    public val ScrollPanPerUnit: Dp = if (BtPlatform.isMac) 10.dp else 64.dp

    /** Default node width; a [NodeType] may set its own ([NodeType.width]). Port positions need no measuring. */
    public val NodeWidth: Dp = 192.dp
    /** Header height: `control-sm`, like a tree or menu row. */
    public val HeaderHeight: Dp = BtSize.controlSm
    /** One port row (an input on the left, an output on the right). */
    public val PortRowHeight: Dp = 24.dp
    /** Space above the first and below the last port row. */
    public val PortsPadding: Dp = BtSpace.space1
    /** Estimated height of one inline field before the node is measured (label, gap, `control-md` box, gap). */
    public val FieldEstimate: Dp = 64.dp

    /** Port handle: visual size, and the square around it that takes a press or a dropped wire. */
    public val PortSize: Dp = 10.dp
    public val PortHitSize: Dp = 20.dp
    /** Port handle outline (a free port is a ring, a connected one is filled). */
    public val PortStroke: Dp = BtStroke.strokeBracket

    /** Wires: width at rest, on hover, when selected (plus the `signal-soft` halo around a selected wire). */
    public val WireWidth: Dp = BtStroke.strokeBracket
    public val WireHoverWidth: Dp = 3.dp
    public val WireHaloWidth: Dp = 8.dp
    /** How far from a wire (on screen) a press still hits it. */
    public val WireHitTolerance: Dp = 6.dp
    /** Horizontal reach of a wire's control points: half the horizontal distance, at least this. */
    public val WireMinReach: Dp = 48.dp
    /** Segments a wire is split into for hit testing. */
    public const val WIRE_HIT_SEGMENTS: Int = 24
    /** Dash and gap of the wire preview while it is not over a port that takes it. */
    public val PreviewDash: Dp = 6.dp

    /** A press that moves less than this (on screen) is a click, not a drag. */
    public val DragSlop: Dp = BtSpace.space1
    /** Port label and node title text: the `label` token's size in the `code` face (labels are not upper-cased here). */
    public val PortLabelFontSize: TextUnit = 12.sp
    public val PortLabelLineHeight: TextUnit = 16.sp
    /** Node titles: the `code` style at weight 600, as a selected tree row. */
    public val TitleWeight: FontWeight = FontWeight(600)

    /** Space kept between a node revealed by the keyboard and the edge of the canvas. */
    public val RevealMargin: Dp = BtSpace.space8
    /** Padding around the graph for [GraphViewport.fit]. */
    public val FitPadding: Dp = BtSpace.space8

    /** Snapping and keyboard moves use the grid step; a pasted or duplicated piece lands this many steps from its original. */
    public const val PASTE_OFFSET_STEPS: Int = 2

    /** Comment frames: the title strip (drag handle) height, the space a new frame leaves around its nodes, the
     *  distance from an edge (on screen) that still grabs it to resize, and the smallest size a resize allows. */
    public val FrameHeaderHeight: Dp = BtSize.controlSm
    public val FramePadding: Dp = BtSpace.space6
    public val FrameEdgeTolerance: Dp = BtSpace.space1
    public val FrameMinSize: Dp = BtSpace.space16

    /** Below this zoom nodes are drawn in a simplified level of detail: frame, accent, title and ports, no fields or labels. */
    public const val LOD_ZOOM: Float = 0.5f

    /** Titles the level of detail keeps laid out before it starts again (each distinct title and width is one). */
    public const val LOD_TITLE_CACHE: Int = 4096

    /** Culling: nodes are composed in chunks of this many world dp, with this margin around the view (world dp). */
    public const val CULL_CHUNK: Float = 256f
    public const val CULL_MARGIN: Float = 128f
    /** Spatial index cell (world dp), and the most cells one wire is filed under before it is checked on every query. */
    public const val INDEX_CELL: Float = 512f
    public const val INDEX_MAX_WIRE_CELLS: Long = 64

    /** The minimap: its size on screen and the space it keeps from the canvas edge. */
    public val MinimapWidth: Dp = 192.dp
    public val MinimapHeight: Dp = 128.dp

    /** The zoom readout keeps this width, so the controls do not shift as the percentage changes ("100 %"). */
    public val ZoomReadoutWidth: Dp = BtSpace.space12
    /** The fit glyph: its line weight in hairlines, and the length of each corner mark as a share of its side. */
    public const val FIT_GLYPH_STROKE: Float = 1.5f
    public const val FIT_GLYPH_ARM: Float = 0.38f

    /** The add-node menu: its width, and the most its list grows before it scrolls (about eight rows). */
    public val AddMenuWidth: Dp = 256.dp
    public val AddMenuListMaxHeight: Dp = 264.dp

    /** Widest the empty-graph EmptyState grows, so it reads as a note on the canvas, not a banner (about 50 characters of body text). */
    public val EmptyStateMaxWidth: Dp = 420.dp
}
