package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.ForcedInteractionSource
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import javax.accessibility.AccessibleRole
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class CardTest {
    @Test fun aLinkedCardIsOneTabStopAndItsFooterControlsAreSkipped() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Card(
                    "Scatter-gather DMA.",
                    Modifier.testTag("card"),
                    title = "Stream DMA engine",
                    href = "#",
                    footer = { Button("Download", {}, Modifier.testTag("nested")) },
                )
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("card").assertIsFocused()
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun aCardWithoutALinkHasNoTabStopAndItsFooterKeepsItsOwn() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Card("Measured at 25 °C.", Modifier.testTag("card"), title = "Characterisation", footer = { Button("Download", {}, Modifier.testTag("nested")) })
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("card").assert(!isFocusable()).assert(!hasClickAction())
        onNodeWithTag("before").requestFocus()
        listOf("nested", "after").forEach { next ->
            onRoot().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            onNodeWithTag(next).assertIsFocused()
        }
    }

    @Test fun enterAndClickOpenTheHrefButSpaceDoesNot() = runComposeUiTest {
        val handler = RecordingUriHandler()
        setBtContent { WithUriHandler(handler) { Card("IEEE 802.3 MAC.", Modifier.testTag("card"), title = "10G Ethernet MAC", href = "https://boxtheta.com/mac") } }
        val card = onNodeWithTag("card")
        card.requestFocus()
        card.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(emptyList(), handler.opened)
        card.performKeyInput { pressKey(Key.Enter) }
        card.performClick()
        waitForIdle()
        assertEquals(listOf("https://boxtheta.com/mac", "https://boxtheta.com/mac"), handler.opened)
    }

    @Test fun onClickWinsOverHref() = runComposeUiTest {
        val handler = RecordingUriHandler()
        var clicks = 0
        setBtContent { WithUriHandler(handler) { Card("Body.", Modifier.testTag("card"), title = "Runtime", href = "https://boxtheta.com/rt", onClick = { clicks++ }) } }
        onNodeWithTag("card").performClick()
        onNodeWithTag("card").requestFocus()
        onNodeWithTag("card").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(2, clicks)
        assertEquals(emptyList(), handler.opened)
    }

    @Test fun aLinkedCardIsOneHyperlinkNamedByItsTextWithoutTheArrow() = runComposeUiTest {
        setBtContent { Card("Scatter-gather DMA.", Modifier.testTag("card"), eyebrow = "Data movement", title = "Stream DMA engine", href = "#") }
        val node = onNodeWithTag("card")
        node.assert(isHyperlink())
        val texts = node.fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf("Data movement", "Stream DMA engine", "Scatter-gather DMA."), texts) // eyebrow as written; no →
    }

    @Test fun theTitleIsAHeadingOnAPlainCard() = runComposeUiTest {
        setBtContent { Card("Measured at 25 °C.", title = "Characterisation") }
        onNodeWithText("Characterisation").assert(isHeading())
        assertEquals(null, onNodeWithText("Characterisation").awtRole())
    }

    @Test fun hoverTurnsTheBorderInkAndTheArrowAppearsOnlyOnLinks() = runComposeUiTest {
        val probes = ProbeRecorder()
        setBtContent(dark = true) {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                Column {
                    Card("Body.", Modifier.width(312.dp).testTag("rest"), title = "MAC", href = "#")
                    Card("Body.", Modifier.width(312.dp).testTag("hot"), title = "MAC", href = "#", interactionSource = ForcedInteractionSource(ForcedState.Hover))
                    Card("Body.", Modifier.width(312.dp), title = "MAC")
                }
            }
        }
        waitForIdle()
        val dark = BtColorTokens.dark
        assertEquals(dark.line, onNodeWithTag("rest").captureToImage().toPixelMap()[100, 0], "line border at rest")
        assertEquals(dark.ink, onNodeWithTag("hot").captureToImage().toPixelMap()[100, 0], "ink border on hover")
        assertEquals(2, probes.boxes().count { it.cls == "bt-card-arrow" })
        val arrow = probes.boxes().first { it.cls == "bt-card-arrow" }
        // " →" in JetBrains Mono 17px: 2 × 10.2 wide, the 22px content area 1px into the 24px title line.
        assertTrue(arrow.w in 20f..21f, "arrow width ${arrow.w}")
        assertEquals(22f, arrow.h)
        val title = probes.boxes().first { it.cls == "bt-card-title" }
        assertEquals(1f, arrow.y - title.y)
        assertFalse(probes.boxes().any { it.cls == "bt-card-footer" })
    }
}
