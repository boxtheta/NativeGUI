package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import org.boxtheta.ui.components.primitives.OverlayAlign
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MenuTest {
    private class Log {
        val selected = mutableListOf<String>()
        val opens = mutableListOf<Boolean>()
    }

    private fun items(log: Log) = listOf(
        MenuItem.Action("pdf", "Datasheet (PDF)", shortcut = "⌘E", onSelect = { log.selected += "item:pdf" }),
        MenuItem.Action("csv", "Utilization (CSV)"),
        MenuItem.Action("vcd", "Waveform (VCD)", enabled = false),
        MenuItem.Separator,
        MenuItem.Action("del", "Delete run", danger = true),
    )

    private fun ComposeUiTest.menu(log: Log = Log()) {
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Column {
                    Button("Before", {}, Modifier.testTag("before"))
                    Menu("Export", items(log), Modifier.testTag("menu"), onSelect = { log.selected += it }, onOpenChange = { log.opens += it })
                    Button("After", {}, Modifier.testTag("after"))
                }
            }
        }
    }

    private fun ComposeUiTest.trigger() = onNode(hasText("Export") and hasClickAction())
    private fun ComposeUiTest.item(label: String) = onNode(hasText(label) and hasClickAction())
    private fun SemanticsNodeInteraction.press(a: Key, b: Key? = null) = performKeyInput { listOfNotNull(a, b).forEach { pressKey(it) } }

    private fun ComposeUiTest.openWithKey(key: Key) {
        trigger().requestFocus()
        trigger().press(key)
        waitForIdle()
    }

    @Test fun clickOpensAndFocusesTheFirstEnabledItem() = runComposeUiTest {
        val log = Log()
        menu(log)
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").assertIsFocused()
        assertEquals(listOf(true), log.opens)
    }

    @Test fun enterOpensFromTheKeyboard() = runComposeUiTest {
        menu()
        openWithKey(Key.Enter)
        item("Datasheet (PDF)").assertIsFocused()
    }

    @Test fun spaceOpensFromTheKeyboard() = runComposeUiTest {
        menu()
        openWithKey(Key.Spacebar)
        item("Datasheet (PDF)").assertIsFocused()
    }

    @Test fun arrowDownOpensOnTheFirstItemAndArrowUpOnTheLast() = runComposeUiTest {
        menu()
        openWithKey(Key.DirectionDown)
        item("Datasheet (PDF)").assertIsFocused()
        item("Datasheet (PDF)").press(Key.Escape)
        waitForIdle()
        openWithKey(Key.DirectionUp)
        item("Delete run").assertIsFocused()
    }

    @Test fun arrowsMoveSkipDisabledItemsAndWrap() = runComposeUiTest {
        menu()
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").press(Key.DirectionDown)
        item("Utilization (CSV)").assertIsFocused()
        item("Utilization (CSV)").press(Key.DirectionDown)
        item("Delete run").assertIsFocused() // over the disabled Waveform and the separator
        item("Delete run").press(Key.DirectionDown)
        item("Datasheet (PDF)").assertIsFocused() // wrapped
        item("Datasheet (PDF)").press(Key.DirectionUp)
        item("Delete run").assertIsFocused()
    }

    @Test fun homeAndEndGoToTheFirstAndLastItem() = runComposeUiTest {
        menu()
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").press(Key.MoveEnd)
        item("Delete run").assertIsFocused()
        item("Delete run").press(Key.MoveHome)
        item("Datasheet (PDF)").assertIsFocused()
    }

    @Test fun enterActivatesTheItemClosesAndReturnsFocusToTheTrigger() = runComposeUiTest {
        val log = Log()
        menu(log)
        openWithKey(Key.Enter)
        item("Datasheet (PDF)").press(Key.DirectionDown, Key.Enter)
        waitForIdle()
        assertEquals(listOf("csv"), log.selected)
        item("Utilization (CSV)").assertDoesNotExist()
        trigger().assertIsFocused()
    }

    @Test fun spaceActivatesAndTheItemsOwnOnSelectRunsFirst() = runComposeUiTest {
        val log = Log()
        menu(log)
        openWithKey(Key.Enter)
        item("Datasheet (PDF)").press(Key.Spacebar)
        waitForIdle()
        assertEquals(listOf("item:pdf", "pdf"), log.selected)
        trigger().assertIsFocused()
    }

    @Test fun aChosenItemRunsAfterTheMenuHasClosed() = runComposeUiTest {
        val told = mutableListOf<String>()
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Menu("Export", listOf(MenuItem.Action("pdf", "Datasheet", onSelect = { told += "item" })), onSelect = { told += "menu $it" }, onOpenChange = { told += "open $it" })
            }
        }
        openWithKey(Key.Enter)
        item("Datasheet").press(Key.Enter)
        waitForIdle()
        assertEquals(listOf("open true", "open false", "item", "menu pdf"), told)
    }

    @Test fun aDialogThatAChosenItemOpensHasTheFocus() = runComposeUiTest {
        var asks by mutableStateOf(false)
        setBtContent {
            Box(Modifier.fillMaxSize()) {
                Menu("Export", listOf(MenuItem.Action("ask", "Ask", onSelect = { asks = true })))
                Dialog("Really?", open = asks, onClose = { asks = false }, actions = { Button("Yes", { asks = false }, Modifier.testTag("yes")) }) { }
            }
        }
        openWithKey(Key.Enter)
        item("Ask").press(Key.Enter)
        waitForIdle()
        item("Ask").assertDoesNotExist()
        onNode(isFocused() and hasClickAction() and hasAnyAncestor(isRoot() and hasAnyDescendant(hasTestTag("yes")))).assertExists()
        onNode(hasTestTag("yes")).press(Key.Escape)
        waitForIdle()
        onNode(hasTestTag("yes")).assertDoesNotExist()
        trigger().assertIsFocused()
    }

    @Test fun escClosesAndReturnsFocusToTheTrigger() = runComposeUiTest {
        val log = Log()
        menu(log)
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").press(Key.Escape)
        waitForIdle()
        item("Datasheet (PDF)").assertDoesNotExist()
        trigger().assertIsFocused()
        assertEquals(listOf(true, false), log.opens)
        assertTrue(log.selected.isEmpty())
    }

    @Test fun tabClosesAndMovesOnFromTheTrigger() = runComposeUiTest {
        menu()
        openWithKey(Key.Enter)
        item("Datasheet (PDF)").press(Key.Tab)
        waitForIdle()
        item("Datasheet (PDF)").assertDoesNotExist()
        onNode(hasTestTag("after")).assertIsFocused()
    }

    @Test fun shiftTabClosesAndMovesBack() = runComposeUiTest {
        menu()
        openWithKey(Key.Enter)
        item("Datasheet (PDF)").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        waitForIdle()
        item("Datasheet (PDF)").assertDoesNotExist()
        onNode(hasTestTag("before")).assertIsFocused()
    }

    @Test fun clickOutsideCloses() = runComposeUiTest {
        val log = Log()
        menu(log)
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").assertExists()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(700f, 500f)) }
        waitForIdle()
        item("Datasheet (PDF)").assertDoesNotExist()
        assertEquals(listOf(true, false), log.opens)
    }

    @Test fun clickingTheTriggerAgainCloses() = runComposeUiTest {
        menu()
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").assertExists()
        trigger().performClick()
        waitForIdle()
        item("Datasheet (PDF)").assertDoesNotExist()
    }

    @Test fun clickActivatesAndADisabledItemDoesNothing() = runComposeUiTest {
        val log = Log()
        menu(log)
        trigger().performClick()
        waitForIdle()
        onNode(hasText("Waveform (VCD)")).performClick()
        waitForIdle()
        assertTrue(log.selected.isEmpty())
        item("Delete run").performClick()
        waitForIdle()
        assertEquals(listOf("del"), log.selected)
        item("Delete run").assertDoesNotExist()
    }

    @Test fun controlledOpenFollowsTheOwner() = runComposeUiTest {
        var open by mutableStateOf(true)
        val asked = mutableListOf<Boolean>()
        setBtContent {
            Box(Modifier.fillMaxSize()) { Menu("Export", items(Log()), open = open, onOpenChange = { asked += it }) }
        }
        item("Datasheet (PDF)").assertExists()
        onNode(hasText("Datasheet (PDF)") and hasClickAction()).press(Key.Escape) // focus is in the list: Esc reaches it
        waitForIdle()
        assertEquals(listOf(false), asked)
        item("Datasheet (PDF)").assertExists() // the owner keeps it open
        open = false
        waitForIdle()
        item("Datasheet (PDF)").assertDoesNotExist()
    }

    @Test fun triggerExposesItsExpandedState() = runComposeUiTest {
        menu()
        trigger().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        trigger().performClick()
        waitForIdle()
        trigger().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    @Test fun listGeometryFollowsTheReference() {
        val r = BtRenderer.render(400, dark = true, scale = 2) {
            Menu("Export", items(Log()), open = true, align = OverlayAlign.Start)
        }
        fun boxes(cls: String) = r.boxes.filter { it.cls == cls }
        val trigger = boxes("bt-btn").single()
        val list = boxes("bt-menu-list").single()
        // reference/captures.json Menu: list 4px under the trigger, 200 × 145; items 200 × 32; separator 1px; Kbd 25.2 × 19
        assertEquals(trigger.y + trigger.h + 4f, list.y)
        assertEquals(200f, list.w)
        assertEquals(145f, list.h)
        assertEquals(listOf(32f, 32f, 32f, 32f), boxes("bt-menu-item").map { it.h })
        assertEquals(1f, boxes("bt-menu-sep").single().h)
        val kbd = boxes("bt-kbd").single()
        assertEquals(19f, kbd.h)
        assertTrue(kbd.w in 25f..26.5f, "kbd width ${kbd.w}")
        assertTrue(trigger.w in 99.5f..101f, "trigger width ${trigger.w}") // reference 99.81
    }
}
