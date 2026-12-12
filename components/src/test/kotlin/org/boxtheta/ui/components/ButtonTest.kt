package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.hasContentDescription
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
class ButtonTest {
    @Test fun enterAndSpaceActivate() = runComposeUiTest {
        var clicks = 0
        setBtContent { Button("Export report", { clicks++ }, Modifier.testTag("b")) }
        val b = onNodeWithTag("b")
        b.requestFocus()
        b.assertIsFocused()
        b.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(1, clicks)
        b.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(2, clicks)
        b.performKeyInput { pressKey(Key.NumPadEnter) }
        waitForIdle()
        assertEquals(3, clicks)
    }

    @Test fun clickActivates() = runComposeUiTest {
        var clicks = 0
        setBtContent { Button("Export report", { clicks++ }, Modifier.testTag("b")) }
        onNodeWithTag("b").assertHasClickAction().assertIsEnabled().performClick()
        waitForIdle()
        assertEquals(1, clicks)
    }

    @Test fun disabledIsSkippedByTab() = runComposeUiTest {
        var clicks = 0
        setBtContent {
            Column {
                Button("First", {}, Modifier.testTag("first"))
                Button("Locked", { clicks++ }, Modifier.testTag("locked"), enabled = false)
                Button("Last", {}, Modifier.testTag("last"))
            }
        }
        onNodeWithTag("locked").assertIsNotEnabled().assert(!isFocusable())
        onNodeWithTag("first").requestFocus()
        onNodeWithTag("first").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("last").assertIsFocused()
        onNodeWithTag("locked").performClick()
        waitForIdle()
        assertEquals(0, clicks)
    }

    @Test fun loadingIsBusyDisabledAndAnnouncesTheSpinner() = runComposeUiTest {
        mainClock.autoAdvance = false // the spinner animates forever
        var clicks = 0
        setBtContent {
            Column {
                Button("First", {}, Modifier.testTag("first"))
                Button("Synthesizing", { clicks++ }, Modifier.testTag("busy"), loading = true)
                Button("Last", {}, Modifier.testTag("last"))
            }
        }
        mainClock.advanceTimeByFrame()
        val busy = onNodeWithTag("busy")
        busy.assertIsNotEnabled().assert(!isFocusable())
        busy.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Busy"))
        busy.assert(hasContentDescription("Working"))
        busy.performClick()
        mainClock.advanceTimeByFrame()
        assertEquals(0, clicks)
        onNodeWithTag("first").requestFocus()
        onNodeWithTag("first").performKeyInput { pressKey(Key.Tab) }
        mainClock.advanceTimeByFrame()
        onNodeWithTag("last").assertIsFocused()
    }

    @Test fun hrefOpensThroughTheUriHandlerWhenThereIsNoOnClick() = runComposeUiTest {
        val opened = mutableListOf<String>()
        val handler = object : UriHandler { override fun openUri(uri: String) { opened += uri } }
        setBtContent {
            CompositionLocalProvider(LocalUriHandler provides handler) {
                Button("Open datasheet", href = "https://boxtheta.com/ds", modifier = Modifier.testTag("link"))
            }
        }
        onNodeWithTag("link").performClick()
        waitForIdle()
        assertEquals(listOf("https://boxtheta.com/ds"), opened)
    }

    @Test fun outerSizesFollowBundleCss() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Request datasheet", {}, Modifier.testTag("lg"), variant = ButtonVariant.Primary, size = ButtonSize.Lg)
                Button("Withdraw", {}, Modifier.testTag("md"), variant = ButtonVariant.Danger)
                Button("Release revision C", {}, Modifier.testTag("md2"), variant = ButtonVariant.Primary)
                Button("Rerun", {}, Modifier.testTag("sm"), size = ButtonSize.Sm)
            }
        }
        // border-box: control-* height; width = 2 × (1px border + space-*) + text (JetBrains Mono advance 0.6em),
        // the text at the browser's fractional width rounded to the nearest pixel.
        onNodeWithTag("lg").assertHeightIsEqualTo(44.dp).assertWidthIsEqualTo(193.dp) // 2×25 + 17 × 8.4 = 192.8 (browser 192.81)
        onNodeWithTag("md").assertHeightIsEqualTo(36.dp).assertWidthIsEqualTo(96.dp) // 2×17 + 8 × 7.8 = 96.4 (browser 96.41)
        onNodeWithTag("md2").assertWidthIsEqualTo(174.dp) // 2×17 + 18 × 7.8 = 174.4 (browser 174.41)
        onNodeWithTag("sm").assertHeightIsEqualTo(28.dp).assertWidthIsEqualTo(62.dp) // 2×13 + 5 × 7.2
    }
}
