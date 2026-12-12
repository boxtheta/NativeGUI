package org.boxtheta.ui.editors

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtStroke
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every pointer action of editors/README.md, "Hex editor", "Pointer", and the semantics. */
@OptIn(ExperimentalTestApi::class)
class HexPointerTest {
    private var geo: HexGeometry? = null

    private fun ComposeUiTest.show(h: HexHost, regions: List<HexRegion> = emptyList(), statusBar: Boolean = false) {
        setBtContent {
            val m = rememberTextMeasurer()
            val d = LocalDensity.current
            val style = Bt.type.code
            geo = with(d) {
                HexGeometry(
                    m.measure("0".repeat(64), style).size.width / 64f, style.lineHeight.toPx(), HexEditorSpec.BodyPaddingH.toPx(),
                    HexEditorSpec.BodyPaddingV.toPx(), HexEditorSpec.ColumnGap.toPx(), BtStroke.strokeHairline.toPx(), 16,
                )
            }
            CompositionLocalProvider(LocalClipboard provides h.clipboard) {
                HexEditor(h.state, Modifier.width(900.dp), toolbar = false, statusBar = statusBar, regions = regions, maxVisibleRows = 4)
            }
        }
        waitForIdle()
    }

    /** The centre of byte [o]'s cell in the hex (or text) column, in body px. */
    private fun at(o: Int, text: Boolean = false): Offset {
        val g = geo!!
        val i = o % 16
        val x = if (text) g.charX(i) + g.cw / 2 else g.cellX(i) + g.cw
        return Offset(x, g.padV + (o / 16) * g.rowPx + g.rowPx / 2)
    }

    @Test fun clickPlacesTheCursorAndFocuses() = runComposeUiTest {
        val h = HexHost(ByteArray(64) { it.toByte() })
        show(h)
        hexBody().performMouseInput { click(at(18)) }
        waitForIdle()
        assertEquals(18, h.view.cursor)
        assertEquals(HexColumn.Hex, h.view.column)
        hexBody().assertIsFocused()
        hexBody().performMouseInput { click(at(5, text = true)) }
        waitForIdle()
        assertEquals(5, h.view.cursor)
        assertEquals(HexColumn.Text, h.view.column)
    }

    @Test fun dragAndShiftClickSelect() = runComposeUiTest {
        val h = HexHost(ByteArray(64) { it.toByte() })
        show(h)
        hexBody().performMouseInput {
            moveTo(at(2)); press(); moveTo(at(9)); moveTo(at(20)); release()
        }
        waitForIdle()
        assertEquals(2..20, h.view.selection)
        hexBody().performMouseInput { click(at(4)) }
        waitForIdle()
        assertNull(h.view.selection)
        hexBody().performKeyInput { keyDown(androidx.compose.ui.input.key.Key.ShiftLeft) }
        hexBody().performMouseInput { click(at(7)) }
        hexBody().performKeyInput { keyUp(androidx.compose.ui.input.key.Key.ShiftLeft) }
        waitForIdle()
        assertEquals(4..7, h.view.selection)
    }

    @Test fun doubleClickSelectsAByteOrAWord() = runComposeUiTest {
        val h = HexHost("  hello_world!  ".toByteArray())
        show(h)
        hexBody().performMouseInput { doubleClick(at(5)) }
        waitForIdle()
        assertEquals(5..5, h.view.selection)
        hexBody().performMouseInput { doubleClick(at(5, text = true)) }
        waitForIdle()
        assertEquals(2..12, h.view.selection, "a run of letters, digits and _")
    }

    @Test fun wheelScrolls() = runComposeUiTest {
        val h = HexHost(ByteArray(4096))
        show(h)
        assertEquals(0f, h.view.scrollPx)
        hexBody().performMouseInput { scroll(3f) }
        waitForIdle()
        assertTrue(h.view.scrollPx > 0f)
        val rowNodes = onAllNodes(SemanticsMatcher("row") { it.config.getOrNull(SemanticsProperties.CollectionItemInfo) != null }).fetchSemanticsNodes()
        assertTrue(rowNodes.first().config.getOrNull(SemanticsProperties.CollectionItemInfo)!!.rowIndex > 0, "only visible rows have nodes")
    }

    @Test fun regionsShowTheirLabelOnHoverAndInTheStatusBar() = runComposeUiTest {
        val h = HexHost(ByteArray(32))
        show(h, regions = listOf(HexRegion(4..15, "Nonce", HexRegionTone.Nominal, "12-byte nonce")), statusBar = true)
        hexBody().performMouseInput { moveTo(at(6)) }
        waitForIdle()
        onAllNodesWithText("Nonce: 12-byte nonce").fetchSemanticsNodes().let { assertTrue(it.isNotEmpty(), "tooltip") }
        hexBody().performMouseInput { moveTo(at(20)) } // off the region: the tooltip closes
        waitForIdle()
        assertTrue(onAllNodesWithText("Nonce: 12-byte nonce").fetchSemanticsNodes().isEmpty())
        hexBody().performMouseInput { click(at(8)) }
        waitForIdle()
        assertTrue(onAllNodesWithText("Nonce", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), "the status bar names the region: " + onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() }.joinToString(" | "))
        assertTrue(hexBody().stateText().contains("in Nonce: 12-byte nonce"))
        assertTrue(hexBody().stateText().contains("regions: Nonce 0x00000004 to 0x0000000F"))
    }

    private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertExistsSafe() { assertExists() }

    @Test fun semanticsDescribeRowsAndTheCursor() = runComposeUiTest {
        val h = HexHost("ABCDEFGHIJKLMNOPQR".toByteArray())
        show(h)
        onNode(hasContentDescription("Row 0x00000000: 41 42 43 44 45 46 47 48 49 4A 4B 4C 4D 4E 4F 50; text ABCDEFGHIJKLMNOP")).assertExists()
        onNode(hasContentDescription("Row 0x00000010: 52 53; text RS".replace("52 53", "51 52").replace("RS", "QR"))).assertExists()
        val info = hexBody().fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)!!
        assertEquals(2, info.rowCount)
        assertEquals(16, info.columnCount)
        assertTrue(hexBody().stateText().startsWith("18 bytes; offset 0x00000000, 41, hex column"))
    }
}
