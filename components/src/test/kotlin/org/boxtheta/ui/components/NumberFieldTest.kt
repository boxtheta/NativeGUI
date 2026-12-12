package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.semantics.SemanticsActions
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import javax.accessibility.AccessibleRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class NumberFieldTest {
    private fun ComposeUiTest.input(tag: String) = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.stepper(tag: String, label: String) = onNode(hasContentDescription(label) and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.press(tag: String, key: Key, times: Int = 1) {
        input(tag).performKeyInput { repeat(times) { pressKey(key) } }
        waitForIdle()
    }

    @Test fun arrowKeysStepByStepAndReportTheNumber() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent { NumberField("Timeout", Modifier.testTag("n"), defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", onChange = { changes += it }) }
        input("n").requestFocus()
        press("n", Key.DirectionUp)
        input("n").assertTextEquals("60")
        press("n", Key.DirectionDown, 3)
        input("n").assertTextEquals("30")
        assertEquals(listOf<Double?>(60.0, 50.0, 40.0, 30.0), changes)
    }

    @Test fun stepsStopAtMinAndMax() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent { NumberField("Timeout", Modifier.testTag("n"), defaultValue = 990.0, min = 0.0, max = 1000.0, step = 10.0, onChange = { changes += it }) }
        input("n").requestFocus()
        press("n", Key.DirectionUp, 3)
        input("n").assertTextEquals("1000")
        assertEquals(listOf<Double?>(1000.0), changes, "no change reported at the limit")
        input("n").performTextReplacement("10")
        press("n", Key.DirectionDown, 3)
        input("n").assertTextEquals("0")
    }

    @Test fun aValueOffTheStepGridGoesToTheNextGridValue() {
        // step 10 from min 0: 55 → 60 up, 50 down (HTML stepUp/stepDown)
        assertEquals(60.0, stepNumber(55.0, 1, 0.0, 1000.0, 10.0))
        assertEquals(50.0, stepNumber(55.0, -1, 0.0, 1000.0, 10.0))
        // the grid starts at min: min 3, step 5 → 3, 8, 13 …
        assertEquals(8.0, stepNumber(3.0, 1, 3.0, null, 5.0))
        assertEquals(8.0, stepNumber(4.0, 1, 3.0, null, 5.0))
        // max off the grid: the highest grid value below it
        assertEquals(95.0, stepNumber(90.0, 1, 0.0, 99.0, 5.0))
        assertNull(stepNumber(95.0, 1, 0.0, 99.0, 5.0))
        // above max, + does not move down; − goes to the top of the range
        assertNull(stepNumber(5000.0, 1, 0.0, 1000.0, 10.0))
        assertEquals(1000.0, stepNumber(5000.0, -1, 0.0, 1000.0, 10.0))
        // decimal steps add exactly
        assertEquals(0.9, stepNumber(0.85, 1, 0.7, 1.0, 0.05))
        assertEquals(0.3, stepNumber(0.2, 1, null, null, 0.1))
    }

    @Test fun anEmptyFieldStepsFromZeroOrFromMin() = runComposeUiTest {
        setBtContent {
            Row {
                NumberField("Count", Modifier.testTag("a"), step = 1.0)
                NumberField("Clock", Modifier.testTag("b"), min = 100.0, max = 600.0, step = 50.0)
            }
        }
        input("a").requestFocus()
        press("a", Key.DirectionDown)
        input("a").assertTextEquals("-1")
        input("b").requestFocus()
        press("b", Key.DirectionUp)
        input("b").assertTextEquals("100")
    }

    @Test fun stepButtonsStepFocusTheFieldAndAreNotTabStops() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent {
            Row {
                NumberField("Timeout", Modifier.testTag("n"), defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, onChange = { changes += it })
                TextField("Next", Modifier.testTag("next"))
            }
        }
        stepper("n", "Increase").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).assert(!isFocusable())
        stepper("n", "Increase").performClick()
        waitForIdle()
        input("n").assertTextEquals("60")
        input("n").assertIsFocused()
        stepper("n", "Decrease").performClick()
        stepper("n", "Decrease").performClick()
        waitForIdle()
        input("n").assertTextEquals("40")
        assertEquals(listOf<Double?>(60.0, 50.0, 40.0), changes)
        input("n").performKeyInput { pressKey(Key.Tab) } // straight to the next field, past both buttons
        waitForIdle()
        input("next").assertIsFocused()
    }

    @Test fun typingAcceptsOnlyNumberCharacters() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent { NumberField("Count", Modifier.testTag("n"), onChange = { changes += it }) }
        input("n").performTextInput("1x2")
        waitForIdle()
        input("n").assertTextEquals("12")
        input("n").performTextReplacement("1e3")
        waitForIdle()
        input("n").performTextReplacement("")
        waitForIdle()
        assertEquals(listOf<Double?>(12.0, 1000.0, null), changes)
    }

    @Test fun textThatIsNotANumberReportsNullAndIsClearedOnBlur() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent {
            Row {
                NumberField("Count", Modifier.testTag("n"), defaultValue = 4.0, onChange = { changes += it })
                TextField("Next", Modifier.testTag("next"))
            }
        }
        input("n").requestFocus()
        input("n").performTextReplacement("4-")
        waitForIdle()
        assertEquals(listOf<Double?>(null), changes)
        input("n").assertTextEquals("4-") // kept while the reader is still typing
        input("next").requestFocus()
        waitForIdle()
        input("n").assertTextEquals("")
    }

    @Test fun typingIsNotClamped() = runComposeUiTest {
        var last: Double? = null
        setBtContent { NumberField("Timeout", Modifier.testTag("n"), min = 0.0, max = 1000.0, onChange = { last = it }) }
        input("n").performTextInput("5000")
        waitForIdle()
        assertEquals(5000.0, last)
        input("n").assertTextEquals("5000")
    }

    @Test fun controlledValueFollowsTheOwner() = runComposeUiTest {
        var value by mutableStateOf<Double?>(64.0)
        val changes = mutableListOf<Double?>()
        setBtContent { NumberField("Data width", Modifier.testTag("n"), value = value, onChange = { changes += it }, step = 8.0) }
        input("n").assertTextEquals("64")
        input("n").requestFocus()
        press("n", Key.DirectionUp)
        assertEquals(listOf<Double?>(72.0), changes)
        value = 128.0
        waitForIdle()
        input("n").assertTextEquals("128")
        value = 0.25
        waitForIdle()
        input("n").assertTextEquals("0.25")
    }

    @Test fun disabledFieldDoesNotStep() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent { NumberField("Lanes", Modifier.testTag("n"), defaultValue = 8.0, enabled = false, onChange = { changes += it }) }
        input("n").assertIsNotEnabled()
        stepper("n", "Increase").assertIsNotEnabled()
        stepper("n", "Decrease").assertIsNotEnabled()
        assertEquals(emptyList(), changes)
    }

    @Test fun readOnlyFieldDoesNotStep() = runComposeUiTest {
        val changes = mutableListOf<Double?>()
        setBtContent { NumberField("Lanes", Modifier.testTag("n"), defaultValue = 8.0, readOnly = true, onChange = { changes += it }) }
        input("n").requestFocus()
        press("n", Key.DirectionUp)
        stepper("n", "Increase").performClick()
        waitForIdle()
        input("n").assertTextEquals("8")
        assertEquals(emptyList(), changes)
    }

    @Test fun semanticsNameTheFieldItsRangeAndItsButtons() = runComposeUiTest {
        setBtContent { NumberField("Timeout", Modifier.testTag("n"), defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", error = "Too short") }
        val n = input("n")
        n.assert(hasContentDescription("Timeout, ms"))
        n.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(50f, 0f..1000f)))
        n.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Too short"))
        assertEquals(AccessibleRole.SPIN_BOX, n.awtRole())
        stepper("n", "Decrease").assertExists()
        stepper("n", "Increase").assertExists()
        // assistive technology can set the value directly
        n.performSemanticsAction(SemanticsActions.SetProgress) { it(200f) }
        waitForIdle()
        n.assertTextEquals("200")
        onNode(hasText("■ Too short")).assertExists()
    }

    @Test fun inputWidthFollowsMinAndMaxAsInBlink() {
        assertEquals(4, numberInputSize(0.0, 1000.0, 10.0))
        assertEquals(20, numberInputSize(null, null, 1.0))
        assertEquals(20, numberInputSize(0.0, null, 1.0))
        assertEquals(4, numberInputSize(-128.0, 127.0, 1.0))
        assertEquals(4, numberInputSize(0.7, 1.0, 0.05)) // "0.70", "1.00"
        assertEquals("50", formatNumber(50.0))
        assertEquals("0.1", formatNumber(0.1))
        assertEquals("0", formatNumber(-0.0))
        assertEquals("1000000", formatNumber(1e6))
        assertNull(parseNumber("1-"))
        assertNull(parseNumber("e3"))
        assertEquals(-0.5, parseNumber("-.5"))
    }

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Row {
                NumberField("Timeout", defaultValue = 50.0, min = 0.0, max = 1000.0, step = 10.0, unit = "ms", hint = "0 to 1 000 ms")
                NumberField("Data width", defaultValue = 33.0, step = 1.0, unit = "bit", error = "Must be a multiple of 8")
            }
        }
        fun box(cls: String, i: Int = 0) = r.boxes.single { it.cls == cls && it.index == i }
        // reference/captures.json NumberField: input 64 (0..1000) and 198 (no range), steps 28 × 34, fields 162.61 and 304.41
        assertEquals(64f, box("bt-field-input").w)
        assertEquals(198f, box("bt-field-input", 1).w)
        assertEquals(28f, box("bt-numfield-step").w)
        assertEquals(34f, box("bt-numfield-step").h)
        assertEquals(82f, box("bt-field").h)
        kotlin.test.assertTrue(kotlin.math.abs(box("bt-field").w - 162.61f) <= 1f, "field ${box("bt-field").w}")
        kotlin.test.assertTrue(kotlin.math.abs(box("bt-field", 1).w - 304.41f) <= 1f, "field ${box("bt-field", 1).w}")
        // order in the box: input, unit, −, +
        val unit = box("bt-field-unit")
        assertEquals(unit.x + unit.w, box("bt-numfield-step").x)
        assertEquals(box("bt-numfield-step").x + 28f, box("bt-numfield-step", 1).x)
    }
}
