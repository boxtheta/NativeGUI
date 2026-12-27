package org.boxtheta.ui.editors

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import java.math.BigDecimal

/** Where a column's cells sit in their width. */
public enum class TableAlign { Start, End }

/**
 * The type of a [TableColumn]: what its cells' text must be. Cell values are always text, kept as typed; the type
 * only says whether the text fits ([check]) and how the column is shown. Nothing is converted to a binary number:
 * [Number] reads the text as an exact decimal, so integers above 2^53 and long fractions are compared exactly.
 */
@Immutable
public sealed interface TableColumnType {
    /** The short name shown in the header after the column's name ("text", "number", …). */
    public val typeName: String

    /** How the column's cells are aligned. */
    public val align: TableAlign get() = TableAlign.Start

    /** Whether the cells are set in the mono face (`code`; `data` with tabular figures for numbers). */
    public val monospace: kotlin.Boolean get() = false

    /** Text shown in `ink-faint` in an empty cell, or null. */
    public val placeholder: String? get() = null

    /** Why [text] does not fit (a short phrase, "not a number"), or null when it does. Empty text always fits here. */
    public fun check(text: String): String?

    /** Any text. */
    public data object Text : TableColumnType {
        override val typeName: String get() = Texts.table.type.text
        override fun check(text: String): String? = null
    }

    /**
     * A decimal number: an optional sign, digits with an optional `.` fraction, an optional exponent (`1e3`); no
     * spaces, no thousands separators. [min] and [max] bound it (inclusive), [decimals] caps the digits after the
     * point as typed (`1.50` has two). Compared as [BigDecimal], never as a Double.
     */
    public data class Number(val min: BigDecimal? = null, val max: BigDecimal? = null, val decimals: Int? = null) : TableColumnType {
        /** Bounds as text: `Number("0", "18446744073709551615")`. */
        public constructor(min: String?, max: String?, decimals: Int? = null) : this(min?.let(::BigDecimal), max?.let(::BigDecimal), decimals)

        override val typeName: String get() = Texts.table.type.number
        override val align: TableAlign get() = TableAlign.End
        override val monospace: kotlin.Boolean get() = true

        override fun check(text: String): String? {
            val v = parseDecimal(text) ?: return Texts.table.problem.notNumber
            if (min != null && v < min) return Texts.table.problem.belowMinimum(minimum = min.toPlainString())
            if (max != null && v > max) return Texts.table.problem.aboveMaximum(maximum = max.toPlainString())
            if (decimals != null && v.scale() > decimals) {
                return if (decimals == 0) Texts.table.problem.notWholeNumber else Texts.table.problem.tooManyDecimals(decimals)
            }
            return null
        }
    }

    /** One of [options], exactly as written. */
    public data class Choice(val options: List<String>) : TableColumnType {
        override val typeName: String get() = Texts.table.type.choice
        override fun check(text: String): String? = if (text in options) null else Texts.table.problem.notOption
    }

    /** A checkbox: `true` or `false` (either case). */
    public data object Boolean : TableColumnType {
        override val typeName: String get() = Texts.table.type.checkbox
        override fun check(text: String): String? = if (text.equals("true", true) || text.equals("false", true)) null else Texts.table.problem.notBoolean

        /** Whether [text] reads as checked. */
        public fun isChecked(text: String): kotlin.Boolean = text.equals("true", ignoreCase = true)
    }

    /**
     * Text the application validates: [validate] returns the message for text that does not fit (shown as the
     * built-in types' are), or null. For u64, hex integers, exact floats, UUIDs, timestamps: the cell stays text.
     * [name] is shown in the header.
     */
    public class Custom(
        public val name: String,
        public val validate: (String) -> String?,
        override val align: TableAlign = TableAlign.Start,
        override val monospace: kotlin.Boolean = true,
        override val placeholder: String? = null,
    ) : TableColumnType {
        override val typeName: String get() = name
        override fun check(text: String): String? = validate(text)
        override fun toString(): String = "Custom($name)"
    }

    public companion object {
        /** [text] as an exact decimal when it is one in the form [Number] accepts, else null. */
        public fun parseDecimal(text: String): BigDecimal? {
            var i = 0
            val n = text.length
            if (n == 0) return null
            if (text[0] == '+' || text[0] == '-') i++
            var digits = 0
            while (i < n && text[i].isAsciiDigit()) { i++; digits++ }
            if (i < n && text[i] == '.') {
                i++
                while (i < n && text[i].isAsciiDigit()) { i++; digits++ }
            }
            if (digits == 0) return null
            if (i < n && (text[i] == 'e' || text[i] == 'E')) {
                i++
                if (i < n && (text[i] == '+' || text[i] == '-')) i++
                var exp = 0
                while (i < n && text[i].isAsciiDigit()) { i++; exp++ }
                if (exp == 0) return null
            }
            if (i != n) return null
            return runCatching { BigDecimal(text) }.getOrNull()
        }

        private fun Char.isAsciiDigit() = this in '0'..'9'
    }
}

/**
 * One column of a [Table]: a unique [id], the [name] in the header, its [type], its [width] (null: an equal share
 * of the width left by the columns that have one), whether its cells are [editable], and whether a cell may be
 * empty ([required] false) or must not ([required] true).
 */
@Immutable
public data class TableColumn(
    val id: String,
    val name: String,
    val type: TableColumnType = TableColumnType.Text,
    val width: Dp? = null,
    val editable: Boolean = true,
    val required: Boolean = false,
) {
    /** Why [text] does not fit this column, or null. */
    public fun check(text: String): String? = if (text.isEmpty()) (if (required) Texts.table.problem.required else null) else type.check(text)
}

/**
 * A cell of a [Table] that does not fit its column: zero-based [row] and [column], and the [message].
 * [firstRowNumber] is the number the rows are named from: 1 from the table itself ([Table.firstProblem]), the
 * editor's numbering from a [TableEditorState] ([TableEditorState.firstProblem] follows its view's
 * [TableEditorView.firstRowNumber]), so [describe] names the cell as the editor's gutter does.
 */
@Immutable
public data class TableProblem(val row: Int, val column: Int, val message: String, val firstRowNumber: Int = 1) {
    /** "B4: not a number", with rows numbered from [firstRowNumber] (by default this problem's own). */
    public fun describe(firstRowNumber: Int = this.firstRowNumber): String = "${Table.cellName(row, column, firstRowNumber)}: $message"
}

/**
 * The data a [TableEditor] edits: [columns] and [rows], each row a list of cell texts, one per column. Immutable;
 * edits ([TableEdit]) make new tables. Cells keep their text as typed; text that does not fit its column is kept
 * and reported by [problemAt], [firstProblem] and [validate], never refused.
 */
@Immutable
public class Table(public val columns: List<TableColumn>, public val rows: List<List<String>> = emptyList()) {
    init {
        val ids = HashSet<String>()
        for (c in columns) require(ids.add(c.id)) { "column id ${c.id} is used twice" }
        for ((i, r) in rows.withIndex()) require(r.size == columns.size) { "row $i has ${r.size} cells for ${columns.size} columns" }
    }

    public val rowCount: Int get() = rows.size
    public val columnCount: Int get() = columns.size

    /** The text of the cell at [row], [column]. */
    public fun cell(row: Int, column: Int): String = rows[row][column]

    /** Why the cell at [row], [column] does not fit its column, or null. */
    public fun problemAt(row: Int, column: Int): String? = columns[column].check(rows[row][column])

    /** The first cell (row by row) that does not fit, or null when every cell fits. Found once; said when asked for. */
    public val firstProblem: TableProblem? get() = firstBadCell?.let { (r, c) -> problemAt(r, c)?.let { TableProblem(r, c, it) } }

    private val firstBadCell: Pair<Int, Int>? by lazy {
        for (r in rows.indices) for (c in columns.indices) if (problemAt(r, c) != null) return@lazy r to c
        null
    }

    /** True when every cell fits its column. */
    public val isValid: Boolean get() = firstProblem == null

    /** Every cell that does not fit, row by row. */
    public fun validate(): List<TableProblem> {
        val out = ArrayList<TableProblem>()
        for (r in rows.indices) for (c in columns.indices) problemAt(r, c)?.let { out += TableProblem(r, c, it) }
        return out
    }

    /** An empty row for these columns. */
    public fun blankRow(): List<String> = List(columns.size) { "" }

    /** The index of the column with [id], or −1. */
    public fun columnIndex(id: String): Int = columns.indexOfFirst { it.id == id }

    /** An id no column has yet: `c1`, `c2`, … */
    public fun newColumnId(): String {
        var i = 1
        while (columns.any { it.id == "c$i" }) i++
        return "c$i"
    }

    override fun equals(other: Any?): Boolean = other is Table && columns == other.columns && rows == other.rows
    override fun hashCode(): Int = 31 * columns.hashCode() + rows.hashCode()
    override fun toString(): String = "Table(${columns.map { it.name }}, ${rows.size} rows)"

    /** These rows and columns as CSV (RFC 4180), see [TableCsv.write]. */
    public fun toCsv(separator: Char = ',', header: Boolean = true, lineEnding: String = "\r\n"): String =
        TableCsv.write(this, separator, header, lineEnding)

    public companion object {
        /** No columns, no rows. */
        public val Empty: Table = Table(emptyList(), emptyList())

        /** A table read from CSV text (RFC 4180), see [TableCsv.read]. */
        public fun fromCsv(text: String, separator: Char = ',', header: Boolean = true, columns: List<TableColumn>? = null): TableCsvResult =
            TableCsv.read(text, separator, header, columns)

        /** A column's letters: A … Z, AA, AB, … for [index] 0, 1, … */
        public fun columnName(index: Int): String {
            var i = index
            val sb = StringBuilder()
            do {
                sb.append('A' + i % 26)
                i = i / 26 - 1
            } while (i >= 0)
            return sb.reverse().toString()
        }

        /**
         * A cell's name, A1 style: the column's letters, then the row's number as the gutter shows it, so with
         * [firstRowNumber] 0 the first cell is A0.
         */
        public fun cellName(row: Int, column: Int, firstRowNumber: Int = 1): String = "${columnName(column)}${row + firstRowNumber}"
    }
}
