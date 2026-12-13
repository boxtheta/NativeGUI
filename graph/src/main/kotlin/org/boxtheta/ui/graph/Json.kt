package org.boxtheta.ui.graph

import java.math.BigDecimal

/**
 * A JSON value (RFC 8259). Node values and `meta` objects of a [Graph] are JSON values, so a graph's data
 * round-trips through [Graph.toJson] unchanged, but for numbers, which the document format (version 3) holds as
 * 64-bit floats. Pure Kotlin; no Compose.
 */
public sealed interface JsonValue {
    public companion object {
        /** Parses [text] strictly (RFC 8259, see [JsonReader]); throws [JsonSyntaxException] with the position. */
        public fun parse(text: String): JsonValue = JsonReader(text).readDocument()
    }
}

/** `null`. */
public data object JsonNull : JsonValue

/** `true` or `false`. */
public data class JsonBoolean(val value: Boolean) : JsonValue

/**
 * A number, kept as its JSON text so large integers and exact decimals survive [JsonValue.parse] and [JsonWriter]
 * (and versions 1 and 2 of the graph format; version 3 rounds them to 64-bit floats). Two numbers are equal when
 * they have the same numeric value (`1`, `1.0` and `1e0` are equal).
 */
public class JsonNumber(public val text: String) : JsonValue {
    init {
        require(NUMBER.matches(text)) { "not a JSON number: $text" }
    }

    public fun toDouble(): Double = text.toDouble()
    public fun toLongOrNull(): Long? = text.toLongOrNull()
    private val decimal: BigDecimal by lazy { BigDecimal(text).stripTrailingZeros() }

    override fun equals(other: Any?): Boolean = other is JsonNumber && decimal.compareTo(other.decimal) == 0
    override fun hashCode(): Int = decimal.hashCode()
    override fun toString(): String = text

    public companion object {
        private val NUMBER = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")

        /** [value] as JSON: whole values below 2^53 without a fraction (`2`, not `2.0`). Not NaN or infinite. */
        public fun of(value: Double): JsonNumber {
            require(value.isFinite()) { "JSON has no NaN or infinity: $value" }
            val whole = value == Math.rint(value) && kotlin.math.abs(value) < 9.007199254740992E15
            return JsonNumber(if (whole) value.toLong().toString() else value.toString())
        }

        public fun of(value: Long): JsonNumber = JsonNumber(value.toString())
        public fun of(value: Int): JsonNumber = JsonNumber(value.toString())
    }
}

/** A string. */
public data class JsonString(val value: String) : JsonValue

/** An array. */
public class JsonArray(public val items: List<JsonValue>) : JsonValue {
    /** Where each item starts in the parsed text, or null for an array built in code. */
    internal var itemOffsets: IntArray? = null
    internal var offset: Int = -1

    override fun equals(other: Any?): Boolean = other is JsonArray && other.items == items
    override fun hashCode(): Int = items.hashCode()
    override fun toString(): String = JsonWriter.write(this, pretty = false)
}

/** An object. Members keep their order; keys are unique (the reader rejects duplicates). */
public class JsonObject(public val members: Map<String, JsonValue>) : JsonValue {
    /** Where each member's key starts in the parsed text, or null for an object built in code. */
    internal var keyOffsets: Map<String, Int>? = null
    internal var offset: Int = -1

    public operator fun get(key: String): JsonValue? = members[key]
    override fun equals(other: Any?): Boolean = other is JsonObject && other.members == members
    override fun hashCode(): Int = members.hashCode()
    override fun toString(): String = JsonWriter.write(this, pretty = false)

    public companion object {
        public val Empty: JsonObject = JsonObject(emptyMap())
    }
}

/** A JSON object of [pairs], in order. */
public fun jsonObjectOf(vararg pairs: Pair<String, JsonValue>): JsonObject = JsonObject(linkedMapOf(*pairs))

/** Line and column (both from 1, columns in UTF-16 units) of [offset] in [text]. */
public fun lineAndColumn(text: String, offset: Int): Pair<Int, Int> {
    var line = 1
    var lineStart = 0
    val end = offset.coerceIn(0, text.length)
    for (i in 0 until end) {
        if (text[i] == '\n') {
            line++
            lineStart = i + 1
        }
    }
    return line to (end - lineStart + 1)
}

/** Malformed JSON: [message] at [offset] (line [line], column [column]). */
public class JsonSyntaxException(
    message: String,
    public val offset: Int,
    public val line: Int,
    public val column: Int,
) : RuntimeException("$message at line $line, column $column")

/**
 * A strict RFC 8259 reader: one value with optional surrounding whitespace (a leading byte-order mark is
 * ignored); no comments, trailing commas, single quotes, NaN, leading zeros or unescaped control characters;
 * `\u` escapes must form valid surrogate pairs; duplicate keys are an error; nesting deeper than
 * [MAX_DEPTH] is an error rather than a stack overflow.
 */
public class JsonReader(private val text: String) {
    private var pos = if (text.startsWith('﻿')) 1 else 0
    private var depth = 0

    public fun readDocument(): JsonValue {
        skipWs()
        if (pos >= text.length) fail("expected a JSON value, found the end of the text")
        val v = readValue()
        skipWs()
        if (pos < text.length) fail("unexpected '${text[pos]}' after the JSON value")
        return v
    }

    private fun fail(message: String, at: Int = pos): Nothing {
        val (l, c) = lineAndColumn(text, at)
        throw JsonSyntaxException(message, at, l, c)
    }

    private fun skipWs() {
        while (pos < text.length) {
            when (text[pos]) {
                ' ', '\t', '\n', '\r' -> pos++
                else -> return
            }
        }
    }

    private fun readValue(): JsonValue {
        if (pos >= text.length) fail("expected a JSON value, found the end of the text")
        return when (val ch = text[pos]) {
            '{' -> readObject()
            '[' -> readArray()
            '"' -> JsonString(readString())
            't' -> literal("true", JsonBoolean(true))
            'f' -> literal("false", JsonBoolean(false))
            'n' -> literal("null", JsonNull)
            '-', in '0'..'9' -> readNumber()
            else -> fail(if (ch == '\'') "strings use double quotes" else "unexpected '${printable(ch)}'")
        }
    }

    private fun printable(ch: Char): String = if (ch < ' ') "\\u%04x".format(ch.code) else ch.toString()

    private fun literal(word: String, value: JsonValue): JsonValue {
        if (!text.startsWith(word, pos)) fail("unexpected '${printable(text[pos])}'")
        pos += word.length
        return value
    }

    private fun enter() {
        if (++depth > MAX_DEPTH) fail("nesting deeper than $MAX_DEPTH levels")
    }

    private fun readObject(): JsonObject {
        val start = pos
        enter()
        pos++ // {
        val members = LinkedHashMap<String, JsonValue>()
        val keyOffsets = HashMap<String, Int>()
        skipWs()
        if (pos < text.length && text[pos] == '}') {
            pos++
        } else {
            while (true) {
                skipWs()
                if (pos >= text.length) fail("unterminated object")
                if (text[pos] != '"') fail(if (text[pos] == '}') "trailing comma in object" else "expected a member name in double quotes")
                val keyAt = pos
                val key = readString()
                if (key in members) fail("duplicate key \"$key\"", keyAt)
                skipWs()
                if (pos >= text.length || text[pos] != ':') fail("expected ':' after the member name")
                pos++
                skipWs()
                members[key] = readValue()
                keyOffsets[key] = keyAt
                skipWs()
                if (pos >= text.length) fail("unterminated object")
                when (text[pos]) {
                    ',' -> pos++
                    '}' -> { pos++; break }
                    else -> fail("expected ',' or '}' in object")
                }
            }
        }
        depth--
        return JsonObject(members).also {
            it.keyOffsets = keyOffsets
            it.offset = start
        }
    }

    private fun readArray(): JsonArray {
        val start = pos
        enter()
        pos++ // [
        val items = ArrayList<JsonValue>()
        val offsets = ArrayList<Int>()
        skipWs()
        if (pos < text.length && text[pos] == ']') {
            pos++
        } else {
            while (true) {
                skipWs()
                if (pos < text.length && text[pos] == ']') fail("trailing comma in array")
                offsets += pos
                items += readValue()
                skipWs()
                if (pos >= text.length) fail("unterminated array")
                when (text[pos]) {
                    ',' -> pos++
                    ']' -> { pos++; break }
                    else -> fail("expected ',' or ']' in array")
                }
            }
        }
        depth--
        return JsonArray(items).also {
            it.itemOffsets = offsets.toIntArray()
            it.offset = start
        }
    }

    private fun readString(): String {
        val start = pos
        pos++ // "
        val sb = StringBuilder()
        while (true) {
            if (pos >= text.length) fail("unterminated string", start)
            val ch = text[pos]
            when {
                ch == '"' -> { pos++; return sb.toString() }
                ch == '\\' -> {
                    if (pos + 1 >= text.length) fail("unterminated string", start)
                    when (val e = text[pos + 1]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val c = hex4(pos + 2)
                            if (c.isHighSurrogate()) {
                                if (!text.startsWith("\\u", pos + 6)) fail("unpaired surrogate escape")
                                val low = hex4(pos + 8)
                                if (!low.isLowSurrogate()) fail("unpaired surrogate escape")
                                sb.append(c).append(low)
                                pos += 6
                            } else if (c.isLowSurrogate()) {
                                fail("unpaired surrogate escape")
                            } else {
                                sb.append(c)
                            }
                            pos += 4
                        }
                        else -> fail("invalid escape '\\${printable(e)}'")
                    }
                    pos += 2
                }
                ch < ' ' -> fail("control character ${printable(ch)} in string (escape it)")
                else -> { sb.append(ch); pos++ }
            }
        }
    }

    private fun hex4(at: Int): Char {
        if (at + 4 > text.length) fail("incomplete \\u escape", at)
        var v = 0
        for (i in at until at + 4) {
            val d = Character.digit(text[i], 16)
            if (d < 0) fail("invalid hex digit in \\u escape", i)
            v = v * 16 + d
        }
        return v.toChar()
    }

    private fun readNumber(): JsonNumber {
        val start = pos
        if (text[pos] == '-') pos++
        if (pos >= text.length || text[pos] !in '0'..'9') fail("expected a digit")
        if (text[pos] == '0') {
            pos++
            if (pos < text.length && text[pos] in '0'..'9') fail("leading zeros are not allowed", start)
        } else {
            while (pos < text.length && text[pos] in '0'..'9') pos++
        }
        if (pos < text.length && text[pos] == '.') {
            pos++
            if (pos >= text.length || text[pos] !in '0'..'9') fail("expected a digit after '.'")
            while (pos < text.length && text[pos] in '0'..'9') pos++
        }
        if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
            pos++
            if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
            if (pos >= text.length || text[pos] !in '0'..'9') fail("expected a digit in the exponent")
            while (pos < text.length && text[pos] in '0'..'9') pos++
        }
        return JsonNumber(text.substring(start, pos))
    }

    public companion object {
        /** Deepest nesting the reader accepts. */
        public const val MAX_DEPTH: Int = 256
    }
}

/** Writes JSON: [pretty] uses two-space indentation and one member per line; otherwise no whitespace. */
public object JsonWriter {
    public fun write(value: JsonValue, pretty: Boolean = true): String = StringBuilder().also { write(it, value, pretty, 0) }.toString()

    private fun write(sb: StringBuilder, v: JsonValue, pretty: Boolean, indent: Int) {
        when (v) {
            JsonNull -> sb.append("null")
            is JsonBoolean -> sb.append(v.value)
            is JsonNumber -> sb.append(v.text)
            is JsonString -> quote(sb, v.value)
            is JsonArray -> {
                if (v.items.isEmpty()) { sb.append("[]"); return }
                // Arrays of scalars stay on one line when pretty: positions and short lists read better.
                val flat = !pretty || v.items.all { it !is JsonArray && it !is JsonObject }
                sb.append('[')
                v.items.forEachIndexed { i, item ->
                    if (i > 0) sb.append(if (flat && pretty) ", " else ",")
                    if (!flat) newline(sb, indent + 1)
                    write(sb, item, pretty, indent + 1)
                }
                if (!flat) newline(sb, indent)
                sb.append(']')
            }
            is JsonObject -> {
                if (v.members.isEmpty()) { sb.append("{}"); return }
                sb.append('{')
                var first = true
                for ((k, item) in v.members) {
                    if (!first) sb.append(',')
                    first = false
                    if (pretty) newline(sb, indent + 1)
                    quote(sb, k)
                    sb.append(if (pretty) ": " else ":")
                    write(sb, item, pretty, indent + 1)
                }
                if (pretty) newline(sb, indent)
                sb.append('}')
            }
        }
    }

    private fun newline(sb: StringBuilder, indent: Int) {
        sb.append('\n')
        repeat(indent) { sb.append("  ") }
    }

    /** [s] as a JSON string literal: `"` and `\` escaped, control characters as `\n`-style or `\u00XX` escapes. */
    public fun quote(sb: StringBuilder, s: String) {
        sb.append('"')
        for (ch in s) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                else -> if (ch < ' ' || ch == ' ' || ch == ' ') sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
            }
        }
        sb.append('"')
    }
}
