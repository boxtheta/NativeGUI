package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class SliderTest {
    /** A 320 px slider reporting every change into [changes]; the input is found by its accessible name [label]. */
    @Composable
    private fun Host(
        changes: MutableList<Double>,
        label: String = "Backlight",
        defaultValue: Double = 60.0,
        min: Double = 0.0,
        max: Double = 100.0,
        step: Double = 1.0,
        enabled: Boolean = true,
        showValue: Boolean = true,
    ) {
        Slider(
            label, Modifier.fillMaxWidth(), onChange = { changes += it }, defaultValue = defaultValue,
            min = min, max = max, step = step, unit = "%", enabled = enabled, showValue = showValue,
        )
    }

    private fun ComposeUiTest.input(label: String = "Backlight"): SemanticsNodeInteraction = onNode(hasContentDescription(label))

    private fun ComposeUiTest.press(key: Key, label: String = "Backlight") {
        input(label).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.current(label: String = "Backlight"): Float =
        input(label).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    @Test fun arrowsStepByOneStep() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes) }
        input().requestFocus()
        press(Key.DirectionRight)
        press(Key.DirectionUp)
        press(Key.DirectionLeft)
        press(Key.DirectionDown)
        press(Key.DirectionDown)
        assertEquals(listOf(61.0, 62.0, 61.0, 60.0, 59.0), changes)
        assertEquals(59f, current())
    }

    @Test fun pageKeysMoveATenthOfTheRangeAtLeastOneStep() = runComposeUiTest {
        val a = mutableListOf<Double>()
        val b = mutableListOf<Double>()
        setBtContent {
            Column {
                Host(a)
                Host(b, label = "Sample rate", defaultValue = 48.0, min = 8.0, max = 96.0, step = 8.0)
            }
        }
        input().requestFocus()
        press(Key.PageUp)
        press(Key.PageDown)
        press(Key.PageDown)
        assertEquals(listOf(70.0, 60.0, 50.0), a)
        // (96 − 8) / 10 = 8.8, snapped to the 8 kHz grid: one step.
        input("Sample rate").requestFocus()
        press(Key.PageUp, "Sample rate")
        press(Key.PageDown, "Sample rate")
        assertEquals(listOf(56.0, 48.0), b)
    }

    @Test fun homeAndEndJumpToTheEnds() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes, label = "Sample rate", defaultValue = 48.0, min = 8.0, max = 92.0, step = 8.0) }
        input("Sample rate").requestFocus()
        press(Key.MoveEnd, "Sample rate")
        press(Key.MoveHome, "Sample rate")
        // The last value on the grid at or under max: 8 + 10 × 8 = 88.
        assertEquals(listOf(88.0, 8.0), changes)
    }

    @Test fun stopsAtTheEndsWithoutReportingAChange() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes, defaultValue = 100.0) }
        input().requestFocus()
        press(Key.DirectionRight)
        press(Key.PageUp)
        press(Key.MoveEnd)
        assertEquals(emptyList(), changes)
        assertEquals(100f, current())
    }

    @Test fun pressOnTheTrackMovesTheThumbThere() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes) }
        // 320 − 12 gap − 42 readout = 266 px input; the thumb centre travels 6 … 260 px.
        input().assertWidthIsEqualTo(266.dp).assertHeightIsEqualTo(20.dp)
        input().performMouseInput { click(Offset(6f + 0.25f * 254f, 10f)) }
        waitForIdle()
        assertEquals(listOf(25.0), changes)
        input().assertIsFocused()
    }

    @Test fun dragFollowsThePointerOnTheStepGrid() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes, label = "Sample rate", defaultValue = 48.0, min = 8.0, max = 96.0, step = 8.0) }
        val node = input("Sample rate")
        val w = node.fetchSemanticsNode().size.width.toFloat()
        val travel = w - 12f
        node.performMouseInput {
            moveTo(Offset(6f, 10f))
            press() // at min
            moveTo(Offset(6f + travel * 0.5f, 10f)) // 52 → 48 or 56 on the 8 grid
            moveTo(Offset(w + 40f, 10f)) // past the end: max
            release()
        }
        waitForIdle()
        assertEquals(8.0, changes.first())
        assertEquals(96.0, changes.last())
        assertTrue(changes.all { (it - 8.0) % 8.0 == 0.0 }, "every value on the step grid: $changes")
    }

    @Test fun fractionalStepsStayDecimal() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes, label = "Gain", defaultValue = 0.1, min = 0.0, max = 1.0, step = 0.1) }
        input("Gain").requestFocus()
        press(Key.DirectionRight, "Gain")
        press(Key.DirectionRight, "Gain")
        assertEquals(listOf(0.2, 0.3), changes)
        input("Gain").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "0.3 %"))
    }

    @Test fun exposesRangeValueAndSetProgress() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent { Host(changes, label = "Sample rate", defaultValue = 48.0, min = 8.0, max = 96.0, step = 8.0) }
        val node = input("Sample rate")
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(48f, 8f..96f, 10)))
        node.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "48 %"))
        node.performSemanticsAction(SemanticsActions.SetProgress) { it(61f) } // snapped to 64
        waitForIdle()
        assertEquals(listOf(64.0), changes)
        assertEquals(64f, current("Sample rate"))
    }

    @Test fun readoutTakesFiveCharactersAndCanBeHidden() = runComposeUiTest {
        setBtContent {
            Column {
                Host(mutableListOf())
                Host(mutableListOf(), label = "Zoom", showValue = false)
            }
        }
        input().assertWidthIsEqualTo(266.dp) // 5ch = 5 × 8.4 = 42 px readout
        input("Zoom").assertWidthIsEqualTo(320.dp)
    }

    @Test fun controlledValueStaysWithTheOwner() = runComposeUiTest {
        val reported = mutableListOf<Double>()
        var owner by mutableDoubleStateOf(40.0)
        setBtContent {
            Column {
                Slider("Held", value = 40.0, onChange = { reported += it })
                Slider("Owned", value = owner, onChange = { owner = it })
            }
        }
        input("Held").requestFocus()
        press(Key.DirectionRight, "Held")
        press(Key.DirectionRight, "Held")
        assertEquals(listOf(41.0, 41.0), reported) // the owner did not take the change, so 40 → 41 again
        assertEquals(40f, current("Held"))
        input("Owned").requestFocus()
        press(Key.DirectionRight, "Owned")
        assertEquals(41.0, owner)
        assertEquals(41f, current("Owned"))
    }

    @Test fun disabledIsSkippedByTabAndIgnoresInput() = runComposeUiTest {
        val changes = mutableListOf<Double>()
        setBtContent {
            Column {
                Box(Modifier.size(10.dp).testTag("before").focusable())
                Host(changes, enabled = false)
                Box(Modifier.size(10.dp).testTag("after").focusable())
            }
        }
        input().assertIsNotEnabled().assert(!isFocusable())
        assertNull(input().fetchSemanticsNode().config.getOrNull(SemanticsActions.SetProgress))
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        input().performMouseInput { click(Offset(20f, 10f)) }
        waitForIdle()
        assertEquals(emptyList(), changes)
    }

    @Test fun isOneTabStop() = runComposeUiTest {
        setBtContent {
            Column {
                Box(Modifier.size(10.dp).testTag("before").focusable())
                Host(mutableListOf())
                Box(Modifier.size(10.dp).testTag("after").focusable())
            }
        }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        input().assertIsFocused()
        input().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun defaultsToMinAndSnapsAnOffGridDefault() = runComposeUiTest {
        setBtContent {
            Column {
                Slider("Unset", min = 10.0, max = 20.0)
                Slider("Off grid", defaultValue = 13.0, min = 0.0, max = 100.0, step = 5.0)
                Slider("Over", defaultValue = 500.0)
            }
        }
        assertEquals(10f, current("Unset"))
        assertEquals(15f, current("Off grid"))
        assertEquals(100f, current("Over"))
    }
}
