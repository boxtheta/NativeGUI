package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
class SegmentedControlTest {
    private val theme = listOf(SelectOption("light", "Light"), SelectOption("dark", "Dark"), SelectOption("auto", "Auto", enabled = false), SelectOption("hc", "Contrast"))

    /** before | the control | after */
    @Composable
    private fun Host(
        changes: MutableList<String>,
        options: List<SelectOption> = listOf(SelectOption("Dec"), SelectOption("Hex"), SelectOption("Bin")),
        defaultValue: String? = "Hex",
        enabled: Boolean = true,
    ) {
        Column {
            Box(Modifier.size(10.dp).testTag("before").focusable())
            SegmentedControl("Radix", options, Modifier.testTag("group"), onChange = { changes += it }, defaultValue = defaultValue, enabled = enabled)
            Box(Modifier.size(10.dp).testTag("after").focusable())
        }
    }

    private fun ComposeUiTest.segment(label: String): SemanticsNodeInteraction = onNode(hasText(label))

    private fun ComposeUiTest.press(label: String, key: Key) {
        segment(label).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun clickChooses() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        segment("Hex").assertIsSelected()
        segment("Bin").performClick()
        waitForIdle()
        segment("Bin").assertIsSelected()
        segment("Hex").assertIsNotSelected()
        assertEquals(listOf("Bin"), changes)
    }

    @Test fun oneTabStopOnTheChosenSegment() = runComposeUiTest {
        setBtContent { Host(mutableListOf()) }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        segment("Hex").assertIsFocused()
        press("Hex", Key.Tab)
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun leftAndRightMoveAndChooseAndWrap() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        segment("Hex").requestFocus()
        press("Hex", Key.DirectionRight)
        segment("Bin").assertIsFocused().assertIsSelected()
        press("Bin", Key.DirectionRight)
        segment("Dec").assertIsFocused().assertIsSelected()
        press("Dec", Key.DirectionLeft)
        segment("Bin").assertIsFocused().assertIsSelected()
        assertEquals(listOf("Bin", "Dec", "Bin"), changes)
    }

    @Test fun upAndDownMoveToo() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        segment("Hex").requestFocus()
        press("Hex", Key.DirectionDown)
        segment("Bin").assertIsFocused()
        press("Bin", Key.DirectionUp)
        press("Hex", Key.DirectionUp)
        segment("Dec").assertIsFocused()
        assertEquals(listOf("Bin", "Hex", "Dec"), changes)
    }

    @Test fun homeAndEndChooseTheEnds() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes) }
        segment("Hex").requestFocus()
        press("Hex", Key.MoveEnd)
        segment("Bin").assertIsFocused().assertIsSelected()
        press("Bin", Key.MoveHome)
        segment("Dec").assertIsFocused().assertIsSelected()
        assertEquals(listOf("Bin", "Dec"), changes)
    }

    @Test fun disabledOptionsAreSkipped() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes, theme, defaultValue = "dark") }
        segment("Auto").assertIsNotEnabled()
        segment("Dark").requestFocus()
        press("Dark", Key.DirectionRight)
        segment("Contrast").assertIsFocused()
        press("Contrast", Key.DirectionLeft)
        segment("Dark").assertIsFocused()
        press("Dark", Key.MoveEnd)
        segment("Auto").performClick()
        waitForIdle()
        assertEquals(listOf("hc", "dark", "hc"), changes)
    }

    @Test fun aDisabledChoiceLeavesTheTabStopOnTheFirstEnabledSegment() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes, theme, defaultValue = "auto") }
        segment("Auto").assertIsSelected()
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        segment("Light").assertIsFocused()
        press("Light", Key.Spacebar)
        segment("Light").assertIsSelected()
        assertEquals(listOf("light"), changes)
    }

    @Test fun wholeControlDisabled() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { Host(changes, enabled = false) }
        listOf("Dec", "Hex", "Bin").forEach { segment(it).assertIsNotEnabled().assert(!isFocusable()) }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        segment("Bin").performClick()
        waitForIdle()
        assertEquals(emptyList(), changes)
    }

    @Test fun radioGroupSemantics() = runComposeUiTest {
        setBtContent { Host(mutableListOf()) }
        onNodeWithTag("group")
            .assert(hasContentDescription("Radix"))
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.SelectableGroup))
        segment("Dec").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).assertIsNotSelected()
    }

    @Test fun controlledValueStaysWithTheOwner() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), value = "Dec", onChange = { changes += it }) }
        segment("Bin").performClick()
        waitForIdle()
        assertEquals(listOf("Bin"), changes)
        segment("Dec").assertIsSelected()
        segment("Bin").assertIsNotSelected()
    }

    @Test fun sizesAndChosenFill() = runComposeUiTest {
        setBtContent {
            Column {
                SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), Modifier.testTag("md"), defaultValue = "Hex")
                SegmentedControl("Theme", listOf("Light", "Dark", "Auto"), Modifier.testTag("sm"), size = SegmentedControlSize.Sm)
            }
        }
        // Segments 47.41 + 48.41 + 48.41 px (3 × 7.8 text + 2 × 12 padding, + 1px border after the first) and the
        // 1px outer border: 146.22 px in the browser, edges placed on rounded cumulative positions here.
        onNodeWithTag("md").assertHeightIsEqualTo(36.dp).assertWidthIsEqualTo(146.dp)
        onNodeWithTag("sm").assertHeightIsEqualTo(28.dp).assertWidthIsEqualTo(146.dp) // 52 + 45.8 + 45.8 + 2 = 145.6
        segment("Hex").assertHeightIsEqualTo(34.dp)
        segment("Light").assertHeightIsEqualTo(26.dp).assertWidthIsEqualTo(52.dp)
        val light = BtColorTokens.light
        val px = onNodeWithTag("md").captureToImage().toPixelMap()
        assertEquals(light.ink, px[50, 4]) // inside the chosen "Hex", above its text
        assertEquals(light.surface, px[10, 4]) // "Dec" at rest
        assertEquals(light.lineStrong, px[0, 18]) // outer border
    }
}
