package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** HexEditor in a narrow dialog (alpha.3): the compact toolbar, the mode without Insert, the inspector's fields, a status bar of two lines. */
@OptIn(ExperimentalTestApi::class)
class HexCompactTest {
    private fun ComposeUiTest.show(
        h: HexHost,
        toolbar: HexEditorToolbar,
        width: Int = 520,
        resizable: Boolean = true,
        inspector: HexInspectorFields = HexInspectorFields.All,
    ) = setBtContent {
        CompositionLocalProvider(LocalClipboard provides h.clipboard) {
            Column {
                HexEditor(h.state, Modifier.width(width.dp), toolbar = toolbar, resizable = resizable, inspector = inspector)
            }
        }
    }

    private fun ComposeUiTest.heightOf(description: String): Float =
        onNode(hasContentDescription(description)).fetchSemanticsNode().boundsInRoot.height

    private fun ComposeUiTest.statusTexts(): List<String> =
        onAllNodes(hasAnyAncestor(hasContentDescription("Hex editor status")))
            .fetchSemanticsNodes().flatMap { it.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { t -> t.text } }

    @Test fun theCompactToolbarIsOneRowAt520WhereTheFullOneWraps() = runComposeUiTest {
        val h = HexHost(ByteArray(64) { it.toByte() })
        show(h, HexEditorToolbar.Compact)
        // One row of md controls: 36 + 2 × space-2 + the 1 px rule.
        assertEquals(53f, heightOf("Hex editor tools"), 0.5f)
        onNodeWithText("More").assertExists()
        onNode(hasContentDescription("Go to offset")).assertDoesNotExist()
        show(HexHost(ByteArray(64)), HexEditorToolbar.Full)
        assertTrue(heightOf("Hex editor tools") > 60f, "the full toolbar wraps at 520: ${heightOf("Hex editor tools")}")
    }

    @Test fun moreOpensGoToAndFindInTheSearchBar() = runComposeUiTest {
        val h = HexHost(ByteArray(64) { it.toByte() })
        show(h, HexEditorToolbar.Compact)
        onNodeWithText("More").performClick()
        waitForIdle()
        onNodeWithText("Find…").performClick()
        waitForIdle()
        onNode(hasSetTextAction() and hasContentDescription("Find bytes or text", substring = true)).assertIsFocused()
        typeInto("0A 0B")
        key(Key.Enter)
        assertEquals(10..11, h.view.selection)
        key(Key.Escape)
        onNode(hasSetTextAction() and hasContentDescription("Find bytes or text", substring = true)).assertDoesNotExist()
        onNodeWithText("More").performClick()
        waitForIdle()
        onNodeWithText("Go to offset…").performClick()
        waitForIdle()
        onNode(hasSetTextAction() and hasContentDescription("Go to offset", substring = true)).assertIsFocused()
    }

    @Test fun theShortcutsStillOpenGoToAndFindInACompactToolbar() = runComposeUiTest {
        val h = HexHost(ByteArray(64) { it.toByte() })
        show(h, HexEditorToolbar.Compact)
        focusHex()
        key(Key.G, primaryKey)
        onNode(hasSetTextAction() and hasContentDescription("Go to offset", substring = true)).assertIsFocused()
        typeInto("0x20")
        key(Key.Enter)
        assertEquals(0x20, h.view.cursor)
        hexBody().assertIsFocused()
        key(Key.F, primaryKey)
        onNode(hasSetTextAction() and hasContentDescription("Find bytes or text", substring = true)).assertIsFocused()
    }

    @Test fun cmdOrCtrlITogglesTheModeWithoutAnInsertKey() = runComposeUiTest {
        val h = HexHost(ByteArray(8))
        show(h, HexEditorToolbar.None)
        focusHex()
        key(Key.I, primaryKey)
        assertEquals(HexMode.Insert, h.state.mode)
        typeKeys("ab")
        assertEquals(9, h.bytes.size, "insert mode inserts")
        key(Key.I, primaryKey)
        assertEquals(HexMode.Overwrite, h.state.mode)
    }

    @Test fun theStatusBarsModeIsAControlThatTogglesIt() = runComposeUiTest {
        val h = HexHost(ByteArray(8))
        show(h, HexEditorToolbar.None)
        val mode = onNode(hasText("overwrite") and hasClickAction())
        mode.performClick()
        waitForIdle()
        assertEquals(HexMode.Insert, h.view.mode)
        onNode(hasText("insert") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(HexMode.Overwrite, h.view.mode)
        // Not a Tab stop: Tab from the text column leaves the editor as before.
        // A fixed size has no insert mode: the mode is shown, not a control.
        show(HexHost(ByteArray(8)), HexEditorToolbar.None, resizable = false)
        onNodeWithText("overwrite").assertExists()
        onNode(hasText("overwrite") and hasClickAction()).assertDoesNotExist()
    }

    @Test fun theModeIsSettableThroughTheStateAndTheInitialOne() = runComposeUiTest {
        var state: HexEditorState? = null
        setBtContent {
            state = rememberHexEditorState(ByteArray(4), mode = HexMode.Insert)
            HexEditor(state!!, Modifier.width(520.dp), toolbar = HexEditorToolbar.None)
        }
        waitForIdle()
        assertEquals(HexMode.Insert, state!!.mode)
        onNode(hasText("insert") and hasClickAction()).assertExists()
        state!!.mode = HexMode.Overwrite
        waitForIdle()
        onNode(hasText("overwrite") and hasClickAction()).assertExists()
    }

    @Test fun theInspectorShowsTheChosenNumbersOnly() = runComposeUiTest {
        val h = HexHost(ByteArray(16) { (it + 1).toByte() })
        show(h, HexEditorToolbar.None, width = 1000, inspector = HexInspectorFields.of(HexNumberType.U32, HexNumberType.I32))
        val texts = statusTexts()
        assertTrue("u32" in texts && "i32" in texts, "$texts")
        assertTrue(listOf("u8", "i8", "u16", "f32", "u64", "f64").none { it in texts }, "$texts")
        assertTrue("little-endian" in texts)
        show(HexHost(ByteArray(16)), HexEditorToolbar.None, width = 1000, inspector = HexInspectorFields.None)
        val none = statusTexts()
        assertTrue(listOf("u8", "u32", "little-endian").none { it in none }, "$none")
        assertTrue("Offset" in none)
    }

    @Test fun theStatusBarTakesAtMostTwoLinesAt520AndDropsTheWideValuesFirst() = runComposeUiTest {
        val h = HexHost(ByteArray(64) { (it * 37).toByte() })
        h.view.select(0..7)
        show(h, HexEditorToolbar.Compact)
        // Two lines: space-1 + 1 px rule + 20 + space-1 + 20 + space-1.
        assertTrue(heightOf("Hex editor status") <= 53.5f, "status ${heightOf("Hex editor status")}")
        val texts = statusTexts()
        // The 32-bit unsigned value and the byte order stay longest (a registry DWORD is a u32).
        assertTrue(listOf("Offset", "Selection", "Size", "u32", "little-endian").all { it in texts }, "$texts")
        assertTrue("f64" !in texts && "i64" !in texts, "$texts")
        // Wide enough, nothing is left out.
        show(HexHost(ByteArray(64)).also { it.view.select(0..7) }, HexEditorToolbar.Compact, width = 1400)
        val all = statusTexts()
        assertTrue(HexNumberType.entries.all { it.label in all }, "$all")
    }

    @Test fun theStatusBarHasOneSemanticsGroup() = runComposeUiTest {
        val h = HexHost(ByteArray(64))
        h.view.select(0..7)
        show(h, HexEditorToolbar.Compact)
        assertEquals(1, onAllNodes(hasContentDescription("Hex editor status")).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodesWithText("Offset").fetchSemanticsNodes().size)
    }

    @Test fun theBooleanFormsDrawAsFullAndNone() {
        for (dark in listOf(false, true)) {
            fun render(full: Boolean?, toolbar: HexEditorToolbar?) = BtRenderer.render(1000, dark, 1) {
                val s = HexFixtures.referenceState()
                when {
                    full != null -> HexEditor(s, Modifier.width(900.dp), toolbar = full)
                    toolbar != null -> HexEditor(s, Modifier.width(900.dp), toolbar = toolbar)
                    else -> HexEditor(s, Modifier.width(900.dp))
                }
            }.png
            assertContentEquals(render(null, null), render(true, null))
            assertContentEquals(render(null, HexEditorToolbar.Full), render(true, null))
            assertContentEquals(render(false, null), render(null, HexEditorToolbar.None))
        }
    }
}
