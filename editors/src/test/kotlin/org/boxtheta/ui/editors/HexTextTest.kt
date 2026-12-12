package org.boxtheta.ui.editors

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class HexTextTest {
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test fun formats() {
        assertEquals("0F", HexText.byte(15))
        assertEquals("0000001F", HexText.offset(31))
        assertEquals("100000000", HexText.offset(0x100000000))
        assertEquals("DE AD BE EF", HexText.format(b(0xDE, 0xAD, 0xBE, 0xEF)))
        assertEquals("A.~.", HexText.chars(b(0x41, 0x1F, 0x7E, 0x7F)))
    }

    @Test fun parsesBytes() {
        assertContentEquals(b(0xDE, 0xAD), HexText.parseBytes("DE AD"))
        assertContentEquals(b(0xDE, 0xAD), HexText.parseBytes("dead"))
        assertContentEquals(b(0xDE, 0xAD), HexText.parseBytes("0xDE,0xAD"))
        assertContentEquals(b(0xDE, 0xAD, 0x01), HexText.parseBytes("de:ad-01"))
        assertNull(HexText.parseBytes("DEA"))
        assertNull(HexText.parseBytes("hello"))
        assertNull(HexText.parseBytes(""))
    }

    @Test fun parsesOffsets() {
        assertEquals(31, HexText.parseOffset("0x1F"))
        assertEquals(31, HexText.parseOffset("1Fh"))
        assertEquals(31, HexText.parseOffset("\$1F"))
        assertEquals(31, HexText.parseOffset("31"))
        assertEquals(0xFF, HexText.parseOffset("ff"))
        assertNull(HexText.parseOffset("zz"))
        assertNull(HexText.parseOffset(""))
    }

    @Test fun parsesQueries() {
        assertContentEquals(b(0xDE, 0xAD), HexText.parseQuery("DE AD"))
        assertContentEquals("BXTA".toByteArray(), HexText.parseQuery("BXTA"))
        assertContentEquals("DEAD".toByteArray(), HexText.parseQuery("\"DEAD\""))
        assertContentEquals("é".toByteArray(), HexText.parseQuery("é"))
    }
}
