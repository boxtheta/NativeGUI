package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class TagTest {
    @Test fun tabReachesTheRemoveButton() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Tag("UltraScale+", selected = true, onRemove = {})
            }
        }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithContentDescription("Remove UltraScale+").assertIsFocused()
    }

    @Test fun enterRemoves() = runComposeUiTest {
        var removed = 0
        setBtContent { Tag("VHDL-2008", onRemove = { removed++ }) }
        val x = onNodeWithContentDescription("Remove VHDL-2008")
        x.requestFocus()
        x.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(1, removed)
    }

    @Test fun spaceRemoves() = runComposeUiTest {
        var removed = 0
        setBtContent { Tag("VHDL-2008", onRemove = { removed++ }) }
        val x = onNodeWithContentDescription("Remove VHDL-2008")
        x.requestFocus()
        x.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(1, removed)
    }

    @Test fun clickRemovesAndTheButtonIsNamed() = runComposeUiTest {
        var removed = 0
        setBtContent {
            Column {
                Tag("AXI4-Stream", onRemove = { removed++ })
                Tag(onRemove = {}) { org.boxtheta.ui.theme.BtText("450 MHz") }
            }
        }
        onNodeWithContentDescription("Remove AXI4-Stream").assertHasClickAction().performClick()
        waitForIdle()
        assertEquals(1, removed)
        onNodeWithContentDescription("Remove tag").assertHasClickAction() // bundle.js fallback for non-string children
    }

    @Test fun withoutOnRemoveNothingIsFocusable() = runComposeUiTest {
        setBtContent { Tag("SystemVerilog", Modifier.testTag("t")) }
        onNodeWithTag("t").assert(!isFocusable()).assert(!hasClickAction())
    }

    @Test fun contentBoxGeometryAndSelectedInversion() = runComposeUiTest {
        setBtContent(dark = true) {
            Column {
                Tag("AXI4-Stream", Modifier.testTag("plain"))
                Tag("UltraScale+", Modifier.testTag("sel"), selected = true, onRemove = {})
            }
        }
        // 22 + 2 × 1 border; 2 × (1 + 8) + 11 × 7.2 = 97.2 (browser 97.2).
        onNodeWithTag("plain").assertHeightIsEqualTo(24.dp).assertWidthIsEqualTo(97.dp)
        // + gap 4 + × (2 + 7.2 + 2) = 112.4 (browser 112.41).
        onNodeWithTag("sel").assertWidthIsEqualTo(112.dp)
        val dark = BtColorTokens.dark
        assertEquals(dark.lineStrong, onNodeWithTag("plain").captureToImage().toPixelMap()[40, 0], "line-strong border")
        assertEquals(dark.ink, onNodeWithTag("sel").captureToImage().toPixelMap()[3, 3], "ink fill")
    }
}
