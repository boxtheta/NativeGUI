package org.boxtheta.ui.editors

import kotlin.test.Test
import kotlin.test.assertEquals

class HexInspectorTest {
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun read(bytes: ByteArray, order: Endianness = Endianness.Little) = HexInspector.read(bytes, order).associate { it.type to it.value }

    @Test fun readsWhatTheBytesAllow() {
        assertEquals(listOf<String>(), HexInspector.read(ByteArray(0)).map { it.type })
        assertEquals(listOf("u8", "i8"), HexInspector.read(b(1)).map { it.type })
        assertEquals(listOf("u8", "i8", "u16", "i16"), HexInspector.read(b(1, 2, 3)).map { it.type })
        assertEquals(listOf("u8", "i8", "u16", "i16", "u32", "i32", "f32"), HexInspector.read(b(1, 2, 3, 4, 5)).map { it.type })
        assertEquals(10, HexInspector.read(ByteArray(12)).size)
    }

    @Test fun littleAndBigEndian() {
        val le = read(b(0x01, 0x02, 0x03, 0x04))
        assertEquals("513", le["u16"])
        assertEquals("67305985", le["u32"])
        val be = read(b(0x01, 0x02, 0x03, 0x04), Endianness.Big)
        assertEquals("258", be["u16"])
        assertEquals("16909060", be["u32"])
    }

    @Test fun signsUseTheMinusSign() {
        val v = read(b(0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF, 0xFF))
        assertEquals("255", v["u8"])
        assertEquals("−1", v["i8"])
        assertEquals("65535", v["u16"])
        assertEquals("−1", v["i16"])
        assertEquals("4294967295", v["u32"])
        assertEquals("−1", v["i32"])
        assertEquals("18446744073709551615", v["u64"])
        assertEquals("−1", v["i64"])
        assertEquals("NaN", v["f64"])
        assertEquals("NaN", v["f32"])
    }

    @Test fun floatsAndInfinities() {
        assertEquals("1.0", read(b(0x00, 0x00, 0x80, 0x3F))["f32"])
        assertEquals("1.0", read(b(0x3F, 0x80, 0x00, 0x00), Endianness.Big)["f32"])
        assertEquals("∞", read(b(0x00, 0x00, 0x80, 0x7F))["f32"])
        assertEquals("−∞", read(b(0x00, 0x00, 0x80, 0xFF))["f32"])
        assertEquals("−2.5", read(b(0, 0, 0, 0, 0, 0, 0x04, 0xC0))["f64"])
        assertEquals("∞", read(b(0, 0, 0, 0, 0, 0, 0xF0, 0x7F))["f64"])
        assertEquals("NaN", read(b(0, 0, 0, 0, 0, 0, 0xF8, 0x7F))["f64"])
    }
}
