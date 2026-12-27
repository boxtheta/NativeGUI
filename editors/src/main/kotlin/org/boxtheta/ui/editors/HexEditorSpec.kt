package org.boxtheta.ui.editors

import androidx.compose.ui.unit.Dp
import org.boxtheta.ui.components.ScrollbarSpec
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import androidx.compose.ui.unit.dp

/**
 * What the HexEditor's toolbar shows (`HexEditor(toolbar = …)`; `toolbar = true` / `false` is [Full] / [None]):
 * - [Full]: Undo, Redo, Go to, Find with previous and next, then the mode, bytes per row and byte order.
 * - [Compact]: Undo, Redo, the mode and the byte order, and a More menu with Go to, Find, Find next and Find
 *   previous, so it fits one row in a 520 dp dialog. Go to and Find open the dense search bar above the body, as
 *   without a toolbar; their keys (Cmd/Ctrl+G, Cmd/Ctrl+F, F3, Shift+F3) work as everywhere. Bytes per row stays
 *   Auto unless `bytesPerRow` fixes it.
 * - [None]: no toolbar; the status bar shows the mode as a control that toggles it.
 */
public enum class HexEditorToolbar { Full, Compact, None }

/** HexEditor words and defaults. */
public object HexEditorDefaults {
    /** The accessible name of the editing surface when none is given. */
    public val LABEL: String get() = Texts.hex.label
    /** `bytesPerRow`: 16 when the width allows, else 8, else 4. */
    public const val BYTES_PER_ROW_AUTO: Int = 0
    /** The fixed row widths the toolbar offers besides Auto. */
    public val BYTES_PER_ROW_CHOICES: List<Int> = listOf(4, 8, 16, 32)
    /** Rows the body grows to before it scrolls, when nothing else bounds its height. */
    public const val MAX_VISIBLE_ROWS: Int = 16
}

/**
 * HexEditor values the design system has no token for; colours, type, strokes and spacing come from the tokens.
 * Lengths in the body are counted in mono character advances (`ch`) of the `code` style, so every column sits on
 * the same character grid.
 */
public object HexEditorSpec {
    /** Hex digits of the offset column (4 GB of addresses). */
    public const val OFFSET_DIGITS: Int = 8
    /** A wider gap (one more `ch`) after every this many bytes of the hex column. */
    public const val GROUP: Int = 8
    /** Space between a column and the hairline that separates it from the next, on each side. */
    public val ColumnGap: Dp = BtSpace.space3
    /** Space around the three columns: left and right of the body, and above and below the rows. */
    public val BodyPaddingH: Dp = BtSpace.space3
    public val BodyPaddingV: Dp = BtSpace.space1
    /** The cursor's outline: in the column the keys go to, and in the other column. */
    public val CursorStroke: Dp = BtStroke.strokeBracket
    public val CursorStrokeOther: Dp = BtStroke.strokeHairline
    /** The line under a region's bytes. */
    public val RegionUnderline: Dp = BtStroke.strokeHairline
    /** The tick at a region's first byte, in both columns: a vertical line the row's height in the tone's line colour. */
    public val RegionTick: Dp = BtStroke.strokeHairline
    /** The gap a region's ground and underline leave before a region that starts right after it. */
    public val RegionGap: Dp = BtStroke.strokeHairline
    /** Width of the body's scrollbar: the library's [org.boxtheta.ui.components.Scrollbar] ([ScrollbarSpec]). */
    public val ScrollbarThickness: Dp = ScrollbarSpec.Thickness
    public val ScrollbarMinHeight: Dp = ScrollbarSpec.MinThumbLength
    /**
     * Scroll per unit of wheel or two-finger scroll, as Compose's scroll containers use: macOS reports precise
     * trackpad deltas in small units; a wheel notch elsewhere is one unit.
     */
    public val ScrollPerUnit: Dp = if (BtPlatform.isMac) 10.dp else 64.dp
    /** The search fields' width in the toolbar (about 18 characters of `data`). */
    public val SearchFieldWidth: Dp = 184.dp
    /** A line of the status bar (`StatusBar`: 12 px mono on a 20 px line). */
    public val StatusLineHeight: Dp = 20.dp
    /** The most lines the status bar takes: past it, values are left out in [STATUS_DROP_ORDER]. */
    public const val STATUS_MAX_LINES: Int = 2
    /**
     * The status bar's items in the order they are left out when the bar would take more than [STATUS_MAX_LINES]
     * lines (ids: inspector types, then "order", "region", "changed", "selection"). Offset, size, the mode and a
     * message always stay. The wide and the signed values go first; u32 (a 32-bit value, the commonest), then the
     * byte order, last.
     */
    public val STATUS_DROP_ORDER: List<String> = listOf(
        "f64", "i64", "u64", "f32", "i16", "i8", "i32", "u16", "u8", "u32", "order", "region", "changed", "selection",
    )
    /**
     * Turns off the code face's ligatures, which draw `!=` as one sign and `->` as an arrow: each byte is a character
     * of its own. Without the quotes CSS has around the names: with them Compose ignores it.
     */
    internal const val NO_LIGATURES: String = "calt 0, liga 0"
    /** Text layouts the body keeps (a row is three: offset, hex, text): several screens of rows. */
    public const val LAYOUT_CACHE: Int = 512
}
