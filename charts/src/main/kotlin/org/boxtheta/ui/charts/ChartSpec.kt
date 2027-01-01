package org.boxtheta.ui.charts

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke

/** Chart values the design system has no token for. Colours, type and the rest come from the tokens. */
internal object ChartSpec {
    /** Labels of the axes: the `data` style at the size of a gauge's range figures. Names and values are one size up. */
    val TickFontSize = 11.sp
    val TickLineHeight = 14.sp
    val NameFontSize = 12.sp
    val NameLineHeight = 16.sp
    val ValueWeight = FontWeight(600)

    /** One line of a chart's head (title and legend), the space under the head, and between two charts. */
    val HeadLine: Dp = 18.dp
    val HeadGap: Dp = BtSpace.space2
    val ChartGap: Dp = BtSpace.space2

    /** The lane of the findings over the first chart. */
    val Lane: Dp = 18.dp
    /** The x axis: ticks and labels, its title, and the scrollbar under them. */
    val TickLength: Dp = BtSpace.space1
    val AxisLabels: Dp = 24.dp
    val AxisTitle: Dp = 16.dp
    val ScrollbarGap: Dp = 2.dp
    /** Between the labels of the y axis and the chart, and to the right of the chart (half of a point stands out there). */
    val LabelGap: Dp = BtSpace.space2
    val EndRoom: Dp = 6.dp
    /** The least height one step of the y axis takes, and the space two labels of the x axis keep. */
    val StepHeight: Dp = 28.dp
    const val MAX_Y_PIECES = 6
    val LabelApart: Dp = 26.dp
    const val MAX_X_PIECES = 12
    /** The same for the short names under bars. */
    val BinLabelApart: Dp = 14.dp
    const val MAX_BIN_PIECES = 32

    /** Between the entries of a legend, and between an entry's name and its value. */
    val KeyApart: Dp = 14.dp
    val KeyGap: Dp = 6.dp
    /** The names at the ends of the lines take at most this part of the width; else the legend alone has them. */
    const val MAX_NAMES_SHARE = 0.3f

    /** A line of many values, and one of a table's few. */
    val LineWidth: Dp = 1.5.dp
    val TableLineWidth: Dp = BtStroke.strokeBracket
    /** The band behind a line, the fill under one, and the areas of stacked series, over the ground. */
    const val BAND_ALPHA = 0.38f
    const val FILL_ALPHA = 0.14f
    const val STACK_ALPHA = 0.7f
    /** What is outside of the chosen range lies under this much of the ground. */
    const val OUTSIDE_ALPHA = 0.58f
    /** A finding's band. */
    const val FINDING_ALPHA = 0.4f

    /** A table's point and the ring of ground around it; where points stand closer than [PointsTight], smaller ones. */
    val Point: Dp = 3.dp
    val PointRing: Dp = 1.5.dp
    val PointTight: Dp = 2.4.dp
    val PointTightRing: Dp = 0.4.dp
    val PointsTight: Dp = 26.dp
    val PointHover: Dp = 4.dp

    /** The marker: its line and the handle at its top. */
    val MarkerWidth: Dp = BtStroke.strokeBracket
    val HandleWidth: Dp = 8.dp
    val HandleHeight: Dp = 14.dp
    /** How far from the marker or an end of the range a press still takes hold of it. */
    val MarkerReach: Dp = 6.dp
    val EdgeReach: Dp = 4.dp
    /** How far from a finding's line the box at the pointer still names it. */
    val FindingReach: Dp = 5.dp
    /** A press that moves less than this is a click. */
    val DragSlop: Dp = BtSpace.space1

    /** The box at the pointer: how far from it, and how far it keeps from the lines. */
    val BoxApart: Dp = 16.dp
    val BoxClear: Dp = 8.dp

    /** Hatching of a gap. */
    val Hatch: Dp = 7.dp

    /** Zoom of one key press, as in the node editor, and per unit of the wheel: 2^(−delta × this). A chart zooms much further, so its wheel does more. */
    const val ZOOM_KEY_FACTOR = 1.25
    const val ZOOM_WHEEL_PER_UNIT = 0.3
    /** Moving along per unit of the wheel, as Compose's own scroll containers. */
    val ScrollPerUnit: Dp = if (BtPlatform.isMac) 10.dp else 64.dp
    /** Page Up and Page Down move the marker by this part of what is visible. */
    const val PAGE = 0.1

    /** Bars: from this width on each has a gap beside it; narrower ones run together under one outline. */
    val BarSeparate: Dp = 4.dp
    val BarWide: Dp = 10.dp
    val OutlineWidth: Dp = 1.25.dp

    /** A table drawn in shades: its scale at the side, and the least height of a cell that has its value in it. */
    val ScaleWidth: Dp = BtSpace.space2
    val ScaleRoom: Dp = 12.dp
    val CellText: Dp = 16.dp
    /** From this size on there is a hairline of ground between cells. */
    val CellGapFrom: Dp = 6.dp
    /** The height that the name of a row takes. */
    val RowLabel: Dp = 14.dp

    /** How long the marker rests before a screen reader is told where it is. */
    const val ANNOUNCE_MILLIS = 300L
}
