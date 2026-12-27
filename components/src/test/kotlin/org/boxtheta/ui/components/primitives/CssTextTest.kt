package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class CssTextTest {
    @Test fun strutSplitsTheLineHeightAsBlinkDoes() = runComposeUiTest {
        lateinit var sans: BtCssStrut
        lateinit var glyph: BtCssStrut
        lateinit var normal: BtCssStrut
        setBtContent {
            sans = rememberBtCssStrut(Bt.type.bodySm.merge(TextStyle(fontSize = 14.sp, lineHeight = 20.sp)))
            glyph = rememberBtCssStrut(Bt.type.code.merge(TextStyle(fontSize = 9.sp, lineHeight = 9.sp)))
            normal = rememberBtCssStrut(Bt.type.code.copy(fontSize = 9.sp, lineHeight = TextUnit.Unspecified))
        }
        waitForIdle()
        // Public Sans 14 px (upm 2000, ascender 1900, descender −450): ascent 13.3 → 13, descent 3.15 → 3;
        // half-leading (20 − 16) / 2 = 2.
        assertEquals(20f, sans.lineHeight)
        assertEquals(15f, sans.above)
        assertEquals(5f, sans.below)
        // JetBrains Mono 9 px / line-height 1 (upm 1000, 1020, −300): ascent 9.18 → 9, descent 2.7 → 3;
        // half-leading floor((9 − 12) / 2) = −2, so the baseline is 7 px down, not 7.5.
        assertEquals(9f, glyph.lineHeight)
        assertEquals(7f, glyph.above)
        assertEquals(2f, glyph.below)
        // line-height: normal = ascent + descent.
        assertEquals(12f, normal.lineHeight)
        assertEquals(9f, normal.above)
        // An atomic inline 24 tall with its baseline 14.5 down (a StatusPill) on the 14/20 strut: the strut
        // reaches 0.5 higher, the pill 4.5 lower, 24.5 in all.
        assertEquals(BtCssLineBox(24.5f, 15f), sans.lineBox(24f, 14.5f))
        // A line of text in the strut's own font changes nothing.
        assertEquals(BtCssLineBox(20f, 15f), sans.lineBox(20f, 15f))
    }

    private fun ComposeUiTest.topPx(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top
    private fun ComposeUiTest.heightPx(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().size.height

    @Test fun inlineLineHasTheExactHeightAndPutsTheChildOnTheBaseline() = runComposeUiTest {
        val metrics = List(2) { BtCssLineMetrics() }
        setBtContent {
            val strut = Bt.type.bodySm.merge(TextStyle(fontSize = 14.sp, lineHeight = 20.sp))
            Column {
                listOf(1f, 2f).forEachIndexed { i, d ->
                    CompositionLocalProvider(LocalDensity provides Density(d)) {
                        BtCssInline(strut, Modifier.testTag("line$i"), metrics = metrics[i]) {
                            Box(Modifier.size(10.dp, 24.dp).btCssBaseline(14.5.dp).testTag("child$i"))
                        }
                    }
                }
                BtCssInline(strut, Modifier.testTag("text")) { BtText("text", style = strut) }
            }
        }
        waitForIdle()
        // 1x: the exact line is 24.5 px, laid out as 25 with the child at round(0.5) = 1.
        assertEquals(24.5f, metrics[0].height)
        assertEquals(0.5f, metrics[0].childTop)
        assertEquals(25, heightPx("line0"))
        assertEquals(1f, topPx("child0") - topPx("line0"))
        // 2x: 49 px exactly, the child 1 px (0.5 dp) down.
        assertEquals(49f, metrics[1].height)
        assertEquals(1f, metrics[1].childTop)
        assertEquals(49, heightPx("line1"))
        assertEquals(1f, topPx("child1") - topPx("line1"))
        // Text without a declared baseline is a line of the strut: 20 px.
        assertEquals(20, heightPx("text"))
    }

    @Test fun textAdvanceIsUnrounded() = runComposeUiTest {
        var advance = 0f
        var min = 0f
        setBtContent {
            val m = rememberTextMeasurer()
            // 17 JetBrains Mono 13 px cells of 0.6 em: 132.6 px (Compose's intrinsic width is 133).
            advance = btCssTextAdvance(m, "02 00 5e 10 a4 01", Bt.type.code, Density(1f))
            min = btCssTextMinContent(m, "02 00 5e 10 a4 01", Bt.type.code, Density(1f))
        }
        waitForIdle()
        assertEquals(132.6f, advance, 0.01f)
        assertEquals(15.6f, min, 0.01f)
        assertTrue(advance % 1f != 0f)
    }

    /** A right-to-left layout sets a Latin label just as wide: a button does not grow with the direction. */
    @Test fun textAdvanceIsTheSameInEitherDirection() = runComposeUiTest {
        val hebrew = "\u05E9\u05DC\u05D5\u05DD"
        val advances = mutableMapOf<String, List<Float>>()
        setBtContent {
            val m = rememberTextMeasurer()
            for (t in listOf("Standby", "name ", "name_", "Name (x)", "-12.1", hebrew, "$hebrew ", "$hebrew.bin", "a $hebrew b ")) {
                advances[t] = listOf(TextDirection.Ltr, TextDirection.Rtl).map { btCssTextAdvance(m, t, Bt.type.label.copy(textDirection = it), Density(1f)) }
            }
        }
        waitForIdle()
        for ((t, w) in advances) assertEquals(w[0], w[1], 0.01f, "\"$t\"")
    }

    @Test fun textAdvanceOfSeveralLinesIsTheWidestLines() = runComposeUiTest {
        val advances = mutableMapOf<String, Float>()
        setBtContent {
            val m = rememberTextMeasurer()
            for (t in listOf("0123456789", "0123456789\nabc", "abc\n0123456789", "abc\r\n0123456789\r\nab", "0123456789\n", "\n", "")) {
                advances[t] = btCssTextAdvance(m, t, Bt.type.code, Density(1f))
            }
        }
        waitForIdle()
        // 10 JetBrains Mono 13 px cells of 0.6 em, wherever the longest line stands.
        for ((t, w) in advances) assertEquals(if ("0123456789" in t) 78f else 0f, w, 0.01f, "\"$t\"")
    }

    @Test fun everyCharacterThatStartsANewLineCounts() = runComposeUiTest {
        val lines = mutableMapOf<String, Int>()
        val advances = mutableMapOf<String, Float>()
        setBtContent {
            val m = rememberTextMeasurer()
            for (c in listOf("\n", "\r\n", "\u000B", "\u000C", "\u2028", "\u2029", "\r", "\u0085")) {
                val name = c.map { "%04X".format(it.code) }.joinToString(" ")
                lines[name] = m.measure("abc${c}0123456789", Bt.type.code, density = Density(1f)).lineCount
                advances[name] = btCssTextAdvance(m, "abc${c}0123456789", Bt.type.code, Density(1f))
            }
        }
        waitForIdle()
        // Where the text layout makes two lines the longer one counts, else (CR alone, NEL) all 14 cells of the one line.
        assertEquals(listOf(2, 2, 2, 2, 2, 2, 1, 1), lines.values.toList())
        for ((c, w) in advances) assertEquals(if (lines[c] == 2) 78f else 109.2f, w, 0.01f, "U+$c")
    }

    @Test fun textAdvanceOfRightToLeftTextIsItsWidth() = runComposeUiTest {
        val arabic = "\u0645\u0644\u0641 \u0627\u0644\u0625\u0639\u062F\u0627\u062F\u0627\u062A"
        val hebrew = "\u05E9\u05DC\u05D5\u05DD \u05E2\u05D5\u05DC\u05DD"
        val texts = listOf(arabic, hebrew, "$arabic ", "$arabic.bin", "${arabic}_", "file $arabic", "12 $arabic 34", "a $hebrew b", "name_", "name ", "Name (x)")
        val widths = mutableListOf<Triple<String, Float, Float>>()
        setBtContent {
            for (direction in LayoutDirection.entries) CompositionLocalProvider(LocalLayoutDirection provides direction) {
                val m = rememberTextMeasurer()
                for (t in texts) {
                    val whole = m.measure(t, Bt.type.code, softWrap = false, density = Density(1f)).multiParagraph.maxIntrinsicWidth
                    widths += Triple("$direction \"$t\"", whole, btCssTextAdvance(m, t, Bt.type.code, Density(1f)))
                }
            }
        }
        waitForIdle()
        // The intrinsic width is the advance rounded up to a whole pixel.
        for ((t, whole, w) in widths) assertTrue(w > whole - 1f && w <= whole, "$t: $w of $whole px")
    }
}
