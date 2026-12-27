package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtPixels
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtText
import kotlin.math.ceil
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * MiddleEllipsisText: whole where it fits, else the most of its start and end that fit around the "…", in fonts of both
 * kinds and in both directions; no character is cut in two; long texts cost little; sizes, baselines and semantics.
 */
@OptIn(ExperimentalTestApi::class)
class MiddleEllipsisTextTest {
    private val path = "/media/someone/projects/board/build/output/final_image_v2.bin"

    // ---- the cut alone, in a font whose characters are all 10 px wide ----

    private var asked = 0
    private var characters = 0L

    private fun cut(line: String, share: Float = 0.5f) = MiddleCut(line, share) {
        asked++
        characters += it.length
        clusters(it).size * 10
    }

    /** The characters of [s] as a reader counts them, by the rules spelled out for those in these tests only. */
    private fun clusters(s: String): List<String> = Regex(
        "[\\x{1F1E6}-\\x{1F1FF}]{2}|\\P{M}[\\p{M}\\x{1F3FB}-\\x{1F3FF}\\x{FE0F}]*(?:\\x{200D}\\P{M}[\\p{M}\\x{1F3FB}-\\x{1F3FF}\\x{FE0F}]*)*",
    ).findAll(s).map { it.value }.toList()

    @Test fun aLineThatFitsIsWholeAndOneThatDoesNotGivesWayInItsMiddle() {
        val c = cut("abcdefghij")
        assertEquals("abcdefghij", c.at(100))
        assertEquals("abcd…ghij", c.at(99))
        assertEquals("abcd…ghij", c.at(90))
        assertEquals("abcd…hij", c.at(80)) // one that is left over is the start's
        assertEquals("abc…hij", c.at(79))
        assertEquals("a…j", c.at(30))
        assertEquals("a…", c.at(20))
        assertEquals("…", c.at(19))
        assertEquals("…", c.at(5))
        assertEquals("…", c.at(0))
        assertEquals("", cut("").at(0))
        assertEquals("…", cut("a").at(9))
    }

    @Test fun theEndGetsItsShareOfTheRoom() {
        val name = "abcdefghijklmnopqrst"
        assertEquals("abcd…mnopqrst", cut(name, 2 / 3f).at(130))
        assertEquals("abcdefghijkl…", cut(name, 0f).at(130))
        assertEquals("…ijklmnopqrst", cut(name, 1f).at(130))
        assertFailsWith<IllegalArgumentException> { cut(name, 1.1f) }
        assertFailsWith<IllegalArgumentException> { cut(name, -0.1f) }
    }

    @Test fun noCharacterIsCutInTwo() {
        val parts = listOf(
            "a", "\uD83D\uDE00", // a surrogate pair
            "e\u0301", "o\u0308\u0323", // letters with accents of their own
            "\uD83D\uDC69\u200D\uD83D\uDC69\u200D\uD83D\uDC67", // a family of three joined
            "\uD83D\uDC4D\uD83C\uDFFD", // a thumb with a skin tone
            "\uD83C\uDDE9\uD83C\uDDEA", "\uD83C\uDDE7\uD83C\uDDF7", // two flags next to each other
            "\u2764\uFE0F", "z",
        )
        for (line in listOf(parts, parts.reversed(), parts + parts)) {
            val text = line.joinToString("")
            assertEquals(line, clusters(text), "the test counts as a reader does")
            for (share in listOf(0f, 0.3f, 0.5f, 1f)) for (room in 0..line.size * 10 step 10) {
                val shown = cut(text, share).at(room)
                if (room == line.size * 10) {
                    assertEquals(text, shown)
                    continue
                }
                val (start, end) = shown.split("…").map(::clusters)
                assertEquals(line.take(start.size), start, "room $room, share $share: the start")
                assertEquals(line.takeLast(end.size), end, "room $room, share $share: the end")
                assertEquals((room / 10 - 1).coerceAtLeast(0), start.size + end.size, "room $room, share $share: as much as fits")
            }
        }
    }

    @Test fun aLongLineCostsNoMoreThanWhatIsShownOfIt() {
        val long = cut("0123456789".repeat(100_000))
        val shown = long.at(400)
        assertEquals(40, shown.length)
        assertTrue(asked <= 40, "asked for $asked widths")
        assertTrue(characters <= 3_000, "of $characters characters")
        asked = 0
        repeat(5) { assertEquals(shown, long.at(400)) }
        assertEquals(0, asked, "the same room asks for nothing again")
    }

    // ---- in the library's fonts ----

    private fun ComposeUiTest.measurer(style: @Composable () -> TextStyle): Pair<TextMeasurer, TextStyle> {
        lateinit var found: Pair<TextMeasurer, TextStyle>
        setBtContent { found = rememberTextMeasurer(0) to style() }
        waitForIdle()
        return found
    }

    @Test fun asMuchAsFitsIsShownInFontsOfBothKinds() {
        val styles: List<@Composable () -> TextStyle> = listOf({ Bt.type.code }, { Bt.type.bodySm })
        for (style in styles) for (text in listOf(path, "Willi's iiiiiiiiiiiiiiii WWWWWWWWWWWWWWW.txt", "שלום עולם, זה שם ארוך של קובץ.txt")) runComposeUiTest {
            val (m, s) = measurer(style)
            fun width(t: String) = ceil(m.measure(t, s, softWrap = false, maxLines = 1).multiParagraph.maxIntrinsicWidth).toInt()
            val cut = MiddleCut(text, 0.5f, ::width)
            val whole = width(text)
            for (room in width("…")..whole + 5 step 7) {
                val shown = cut.at(room)
                assertTrue(width(shown) <= room, "\"$shown\" is wider than $room")
                if (room >= whole) {
                    assertEquals(text, shown)
                    continue
                }
                val (start, end) = shown.split("…").let { it[0].length to it[1].length }
                assertTrue(text.startsWith(shown.take(start)) && text.endsWith(shown.takeLast(end)), "\"$shown\"")
                if (start + end + 1 < text.length) {
                    assertTrue(width(text.take(start + 1) + "…" + text.takeLast(end)) > room, "one more at the start of \"$shown\" fits into $room")
                    assertTrue(width(text.take(start) + "…" + text.takeLast(end + 1)) > room, "one more at the end of \"$shown\" fits into $room")
                }
            }
        }
    }

    private fun render(scale: Int = 2, direction: LayoutDirection = LayoutDirection.Ltr, content: @Composable () -> Unit): BtPixels =
        renderAtDensities(500 * scale, 40 * scale, listOf(scale.toFloat())) {
            CompositionLocalProvider(LocalLayoutDirection provides direction) { Box(Modifier.padding(8.dp)) { content() } }
        }

    private fun assertSame(expected: BtPixels, actual: BtPixels, message: String) =
        assertEquals(0, expected.diff(actual), "$message: ${expected.diffBounds(actual)?.toList()}")

    @Test fun aTextThatFitsLooksAsBtTextDoes() {
        for (scale in listOf(1, 2)) for (direction in LayoutDirection.entries) for (text in listOf("final_image.bin", "שלום עולם", "")) {
            val at = "\"$text\" @${scale}x $direction"
            assertSame(render(scale, direction) { BtText(text) }, render(scale, direction) { MiddleEllipsisText(text) }, "$at, by default")
            assertSame(
                render(scale, direction) { BtText(text, Modifier.width(300.dp), Bt.type.code, Bt.colors.fault, maxLines = 1) },
                render(scale, direction) { MiddleEllipsisText(text, Modifier.width(300.dp), Bt.type.code, Bt.colors.fault) },
                "$at, in a style, a colour and a width",
            )
        }
    }

    /** Asserts that [text] in 150 dp looks as BtText of its start, "…" and its end does, set in [read]; returns that string. */
    private fun shown(text: String, direction: LayoutDirection = LayoutDirection.Ltr, style: TextStyle = TextStyle(), read: TextStyle = style): String {
        var shown = ""
        val expected = render(direction = direction) {
            val m = rememberTextMeasurer(0)
            val s = Bt.type.code.merge(read)
            shown = MiddleCut(text, 0.5f) { ceil(m.measure(it, s, softWrap = false, maxLines = 1).multiParagraph.maxIntrinsicWidth).toInt() }.at(300)
            BtText(shown, Modifier.width(150.dp), s, softWrap = false)
        }
        val actual = render(direction = direction) { MiddleEllipsisText(text, Modifier.width(150.dp), Bt.type.code.merge(style)) }
        assertSame(expected, actual, "\"$text\" as \"$shown\"")
        assertTrue(shown.indexOf('…') in 1..<shown.lastIndex, "\"$shown\" has a start and an end")
        return shown
    }

    @Test fun whatIsCutIsDrawnAroundTheEllipsisInBothDirections() {
        assertEquals("/media/so…ge_v2.bin", shown(path))
        // Hebrew runs from the right, its start there, whichever way the line does.
        val hebrew = "שלום עולם זה שם ארוך של קובץ"
        for (direction in LayoutDirection.entries) shown(hebrew, direction)
        // The direction follows from a letter that is left out: the line stays right to left without it.
        val content = TextStyle(textDirection = TextDirection.Content)
        val dates = shown("2024-12-26 שלום 2024-12-26 1234", LayoutDirection.Ltr, content, TextStyle(textDirection = TextDirection.Rtl))
        assertTrue(dates.none { it.isLetter() }, dates)
    }

    @Test fun composeItselfStillCutsSuchATextAtItsEnd() {
        fun own(overflow: TextOverflow) = render { BasicText(path, Modifier.width(150.dp), Bt.type.code, overflow = overflow, maxLines = 1) }
        assertSame(own(TextOverflow.Ellipsis), own(TextOverflow.MiddleEllipsis), "Compose's MiddleEllipsis works on the desktop now: MiddleEllipsisText may use it")
    }

    // ---- as an element ----

    private fun ComposeUiTest.width(tag: String): Dp = onNodeWithTag(tag).getBoundsInRoot().let { it.right - it.left }

    @Test fun itMakesRoomInARowAndTakesNoMoreThanItNeeds() = runComposeUiTest {
        var name by mutableStateOf(path)
        setBtContent {
            Column {
                Row(Modifier.width(300.dp)) {
                    MiddleEllipsisText(name, Modifier.weight(1f, fill = false).testTag("text"), Bt.type.code)
                    Button("Open", {}, Modifier.testTag("button"))
                }
                Button("Open", {}, Modifier.testTag("alone"))
                BtText("a.bin", Modifier.testTag("short"), Bt.type.code)
                Row(Modifier.width(300.dp)) {
                    MiddleEllipsisText(path, Modifier.weight(1f).testTag("first"), Bt.type.code)
                    MiddleEllipsisText("b", Modifier.weight(1f).testTag("second"), Bt.type.code)
                }
            }
        }
        assertEquals(width("alone"), width("button"), "the button keeps its width")
        val room = 300.dp - width("alone")
        assertTrue(width("text") in room - 9.dp..room, "the text fills what is left but for a letter: ${width("text")} of $room")
        name = "a.bin"
        waitForIdle()
        assertEquals(width("short"), width("text"))
        assertEquals(listOf(150.dp, 150.dp), listOf(width("first"), width("second")))
    }

    @Test fun itsIntrinsicWidthsAreThoseOfTheWholeTextAndOfTheEllipsis() = runComposeUiTest {
        setBtContent {
            Column {
                Box(Modifier.width(IntrinsicSize.Max)) { MiddleEllipsisText(path, Modifier.testTag("max"), Bt.type.code) }
                BtText(path, Modifier.testTag("whole"), Bt.type.code)
                Box(Modifier.width(IntrinsicSize.Min)) { MiddleEllipsisText(path, Modifier.testTag("min"), Bt.type.code) }
                BtText("…", Modifier.testTag("dots"), Bt.type.code)
                // A column as wide as its button, which the text does not widen.
                Column(Modifier.width(IntrinsicSize.Min)) {
                    MiddleEllipsisText(path, Modifier.testTag("over"), Bt.type.code)
                    Button("Open the file", {}, Modifier.testTag("button"))
                }
            }
        }
        assertEquals(width("whole"), width("max"))
        assertEquals(width("dots"), width("min"))
        assertTrue(width("over") <= width("button") && width("over") > width("button") - 9.dp, "${width("over")} over ${width("button")}")
    }

    @Test fun itStandsOnTheBaselineOfTheTextBesideIt() = runComposeUiTest {
        setBtContent {
            Row(Modifier.width(300.dp)) {
                BtText("File", Modifier.alignByBaseline().testTag("label"), Bt.type.h3)
                MiddleEllipsisText(path, Modifier.weight(1f).alignByBaseline().testTag("own"), Bt.type.code)
            }
            Row(Modifier.width(300.dp)) {
                BtText("File", Modifier.alignByBaseline(), Bt.type.h3)
                BtText(path, Modifier.weight(1f).alignByBaseline().testTag("plain"), Bt.type.code, maxLines = 1)
            }
        }
        assertTrue(onNodeWithTag("own").getBoundsInRoot().top > onNodeWithTag("label").getBoundsInRoot().top)
        assertEquals(onNodeWithTag("plain").getBoundsInRoot().top, onNodeWithTag("own").getBoundsInRoot().top)
        assertEquals(onNodeWithTag("plain").getBoundsInRoot().bottom, onNodeWithTag("own").getBoundsInRoot().bottom)
    }

    @Test fun theWholeTextIsReadOut() = runComposeUiTest {
        setBtContent { MiddleEllipsisText("a\nb/$path", Modifier.width(100.dp)) }
        onNodeWithText("a\nb/$path").assertExists()
        onAllNodesWithText("…", substring = true).assertCountEquals(0)
    }

    @Test fun aLineBreakIsDrawnAsASpace() {
        assertSame(render { MiddleEllipsisText("a b c") }, render { MiddleEllipsisText("a\nb\r\nc") }, "line breaks")
    }

    @Test fun aNewTextWidthOrColourIsDrawn() {
        var text by mutableStateOf("first.bin")
        var width by mutableStateOf(300.dp)
        var color by mutableStateOf(Color.Red)
        val content: @Composable () -> Unit = { MiddleEllipsisText(text, Modifier.width(width), Bt.type.code, color) }
        val steps = listOf({ text = path }, { width = 150.dp }, { color = Color.Blue }, { width = 145.dp })
        for (n in 1..steps.size) {
            text = "first.bin"; width = 300.dp; color = Color.Red
            val stepped = renderAtDensities(1000, 80, listOf(2f), steps = steps.take(n)) { content() }
            assertSame(renderAtDensities(1000, 80, listOf(2f)) { content() }, stepped, "after $n changes")
        }
    }
}
