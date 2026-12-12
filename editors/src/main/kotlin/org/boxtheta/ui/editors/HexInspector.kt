package org.boxtheta.ui.editors

import androidx.compose.runtime.Immutable

/** Byte order for reading numbers out of bytes. */
public enum class Endianness { Little, Big }

/** One value of the number inspector: its [type] ("u16", "f32", …) and its [value] as text. */
public data class HexNumber(val type: String, val value: String)

/** The number types the inspector reads; [label] is [HexNumber.type]. */
public enum class HexNumberType(public val label: String, public val bytes: Int) {
    U8("u8", 1), I8("i8", 1), U16("u16", 2), I16("i16", 2), U32("u32", 4), I32("i32", 4), F32("f32", 4),
    U64("u64", 8), I64("i64", 8), F64("f64", 8),
}

/**
 * Which numbers the HexEditor's status bar shows for the selection or the cursor (`HexEditor(inspector = …)`):
 * [All] (the default: u8 to f64), [None] (no numbers and no byte order), or a chosen set, e.g.
 * `HexInspectorFields.of(HexNumberType.U32, HexNumberType.I32)` for a 32-bit value. They are shown in the
 * inspector's own order whatever the order given.
 */
@Immutable
public class HexInspectorFields private constructor(public val types: Set<HexNumberType>) {
    /** True when [type] (a [HexNumber.type] such as "u16") is shown. */
    public fun shows(type: String): Boolean = types.any { it.label == type }

    override fun equals(other: Any?): Boolean = other is HexInspectorFields && other.types == types
    override fun hashCode(): Int = types.hashCode()
    override fun toString(): String = "HexInspectorFields(${types.joinToString { it.label }})"

    public companion object {
        /** Every type: u8, i8, u16, i16, u32, i32, f32, u64, i64, f64 (the default). */
        public val All: HexInspectorFields = HexInspectorFields(HexNumberType.entries.toSet())
        /** No numbers (and no byte order). */
        public val None: HexInspectorFields = HexInspectorFields(emptySet())
        /** The unsigned integers: u8, u16, u32, u64. */
        public val Unsigned: HexInspectorFields = of(HexNumberType.U8, HexNumberType.U16, HexNumberType.U32, HexNumberType.U64)
        /** Exactly [types]. */
        public fun of(vararg types: HexNumberType): HexInspectorFields = HexInspectorFields(types.toSet())
        /** Exactly [types]. */
        public fun of(types: Collection<HexNumberType>): HexInspectorFields = HexInspectorFields(types.toSet())
    }
}

/**
 * The number inspector: [bytes] (the selection, or the bytes from the cursor) read as u8/i8, u16/i16, u32/i32,
 * u64/i64, f32 and f64 in [order], for as many of those as there are bytes (a 2-byte selection gives the 8- and
 * 16-bit values only). Reads from the first byte; bytes beyond the eighth are ignored. Floats print as Kotlin's
 * shortest round-trip text, with "NaN", "∞" and "−∞" for the special values and "−0.0" for minus zero.
 */
public object HexInspector {
    /** The values for [bytes] (at most the first 8 are read). */
    public fun read(bytes: ByteArray, order: Endianness = Endianness.Little): List<HexNumber> {
        val n = bytes.size
        val out = ArrayList<HexNumber>(10)
        if (n >= 1) {
            out += HexNumber("u8", (bytes[0].toInt() and 0xFF).toString())
            out += HexNumber("i8", bytes[0].toString().minusSign())
        }
        if (n >= 2) {
            val v = unsigned(bytes, 2, order)
            out += HexNumber("u16", v.toString())
            out += HexNumber("i16", v.toShort().toString().minusSign())
        }
        if (n >= 4) {
            val v = unsigned(bytes, 4, order)
            out += HexNumber("u32", v.toString())
            out += HexNumber("i32", v.toInt().toString().minusSign())
            out += HexNumber("f32", float(Float.fromBits(v.toInt()).toDouble(), Float.fromBits(v.toInt()).toString()))
        }
        if (n >= 8) {
            val v = unsigned(bytes, 8, order)
            out += HexNumber("u64", v.toULong().toString())
            out += HexNumber("i64", v.toString().minusSign())
            val d = Double.fromBits(v)
            out += HexNumber("f64", float(d, d.toString()))
        }
        return out
    }

    /** The first [count] bytes as an unsigned number (in a Long; a u64 is its bit pattern). */
    internal fun unsigned(bytes: ByteArray, count: Int, order: Endianness): Long {
        var v = 0L
        for (i in 0 until count) {
            val b = bytes[if (order == Endianness.Big) i else count - 1 - i].toLong() and 0xFF
            v = (v shl 8) or b
        }
        return v
    }

    private fun float(d: Double, text: String): String = when {
        d.isNaN() -> "NaN"
        d == Double.POSITIVE_INFINITY -> "∞"
        d == Double.NEGATIVE_INFINITY -> "${MINUS}∞"
        else -> text.minusSign()
    }

    /** The minus sign used in the inspector's text (U+2212, as the system's glyph set has it). */
    internal const val MINUS: String = "−"

    private fun String.minusSign(): String = if (startsWith("-")) MINUS + substring(1) else this
}
