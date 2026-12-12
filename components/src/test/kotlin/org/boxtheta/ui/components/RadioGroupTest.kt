package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class RadioGroupTest {
    private val licence = listOf(
        SelectOption("project", "Single project", hint = "One design, unlimited instances."),
        SelectOption("site", "Site"),
        SelectOption("source", "Source code", enabled = false),
        SelectOption("team", "Team"),
    )

    private fun ComposeUiTest.press(text: String, key: Key) {
        onNodeWithText(text).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.fixture(defaultValue: String? = "project", changes: MutableList<String> = mutableListOf(), enabled: Boolean = true) {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                RadioGroup(licence, label = "Licence", defaultValue = defaultValue, onChange = { changes += it }, enabled = enabled)
                Button("After", {}, Modifier.testTag("after"))
            }
        }
    }

    @Test fun groupIsOneTabStopOnTheSelectedOption() = runComposeUiTest {
        fixture(defaultValue = "site")
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithText("Site").assertIsFocused()
        press("Site", Key.Tab)
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun arrowsMoveAndSelectSkippingDisabled() = runComposeUiTest {
        val changes = mutableListOf<String>()
        fixture(changes = changes)
        onNodeWithText("Single project").requestFocus()
        press("Single project", Key.DirectionDown)
        onNodeWithText("Site").assertIsFocused().assertIsSelected()
        onNodeWithText("Single project").assertIsNotSelected()
        press("Site", Key.DirectionDown) // over the disabled "Source code"
        onNodeWithText("Team").assertIsFocused().assertIsSelected()
        press("Team", Key.DirectionUp)
        onNodeWithText("Site").assertIsFocused().assertIsSelected()
        assertEquals(listOf("site", "team", "site"), changes)
    }

    @Test fun leftAndRightWorkInAVerticalGroupAndArrowsWrap() = runComposeUiTest {
        fixture()
        onNodeWithText("Single project").requestFocus()
        press("Single project", Key.DirectionLeft) // wraps to the last enabled option
        onNodeWithText("Team").assertIsFocused().assertIsSelected()
        press("Team", Key.DirectionRight) // wraps to the first
        onNodeWithText("Single project").assertIsFocused().assertIsSelected()
        press("Single project", Key.DirectionRight)
        onNodeWithText("Site").assertIsFocused().assertIsSelected()
    }

    @Test fun withNoSelectionTabEntersOnTheFirstAndSpaceSelects() = runComposeUiTest {
        val changes = mutableListOf<String>()
        fixture(defaultValue = null, changes = changes)
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithText("Single project").assertIsFocused().assertIsNotSelected()
        press("Single project", Key.Spacebar)
        onNodeWithText("Single project").assertIsSelected()
        assertEquals(listOf("project"), changes)
    }

    @Test fun clickSelectsAndDisabledOptionIgnoresIt() = runComposeUiTest {
        val changes = mutableListOf<String>()
        fixture(changes = changes)
        onNodeWithText("Team").performClick()
        waitForIdle()
        onNodeWithText("Team").assertIsSelected()
        onNodeWithText("Source code").assertIsNotEnabled().assert(!isFocusable()).performClick()
        waitForIdle()
        onNodeWithText("Source code").assertIsNotSelected()
        assertEquals(listOf("team"), changes)
    }

    @Test fun controlledFollowsTheOwner() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent {
            var v by remember { mutableStateOf("project") }
            Column {
                RadioGroup(licence, value = "project", onChange = { changes += it })
                RadioGroup(listOf("a", "b"), Modifier.testTag("owned"), value = if (v == "project") "a" else "b", onChange = { v = it })
            }
        }
        onNodeWithText("Site").performClick()
        waitForIdle()
        onNodeWithText("Single project").assertIsSelected() // value did not change
        onNodeWithText("Site").assertIsNotSelected()
        assertEquals(listOf("site"), changes)
    }

    @Test fun disabledGroupIsInert() = runComposeUiTest {
        val changes = mutableListOf<String>()
        fixture(changes = changes, enabled = false)
        onNodeWithText("Site").assertIsNotEnabled().assert(!isFocusable()).performClick()
        waitForIdle()
        onNodeWithText("Single project").assertIsSelected()
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        assertEquals(emptyList(), changes)
    }

    @Test fun optionsAreRadioButtons() = runComposeUiTest {
        fixture()
        onNodeWithText("Single project")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertIsSelected()
        onNodeWithText("Licence").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }
}
