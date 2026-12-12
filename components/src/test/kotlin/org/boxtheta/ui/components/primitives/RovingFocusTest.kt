package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RovingFocusTest {
    /** before | item0 item1 (item2 disabled) item3 | after */
    @Composable
    private fun Fixture(
        orientation: RovingOrientation = RovingOrientation.Horizontal,
        wrap: Boolean = false,
        selectOnMove: Boolean = false,
        onSelect: (Int) -> Unit = {},
    ) {
        val state = rememberRovingFocusState()
        Column {
            Box(Modifier.size(10.dp).testTag("before").focusable())
            val group = Modifier.rovingFocusGroup(state, 4, orientation, wrap, isEnabled = { it != 2 }, selectOnMove = selectOnMove, onSelect = onSelect)
            val items: @Composable () -> Unit = {
                repeat(4) { i -> Box(Modifier.size(10.dp).testTag("item$i").rovingFocusItem(state, i).focusable(enabled = i != 2)) }
            }
            if (orientation == RovingOrientation.Horizontal) Row(group) { items() } else Column(group) { items() }
            Box(Modifier.size(10.dp).testTag("after").focusable())
        }
    }

    private fun ComposeUiTest.press(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun groupIsOneTabStop() = runComposeUiTest {
        setBtContent { Fixture() }
        onNodeWithTag("before").requestFocus()
        press("before", Key.Tab)
        onNodeWithTag("item0").assertIsFocused()
        press("item0", Key.Tab)
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun arrowsSkipDisabledAndStopAtTheEnds() = runComposeUiTest {
        setBtContent { Fixture() }
        onNodeWithTag("item0").requestFocus()
        press("item0", Key.DirectionRight); onNodeWithTag("item1").assertIsFocused()
        press("item1", Key.DirectionRight); onNodeWithTag("item3").assertIsFocused()
        press("item3", Key.DirectionRight); onNodeWithTag("item3").assertIsFocused()
        press("item3", Key.DirectionLeft); onNodeWithTag("item1").assertIsFocused()
        press("item1", Key.DirectionDown); onNodeWithTag("item1").assertIsFocused() // not this group's axis
    }

    @Test fun homeEndAndWrap() = runComposeUiTest {
        setBtContent { Fixture(wrap = true) }
        onNodeWithTag("item0").requestFocus()
        press("item0", Key.MoveEnd); onNodeWithTag("item3").assertIsFocused()
        press("item3", Key.DirectionRight); onNodeWithTag("item0").assertIsFocused()
        press("item0", Key.DirectionLeft); onNodeWithTag("item3").assertIsFocused()
        press("item3", Key.MoveHome); onNodeWithTag("item0").assertIsFocused()
    }

    @Test fun tabReturnsToTheLastActiveItem() = runComposeUiTest {
        setBtContent { Fixture() }
        onNodeWithTag("item0").requestFocus()
        press("item0", Key.DirectionRight)
        press("item1", Key.Tab)
        onNodeWithTag("after").assertIsFocused()
        onNodeWithTag("after").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        waitForIdle()
        onNodeWithTag("item1").assertIsFocused()
    }

    @Test fun verticalUsesUpAndDown() = runComposeUiTest {
        setBtContent { Fixture(orientation = RovingOrientation.Vertical) }
        onNodeWithTag("item0").requestFocus()
        press("item0", Key.DirectionDown); onNodeWithTag("item1").assertIsFocused()
        press("item1", Key.DirectionRight); onNodeWithTag("item1").assertIsFocused()
        press("item1", Key.DirectionUp); onNodeWithTag("item0").assertIsFocused()
    }

    @Test fun selectOnMoveReportsEveryMove() = runComposeUiTest {
        val selected = mutableListOf<Int>()
        setBtContent { Fixture(selectOnMove = true, onSelect = { selected += it }) }
        onNodeWithTag("item0").requestFocus()
        press("item0", Key.DirectionRight)
        press("item1", Key.DirectionRight)
        press("item3", Key.MoveHome)
        assertEquals(listOf(1, 3, 0), selected)
    }
}
