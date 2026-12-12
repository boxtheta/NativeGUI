package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class DrawerTest {
    private fun ComposeUiTest.drawer(
        events: MutableList<String>,
        side: DrawerSide = DrawerSide.Right,
        reducedMotion: Boolean = false,
        longBody: Boolean = false,
    ) {
        setBtContent(reducedMotion = reducedMotion) {
            var open by remember { mutableStateOf(false) }
            val trigger = remember { FocusRequester() }
            Box(Modifier.fillMaxSize()) {
                Button("Edit mtu", { open = true }, Modifier.testTag("trigger").focusRequester(trigger))
                Drawer(
                    "Edit mtu",
                    Modifier.testTag("drawer"),
                    open = open,
                    side = side,
                    onClose = { events += "close"; open = false },
                    returnFocus = trigger,
                    actions = {
                        Button("Cancel", { events += "cancel"; open = false }, Modifier.testTag("cancel"))
                        Button("Set value", { events += "set"; open = false }, Modifier.testTag("set"), variant = ButtonVariant.Primary)
                    },
                ) {
                    Column {
                        BtText("Maximum transmission unit of eth0.")
                        if (longBody) repeat(60) { BtText("Line $it", Modifier.testTag("line$it")) }
                    }
                }
            }
        }
    }

    private fun ComposeUiTest.close() = onNode(hasContentDescription("Close") and isFocusable())

    private fun ComposeUiTest.openFromKeyboard() {
        onNode(hasTestTag("trigger")).requestFocus()
        onNode(hasTestTag("trigger")).performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
    }

    @Test fun opensModalWithFocusOnItsFirstControl() = runComposeUiTest {
        drawer(mutableListOf())
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        onNode(isDialog()).assertExists()
        close().assertIsFocused()
    }

    @Test fun tabAndShiftTabAreTrappedInside() = runComposeUiTest {
        drawer(mutableListOf())
        openFromKeyboard()
        close().performKeyInput { pressKey(Key.Tab) }
        onNode(hasTestTag("cancel")).assertIsFocused()
        close().performKeyInput { pressKey(Key.Tab) }
        onNode(hasTestTag("set")).assertIsFocused()
        close().performKeyInput { pressKey(Key.Tab) }
        close().assertIsFocused()
        close().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        onNode(hasTestTag("set")).assertIsFocused()
    }

    @Test fun escCallsOnCloseAndFocusReturnsToTheTrigger() = runComposeUiTest {
        val events = mutableListOf<String>()
        drawer(events)
        openFromKeyboard()
        close().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(listOf("close"), events)
        onNode(isDialog()).assertDoesNotExist()
        onNode(hasTestTag("trigger")).assertIsFocused()
    }

    @Test fun closeButtonCallsOnCloseAndFocusReturns() = runComposeUiTest {
        val events = mutableListOf<String>()
        drawer(events)
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        close().performClick()
        waitForIdle()
        assertEquals(listOf("close"), events)
        onNode(hasTestTag("trigger")).assertIsFocused()
    }

    @Test fun aClickOnTheScrimDoesNothing() = runComposeUiTest {
        val events = mutableListOf<String>()
        drawer(events)
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(20f, 300f)) }
        waitForIdle()
        onNode(isDialog()).assertExists()
        assertTrue(events.isEmpty())
    }

    @Test fun withoutOnCloseEscDoesNothingAndThereIsNoCloseButton() = runComposeUiTest {
        setBtContent {
            Drawer("Run 4812", open = true) { Button("Inside", {}, Modifier.testTag("inside")) }
        }
        waitForIdle()
        onNode(hasContentDescription("Close")).assertDoesNotExist()
        onNode(hasTestTag("inside")).assertIsFocused()
        onNode(hasTestTag("inside")).performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNode(isDialog()).assertExists()
    }

    @Test fun docksRightOrLeftAtFullHeightAndAtMost420Wide() {
        for (side in DrawerSide.entries) runComposeUiTest {
            drawer(mutableListOf(), side = side, reducedMotion = true)
            onNode(hasTestTag("trigger")).performClick()
            waitForIdle()
            val root = onAllNodes(isRoot()).onFirst().getBoundsInRoot()
            val d = onNode(hasTestTag("drawer"), useUnmergedTree = true).getBoundsInRoot()
            assertEquals(420f, (d.right - d.left).value, 0.5f, "$side width")
            assertEquals((root.bottom - root.top).value, (d.bottom - d.top).value, 0.5f, "$side full height")
            if (side == DrawerSide.Right) assertEquals(root.right.value, d.right.value, 0.5f) else assertEquals(root.left.value, d.left.value, 0.5f)
        }
    }

    @Test fun narrowWindowsLeave32Px() {
        val r = BtRenderer.render(300, dark = false, scale = 1, heightDp = 400) {
            Drawer("Edit mtu", open = true, onClose = {}) { BtText("Body") }
        }
        assertEquals(268f, r.boxes.single { it.cls == "bt-drawer" }.w)
    }

    @Test fun theBodyScrollsWhileTitleAndActionsStay() = runComposeUiTest {
        drawer(mutableListOf(), reducedMotion = true, longBody = true)
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        val actions = onNode(hasTestTag("set")).getBoundsInRoot()
        onNode(hasTestTag("line59")).assertExists()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).onFirst().performScrollToNode(hasTestTag("line59"))
        waitForIdle()
        onNode(hasTestTag("line59")).assertIsDisplayed()
        assertEquals(actions, onNode(hasTestTag("set")).getBoundsInRoot(), "the actions did not move")
        close().assertIsDisplayed()
    }

    @Test fun slidesInOver160msAndNotUnderReducedMotion() {
        for (reduced in listOf(false, true)) runComposeUiTest {
            mainClock.autoAdvance = false
            drawer(mutableListOf(), reducedMotion = reduced)
            mainClock.advanceTimeByFrame()
            onNode(hasTestTag("trigger")).performClick()
            mainClock.advanceTimeByFrame()
            mainClock.advanceTimeByFrame()
            val root = onAllNodes(isRoot()).onFirst().getBoundsInRoot()
            val early = onNode(hasTestTag("drawer"), useUnmergedTree = true).getBoundsInRoot()
            if (reduced) assertEquals(root.right.value, early.right.value, 0.5f, "cut under reduced motion")
            else assertTrue(early.right > root.right, "still sliding in from the right")
            mainClock.advanceTimeBy(400)
            val settled = onNode(hasTestTag("drawer"), useUnmergedTree = true).getBoundsInRoot()
            assertEquals(root.right.value, settled.right.value, 0.5f)
        }
    }

    @Test fun exposesTheTitleAsPaneTitle() = runComposeUiTest {
        drawer(mutableListOf())
        onNode(hasTestTag("trigger")).performClick()
        waitForIdle()
        onNode(isDialog()).assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Edit mtu"))
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertExists()
    }

    @Test fun inlineGeometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = false, scale = 2) {
            Drawer("Edit mtu", inline = true, onClose = {}, actions = {
                Button("Cancel", {})
                Button("Set value", {}, variant = ButtonVariant.Primary)
            }) { NumberField("Value", defaultValue = 1500.0, unit = "B", hint = "u32") }
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json Drawer: 420 × 240 (min-height) = head 50 + body 125 + actions 65
        assertEquals(420f, box("bt-drawer").w)
        assertEquals(240f, box("bt-drawer").h)
        assertEquals(50f, box("bt-dialog-head").h)
        assertEquals(125f, box("bt-dialog-body").h)
        assertEquals(65f, box("bt-dialog-actions").h)
        assertEquals(372f, box("bt-dialog-x").x) // 420 − 16 − 32
    }

    @Test fun modalGeometryFollowsTheReference() {
        val r = BtRenderer.render(1000, dark = true, scale = 1, heightDp = 420) {
            Drawer("Edit mtu", open = true, onClose = {}, actions = { Button("Cancel", {}) }) { BtText("Body") }
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json Drawer-modal: 580,0 420 × 420; body 305; actions at 355
        assertEquals(580f, box("bt-drawer").x)
        assertEquals(420f, box("bt-drawer").h)
        assertEquals(305f, box("bt-dialog-body").h)
        assertEquals(355f, box("bt-dialog-actions").y)
    }
}
