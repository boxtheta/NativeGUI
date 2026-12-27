package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.click
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.width
import kotlin.test.assertTrue
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SwitchTest {
    private val track = hasContentDescription("Dark theme")

    private fun ComposeUiTest.press(key: Key) {
        onNode(track).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun spaceAndEnterToggle() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setBtContent { Switch("Dark theme", onChange = { changes += it }) }
        onNode(track).requestFocus()
        onNode(track).assertIsFocused().assertIsOff()
        press(Key.Spacebar)
        onNode(track).assertIsOn()
        press(Key.Enter)
        onNode(track).assertIsOff()
        assertEquals(listOf(true, false), changes)
    }

    @Test fun clickOnTrackOrLabelToggles() = runComposeUiTest {
        setBtContent { Switch("Dark theme", Modifier.testTag("row"), defaultChecked = true) }
        onNode(track).assertIsOn().performClick()
        waitForIdle()
        onNode(track).assertIsOff()
        // On the label, 10 px past the track and the space-2 gap.
        onNodeWithTag("row").performMouseInput { click(Offset((34 + 8 + 10).dp.toPx(), centerY)) }
        waitForIdle()
        onNode(track).assertIsOn()
    }

    @Test fun readoutIsHiddenFromAssistiveTechnologyAndOptional() = runComposeUiTest {
        setBtContent {
            Column {
                Switch("Email", Modifier.testTag("a"), defaultChecked = true)
                Switch("Email", Modifier.testTag("b"), showState = false)
            }
        }
        onAllNodesWithText("ON").assertCountEquals(0) // aria-hidden: drawn, not announced
        val withState = onNodeWithTag("a").getBoundsInRoot()
        val without = onNodeWithTag("b").getBoundsInRoot()
        // space-2 + a readout at least 3ch (19.8 px) wide
        assertTrue(withState.width - without.width >= 27.dp, "readout adds its width")
    }

    @Test fun controlledFollowsTheOwner() = runComposeUiTest {
        val changes = mutableListOf<Boolean>()
        setBtContent { Switch("Dark theme", checked = false, onChange = { changes += it }) }
        onNode(track).performClick()
        waitForIdle()
        onNode(track).assertIsOff()
        assertEquals(listOf(true), changes)
    }

    @Test fun disabledIsSkippedByTabAndIgnoresInput() = runComposeUiTest {
        var changes = 0
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Switch("Dark theme", enabled = false, onChange = { changes++ })
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNode(track).assertIsNotEnabled().assert(!isFocusable()).performClick()
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        assertEquals(0, changes)
    }

    @Test fun semanticsAreASwitchNamedByItsLabel() = runComposeUiTest {
        setBtContent { Switch("Dark theme") }
        onNode(track)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff()
            .assertWidthIsEqualTo(34.dp)
            .assertHeightIsEqualTo(20.dp)
    }

    @Test fun anAccessibleNameIsReadInPlaceOfTheLabelThatIsDrawn() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent {
            Column {
                for (plugin in listOf("Waveform viewer", "Netlist export")) {
                    Switch("On", Modifier.testTag(plugin), onChange = { changes += "$plugin $it" }, accessibleName = plugin)
                }
                Switch("On", Modifier.testTag("plain"))
            }
        }
        onNode(hasContentDescription("Waveform viewer") and isFocusable()).assertIsOff()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Waveform viewer")))
        // "On" is heard of the switch without a name of its own only, and is nowhere a text.
        onAllNodes(hasContentDescription("On"), useUnmergedTree = true).assertCountEquals(1)
        onAllNodesWithText("On", useUnmergedTree = true).assertCountEquals(0)
        // It is drawn as before, and a click on it is one on the switch.
        assertEquals(onNodeWithTag("plain").getBoundsInRoot().width, onNodeWithTag("Netlist export").getBoundsInRoot().width)
        onNodeWithTag("Netlist export").performMouseInput { click(Offset((34 + 8 + 5).dp.toPx(), centerY)) }
        waitForIdle()
        onNode(hasContentDescription("Netlist export")).assertIsOn()
        assertEquals(listOf("Netlist export true"), changes)
    }
}
