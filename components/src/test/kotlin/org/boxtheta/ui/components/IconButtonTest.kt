package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class IconButtonTest {
    @Test fun enterAndSpaceActivate() = runComposeUiTest {
        var clicks = 0
        setBtContent { IconButton("Add value", { clicks++ }, Modifier.testTag("b")) { BtText("+") } }
        val b = onNodeWithTag("b")
        b.requestFocus()
        b.assertIsFocused()
        b.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        b.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(2, clicks)
    }

    @Test fun clickActivates() = runComposeUiTest {
        var clicks = 0
        setBtContent { IconButton("Add value", { clicks++ }, Modifier.testTag("b")) { BtText("+") } }
        onNodeWithTag("b").assertHasClickAction().performClick()
        waitForIdle()
        assertEquals(1, clicks)
    }

    @Test fun labelIsTheAccessibleNameAndTheGlyphIsHidden() = runComposeUiTest {
        setBtContent { IconButton("Close panel", {}, Modifier.testTag("b")) { BtText("×") } }
        onNodeWithTag("b")
            .assert(hasContentDescription("Close panel"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assert(!hasText("×"))
        onAllNodesWithText("×").assertCountEquals(0)
    }

    @Test fun squareAtTheControlHeights() = runComposeUiTest {
        setBtContent {
            Row {
                IconButton("a", {}, Modifier.testTag("sm"), size = ButtonSize.Sm) { BtText("↗") }
                IconButton("b", {}, Modifier.testTag("md")) { BtText("+") }
                IconButton("c", {}, Modifier.testTag("lg"), size = ButtonSize.Lg, variant = ButtonVariant.Primary) { BtText("↓") }
            }
        }
        onNodeWithTag("sm").assertWidthIsEqualTo(28.dp).assertHeightIsEqualTo(28.dp)
        onNodeWithTag("md").assertWidthIsEqualTo(36.dp).assertHeightIsEqualTo(36.dp)
        onNodeWithTag("lg").assertWidthIsEqualTo(44.dp).assertHeightIsEqualTo(44.dp)
    }

    @Test fun ghostByDefaultWithoutABorder() = runComposeUiTest {
        setBtContent {
            Row {
                IconButton("Add", {}, Modifier.testTag("ghost")) { BtText("+") }
                IconButton("Close", {}, Modifier.testTag("secondary"), variant = ButtonVariant.Secondary) { BtText("×") }
            }
        }
        val light = BtColorTokens.light
        assertEquals(light.surface, onNodeWithTag("ghost").captureToImage().toPixelMap()[0, 18])
        assertEquals(light.lineStrong, onNodeWithTag("secondary").captureToImage().toPixelMap()[0, 18])
    }

    @Test fun disabledIsSkippedByTabAndDoesNotActivate() = runComposeUiTest {
        var clicks = 0
        setBtContent {
            Column {
                IconButton("First", {}, Modifier.testTag("first")) { BtText("+") }
                IconButton("Next", { clicks++ }, Modifier.testTag("off"), enabled = false) { BtText("→") }
                IconButton("Last", {}, Modifier.testTag("last")) { BtText("−") }
            }
        }
        onNodeWithTag("off").assertIsNotEnabled().assert(!isFocusable())
        onNodeWithTag("first").requestFocus()
        onNodeWithTag("first").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("last").assertIsFocused()
        onNodeWithTag("off").performClick()
        waitForIdle()
        assertEquals(0, clicks)
    }

    @Test fun hoverShowsTheLabelAsATooltip() = runComposeUiTest {
        setBtContent { Box(Modifier.padding(40.dp)) { IconButton("Open in new window", {}, Modifier.testTag("b")) { BtText("↗") } } }
        onAllNodes(hasText("Open in new window")).assertCountEquals(0)
        onNodeWithTag("b").performMouseInput { moveTo(Offset(18f, 18f)) }
        mainClock.advanceTimeBy(IconButtonSpec.TIP_DELAY_MILLIS + 200L)
        waitForIdle()
        onNodeWithText("Open in new window").assertExists()
    }

    @Test fun loadingIsBusyAndDisabled() = runComposeUiTest {
        mainClock.autoAdvance = false // the spinner animates forever
        var clicks = 0
        setBtContent { IconButton("Download", { clicks++ }, Modifier.testTag("b"), loading = true) { BtText("↓") } }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("b").assertIsNotEnabled()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Busy"))
        onNodeWithTag("b").performClick()
        mainClock.advanceTimeByFrame()
        assertEquals(0, clicks)
    }
}
