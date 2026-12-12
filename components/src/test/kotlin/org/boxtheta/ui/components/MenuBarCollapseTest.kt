package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MenuBarCollapseTest {
    private object Controls : WindowControls {
        override val isMaximized = false
        override val canMinimize = true
        override val canMaximize = true
        override fun minimize() = Unit
        override fun toggleMaximize() = Unit
        override fun close() = Unit
        override fun moveStart(pointer: Offset) = Unit
        override fun moveTo(pointer: Offset) = Unit
        override fun moveEnd() = Unit
    }

    private val labels = listOf("File", "Edit", "Selection", "View", "Go", "Run", "Terminal", "Window", "Help")

    private class Scene(val state: MenuBarState) {
        var width by mutableStateOf(1000.dp)
        val runs = mutableListOf<String>()
    }

    private fun menus(runs: MutableList<String>) = labels.map { l ->
        MenuBarMenu(l, l.first(), listOf(
            MenuBarItem.Action("$l first", { runs += "$l first" }, if (l == "File") MenuShortcut(Key.O, primary = false, ctrl = true) else null, mnemonic = 'i'),
            MenuBarItem.Action("$l second", { runs += "$l second" }, mnemonic = 'c'),
        ))
    }

    private fun ComposeUiTest.titleBar(width: Dp, collapsible: Boolean = true): Scene {
        val s = Scene(MenuBarState()).also { it.width = width }
        setBtContent {
            Column(Modifier.requiredWidth(s.width).menuBarKeys(s.state)) {
                WindowTitleBar("dma_core · registry", Controls, Modifier.testTag("bar"), menuBar = { MenuBar(menus(s.runs), s.state, collapsible = collapsible) })
                Button("Editor", { s.runs += "editor" }, Modifier.testTag("editor"))
            }
        }
        onNode(hasTestTag("editor")).requestFocus()
        waitForIdle()
        return s
    }

    private fun ComposeUiTest.title(label: String) = onNode(hasText(label) and hasClickAction())
    private fun ComposeUiTest.keys(vararg k: Any) {
        onNode(hasTestTag("editor")).performKeyInput { k.forEach { pressKey(it as Key) } }
        waitForIdle()
    }

    @Test fun withRoomTheMenusStayInline() = runComposeUiTest {
        val s = titleBar(1000.dp)
        labels.forEach { title(it).assertIsDisplayed() }
        title(MenuBarSpec.COLLAPSED_LABEL).assertDoesNotExist()
        assertFalse(s.state.isCollapsed)
    }

    @Test fun narrowFoldsTheMenusAndKeepsTheButtonsAndADragArea() = runComposeUiTest {
        val s = titleBar(480.dp)
        assertTrue(s.state.isCollapsed)
        title(MenuBarSpec.COLLAPSED_LABEL).assertIsDisplayed()
        title("File").assertDoesNotExist()
        val bar = onNode(hasTestTag("bar")).getBoundsInRoot()
        val menu = title(MenuBarSpec.COLLAPSED_LABEL).getBoundsInRoot()
        val buttons = listOf(WindowText.MINIMIZE, WindowText.MAXIMIZE, WindowText.CLOSE).map { onNode(hasContentDescription(it)).apply { assertIsDisplayed() }.getBoundsInRoot() }
        assertEquals(bar.right.value, buttons.last().right.value, 0.5f, "close sits at the bar's end")
        assertTrue(buttons.first().left - menu.right >= WindowSpec.MinDragWidth, "a drag area is left between the menus and the buttons")
    }

    @Test fun theMenusComeBackWhenTheBarWidens() = runComposeUiTest {
        val s = titleBar(480.dp)
        s.width = 1000.dp
        waitForIdle()
        assertFalse(s.state.isCollapsed)
        title("File").assertIsDisplayed()
        title(MenuBarSpec.COLLAPSED_LABEL).assertDoesNotExist()
    }

    @Test fun withoutCollapsibleNothingFolds() = runComposeUiTest {
        val s = titleBar(480.dp, collapsible = false)
        assertFalse(s.state.isCollapsed)
        title(MenuBarSpec.COLLAPSED_LABEL).assertDoesNotExist()
        title("File").assertExists()
    }

    @Test fun f10ThenArrowsAndEnterReachAnItemThroughItsSubmenu() = runComposeUiTest {
        val s = titleBar(480.dp)
        keys(Key.F10)
        assertTrue(s.state.isKeyboardActive)
        assertEquals(0, s.state.highlightedMenu)
        keys(Key.DirectionDown)
        assertEquals(0, s.state.openMenu)
        assertEquals(listOf(0), s.state.activePath)
        onNode(hasText("Edit")).assertExists() // the menus are rows of the Menu list
        keys(Key.DirectionDown, Key.DirectionRight)
        assertEquals(listOf(1, 0), s.state.activePath, "Edit's submenu open on its first item")
        keys(Key.DirectionDown, Key.Enter)
        assertEquals(listOf("Edit second"), s.runs)
        assertEquals(-1, s.state.openMenu)
    }

    @Test fun altAndAMenusMnemonicOpensThatSubmenu() = runComposeUiTest {
        val s = titleBar(480.dp)
        onNode(hasTestTag("editor")).performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.T) } }
        waitForIdle()
        assertEquals(0, s.state.openMenu)
        assertEquals(listOf(labels.indexOf("Terminal"), 0), s.state.activePath)
        keys(Key.Enter)
        assertEquals(listOf("Terminal first"), s.runs)
    }

    @Test fun shortcutsAndThePointerStillWork() = runComposeUiTest {
        val s = titleBar(480.dp)
        onNode(hasTestTag("editor")).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.O) } }
        waitForIdle()
        assertEquals(listOf("File first"), s.runs)
        title(MenuBarSpec.COLLAPSED_LABEL).performClick()
        waitForIdle()
        assertEquals(0, s.state.openMenu)
        onNode(hasText("Go") and hasClickAction()).performClick()
        waitForIdle()
        onNode(hasText("Go second") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf("File first", "Go second"), s.runs)
    }
}
