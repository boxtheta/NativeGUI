package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.assertTopPositionInRootIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ToolbarTest {
    /** before | toolbar: field | sep | New node, New value, Rename | spacer | Radix | × | after */
    @Composable
    private fun Host(withField: Boolean = true, disabledRename: Boolean = false) {
        Column(Modifier.width(1000.dp)) {
            Box(Modifier.size(10.dp).testTag("before").focusable())
            Toolbar("Registry actions", Modifier.testTag("toolbar")) {
                if (withField) SearchField("Find", Modifier.testTag("find"), hideLabel = true, placeholder = "Find a key")
                Separator()
                Button("New node", {}, Modifier.testTag("node"))
                Button("New value", {}, Modifier.testTag("value"))
                Button("Rename", {}, Modifier.testTag("rename"), variant = ButtonVariant.Ghost, enabled = !disabledRename)
                Spacer()
                SegmentedControl("Radix", listOf("Dec", "Hex"), Modifier.testTag("radix"))
                IconButton("Close store", {}, Modifier.testTag("close"), variant = ButtonVariant.Secondary) { BtText("×") }
            }
            Box(Modifier.size(10.dp).testTag("after").focusable())
        }
    }

    private fun ComposeUiTest.tag(t: String): SemanticsNodeInteraction = onNodeWithTag(t)
    private fun ComposeUiTest.segment(label: String): SemanticsNodeInteraction =
        onNode(androidx.compose.ui.test.hasText(label) and androidx.compose.ui.test.isSelectable())
    private fun ComposeUiTest.findInput(): SemanticsNodeInteraction =
        onNode(hasContentDescription("Find") and androidx.compose.ui.test.hasSetTextAction())

    private fun ComposeUiTest.press(node: SemanticsNodeInteraction, key: Key) {
        node.performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun rightAndLeftMoveBetweenButtons() = runComposeUiTest {
        setBtContent { Host() }
        tag("node").requestFocus()
        press(tag("node"), Key.DirectionRight)
        tag("value").assertIsFocused()
        press(tag("value"), Key.DirectionRight)
        tag("rename").assertIsFocused()
        press(tag("rename"), Key.DirectionLeft)
        tag("value").assertIsFocused()
    }

    @Test fun arrowsReachTheRadioGroupsTabStopAndPastIt() = runComposeUiTest {
        setBtContent { Host() }
        tag("rename").requestFocus()
        press(tag("rename"), Key.DirectionRight)
        segment("Dec").assertIsFocused()
        // the segmented control keeps its own arrows: Right chooses Hex there
        press(segment("Dec"), Key.DirectionRight)
        segment("Hex").assertIsFocused()
    }

    @Test fun rightWrapsFromTheLastControlToTheFirst() = runComposeUiTest {
        setBtContent { Host(withField = false) }
        tag("close").requestFocus()
        press(tag("close"), Key.DirectionRight)
        tag("node").assertIsFocused()
        press(tag("node"), Key.DirectionLeft)
        tag("close").assertIsFocused()
    }

    @Test fun homeAndEndGoToTheEnds() = runComposeUiTest {
        setBtContent { Host() }
        tag("value").requestFocus()
        press(tag("value"), Key.MoveEnd)
        tag("close").assertIsFocused()
        press(tag("close"), Key.MoveHome)
        findInput().assertIsFocused()
    }

    @Test fun disabledControlsAreSkipped() = runComposeUiTest {
        setBtContent { Host(disabledRename = true) }
        tag("value").requestFocus()
        press(tag("value"), Key.DirectionRight)
        segment("Dec").assertIsFocused()
    }

    @Test fun textFieldsKeepTheirArrowsAndHomeEnd() = runComposeUiTest {
        setBtContent { Host() }
        findInput().requestFocus()
        findInput().performTextInput("key")
        waitForIdle()
        listOf(Key.DirectionLeft, Key.DirectionRight, Key.MoveHome, Key.MoveEnd, Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft, Key.DirectionLeft).forEach {
            press(findInput(), it)
            findInput().assertIsFocused()
        }
    }

    @Test fun everyControlKeepsItsTabStop() = runComposeUiTest {
        setBtContent { Host() }
        tag("before").requestFocus()
        press(tag("before"), Key.Tab)
        findInput().assertIsFocused()
        press(findInput(), Key.Tab)
        tag("node").assertIsFocused()
        press(tag("node"), Key.Tab)
        tag("value").assertIsFocused()
        press(tag("value"), Key.Tab)
        tag("rename").assertIsFocused()
        press(tag("rename"), Key.Tab)
        segment("Dec").assertIsFocused()
        press(segment("Dec"), Key.Tab)
        tag("close").assertIsFocused()
        press(tag("close"), Key.Tab)
        tag("after").assertIsFocused()
    }

    @Test fun toolbarSemantics() = runComposeUiTest {
        setBtContent { Host() }
        tag("toolbar").assert(hasContentDescription("Registry actions"))
    }

    @Test fun layoutSeparatorAndSpacer() = runComposeUiTest {
        setBtContent { Host() }
        // padding 8 × 16, 36 px controls, 1 px border below: 53 px
        tag("toolbar").assertHeightIsEqualTo(53.dp).assertWidthIsEqualTo(1000.dp)
        tag("node").assertTopPositionInRootIsEqualTo(18.dp) // 10 px "before" box + 8 px padding
        // field 200 px at 16; separator (1 px + 4 px margins) after an 8 px gap; New node 8 px after it
        tag("node").assertLeftPositionInRootIsEqualTo(241.dp)
        // the spacer pushes the radix and × to the far end: × ends at 1000 − 16
        val close = tag("close").getBoundsInRoot()
        assertEquals(984f, close.right.value, 0.5f)
    }

    @Test fun denseTightensPaddingAndGaps() = runComposeUiTest {
        setBtContent {
            Column(Modifier.width(600.dp)) {
                Toolbar("View", Modifier.testTag("toolbar"), dense = true) {
                    Button("Expand all", {}, Modifier.testTag("a"), size = ButtonSize.Sm)
                    Button("Collapse all", {}, Modifier.testTag("b"), size = ButtonSize.Sm)
                }
            }
        }
        // padding 4 × 8, 28 px controls, 1 px border: 37 px; gap 4 px
        tag("toolbar").assertHeightIsEqualTo(37.dp)
        tag("a").assertLeftPositionInRootIsEqualTo(8.dp).assertTopPositionInRootIsEqualTo(4.dp)
        val a = tag("a").getBoundsInRoot()
        val b = tag("b").getBoundsInRoot()
        assertEquals(4f, (b.left - a.right).value, 0.01f)
    }

    @Test fun wrapsOnNarrowWidths() = runComposeUiTest {
        setBtContent {
            Column(Modifier.width(300.dp)) {
                Toolbar("Narrow", Modifier.testTag("toolbar")) {
                    Button("New node", {}, Modifier.testTag("a"))
                    Button("New value", {}, Modifier.testTag("b"))
                    Button("Rename", {}, Modifier.testTag("c"))
                }
            }
        }
        val a = tag("a").getBoundsInRoot()
        val c = tag("c").getBoundsInRoot()
        assertTrue(c.top > a.bottom, "the third button wraps to a second row")
        tag("toolbar").assertHeightIsEqualTo((8 + 36 + 8 + 36 + 8 + 1).dp)
    }

    @Test fun fieldsAreNotCappedAtTheFormWidth() = runComposeUiTest {
        setBtContent {
            Toolbar("Find", Modifier.fillMaxWidth()) {
                TextField("Filter", Modifier.width(480.dp).testTag("field"))
            }
        }
        tag("field").assertWidthIsEqualTo(480.dp)
    }
}
