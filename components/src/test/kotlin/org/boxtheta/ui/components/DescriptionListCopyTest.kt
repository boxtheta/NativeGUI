package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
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
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtPlatform
import java.awt.datatransfer.DataFlavor
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A DescriptionList whose rows can be reached by keyboard and copied (library extension). */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class DescriptionListCopyTest {
    /** The test host is headless (no system clipboard): an in-memory one. */
    private class MemoryClipboard(var fails: Boolean = false) : Clipboard {
        var entry: ClipEntry? = null
        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) { if (fails) error("no clipboard") else entry = clipEntry }
        val text: String? get() = entry?.asAwtTransferable?.getTransferData(DataFlavor.stringFlavor) as String?
    }

    private val items = listOf(
        DescriptionItem("Path", "hw/net/ifaces/eth0/mtu", mono = true, id = "path"),
        DescriptionItem("Size", "1 MiB", mono = true, id = "size", copyText = "1048576"),
        DescriptionItem("Checksum", "reading", id = "sum", copyText = ""),
        DescriptionItem("Stored", "Inline, in segment 12", id = "stored"),
    )

    private val clipboard = MemoryClipboard()
    private val copied = mutableListOf<String>()

    /** The keys and right clicks that a list leaves to what is around it. */
    private val left = mutableListOf<Key>()

    private fun ComposeUiTest.list(layout: DescriptionListLayout = DescriptionListLayout.Rows, items: () -> List<DescriptionItem> = { this@DescriptionListCopyTest.items }) = setBtContent {
        CompositionLocalProvider(LocalClipboard provides clipboard) {
            Column(Modifier.width(500.dp).padding(16.dp).onKeyEvent { e -> if (e.type == KeyEventType.KeyDown) left += e.key; false }) {
                Button("Before", {}, Modifier.testTag("before"))
                DescriptionList(items(), Modifier.testTag("dl"), layout, copyable = true, onCopied = { copied += it.term })
                Button("After", {}, Modifier.testTag("after"))
            }
        }
    }

    private fun ComposeUiTest.row(term: String, tag: String = "dl") = onNode(hasText("$term: ", substring = true) and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.menu(term: String) = onNode(hasContentDescription(term))
    private fun ComposeUiTest.copyItem() = onNode(hasText("Copy") and hasClickAction())
    private fun ComposeUiTest.focused() = onNode(isFocused())
    private fun ComposeUiTest.press(key: Key, m0: Key? = null, m1: Key? = null) {
        val modifiers = listOfNotNull(m0, m1)
        focused().performKeyInput {
            fun go(i: Int) { if (i == modifiers.size) pressKey(key) else withKeyDown(modifiers[i]) { go(i + 1) } }
            go(0)
        }
        waitForIdle()
    }
    private val primary = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft
    private fun SemanticsNodeInteraction.actions() = fetchSemanticsNode().config.getOrNull(SemanticsActions.CustomActions).orEmpty()

    @Test fun byDefaultTheListIsStaticAndACopyableOneAtRestDrawsTheSame() = runComposeUiTest {
        setBtContent { DescriptionList(items, Modifier.testTag("dl")) }
        onAllNodes(isFocusable()).assertCountEquals(0)
        assertEquals(emptyList(), row("Path").actions())
        assertNull(onNodeWithTag("dl").fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo))
        for (layout in DescriptionListLayout.entries) for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val static = BtRenderer.render(400, dark, scale) { DescriptionList(items, layout = layout) }
            val copyable = BtRenderer.render(400, dark, scale) { DescriptionList(items, layout = layout, copyable = true) }
            assertContentEquals(static.png, copyable.png, "$layout dark=$dark scale=$scale")
        }
    }

    @Test fun theListIsOneTabStopOnTheRowThatHadTheFocusLast() = runComposeUiTest {
        list()
        onNodeWithTag("before").requestFocus()
        press(Key.Tab)
        row("Path").assertIsFocused()
        press(Key.DirectionDown)
        row("Size").assertIsFocused()
        press(Key.Tab)
        onNodeWithTag("after").assertIsFocused()
        press(Key.Tab, Key.ShiftLeft)
        row("Size").assertIsFocused()
        press(Key.Tab, Key.ShiftLeft)
        onNodeWithTag("before").assertIsFocused()
    }

    @Test fun theArrowsHomeAndEndMoveAmongTheRowsInBothLayouts() = runComposeUiTest {
        for (layout in DescriptionListLayout.entries) {
            left.clear()
            list(layout)
            row("Path").requestFocus()
            press(Key.DirectionUp)
            row("Path").assertIsFocused() // it does not wrap
            press(Key.DirectionDown)
            press(Key.DirectionDown)
            row("Checksum").assertIsFocused() // nothing to copy, and reached all the same
            press(Key.MoveEnd)
            row("Stored").assertIsFocused()
            press(Key.DirectionDown)
            row("Stored").assertIsFocused()
            press(Key.MoveHome)
            row("Path").assertIsFocused()
            assertEquals(emptyList(), left, "$layout")
            // A term and its value are one row: there is nothing to the side of it.
            press(Key.DirectionRight)
            press(Key.DirectionLeft)
            row("Path").assertIsFocused()
            assertEquals(listOf(Key.DirectionRight, Key.DirectionLeft), left, "left to the parent, $layout")
        }
    }

    @Test fun listsBesideOneAnotherAreATabStopEach() = runComposeUiTest {
        setBtContent {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                DescriptionList(items, Modifier.width(200.dp).testTag("a"), copyable = true)
                DescriptionList(items, Modifier.width(200.dp).testTag("b"), copyable = true)
            }
        }
        row("Path", "a").requestFocus()
        press(Key.MoveEnd)
        press(Key.DirectionDown)
        row("Stored", "a").assertIsFocused()
        press(Key.Tab)
        row("Path", "b").assertIsFocused()
        press(Key.DirectionUp)
        row("Path", "b").assertIsFocused()
        press(Key.Tab, Key.ShiftLeft)
        row("Stored", "a").assertIsFocused()
    }

    @Test fun theShortcutCopiesTheFocusedRowsValue() = runComposeUiTest {
        list()
        row("Path").requestFocus()
        press(Key.C, primary)
        assertEquals("hw/net/ifaces/eth0/mtu", clipboard.text)
        press(Key.DirectionDown)
        press(Key.C, primary)
        assertEquals("1048576", clipboard.text, "copyText, not what is shown")
        assertEquals(listOf("Path", "Size"), copied)
        assertEquals(emptyList(), left.filter { it == Key.C })
        // Another shortcut with the same letter is the application's.
        press(Key.C, primary, Key.ShiftLeft)
        assertEquals(listOf(Key.C), left.filter { it == Key.C })
        assertEquals(2, copied.size)
    }

    @Test fun aRowWithNothingToCopyLeavesTheKeysToTheParent() = runComposeUiTest {
        list()
        row("Path").requestFocus()
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        row("Checksum").assertIsFocused()
        left.clear()
        press(Key.C, primary)
        press(MenuKey)
        press(Key.F10, Key.ShiftLeft)
        assertEquals(listOf(Key.C, MenuKey, Key.F10), left.filter { it != primary && it != Key.ShiftLeft })
        row("Checksum").performMouseInput { rightClick() }
        waitForIdle()
        copyItem().assertDoesNotExist()
        assertEquals(emptyList(), row("Checksum").actions())
        assertNull(clipboard.entry)
        assertEquals(emptyList(), copied)
    }

    @Test fun anEmptyDescriptionIsNothingToCopyAndCopyFollowsTheDescription() = runComposeUiTest {
        list { listOf(DescriptionItem("Empty", ""), items[0].copy(description = "sw/net")) }
        assertEquals(emptyList(), row("Empty").actions())
        row("Empty").requestFocus()
        press(Key.DirectionDown)
        press(Key.C, primary)
        assertEquals("sw/net", clipboard.text)
    }

    @Test fun theMenuKeysOpenCopyUnderTheRowAndTheFocusComesBack() = runComposeUiTest {
        list()
        row("Path").requestFocus()
        press(Key.DirectionDown)
        val r = row("Size").getBoundsInRoot()
        press(MenuKey)
        copyItem().assertIsFocused()
        val m = menu("Size").getBoundsInRoot()
        assertEquals(r.left.value, m.left.value, 0.5f)
        assertEquals(r.bottom.value, m.top.value, 0.5f)
        copyItem().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        copyItem().assertDoesNotExist()
        row("Size").assertIsFocused()
        assertNull(clipboard.entry)
        press(Key.F10, Key.ShiftLeft)
        copyItem().assertIsFocused()
        copyItem().performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals("1048576", clipboard.text)
        assertEquals(listOf("Size"), copied)
        copyItem().assertDoesNotExist()
        row("Size").assertIsFocused()
    }

    @Test fun aRightClickOpensCopyAtThePointerForThatRow() = runComposeUiTest {
        list()
        val r = row("Stored").getBoundsInRoot()
        row("Stored").performMouseInput { rightClick(Offset(60f, 12f)) }
        waitForIdle()
        val m = menu("Stored").getBoundsInRoot()
        assertEquals(r.left.value + 60f, m.left.value, 0.5f)
        assertEquals(r.top.value + 12f, m.top.value, 0.5f)
        copyItem().performClick()
        waitForIdle()
        assertEquals("Inline, in segment 12", clipboard.text)
        copyItem().assertDoesNotExist()
        row("Stored").assertIsFocused()
    }

    @Test fun assistiveTechnologyHearsOneRowWithItsPlaceAndCanCopyIt() = runComposeUiTest {
        list()
        onNodeWithTag("dl").fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].let {
            assertEquals(4 to 1, it.rowCount to it.columnCount)
        }
        val size = row("Size")
        val config = size.fetchSemanticsNode().config
        assertEquals(listOf("Size: 1 MiB"), config[SemanticsProperties.Text].map { it.text })
        assertEquals(1, config[SemanticsProperties.CollectionItemInfo].rowIndex)
        val copy = size.actions().single()
        assertEquals("Copy", copy.label)
        runOnIdle { assertTrue(copy.action()) }
        waitForIdle()
        assertEquals("1048576", clipboard.text)
        assertEquals(listOf("Size"), copied)
    }

    @Test fun aClipboardThatRefusesIsNotToldAsCopied() = runComposeUiTest {
        clipboard.fails = true
        list()
        row("Path").requestFocus()
        press(Key.C, primary)
        assertEquals(emptyList(), copied)
    }

    /** The colour 3 px under the row's right end, where the focus ring's outer band is. */
    private fun ComposeUiTest.under(term: String): Color {
        val root = onNodeWithTag("page").fetchSemanticsNode().boundsInRoot
        val r = row(term).fetchSemanticsNode().boundsInRoot
        return onNodeWithTag("page").captureToImage().toPixelMap()[(r.right - root.left).toInt() - 10, (r.bottom - root.top).toInt() + 3]
    }

    @Test fun theRingShowsOnTheFocusedRowAfterAClickTooAndWhileItsMenuIsOpen() = runComposeUiTest {
        val l = BtColorTokens.light
        setBtContent {
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                Box(Modifier.testTag("page").padding(16.dp).width(400.dp)) { DescriptionList(items, Modifier.testTag("dl"), copyable = true) }
            }
        }
        assertEquals(l.surface, under("Size"))
        row("Size").performMouseInput { click() }
        waitForIdle()
        row("Size").assertIsFocused()
        assertEquals(l.signal, under("Size"))
        press(Key.C, primary)
        assertEquals("1048576", clipboard.text)
        press(Key.DirectionUp)
        assertEquals(l.surface, under("Size"))
        assertEquals(l.signal, under("Path"))
        press(MenuKey)
        copyItem().assertIsFocused()
        assertEquals(l.signal, under("Path"))
    }

    @Test fun theFocusStaysOnItsRowWhenOthersComeAndGoAboveIt() = runComposeUiTest {
        var shown by mutableStateOf(items)
        list { shown }
        row("Size").performMouseInput { click() }
        waitForIdle()
        shown = listOf(DescriptionItem("Type", "u32", id = "type")) + items
        waitForIdle()
        row("Size").assertIsFocused()
        press(Key.DirectionDown)
        row("Checksum").assertIsFocused()
        shown = items.drop(2)
        waitForIdle()
        row("Checksum").assertIsFocused()
        press(Key.DirectionUp)
        row("Checksum").assertIsFocused() // the first row now
        press(Key.DirectionDown)
        row("Stored").assertIsFocused()
    }

    @Test fun aRowThatIsGoneLeavesTheListReachable() = runComposeUiTest {
        var shown by mutableStateOf(items)
        list { shown }
        row("Path").requestFocus()
        press(Key.MoveEnd)
        shown = items.take(2)
        waitForIdle()
        onNodeWithTag("before").requestFocus()
        press(Key.Tab)
        row("Path").assertIsFocused()
        press(Key.DirectionDown)
        row("Size").assertIsFocused()
    }

    @Test fun theFocusedRowIsScrolledIntoView() = runComposeUiTest {
        setBtContent {
            Box(Modifier.width(300.dp).height(120.dp).testTag("view").verticalScroll(rememberScrollState())) {
                DescriptionList(List(20) { DescriptionItem("Term $it", "value $it") }, Modifier.testTag("dl"), copyable = true)
            }
        }
        fun assertShown(term: String) {
            val view = onNodeWithTag("view").fetchSemanticsNode().boundsInRoot
            val r = row(term).fetchSemanticsNode().let { it.positionInRoot.y..it.positionInRoot.y + it.size.height }
            assertTrue(r.start >= view.top - 0.5f && r.endInclusive <= view.bottom + 0.5f, "$term at $r in $view")
        }
        row("Term 0").requestFocus()
        press(Key.MoveEnd)
        row("Term 19").assertIsFocused()
        assertShown("Term 19")
        press(Key.MoveHome)
        assertShown("Term 0")
        repeat(6) { press(Key.DirectionDown) }
        row("Term 6").assertIsFocused()
        assertShown("Term 6")
    }

    /** Ids are to be different; the list must not lose rows where they are not. */
    @Test fun rowsWithTheSameIdAreStillRowsOfTheirOwn() = runComposeUiTest {
        list { listOf("x", "a", "a", "b").mapIndexed { i, id -> DescriptionItem("T$i", "v$i", id = id) } }
        onNodeWithTag("before").requestFocus()
        press(Key.Tab)
        for (i in 0..3) {
            row("T$i").assertIsFocused()
            if (i < 3) press(Key.DirectionDown)
        }
        press(Key.Tab)
        onNodeWithTag("after").assertIsFocused()
    }
}
