package org.boxtheta.ui.editors

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TableCsvTest {
    private fun read(text: String, header: Boolean = true, sep: Char = ',') = Table.fromCsv(text, sep, header).getOrThrow()

    @Test fun readsPlainCsv() {
        val t = read("name,value\r\na,1\r\nb,2\r\n")
        assertEquals(listOf("name", "value"), t.columns.map { it.name })
        assertEquals(listOf(listOf("a", "1"), listOf("b", "2")), t.rows)
    }

    @Test fun quotesSeparatorsAndLineBreaks() {
        val t = read("a,b\n\"x,y\",\"say \"\"hi\"\"\"\n\"two\nlines\",\"cr\r\nlf\"\n")
        assertEquals(listOf("x,y", "say \"hi\""), t.rows[0])
        assertEquals(listOf("two\nlines", "cr\r\nlf"), t.rows[1])
    }

    @Test fun emptyFieldsAndRecords() {
        val t = read(",\n,\n", header = false)
        assertEquals(listOf(listOf("", ""), listOf("", "")), t.rows)
        assertEquals(listOf(listOf("", "", "")), read("a,b,c\n,,\n").rows)
        assertEquals(listOf(listOf("")), read("\"\"", header = false).rows)
        assertEquals(0, read("").rowCount)
        assertEquals(0, read("").columnCount)
    }

    @Test fun lineEndingsBomAndNoFinalBreak() {
        assertEquals(listOf(listOf("1"), listOf("2"), listOf("3")), read("﻿h\r1\n2\r\n3").rows)
        assertEquals("h", read("﻿h\n1").columns[0].name)
    }

    @Test fun raggedRowsArePaddedAndReported() {
        val r = Table.fromCsv("a,b,c\n1\n1,2,3\n1,2\n")
        assertIs<TableCsvResult.Success>(r)
        assertEquals(listOf(0, 2), r.raggedRows)
        assertEquals(listOf("1", "", ""), r.table.rows[0])
        // Without a header the widest record sets the width; missing names get letters.
        val t = read("1\n1,2,3\n", header = false)
        assertEquals(listOf("A", "B", "C"), t.columns.map { it.name })
    }

    @Test fun failuresSayWhere() {
        assertEquals(TableCsvResult.Failure(2, 1, "a quoted field is not closed"), Table.fromCsv("a\n\"open\n"))
        assertEquals(TableCsvResult.Failure(1, 4, "text after a closing quote"), Table.fromCsv("\"a\"b,c"))
    }

    @Test fun quoteInsideAnUnquotedFieldIsText() {
        assertEquals(listOf(listOf("5\" disk")), read("5\" disk", header = false).rows)
    }

    @Test fun otherSeparators() {
        val t = read("a;b\n\"1;5\";2\n", sep = ';')
        assertEquals(listOf("1;5", "2"), t.rows[0])
        assertEquals("a;b\r\n\"1;5\";2\r\n", t.toCsv(';'))
        assertEquals(listOf(listOf("x", "y")), read("x\ty", header = false, sep = '\t').rows)
    }

    @Test fun writesWithQuotingRules() {
        val t = Table(listOf(TableColumn("a", "name"), TableColumn("b", "note")), listOf(listOf("plain", " padded"), listOf("a,b", "q\"t\nx")))
        assertEquals("name,note\r\nplain,\" padded\"\r\n\"a,b\",\"q\"\"t\nx\"\r\n", t.toCsv())
        assertEquals("plain,\" padded\"\n", Table(t.columns, listOf(t.rows[0])).toCsv(header = false, lineEnding = "\n"))
    }

    /** Fixed-seed round trips through nasty text: separators, quotes, CR, LF, spaces, empty, unicode. */
    @Test fun roundTrips() {
        val rnd = Random(99)
        val alphabet = listOf(",", ";", "\"", "\n", "\r", "\r\n", " ", "\t", "a", "Z", "0", "é", "€", "😀", "")
        repeat(300) {
            val cols = rnd.nextInt(1, 5)
            val columns = List(cols) { TableColumn("c$it", "col${it}" + alphabet[rnd.nextInt(alphabet.size)]) }
            val rows = List(rnd.nextInt(0, 6)) { List(cols) { buildString { repeat(rnd.nextInt(0, 6)) { append(alphabet[rnd.nextInt(alphabet.size)]) } } } }
            // A table whose only record is one empty field cannot be told from no record: skip that one case.
            if (cols == 1 && rows.isNotEmpty() && rows.all { it[0].isEmpty() }) return@repeat
            val t = Table(columns, rows)
            for (sep in listOf(',', ';', '\t')) {
                val back = Table.fromCsv(t.toCsv(sep), sep, columns = columns).getOrThrow()
                assertEquals(t, back, "separator '$sep'")
            }
        }
    }

    @Test fun clipboardTsv() {
        val cells = listOf(listOf("a", "b\tc"), listOf("line\nbreak", ""))
        assertEquals("a\t\"b\tc\"\n\"line\nbreak\"\t", TableCsv.toTsv(cells))
        assertEquals(cells, TableCsv.fromTsv(TableCsv.toTsv(cells)))
        assertEquals(listOf(listOf("1", "2"), listOf("3", "")), TableCsv.fromTsv("1\t2\r\n3\n"))
        assertEquals(listOf(listOf("one"), listOf("two")), TableCsv.fromTsv("one\ntwo"))
        assertEquals(listOf(listOf("x\"y")), TableCsv.fromTsv("x\"y"))
    }

    /** What the table puts on the clipboard comes back as it was: the pasted cells are the copied ones. */
    @Test fun aCopyComesBackAsItWas() {
        val mark = "\uFEFF"
        for (cells in listOf(
            listOf(listOf(mark + "one"), listOf("two")),
            listOf(listOf(mark)),
            listOf(listOf(mark + mark + "a", mark + "b")),
            listOf(listOf("a"), listOf("")),
            listOf(listOf(""), listOf("")),
            listOf(listOf(""), listOf("a"), listOf(""), listOf("")),
            listOf(listOf("a", ""), listOf("", "")),
            listOf(listOf("")),
        )) assertEquals(cells, TableCsv.fromTsv(TableCsv.toTsv(cells)), "$cells")
        val rnd = Random(7)
        val alphabet = listOf(mark, "\"", "\n", "\r", "\r\n", " ", "\t", "a", "é", "😀", "")
        repeat(3000) {
            val cols = rnd.nextInt(1, 4)
            val cells = List(rnd.nextInt(1, 5)) { List(cols) { buildString { repeat(rnd.nextInt(0, 4)) { append(alphabet[rnd.nextInt(alphabet.size)]) } } } }
            assertEquals(cells, TableCsv.fromTsv(TableCsv.toTsv(cells)))
        }
    }

    @Test fun whatIsCopiedLooksAsBeforeWhereItCameBackBefore() {
        assertEquals("a\n\nb", TableCsv.toTsv(listOf(listOf("a"), listOf(""), listOf("b"))))
        assertEquals("a\t\n\t", TableCsv.toTsv(listOf(listOf("a", ""), listOf("", ""))))
        assertEquals("a\t\uFEFFb", TableCsv.toTsv(listOf(listOf("a", "\uFEFFb"))))
        assertEquals("", TableCsv.toTsv(listOf(listOf(""))))
    }

    @Test fun aByteOrderMarkBeforeATextFromElsewhereIsSkipped() {
        assertEquals(listOf(listOf("a", "b")), TableCsv.fromTsv("\uFEFFa\tb"))
        assertEquals(listOf(listOf("a\tb", "c")), TableCsv.fromTsv("\uFEFF\"a\tb\"\tc"))
        assertEquals(listOf(listOf("x", "y")), read("\uFEFFx,y", header = false).rows)
        assertEquals(listOf("name"), read("\uFEFFname\r\nx\r\n").columns.map { it.name })
    }
}
