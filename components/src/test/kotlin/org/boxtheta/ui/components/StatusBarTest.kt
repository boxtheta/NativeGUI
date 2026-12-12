package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class StatusBarTest {
    private val facts = listOf(
        StatusBarItem("Entries", "9"),
        StatusBarItem("Segments", "12 / 64"),
        StatusBarItem("Depth", "4 / 16", align = StatusBarAlign.End),
    )

    @Test fun isAGroupNamedStatusOrByLabel() = runComposeUiTest {
        setBtContent {
            androidx.compose.foundation.layout.Column {
                StatusBar(facts)
                StatusBar(facts, label = "Log status")
            }
        }
        onNode(hasContentDescription("Status")).assert(SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true))
        onNode(hasContentDescription("Log status")).assert(SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true))
    }

    @Test fun eachItemIsReadAsItsLabelAndValue() = runComposeUiTest {
        setBtContent { StatusBar(facts) }
        val texts = onNodeWithText("Segments").fetchSemanticsNode().config[SemanticsProperties.Text].map { it.text }
        assertEquals(listOf("Segments", "12 / 64"), texts)
        onNodeWithText("Entries").assert(hasText("9"))
    }

    @Test fun itReportsAndNeverActs() = runComposeUiTest {
        setBtContent { StatusBar(facts) { StatusPill(Status.Nominal, text = "Read-write") } }
        assertEquals(0, onAllNodes(isFocusable()).fetchSemanticsNodes().size)
        assertTrue(onAllNodes(hasText("Read-write")).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun endItemsAndExtraContentSitAtTheFarEnd() = runComposeUiTest {
        setBtContent {
            Box(Modifier.width(800.dp)) {
                StatusBar(facts, Modifier.testTag("bar")) { BtText("RW", Modifier.testTag("extra")) }
            }
        }
        val bar = onNodeWithTag("bar").getUnclippedBoundsInRoot()
        val extra = onNodeWithTag("extra").getUnclippedBoundsInRoot()
        val depth = onNodeWithText("Depth").getUnclippedBoundsInRoot()
        val segments = onNodeWithText("Segments").getUnclippedBoundsInRoot()
        assertEquals(bar.right - 16.dp, extra.right) // `padding: space-1 space-4`
        assertEquals(extra.left - 24.dp, depth.right) // `gap: space-6`
        assertTrue(depth.left - segments.right > 24.dp, "the gap pushes the end items away")
        assertEquals(onNodeWithText("Entries").getUnclippedBoundsInRoot().left, bar.left + 16.dp)
    }

    @Test fun oneRowIs28HighOrAsTallAsAPillValue() = runComposeUiTest {
        setBtContent {
            androidx.compose.foundation.layout.Column {
                StatusBar(facts, Modifier.testTag("text"))
                StatusBar(facts, Modifier.testTag("pill")) { StatusPill(Status.Caution, text = "Degraded") }
            }
        }
        // 20 px line + 2 × 4 px padding + 1 px hairline = 29 ≥ the 28 px minimum.
        onNodeWithTag("text").assertHeightIsEqualTo(29.dp)
        onNodeWithTag("pill").assertHeightIsEqualTo(33.dp) // the 24 px pill sets the row
    }

    @Test fun itWrapsOnANarrowWidthWithoutBreakingAnItem() = runComposeUiTest {
        setBtContent {
            Box(Modifier.width(200.dp)) { StatusBar(facts, Modifier.testTag("bar")) }
        }
        val bar = onNodeWithTag("bar").getUnclippedBoundsInRoot()
        assertEquals(200.dp, bar.right - bar.left)
        val entries = onNodeWithText("Entries").getUnclippedBoundsInRoot()
        val segments = onNodeWithText("Segments").getUnclippedBoundsInRoot()
        assertTrue(segments.top >= entries.bottom + 4.dp, "Segments goes to the next line, space-1 below")
        onNodeWithText("Segments").assertHeightIsEqualTo(20.dp) // label and value stay on one line
    }

    @Test fun aValueCanBeAPillAndALabelCanBeOmitted() = runComposeUiTest {
        setBtContent {
            StatusBar(
                listOf(
                    StatusBarItem(null, "UTF-8"),
                    StatusBarItem("Link", { StatusPill(Status.Fault, text = "Down") }),
                ),
            )
        }
        val link = onNodeWithText("Link").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.map { it.text }
        assertEquals(listOf("Link", "Down"), link)
        onNodeWithText("UTF-8").assertWidthIsEqualTo(36.dp) // 5 × 7.2 px advance of mono 12 px
    }
}
