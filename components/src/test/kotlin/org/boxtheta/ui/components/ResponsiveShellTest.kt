package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ResponsiveShellTest {
    private class Scene {
        var width by mutableStateOf(1000.dp)
        val chosen = mutableListOf<String>()
        var counter: androidx.compose.runtime.MutableIntState? = null
    }

    private fun ComposeUiTest.shell(width: Int = 1000): Scene {
        val s = Scene().also { it.width = width.dp }
        setBtContent(reducedMotion = true) {
            Box(Modifier.requiredWidth(s.width).height(600.dp)) {
                ResponsiveShell(
                    listOf(
                        SidebarSection(listOf(
                            SidebarItem("#overview", "Overview", onClick = { s.chosen += "overview" }),
                            SidebarItem("#ports", "Ports", current = true, onClick = { s.chosen += "ports" }),
                        ), title = "Core"),
                    ),
                    drawerTitle = "Sections",
                    topBar = { Button("Refresh", {}, Modifier.testTag("refresh")) },
                ) {
                    val kept = remember { mutableIntStateOf(0) }
                    s.counter = kept
                    BtText("Content ${widthClass.name}", Modifier.testTag("content"))
                }
            }
        }
        waitForIdle()
        return s
    }

    private fun ComposeUiTest.menuButton() = onNode(hasText(ResponsiveShellSpec.MENU_LABEL) and hasClickAction())
    private fun ComposeUiTest.link(label: String) = onNode(hasText(label) and isFocusable())
    private fun ComposeUiTest.drawerLink(label: String) = onNode(hasText(label) and isFocusable() and hasAnyAncestor(isDialog()))
    private fun ComposeUiTest.drawerFocus() = onNode(isFocused() and hasAnyAncestor(isDialog()))
    private fun ComposeUiTest.close() = onNode(hasContentDescription("Close") and isFocusable())

    @Test fun dockedFromMediumWithTheTopBarBesideTheSidebar() = runComposeUiTest {
        shell(1000)
        link("Overview").assertIsDisplayed()
        onNode(hasTestTag("refresh")).assertIsDisplayed()
        onNode(hasText("Content Medium")).assertExists()
        menuButton().assertDoesNotExist()
        onNode(isDialog()).assertDoesNotExist()
    }

    @Test fun compactPutsTheSidebarInADrawerBehindMenu() = runComposeUiTest {
        shell(500)
        menuButton().assertIsDisplayed()
        onNode(hasTestTag("refresh")).assertIsDisplayed()
        onNode(hasText("Content Compact")).assertExists()
        link("Overview").assertDoesNotExist()
        menuButton().performClick()
        waitForIdle()
        onNode(isDialog()).assertExists()
        onNode(hasText("Sections") and hasAnyAncestor(isDialog())).assertExists()
        drawerLink("Overview").assertIsDisplayed()
        close().assertIsFocused() // the drawer's first control
    }

    @Test fun theDrawerTrapsFocusAndEscReturnsItToMenu() = runComposeUiTest {
        shell(500)
        menuButton().performClick()
        waitForIdle()
        // Tab and Shift+Tab never leave the drawer: ×, the two links, then × again.
        close().assertIsFocused()
        for (expected in listOf("Overview", "Ports")) {
            drawerFocus().performKeyInput { pressKey(Key.Tab) }
            waitForIdle()
            drawerLink(expected).assertIsFocused()
        }
        drawerFocus().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        close().assertIsFocused()
        drawerFocus().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } }
        waitForIdle()
        drawerLink("Ports").assertIsFocused()
        drawerFocus().performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNode(isDialog()).assertDoesNotExist()
        menuButton().assertIsFocused()
    }

    @Test fun choosingAnItemFollowsItAndClosesTheDrawer() = runComposeUiTest {
        val s = shell(500)
        menuButton().performClick()
        waitForIdle()
        drawerLink("Overview").performClick()
        waitForIdle()
        assertEquals(listOf("overview"), s.chosen)
        onNode(isDialog()).assertDoesNotExist()
        menuButton().assertIsFocused()
        // Enter on a link in the drawer does the same.
        menuButton().performClick()
        waitForIdle()
        drawerLink("Ports").requestFocus()
        drawerLink("Ports").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("overview", "ports"), s.chosen)
        onNode(isDialog()).assertDoesNotExist()
    }

    @Test fun resizingSwitchesFormsKeepsContentStateAndClosesTheDrawer() = runComposeUiTest {
        val s = shell(1000)
        s.counter!!.intValue = 5
        s.width = 600.dp
        waitForIdle()
        menuButton().assertIsDisplayed()
        menuButton().performClick()
        waitForIdle()
        onNode(isDialog()).assertExists()
        s.width = 900.dp
        waitForIdle()
        onNode(isDialog()).assertDoesNotExist()
        link("Overview").assertIsDisplayed()
        menuButton().assertDoesNotExist()
        assertEquals(5, s.counter!!.intValue, "content state kept across Medium → Compact → Medium")
        s.width = 600.dp
        waitForIdle()
        onNode(isDialog()).assertDoesNotExist() // back at Compact the drawer starts closed
    }

    @Test fun aCustomSidebarClosesTheDrawerItself() = runComposeUiTest {
        var page by mutableStateOf("a")
        setBtContent(reducedMotion = true) {
            Box(Modifier.requiredWidth(400.dp).height(500.dp)) {
                ResponsiveShell(sidebar = {
                    Button("Page B", { page = "b"; closeDrawer() }, Modifier.testTag("b"))
                    BtText(if (isDrawer) "in drawer" else "docked")
                }) { BtText("Page $page") }
            }
        }
        waitForIdle()
        menuButton().performClick()
        waitForIdle()
        onNode(hasText("in drawer")).assertExists()
        onNode(hasTestTag("b")).performClick()
        waitForIdle()
        assertEquals("b", page)
        onNode(isDialog()).assertDoesNotExist()
        onNode(hasText("in drawer")).assertDoesNotExist()
    }
}
