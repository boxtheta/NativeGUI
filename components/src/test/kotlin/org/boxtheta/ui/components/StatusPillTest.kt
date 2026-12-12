package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class StatusPillTest {
    private fun text(s: String) = SemanticsMatcher.expectValue(SemanticsProperties.Text, listOf(AnnotatedString(s)))

    @Test fun readsTheWordAsWrittenNotTheGlyphOrUppercase() = runComposeUiTest {
        setBtContent {
            Column {
                StatusPill(Status.Nominal, Modifier.testTag("custom"), text = "Online")
                Status.entries.forEach { StatusPill(it, Modifier.testTag(it.name)) }
            }
        }
        onNodeWithTag("custom").assert(text("Online"))
        Status.entries.forEach { onNodeWithTag(it.name).assert(text(it.word)) }
        assertEquals(listOf("Nominal", "Caution", "Fault", "Standby", "Info"), Status.entries.map { it.word })
        assertEquals(listOf("●", "▲", "■", "○", "●"), Status.entries.map { it.glyph })
    }

    @Test fun contentBoxGeometryOfBundleCss() = runComposeUiTest {
        setBtContent { StatusPill(Status.Nominal, Modifier.testTag("p"), text = "Online") }
        // 22 + 2 × 1 border; 1 + 8 + (5.4 + 0.88) + 6 + 6 × (6.6 + 0.88) + 10 + 1 = 77.16 (browser 77.17).
        onNodeWithTag("p").assertHeightIsEqualTo(24.dp).assertWidthIsEqualTo(77.dp)
    }

    @Test fun oneColourTableForEveryStatus() = runComposeUiTest {
        val seen = mutableMapOf<Status, StatusColors>()
        setBtContent(dark = false) { Status.entries.forEach { seen[it] = it.colors() } }
        waitForIdle()
        val l = BtColorTokens.light
        assertEquals(l.nominal, seen.getValue(Status.Nominal).ink)
        assertEquals(l.cautionSoft, seen.getValue(Status.Caution).soft)
        assertEquals(l.fault, seen.getValue(Status.Fault).mark)
        assertEquals(l.inkMuted, seen.getValue(Status.Standby).ink)
        assertEquals(Color.Transparent, seen.getValue(Status.Standby).soft)
        assertEquals(l.inkFaint, seen.getValue(Status.Standby).mark) // .bt-gauge-standby
        assertEquals(l.signal, seen.getValue(Status.Info).ink)
    }

    @Test fun groundAndBorderFollowTheThemeAtRuntime() = runComposeUiTest {
        setBtContent(dark = true) { StatusPill(Status.Fault, Modifier.testTag("p")) }
        val px = onNodeWithTag("p").captureToImage().toPixelMap()
        assertEquals(BtColorTokens.dark.faultSoft, px[30, 3], "ground")
        assertEquals(BtColorTokens.dark.fault, px[30, 0], "1px border in the status colour")
    }
}
