package org.boxtheta.ui.editors

import java.math.BigDecimal
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TableModelTest {
    private val num = TableColumnType.Number()

    @Test fun numbersAreExactDecimalsNeverDoubles() {
        assertNull(num.check("18446744073709551615"))
        assertNull(num.check("-0.000000000000000000001"))
        assertNull(num.check("1e3"))
        assertNull(num.check("+.5"))
        assertEquals("not a number", num.check("abc"))
        assertEquals("not a number", num.check("1,000"))
        assertEquals("not a number", num.check(" 1"))
        assertEquals("not a number", num.check("."))
        assertEquals("not a number", num.check("1e"))
        assertEquals("not a number", num.check("NaN"))
        assertEquals("not a number", num.check("Infinity"))
        // 2^53 + 1 is not representable as a Double; the bound compares exactly.
        val u = TableColumnType.Number("0", "9007199254740992")
        assertNull(u.check("9007199254740992"))
        assertEquals("above the maximum 9007199254740992", u.check("9007199254740993"))
        val u64 = TableColumnType.Number(BigDecimal.ZERO, BigDecimal("18446744073709551615"), 0)
        assertNull(u64.check("18446744073709551615"))
        assertEquals("above the maximum 18446744073709551615", u64.check("18446744073709551616"))
        assertEquals("below the minimum 0", u64.check("-1"))
        assertEquals("not a whole number", u64.check("1.5"))
        assertEquals("more than 2 decimals", TableColumnType.Number(decimals = 2).check("1.505"))
        assertNull(TableColumnType.Number(decimals = 2).check("1.50"))
    }

    @Test fun columnChecks() {
        assertNull(TableColumn("a", "A").check(""))
        assertEquals("required", TableColumn("a", "A", required = true).check(""))
        assertNull(TableColumn("a", "A", TableColumnType.Number()).check(""))
        val choice = TableColumnType.Choice(listOf("auto", "off"))
        assertNull(choice.check("auto"))
        assertEquals("not one of the options", choice.check("Auto"))
        assertNull(TableColumnType.Boolean.check("TRUE"))
        assertEquals("not true or false", TableColumnType.Boolean.check("yes"))
        val hex = TableColumnType.Custom("hex", { if (it.matches(Regex("0x[0-9A-Fa-f]+"))) null else "not a hex integer" })
        assertNull(hex.check("0xFF"))
        assertEquals("not a hex integer", hex.check("FF"))
        assertEquals("hex", hex.typeName)
    }

    @Test fun validationKeepsAndReportsInvalidText() {
        val t = TableFixtures.channels
        assertFalse(t.isValid)
        assertEquals(TableProblem(3, 1, "not a number"), t.firstProblem)
        assertEquals("B4: not a number", t.firstProblem!!.describe())
        assertEquals("B3: not a number", t.firstProblem!!.describe(firstRowNumber = 0))
        assertEquals(listOf(TableProblem(3, 1, "not a number")), t.validate())
        assertEquals("abc", t.cell(3, 1))
        val fixed = t.apply(TableEdit.SetCells(3, 1, listOf(listOf("3.300"))))
        assertTrue(fixed.isValid)
    }

    @Test fun cellNames() {
        assertEquals("A", Table.columnName(0))
        assertEquals("Z", Table.columnName(25))
        assertEquals("AA", Table.columnName(26))
        assertEquals("AZ", Table.columnName(51))
        assertEquals("BA", Table.columnName(52))
        assertEquals("ZZ", Table.columnName(701))
        assertEquals("AAA", Table.columnName(702))
        assertEquals("B4", Table.cellName(3, 1))
        assertEquals("A0", Table.cellName(0, 0, firstRowNumber = 0))
    }

    @Test fun tablesCheckTheirShape() {
        assertFailsWith<IllegalArgumentException> { Table(listOf(TableColumn("a", "A")), listOf(listOf("1", "2"))) }
        assertFailsWith<IllegalArgumentException> { Table(listOf(TableColumn("a", "A"), TableColumn("a", "B"))) }
    }

    @Test fun editsApply() {
        val t = TableFixtures.channels
        assertEquals("io.vddq", t.apply(TableEdit.MoveRows(2, 1, 0)).cell(0, 0))
        assertEquals(listOf("core1.vdd", "io.vddq", "core0.vdd", "aux.v3v3"), t.apply(TableEdit.MoveRows(0, 1, 2)).rows.map { it[0] })
        assertEquals(listOf("io.vddq", "aux.v3v3", "core0.vdd", "core1.vdd"), t.apply(TableEdit.MoveRows(2, 2, 0)).rows.map { it[0] })
        assertEquals(5, t.apply(TableEdit.InsertRows(4, listOf(t.blankRow()))).rowCount)
        assertEquals(2, t.apply(TableEdit.RemoveRows(1, 2)).rowCount)
        val wider = t.apply(TableEdit.InsertColumns(1, listOf(TableColumn("x", "X"))))
        assertEquals(listOf("name", "x", "v", "mode", "on"), wider.columns.map { it.id })
        assertEquals("", wider.cell(0, 1))
        val narrower = t.apply(TableEdit.RemoveColumns(0, 2))
        assertEquals(listOf("auto", "true"), narrower.rows[0])
        val retyped = t.apply(TableEdit.SetColumn(0, t.columns[0].copy(type = TableColumnType.Number())))
        assertEquals("core0.vdd", retyped.cell(0, 0), "changing the type keeps the text")
        assertEquals(TableProblem(0, 0, "not a number"), retyped.firstProblem)
        assertFailsWith<IllegalArgumentException> { t.apply(TableEdit.SetCells(4, 0, listOf(listOf("x")))) }
        assertFailsWith<IllegalArgumentException> { t.apply(TableEdit.MoveRows(3, 1, 4)) }
    }

    /** Fixed-seed random edit sequences: every inverse takes the table back, and undo/redo replays exactly. */
    @Test fun inversesUndoRandomEdits() {
        val rnd = Random(4181)
        var t = TableFixtures.channels
        val tables = ArrayList<Table>()
        val h = TableHistory()
        repeat(1500) {
            val e = randomEdit(rnd, t)
            val before = t
            val after = t.apply(e)
            assertEquals(before, after.apply(e.inverse(before)), "inverse of $e")
            h.record(t, e)
            tables += before
            t = after
        }
        // Undo all the way back, then redo all the way forward.
        val end = t
        for (i in tables.indices.reversed().take(200)) {
            val u = h.undo()!!
            h.record(t, u)
            t = t.apply(u)
            assertEquals(tables[i], t)
        }
        repeat(200) { val r = h.redo()!!; h.record(t, r); t = t.apply(r) }
        assertEquals(end, t)
    }

    private fun randomEdit(rnd: Random, t: Table): TableEdit {
        val rows = t.rowCount
        val cols = t.columnCount
        return when (rnd.nextInt(if (cols == 0) 2 else 8)) {
            0 -> TableEdit.InsertColumns(rnd.nextInt(cols + 1), listOf(TableColumn(t.newColumnId(), "N")), if (rnd.nextBoolean()) List(rows) { listOf("v${rnd.nextInt(9)}") } else null)
            1 -> if (cols > 1) rnd.nextInt(cols).let { TableEdit.RemoveColumns(it, 1) } else TableEdit.InsertRows(rows, listOf(t.blankRow()))
            2 -> TableEdit.InsertRows(rnd.nextInt(rows + 1), List(rnd.nextInt(1, 3)) { List(cols) { "r${rnd.nextInt(99)}" } })
            3 -> if (rows > 0) rnd.nextInt(rows).let { at -> TableEdit.RemoveRows(at, rnd.nextInt(1, minOf(3, rows - at) + 1)) } else TableEdit.InsertRows(0, listOf(t.blankRow()))
            4 -> if (rows > 1) {
                val from = rnd.nextInt(rows)
                val n = rnd.nextInt(1, rows - from + 1)
                TableEdit.MoveRows(from, n, rnd.nextInt(rows - n + 1))
            } else TableEdit.InsertRows(0, listOf(t.blankRow()))
            5 -> rnd.nextInt(cols).let { c ->
                val type = listOf(TableColumnType.Text, TableColumnType.Number(), TableColumnType.Boolean, TableColumnType.Choice(listOf("x")))[rnd.nextInt(4)]
                TableEdit.SetColumn(c, t.columns[c].copy(name = "n${rnd.nextInt(9)}", type = type))
            }
            6 -> TableEdit.Batch(listOf(TableEdit.InsertRows(0, listOf(t.blankRow())), TableEdit.SetCells(0, 0, listOf(listOf("b${rnd.nextInt(9)}")))))
            else -> if (rows > 0) {
                val r = rnd.nextInt(rows)
                val c = rnd.nextInt(cols)
                TableEdit.SetCells(r, c, List(rnd.nextInt(1, minOf(3, rows - r) + 1)) { List(rnd.nextInt(1, minOf(3, cols - c) + 1)) { "s${rnd.nextInt(99)}" } })
            } else TableEdit.InsertRows(0, listOf(t.blankRow()))
        }
    }

    @Test fun structuralFlag() {
        assertFalse(TableEdit.SetCells(0, 0, listOf(listOf("x"))).isStructural)
        assertTrue(TableEdit.InsertRows(0, emptyList()).isStructural)
        assertTrue(TableEdit.Batch(listOf(TableEdit.SetCells(0, 0, listOf(listOf("x"))), TableEdit.RemoveRows(0, 1))).isStructural)
    }

    @Test fun stateReportsChangesAndValidity() {
        val s = TableEditorState(TableFixtures.channels)
        assertFalse(s.hasChanges)
        assertFalse(s.isValid)
        assertEquals(TableProblem(3, 1, "not a number"), s.firstProblem)
        s.apply(TableEdit.SetCells(3, 1, listOf(listOf("3.3"))))
        assertTrue(s.hasChanges)
        assertTrue(s.isValid)
        s.undo()
        assertFalse(s.hasChanges)
        s.redo()
        s.markSaved()
        assertFalse(s.hasChanges)
        assertEquals(TableFixtures.channels, s.initial)
        s.focusCell(2, 3)
        assertEquals(2, s.view.row)
        assertEquals(3, s.view.column)
    }

    @Test fun stateFilterCanVetoStructuralEdits() {
        val s = TableEditorState(TableFixtures.channels, filter = { _, e -> if (e.isStructural) null else e })
        assertFalse(s.apply(TableEdit.RemoveRows(0, 1)))
        assertTrue(s.apply(TableEdit.SetCells(0, 0, listOf(listOf("x")))))
        assertEquals(4, s.table.rowCount)
    }
}
