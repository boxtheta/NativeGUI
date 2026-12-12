package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class PrimitivesTest {
    private val labels = listOf("Alpha", "Beta", "Bravo", "Charlie", "beacon")

    @Test fun typeAheadSearchesLikeTheTreeViewAndResetsAfter500ms() = runComposeUiTest {
        mainClock.autoAdvance = false
        lateinit var ta: TypeAhead
        setBtContent { ta = rememberTypeAhead() }
        mainClock.advanceTimeByFrame()
        ta.type('b')
        assertEquals(1, ta.find(labels, current = 0)) // single char: from the next item
        assertEquals(2, ta.find(labels, current = 1))
        assertEquals(4, ta.find(labels, current = 2), "case-insensitive")
        assertEquals(1, ta.find(labels, current = 4), "wraps")
        assertEquals(2, ta.find(labels, current = 0, isEnabled = { it != 1 }), "skips disabled")
        mainClock.advanceTimeBy(300)
        ta.type('e')
        assertEquals("be", ta.query)
        assertEquals(1, ta.find(labels, current = 1), "multi-char: the current item may match")
        mainClock.advanceTimeBy(400)
        assertEquals("be", ta.query, "the timer restarts on every key")
        mainClock.advanceTimeBy(200)
        assertEquals("", ta.query)
        assertEquals(-1, ta.find(labels, current = 0))
    }

    @Test fun typeAheadTakesPrintableKeysOnly() = runComposeUiTest {
        lateinit var ta: TypeAhead
        var found = -2
        setBtContent {
            ta = rememberTypeAhead()
            Box(
                Modifier.size(20.dp).testTag("list")
                    .onKeyEvent { e -> if (e.type == KeyEventType.KeyDown) found = ta.onKey(e, labels, current = 0); false }
                    .focusable(),
            )
        }
        onNodeWithTag("list").requestFocus()
        onNodeWithTag("list").performKeyInput { pressKey(Key.C) }
        waitForIdle()
        assertEquals(3, found)
        onNodeWithTag("list").performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(-1, found)
    }

    @Test fun listBoxRowIs32TallSelectedAndDisabled() = runComposeUiTest {
        var clicks = 0
        setBtContent {
            Column(Modifier.width(240.dp)) {
                ListBoxRow("Revision C", Modifier.testTag("sel"), active = true, selected = true, trailingText = "⌘C", onClick = { clicks++ })
                ListBoxRow("Withdrawn", Modifier.testTag("off"), enabled = false, onClick = { clicks++ })
            }
        }
        onNodeWithTag("sel").assertHeightIsEqualTo(32.dp).assertWidthIsEqualTo(240.dp).assertIsSelected()
        onNodeWithTag("off").assertIsNotSelected().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
        onNodeWithTag("off").performClick()
        onNodeWithTag("sel").performClick()
        waitForIdle()
        assertEquals(1, clicks)
    }

    @Test fun revealItemScrollsTheLeastDistance() = runComposeUiTest {
        lateinit var reveal: (Int) -> Unit
        var first = -1
        var offset = -1
        setBtContent {
            val state = rememberLazyListState()
            val scope = rememberCoroutineScope()
            reveal = { i -> scope.launch { state.revealItem(i) } }
            first = state.firstVisibleItemIndex
            offset = state.firstVisibleItemScrollOffset
            LazyColumn(Modifier.height(100.dp), state) { items(50) { Box(Modifier.height(20.dp)) } }
        }
        reveal(3); waitForIdle()
        assertEquals(0 to 0, first to offset, "already visible: no scroll")
        reveal(10); waitForIdle()
        assertEquals(6 to 0, first to offset, "below: item 10 ends at the bottom edge (items 6..10 shown)")
        reveal(2); waitForIdle()
        assertEquals(2 to 0, first to offset, "above: aligned to the top edge")
    }

    @Test fun fieldFrameShowsUppercaseLabelRequiredMarkAndErrorPrefix() = runComposeUiTest {
        setBtContent {
            FieldFrame("Supply voltage", Modifier.testTag("f"), hint = "ignored when there is an error", error = "Out of range", required = true) {
                FieldBox(focused = false, error = true, unit = "V") { BtText("48", Modifier.padding(horizontal = 12.dp)) }
            }
        }
        onNodeWithText("SUPPLY VOLTAGE").assertExists()
        onNodeWithText("■ Out of range").assertExists()
        onNodeWithText("ignored when there is an error").assertDoesNotExist()
        onNodeWithText(" *").assertDoesNotExist() // the mark is decoration
        onNodeWithText("V").assertExists()
    }

    @Test fun fieldFrameIsAtMost320Wide() = runComposeUiTest {
        setBtContent {
            FieldFrame("Label", Modifier.testTag("f").width(600.dp)) { Box(Modifier.height(36.dp).width(600.dp)) }
        }
        onNodeWithTag("f").assertWidthIsEqualTo(320.dp)
    }

    @Test fun disclosureTogglesWithClickAndKeys() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setBtContent {
            Disclosure(summaryModifier = Modifier.testTag("summary"), onExpandedChange = { changes += it }, summary = { open, _ ->
                BtText(if (open) "Hide details" else "Show details")
            }) { BtText("Details", Modifier.testTag("details")) }
        }
        onNodeWithTag("details").assertDoesNotExist()
        onNodeWithTag("summary").performClick(); waitForIdle()
        onNodeWithTag("details").assertExists()
        onNodeWithText("Hide details").assertExists()
        onNodeWithTag("summary").requestFocus()
        onNodeWithTag("summary").performKeyInput { pressKey(Key.Enter) }; waitForIdle()
        onNodeWithTag("summary").performKeyInput { pressKey(Key.Spacebar) }; waitForIdle()
        assertEquals(listOf(true, false, true), changes)
    }

    @Test fun controlledDisclosureFollowsItsState() = runComposeUiTest {
        var open by mutableStateOf(true)
        setBtContent {
            Disclosure(expanded = open, summaryModifier = Modifier.testTag("summary"), onExpandedChange = { }, summary = { _, _ -> BtText("Summary") }) {
                BtText("Details", Modifier.testTag("details"))
            }
        }
        onNodeWithTag("details").assertExists()
        onNodeWithTag("summary").performClick(); waitForIdle()
        onNodeWithTag("details").assertExists() // the owner did not change `expanded`
        open = false; waitForIdle()
        onNodeWithTag("details").assertDoesNotExist()
    }

    /** The bounding box of pixels differing from the top-left pixel, in pixels. */
    private fun inkBox(png: ByteArray): IntArray? {
        val bmp = Bitmap.makeFromImage(Image.makeFromEncoded(png))
        val bg = bmp.getColor(0, 0)
        var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
        for (y in 0 until bmp.height) for (x in 0 until bmp.width) if (bmp.getColor(x, y) != bg) {
            x0 = minOf(x0, x); y0 = minOf(y0, y); x1 = maxOf(x1, x); y1 = maxOf(y1, y)
        }
        return if (x1 < 0) null else intArrayOf(x0, y0, x1 - x0 + 1, y1 - y0 + 1)
    }

    @Test fun caretInkIsAbout10By6() {
        val r = BtRenderer.render(40, dark = true, scale = 2) { Box(Modifier.padding(10.dp)) { Caret() } }
        val ink = assertNotNull(inkBox(r.png))
        val w = ink[2] / 2f
        val h = ink[3] / 2f
        assertTrue(w in 9.5f..11.5f, "caret ink width $w")
        assertTrue(h in 5.5f..7.5f, "caret ink height $h")
    }

    @Test fun selectionMarkDrawsASignalEdge() {
        val r = BtRenderer.render(40, dark = true, scale = 1) { Box(Modifier.size(40.dp, 20.dp).btSelectionMark(true)) }
        val bmp = Bitmap.makeFromImage(Image.makeFromEncoded(r.png))
        assertEquals(bmp.getColor(0, 10), bmp.getColor(1, 10))
        assertFalse(bmp.getColor(1, 10) == bmp.getColor(2, 10), "2px edge, then signal-soft")
        assertEquals(bmp.getColor(2, 10), bmp.getColor(39, 10))
    }

    @Test fun glyphLineHeightEqualsItsSize() = runComposeUiTest {
        setBtContent { Glyph(BtGlyphs.NOMINAL, Modifier.testTag("g"), fontSize = androidx.compose.ui.unit.TextUnit(14f, androidx.compose.ui.unit.TextUnitType.Sp)) }
        onNodeWithTag("g").assertHeightIsEqualTo(14.dp)
    }

    @Test fun probesReportBoxesInCompositionOrder() {
        val r = BtRenderer.render(200, dark = false, scale = 2) {
            Column(Modifier.padding(8.dp)) {
                Box(Modifier.btProbe("a").size(30.dp, 10.dp))
                Box(Modifier.btProbe("b").size(20.dp, 12.dp))
                Box(Modifier.btProbe("a").size(10.dp, 4.dp))
            }
        }
        assertEquals(
            listOf(
                ProbeBox("a", 0, 8f, 8f, 30f, 10f),
                ProbeBox("b", 0, 8f, 18f, 20f, 12f),
                ProbeBox("a", 1, 8f, 30f, 10f, 4f),
            ),
            r.boxes,
        )
        assertEquals(42, r.heightDp)
    }
}
