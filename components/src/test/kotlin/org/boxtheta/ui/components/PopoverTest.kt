package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class PopoverTest {
    private val pane = SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Segment detail")

    /** A Popover with two buttons in its panel (or [empty]), between a button before and one after. */
    private fun ComposeUiTest.popover(opens: MutableList<Boolean> = mutableListOf(), empty: Boolean = false, defaultOpen: Boolean = false) {
        setBtContent {
            Column(Modifier.fillMaxSize().padding(16.dp)) {
                Button("Before", {}, Modifier.testTag("before"))
                Popover(
                    "Segment detail",
                    trigger = { Button("Segment 12", { toggle() }, Modifier.testTag("trigger")) },
                    defaultOpen = defaultOpen,
                    onOpenChange = { opens += it },
                ) {
                    if (empty) BtText("Sequence 41") else Column {
                        Button("Compact", {}, Modifier.testTag("first"))
                        Button("Drop", {}, Modifier.testTag("last"))
                    }
                }
                Button("After", {}, Modifier.testTag("after"))
            }
        }
    }

    private fun ComposeUiTest.panel() = onNode(pane)
    private fun ComposeUiTest.tag(t: String) = onNode(hasTestTag(t))
    private fun SemanticsNodeInteraction.press(a: Key, b: Key? = null) = performKeyInput { listOfNotNull(a, b).forEach { pressKey(it) } }

    private fun ComposeUiTest.openByClick() {
        tag("trigger").performClick()
        waitForIdle()
    }

    @Test fun clickOnTheTriggerOpensAndFocusMovesIn() = runComposeUiTest {
        val opens = mutableListOf<Boolean>()
        popover(opens)
        panel().assertDoesNotExist()
        openByClick()
        panel().assertExists()
        tag("first").assertIsFocused()
        assertEquals(listOf(true), opens)
    }

    @Test fun enterOnTheTriggerOpens() = runComposeUiTest {
        popover()
        tag("trigger").requestFocus()
        tag("trigger").press(Key.Enter)
        waitForIdle()
        panel().assertExists()
    }

    @Test fun clickOnTheTriggerAgainCloses() = runComposeUiTest {
        val opens = mutableListOf<Boolean>()
        popover(opens)
        openByClick()
        openByClick()
        panel().assertDoesNotExist()
        assertEquals(listOf(true, false), opens)
    }

    @Test fun escClosesAndReturnsFocusToTheTrigger() = runComposeUiTest {
        popover()
        openByClick()
        tag("first").press(Key.Escape)
        waitForIdle()
        panel().assertDoesNotExist()
        tag("trigger").assertIsFocused()
    }

    @Test fun escClosesAPanelWithNothingFocusable() = runComposeUiTest {
        popover(empty = true)
        tag("trigger").requestFocus()
        tag("trigger").press(Key.Enter)
        waitForIdle()
        panel().assertExists()
        onNode(hasText("Sequence 41")).press(Key.Escape)
        waitForIdle()
        panel().assertDoesNotExist()
        tag("trigger").assertIsFocused()
    }

    @Test fun clickOutsideCloses() = runComposeUiTest {
        val opens = mutableListOf<Boolean>()
        popover(opens)
        openByClick()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(700f, 500f)) }
        waitForIdle()
        panel().assertDoesNotExist()
        assertEquals(listOf(true, false), opens)
    }

    @Test fun tabMovesThroughThePanelThenClosesAndMovesOn() = runComposeUiTest {
        popover()
        openByClick()
        tag("first").press(Key.Tab)
        waitForIdle()
        tag("last").assertIsFocused()
        tag("last").press(Key.Tab)
        waitForIdle()
        panel().assertDoesNotExist()
        tag("after").assertIsFocused()
    }

    @Test fun shiftTabBeforeTheFirstElementClosesAndReturnsToTheTrigger() = runComposeUiTest {
        popover()
        openByClick()
        tag("first").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        waitForIdle()
        panel().assertDoesNotExist()
        tag("trigger").assertIsFocused()
    }

    @Test fun defaultOpenStartsOpen() = runComposeUiTest {
        popover(defaultOpen = true)
        panel().assertExists()
    }

    @Test fun controlledOpenFollowsTheOwner() = runComposeUiTest {
        var open by mutableStateOf(true)
        val asked = mutableListOf<Boolean>()
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Popover(
                    "Segment detail",
                    trigger = { Button("Segment 12", { toggle() }, Modifier.testTag("trigger")) },
                    open = open,
                    onOpenChange = { asked += it },
                ) { Button("Compact", {}, Modifier.testTag("first")) }
            }
        }
        panel().assertExists()
        tag("first").press(Key.Escape)
        waitForIdle()
        assertEquals(listOf(false), asked)
        panel().assertExists() // the owner keeps it open
        open = false
        waitForIdle()
        panel().assertDoesNotExist()
    }

    @Test fun triggerExposesTheExpandedState() = runComposeUiTest {
        popover()
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand)).assertExists()
        openByClick()
        onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).assertExists()
    }

    @Test fun panelGeometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = false, scale = 1) {
            Box(Modifier.padding(16.dp)) {
                Popover("Segment detail", trigger = { Button("Segment 12", { toggle() }) }, defaultOpen = true) {
                    DescriptionList(
                        listOf(DescriptionItem("Sequence", "41", mono = true), DescriptionItem("Live records", "118 of 204", mono = true)),
                        layout = DescriptionListLayout.Stacked,
                    )
                }
            }
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json Popover: trigger 112 × 36 at (16, 16); panel 4px under it, 232 × 147; dl 200 wide, 16px in
        val trigger = box("bt-popover")
        val panel = box("bt-popover-panel")
        assertEquals(16f, panel.x)
        assertEquals(trigger.y + trigger.h + 4f, panel.y)
        assertEquals(232f, panel.w)
        assertEquals(147f, panel.h, 1f)
        assertEquals(200f, box("bt-dl").w)
    }

    @Test fun topSideOpensAboveAndEndAlignsTheRightEdges() {
        val r = BtRenderer.render(600, dark = false, scale = 1, heightDp = 400) {
            Box(Modifier.padding(start = 300.dp, top = 300.dp)) {
                Popover(
                    "Segment detail",
                    trigger = { Button("Segment 12", { toggle() }) },
                    defaultOpen = true,
                    side = PopoverSide.Top,
                    align = OverlayAlign.End,
                ) { Box(Modifier.width(120.dp)) }
            }
        }
        val trigger = r.boxes.single { it.cls == "bt-popover" }
        val panel = r.boxes.single { it.cls == "bt-popover-panel" }
        assertEquals(trigger.y - 4f, panel.y + panel.h)
        assertEquals(trigger.x + trigger.w, panel.x + panel.w)
        assertEquals(232f, panel.w) // min-width 200 + padding
    }

    @Test fun topSideDoesNotFlipWhenThereIsNoRoom() {
        val r = BtRenderer.render(600, dark = false, scale = 1, heightDp = 400) {
            Box(Modifier.padding(start = 16.dp, top = 16.dp)) {
                Popover("Segment detail", trigger = { Button("Segment 12", { toggle() }) }, defaultOpen = true, side = PopoverSide.Top) {
                    Box(Modifier.width(120.dp))
                }
            }
        }
        val trigger = r.boxes.single { it.cls == "bt-popover" }
        val panel = r.boxes.single { it.cls == "bt-popover-panel" }
        assertEquals(0f, panel.y) // held at the window's top edge, not moved below the trigger
        assert(panel.y < trigger.y)
    }
}
