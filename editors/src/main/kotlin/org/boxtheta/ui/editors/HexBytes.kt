package org.boxtheta.ui.editors

import androidx.compose.runtime.Immutable
import java.util.IdentityHashMap
import kotlin.math.max
import kotlin.math.min

/**
 * The bytes a [HexEditor] shows and edits: an immutable sequence, cheap to change. It is a persistent rope of
 * slices of byte arrays (a piece table kept as a balanced tree): [insert], [delete], [overwrite] and [slice]
 * share every untouched piece with the value they start from and cost O(log n) in the number of pieces, so an
 * edit at 4 MB never copies the array. [get] is O(log n); [copyInto] and [toByteArray] copy whole pieces.
 *
 * [of] copies the array it is given (the value never changes afterwards); [toByteArray] returns a new array.
 * Two values are equal when their bytes are equal ([equals] compares content, piece by piece; [hashCode] is
 * computed once). Each byte remembers which array it came from: [HexChanges] uses that to tell the bytes an edit
 * wrote from the bytes that were already there, so an undo that restores a slice restores "unchanged" too.
 */
@Immutable
public class HexBytes private constructor(internal val root: Node?) {
    /** Number of bytes. */
    public val size: Int get() = root?.size ?: 0

    /** True when there are no bytes. */
    public fun isEmpty(): Boolean = size == 0

    /** The byte at [index]. */
    public operator fun get(index: Int): Byte {
        if (index < 0 || index >= size) throw IndexOutOfBoundsException("index $index, size $size")
        var n = root!!
        var i = index
        while (true) {
            when (n) {
                is Leaf -> return n.buf[n.start + i]
                is Branch -> if (i < n.left.size) n = n.left else { i -= n.left.size; n = n.right }
            }
        }
    }

    /** The bytes from [from] (inclusive) to [to] (exclusive). Shares the pieces. */
    public fun slice(from: Int, to: Int): HexBytes {
        checkRange(from, to)
        if (from == 0 && to == size) return this
        if (from == to) return Empty
        return HexBytes(sliceNode(root!!, from, to))
    }

    /** These bytes with [bytes] inserted at [at] (0..size). */
    public fun insert(at: Int, bytes: HexBytes): HexBytes {
        if (at < 0 || at > size) throw IndexOutOfBoundsException("insert at $at, size $size")
        if (bytes.isEmpty()) return this
        val (l, r) = split(root, at)
        return HexBytes(concat(concat(l, bytes.root), r))
    }

    /** These bytes without the range [from] until [to]. */
    public fun delete(from: Int, to: Int): HexBytes {
        checkRange(from, to)
        if (from == to) return this
        val (l, rest) = split(root, from)
        val (_, r) = split(rest, to - from)
        return HexBytes(concat(l, r))
    }

    /** These bytes with [bytes] written over the ones from [at] (they must fit: `at + bytes.size <= size`). */
    public fun overwrite(at: Int, bytes: HexBytes): HexBytes {
        checkRange(at, at + bytes.size)
        if (bytes.isEmpty()) return this
        val (l, rest) = split(root, at)
        val (_, r) = split(rest, bytes.size)
        return HexBytes(concat(concat(l, bytes.root), r))
    }

    /** Copies the bytes [from] until [to] into [destination] at [destinationOffset]. */
    public fun copyInto(destination: ByteArray, destinationOffset: Int = 0, from: Int = 0, to: Int = size) {
        checkRange(from, to)
        forEachPiece(from, to) { at, buf, start, len -> System.arraycopy(buf, start, destination, destinationOffset + at - from, len) }
    }

    /** A new array with these bytes. */
    public fun toByteArray(): ByteArray = ByteArray(size).also { copyInto(it) }

    /** The first index at or after [from] where [pattern] starts, or -1 (an empty pattern is never found). */
    public fun indexOf(pattern: ByteArray, from: Int = 0): Int = indexOf(pattern, from, toByteArray())

    internal fun indexOf(pattern: ByteArray, from: Int, flat: ByteArray): Int {
        if (pattern.isEmpty()) return -1
        val last = flat.size - pattern.size
        var i = max(0, from)
        val first = pattern[0]
        while (i <= last) {
            if (flat[i] == first) {
                var k = 1
                while (k < pattern.size && flat[i + k] == pattern[k]) k++
                if (k == pattern.size) return i
            }
            i++
        }
        return -1
    }

    /** The last index at or before [from] where [pattern] starts, or -1. */
    public fun lastIndexOf(pattern: ByteArray, from: Int = size - 1): Int = lastIndexOf(pattern, from, toByteArray())

    internal fun lastIndexOf(pattern: ByteArray, from: Int, flat: ByteArray): Int {
        if (pattern.isEmpty()) return -1
        var i = min(from, flat.size - pattern.size)
        while (i >= 0) {
            var k = 0
            while (k < pattern.size && flat[i + k] == pattern[k]) k++
            if (k == pattern.size) return i
            i--
        }
        return -1
    }

    /** True when [other] holds the same bytes. */
    public fun contentEquals(other: HexBytes): Boolean {
        if (this === other || root === other.root) return true
        if (size != other.size) return false
        // Piece against piece, without copying: each piece of this value against the pieces of the other it overlaps.
        var equal = true
        forEachPiece(0, size) { at, buf, start, len ->
            if (equal) other.forEachPiece(at, at + len) { at2, buf2, start2, len2 ->
                if (equal) {
                    val s = start + (at2 - at)
                    if (!(buf === buf2 && s == start2) && !java.util.Arrays.equals(buf, s, s + len2, buf2, start2, start2 + len2)) equal = false
                }
            }
        }
        return equal
    }

    override fun equals(other: Any?): Boolean = other is HexBytes && contentEquals(other)

    private var hash = 0
    private var hashed = false

    override fun hashCode(): Int {
        if (!hashed) {
            hash = toByteArray().contentHashCode()
            hashed = true
        }
        return hash
    }

    /** Up to 64 bytes as hex, then the size: for messages and test output. */
    override fun toString(): String {
        val n = min(size, 64)
        val shown = (0 until n).joinToString(" ") { "%02X".format(this[it].toInt() and 0xFF) }
        return if (n < size) "HexBytes($shown … $size bytes)" else "HexBytes($shown)"
    }

    /** Number of pieces (leaves) in the rope: for tests and the performance report. */
    internal val pieceCount: Int get() = root?.let { countLeaves(it) } ?: 0

    /** Calls [action] for each piece overlapping [from] until [to]: document offset, array, start in it, length. */
    internal inline fun forEachPiece(from: Int, to: Int, crossinline action: (at: Int, buf: ByteArray, start: Int, len: Int) -> Unit) {
        val r = root ?: return
        if (from >= to) return
        walk(r, 0, from, to) { at, leaf, s, e -> action(at + s, leaf.buf, leaf.start + s, e - s) }
    }

    private fun checkRange(from: Int, to: Int) {
        if (from < 0 || to > size || from > to) throw IndexOutOfBoundsException("range $from..$to, size $size")
    }

    public companion object {
        /** No bytes. */
        public val Empty: HexBytes = HexBytes(null)

        /** A copy of [bytes] (or of [from] until [to] of it). */
        public fun of(bytes: ByteArray, from: Int = 0, to: Int = bytes.size): HexBytes =
            if (from == to) Empty else HexBytes(Leaf(bytes.copyOfRange(from, to), 0, to - from))

        /** Bytes from int values (each taken modulo 256), for tests and small constants: `HexBytes.of(0xDE, 0xAD)`. */
        public fun of(vararg values: Int): HexBytes = of(ByteArray(values.size) { values[it].toByte() })

        /** [count] zero bytes. */
        public fun zeros(count: Int): HexBytes = of(ByteArray(count))
    }
}

// ---------------------------------------------------------------------------------------------------- the rope

internal sealed class Node(@JvmField val size: Int, @JvmField val height: Int)

internal class Leaf(@JvmField val buf: ByteArray, @JvmField val start: Int, len: Int) : Node(len, 0)

internal class Branch(@JvmField val left: Node, @JvmField val right: Node) : Node(left.size + right.size, max(left.height, right.height) + 1)

private fun countLeaves(n: Node): Int = when (n) {
    is Leaf -> 1
    is Branch -> countLeaves(n.left) + countLeaves(n.right)
}

/** Visits the leaves overlapping [from] until [to] of [n], which starts at document offset [base]. */
internal inline fun walk(n: Node, base: Int, from: Int, to: Int, action: (leafBase: Int, leaf: Leaf, start: Int, end: Int) -> Unit) {
    // An explicit stack: the leaves in order, without recursion through an inline lambda.
    val stack = ArrayList<Node>(64)
    val bases = ArrayList<Int>(64)
    stack.add(n)
    bases.add(base)
    while (stack.isNotEmpty()) {
        val node = stack.removeAt(stack.size - 1)
        val b = bases.removeAt(bases.size - 1)
        if (b >= to || b + node.size <= from) continue
        when (node) {
            is Leaf -> action(b, node, max(from - b, 0), min(to - b, node.size))
            is Branch -> {
                stack.add(node.right); bases.add(b + node.left.size)
                stack.add(node.left); bases.add(b)
            }
        }
    }
}

private fun sliceNode(n: Node, from: Int, to: Int): Node? {
    val (_, rest) = split(n, from)
    return split(rest, to - from).first
}

/** [n] split at [at]: the first [at] bytes and the rest (either may be null). */
internal fun split(n: Node?, at: Int): Pair<Node?, Node?> {
    if (n == null) return null to null
    if (at <= 0) return null to n
    if (at >= n.size) return n to null
    return when (n) {
        is Leaf -> Leaf(n.buf, n.start, at) to Leaf(n.buf, n.start + at, n.size - at)
        is Branch -> if (at < n.left.size) {
            val (a, b) = split(n.left, at)
            a to concat(b, n.right)
        } else {
            val (a, b) = split(n.right, at - n.left.size)
            concat(n.left, a) to b
        }
    }
}

internal fun concat(l: Node?, r: Node?): Node? = when {
    l == null -> r
    r == null -> l
    else -> join(l, r)
}

/** The AVL join: [l] then [r], rebalanced along the spine of the taller one, so heights stay O(log n). */
private fun join(l: Node, r: Node): Node {
    if (l.height > r.height + 1) {
        l as Branch
        return balance(l.left, join(l.right, r))
    }
    if (r.height > l.height + 1) {
        r as Branch
        return balance(join(l, r.left), r.right)
    }
    return Branch(l, r)
}

private fun balance(a: Node, b: Node): Node {
    if (a.height > b.height + 1) {
        a as Branch
        return if (a.left.height >= a.right.height) Branch(a.left, Branch(a.right, b))
        else {
            val ar = a.right as Branch
            Branch(Branch(a.left, ar.left), Branch(ar.right, b))
        }
    }
    if (b.height > a.height + 1) {
        b as Branch
        return if (b.right.height >= b.left.height) Branch(Branch(a, b.left), b.right)
        else {
            val bl = b.left as Branch
            Branch(Branch(a, bl.left), Branch(bl.right, b.right))
        }
    }
    return Branch(a, b)
}

// ---------------------------------------------------------------------------------------------- changed bytes

/**
 * Which bytes of a value differ from a saved one: a byte is unchanged when it is the very byte the saved value
 * had (the same position of the same source array), so bytes an edit wrote are changed even when they equal what
 * they replaced, bytes moved by an insert are not, and an undo back to the saved value clears the marks. Built
 * once per saved value; [ranges] and [count] are asked per current value.
 */
public class HexChanges(public val saved: HexBytes) {
    /** Per source array, the sorted, merged ranges of it the saved value holds (start, end pairs). */
    private val held = IdentityHashMap<ByteArray, IntArray>()

    init {
        val raw = IdentityHashMap<ByteArray, MutableList<Long>>()
        saved.forEachPiece(0, saved.size) { _, buf, start, len ->
            raw.getOrPut(buf) { ArrayList() }.add((start.toLong() shl 32) or (start + len).toLong())
        }
        for ((buf, list) in raw) {
            list.sort()
            val merged = ArrayList<Int>()
            for (v in list) {
                val s = (v ushr 32).toInt()
                val e = (v and 0xFFFFFFFFL).toInt()
                if (merged.isNotEmpty() && s <= merged[merged.size - 1]) merged[merged.size - 1] = max(merged[merged.size - 1], e)
                else { merged += s; merged += e }
            }
            held[buf] = merged.toIntArray()
        }
    }

    /** The changed ranges of [current] between [from] and [to], in order, as (start, end exclusive) pairs. */
    public fun ranges(current: HexBytes, from: Int = 0, to: Int = current.size): List<IntRange> {
        val out = ArrayList<IntRange>()
        visit(current, from, to) { s, e ->
            val last = out.lastOrNull()
            if (last != null && last.last + 1 == s) out[out.size - 1] = last.first until e else out += s until e
        }
        return out
    }

    /** Number of changed bytes in [current]. */
    public fun count(current: HexBytes): Int {
        var n = 0
        visit(current, 0, current.size) { s, e -> n += e - s }
        return n
    }

    /** True when [current] holds anything but exactly the saved bytes. */
    public fun differs(current: HexBytes): Boolean = !current.contentEquals(saved)

    private inline fun visit(current: HexBytes, from: Int, to: Int, crossinline changed: (Int, Int) -> Unit) {
        if (current.root === saved.root) return
        current.forEachPiece(from, to) { at, buf, start, len ->
            val iv = held[buf]
            if (iv == null) {
                changed(at, at + len)
            } else {
                // Walk the gaps of the held ranges within [start, start + len).
                val end = start + len
                var cursor = start
                var k = lowerBound(iv, start)
                while (cursor < end) {
                    if (k >= iv.size) { changed(at + cursor - start, at + len); break }
                    val hs = iv[k]
                    val he = iv[k + 1]
                    if (he <= cursor) { k += 2; continue }
                    if (hs > cursor) {
                        val gapEnd = min(hs, end)
                        changed(at + cursor - start, at + gapEnd - start)
                        cursor = gapEnd
                    } else {
                        cursor = min(he, end)
                        k += 2
                    }
                }
            }
        }
    }

    /** The index (even) of the first held range whose end is after [x]. */
    private fun lowerBound(iv: IntArray, x: Int): Int {
        var lo = 0
        var hi = iv.size / 2
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (iv[mid * 2 + 1] <= x) lo = mid + 1 else hi = mid
        }
        return lo * 2
    }
}
