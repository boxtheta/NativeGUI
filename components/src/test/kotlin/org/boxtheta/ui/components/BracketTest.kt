package org.boxtheta.ui.components

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class BracketTest {
    @Test fun paddingLabelAndBodyFollowBundleCss() = runComposeUiTest {
        setBtContent {
            Bracket(Modifier.testTag("b"), label = "Fmax") { Spacer(Modifier.size(100.dp, 48.dp)) }
        }
        // 24 + label 16 + 8 + body 48 + 24; 32 + 100 + 32.
        onNodeWithTag("b").assertHeightIsEqualTo(120.dp).assertWidthIsEqualTo(164.dp)
        onNodeWithText("Fmax").assertHeightIsEqualTo(16.dp) // shown upper-cased, read as written
    }

    @Test fun armsAre16pxAndTheStemRunsTheFullHeight() = runComposeUiTest {
        setBtContent(dark = true) {
            Row {
                Bracket(Modifier.testTag("ink")) { Spacer(Modifier.size(100.dp, 40.dp)) }
                Bracket(Modifier.testTag("sel"), selected = true) { Spacer(Modifier.size(100.dp, 40.dp)) }
            }
        }
        val d = BtColorTokens.dark
        val px = onNodeWithTag("ink").captureToImage().toPixelMap()
        assertEquals(d.ink, px[15, 0], "top arm, last pixel of 14 + 2")
        assertEquals(d.surface, px[16, 0], "top arm ends at 16 px")
        assertEquals(d.ink, px[1, 44], "stem, 2 px wide")
        assertEquals(d.surface, px[2, 44])
        assertEquals(d.ink, px[px.width - 16, px.height - 1], "bottom arm of ]")
        assertEquals(d.ink, px[px.width - 1, 44], "stem of ]")
        assertEquals(d.signal, onNodeWithTag("sel").captureToImage().toPixelMap()[0, 44], "selected stroke is signal")
    }

    @Test fun bracketsStretchedInARowAreEqualHeight() = runComposeUiTest {
        setBtContent {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Bracket(Modifier.testTag("a").fillMaxHeight(), label = "Fmax, post-route") { BtText("450 MHz", style = Bt.type.display) }
                Bracket(Modifier.testTag("b").fillMaxHeight(), label = "REQ-DMA-004", selected = true) {
                    BtText("The core shall assert irq_o within 4 clock cycles of a descriptor completing.", Modifier.width(352.dp), style = Bt.type.body)
                }
            }
        }
        // As in the reference: 24 + 16 + 8 + two 26px body lines + 24 = 124 for both.
        onNodeWithTag("a").assertHeightIsEqualTo(124.dp)
        onNodeWithTag("b").assertHeightIsEqualTo(124.dp)
    }
}
