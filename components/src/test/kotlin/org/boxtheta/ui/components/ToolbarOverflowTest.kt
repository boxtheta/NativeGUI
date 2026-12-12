package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ToolbarOverflowTest {
    private val movable = listOf("Alpha action", "Beta action", "Gamma action")

    /** Find (stays: no menu form) | Alpha Beta Gamma (menu forms; Beta's disabled) — Keep (stays). */
    @androidx.compose.runtime.Composable
    private fun ToolbarScope.controls(log: MutableList<String>) {
        Button("Find", { log += "find" }, Modifier.testTag("find"))
        Separator()
        Button("Alpha action", { log += "alpha" }, Modifier.overflowMenuItem("Alpha action") { log += "alpha" }.testTag("alpha"))
        Button("Beta action", { log += "beta" }, Modifier.overflowMenuItem("Beta action", enabled = false) { log += "beta" }.testTag("beta"))
        Button("Gamma action", { log += "gamma" }, Modifier.overflowMenuItem("Gamma action") { log += "gamma" }.testTag("gamma"))
        Spacer()
        Button("Keep", { log += "keep" }, Modifier.testTag("keep"))
    }

    private class Scene {
        var width by mutableStateOf(1000.dp)
        val log = mutableListOf<String>()
    }

    private fun ComposeUiTest.toolbar(width: Dp, overflow: ToolbarOverflow = ToolbarOverflow.Menu): Scene {
        val s = Scene().also { it.width = width }
        setBtContent {
            Box(Modifier.requiredWidth(s.width)) {
                Toolbar("Actions", Modifier.testTag("toolbar"), overflow = overflow) { controls(s.log) }
            }
        }
        waitForIdle()
        return s
    }

    private fun ComposeUiTest.more() = onNode(hasText(ToolbarSpec.MORE_LABEL) and hasClickAction())
    private fun ComposeUiTest.row(label: String) = onNode(hasText(label) and hasAnyAncestor(isPopup()))
    private fun ComposeUiTest.shown(): List<String> =
        movable.filter { l -> runCatching { onNode(hasTestTag(l.substringBefore(' ').lowercase())).assertIsDisplayed() }.isSuccess }

    @Test fun withRoomMenuRendersExactlyAsNone() {
        val none = BtRenderer.render(1000, dark = false, scale = 1) { Toolbar("Actions") { controls(mutableListOf()) } }
        val explicit = BtRenderer.render(1000, dark = false, scale = 1) { Toolbar("Actions", overflow = ToolbarOverflow.None) { controls(mutableListOf()) } }
        val menu = BtRenderer.render(1000, dark = false, scale = 1) { Toolbar("Actions", overflow = ToolbarOverflow.Menu) { controls(mutableListOf()) } }
        assertContentEquals(none.png, explicit.png)
        assertContentEquals(none.png, menu.png)
    }

    @Test fun theDefaultWrapsAndHasNoMoreMenu() = runComposeUiTest {
        toolbar(300.dp, ToolbarOverflow.None)
        more().assertDoesNotExist()
        listOf("find", "alpha", "beta", "gamma", "keep").forEach { onNode(hasTestTag(it)).assertIsDisplayed() }
    }

    @Test fun controlsMoveFromTheEndAndComeBack() = runComposeUiTest {
        val s = toolbar(1000.dp)
        more().assertIsNotDisplayed()
        assertEquals(movable, shown())
        // Widths as laid out with room; the row is the controls plus space-2 gaps inside space-4 padding.
        fun w(tag: String) = onNode(hasTestTag(tag)).getBoundsInRoot().let { it.right - it.left }
        val gap = 8.dp
        val sep = 9.dp // 1 px rule and space-1 either side
        s.width = 300.dp
        waitForIdle()
        val moreWidth = more().getBoundsInRoot().let { it.right - it.left }
        // Exactly room for everything but Gamma, with More: Find, sep, Alpha, Beta, Spacer, Keep, More.
        val fitsWithoutGamma = 32.dp + w("find") + sep + moreWidth + gap * 6 + w("keep")
        s.width = 1000.dp
        waitForIdle()
        val alpha = w("alpha")
        val beta = w("beta")
        s.width = fitsWithoutGamma + alpha + beta
        waitForIdle()
        assertEquals(listOf("Alpha action", "Beta action"), shown(), "at ${s.width}: Gamma moves first")
        more().assertIsDisplayed()
        s.width = fitsWithoutGamma + alpha + beta - 1.dp
        waitForIdle()
        assertEquals(listOf("Alpha action"), shown(), "then Beta")
        s.width = 300.dp
        waitForIdle()
        assertEquals(emptyList(), shown(), "then Alpha")
        onNode(hasTestTag("find")).assertIsDisplayed() // no menu form: never moves
        onNode(hasTestTag("keep")).assertIsDisplayed()
        s.width = 1000.dp
        waitForIdle()
        assertEquals(movable, shown(), "all back with room")
        more().assertIsNotDisplayed()
    }

    @Test fun moreRowsRunTheMenuForms() = runComposeUiTest {
        val s = toolbar(300.dp)
        more().performClick()
        waitForIdle()
        movable.forEach { row(it).assertExists() }
        row("Find").assertDoesNotExist()
        row("Beta action").assertIsNotEnabled()
        row("Gamma action").performClick()
        waitForIdle()
        assertEquals(listOf("gamma"), s.log)
        row("Gamma action").assertDoesNotExist() // the menu closed
        more().assertIsFocused()
    }

    @Test fun theArrowKeysReachMoreAndSkipMovedControls() = runComposeUiTest {
        val s = toolbar(300.dp)
        onNode(hasTestTag("find")).requestFocus()
        onNode(hasTestTag("find")).performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        onNode(hasTestTag("keep")).assertIsFocused()
        onNode(hasTestTag("keep")).performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        more().assertIsFocused()
        more().performKeyInput { pressKey(Key.DirectionDown) }
        waitForIdle()
        row("Alpha action").assertIsFocused()
        row("Alpha action").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("alpha"), s.log)
    }
}
