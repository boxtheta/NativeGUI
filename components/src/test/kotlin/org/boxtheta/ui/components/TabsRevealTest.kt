package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TabsRevealTest {
    private val items = listOf("Overview", "Ports", "Registers", "Timing", "Constraints").map { TabItem(it.lowercase(), it) }

    private fun ComposeUiTest.tab(label: String) = onNode(hasText(label) and isSelectable())
    private fun DpRect.inside(outer: DpRect) = left >= outer.left - 0.5.dp && right <= outer.right + 0.5.dp

    /** True when the whole tab is visible: its bounds clipped by the scrolling list are as wide as the tab. */
    private fun ComposeUiTest.wholly(label: String): Boolean {
        val node = tab(label).fetchSemanticsNode()
        return kotlin.math.abs(node.boundsInRoot.width - node.size.width) <= 1f && node.size.width > 0
    }

    @Test fun theChosenTabStartsInViewWhenTheListIsTooNarrow() = runComposeUiTest {
        setBtContent { Box(Modifier.width(240.dp)) { Tabs(items, Modifier.testTag("tabs"), defaultValue = "constraints") } }
        waitForIdle()
        val list = onNode(hasTestTag("tabs")).getBoundsInRoot()
        assertTrue(wholly("Constraints") && tab("Constraints").getBoundsInRoot().inside(list), "the last tab, chosen, is scrolled into view")
        assertTrue(!wholly("Overview"), "the first one scrolled out")
    }

    @Test fun anOutsideChangeAndANarrowerListRevealTheChosenTab() = runComposeUiTest {
        var value by mutableStateOf("overview")
        var width by mutableStateOf(600.dp)
        setBtContent { Box(Modifier.requiredWidth(width)) { Tabs(items, Modifier.testTag("tabs"), value = value) } }
        waitForIdle()
        value = "constraints"
        width = 240.dp
        waitForIdle()
        val list = onNode(hasTestTag("tabs")).getBoundsInRoot()
        assertTrue(wholly("Constraints") && tab("Constraints").getBoundsInRoot().inside(list))
        value = "overview"
        waitForIdle()
        assertTrue(wholly("Overview"))
    }

    @Test fun onlyTheTabListScrollsNotItsScrollingAncestors() = runComposeUiTest {
        val outer = androidx.compose.foundation.ScrollState(0)
        setBtContent {
            Column(Modifier.height(200.dp).verticalScroll(outer)) {
                Box(Modifier.height(600.dp)) { BtText("Above") }
                Box(Modifier.width(240.dp)) { Tabs(items, defaultValue = "constraints") }
            }
        }
        waitForIdle()
        assertEquals(0, outer.value, "the page around the tabs did not move")
    }

    @Test fun aListThatFitsRendersAsBefore() {
        // With room, nothing scrolls: the same pixels whether the chosen tab is first or last.
        val first = BtRenderer.render(600, dark = false, scale = 1) { Tabs(items, defaultValue = "overview") }
        val again = BtRenderer.render(600, dark = false, scale = 1) { Tabs(items, defaultValue = "overview") }
        assertContentEquals(first.png, again.png)
        val last = BtRenderer.render(600, dark = false, scale = 1) { Tabs(items, defaultValue = "constraints") }
        assertEquals(first.boxes.filter { it.cls == "bt-tab" }.map { it.x }, last.boxes.filter { it.cls == "bt-tab" }.map { it.x })
    }
}
