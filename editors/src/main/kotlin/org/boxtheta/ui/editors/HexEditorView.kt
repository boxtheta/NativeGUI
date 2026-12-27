package org.boxtheta.ui.editors

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlin.math.max
import kotlin.math.min

/** The two columns of a [HexEditor] that hold the bytes: hex pairs, and the same bytes as text. */
public enum class HexColumn { Hex, Text }

/** Overwrite (typing replaces the byte under the cursor; the size never changes) or Insert (typing inserts). */
public enum class HexMode { Overwrite, Insert }

/** The colour role of a [HexRegion]: a soft ground from the status tokens, never the selection's `signal-soft`. */
public enum class HexRegionTone { Neutral, Nominal, Caution, Fault }

/**
 * A labelled stretch of the bytes, shown and not edited: [range] (byte offsets, inclusive) drawn on a tinted
 * ground with an underline in both the hex and the text column, [label] in a tooltip on hover and in the status bar
 * for the cursor byte, [description] read by assistive technology with it. Regions may not overlap; a region that
 * reaches past the end of the bytes is drawn up to the end.
 */
@Immutable
public data class HexRegion(
    val range: IntRange,
    val label: String,
    val tone: HexRegionTone = HexRegionTone.Neutral,
    val description: String? = null,
) {
    init {
        require(!range.isEmpty() && range.first >= 0) { "region $label has an empty or negative range $range" }
    }

    public companion object {
        /** Throws [IllegalArgumentException] when two of [regions] overlap (what [HexEditor] does with them). */
        public fun validate(regions: List<HexRegion>) {
            val sorted = regions.sortedBy { it.range.first }
            for (i in 1 until sorted.size) {
                val a = sorted[i - 1]
                val b = sorted[i]
                require(b.range.first > a.range.last) { "regions ${a.label} (${a.range}) and ${b.label} (${b.range}) overlap" }
            }
        }

        /** The region holding byte [offset] in [regions] (sorted by start), or null. */
        internal fun at(regions: List<HexRegion>, offset: Int): HexRegion? {
            var lo = 0
            var hi = regions.size - 1
            while (lo <= hi) {
                val mid = (lo + hi) ushr 1
                val r = regions[mid].range
                when {
                    offset < r.first -> hi = mid - 1
                    offset > r.last -> lo = mid + 1
                    else -> return regions[mid]
                }
            }
            return null
        }
    }
}

/**
 * The view state of a [HexEditor] that the application may hold, read and set: the cursor, the selection, the
 * column the keys go to, the edit mode, the row width and the inspector's byte order. None of it is part of the
 * bytes and none of it is undone.
 *
 * [cursor] is a byte offset, 0 to size − 1, or size (the append position) when the bytes can grow. The selection
 * runs from [anchor] to [cursor], both inclusive; [anchor] null means no selection (the cursor byte alone is
 * then what the inspector reads and what typing replaces).
 */
@Stable
public class HexEditorView(
    bytesPerRow: Int = HexEditorDefaults.BYTES_PER_ROW_AUTO,
    endianness: Endianness = Endianness.Little,
    mode: HexMode = HexMode.Overwrite,
) {
    /** The byte under the cursor. */
    public var cursor: Int by mutableIntStateOf(0)

    /** Where the selection started (inclusive), or null when nothing is selected. */
    public var anchor: Int? by mutableStateOf(null)

    /** The column typing, copy and paste go to. */
    public var column: HexColumn by mutableStateOf(HexColumn.Hex)

    /** Overwrite or insert. Insert is only used when the bytes may grow ([HexEditor]'s `resizable`). */
    public var mode: HexMode by mutableStateOf(mode)

    /** Bytes per row: [HexEditorDefaults.BYTES_PER_ROW_AUTO] (16, or 8 or 4 when the width is short), or 4, 8, 16, 32. */
    public var bytesPerRow: Int by mutableIntStateOf(bytesPerRow)

    /** The byte order of the number inspector. */
    public var endianness: Endianness by mutableStateOf(endianness)

    /** The selected offsets, or null. */
    public val selection: IntRange? get() = anchor?.let { min(it, cursor)..max(it, cursor) }

    /** Moves the cursor to [offset] and clears the selection. */
    public fun moveTo(offset: Int) {
        cursor = offset
        anchor = null
        pendingNibble = -1
    }

    /** Selects [range] (inclusive); the cursor goes to its last byte. */
    public fun select(range: IntRange) {
        anchor = range.first
        cursor = range.last
        pendingNibble = -1
    }

    /** A fixed-size editor's last byte was just typed: the next typed byte has no room (until the cursor moves). */
    internal var full: Boolean by mutableStateOf(false)

    /** The first digit of a half-typed byte at the cursor (0 to 15), or −1: shown as `A_` until the second digit. */
    public var pendingNibble: Int by mutableIntStateOf(-1)

    /** Scroll position of the body in px. */
    internal var scrollPx: Float by mutableFloatStateOf(0f)

    /** What the Find and Go to fields hold, and what they report ("Not found", "Wrapped to the start"; an offset error). */
    public var findQuery: String by mutableStateOf("")
    public var findMessage: String? by mutableStateOf(null)

    /** The [findMessage] that says nothing was found, as it was said, so that it can be told from the others. */
    internal var notFound: String? by mutableStateOf(null)
    public var gotoText: String by mutableStateOf("")
    public var gotoError: String? by mutableStateOf(null)

    /** Which search field the bare editor's search bar shows (only without the toolbar), or null when it is closed. */
    internal var searchBar: HexSearchField? by mutableStateOf(null)

    /** Asks the toolbar or the search bar to focus a field. */
    internal var focusRequest: HexSearchField? by mutableStateOf(null)

    /** The last announcement (a polite live region) and the message shown in the status bar, if any. */
    internal var announcement: String by mutableStateOf("")
    internal var message: String? by mutableStateOf(null)

    /** Opens Find with [query] when given, and focuses its field when [focus]. */
    public fun openFind(query: String? = null, focus: Boolean = true) {
        if (query != null) findQuery = query
        searchBar = HexSearchField.Find
        if (focus) focusRequest = HexSearchField.Find
    }

    /** Opens Go to with [text] when given, and focuses its field when [focus]. */
    public fun openGoTo(text: String? = null, focus: Boolean = true) {
        if (text != null) gotoText = text
        searchBar = HexSearchField.GoTo
        if (focus) focusRequest = HexSearchField.GoTo
    }
}

internal enum class HexSearchField { Find, GoTo }

/** Remembers a [HexEditorView]. */
@Composable
public fun rememberHexEditorView(
    bytesPerRow: Int = HexEditorDefaults.BYTES_PER_ROW_AUTO,
    endianness: Endianness = Endianness.Little,
    mode: HexMode = HexMode.Overwrite,
): HexEditorView = remember { HexEditorView(bytesPerRow, endianness, mode) }
