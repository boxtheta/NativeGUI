package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.PaginationEntry.Gap
import org.boxtheta.ui.components.PaginationEntry.Page
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PaginationTest {
    private fun ComposeUiTest.page(n: Int): SemanticsNodeInteraction = onNode(hasContentDescription("Page $n"))
    private fun ComposeUiTest.previous(): SemanticsNodeInteraction = onNode(hasText("← Previous"))
    private fun ComposeUiTest.next(): SemanticsNodeInteraction = onNode(hasText("Next →"))
    private val current = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Current page")

    @Test fun pageListFollowsBundleJs() {
        assertEquals(listOf(Page(1), Gap(false), Page(6), Page(7), Page(8), Gap(true), Page(24)), paginationItems(7, 24))
        assertEquals(listOf(Page(1), Page(2), Gap(true), Page(24)), paginationItems(1, 24))
        assertEquals(listOf(Page(1), Page(2), Page(3), Gap(true), Page(24)), paginationItems(2, 24))
        assertEquals(listOf(Page(1), Page(2), Page(3), Page(4), Gap(true), Page(24)), paginationItems(3, 24))
        assertEquals(listOf(Page(1), Gap(false), Page(23), Page(24)), paginationItems(24, 24))
        assertEquals(listOf(Page(1), Gap(false), Page(22), Page(23), Page(24)), paginationItems(23, 24))
        assertEquals(listOf(Page(1)), paginationItems(1, 1))
        assertEquals(listOf(Page(1), Page(2)), paginationItems(1, 2))
        assertEquals(listOf(Page(1), Page(2), Page(3), Page(4), Page(5)), paginationItems(3, 5))
    }

    @Test fun showsFirstLastCurrentNeighboursAndGaps() = runComposeUiTest {
        setBtContent { Pagination(24, defaultPage = 7) }
        listOf(1, 6, 7, 8, 24).forEach { page(it).assertExists() }
        listOf(2, 5, 9, 23).forEach { page(it).assertDoesNotExist() }
        onAllNodesWithText("…").assertCountEquals(0) // the gaps are hidden from assistive technology
        page(7).assert(current)
        page(6).assert(!current)
    }

    @Test fun clickAPageChoosesIt() = runComposeUiTest {
        val changes = mutableListOf<Int>()
        setBtContent { Pagination(24, defaultPage = 7, onChange = { changes += it }) }
        page(24).performClick()
        waitForIdle()
        page(24).assert(current)
        page(23).assertExists()
        page(7).assertDoesNotExist()
        assertEquals(listOf(24), changes)
    }

    @Test fun previousAndNextStep() = runComposeUiTest {
        val changes = mutableListOf<Int>()
        setBtContent { Pagination(24, defaultPage = 7, onChange = { changes += it }) }
        next().performClick()
        waitForIdle()
        page(8).assert(current)
        previous().performClick()
        previous().performClick()
        waitForIdle()
        page(6).assert(current)
        assertEquals(listOf(8, 7, 6), changes)
    }

    @Test fun endsDisablePreviousAndNext() = runComposeUiTest {
        val changes = mutableListOf<Int>()
        setBtContent {
            Column {
                Pagination(5, Modifier.testTag("first"), defaultPage = 1, onChange = { changes += it })
            }
        }
        previous().assertIsNotEnabled()
        next().assertIsEnabled()
        previous().performClick()
        waitForIdle()
        assertEquals(emptyList(), changes)
        page(5).performClick()
        waitForIdle()
        next().assertIsNotEnabled()
        previous().assertIsEnabled()
        assertEquals(listOf(5), changes)
    }

    @Test fun everyEnabledButtonIsATabStop() = runComposeUiTest {
        setBtContent {
            Column {
                Box(Modifier.size(10.dp).testTag("before").focusable())
                Pagination(24, defaultPage = 1)
                Box(Modifier.size(10.dp).testTag("after").focusable())
            }
        }
        onNodeWithTag("before").requestFocus()
        val order = listOf(page(1), page(2), page(24), next())
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) } // ← Previous is disabled: skipped
        waitForIdle()
        order.forEachIndexed { i, node ->
            node.assertIsFocused()
            node.performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            if (i == order.lastIndex) onNodeWithTag("after").assertIsFocused()
        }
    }

    @Test fun enterAndSpaceActivate() = runComposeUiTest {
        val changes = mutableListOf<Int>()
        setBtContent { Pagination(24, defaultPage = 7, onChange = { changes += it }) }
        page(8).requestFocus()
        page(8).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        next().requestFocus()
        next().performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(listOf(8, 9), changes)
        page(9).assert(current)
    }

    @Test fun controlledPageStaysWithTheOwner() = runComposeUiTest {
        val changes = mutableListOf<Int>()
        setBtContent { Pagination(24, page = 3, onChange = { changes += it }) }
        next().performClick()
        waitForIdle()
        assertEquals(listOf(4), changes)
        page(3).assert(current)
    }

    @Test fun controlledByState() = runComposeUiTest {
        setBtContent {
            var p by remember { mutableIntStateOf(10) }
            Pagination(24, page = p, onChange = { p = it })
        }
        next().performClick()
        waitForIdle()
        page(11).assert(current)
    }

    @Test fun navSemantics() = runComposeUiTest {
        setBtContent { Pagination(24, Modifier.testTag("pager"), defaultPage = 7) }
        onNodeWithTag("pager").assert(hasContentDescription("Pagination"))
    }

    @Test fun geometryAndCurrentBlock() = runComposeUiTest {
        setBtContent { Pagination(24, Modifier.testTag("pager"), defaultPage = 7) }
        // ← Previous: 10 × 7.8 + 2 × 12 + 2 = 104 px; numbers at least 32 px; "24": 15.6 + 16 + 2 = 33.6 px
        previous().assertWidthIsEqualTo(104.dp).assertHeightIsEqualTo(32.dp)
        page(7).assertWidthIsEqualTo(32.dp).assertHeightIsEqualTo(32.dp)
        page(24).assertWidthIsEqualTo(34.dp)
        val light = BtColorTokens.light
        val px = page(7).captureToImage().toPixelMap()
        assertEquals(light.ink, px[3, 3]) // the current page is an ink block
        val rest = page(6).captureToImage().toPixelMap()
        assertEquals(light.surface, rest[3, 3])
    }
}
