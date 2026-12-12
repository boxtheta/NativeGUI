package org.boxtheta.ui.components.primitives

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Button
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.LocalBtModalDepth
import org.boxtheta.ui.theme.btFocusRingVisible
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OverlayTest {
    private val window = IntSize(1000, 800)

    @Test fun anchoredOpensBelowAndAlignsStartOrEnd() {
        val anchor = IntRect(100, 100, 300, 136)
        val below = AnchoredPositionProvider(OverlayPlacement.Below, OverlayAlign.Start, 4)
        assertEquals(IntOffset(100, 140), below.calculatePosition(anchor, window, LayoutDirection.Ltr, IntSize(200, 120)))
        val end = AnchoredPositionProvider(OverlayPlacement.Below, OverlayAlign.End, 4)
        assertEquals(IntOffset(100, 140), end.calculatePosition(anchor, window, LayoutDirection.Ltr, IntSize(200, 120)))
        assertEquals(IntOffset(50, 140), end.calculatePosition(anchor, window, LayoutDirection.Ltr, IntSize(250, 120)))
        assertEquals(IntOffset(50, 140), below.calculatePosition(anchor, window, LayoutDirection.Rtl, IntSize(250, 120)))
    }

    @Test fun anchoredFlipsWhenThereIsNoRoomAndStaysInTheWindow() {
        val low = IntRect(900, 700, 980, 736)
        val p = AnchoredPositionProvider(OverlayPlacement.Below, OverlayAlign.Start, 4)
        assertEquals(IntOffset(800, 576), p.calculatePosition(low, window, LayoutDirection.Ltr, IntSize(200, 120)))
        val high = IntRect(10, 10, 80, 46)
        val above = AnchoredPositionProvider(OverlayPlacement.Above, OverlayAlign.Start, 4)
        assertEquals(IntOffset(10, 50), above.calculatePosition(high, window, LayoutDirection.Ltr, IntSize(200, 120)))
    }

    @Test fun fixedStaysInsideTheWindow() {
        val p = FixedPositionProvider(IntOffset(950, 790))
        assertEquals(IntOffset(800, 680), p.calculatePosition(IntRect.Zero, window, LayoutDirection.Ltr, IntSize(200, 120)))
        assertEquals(IntOffset(5, 6), FixedPositionProvider(IntOffset(5, 6)).calculatePosition(IntRect.Zero, window, LayoutDirection.Ltr, IntSize(200, 120)))
    }

    @Test fun lowerLayerOpeningRestacksHigherNonFocusableLayers() {
        val stack = OverlayStack()
        val toast = stack.registerLayer(OverlayLevel.Toast, focusable = false)
        val tooltip = stack.registerLayer(OverlayLevel.Tooltip, focusable = false)
        val modalFocusable = stack.registerLayer(OverlayLevel.Modal, focusable = true)
        assertEquals(1, stack.generationOf(toast), "the modal opened under the toast")
        assertEquals(1, stack.generationOf(tooltip))
        stack.registerLayer(OverlayLevel.Dropdown, focusable = false)
        assertEquals(2, stack.generationOf(toast))
        assertEquals(0, stack.generationOf(modalFocusable), "focusable layers keep their focus and are not re-created")
        stack.unregisterLayer(tooltip)
        assertEquals(3, stack.openLayers.size)
    }

    private class Log { val reasons = mutableListOf<OverlayDismissReason>() }

    private fun ComposeUiTest.anchoredFixture(log: Log) {
        setBtContent {
            var open by remember { mutableStateOf(false) }
            val trigger = remember { FocusRequester() }
            Box(Modifier.fillMaxSize()) {
                Box {
                    Button("Open", { open = true }, Modifier.testTag("trigger").focusRequester(trigger))
                    AnchoredOverlay(open, { log.reasons += it; open = false }, focusable = true, returnFocus = trigger) {
                        val first = remember { FocusRequester() }
                        Column(Modifier.btOverlaySurface().testTag("menu")) {
                            Box(Modifier.size(40.dp).testTag("menuItem").focusRequester(first).focusable())
                        }
                        androidx.compose.runtime.LaunchedEffect(Unit) { first.requestFocus() }
                    }
                }
            }
        }
    }

    @Test fun anchoredEscClosesAndReturnsFocus() = runComposeUiTest {
        val log = Log()
        anchoredFixture(log)
        onNodeWithTag("trigger").requestFocus()
        onNodeWithTag("trigger").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithTag("menuItem").assertIsFocused()
        onNodeWithTag("menuItem").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(listOf(OverlayDismissReason.Escape), log.reasons)
        onNodeWithTag("menu").assertDoesNotExist()
        onNodeWithTag("trigger").assertIsFocused()
    }

    @Test fun anchoredOutsideClickCloses() = runComposeUiTest {
        val log = Log()
        anchoredFixture(log)
        onNodeWithTag("trigger").performClick()
        waitForIdle()
        onNodeWithTag("menu").assertExists()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(500f, 500f)) }
        waitForIdle()
        assertEquals(listOf(OverlayDismissReason.OutsideClick), log.reasons)
        onNodeWithTag("menu").assertDoesNotExist()
    }

    private fun ComposeUiTest.modalFixture(log: Log, ringBehind: (Boolean) -> Unit = {}, ringInside: (Boolean) -> Unit = {}) {
        setBtContent {
            var open by remember { mutableStateOf(false) }
            val trigger = remember { FocusRequester() }
            Box(Modifier.fillMaxSize()) {
                Button("Open dialog", { open = true }, Modifier.testTag("trigger").focusRequester(trigger))
                ringBehind(btFocusRingVisible(focused = true))
                ModalOverlay(open, { log.reasons += it; open = false }, Modifier.testTag("dialog"), returnFocus = trigger) {
                    Column {
                        ringInside(btFocusRingVisible(focused = true) && LocalBtModalDepth.current == 1)
                        Button("Cancel", {}, Modifier.testTag("cancel"))
                        Button("Withdraw", { open = false }, Modifier.testTag("withdraw"))
                    }
                }
            }
        }
    }

    @Test fun modalFocusesFirstControlAndTrapsTab() = runComposeUiTest {
        val log = Log()
        modalFixture(log)
        onNodeWithTag("trigger").performClick()
        waitForIdle()
        onNodeWithTag("cancel").assertIsFocused()
        onNodeWithTag("cancel").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("withdraw").assertIsFocused()
        onNodeWithTag("withdraw").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("cancel").assertIsFocused() // wrapped inside the dialog
        onNodeWithTag("cancel").performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        waitForIdle()
        onNodeWithTag("withdraw").assertIsFocused()
    }

    @Test fun modalEscClosesAndReturnsFocusToTheTrigger() = runComposeUiTest {
        val log = Log()
        modalFixture(log)
        onNodeWithTag("trigger").requestFocus()
        onNodeWithTag("trigger").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithTag("cancel").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(listOf(OverlayDismissReason.Escape), log.reasons)
        onNodeWithTag("dialog").assertDoesNotExist()
        onNodeWithTag("trigger").assertIsFocused()
    }

    @Test fun actionClosingReturnsFocusToo() = runComposeUiTest {
        val log = Log()
        modalFixture(log)
        onNodeWithTag("trigger").performClick()
        waitForIdle()
        onNodeWithTag("withdraw").performClick()
        waitForIdle()
        onNodeWithTag("dialog").assertDoesNotExist()
        onNodeWithTag("trigger").assertIsFocused()
        assertTrue(log.reasons.isEmpty())
    }

    @Test fun scrimClickDismissesButAClickInsideDoesNot() = runComposeUiTest {
        val log = Log()
        modalFixture(log)
        onNodeWithTag("trigger").performClick()
        waitForIdle()
        onNodeWithTag("dialog").performMouseInput { click(Offset(1f, 1f)) }
        waitForIdle()
        assertTrue(log.reasons.isEmpty(), "click inside the dialog content")
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(2f, 760f)) }
        waitForIdle()
        assertEquals(listOf(OverlayDismissReason.OutsideClick), log.reasons)
    }

    @Test fun focusRingsBehindTheModalAreHidden() = runComposeUiTest {
        val log = Log()
        var behind = true
        var inside = false
        modalFixture(log, ringBehind = { behind = it }, ringInside = { inside = it })
        assertTrue(behind)
        onNodeWithTag("trigger").requestFocus()
        onNodeWithTag("trigger").performKeyInput { pressKey(Key.Enter) } // keyboard: rings are :focus-visible
        waitForIdle()
        assertFalse(behind, "ring behind an open modal")
        assertTrue(inside, "ring inside the modal")
        onNodeWithTag("cancel").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertTrue(behind)
    }
}
