package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
class FieldsetTest {
    @Test fun legendIsReadAsWrittenAsAHeadingAndHintShows() = runComposeUiTest {
        setBtContent {
            Fieldset(legend = "Store geometry", hint = "Fixed when the store is formatted.") { Checkbox("Compress") }
        }
        onNodeWithText("Store geometry").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        onNodeWithText("Fixed when the store is formatted.").assertExists()
    }

    @Test fun stackedControlsStretchToTheGroupWidth() = runComposeUiTest {
        setBtContent {
            Fieldset(Modifier.width(400.dp).testTag("fs")) {
                Checkbox("Compress", Modifier.testTag("a"))
                TextField("Name", Modifier.testTag("f"))
            }
        }
        onNodeWithTag("fs").assertWidthIsEqualTo(400.dp)
        onNodeWithTag("a").assertWidthIsEqualTo(400.dp) // grid items stretch
        val a = onNodeWithTag("a").getBoundsInRoot()
        val f = onNodeWithTag("f").getBoundsInRoot()
        assertEquals(16.dp, f.top - a.bottom) // gap: space-4
    }

    @Test fun inlineControlsShareARowAlignedAtTheBottom() = runComposeUiTest {
        setBtContent {
            Fieldset(inline = true) {
                Checkbox("Compress", Modifier.testTag("a"))
                TextField("Name", Modifier.testTag("f"))
            }
        }
        val a = onNodeWithTag("a").getBoundsInRoot()
        val f = onNodeWithTag("f").getBoundsInRoot()
        assertEquals(16.dp, f.left - a.right) // gap: space-4
        assertEquals(a.bottom, f.bottom) // align-items: flex-end
    }

    @Test fun disabledFieldsetDisablesItsControls() = runComposeUiTest {
        var clicks = 0
        var changes = 0
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Fieldset(enabled = false) {
                    Checkbox("Compress", Modifier.testTag("c"), onChange = { changes++ })
                    Switch("Encrypt", Modifier.testTag("s"), onChange = { changes++ })
                    Button("Apply", { clicks++ }, Modifier.testTag("b"))
                }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("c").assertIsNotEnabled()
        onNodeWithTag("c").performClick()
        onNodeWithTag("b").performClick() // a control that does not read the fieldset state is still blocked
        waitForIdle()
        onNodeWithTag("c").assertIsOff()
        assertEquals(0, clicks)
        assertEquals(0, changes)
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused() // Tab passes over the whole group
    }

    @Test fun enabledFieldsetLeavesControlsEnabled() = runComposeUiTest {
        setBtContent {
            Fieldset(legend = "Options") { Checkbox("Compress", Modifier.testTag("c")) }
        }
        onNodeWithTag("c").assertIsEnabled().performClick()
        waitForIdle()
        onNodeWithTag("c").assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, androidx.compose.ui.state.ToggleableState.On))
    }
}
