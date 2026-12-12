package org.boxtheta.ui.editors

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HexModelTest {
    private fun bytes(vararg v: Int) = HexBytes.of(*v)

    @Test fun basicOperations() {
        val b = HexBytes.of("hello world".toByteArray())
        assertEquals(11, b.size)
        assertEquals('w'.code.toByte(), b[6])
        assertContentEquals("world".toByteArray(), b.slice(6, 11).toByteArray())
        assertContentEquals("hello, world".toByteArray(), b.insert(5, HexBytes.of(",".toByteArray())).toByteArray())
        assertContentEquals("hellorld".toByteArray(), b.delete(4, 7).toByteArray())
        assertContentEquals("HEllo world".toByteArray(), b.overwrite(0, HexBytes.of("HE".toByteArray())).toByteArray())
        assertEquals(6, b.indexOf("wor".toByteArray()))
        assertEquals(-1, b.indexOf("xyz".toByteArray()))
        assertEquals(9, b.lastIndexOf("l".toByteArray()))
        assertEquals(3, b.lastIndexOf("l".toByteArray(), 8))
        assertTrue(b == HexBytes.of("hello world".toByteArray()))
        assertEquals(b.hashCode(), HexBytes.of("hello world".toByteArray()).hashCode())
        assertTrue(HexBytes.Empty.isEmpty())
        assertFailsWith<IndexOutOfBoundsException> { b[11] }
    }

    @Test fun ofCopiesItsInput() {
        val a = byteArrayOf(1, 2, 3)
        val b = HexBytes.of(a)
        a[0] = 9
        assertEquals(1, b[0].toInt())
    }

    /** Random edits against a plain ByteArray model, fixed seed: the rope stays equal and balanced. */
    @Test fun ropeMatchesAPlainArrayModel() {
        val rnd = Random(20261210)
        var rope = HexBytes.of(ByteArray(64) { it.toByte() })
        var plain = ByteArray(64) { it.toByte() }
        repeat(3000) {
            val op = rnd.nextInt(3)
            when {
                op == 0 || plain.isEmpty() -> {
                    val at = rnd.nextInt(plain.size + 1)
                    val add = rnd.nextBytes(rnd.nextInt(1, 9))
                    rope = rope.insert(at, HexBytes.of(add))
                    plain = plain.copyOfRange(0, at) + add + plain.copyOfRange(at, plain.size)
                }
                op == 1 -> {
                    val from = rnd.nextInt(plain.size)
                    val to = rnd.nextInt(from, minOf(plain.size, from + 8) + 1)
                    rope = rope.delete(from, to)
                    plain = plain.copyOfRange(0, from) + plain.copyOfRange(to, plain.size)
                }
                else -> {
                    val at = rnd.nextInt(plain.size)
                    val add = rnd.nextBytes(rnd.nextInt(1, minOf(8, plain.size - at) + 1))
                    rope = rope.overwrite(at, HexBytes.of(add))
                    add.copyInto(plain, at)
                }
            }
        }
        assertContentEquals(plain, rope.toByteArray())
        assertEquals(plain.size, rope.size)
        for (i in plain.indices step 7) assertEquals(plain[i], rope[i])
        assertTrue(rope.contentEquals(HexBytes.of(plain)))
    }

    /** Every edit's inverse, applied after it, gives back the bytes before it (fixed-seed random sequences). */
    @Test fun inversesUndoEdits() {
        val rnd = Random(7)
        var b = HexBytes.of(rnd.nextBytes(200))
        repeat(2000) {
            val e = randomEdit(rnd, b)
            val before = b
            b = b.apply(e)
            assertEquals(before.size + e.sizeDelta, b.size)
            val inv = e.inverse(before)
            assertTrue(b.apply(inv).contentEquals(before), "inverse of $e")
        }
    }

    private fun randomEdit(rnd: Random, b: HexBytes): HexEdit {
        val one = {
            when (if (b.size == 0) 0 else rnd.nextInt(3)) {
                0 -> HexEdit.Insert(rnd.nextInt(b.size + 1), HexBytes.of(rnd.nextBytes(rnd.nextInt(1, 5))))
                1 -> rnd.nextInt(b.size).let { at -> HexEdit.Delete(at, rnd.nextInt(1, minOf(5, b.size - at) + 1)) }
                else -> rnd.nextInt(b.size).let { at -> HexEdit.Overwrite(at, HexBytes.of(rnd.nextBytes(rnd.nextInt(1, minOf(5, b.size - at) + 1)))) }
            }
        }
        if (rnd.nextInt(5) != 0) return one()
        // A batch: each part is drawn against the bytes the previous parts made.
        val parts = ArrayList<HexEdit>()
        var t = b
        repeat(rnd.nextInt(2, 4)) {
            val e = when (if (t.size == 0) 0 else rnd.nextInt(3)) {
                0 -> HexEdit.Insert(rnd.nextInt(t.size + 1), HexBytes.of(rnd.nextBytes(2)))
                1 -> HexEdit.Delete(rnd.nextInt(t.size), 1)
                else -> HexEdit.Overwrite(rnd.nextInt(t.size), HexBytes.of(rnd.nextBytes(1)))
            }
            parts += e
            t = t.apply(e)
        }
        return HexEdit.Batch(parts)
    }

    @Test fun applyRejectsEditsOutsideTheBytes() {
        val b = bytes(1, 2, 3)
        assertFailsWith<IllegalArgumentException> { b.apply(HexEdit.Overwrite(2, bytes(1, 2))) }
        assertFailsWith<IllegalArgumentException> { b.apply(HexEdit.Insert(4, bytes(1))) }
        assertFailsWith<IllegalArgumentException> { b.apply(HexEdit.Delete(2, 2)) }
    }

    @Test fun historyCoalescesTypingAndUndoesAndRedoes() {
        val h = HexHistory()
        var b = HexBytes.zeros(8)
        fun rec(e: HexEdit) { h.record(b, e); b = b.apply(e) }
        rec(HexEdit.Overwrite(0, bytes(0xAA)))
        rec(HexEdit.Overwrite(1, bytes(0xBB)))
        rec(HexEdit.Overwrite(2, bytes(0xCC)))
        assertEquals(1, h.undoCount, "a typed run is one step")
        h.seal()
        rec(HexEdit.Overwrite(3, bytes(0xDD)))
        assertEquals(2, h.undoCount)
        fun step(e: HexEdit?) { requireNotNull(e); h.record(b, e); b = b.apply(e) }
        step(h.undo())
        assertEquals(0, b[3].toInt())
        step(h.undo())
        assertTrue(b.contentEquals(HexBytes.zeros(8)))
        assertFalse(h.canUndo)
        assertEquals(2, h.redoCount)
        step(h.redo())
        assertContentEquals(byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0, 0, 0, 0, 0), b.toByteArray())
        // A new edit drops the redo steps.
        rec(HexEdit.Insert(0, bytes(1)))
        assertFalse(h.canRedo)
    }

    @Test fun backspaceRunsCoalesce() {
        val h = HexHistory()
        var b = HexBytes.of(ByteArray(10) { it.toByte() })
        fun rec(e: HexEdit) { h.record(b, e); b = b.apply(e) }
        rec(HexEdit.Delete(9, 1))
        rec(HexEdit.Delete(8, 1))
        rec(HexEdit.Delete(7, 1))
        assertEquals(1, h.undoCount)
        val u = h.undo()!!
        h.record(b, u); b = b.apply(u)
        assertContentEquals(ByteArray(10) { it.toByte() }, b.toByteArray())
    }

    @Test fun historyKeepsAtMostItsLimit() {
        val h = HexHistory(limit = 3)
        var b = HexBytes.zeros(4)
        repeat(5) { i -> h.seal(); val e = HexEdit.Overwrite(0, bytes(i)); h.record(b, e); b = b.apply(e) }
        assertEquals(3, h.undoCount)
    }

    @Test fun changesFollowProvenance() {
        val saved = HexBytes.of(ByteArray(32) { it.toByte() })
        val ch = HexChanges(saved)
        assertEquals(0, ch.count(saved))
        // Writing the same value still counts as a change (the byte was written).
        val same = saved.overwrite(4, bytes(4))
        assertEquals(1, ch.count(same))
        assertEquals(listOf(4..4), ch.ranges(same))
        // Inserting moves bytes but they are not changed; only the inserted ones are.
        val ins = saved.insert(10, bytes(1, 2, 3))
        assertEquals(3, ch.count(ins))
        assertEquals(listOf(10..12), ch.ranges(ins))
        // Undoing an overwrite (its inverse writes back slices of the saved bytes) clears the mark.
        val e = HexEdit.Overwrite(4, bytes(9, 9))
        val after = saved.apply(e)
        assertEquals(2, ch.count(after))
        val back = after.apply(e.inverse(saved))
        assertEquals(0, ch.count(back))
        assertFalse(ch.differs(back))
        assertTrue(ch.differs(after))
    }

    @Test fun stateMarksSavedAndLoads() {
        val s = HexEditorState(HexBytes.of(ByteArray(16)))
        assertFalse(s.hasChanges)
        s.apply(HexEdit.Overwrite(0, bytes(1)))
        assertTrue(s.hasChanges)
        assertEquals(1, s.changedCount)
        s.markSaved()
        assertFalse(s.hasChanges)
        assertEquals(0, s.changedCount)
        assertTrue(s.canUndo)
        s.undo()
        assertTrue(s.hasChanges)
        s.load(HexBytes.of(byteArrayOf(5)))
        assertEquals(1, s.bytes.size)
        assertFalse(s.canUndo)
        assertEquals(HexBytes.of(byteArrayOf(5)), s.initial)
    }

    @Test fun stateFilterRefusesOrReplaces() {
        val s = HexEditorState(HexBytes.zeros(4), filter = { b, e -> if (b.size + e.sizeDelta > 4) null else e })
        assertFalse(s.apply(HexEdit.Insert(0, bytes(1))))
        assertTrue(s.apply(HexEdit.Overwrite(0, bytes(1))))
        assertEquals(4, s.bytes.size)
    }

    @Test fun regionsMayNotOverlap() {
        HexRegion.validate(listOf(HexRegion(0..3, "a"), HexRegion(4..7, "b")))
        assertFailsWith<IllegalArgumentException> { HexRegion.validate(listOf(HexRegion(0..4, "a"), HexRegion(4..7, "b"))) }
        assertFailsWith<IllegalArgumentException> { HexRegion(3..2, "empty") }
        val sorted = listOf(HexRegion(0..3, "a"), HexRegion(8..9, "b"))
        assertEquals("b", HexRegion.at(sorted, 9)?.label)
        assertNull(HexRegion.at(sorted, 5))
    }
}
