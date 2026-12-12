package org.boxtheta.build

import groovy.json.JsonSlurper
import java.io.File

/** Thrown for any structural problem in tokens.json or the supplement; the message names the JSON path. */
class TokenFormatException(message: String) : RuntimeException(message)

/** Typed view of one JSON object: every accessor checks the type and reports the JSON path on failure. */
internal class Json(private val path: String, private val map: Map<String, Any?>) {
    val keys: Set<String> get() = map.keys
    fun has(key: String) = map.containsKey(key)
    private fun at(key: String) = if (path.isEmpty()) key else "$path.$key"
    private fun fail(key: String, what: String): Nothing = throw TokenFormatException("${at(key)}: $what")

    fun raw(key: String): Any? = map[key]
    fun string(key: String): String = map[key] as? String ?: fail(key, "expected a string, got ${map[key]}")
    fun stringOrNull(key: String): String? = when (val v = map[key]) {
        null -> null
        is String -> v
        else -> fail(key, "expected a string, got $v")
    }
    fun int(key: String): Int = when (val v = map[key]) {
        is Number -> v.toInt().also { if (v.toDouble() != it.toDouble()) fail(key, "expected an integer, got $v") }
        is String -> v.trim().toIntOrNull() ?: fail(key, "expected an integer, got \"$v\"")
        else -> fail(key, "expected an integer, got $v")
    }
    fun boolOrNull(key: String): Boolean? = when (val v = map[key]) {
        null -> null
        is Boolean -> v
        else -> fail(key, "expected a boolean, got $v")
    }
    @Suppress("UNCHECKED_CAST")
    fun obj(key: String): Json = Json(at(key), map[key] as? Map<String, Any?> ?: fail(key, "expected an object"))
    fun objOrNull(key: String): Json? = if (map[key] == null) null else obj(key)
    @Suppress("UNCHECKED_CAST")
    fun objects(key: String): List<Json> {
        val list = map[key] as? List<Any?> ?: fail(key, "expected an array")
        return list.mapIndexed { i, e -> Json("${at(key)}[$i]", e as? Map<String, Any?> ?: fail("$key[$i]", "expected an object")) }
    }
    fun stringMap(key: String): Map<String, String> {
        val o = obj(key)
        return o.keys.associateWith { o.string(it) }
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun parse(file: File): Json {
            val root = JsonSlurper().parse(file) as? Map<String, Any?>
                ?: throw TokenFormatException("${file.name}: the top level is not an object")
            return Json("", root)
        }
    }
}

/** A value that is either the same in every theme or given per theme id. */
internal sealed interface Themed<T> {
    fun forTheme(theme: String): T
    data class Same<T>(val value: T) : Themed<T> { override fun forTheme(theme: String) = value }
    data class PerTheme<T>(val values: Map<String, T>) : Themed<T> {
        override fun forTheme(theme: String) = values[theme] ?: throw TokenFormatException("no value for theme '$theme' in $values")
    }
}

internal data class ColorToken(val name: String, val value: Themed<String>, val usage: String)
internal data class DimensionToken(val name: String, val px: Double, val usage: String)
internal data class IntToken(val name: String, val value: Int, val usage: String)
internal data class DurationToken(val name: String, val millis: Int, val usage: String)
internal data class ShadowToken(val name: String, val css: Themed<String>, val usage: String)
internal data class FontDecl(val family: String, val file: String, val weightMin: Int, val weightMax: Int, val italic: Boolean)

internal sealed interface LetterSpacing {
    data class Em(val value: Double) : LetterSpacing
    data class Px(val value: Double) : LetterSpacing
}

internal data class TextStyleToken(
    val name: String,
    val familyKey: String,
    val fontSizePx: Double,
    val lineHeightPx: Double,
    val fontWeight: Int,
    val letterSpacing: LetterSpacing?,
    val sample: String,
    val usage: String,
)

internal data class TokenSet(
    val name: String,
    val version: Int,
    val themes: List<String>,
    val colors: List<ColorToken>,
    val fonts: List<FontDecl>,
    val families: Map<String, String>,
    val textStyles: List<TextStyleToken>,
    val dimensions: Map<String, List<DimensionToken>>,
    val zIndex: List<IntToken>,
    val durations: List<DurationToken>,
    val durationNote: String,
    val shadows: List<ShadowToken>,
)

/** Groups of plain px tokens and the Kotlin object each becomes. */
internal val DIMENSION_GROUPS = linkedMapOf(
    "spacing" to "BtSpace",
    "radius" to "BtRadius",
    "stroke" to "BtStroke",
    "size" to "BtSize",
    "breakpoint" to "BtBreakpoint",
)

internal fun parsePx(path: String, s: String): Double {
    val t = s.trim()
    if (!t.endsWith("px")) throw TokenFormatException("$path: expected a px length, got \"$s\"")
    return t.removeSuffix("px").toDoubleOrNull() ?: throw TokenFormatException("$path: bad number in \"$s\"")
}

internal fun parseTokens(file: File): TokenSet {
    val root = Json.parse(file)
    val color = root.obj("color")
    val themes = color.objects("themes").map { it.string("id") }
    if (themes.isEmpty()) throw TokenFormatException("color.themes: no themes")

    fun themedString(j: Json, key: String): Themed<String> = when (val v = j.raw(key)) {
        is String -> Themed.Same(v)
        is Map<*, *> -> {
            val o = j.obj(key)
            val missing = themes.filterNot { o.has(it) }
            if (missing.isNotEmpty()) throw TokenFormatException("$key: missing themes $missing")
            Themed.PerTheme(themes.associateWith { o.string(it) })
        }
        else -> throw TokenFormatException("$key: expected a string or a per-theme object, got $v")
    }

    val colors = color.objects("tokens").map { ColorToken(it.string("name"), themedString(it, "value"), it.stringOrNull("usage") ?: "") }

    val type = root.obj("type")
    val fonts = type.objects("fonts").map { f ->
        val w = f.string("weight").trim().split(Regex("\\s+")).map { it.toIntOrNull() ?: throw TokenFormatException("type.fonts: bad weight \"${f.string("weight")}\"") }
        val style = f.string("style")
        if (style != "normal" && style != "italic") throw TokenFormatException("type.fonts: unsupported style \"$style\"")
        FontDecl(f.string("family"), f.string("file"), w.first(), w.last(), style == "italic")
    }
    val families = type.stringMap("families")
    val textStyles = type.objects("groups").flatMap { g ->
        val family = g.string("family")
        if (family !in families) throw TokenFormatException("type.groups: unknown family key \"$family\"")
        g.objects("styles").map { s ->
            val ls = s.stringOrNull("letterSpacing")?.trim()?.let {
                when {
                    it.endsWith("em") -> LetterSpacing.Em(it.removeSuffix("em").toDoubleOrNull() ?: throw TokenFormatException("${s.string("name")}: bad letterSpacing \"$it\""))
                    it.endsWith("px") -> LetterSpacing.Px(parsePx(s.string("name"), it))
                    else -> throw TokenFormatException("${s.string("name")}: letterSpacing must be em or px, got \"$it\"")
                }
            }
            TextStyleToken(
                name = s.string("name"),
                familyKey = family,
                fontSizePx = parsePx("${s.string("name")}.fontSize", s.string("fontSize")),
                lineHeightPx = parsePx("${s.string("name")}.lineHeight", s.string("lineHeight")),
                fontWeight = s.int("fontWeight"),
                letterSpacing = ls,
                sample = s.stringOrNull("sample") ?: "",
                usage = s.stringOrNull("usage") ?: "",
            )
        }
    }

    val dimensions = DIMENSION_GROUPS.keys.associateWith { group ->
        root.obj(group).objects("tokens").map { DimensionToken(it.string("name"), parsePx("$group.${it.string("name")}", it.string("value")), it.stringOrNull("usage") ?: "") }
    }
    val z = root.obj("zIndex").objects("tokens").map { IntToken(it.string("name"), it.int("value"), it.stringOrNull("usage") ?: "") }

    val durationGroup = root.obj("duration")
    val durations = durationGroup.objects("tokens").map {
        val v = it.string("value").trim()
        val ms = when {
            v.endsWith("ms") -> v.removeSuffix("ms").toDoubleOrNull()
            v.endsWith("s") -> v.removeSuffix("s").toDoubleOrNull()?.times(1000)
            else -> null
        } ?: throw TokenFormatException("duration.${it.string("name")}: expected ms or s, got \"$v\"")
        DurationToken(it.string("name"), ms.toInt(), it.stringOrNull("usage") ?: "")
    }

    val shadows = root.obj("shadow").objects("tokens").map { ShadowToken(it.string("name"), themedString(it, "value"), it.stringOrNull("usage") ?: "") }

    return TokenSet(
        name = root.string("name"),
        version = root.int("version"),
        themes = themes,
        colors = colors,
        fonts = fonts,
        families = families,
        textStyles = textStyles,
        dimensions = dimensions,
        zIndex = z,
        durations = durations,
        durationNote = durationGroup.stringOrNull("note") ?: "",
        shadows = shadows,
    )
}

/** One entry of the checked-in font map: a tokens.json font path and the real file that replaces it. */
internal data class FontMapping(val declared: String, val dir: String, val file: String, val reason: String)

/** Text-style properties tokens.json carries only in prose. */
internal data class StyleExtra(val uppercase: Boolean, val fontFeatureSettings: String?, val reason: String)

/** A colour token tokens.json lacks: a hex value per theme, its usage, and why it is in the supplement. */
internal data class SupplementColor(val name: String, val values: Map<String, String>, val usage: String, val reason: String)

internal data class Supplement(
    val styleExtras: Map<String, StyleExtra>,
    val fontFiles: List<FontMapping>,
    val colors: List<SupplementColor> = emptyList(),
)

private val TOKEN_NAME = Regex("^[a-z][a-z0-9]*(-[a-z0-9]+)*$")
private val HEX_COLOR = Regex("^#([0-9a-fA-F]{3}|[0-9a-fA-F]{4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")

/**
 * Reads the supplement. [themes] are the theme ids of tokens.json: every supplement colour must give a hex value
 * for each of them (and nothing else besides `usage` and `reason`, both required).
 */
internal fun parseSupplement(file: File, themes: List<String>): Supplement {
    val root = Json.parse(file)
    val styles = root.obj("textStyles")
    val extras = styles.keys.associateWith { name ->
        val s = styles.obj(name)
        StyleExtra(s.boolOrNull("uppercase") ?: false, s.stringOrNull("fontFeatureSettings"), s.stringOrNull("reason") ?: "")
    }
    val fonts = root.objects("fontFiles").map { FontMapping(it.string("declared"), it.string("dir"), it.string("file"), it.stringOrNull("reason") ?: "") }
    val colors = root.objOrNull("colors")?.let { section ->
        section.keys.map { name ->
            if (!TOKEN_NAME.matches(name)) throw TokenFormatException("colors.$name: not a token name (lowercase words joined by '-')")
            val c = section.obj(name)
            val allowed = themes.toSet() + setOf("usage", "reason")
            val unknown = c.keys - allowed
            if (unknown.isNotEmpty()) throw TokenFormatException("colors.$name: unknown keys $unknown (expected ${themes + listOf("usage", "reason")})")
            val missing = themes.filterNot { c.has(it) }
            if (missing.isNotEmpty()) throw TokenFormatException("colors.$name: missing themes $missing")
            val values = themes.associateWith { th ->
                c.string(th).trim().also { if (!HEX_COLOR.matches(it)) throw TokenFormatException("colors.$name.$th: expected a hex colour (#rgb, #rgba, #rrggbb or #rrggbbaa), got \"$it\"") }
            }
            val usage = c.string("usage").also { if (it.isBlank()) throw TokenFormatException("colors.$name.usage: empty") }
            val reason = c.string("reason").also { if (it.isBlank()) throw TokenFormatException("colors.$name.reason: empty") }
            SupplementColor(name, values, usage, reason)
        }
    } ?: emptyList()
    return Supplement(extras, fonts, colors)
}
