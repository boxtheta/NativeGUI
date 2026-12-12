package org.boxtheta.ui.editors

/**
 * The text forms of the hex editor: bytes as hex for copy, hex text read back for paste, the text column's
 * characters, offsets for "Go to" and queries for "Find".
 */
public object HexText {
    private val HEX = "0123456789ABCDEF".toCharArray()

    /** Two upper-case hex digits. */
    public fun byte(b: Int): String = "${HEX[(b ushr 4) and 0xF]}${HEX[b and 0xF]}"

    /** An offset as 8 upper-case hex digits (more when it needs them). */
    public fun offset(o: Long): String = java.lang.Long.toHexString(o).uppercase().padStart(8, '0')

    /** [bytes] as upper-case hex pairs separated by single spaces: "DE AD BE EF" (the copy of the hex column). */
    public fun format(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 3)
        for ((i, b) in bytes.withIndex()) {
            if (i > 0) sb.append(' ')
            sb.append(byte(b.toInt() and 0xFF))
        }
        return sb.toString()
    }

    /** True for the bytes the text column shows as themselves: printable ASCII, 0x20 to 0x7E. */
    public fun isPrintable(b: Int): Boolean = b in 0x20..0x7E

    /** The text column's character for [b]: itself when printable ASCII, `.` otherwise. */
    public fun char(b: Int): Char = if (isPrintable(b)) b.toChar() else '.'

    /** [bytes] as the text column shows them (the copy of the text column). */
    public fun chars(bytes: ByteArray): String = String(CharArray(bytes.size) { char(bytes[it].toInt() and 0xFF) })

    /**
     * Hex text read as bytes, for paste and Find: pairs of hex digits, either case, with any whitespace, commas,
     * colons or dashes between bytes, and an optional `0x` before each byte or group ("DE AD", "dead", "0xDE, 0xAD",
     * "de:ad"). Null when anything else is in it or a byte is left with one digit.
     */
    public fun parseBytes(text: String): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        var high = -1
        val s = text.trim()
        if (s.isEmpty()) return null
        while (i < s.length) {
            val c = s[i]
            if (c == '0' && high < 0 && i + 1 < s.length && (s[i + 1] == 'x' || s[i + 1] == 'X')) { i += 2; continue }
            val d = Character.digit(c, 16)
            when {
                d >= 0 -> if (high < 0) high = d else { out.write((high shl 4) or d); high = -1 }
                c.isWhitespace() || c == ',' || c == ':' || c == '-' -> if (high >= 0) return null
                else -> return null
            }
            i++
        }
        if (high >= 0) return null
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }

    /**
     * An offset typed in "Go to": `0x1F`, `$1F`, `1Fh` or any text with a hex letter is hex; digits only are
     * decimal ("32" is 32, "0x20" is 32). Null when it is neither.
     */
    public fun parseOffset(text: String): Long? {
        val s = text.trim().replace("_", "")
        if (s.isEmpty()) return null
        val hex = when {
            s.startsWith("0x", ignoreCase = true) -> s.substring(2)
            s.startsWith("$") || s.startsWith("#") -> s.substring(1)
            s.endsWith("h", ignoreCase = true) && s.length > 1 -> s.dropLast(1)
            s.all { it.isDigit() } -> return s.toLongOrNull()
            else -> s
        }
        if (hex.isEmpty() || hex.length > 15 || !hex.all { Character.digit(it, 16) >= 0 }) return null
        return hex.toLong(16)
    }

    /**
     * A Find query as bytes: text in double quotes is text ("\"dead\""); otherwise text that reads as hex bytes
     * ([parseBytes]) is bytes, and anything else is text. Text is searched as its UTF-8 bytes. Null when empty.
     */
    public fun parseQuery(text: String): ByteArray? {
        if (text.isEmpty()) return null
        if (text.length >= 2 && text.startsWith("\"") && text.endsWith("\"")) return text.substring(1, text.length - 1).toByteArray(Charsets.UTF_8).takeIf { it.isNotEmpty() }
        return parseBytes(text) ?: text.toByteArray(Charsets.UTF_8)
    }
}
