package org.boxtheta.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.focusable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.pointer.PointerKeyboardModifiers
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performKeyPress
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.pressFromAwt
import org.boxtheta.ui.testkit.setBtContent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent as AwtKeyEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ContextMenuTest {
    private class Log {
        val selected = mutableListOf<String>()
        var closes = 0
    }

    private fun items(log: Log) = listOf(
        MenuItem.Action("new-node", "New node", onSelect = { log.selected += "item:new-node" }),
        MenuItem.Action("new-value", "New value", enabled = false),
        MenuItem.Action("rename", "Rename", shortcut = "F2"),
        MenuItem.Separator,
        MenuItem.Action("delete", "Delete", danger = true, shortcut = "Del"),
    )

    /** A focusable 180 px region wrapped by the menu, as in the preview, with a button after it. */
    private fun ComposeUiTest.region(log: Log = Log()) {
        setBtContent {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                ContextMenu(items(log), onSelect = { log.selected += it }, onClose = { log.closes++ }) {
                    Box(Modifier.fillMaxWidth().height(180.dp).testTag("region").focusable())
                }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
    }

    private fun ComposeUiTest.menu() = onNode(hasContentDescription("Context menu"))
    private fun ComposeUiTest.item(label: String) = onNode(hasText(label) and hasClickAction())
    private fun ComposeUiTest.regionNode() = onNode(hasTestTag("region"))
    private fun SemanticsNodeInteraction.press(a: Key, b: Key? = null) = performKeyInput { listOfNotNull(a, b).forEach { pressKey(it) } }

    private fun ComposeUiTest.rightClickRegion(at: Offset = Offset(120f, 40f)) {
        regionNode().performMouseInput { rightClick(at) }
        waitForIdle()
    }

    private fun ComposeUiTest.openFromKeyboard() {
        regionNode().requestFocus()
        regionNode().press(MenuKey)
        waitForIdle()
    }

    @Test fun rightClickOpensAtThePointerAndFocusesTheFirstItem() = runComposeUiTest {
        region()
        menu().assertDoesNotExist()
        rightClickRegion()
        menu().assertExists()
        item("New node").assertIsFocused()
        val bounds = menu().getBoundsInRoot()
        assertEquals(16f + 120f, bounds.left.value, 0.5f)
        assertEquals(16f + 40f, bounds.top.value, 0.5f)
    }

    @Test fun contextMenuKeyOpensUnderTheRegion() = runComposeUiTest {
        region()
        openFromKeyboard()
        menu().assertExists()
        item("New node").assertIsFocused()
        val bounds = menu().getBoundsInRoot()
        assertEquals(16f, bounds.left.value, 0.5f)
        assertEquals(16f + 180f, bounds.top.value, 0.5f)
    }

    @Test fun theMenuKeyIsKnownByTheCodeJavaSendsAndByComposesOwn() = runComposeUiTest {
        // As it comes from a window, through Compose's own conversion.
        val pressed = pressFromAwt(AwtKeyEvent.VK_CONTEXT_MENU)
        assertNotEquals(Key.Menu, pressed.key, "if they are the same one day, the library need not tell them apart")
        assertTrue(pressed.isContextMenuKey)
        assertTrue(pressFromAwt(AwtKeyEvent.VK_F10, InputEvent.SHIFT_DOWN_MASK).isContextMenuKey)
        assertFalse(pressFromAwt(AwtKeyEvent.VK_F10).isContextMenuKey)
        assertFalse(pressFromAwt(AwtKeyEvent.VK_M).isContextMenuKey)

        region()
        regionNode().requestFocus()
        regionNode().performKeyPress(pressed)
        waitForIdle()
        item("New node").assertIsFocused()
        item("New node").press(Key.Escape)
        menu().assertDoesNotExist()
        regionNode().press(Key.Menu)
        waitForIdle()
        item("New node").assertIsFocused()
    }

    @Test fun shiftF10Opens() = runComposeUiTest {
        region()
        regionNode().requestFocus()
        regionNode().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) } }
        waitForIdle()
        item("New node").assertIsFocused()
    }

    @Test fun arrowsMoveSkipDisabledItemsAndWrap() = runComposeUiTest {
        region()
        openFromKeyboard()
        item("New node").press(Key.DirectionDown)
        item("Rename").assertIsFocused() // over the disabled New value
        item("Rename").press(Key.DirectionDown)
        item("Delete").assertIsFocused() // over the separator
        item("Delete").press(Key.DirectionDown)
        item("New node").assertIsFocused() // wrapped
        item("New node").press(Key.DirectionUp)
        item("Delete").assertIsFocused()
    }

    @Test fun homeAndEndGoToTheFirstAndLastItem() = runComposeUiTest {
        region()
        openFromKeyboard()
        item("New node").press(Key.MoveEnd)
        item("Delete").assertIsFocused()
        item("Delete").press(Key.MoveHome)
        item("New node").assertIsFocused()
    }

    @Test fun enterChoosesRunsTheItemsOwnOnSelectFirstClosesAndReturnsFocus() = runComposeUiTest {
        val log = Log()
        region(log)
        openFromKeyboard()
        item("New node").press(Key.Enter)
        waitForIdle()
        assertEquals(listOf("item:new-node", "new-node"), log.selected)
        menu().assertDoesNotExist()
        assertEquals(1, log.closes)
        regionNode().assertIsFocused()
    }

    @Test fun spaceChooses() = runComposeUiTest {
        val log = Log()
        region(log)
        openFromKeyboard()
        item("New node").press(Key.DirectionDown, Key.Spacebar)
        waitForIdle()
        assertEquals(listOf("rename"), log.selected)
        menu().assertDoesNotExist()
    }

    @Test fun escClosesAndReturnsFocus() = runComposeUiTest {
        val log = Log()
        region(log)
        openFromKeyboard()
        item("New node").press(Key.Escape)
        waitForIdle()
        menu().assertDoesNotExist()
        regionNode().assertIsFocused()
        assertTrue(log.selected.isEmpty())
        assertEquals(1, log.closes)
    }

    @Test fun tabClosesAndFocusGoesBackWithoutMovingOn() = runComposeUiTest {
        region()
        openFromKeyboard()
        item("New node").press(Key.Tab)
        waitForIdle()
        menu().assertDoesNotExist()
        regionNode().assertIsFocused()
    }

    @Test fun clickOutsideCloses() = runComposeUiTest {
        val log = Log()
        region(log)
        rightClickRegion()
        menu().assertExists()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(700f, 500f)) }
        waitForIdle()
        menu().assertDoesNotExist()
        assertEquals(1, log.closes)
    }

    @Test fun clickChoosesAndADisabledItemDoesNothing() = runComposeUiTest {
        val log = Log()
        region(log)
        rightClickRegion()
        onNode(hasText("New value")).performClick()
        waitForIdle()
        assertTrue(log.selected.isEmpty())
        menu().assertExists()
        item("Delete").performClick()
        waitForIdle()
        assertEquals(listOf("delete"), log.selected)
        menu().assertDoesNotExist()
    }

    @Test fun rightClickingElsewhereReopensAtTheNewPoint() = runComposeUiTest {
        region()
        rightClickRegion(Offset(20f, 10f))
        item("New node").press(Key.Escape)
        waitForIdle()
        rightClickRegion(Offset(300f, 60f))
        assertEquals(16f + 300f, menu().getBoundsInRoot().left.value, 0.5f)
    }

    @Test fun placedByTheAppAtAPositionAndClosedThroughOnClose() = runComposeUiTest {
        var position by mutableStateOf<DpOffset?>(null)
        val log = Log()
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                ContextMenu(items(log), position = position, onClose = { log.closes++; position = null }, onSelect = { log.selected += it })
            }
        }
        menu().assertDoesNotExist()
        position = DpOffset(50.dp, 60.dp)
        waitForIdle()
        item("New node").assertIsFocused()
        assertEquals(50f, menu().getBoundsInRoot().left.value, 0.5f)
        assertEquals(60f, menu().getBoundsInRoot().top.value, 0.5f)
        item("New node").press(Key.Escape)
        waitForIdle()
        assertEquals(1, log.closes)
        menu().assertDoesNotExist()
    }

    @Test fun aChosenItemRunsAfterTheMenuHasClosedAndMayOpenItAgain() = runComposeUiTest {
        var position by mutableStateOf<DpOffset?>(DpOffset(50.dp, 60.dp))
        val told = mutableListOf<String>()
        val more = MenuItem.Action("more", "More", onSelect = { told += "item"; if (told.size < 4) position = DpOffset(200.dp, 60.dp) })
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                ContextMenu(listOf(more), position = position, onClose = { told += "close"; position = null }, onSelect = { told += "menu $it" })
            }
        }
        item("More").performClick()
        waitForIdle()
        assertEquals(listOf("close", "item", "menu more"), told)
        assertEquals(200f, menu().getBoundsInRoot().left.value, 0.5f) // it is open where the item wanted it
        item("More").press(Key.Enter)
        waitForIdle()
        assertEquals(listOf("close", "item", "menu more"), told.drop(3))
        menu().assertDoesNotExist()
    }

    @Test fun staysFourPixelsInsideTheWindow() = runComposeUiTest {
        setBtContent {
            Box(Modifier.fillMaxSize()) { ContextMenu(items(Log()), position = DpOffset(5000.dp, 5000.dp), onClose = {}) }
        }
        val root = onAllNodes(isRoot()).onFirst().getBoundsInRoot()
        val bounds = menu().getBoundsInRoot()
        assertEquals(root.right.value - 4f, bounds.right.value, 0.5f)
        assertEquals(root.bottom.value - 4f, bounds.bottom.value, 0.5f)
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun aWindowResizeCloses() = runComposeUiTest {
        var size by mutableStateOf(IntSize(1000, 800))
        val window = object : WindowInfo {
            override val isWindowFocused: Boolean get() = true
            override val keyboardModifiers: PointerKeyboardModifiers get() = PointerKeyboardModifiers(0)
            override val containerSize: IntSize get() = size
        }
        val log = Log()
        setBtContent {
            CompositionLocalProvider(LocalWindowInfo provides window) {
                Box(Modifier.fillMaxSize()) {
                    ContextMenu(items(log), onClose = { log.closes++ }, defaultPosition = DpOffset(10.dp, 10.dp)) { Box(Modifier.fillMaxSize()) }
                }
            }
        }
        menu().assertExists()
        size = IntSize(900, 800)
        waitForIdle()
        menu().assertDoesNotExist()
        assertEquals(1, log.closes)
    }

    @Test fun theWheelDoesNotScrollThePageBehindAnOpenMenu() = runComposeUiTest {
        // bundle.js closes the menu on any scroll; here the open menu's popup keeps wheel input from the page
        // behind, so nothing scrolls while it is open.
        val scroll = ScrollState(0)
        setBtContent {
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                ContextMenu(items(Log())) { Box(Modifier.fillMaxWidth().height(3000.dp).testTag("region")) }
            }
        }
        val root = onAllNodes(isRoot()).onFirst()
        root.performMouseInput { moveTo(Offset(700f, 400f)); scroll(5f) }
        waitForIdle()
        val before = scroll.value
        assertTrue(before > 0, "the wheel scrolls the page while the menu is closed")
        root.performMouseInput { rightClick(Offset(100f, 100f)) }
        waitForIdle()
        menu().assertExists()
        root.performMouseInput { moveTo(Offset(700f, 400f)); scroll(5f) }
        waitForIdle()
        assertEquals(before, scroll.value)
    }

    @Test fun labelNamesTheMenu() = runComposeUiTest {
        setBtContent { ContextMenu(items(Log()), position = DpOffset(10.dp, 10.dp), onClose = {}, label = "Row actions") }
        onNode(hasContentDescription("Row actions")).assertExists()
    }

    @Test fun openListGeometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = true, scale = 2, heightDp = 320) {
            ContextMenu(items(Log()), defaultPosition = DpOffset(136.dp, 56.dp)) { Box(Modifier.fillMaxWidth().height(182.dp)) }
        }
        fun boxes(cls: String) = r.boxes.filter { it.cls == cls }
        // reference/captures.json ContextMenu-open: the list at the pointer (136, 56), 200 × 145; items 32; F2 key cap 25.2 × 19
        val list = boxes("bt-menu-list").single()
        assertEquals(136f, list.x)
        assertEquals(56f, list.y)
        assertEquals(200f, list.w)
        assertEquals(145f, list.h)
        assertEquals(listOf(60f, 92f, 124f, 165f), boxes("bt-menu-item").map { it.y })
        assertEquals(160f, boxes("bt-menu-sep").single().y)
        assertEquals(19f, boxes("bt-kbd").first().h)
    }
}
