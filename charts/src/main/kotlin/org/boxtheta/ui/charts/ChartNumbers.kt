package org.boxtheta.ui.charts

import org.boxtheta.ui.theme.BtLanguage
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round

/** Numbers as the charts write them, in the language of the library's words, and the round steps of an axis. */
internal object ChartNumbers {
    /** [v] with at most [decimals] places behind the point, and with exactly so many if [fixed]. */
    fun decimal(v: Double, decimals: Int, fixed: Boolean = false): String {
        if (v.isNaN()) return DASH
        // As far as a number has its digits, and with its power of ten where it has too many or too few to be read.
        if (abs(v) >= 9e18 || (v != 0.0 && abs(v) < 1e-6 && decimals > 9)) return power(v)
        val text = "%.${decimals}f".format(Locale.ROOT, v)
        var whole = text.substringBefore('.')
        var part = text.substringAfter('.', "")
        if (!fixed) part = part.trimEnd('0')
        if (whole == "-0" && part.all { it == '0' }) whole = "0"
        val negative = whole.startsWith("-")
        val grouped = BtLanguage.number(abs(whole.toLong())).let { if (negative) "-$it" else it }
        return if (part.isEmpty()) grouped else grouped + DecimalFormatSymbols.getInstance(BtLanguage.locale).decimalSeparator + part
    }

    /** 2.5e-14, for what is hardly ever on an axis. */
    private fun power(v: Double): String {
        val (digits, power) = "%.5e".format(Locale.ROOT, v).split('e')
        return digits.trimEnd('0').trimEnd('.').replace('.', DecimalFormatSymbols.getInstance(BtLanguage.locale).decimalSeparator) + "e" + power.removePrefix("+").toInt()
    }

    fun count(n: Long): String = BtLanguage.number(n)

    /** A share of 1 as "42 %", with a place behind the point below 10 % and two below 1 %. */
    fun percent(share: Double): String {
        val p = share * 100
        val decimals = when {
            p == 0.0 || p >= 10 -> 0
            p >= 1 -> 1
            else -> 2
        }
        return Texts.charts.percent(n = decimal(p, decimals))
    }

    /**
     * The labels of an axis, whose steps at [at] rise. They have as many places behind the point as tell them apart, and none
     * that says nothing. Large ones are in short ("10K", "2.5M") if [short], unless that would hide what parts them.
     */
    fun labels(at: List<Double>, short: Boolean): List<String> {
        val apart = at.zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull() ?: at.maxOfOrNull { abs(it) } ?: 0.0
        val sizes = at.map { v -> if (short) SIZES.firstOrNull { abs(v) >= it.from } else null }
        val fit = at.zip(sizes).all { (v, size) -> size == null || decimalsOf(listOf(v / size.of), apart / size.of).let { it <= size.decimals } }
        val decimals = decimalsOf(at, apart)
        return at.zip(sizes) { v, size -> if (size == null || !fit) decimal(v, decimals) else size.text(decimal(v / size.of, size.decimals)) }
    }

    private class Size(val from: Double, val of: Double, val decimals: Int, val text: (String) -> String)

    private val SIZES = listOf(
        Size(1e9, 1e9, 2) { Texts.charts.billion(n = it) }, Size(1e6, 1e6, 2) { Texts.charts.million(n = it) }, Size(1e4, 1e3, 1) { Texts.charts.thousand(n = it) },
    )

    /** [text] with its [unit]: "3,000 rpm". A percent sign stands where the language puts it, and a degree without a space. */
    fun withUnit(text: String, unit: String?): String = when (unit) {
        null -> text
        "%" -> Texts.charts.percent(n = text)
        "°" -> text + unit
        else -> Texts.charts.measured(value = text, unit = unit)
    }

    /** An address: `0x`, then [digits] hexadecimal digits at least. */
    fun address(v: Double, digits: Int): String = "0x" + v.toLong().toString(16).uppercase(Locale.ROOT).padStart(digits, '0')

    /** Places behind the point that tell values apart on an axis that is [span] long: 2 for 0 to 1, none from 100 on. */
    fun decimalsFor(span: Double): Int = if (span <= 0.0 || !span.isFinite()) 0 else (2 - floor(log10(span)).toInt()).coerceIn(0, MAX_DECIMALS)

    /** Places behind the point that tell places apart that are [step] from one another. */
    fun decimalsBelow(step: Double): Int = if (step <= 0.0 || !step.isFinite()) 0 else ceil(-log10(step) - 1e-9).toInt().coerceIn(0, MAX_DECIMALS)

    /**
     * Places behind the point that [values] need, which are [apart] from one another: 1 for steps of 0.5. Of places at
     * uneven steps, such as thirds, no more than show where they are.
     */
    fun decimalsOf(values: List<Double>, apart: Double): Int {
        if (!apart.isFinite() || apart <= 0.0) return 0
        val most = (decimalsBelow(apart) + 2).coerceAtMost(MAX_DECIMALS)
        return (0..most).firstOrNull { d -> 10.0.pow(d).let { p -> values.all { v -> abs(v * p - round(v * p)) < 1e-6 * apart * p } } } ?: most
    }

    /** The round step (1, 2, 2.5 or 5 of a power of ten) that parts [span] into at most [most] pieces. */
    fun roundStep(span: Double, most: Int): Double {
        val raw = span / most.coerceAtLeast(1)
        if (!raw.isFinite() || raw < Double.MIN_VALUE * 1e10) return 1.0
        val power = 10.0.pow(floor(log10(raw)))
        return (listOf(1.0, 2.0, 2.5, 5.0).firstOrNull { it * power >= raw * (1 - 1e-9) } ?: 10.0) * power
    }

    /** The smallest power of two that parts [span] into at most [most] pieces, for addresses and byte values. */
    fun binaryStep(span: Double, most: Int): Double {
        var step = 1.0
        while (span / step > most.coerceAtLeast(1)) step *= 2
        return step
    }

    /** The multiples of [step] from [from] to [to]. Counted, not added up, so that no error grows; never "-0". */
    fun multiples(step: Double, from: Double, to: Double): List<Double> {
        val first = ceil(from / step - 1e-9).toLong()
        val last = floor(to / step + 1e-9).toLong()
        // Beyond what a Long counts there are no steps to tell apart.
        if (first == Long.MAX_VALUE || last == Long.MIN_VALUE || last < first) return emptyList()
        return (first..minOf(last, first + MAX_STEPS).coerceAtLeast(first)).map { it * step + 0.0 }
    }

    const val DASH: String = "—"
    private const val MAX_DECIMALS = 12
    private const val MAX_STEPS = 1000L
}

/** The parts of a list that is read out. */
internal fun List<String>.joined(): String = joinToString(Texts.charts.comma)
