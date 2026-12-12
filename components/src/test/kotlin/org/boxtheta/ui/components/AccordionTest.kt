package org.boxtheta.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class AccordionTest {
    private val items = listOf(
        AccordionItem("a", "Which devices are supported?", "Any FPGA or ASIC flow.", defaultOpen = true),
        AccordionItem("b", "Do you deliver source code?", "Yes, under a source licence."),
        AccordionItem("c", "How is the IP verified?", "Constrained-random UVM."),
    )

    @Composable
    private fun Host(changes: MutableList<Set<String>> = mutableListOf(), list: List<AccordionItem> = items) {
        Column(Modifier.width(800.dp)) {
            Box(Modifier.size(10.dp).testTag("before").focusable())
            Accordion(list, onExpandedChange = { changes += it })
            Box(Modifier.size(10.dp).testTag("after").focusable())
        }
    }

    private fun ComposeUiTest.header(title: String): SemanticsNodeInteraction =
        onNode(hasText(title) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))

    private val expandable = SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)
    private val collapsible = SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)

    @Test fun defaultOpenShowsTheBody() = runComposeUiTest {
        setBtContent { Host() }
        onNodeWithText("Any FPGA or ASIC flow.").assertExists()
        onNodeWithText("Yes, under a source licence.").assertDoesNotExist()
        header("Which devices are supported?").assert(collapsible)
        header("Do you deliver source code?").assert(expandable)
    }

    @Test fun clickToggles() = runComposeUiTest {
        val changes = mutableListOf<Set<String>>()
        setBtContent { Host(changes) }
        header("Do you deliver source code?").performClick()
        waitForIdle()
        onNodeWithText("Yes, under a source licence.").assertExists()
        header("Do you deliver source code?").assert(collapsible)
        header("Which devices are supported?").performClick()
        waitForIdle()
        onNodeWithText("Any FPGA or ASIC flow.").assertDoesNotExist()
        assertEquals(listOf(setOf("a", "b"), setOf("b")), changes)
    }

    @Test fun sectionsOpenIndependently() = runComposeUiTest {
        setBtContent { Host() }
        header("Do you deliver source code?").performClick()
        header("How is the IP verified?").performClick()
        waitForIdle()
        listOf("Any FPGA or ASIC flow.", "Yes, under a source licence.", "Constrained-random UVM.").forEach { onNodeWithText(it).assertExists() }
    }

    @Test fun enterToggles() = runComposeUiTest {
        setBtContent { Host() }
        header("Do you deliver source code?").requestFocus()
        header("Do you deliver source code?").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithText("Yes, under a source licence.").assertExists()
        header("Do you deliver source code?").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithText("Yes, under a source licence.").assertDoesNotExist()
    }

    @Test fun spaceToggles() = runComposeUiTest {
        setBtContent { Host() }
        header("Which devices are supported?").requestFocus()
        header("Which devices are supported?").performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        onNodeWithText("Any FPGA or ASIC flow.").assertDoesNotExist()
        header("Which devices are supported?").assert(expandable)
    }

    @Test fun everyHeaderIsATabStop() = runComposeUiTest {
        setBtContent { Host() }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        header("Which devices are supported?").assertIsFocused()
        header("Which devices are supported?").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        header("Do you deliver source code?").assertIsFocused()
        header("Do you deliver source code?").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        header("How is the IP verified?").assertIsFocused()
        header("How is the IP verified?").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun controlsInAClosedBodyAreNotTabStops() = runComposeUiTest {
        val list = listOf(
            AccordionItem("x", { BtText("Closed section") }) { Button("Inside", {}, Modifier.testTag("inside")) },
        )
        setBtContent { Host(list = list) }
        onNodeWithTag("inside").assertDoesNotExist()
        header("Closed section").requestFocus()
        header("Closed section").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        // open: the button is the next Tab stop
        header("Closed section").performClick()
        waitForIdle()
        header("Closed section").requestFocus()
        header("Closed section").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("inside").assertIsFocused()
    }

    @Test fun controlledStateStaysWithTheOwner() = runComposeUiTest {
        val changes = mutableListOf<Set<String>>()
        setBtContent { Accordion(items, expandedIds = setOf("b"), onExpandedChange = { changes += it }) }
        onNodeWithText("Yes, under a source licence.").assertExists()
        onNodeWithText("Any FPGA or ASIC flow.").assertDoesNotExist() // defaultOpen ignored when controlled
        header("How is the IP verified?").performClick()
        waitForIdle()
        assertEquals(listOf(setOf("b", "c")), changes)
        onNodeWithText("Constrained-random UVM.").assertDoesNotExist()
    }

    @Test fun controlledByState() = runComposeUiTest {
        setBtContent {
            var open by remember { mutableStateOf(emptySet<String>()) }
            Accordion(items, expandedIds = open, onExpandedChange = { open = it })
        }
        header("How is the IP verified?").performClick()
        waitForIdle()
        onNodeWithText("Constrained-random UVM.").assertExists()
    }

    @Test fun expandActionsToggle() = runComposeUiTest {
        setBtContent { Host() }
        header("Do you deliver source code?").assert(expandable)
        header("Do you deliver source code?").performSemanticsAction(SemanticsActions.Expand)
        waitForIdle()
        onNodeWithText("Yes, under a source licence.").assertExists()
        header("Do you deliver source code?").performSemanticsAction(SemanticsActions.Collapse)
        waitForIdle()
        onNodeWithText("Yes, under a source licence.").assertDoesNotExist()
    }

    @Test fun summaryIs44pxTall() = runComposeUiTest {
        setBtContent { Host() }
        // padding 12 px + a 20 px line (JetBrains Mono 15 px, line-height normal) + 12 px
        header("Do you deliver source code?").assertHeightIsEqualTo(44.dp)
    }
}
