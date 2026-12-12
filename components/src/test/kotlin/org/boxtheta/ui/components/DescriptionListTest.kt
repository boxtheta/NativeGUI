package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class DescriptionListTest {
    private val items = listOf(
        DescriptionItem("Path", "hw/net/ifaces/eth0/mtu", mono = true),
        DescriptionItem("Type", "u32", mono = true),
        DescriptionItem("Stored", "Inline, in segment 12"),
    )

    @Test fun eachRowReadsAsTermColonDescription() = runComposeUiTest {
        setBtContent { DescriptionList(items, Modifier.testTag("dl")) }
        onNodeWithText("Path: hw/net/ifaces/eth0/mtu").assert(!isFocusable())
        onNodeWithText("Stored: Inline, in segment 12")
        // Terms are upper-cased on screen only; nothing is read twice.
        assertEquals(0, onAllNodesWithText("PATH", substring = true).fetchSemanticsNodes().size)
        assertEquals(1, onAllNodesWithText("u32", substring = true).fetchSemanticsNodes().size)
        onNodeWithTag("dl").assert(!isFocusable())
    }

    @Test fun rowsPutTheTermInAColumnOfThirtyPercentWithA120pxMinimum() = runComposeUiTest {
        val probes = List(2) { ProbeRecorder() }
        setBtContent {
            Column {
                CompositionLocalProvider(LocalProbeRecorder provides probes[0]) { DescriptionList(items, Modifier.width(968.dp)) }
                CompositionLocalProvider(LocalProbeRecorder provides probes[1]) { DescriptionList(items, Modifier.width(300.dp)) }
            }
        }
        waitForIdle()
        val wide = probes[0].boxes()
        val dl = wide.single { it.cls == "bt-dl" }
        val mono = wide.first { it.cls == "bt-dl-mono" }
        // 30% of 968 = 290.4, + space-4 gap (reference: dd at 306.39, 661.61 wide).
        assertEquals(306f, mono.x - dl.x, 0.6f)
        assertEquals(661.6f, mono.w, 0.6f)
        val rows = wide.filter { it.cls == "bt-dl-row" }
        assertEquals(listOf(38f, 37f, 37f), rows.map { it.h }) // ink rule on top of the first row; line rule under each
        val narrow = probes[1].boxes()
        assertEquals(136f, narrow.first { it.cls == "bt-dl-mono" }.x - narrow.single { it.cls == "bt-dl" }.x) // 120 minimum + 16
    }

    @Test fun stackedPutsTheTermAboveTheValue() = runComposeUiTest {
        val probes = ProbeRecorder()
        setBtContent {
            CompositionLocalProvider(LocalProbeRecorder provides probes) {
                DescriptionList(items, Modifier.width(280.dp), layout = DescriptionListLayout.Stacked)
            }
        }
        waitForIdle()
        val rows = probes.boxes().filter { it.cls == "bt-dl-row" }
        assertEquals(listOf(58f, 57f, 57f), rows.map { it.h }) // 8 + 20 + 20 + 8 + rules
        val mono = probes.boxes().first { it.cls == "bt-dl-mono" }
        assertEquals(0f, mono.x - rows[0].x)
        assertEquals(29f, mono.y - rows[0].y) // 1 rule + 8 + 20 term
    }

    @Test fun rulesAreInkOnTopAndLineBetweenRows() = runComposeUiTest {
        setBtContent(dark = true) { DescriptionList(items, Modifier.width(400.dp).testTag("dl")) }
        val img = onNodeWithTag("dl").captureToImage().toPixelMap()
        val dark = BtColorTokens.dark
        assertEquals(dark.ink, img[200, 0])
        assertEquals(dark.line, img[200, 37])
    }

    @Test fun measuresWithoutAWidthLimit() = runComposeUiTest {
        setBtContent {
            androidx.compose.foundation.layout.Row {
                DescriptionList(items, Modifier.width(androidx.compose.foundation.layout.IntrinsicSize.Max).testTag("dl"))
            }
        }
        val width = onNodeWithTag("dl").fetchSemanticsNode().size.width
        kotlin.test.assertTrue(width > 0, "width $width")
    }
}
