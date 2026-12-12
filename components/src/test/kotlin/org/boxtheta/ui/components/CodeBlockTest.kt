package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.asAwtTransferable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.geometry.Offset
import org.boxtheta.ui.theme.BtPlatform
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import java.awt.datatransfer.DataFlavor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class CodeBlockTest {
    /** The test host is headless (no system clipboard): an in-memory one. */
    private class MemoryClipboard : Clipboard {
        var entry: ClipEntry? = null
        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) { entry = clipEntry }
        val text: String? get() = entry?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String?
    }

    private val sample = "dma_core #(.DATA_WIDTH(64)) u_dma (\n  .clk_s(clk_s), .clk_m(clk_m), .rst_n(rst_n),\n  .irq_o(irq)\n);"
    private val copyButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button)

    private fun ComposeUiTest.block(clipboard: Clipboard, code: String = sample, lineNumbers: Boolean = true, width: Int = 968) = setBtContent {
        CompositionLocalProvider(LocalClipboard provides clipboard) {
            Column {
                CodeBlock(code, Modifier.testTag("code").width(width.dp), filename = "top.sv", language = "SystemVerilog", lineNumbers = lineNumbers)
            }
        }
    }

    private fun ComposeUiTest.scroller() = onNode(isFocusable() and hasAnyAncestor(hasTestTag("code")) and !copyButton)

    @Test fun headerShowsFileLanguageAndCopy() = runComposeUiTest {
        block(MemoryClipboard())
        onNodeWithText("top.sv").assertExists()
        onNodeWithText("SystemVerilog").assertExists() // shown uppercase, read as written
        onNode(copyButton and hasText("Copy")).assertExists()
    }

    @Test fun noHeaderWithoutFilenameOrLanguage() = runComposeUiTest {
        setBtContent { CodeBlock("make sim", Modifier.testTag("code").width(400.dp)) }
        onAllNodes(copyButton).assertCountEquals(0)
        // 1 + space-3 + one 20 px line + space-3 + 1.
        onNodeWithTag("code").assertHeightIsEqualTo(46.dp)
    }

    @Test fun copyWritesTheCodeAndSaysCopiedForOnePointSixSeconds() = runComposeUiTest {
        val clipboard = MemoryClipboard()
        mainClock.autoAdvance = false
        block(clipboard, code = "$sample\n")
        mainClock.advanceTimeByFrame()
        onNode(copyButton).performClick()
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeByFrame()
        assertEquals("$sample\n", clipboard.text, "the code exactly as given, trailing newline included")
        onNode(copyButton and hasText("Copied")).assertExists()
        mainClock.advanceTimeBy(1400)
        onNode(copyButton and hasText("Copied")).assertExists()
        mainClock.advanceTimeBy(300)
        onNode(copyButton and hasText("Copy")).assertExists()
    }

    @Test fun copyIsATabStopAndEnterCopies() = runComposeUiTest {
        val clipboard = MemoryClipboard()
        block(clipboard)
        val copy = onNode(copyButton)
        copy.requestFocus()
        copy.assertIsFocused()
        copy.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(sample, clipboard.text)
    }

    @Test fun aFailedWriteGivesNoFeedback() = runComposeUiTest {
        val failing = object : Clipboard {
            override suspend fun getClipEntry(): ClipEntry? = null
            override suspend fun setClipEntry(clipEntry: ClipEntry?) = throw IllegalStateException("no clipboard")
        }
        block(failing)
        onNode(copyButton).performClick()
        waitForIdle()
        onNode(copyButton and hasText("Copy")).assertExists()
    }

    @Test fun codeIsOneTextLinesSplitAsBundleJsSplitsThem() = runComposeUiTest {
        block(MemoryClipboard(), code = "a\n\tb\n")
        // The trailing newline adds no line; a tab is expanded to the next 8-column stop as `pre` shows it.
        onNode(hasText("a\n        b")).assertExists()
        // Line numbers are not part of the code's text (user-select: none, not read).
        onAllNodes(hasText("1") and hasAnyAncestor(hasTestTag("code"))).assertCountEquals(0)
        // Header 37 + space-3 + 2 lines × 20 + space-3 + 2 borders.
        onNodeWithTag("code").assertHeightIsEqualTo(103.dp)
    }

    @Test fun lineNumbersShiftTheCodeByThreeChPlusSpaceThree() = runComposeUiTest {
        setBtContent {
            Column {
                CodeBlock("x = 1", Modifier.width(400.dp).testTag("plain"))
                CodeBlock("x = 1", Modifier.width(400.dp).testTag("numbered"), lineNumbers = true)
            }
        }
        val plain = onNode(hasText("x = 1") and hasAnyAncestor(hasTestTag("plain"))).fetchSemanticsNode().boundsInRoot.left
        val numbered = onNode(hasText("x = 1") and hasAnyAncestor(hasTestTag("numbered"))).fetchSemanticsNode().boundsInRoot.left
        // 3ch of JetBrains Mono 13 px (3 × 7.8) + 12, laid out on whole pixels.
        assertTrue(numbered - plain in 35f..36f, "shift ${numbered - plain}")
    }

    @Test fun codeThatFitsIsNotATabStop() = runComposeUiTest {
        block(MemoryClipboard())
        onAllNodes(isFocusable() and hasAnyAncestor(hasTestTag("code"))).assertCountEquals(1) // Copy only
    }

    @Test fun overflowingCodeIsATabStopAndArrowsScrollIt() = runComposeUiTest {
        val long = "assign wide = {" + (0 until 60).joinToString(", ") { "bus[$it]" } + "};"
        block(MemoryClipboard(), code = long, width = 400)
        val copy = onNode(copyButton)
        copy.requestFocus()
        copy.performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        val pre = scroller()
        pre.assertIsFocused()
        val text = onNode(hasText(long))
        val x0 = text.fetchSemanticsNode().boundsInRoot.left
        pre.performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        assertEquals(x0 - 40f, text.fetchSemanticsNode().boundsInRoot.left, 0.5f, "Right scrolls by 40 px")
        pre.performKeyInput { pressKey(Key.DirectionRight); pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertEquals(x0 - 40f, text.fetchSemanticsNode().boundsInRoot.left, 0.5f, "Left scrolls back")
        pre.performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        pre.assertIsNotFocused()
    }

    @Test fun codeIsSelectableAndCopiesWithTheShortcut() = runComposeUiTest {
        val clipboard = MemoryClipboard()
        block(clipboard)
        val text = onNode(hasText(sample))
        // Double-click selects the word under the pointer; the platform shortcut copies the selection.
        text.performMouseInput { doubleClick(Offset(4f, 10f)) }
        waitForIdle()
        text.performKeyInput { withKeyDown(if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft) { pressKey(Key.C) } }
        waitForIdle()
        assertEquals("dma_core", clipboard.text)
    }
}
