package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class CheckboxTest {
    private fun ComposeUiTest.press(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun state(s: ToggleableState) = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, s)

    @Test fun spaceToggles() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setBtContent { Checkbox("Include testbench", Modifier.testTag("c"), onChange = { changes += it }) }
        onNodeWithTag("c").requestFocus()
        onNodeWithTag("c").assertIsFocused().assertIsOff()
        press("c", Key.Spacebar)
        onNodeWithTag("c").assertIsOn()
        press("c", Key.Spacebar)
        onNodeWithTag("c").assertIsOff()
        assertEquals(listOf(true, false), changes)
    }

    @Test fun enterDoesNotToggle() = runComposeUiTest {
        var changes = 0
        setBtContent { Checkbox("Include testbench", Modifier.testTag("c"), onChange = { changes++ }) }
        onNodeWithTag("c").requestFocus()
        press("c", Key.Enter)
        onNodeWithTag("c").assertIsOff()
        assertEquals(0, changes)
    }

    @Test fun clickOnTheLabelToggles() = runComposeUiTest {
        setBtContent { Checkbox("Include testbench", Modifier.testTag("c"), defaultChecked = true, hint = "Adds the self-checking bench.") }
        onNodeWithTag("c").assertIsOn().performClick()
        waitForIdle()
        onNodeWithTag("c").assertIsOff()
    }

    @Test fun controlledFollowsTheOwner() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setBtContent { Checkbox("Include testbench", Modifier.testTag("c"), checked = false, onChange = { changes += it }) }
        onNodeWithTag("c").performClick()
        waitForIdle()
        onNodeWithTag("c").assertIsOff() // the owner did not change `checked`
        assertEquals(listOf(true), changes)
    }

    @Test fun indeterminateShowsUntilClickedAndReportsChecked() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setBtContent { Checkbox("All interfaces", Modifier.testTag("c"), indeterminate = true, onChange = { changes += it }) }
        onNodeWithTag("c").assert(state(ToggleableState.Indeterminate))
        onNodeWithTag("c").performClick()
        waitForIdle()
        onNodeWithTag("c").assert(state(ToggleableState.On))
        assertEquals(listOf(true), changes)
    }

    @Test fun disabledIsSkippedByTabAndIgnoresClicks() = runComposeUiTest {
        var changes = 0
        setBtContent {
            Column {
                Checkbox("First", Modifier.testTag("first"))
                Checkbox("Encrypted netlist", Modifier.testTag("locked"), enabled = false, onChange = { changes++ })
                Checkbox("Last", Modifier.testTag("last"))
            }
        }
        onNodeWithTag("locked").assertIsNotEnabled().assert(!isFocusable())
        onNodeWithTag("first").requestFocus()
        press("first", Key.Tab)
        onNodeWithTag("last").assertIsFocused()
        onNodeWithTag("locked").performClick()
        waitForIdle()
        assertEquals(0, changes)
        onNodeWithTag("locked").assertIsOff()
    }

    @Test fun semanticsAreACheckboxNamedByItsLabel() = runComposeUiTest {
        setBtContent { Checkbox("Include testbench", Modifier.testTag("c"), hint = "Adds the bench.") }
        onNodeWithTag("c")
            .assertIsEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .assert(SemanticsMatcher("text holds label and hint") { n ->
                n.config.getOrElse(SemanticsProperties.Text) { emptyList() }.map { it.text } == listOf("Include testbench", "Adds the bench.")
            })
    }

    @Test fun rowIsOneLineOrLabelPlusHint() = runComposeUiTest {
        setBtContent {
            Column {
                Checkbox("Include testbench", Modifier.testTag("one"))
                Checkbox("All interfaces", Modifier.testTag("two"), hint = "2 of 3 selected")
            }
        }
        onNodeWithTag("one").assertHeightIsEqualTo(20.dp) // line-height 20
        onNodeWithTag("two").assertHeightIsEqualTo(38.dp) // 20 + 18
    }
}
