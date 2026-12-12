package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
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
class AlertTest {
    private fun live(mode: LiveRegionMode) = SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, mode)

    @Test fun tonesUseTheStatusGlyphsAndColours() {
        assertEquals(listOf("●", "●", "▲", "■"), Tone.entries.map { it.status.glyph })
        assertEquals(listOf(Status.Info, Status.Nominal, Status.Caution, Status.Fault), Tone.entries.map { it.status })
    }

    @Test fun faultIsAssertiveTheOthersPoliteWithGlyphWordTitleAndBody() = runComposeUiTest {
        setBtContent {
            Column {
                Tone.entries.forEach { Alert("Title ${it.name}", "Body ${it.name}", Modifier.testTag(it.name), tone = it) }
                Alert("Title only", Modifier.testTag("bare"))
            }
        }
        onNodeWithTag("Fault").assert(live(LiveRegionMode.Assertive))
        listOf(Tone.Info, Tone.Nominal, Tone.Caution).forEach { onNodeWithTag(it.name).assert(live(LiveRegionMode.Polite)) }
        val fault = onNodeWithTag("Fault").fetchSemanticsNode().config
        // One node: the glyph read as the tone's word, then the title and the body.
        assertEquals(listOf("Fault"), fault.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(listOf("Title Fault", "Body Fault"), fault.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertEquals(listOf("Title only"), onNodeWithTag("bare").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text })
        assertEquals(listOf("Info"), onNodeWithTag("bare").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription))
    }

    @Test fun geometryAndColoursOfBundleCss() = runComposeUiTest {
        setBtContent(dark = true) {
            Column(Modifier.width(968.dp)) {
                Alert("Regression failed: dma_err_inject", "41 of 200 seeds fail at the error-response check.", Modifier.testTag("a"), tone = Tone.Fault)
                Alert("Title only", Modifier.testTag("t"), tone = Tone.Caution)
            }
        }
        // 1 + space-3 + 22 (title) + 22 (body) + space-3 + 1.
        onNodeWithTag("a").assertHeightIsEqualTo(70.dp)
        onNodeWithTag("t").assertHeightIsEqualTo(48.dp)
        val d = BtColorTokens.dark
        val px = onNodeWithTag("a").captureToImage().toPixelMap()
        assertEquals(d.fault, px[400, 0], "border: 1px solid currentColor")
        assertEquals(d.faultSoft, px[400, 5], "fault-soft ground")
        assertEquals(d.caution, onNodeWithTag("t").captureToImage().toPixelMap()[0, 24])
    }

    @Test fun takesNoTabStopButItsContentKeepsIts() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Alert("Revision C is in review", "Two approvals remain before release.")
                Alert("Constraints changed", tone = Tone.Caution) { Button("Re-run", {}, Modifier.testTag("inside")) }
            }
        }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("inside").assertIsFocused()
    }
}
