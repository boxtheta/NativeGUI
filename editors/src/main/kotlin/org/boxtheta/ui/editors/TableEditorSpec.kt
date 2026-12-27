package org.boxtheta.ui.editors

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.ScrollbarSpec
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSize
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke

/** Defaults of [TableEditor]'s parameters. */
public object TableEditorDefaults {
    /** The accessible name of the grid when none is given. */
    public val LABEL: String get() = Texts.table.label

    /** Rows shown before the grid scrolls, when its height is left to it. */
    public const val MAX_VISIBLE_ROWS: Int = 12
}

/** Table editor values without a token, and its behaviour constants. */
internal object TableEditorSpec {
    /** Body row height, the rule included: `control-sm`, denser than DataTable's 37 px rows (an editing grid). */
    val RowHeight = BtSize.controlSm

    /** Header height: the same as a body row. */
    val HeaderHeight = BtSize.controlSm

    /** Cell padding left and right: DataTable's `space-3` is too wide for a dense grid; `space-2`. */
    val CellPaddingH = BtSpace.space2

    /** Header name size: DataTable's 11 px `th`. */
    val HeaderFontSize = 11.sp

    /** The active cell's outline (`signal`) and an invalid cell's (`fault`). */
    val ActiveStroke = BtStroke.strokeBracket
    val InvalidStroke = BtStroke.strokeHairline

    /** A column without a width gets an equal share of what is left, but not less than this. */
    val MinAutoWidth = 96.dp

    /** A column dragged narrower stops here. */
    val MinColumnWidth = 40.dp

    /** The choice list is as wide as its cell or its longest option, and not narrower than this. */
    val ChoiceMinWidth = 160.dp

    /** How far either side of a header border the resize handle reaches. */
    val ResizeHandle = 4.dp

    /** Scrollbars: the library's [org.boxtheta.ui.components.Scrollbar] ([ScrollbarSpec]). */
    val ScrollbarThickness = ScrollbarSpec.Thickness

    /** Wheel scroll per unit (macOS reports pixel-like deltas, others notches). */
    val ScrollPerUnit = if (BtPlatform.isMac) 10.dp else 64.dp

    /** Fewest digits the row-number gutter makes room for. */
    const val GUTTER_MIN_DIGITS = 2

    /** Text layouts kept by the grid's text measurer (about the cells of two screens). */
    const val LAYOUT_CACHE = 1024

    /** A column turned into a Choice offers at most this many of its distinct values. */
    const val CHOICE_FROM_VALUES_MAX = 50

    /** Shown for a line break inside a cell (the cell is one line high). */
    const val LINE_BREAK = "⏎"
}
