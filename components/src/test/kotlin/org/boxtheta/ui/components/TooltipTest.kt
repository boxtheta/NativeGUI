package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TooltipTest {
    private val tip = "Worst negative slack, post-route"

    @Test fun hoverShowsItAndLeavingHidesIt() = runComposeUiTest {
        setBtContent {
            Box(Modifier.padding(80.dp)) { Tooltip(tip) { Button("WNS", {}, Modifier.testTag("b")) } }
        }
        onNode(hasText(tip)).assertDoesNotExist()
        onNodeWithTag("b").performMouseInput { moveTo(center) }
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performMouseInput { moveTo(Offset(-40f, -40f)) }
        waitForIdle()
        onNode(hasText(tip)).assertDoesNotExist()
    }

    @Test fun keyboardFocusShowsItAndBlurHidesIt() = runComposeUiTest {
        setBtContent {
            Column(Modifier.padding(80.dp)) {
                Tooltip(tip) { Button("WNS", {}, Modifier.testTag("b")) }
                Button("Next", {}, Modifier.testTag("next"))
            }
        }
        onNodeWithTag("b").requestFocus()
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("next").assertIsFocused() // the tooltip took no Tab stop
        onNode(hasText(tip)).assertDoesNotExist()
    }

    @Test fun escHidesItAndStillReachesTheSurroundingLayer() = runComposeUiTest {
        var outerEsc = 0
        setBtContent {
            Box(Modifier.padding(80.dp).onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) outerEsc++; false }) {
                Tooltip(tip) { Button("WNS", {}, Modifier.testTag("b")) }
            }
        }
        onNodeWithTag("b").requestFocus()
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNodeWithTag("b").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNode(hasText(tip)).assertDoesNotExist()
        onNodeWithTag("b").assertIsFocused()
        assertEquals(1, outerEsc)
    }

    @Test fun theTooltipIsNotFocusable() = runComposeUiTest {
        setBtContent { Box(Modifier.padding(80.dp)) { Tooltip(tip, open = true) { Button("WNS", {}) } } }
        waitForIdle()
        onNodeWithText(tip).assertExists()
        onNode(hasText(tip) and isFocusable()).assertDoesNotExist()
    }

    @Test fun openForcesItShownOrHidden() = runComposeUiTest {
        setBtContent {
            Column(Modifier.padding(80.dp)) {
                Tooltip("forced on", open = true) { Button("A", {}) }
                Tooltip("forced off", open = false) { Button("B", {}, Modifier.testTag("off")) }
            }
        }
        waitForIdle()
        onNodeWithText("forced on").assertExists()
        onNodeWithTag("off").requestFocus()
        onNodeWithTag("off").performMouseInput { moveTo(center) }
        waitForIdle()
        onNode(hasText("forced off")).assertDoesNotExist()
    }

    @Test fun topSitsCentredSixPxAboveAndBottomSixPxBelow() = runComposeUiTest {
        setBtContent {
            Column(Modifier.padding(start = 200.dp, top = 80.dp)) {
                Tooltip("above", open = true) { Button("Anchor top", {}, Modifier.testTag("top")) }
                Box(Modifier.padding(top = 80.dp)) {
                    Tooltip("below", side = TooltipSide.Bottom, open = true) { Button("Anchor bottom", {}, Modifier.testTag("bottom")) }
                }
            }
        }
        waitForIdle()
        val top = onNodeWithTag("top").getBoundsInRoot()
        val above = onNodeWithText("above").getBoundsInRoot()
        assertEquals((top.top - 6.dp - 4.dp).value, above.bottom.value, 1f) // text bottom + 4px padding + 6px gap
        assertTrue(abs(((above.left + above.right) / 2 - (top.left + top.right) / 2).value) <= 1f, "centred on the anchor")
        val bottom = onNodeWithTag("bottom").getBoundsInRoot()
        val below = onNodeWithText("below").getBoundsInRoot()
        assertEquals((bottom.bottom + 6.dp + 4.dp).value, below.top.value, 1f)
    }

    @Test fun aLongLabelWrapsAtTwoHundredFortyPx() {
        val text = "Clock domain crossing between core_clk and axi_clk, synchronised with a two-stage flop chain"
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Box(Modifier.padding(start = 300.dp, top = 80.dp)) { Tooltip(text, open = true) { Button("CDC", {}) } }
        }
        val box = r.boxes.single { it.cls == "bt-tip" }
        assertEquals(256f, box.w) // 240 content + 2 × 8 padding
        assertTrue(box.h >= 40f, "wraps onto several 16px lines")
    }

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = true, scale = 2) {
            Box(Modifier.padding(start = 140.dp, top = 40.dp, end = 16.dp, bottom = 8.dp)) {
                Tooltip(tip, open = true) { Button("WNS +0.112 ns", {}, size = ButtonSize.Sm) }
            }
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json Tooltip: wrap 140,40 119.61×28; tip 76.59,10 246.41×24
        assertEquals(76, r.heightDp)
        assertEquals(140f, box("bt-tip-wrap").x)
        assertEquals(246.41f, box("bt-tip").w, 1f)
        assertEquals(24f, box("bt-tip").h)
        assertEquals(10f, box("bt-tip").y, 0.5f)
        assertEquals(76.59f, box("bt-tip").x, 1f)
    }
}
