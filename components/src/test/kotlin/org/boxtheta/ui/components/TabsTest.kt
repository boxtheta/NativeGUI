package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
class TabsTest {
    private fun items(disabledRegs: Boolean = false) = listOf(
        TabItem("overview", "Overview") { BtText("Summary.") },
        TabItem("ports", "Ports", count = 14) { BtText("14 ports across 2 clock domains.") },
        TabItem("regs", "Registers", count = 9, enabled = !disabledRegs) { BtText("Register map.") },
        TabItem("timing", "Timing") { BtText("Timing.") },
    )

    /** before | the tabs | after */
    @Composable
    private fun Host(changes: MutableList<String>, items: List<TabItem> = items(), defaultValue: String? = "ports") {
        Column {
            Box(Modifier.size(10.dp).testTag("before").focusable())
            Tabs(items, Modifier.testTag("tabs"), onChange = { changes += it }, defaultValue = defaultValue, label = "Core views")
            Box(Modifier.size(10.dp).testTag("after").focusable())
        }
    }

    private fun ComposeUiTest.tab(label: String): SemanticsNodeInteraction = onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

    private fun ComposeUiTest.press(label: String, key: Key) {
        tab(label).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun defaultValueChoosesTheTabAndShowsItsPanel() = runComposeUiTest {
        setBtContent { Host(mutableListOf()) }
        tab("Ports").assertIsSelected()
        tab("Overview").assertIsNotSelected()
        onNodeWithText("14 ports across 2 clock domains.").assertExists()
        onNodeWithText("Summary.").assertDoesNotExist()
    }

    @Test fun firstTabWithoutDefault() = runComposeUiTest {
        setBtContent { Host(mutableListOf(), defaultValue = null) }
        tab("Overview").assertIsSelected()
        onNodeWithText("Summary.").assertExists()
    }

    @Test fun clickChoosesAndSwapsThePanel() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        tab("Timing").performClick()
        waitForIdle()
        tab("Timing").assertIsSelected()
        tab("Ports").assertIsNotSelected()
        onNodeWithText("Timing.").assertExists()
        onNodeWithText("14 ports across 2 clock domains.").assertDoesNotExist()
        assertEquals(listOf("timing"), changes)
    }

    @Test fun tabListIsOneTabStopThenThePanel() = runComposeUiTest {
        setBtContent { Host(mutableListOf()) }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        tab("Ports").assertIsFocused()
        press("Ports", Key.Tab)
        onNode(SemanticsMatcher.expectValue(TabPanelOf, "ports")).assertIsFocused()
        onNode(SemanticsMatcher.expectValue(TabPanelOf, "ports")).performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun rightAndLeftMoveAndChooseAndWrap() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        tab("Ports").requestFocus()
        press("Ports", Key.DirectionRight)
        tab("Registers").assertIsFocused().assertIsSelected()
        onNodeWithText("Register map.").assertExists()
        press("Registers", Key.DirectionRight)
        press("Timing", Key.DirectionRight)
        tab("Overview").assertIsFocused().assertIsSelected()
        press("Overview", Key.DirectionLeft)
        tab("Timing").assertIsFocused().assertIsSelected()
        assertEquals(listOf("regs", "timing", "overview", "timing"), changes)
    }

    @Test fun homeAndEndChooseTheEnds() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        tab("Ports").requestFocus()
        press("Ports", Key.MoveEnd)
        tab("Timing").assertIsFocused().assertIsSelected()
        press("Timing", Key.MoveHome)
        tab("Overview").assertIsFocused().assertIsSelected()
        assertEquals(listOf("timing", "overview"), changes)
    }

    @Test fun upAndDownAreLeftToTheParent() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        tab("Ports").requestFocus()
        press("Ports", Key.DirectionDown)
        tab("Ports").assertIsSelected()
        assertEquals(emptyList(), changes)
    }

    @Test fun disabledTabsAreSkippedAndNotClickable() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes, items(disabledRegs = true)) }
        tab("Registers").assertIsNotEnabled()
        tab("Ports").requestFocus()
        press("Ports", Key.DirectionRight)
        tab("Timing").assertIsFocused().assertIsSelected()
        press("Timing", Key.DirectionLeft)
        tab("Ports").assertIsFocused()
        tab("Registers").performClick()
        waitForIdle()
        assertEquals(listOf("timing", "ports"), changes)
    }

    @Test fun controlledValueStaysWithTheOwner() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Tabs(items(), value = "overview", onChange = { changes += it }) }
        tab("Timing").performClick()
        waitForIdle()
        assertEquals(listOf("timing"), changes)
        tab("Overview").assertIsSelected()
        onNodeWithText("Summary.").assertExists()
    }

    @Test fun aTabWithoutContentShowsNoPanel() = runComposeUiTest {
        setBtContent { Tabs(listOf(TabItem("a", "Alpha"), TabItem("b", "Beta"))) }
        tab("Alpha").assertIsSelected()
        onNode(SemanticsMatcher.keyIsDefined(TabPanelOf)).assertDoesNotExist()
    }

    @Test fun tabSemanticsAndCount() = runComposeUiTest {
        setBtContent { Host(mutableListOf()) }
        onNode(hasContentDescription("Core views")).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        tab("Ports").assert(hasText("14"))
        onNode(SemanticsMatcher.expectValue(TabPanelOf, "ports")).assertExists()
    }

    @Test fun geometryAndChosenUnderline() = runComposeUiTest {
        setBtContent { Tabs(items(), Modifier.testTag("tabs").width(600.dp), defaultValue = "overview") }
        // .bt-tab: 40 px; tab list 41 px with its border; "Overview" 8 × 7.8 + 2 × 12 padding = 86.4 px.
        tab("Overview").assertHeightIsEqualTo(40.dp).assertWidthIsEqualTo(86.dp)
        val light = BtColorTokens.light
        val px = onNodeWithTag("tabs").captureToImage().toPixelMap()
        assertEquals(light.signal, px[40, 39]) // the visible pixel of the underline
        assertEquals(light.line, px[40, 40]) // the tab list's border stays under it
        assertEquals(light.line, px[200, 40])
        assertEquals(light.surface, px[200, 39])
    }
}
