package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SplitPaneTest {
    /** A 600 × 300 split (min 140, max 420, default 220) reporting every change into [changes]. */
    @Composable
    private fun Host(
        changes: MutableList<Dp>,
        orientation: SplitPaneOrientation = SplitPaneOrientation.Horizontal,
        size: Dp? = null,
    ) {
        Box(Modifier.size(600.dp, 300.dp)) {
            SplitPane(
                Modifier.fillMaxSize(), orientation = orientation, size = size, defaultSize = 220.dp,
                onSizeChange = { changes += it }, min = 140.dp, max = 420.dp,
                first = { Box(Modifier.fillMaxSize().testTag("first")) },
                second = { Box(Modifier.fillMaxSize().testTag("second")) },
            )
        }
    }

    private fun ComposeUiTest.handle(): SemanticsNodeInteraction = onNode(hasContentDescription("Resize panes"))

    private fun ComposeUiTest.press(key: Key, shift: Boolean = false) {
        handle().performKeyInput { if (shift) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key) }
        waitForIdle()
    }

    private fun ComposeUiTest.value(): Float = handle().fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].current

    @Test fun firstPaneTakesTheSizeTheLineOnePxAndTheSecondTheRest() = runComposeUiTest {
        setBtContent { Host(mutableListOf()) }
        onNodeWithTag("first").assertWidthIsEqualTo(220.dp).assertHeightIsEqualTo(300.dp)
        onNodeWithTag("second").assertWidthIsEqualTo(379.dp).assertHeightIsEqualTo(300.dp)
        assertEquals(221.dp, onNodeWithTag("second").getUnclippedBoundsInRoot().left)
        // The grab area: 4 px either side of the 1 px line.
        handle().assertWidthIsEqualTo(9.dp)
        assertEquals(216.dp, handle().getUnclippedBoundsInRoot().left)
    }

    @Test fun arrowsAlongTheSplitStep16AndShift64() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes) }
        handle().requestFocus()
        press(Key.DirectionRight)
        press(Key.DirectionLeft)
        press(Key.DirectionLeft)
        press(Key.DirectionRight, shift = true)
        press(Key.DirectionUp) // across the split: ignored
        press(Key.DirectionDown)
        assertEquals(listOf(236.dp, 220.dp, 204.dp, 268.dp), changes)
        onNodeWithTag("first").assertWidthIsEqualTo(268.dp)
    }

    @Test fun verticalUsesUpAndDownAndSizesTheTopPane() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes, SplitPaneOrientation.Vertical) }
        onNodeWithTag("first").assertHeightIsEqualTo(220.dp).assertWidthIsEqualTo(600.dp)
        onNodeWithTag("second").assertHeightIsEqualTo(79.dp)
        handle().assertHeightIsEqualTo(9.dp)
        handle().requestFocus()
        press(Key.DirectionDown)
        press(Key.DirectionUp, shift = true)
        press(Key.DirectionLeft) // across the split: ignored
        assertEquals(listOf(236.dp, 172.dp), changes)
        handle().assert(SemanticsMatcher.expectValue(SeparatorOrientation, DividerOrientation.Horizontal))
    }

    @Test fun homeAndEndGoToTheLimitsAndStepsStopThere() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes) }
        handle().requestFocus()
        press(Key.MoveEnd)
        press(Key.DirectionRight, shift = true) // already at max: no change reported
        press(Key.MoveHome)
        press(Key.DirectionLeft)
        assertEquals(listOf(420.dp, 140.dp), changes)
        assertEquals(140f, value())
    }

    @Test fun dragMovesTheDividerWithThePointerWithinTheLimits() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes) }
        handle().performMouseInput {
            moveTo(Offset(4.5f, 150f))
            press()
            moveBy(Offset(50f, 0f))
            moveBy(Offset(-20f, 3f))
            moveBy(Offset(400f, 0f)) // past max
            release()
        }
        waitForIdle()
        assertEquals(listOf(270.dp, 250.dp, 420.dp), changes)
        onNodeWithTag("first").assertWidthIsEqualTo(420.dp)
        handle().assertIsFocused() // a press focuses the handle
    }

    @Test fun theGrabAreaReachesFourPxPastTheLine() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes) }
        handle().performMouseInput {
            moveTo(Offset(0.5f, 20f)) // 4 px left of the line, over the first pane
            press()
            moveBy(Offset(-30f, 0f))
            release()
        }
        waitForIdle()
        assertEquals(listOf(190.dp), changes)
    }

    @Test fun doubleClickReturnsToTheDefaultSize() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes) }
        handle().requestFocus()
        press(Key.MoveEnd)
        handle().performMouseInput { doubleClick(Offset(4.5f, 100f)) }
        waitForIdle()
        assertEquals(listOf(420.dp, 220.dp), changes)
        onNodeWithTag("first").assertWidthIsEqualTo(220.dp)
    }

    @Test fun theHandleIsAFocusableSeparatorWithTheSizeAsItsValue() = runComposeUiTest {
        val changes = mutableListOf<Dp>()
        setBtContent { Host(changes) }
        handle()
            .assert(isFocusable())
            .assert(SemanticsMatcher.expectValue(SeparatorOrientation, DividerOrientation.Vertical))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(220f, 140f..420f)))
        handle().performSemanticsAction(SemanticsActions.SetProgress) { it(300.4f) }
        waitForIdle()
        handle().performSemanticsAction(SemanticsActions.SetProgress) { it(900f) }
        waitForIdle()
        assertEquals(listOf(300.dp, 420.dp), changes)
        assertEquals(420f, value())
    }

    @Test fun theLabelNamesTheHandle() = runComposeUiTest {
        setBtContent {
            SplitPane(Modifier.size(400.dp, 200.dp), label = "Resize the file list", first = {}, second = {})
        }
        onNode(hasContentDescription("Resize the file list")).assert(isFocusable())
    }

    @Test fun defaultsAre280Within120To640() = runComposeUiTest {
        setBtContent { SplitPane(Modifier.size(800.dp, 200.dp), first = { Box(Modifier.fillMaxSize().testTag("first")) }, second = {}) }
        onNodeWithTag("first").assertWidthIsEqualTo(280.dp)
        handle().assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo(280f, 120f..640f)))
    }

    @Test fun aControlledSizeStaysWithTheOwner() = runComposeUiTest {
        val reported = mutableListOf<Dp>()
        var owner by mutableStateOf(200.dp)
        setBtContent { Host(reported, size = owner) }
        handle().requestFocus()
        press(Key.DirectionRight)
        assertEquals(listOf(216.dp), reported)
        onNodeWithTag("first").assertWidthIsEqualTo(200.dp) // the owner has not applied it
        owner = reported.last()
        waitForIdle()
        onNodeWithTag("first").assertWidthIsEqualTo(216.dp)
        assertEquals(216f, value())
    }
}
