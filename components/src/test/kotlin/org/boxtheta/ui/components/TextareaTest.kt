package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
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
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TextareaTest {
    private fun ComposeUiTest.input(tag: String) = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.heightOf(tag: String) = input(tag).fetchSemanticsNode().size.height / density.density

    @Test fun typingEditsTheTextAndReportsEachChange() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Textarea("Notes", Modifier.testTag("t"), defaultValue = "AXI4", onChange = { changes += it }) }
        input("t").performTextInputSelection(TextRange(4))
        input("t").performTextInput("-Stream")
        input("t").assertTextEquals("AXI4-Stream")
        assertEquals(listOf("AXI4-Stream"), changes)
    }

    @Test fun enterInsertsALineBreak() = runComposeUiTest {
        setBtContent { Textarea("Notes", Modifier.testTag("t"), defaultValue = "one") }
        input("t").requestFocus()
        input("t").performTextInputSelection(TextRange(3))
        input("t").performKeyInput { pressKey(Key.Enter) }
        input("t").performTextInput("two")
        waitForIdle()
        input("t").assertTextEquals("one\ntwo")
    }

    @Test fun tabAndShiftTabMoveFocusInsteadOfTyping() = runComposeUiTest {
        setBtContent {
            Row {
                TextField("Before", Modifier.testTag("before"))
                Textarea("Notes", Modifier.testTag("t"), defaultValue = "x")
                TextField("After", Modifier.testTag("after"))
            }
        }
        input("t").requestFocus()
        input("t").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        input("after").assertIsFocused()
        input("t").assertTextEquals("x")
        input("t").requestFocus()
        input("t").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        waitForIdle()
        input("before").assertIsFocused()
        input("t").assertTextEquals("x")
    }

    @Test fun maxLengthShowsALiveCounter() = runComposeUiTest {
        setBtContent { Textarea("Description", Modifier.testTag("t"), defaultValue = "Kintex UltraScale+, AXI4-Stream in and out, 250 MHz.", maxLength = 500) }
        val counter = onNode(hasText("52 / 500"))
        counter.assertExists()
        counter.assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        input("t").performTextInputSelection(TextRange(52))
        input("t").performTextInput("!")
        waitForIdle()
        onNode(hasText("53 / 500")).assertExists()
    }

    @Test fun noCounterWithoutMaxLength() = runComposeUiTest {
        setBtContent { Textarea("Notes", Modifier.testTag("t"), defaultValue = "abc") }
        onNode(hasText("3 /", substring = true)).assertDoesNotExist()
    }

    @Test fun maxLengthStopsTypingAndCutsAPasteToWhatFits() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Textarea("Tag", Modifier.testTag("t"), defaultValue = "abcd", maxLength = 6, onChange = { changes += it }) }
        input("t").performTextInputSelection(TextRange(2))
        input("t").performTextInput("XYZW") // only two characters fit, inserted at the caret
        waitForIdle()
        input("t").assertTextEquals("abXYcd")
        input("t").performTextInput("Q") // full: nothing changes
        waitForIdle()
        input("t").assertTextEquals("abXYcd")
        assertEquals(listOf("abXYcd"), changes)
        onNode(hasText("6 / 6")).assertExists()
    }

    @Test fun controlledValueFollowsTheOwner() = runComposeUiTest {
        var value by mutableStateOf("first")
        val changes = mutableListOf<String>()
        setBtContent { Textarea("Notes", Modifier.testTag("t"), value = value, onChange = { changes += it }) }
        input("t").performTextReplacement("second")
        waitForIdle()
        assertEquals(listOf("second"), changes)
        input("t").assertTextEquals("first")
        value = "third"
        waitForIdle()
        input("t").assertTextEquals("third")
    }

    @Test fun rowsSetTheHeightAboveTheCssMinimum() = runComposeUiTest {
        setBtContent {
            Column {
                Textarea("Two", Modifier.testTag("r2"), rows = 2)
                Textarea("Four", Modifier.testTag("r4"))
                Textarea("Six", Modifier.testTag("r6"), rows = 6)
            }
        }
        // content-box min-height 88 + 2 × 8 padding; 6 rows of 20 = 120 + 16
        assertEquals(104f, heightOf("r2"))
        assertEquals(104f, heightOf("r4"))
        assertEquals(136f, heightOf("r6"))
    }

    @Test fun theGripResizesVerticallyDownToTheMinimum() = runComposeUiTest {
        setBtContent { Textarea("Notes", Modifier.testTag("t"), rows = 6) }
        val node = input("t")
        val w = node.fetchSemanticsNode().size.width.toFloat()
        val h = node.fetchSemanticsNode().size.height.toFloat()
        val d = density.density
        node.performMouseInput { moveTo(Offset(w - 4f * d, h - 4f * d)); press(); repeat(8) { moveBy(Offset(0f, 5f * d)) }; release() }
        waitForIdle()
        val taller = heightOf("t")
        assertTrue(taller > 136f + 20f, "dragging down grows the textarea ($taller)")
        assertEquals(w, node.fetchSemanticsNode().size.width.toFloat(), "the width does not change")
        val h2 = node.fetchSemanticsNode().size.height.toFloat()
        node.performMouseInput { moveTo(Offset(w - 4f * d, h2 - 4f * d)); press(); repeat(20) { moveBy(Offset(0f, -10f * d)) }; release() }
        waitForIdle()
        assertEquals(104f, heightOf("t"), "not below min-height")
    }

    @Test fun errorIsExposedAndShown() = runComposeUiTest {
        setBtContent { Textarea("Notes", Modifier.testTag("t"), required = true, error = "Required.") }
        input("t").assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Required."))
        input("t").assert(hasContentDescription("Notes"))
        onNode(hasText("■ Required.")).assertExists()
        onNode(hasText("NOTES")).assertExists()
    }

    @Test fun disabledTakesNoInput() = runComposeUiTest {
        setBtContent { Textarea("Notes", Modifier.testTag("t"), defaultValue = "Locked", enabled = false) }
        input("t").assertIsNotEnabled().assert(!hasSetTextAction())
    }

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Row {
                Textarea("Project description", hint = "Target device, interfaces and clock requirements.", defaultValue = "Kintex UltraScale+, AXI4-Stream in and out, 250 MHz.", maxLength = 500)
                Textarea("Notes", required = true, error = "Required.")
            }
        }
        fun box(cls: String, i: Int = 0) = r.boxes.single { it.cls == cls && it.index == i }
        // reference/captures.json Textarea: box 124 (104 + 18 counter + 2), counter 68.81 × 18; second field 201 × 152
        assertEquals(124f, box("bt-field-box").h)
        assertEquals(104f, box("bt-field-input").h)
        assertEquals(18f, box("bt-count").h)
        assertTrue(kotlin.math.abs(box("bt-count").w - 68.81f) <= 1f, "counter width ${box("bt-count").w}")
        assertEquals(box("bt-field-box").x + box("bt-field-box").w - 1, box("bt-count").x + box("bt-count").w, "counter at the end")
        assertEquals(201f, box("bt-field", 1).w)
        assertEquals(152f, box("bt-field", 1).h)
        assertTrue(kotlin.math.abs(box("bt-field").w - 296.27f) <= 1f, "field as wide as its hint: ${box("bt-field").w}")
    }
}
