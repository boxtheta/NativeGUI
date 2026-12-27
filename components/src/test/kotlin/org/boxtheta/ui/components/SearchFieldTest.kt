package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SearchFieldTest {
    private fun ComposeUiTest.input(tag: String) = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.clear(tag: String) = onNode(hasContentDescription("Clear") and hasAnyAncestor(hasTestTag(tag)))

    @Test fun typingReportsEveryChange() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { SearchField("Find", Modifier.testTag("f"), onChange = { changes += it }) }
        input("f").performTextInput("ax")
        input("f").performTextInput("i")
        input("f").assertTextEquals("axi")
        assertEquals(listOf("ax", "axi"), changes)
    }

    @Test fun enterCallsOnSearchWithTheText() = runComposeUiTest {
        val searches = mutableListOf<String>()
        setBtContent { SearchField("Find", Modifier.testTag("f"), defaultValue = "ifaces", onSearch = { searches += it }) }
        input("f").requestFocus()
        input("f").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("ifaces"), searches)
        input("f").assertTextEquals("ifaces") // Enter does not change the text
    }

    @Test fun escapeClearsTheTextAndReportsIt() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { SearchField("Find", Modifier.testTag("f"), defaultValue = "ifaces", onChange = { changes += it }) }
        input("f").requestFocus()
        input("f").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        input("f").assertTextEquals("")
        assertEquals(listOf(""), changes)
        clear("f").assertDoesNotExist()
    }

    @Test fun escapeOnAnEmptyFieldIsLeftToTheParent() = runComposeUiTest {
        var parentEscapes = 0
        setBtContent {
            Column(Modifier.onKeyEvent { if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { parentEscapes++; true } else false }) {
                SearchField("Find", Modifier.testTag("f"), defaultValue = "x")
            }
        }
        input("f").requestFocus()
        input("f").performKeyInput { pressKey(Key.Escape) } // clears: the field takes it
        waitForIdle()
        assertEquals(0, parentEscapes)
        input("f").performKeyInput { pressKey(Key.Escape) } // empty: the parent gets it (e.g. a dialog closes)
        waitForIdle()
        assertEquals(1, parentEscapes)
    }

    @Test fun clearButtonShowsWithTextClearsAndRefocusesTheField() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { SearchField("Find", Modifier.testTag("f"), onChange = { changes += it }) }
        clear("f").assertDoesNotExist()
        input("f").performTextInput("irq")
        waitForIdle()
        clear("f").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Button))
        clear("f").performClick()
        waitForIdle()
        input("f").assertTextEquals("")
        input("f").assertIsFocused()
        clear("f").assertDoesNotExist()
        assertEquals(listOf("irq", ""), changes)
    }

    @Test fun clearButtonIsATabStopAfterTheField() = runComposeUiTest {
        setBtContent {
            Row {
                SearchField("Find", Modifier.testTag("f"), defaultValue = "ifaces")
                SearchField("Next", Modifier.testTag("next"))
            }
        }
        input("f").requestFocus()
        input("f").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        clear("f").assertIsFocused()
        clear("f").performKeyInput { pressKey(Key.Enter) } // a button: Enter activates it
        waitForIdle()
        input("f").assertTextEquals("")
        input("f").assertIsFocused()
    }

    @Test fun hiddenLabelStillNamesTheField() = runComposeUiTest {
        setBtContent { SearchField("Filter signals", Modifier.testTag("f"), hideLabel = true, placeholder = "Filter signals") }
        input("f").assert(hasContentDescription("Filter signals"))
        onNode(hasText("FILTER SIGNALS")).assertDoesNotExist() // the label is not drawn
    }

    @Test fun controlledValueFollowsTheOwner() = runComposeUiTest {
        var value by mutableStateOf("clk")
        val changes = mutableListOf<String>()
        setBtContent { SearchField("Find", Modifier.testTag("f"), value = value, onChange = { changes += it }) }
        input("f").performTextReplacement("rst")
        waitForIdle()
        assertEquals(listOf("rst"), changes)
        input("f").assertTextEquals("clk") // the owner did not take it
        value = "rst"
        waitForIdle()
        input("f").assertTextEquals("rst")
    }

    @Test fun aSelectedValueIsReplacedByTyping() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue("clk", TextRange(0, 3)))
        setBtContent { SearchField("Find", value, { value = it }, Modifier.testTag("f")) }
        input("f").performTextInput("r")
        waitForIdle()
        input("f").performTextInput("st")
        waitForIdle()
        assertEquals(TextFieldValue("rst", TextRange(3)), value)
        value = value.copy(selection = TextRange(0, 3)) // selected again by the owner
        waitForIdle()
        input("f").performTextInput("en")
        waitForIdle()
        assertEquals("en", value.text)
    }

    @Test fun theOwnerOfASelectionGetsEditsAndTheClear() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue(""))
        val texts = mutableListOf<String>()
        setBtContent { SearchField("Find", value, { value = it; texts += it.text }, Modifier.testTag("f")) }
        clear("f").assertDoesNotExist()
        input("f").performTextInput("irq")
        waitForIdle()
        clear("f").performClick()
        waitForIdle()
        input("f").assertTextEquals("")
        input("f").assertIsFocused()
        clear("f").assertDoesNotExist()
        assertEquals(listOf("irq", ""), texts.distinct())
    }

    @Test fun enterAndEscapeWithASelectionHeldByTheOwner() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue("ifaces", TextRange(0, 6)))
        val searches = mutableListOf<String>()
        var parentEscapes = 0
        setBtContent {
            Column(Modifier.onKeyEvent { if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) { parentEscapes++; true } else false }) {
                SearchField("Find", value, { value = it }, Modifier.testTag("f"), onSearch = { searches += it })
            }
        }
        input("f").requestFocus()
        input("f").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("ifaces"), searches)
        assertEquals("ifaces", value.text)
        input("f").performKeyInput { pressKey(Key.Escape) } // clears: the field takes it
        waitForIdle()
        assertEquals("", value.text)
        assertEquals(0, parentEscapes)
        input("f").performKeyInput { pressKey(Key.Escape) } // empty: the parent gets it
        waitForIdle()
        assertEquals(1, parentEscapes)
    }

    @Test fun errorIsExposed() = runComposeUiTest {
        setBtContent { SearchField("Signals", Modifier.testTag("f"), defaultValue = "clk[", error = "Unclosed bracket.") }
        input("f").assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Unclosed bracket."))
        onNode(hasText("■ Unclosed bracket.")).assertExists()
    }

    @Test fun disabledFieldTakesNoInputAndItsClearButtonIsDisabled() = runComposeUiTest {
        setBtContent { SearchField("Find", Modifier.testTag("f"), defaultValue = "ifaces", enabled = false) }
        input("f").assertIsNotEnabled().assert(!hasSetTextAction())
        clear("f").assertIsNotEnabled()
    }

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Row {
                SearchField("Find", placeholder = "Find a key or value", defaultValue = "ifaces")
                SearchField("Filter signals", hideLabel = true, placeholder = "Filter signals")
            }
        }
        fun box(cls: String, i: Int = 0) = r.boxes.single { it.cls == cls && it.index == i }
        // reference/captures.json SearchField: field 228 × 58, input 198 × 34, × 28 × 34; hidden-label field 200 × 36
        assertEquals(228f, box("bt-field").w)
        assertEquals(58f, box("bt-field").h)
        assertEquals(198f, box("bt-field-input").w)
        assertEquals(28f, box("bt-search-clear").w)
        assertEquals(34f, box("bt-search-clear").h)
        assertEquals(200f, box("bt-field", 1).w)
        assertEquals(36f, box("bt-field", 1).h)
        // the visually hidden label: 1 × 1, 1px outside the field's corner
        val hidden = box("bt-field-label", 1)
        assertEquals(listOf(1f, 1f, box("bt-field", 1).x - 1, box("bt-field", 1).y - 1), listOf(hidden.w, hidden.h, hidden.x, hidden.y))
    }
}
