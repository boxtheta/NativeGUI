package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class WindowTitleBarTest {
    /** Window operations that record what the bar asked for. */
    private class FakeControls(maximized: Boolean = false, override val canMinimize: Boolean = true, override val canMaximize: Boolean = true) : WindowControls {
        var maximizedState by mutableStateOf(maximized)
        override val isMaximized: Boolean get() = maximizedState
        val calls = mutableListOf<String>()
        val moves = mutableListOf<Offset>()
        override fun minimize() { calls += "minimize" }
        override fun toggleMaximize() { calls += "toggleMaximize"; maximizedState = !maximizedState }
        override fun close() { calls += "close" }
        override fun moveStart(pointer: Offset) { calls += "moveStart"; moves += pointer }
        override fun moveTo(pointer: Offset) { moves += pointer }
        override fun moveEnd() { calls += "moveEnd" }
    }

    private fun ComposeUiTest.bar(controls: FakeControls, active: Boolean = true, menus: List<MenuBarMenu> = emptyList()) {
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Column(Modifier.width(800.dp)) {
                    Button("Before", {}, Modifier.testTag("before"))
                    WindowTitleBar(
                        "Frame test",
                        controls,
                        Modifier.testTag("bar"),
                        active = active,
                        menuBar = if (menus.isEmpty()) null else ({ MenuBar(menus, rememberMenuBarState()) }),
                    )
                    Button("After", {}, Modifier.testTag("after"))
                }
            }
        }
    }

    private fun ComposeUiTest.button(name: String) = onNode(hasContentDescription(name) and hasClickAction())

    /** A point in the bar's free area: right of the title, left of the buttons. */
    private val free = Offset(500f, 18f)

    @Test fun theButtonsCallTheirOperationsAndAreNamed() = runComposeUiTest {
        val c = FakeControls()
        bar(c)
        button(WindowText.MINIMIZE).performClick()
        button(WindowText.MAXIMIZE).performClick()
        waitForIdle()
        button(WindowText.RESTORE).assertExists() // the maximise button now restores
        button(WindowText.MAXIMIZE).assertDoesNotExist()
        button(WindowText.RESTORE).performClick()
        button(WindowText.CLOSE).performClick()
        waitForIdle()
        assertEquals(listOf("minimize", "toggleMaximize", "toggleMaximize", "close"), c.calls)
        onNode(hasText("Frame test")).assertExists()
    }

    @Test fun aWindowThatCannotMinimiseOrMaximiseShowsCloseOnly() = runComposeUiTest {
        bar(FakeControls(canMinimize = false, canMaximize = false))
        button(WindowText.CLOSE).assertExists()
        button(WindowText.MINIMIZE).assertDoesNotExist()
        button(WindowText.MAXIMIZE).assertDoesNotExist()
    }

    @Test fun theButtonsAreNotTabStopsButAreButtons() = runComposeUiTest {
        bar(FakeControls())
        onNode(hasTestTag("before")).requestFocus()
        onNode(hasTestTag("before")).performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNode(hasTestTag("after")).assertIsFocused()
        for (name in listOf(WindowText.MINIMIZE, WindowText.MAXIMIZE, WindowText.CLOSE)) {
            button(name).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
        }
    }

    @Test fun aDoubleClickOnTheBarTogglesMaximiseAndASingleClickDoesNot() = runComposeUiTest {
        val c = FakeControls()
        bar(c)
        onNode(hasTestTag("bar")).performMouseInput { click(free) }
        mainClock.advanceTimeBy(1000)
        waitForIdle()
        assertTrue(c.calls.isEmpty())
        onNode(hasTestTag("bar")).performMouseInput { doubleClick(free) }
        waitForIdle()
        assertEquals(listOf("toggleMaximize"), c.calls)
    }

    @Test fun aDoubleClickOnAButtonIsNotADoubleClickOnTheBar() = runComposeUiTest {
        val c = FakeControls()
        bar(c)
        button(WindowText.MINIMIZE).performMouseInput { doubleClick() }
        waitForIdle()
        assertEquals(listOf("minimize", "minimize"), c.calls)
    }

    @Test fun aDragOnTheBarMovesTheWindow() = runComposeUiTest {
        val c = FakeControls()
        bar(c)
        onNode(hasTestTag("bar")).performMouseInput {
            moveTo(free)
            press()
            moveBy(Offset(30f, 0f))
            moveBy(Offset(30f, 10f))
            release()
        }
        waitForIdle()
        assertEquals(listOf("moveStart", "moveEnd"), c.calls)
        assertEquals(free.x, c.moves.first().x, 0.5f) // starts where the press was
        assertEquals(60f, c.moves.last().x - c.moves.first().x, 0.5f)
        assertEquals(10f, c.moves.last().y - c.moves.first().y, 0.5f)
    }

    @Test fun aSecondaryClickOpensTheWindowMenu() = runComposeUiTest {
        val c = FakeControls()
        bar(c)
        onNode(hasTestTag("bar")).performMouseInput { rightClick(free) }
        waitForIdle()
        onNode(hasText(WindowText.RESTORE) and hasClickAction()).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
        onNode(hasText(WindowText.MAXIMIZE) and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf("toggleMaximize"), c.calls)
        onNode(hasText(WindowText.MAXIMIZE) and hasClickAction()).assertDoesNotExist() // the menu closed
    }

    @Test fun anInactiveBarDrawsItsTitleInInkFaint() = runComposeUiTest {
        var active by mutableStateOf(true)
        val c = FakeControls()
        setBtContent {
            Column(Modifier.width(800.dp)) { WindowTitleBar("Frame test", c, active = active) }
        }
        // Light theme on a light ground: the darkest pixel of the title is its ink (antialiasing only lightens).
        fun darkest(): Float {
            val map = onNode(hasText("Frame test")).captureToImage().toPixelMap()
            var min = 1f
            for (x in 0 until map.width) for (y in 0 until map.height) {
                val p = map[x, y]
                min = minOf(min, 0.299f * p.red + 0.587f * p.green + 0.114f * p.blue)
            }
            return min
        }
        val activeInk = darkest()
        active = false
        waitForIdle()
        val inactiveInk = darkest()
        assertTrue(activeInk < 0.1f, "active title in ink (#000): darkest $activeInk")
        // ink-faint #646A74 has a luminance of about 0.41.
        assertTrue(inactiveInk > 0.35f, "inactive title in ink-faint: darkest $inactiveInk")
    }

    @Test fun theMenuBarSitsInTheTitleBar() = runComposeUiTest {
        val menus = listOf(MenuBarMenu("File", 'F', listOf(MenuBarItem.Action("Quit", {}))))
        bar(FakeControls(), menus = menus)
        val barBounds = onNode(hasTestTag("bar")).fetchSemanticsNode().boundsInRoot
        val file = onNode(hasText("File") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue(file.top >= barBounds.top && file.bottom <= barBounds.bottom, "File inside the bar: $file in $barBounds")
        onNode(hasText("File") and hasClickAction()).performClick()
        waitForIdle()
        onNode(hasText("Quit")).assertExists()
    }
}
