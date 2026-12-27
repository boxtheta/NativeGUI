package org.boxtheta.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.NumberFormat
import java.util.Locale
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap

/**
 * The language of the library's own words: the labels, announcements and messages an application does not pass in
 * ("Close", "No panels open", "Sorted ascending"). The application sets [current], at its start or at any time after:
 * it is snapshot state, so what is on screen is said in the new language at once. The library does not follow the
 * system by itself, since an application that has no translation would come out in two languages.
 */
public object BtLanguage {
    /** The language the library is written in, and falls back to for every text a translation does not have. */
    public const val ENGLISH: String = "en"

    /**
     * No language, but English made longer and with accents (`[Çļöšé···]`), for finding what is not translated and what
     * has no room for a longer language. No application offers it to its users.
     */
    public const val PSEUDO: String = "en-XA"

    /**
     * A BCP 47 tag (`de`, `pt-BR`). A text is looked for in this language, then without its region (`pt`), then in
     * [ENGLISH].
     */
    public var current: String by mutableStateOf(ENGLISH)

    /** The locale of [current], for numbers and dates that stand among its words. */
    public val locale: Locale get() = localeOf(current)

    /** [n] with its digits in groups, as [current] writes it: `1,204`. */
    public fun number(n: Long): String = when {
        // Not NumberFormat for the usual case: a status line asks for this on every movement of the cursor.
        current == ENGLISH || current == PSEUDO -> "%,d".format(Locale.ROOT, n)
        else -> NumberFormat.getIntegerInstance(locale).format(n)
    }

    private fun localeOf(tag: String): Locale = if (tag == PSEUDO) Locale.ENGLISH else Locale.forLanguageTag(tag)
}

/**
 * The texts of one module, by their keys, in [BtLanguage.current]. They are read from the class path beside [owner]:
 * `<folder>/<tag>.properties`, one file for each language. The build makes these from `src/main/texts/<tag>.json`, with
 * an object `Texts` that has a member for each key, so that nothing but generated code names a key (`boxtheta.texts` in
 * build-logic).
 *
 * An application can give the library a language it does not come with: a file of this form at the same place on the
 * class path (`boxtheta/texts/ui-components/pt.properties`) is found like the library's own.
 */
public class BtTexts(private val owner: Class<*>, private val folder: String) {
    private val files = ConcurrentHashMap<String, Map<String, String>>()

    /** The text called [key]. */
    public operator fun get(key: String): String = find(key) ?: missing(key)

    /** The same with [values] in the places of their names: `{name}`. */
    public fun with(key: String, vararg values: Pair<String, Any>): String = fill(this[key], values)

    /** The form of [key] that goes with [n], which stands in it as `{n}`, and with [values]. */
    public fun count(key: String, n: Long, vararg values: Pair<String, Any>): String {
        val text = findForm(key, n) ?: missing(key)
        return fill(text, arrayOf("n" to BtLanguage.number(n), *values))
    }

    private fun find(key: String): String? = languages().firstNotNullOfOrNull { textsOf(it)[key] }?.let(::shown)

    /** A translation that has the text and lacks the form for [n] has at least the last one. */
    private fun findForm(key: String, n: Long): String? = languages().firstNotNullOfOrNull { language ->
        textsOf(language).let { it["$key.${pluralForm(language, n)}"] ?: it["$key.other"] }
    }?.let(::shown)

    private fun shown(text: String) = if (BtLanguage.current == BtLanguage.PSEUDO) pseudo(text) else text

    /** The languages to look in, in their order. */
    private fun languages(): List<String> {
        val tag = BtLanguage.current
        if (tag == BtLanguage.ENGLISH || tag == BtLanguage.PSEUDO) return ENGLISH_ONLY
        return generateSequence(tag) { it.substringBeforeLast('-', "").ifEmpty { null } }.toList() + ENGLISH_ONLY
    }

    private fun textsOf(language: String): Map<String, String> = files.getOrPut(language) {
        val stream = owner.classLoader.getResourceAsStream("$folder/$language.properties") ?: return@getOrPut emptyMap()
        val read = Properties().apply { stream.reader().use(::load) }
        read.stringPropertyNames().associateWith(read::getProperty)
    }

    private fun missing(key: String): Nothing = error("no text $key in $folder")

    private companion object {
        val ENGLISH_ONLY = listOf(BtLanguage.ENGLISH)
        val PLACE = Regex("\\{([a-z][A-Za-z0-9]*)\\}")

        /** In one pass, since a value (the title of a panel) can itself have something in braces. */
        fun fill(text: String, values: Array<out Pair<String, Any>>): String =
            PLACE.replace(text) { place -> values.firstOrNull { it.first == place.groupValues[1] }?.second?.toString() ?: place.value }

        fun pseudo(text: String): String {
            val said = StringBuilder("[")
            var end = 0
            for (place in PLACE.findAll(text)) {
                text.substring(end, place.range.first).mapTo(said, ::accented)
                said.append(place.value)
                end = place.range.last + 1
            }
            text.substring(end).mapTo(said, ::accented)
            return said.append("·".repeat(text.length / 3)).append(']').toString()
        }

        private fun Iterable<Char>.mapTo(out: StringBuilder, change: (Char) -> Char) = forEach { out.append(change(it)) }
        private fun String.mapTo(out: StringBuilder, change: (Char) -> Char) = asIterable().mapTo(out, change)
        private fun accented(c: Char): Char = PLAIN.indexOf(c).let { if (it < 0) c else ACCENTED[it] }
        private const val PLAIN = "aceilnosuyzACEILNOSUYZ"
        private const val ACCENTED = "áçéíļñöšüýžÁÇÉÍĻÑÖŠÜÝŽ"
    }
}

/**
 * Which form of a text goes with [n] things in [language]: `zero`, `one`, `two`, `few`, `many` or `other`, by the rules of
 * Unicode's CLDR for whole numbers. A language that is not named here has one form for 1 and one for the rest.
 */
internal fun pluralForm(language: String, n: Long): String {
    val ones = n % 10
    val tens = n % 100
    val isMillions = n != 0L && n % 1_000_000 == 0L
    return when (if (language == "pt-PT") language else language.substringBefore('-')) {
        "id", "ja", "ko", "lo", "ms", "my", "th", "vi", "zh" -> "other"
        "am", "bn", "fa", "gu", "hi", "hy", "kn", "zu" -> if (n <= 1) "one" else "other"
        "fr", "pt" -> if (n <= 1) "one" else if (isMillions) "many" else "other"
        "ca", "es", "it", "pt-PT" -> if (n == 1L) "one" else if (isMillions) "many" else "other"
        "be", "ru", "uk" -> if (ones == 1L && tens != 11L) "one" else if (ones in 2..4 && tens !in 12..14) "few" else "many"
        "bs", "hr", "sr" -> if (ones == 1L && tens != 11L) "one" else if (ones in 2..4 && tens !in 12..14) "few" else "other"
        "pl" -> if (n == 1L) "one" else if (ones in 2..4 && tens !in 12..14) "few" else "many"
        "cs", "sk" -> if (n == 1L) "one" else if (n in 2..4) "few" else "other"
        "is", "mk" -> if (ones == 1L && tens != 11L) "one" else "other"
        "lt" -> if (tens in 11..19) "other" else if (ones == 1L) "one" else if (ones in 2..9) "few" else "other"
        "lv" -> if (ones == 0L || tens in 11..19) "zero" else if (ones == 1L) "one" else "other"
        "ro" -> if (n == 1L) "one" else if (n == 0L || tens in 1..19) "few" else "other"
        "sl" -> if (tens == 1L) "one" else if (tens == 2L) "two" else if (tens in 3..4) "few" else "other"
        "he" -> if (n == 1L) "one" else if (n == 2L) "two" else "other"
        "ga" -> if (n == 1L) "one" else if (n == 2L) "two" else if (n in 3..6) "few" else if (n in 7..10) "many" else "other"
        "ar" -> when {
            n == 0L -> "zero"
            n == 1L -> "one"
            n == 2L -> "two"
            tens in 3..10 -> "few"
            tens in 11..99 -> "many"
            else -> "other"
        }
        else -> if (n == 1L) "one" else "other"
    }
}
