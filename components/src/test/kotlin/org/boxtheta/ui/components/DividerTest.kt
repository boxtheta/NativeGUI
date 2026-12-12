package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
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
class DividerTest {
    private fun separator(o: DividerOrientation) = SemanticsMatcher.expectValue(SeparatorOrientation, o)

    @Test fun geometryOfBundleCss() = runComposeUiTest {
        setBtContent(dark = true) {
            Column(Modifier.width(400.dp)) {
                Divider(Modifier.testTag("plain"))
                Divider(Modifier.testTag("labelled"), label = "Advanced")
                Row(Modifier.height(IntrinsicSize.Min)) {
                    BtText("Read-write", Modifier.height(16.dp))
                    Divider(Modifier.testTag("v").fillMaxHeight(), orientation = DividerOrientation.Vertical)
                    BtText("Epoch 3", Modifier.height(16.dp))
                }
                Row { Divider(Modifier.testTag("bare"), orientation = DividerOrientation.Vertical) }
            }
        }
        // space-4 + 1 px + space-4; with a label, the 16 px label line instead of the hairline.
        onNodeWithTag("plain").assertWidthIsEqualTo(400.dp).assertHeightIsEqualTo(33.dp)
        onNodeWithTag("labelled").assertHeightIsEqualTo(48.dp)
        // space-2 + 1 px + space-2, stretched to the 16 px row; alone it is 1em of body text (16 px).
        onNodeWithTag("v").assertWidthIsEqualTo(17.dp).assertHeightIsEqualTo(16.dp)
        onNodeWithTag("bare").assertHeightIsEqualTo(16.dp)
        val d = BtColorTokens.dark
        val plain = onNodeWithTag("plain").captureToImage().toPixelMap()
        assertEquals(d.line, plain[200, 16], "the hairline under space-4")
        assertEquals(d.surface, plain[200, 15])
        val labelled = onNodeWithTag("labelled").captureToImage().toPixelMap()
        // "ADVANCED" is 8 × (7.2 + 0.96) = 65.28 px, then space-3, then the line, centred on the 16 px label line.
        assertEquals(d.line, labelled[300, 16 + 8])
        assertEquals(d.surface, labelled[70, 16 + 8], "the gap before the line")
        assertEquals(d.line, onNodeWithTag("v").captureToImage().toPixelMap()[8, 8])
    }

    @Test fun separatorsForAssistiveTechnologyAndNeverFocusable() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Divider(Modifier.testTag("plain"))
                Divider(Modifier.testTag("labelled"), label = "Advanced")
                Divider(Modifier.testTag("custom"), name = "Health") { BtText("HEALTH") }
                Row { Divider(Modifier.testTag("v"), orientation = DividerOrientation.Vertical, label = "Ignored") }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("plain").assert(separator(DividerOrientation.Horizontal)).assert(!isFocusable())
        // The label is read as written (it is shown uppercase).
        onNodeWithTag("labelled").assert(separator(DividerOrientation.Horizontal)).assert(hasText("Advanced"))
        onNodeWithTag("custom").assert(hasText("Health"))
        onNodeWithTag("v").assert(separator(DividerOrientation.Vertical)).assert(!hasText("Ignored"))
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
    }
}
