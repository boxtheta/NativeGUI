package org.boxtheta.ui.editors

import androidx.compose.runtime.Immutable

/** What [Table.fromCsv] returns: the table, or where and why the text is not CSV. */
@Immutable
public sealed interface TableCsvResult {
    /** The table read. [raggedRows] lists the rows (zero-based, data rows) that had fewer or more fields than columns. */
    public data class Success(val table: Table, val raggedRows: List<Int> = emptyList()) : TableCsvResult

    /** The text is not CSV: one-based [line] and [column] of the problem, and the [message]. */
    public data class Failure(val line: Int, val column: Int, val message: String) : TableCsvResult {
        override fun toString(): String = Texts.table.csv.failure(line = line, column = column, message = message)
    }

    /** The table, or throws [IllegalArgumentException] with the failure. */
    public fun getOrThrow(): Table = when (this) {
        is Success -> table
        is Failure -> throw IllegalArgumentException(toString())
    }
}

/**
 * CSV (RFC 4180) and the tab-separated text the clipboard carries.
 *
 * Reading: fields are separated by the separator and records by CRLF, LF or CR. A field that starts with `"` is
 * quoted: it runs to the next lone `"`, `""` inside stands for one `"`, and it may hold separators and line breaks.
 * A `"` inside an unquoted field is kept as text. Text after a closing quote other than a separator or line end,
 * and a quote that never closes, are failures. A byte order mark at the start is skipped. A final line break does
 * not make an empty record. Records shorter than the widest are padded with empty cells (and reported as ragged),
 * longer ones are cut when [columns] are given.
 *
 * Writing: a field is quoted when it holds the separator, a quote, CR or LF, or starts or ends with a space; quotes
 * double. Records end with the line ending (CRLF by default), the last one too.
 */
public object TableCsv {
    private const val BYTE_ORDER_MARK = '\uFEFF'

    /** Reads [text]. With [header], the first record names the columns. [columns] fix the columns (their names win). */
    public fun read(text: String, separator: Char = ',', header: Boolean = true, columns: List<TableColumn>? = null): TableCsvResult {
        require(separator != '"' && separator != '\r' && separator != '\n') { "the separator cannot be a quote or a line break" }
        val records = when (val r = parse(text, separator)) {
            is Parsed.Ok -> r.records
            is Parsed.Bad -> return r.failure
        }
        val head = if (header && records.isNotEmpty()) records[0] else null
        val data = if (header && records.isNotEmpty()) records.subList(1, records.size) else records
        val width = columns?.size ?: maxOf(head?.size ?: 0, data.maxOfOrNull { it.size } ?: 0)
        val cols = columns ?: List(width) { i ->
            val name = head?.getOrNull(i)?.takeIf { it.isNotBlank() } ?: Table.columnName(i)
            TableColumn("c${i + 1}", name)
        }
        val ragged = ArrayList<Int>()
        val rows = data.mapIndexed { i, rec ->
            if (rec.size != width) ragged += i
            when {
                rec.size == width -> rec
                rec.size < width -> rec + List(width - rec.size) { "" }
                else -> rec.subList(0, width)
            }
        }
        return TableCsvResult.Success(Table(cols, rows), ragged)
    }

    /** [table] as CSV; with [header] the first record holds the column names. */
    public fun write(table: Table, separator: Char = ',', header: Boolean = true, lineEnding: String = "\r\n"): String {
        val sb = StringBuilder()
        fun record(fields: List<String>) {
            fields.forEachIndexed { i, f ->
                if (i > 0) sb.append(separator)
                sb.append(quote(f, separator))
            }
            sb.append(lineEnding)
        }
        if (header) record(table.columns.map { it.name })
        for (r in table.rows) record(r)
        return sb.toString()
    }

    /** One field, quoted when it must be. */
    public fun quote(field: String, separator: Char): String {
        val must = field.any { it == separator || it == '"' || it == '\n' || it == '\r' } ||
            (field.isNotEmpty() && (field.first() == ' ' || field.last() == ' '))
        return if (must) "\"" + field.replace("\"", "\"\"") + "\"" else field
    }

    /**
     * A rectangle of cells as the clipboard carries it: tab-separated, LF line ends, quoted as CSV where needed, so that
     * [fromTsv] gives the same cells. For that, a first cell that begins with U+FEFF is quoted too (it would be taken for
     * a byte order mark), and a column that ends with an empty cell has a last line end (without it, that cell is none).
     */
    public fun toTsv(cells: List<List<String>>): String = buildString {
        for ((i, r) in cells.withIndex()) {
            if (i > 0) append('\n')
            r.forEachIndexed { k, f ->
                if (k > 0) append('\t')
                val quoted = quote(f, '\t')
                append(if (isEmpty() && quoted.startsWith(BYTE_ORDER_MARK)) "\"$f\"" else quoted)
            }
        }
        if (cells.size > 1 && cells.last().singleOrNull()?.isEmpty() == true) append('\n')
    }

    /**
     * Clipboard text as a rectangle of cells: tab-separated if it holds a tab, else one column per line. A final
     * line break is dropped. Quoted fields are read as CSV; text that is not valid CSV is split plainly.
     */
    public fun fromTsv(text: String): List<List<String>> {
        if (text.isEmpty()) return listOf(listOf(""))
        val parsed = parse(text, '\t')
        val records = if (parsed is Parsed.Ok) parsed.records else text.trimEnd('\n', '\r').split(Regex("\r\n|\n|\r")).map { it.split('\t') }
        val width = records.maxOf { it.size }
        return records.map { if (it.size < width) it + List(width - it.size) { "" } else it }
    }

    private sealed interface Parsed {
        class Ok(val records: List<List<String>>) : Parsed
        class Bad(val failure: TableCsvResult.Failure) : Parsed
    }

    private fun parse(text: String, sep: Char): Parsed {
        val records = ArrayList<List<String>>()
        var fields = ArrayList<String>()
        val field = StringBuilder()
        var i = if (text.startsWith(BYTE_ORDER_MARK)) 1 else 0
        val n = text.length
        var line = 1
        var lineStart = i
        var atFieldStart = true
        var pendingRecord = false
        while (i < n) {
            val ch = text[i]
            if (atFieldStart && ch == '"') {
                // A quoted field.
                val qLine = line
                val qCol = i - lineStart + 1
                i++
                while (true) {
                    if (i >= n) return Parsed.Bad(TableCsvResult.Failure(qLine, qCol, Texts.table.csv.quoteNotClosed))
                    val q = text[i]
                    if (q == '"') {
                        if (i + 1 < n && text[i + 1] == '"') { field.append('"'); i += 2; continue }
                        i++
                        break
                    }
                    if (q == '\r' || q == '\n') {
                        if (q == '\r' && i + 1 < n && text[i + 1] == '\n') { field.append("\r\n"); i += 2 } else { field.append(q); i++ }
                        line++
                        lineStart = i
                        continue
                    }
                    field.append(q)
                    i++
                }
                if (i < n && text[i] != sep && text[i] != '\r' && text[i] != '\n') {
                    return Parsed.Bad(TableCsvResult.Failure(line, i - lineStart + 1, Texts.table.csv.textAfterQuote))
                }
                atFieldStart = false
                pendingRecord = true
                continue
            }
            when (ch) {
                sep -> {
                    fields += field.toString(); field.setLength(0)
                    atFieldStart = true
                    pendingRecord = true
                    i++
                }
                '\r', '\n' -> {
                    fields += field.toString(); field.setLength(0)
                    records += fields
                    fields = ArrayList()
                    i += if (ch == '\r' && i + 1 < n && text[i + 1] == '\n') 2 else 1
                    line++
                    lineStart = i
                    atFieldStart = true
                    pendingRecord = false
                }
                else -> {
                    field.append(ch)
                    atFieldStart = false
                    pendingRecord = true
                    i++
                }
            }
        }
        if (pendingRecord || field.isNotEmpty() || fields.isNotEmpty()) {
            fields += field.toString()
            records += fields
        }
        return Parsed.Ok(records)
    }
}
