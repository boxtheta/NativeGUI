package org.boxtheta.ui.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

class JsonTest {
    private fun fails(text: String): JsonSyntaxException = assertFailsWith<JsonSyntaxException> { JsonValue.parse(text) }

    @Test fun readsEveryKindOfValue() {
        val v = JsonValue.parse("""{"a": [1, -2.5, 3e2, 0], "b": true, "c": false, "d": null, "e": "x\"\\\/\b\f\n\r\t\u00e9\ud83d\ude00"}""")
        assertIs<JsonObject>(v)
        assertEquals(listOf(JsonNumber("1"), JsonNumber("-2.5"), JsonNumber("300"), JsonNumber("0")), (v["a"] as JsonArray).items)
        assertEquals(JsonBoolean(true), v["b"])
        assertEquals(JsonBoolean(false), v["c"])
        assertEquals(JsonNull, v["d"])
        assertEquals("x\"\\/\b\u000C\n\r\té\uD83D\uDE00", (v["e"] as JsonString).value)
        assertEquals(listOf("a", "b", "c", "d", "e"), v.members.keys.toList()) // order kept
    }

    @Test fun numbersCompareByValueAndKeepTheirText() {
        assertEquals(JsonNumber("1"), JsonNumber("1.0"))
        assertEquals(JsonNumber("1e0").hashCode(), JsonNumber("1.00").hashCode())
        assertEquals("12345678901234567890", (JsonValue.parse("12345678901234567890") as JsonNumber).text)
        assertEquals("2", JsonNumber.of(2.0).text)
        assertEquals("2.5", JsonNumber.of(2.5).text)
        assertFailsWith<IllegalArgumentException> { JsonNumber.of(Double.NaN) }
        assertFailsWith<IllegalArgumentException> { JsonNumber("01") }
    }

    @Test fun refusesWhatRfc8259Refuses() {
        val cases = mapOf(
            "" to "expected a JSON value",
            "[1,]" to "trailing comma in array",
            "{\"a\":1,}" to "trailing comma in object",
            "{'a':1}" to "expected a member name",
            "['a']" to "strings use double quotes",
            "[01]" to "leading zeros",
            "[1.]" to "expected a digit after '.'",
            "[NaN]" to "unexpected 'N'",
            "[1e]" to "expected a digit in the exponent",
            "\"a\u0001\"" to "control character",
            "\"\\x\"" to "invalid escape",
            "\"\\ud800\"" to "unpaired surrogate",
            "\"\\udc00\"" to "unpaired surrogate",
            "\"abc" to "unterminated string",
            "{\"a\":1 \"b\":2}" to "expected ',' or '}'",
            "[1 2]" to "expected ',' or ']'",
            "{\"a\":1,\"a\":2}" to "duplicate key \"a\"",
            "1 2" to "after the JSON value",
            "// c\n1" to "unexpected '/'",
            "tru" to "unexpected 't'",
        )
        for ((text, msg) in cases) {
            val e = fails(text)
            assertTrue(msg in e.message!!, "for <$text>: ${e.message}")
        }
    }

    @Test fun errorsCarryLineAndColumn() {
        val e = fails("{\n  \"a\": 1,\n  \"b\": [1, 2,]\n}")
        assertEquals(3, e.line)
        assertEquals(14, e.column) // the `]` after the trailing comma
        val dup = fails("{\"k\": 1,\n \"k\": 2}")
        assertEquals(2 to 2, dup.line to dup.column) // the duplicate key's opening quote
    }

    @Test fun deepNestingIsAnErrorNotACrash() {
        val e = fails("[".repeat(10_000) + "]".repeat(10_000))
        assertTrue("nesting deeper than" in e.message!!)
        JsonValue.parse("[".repeat(JsonReader.MAX_DEPTH) + "]".repeat(JsonReader.MAX_DEPTH))
    }

    @Test fun aByteOrderMarkIsIgnored() {
        assertEquals(JsonNumber("1"), JsonValue.parse("\uFEFF 1 "))
    }

    @Test fun writerRoundTripsAndEscapes() {
        val v = jsonObjectOf(
            "s" to JsonString("q\" b\\ n\n t\t c\u0001 é \u2028"),
            "n" to JsonNumber("-1.5e3"),
            "a" to JsonArray(listOf(JsonNumber.of(1), JsonNull, JsonBoolean(true))),
            "o" to jsonObjectOf("x" to JsonArray(listOf(jsonObjectOf()))),
            "e" to JsonArray(emptyList()),
        )
        for (pretty in listOf(true, false)) {
            val text = JsonWriter.write(v, pretty)
            assertEquals(v, JsonValue.parse(text))
        }
        assertEquals("""{"s":"q\" b\\ n\n t\t c\u0001 é \u2028","n":-1.5e3,"a":[1,null,true],"o":{"x":[{}]},"e":[]}""", JsonWriter.write(v, pretty = false))
        assertEquals("{\n  \"a\": [1, 2],\n  \"b\": {}\n}", JsonWriter.write(jsonObjectOf("a" to JsonArray(listOf(JsonNumber.of(1), JsonNumber.of(2))), "b" to JsonObject.Empty)))
    }

    @Test fun lineAndColumnCountFromOne() {
        assertEquals(1 to 1, lineAndColumn("abc", 0))
        assertEquals(2 to 3, lineAndColumn("a\nbcd", 4))
    }
}
