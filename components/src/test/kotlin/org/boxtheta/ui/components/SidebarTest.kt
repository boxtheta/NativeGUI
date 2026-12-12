package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class SidebarTest {
    private fun sections(current: String = "Ports", onPick: ((String) -> Unit)? = null): List<SidebarSection> {
        fun item(label: String, count: Int? = null) =
            SidebarItem("https://boxtheta.com/dma/${label.lowercase()}", label, count, current = label == current, onClick = onPick?.let { p -> { p(label) } })
        return listOf(
            SidebarSection(listOf(item("Overview"), item("Ports", 14), item("Registers", 9)), id = "core", title = "Core"),
            SidebarSection(listOf(item("Regressions", 3), item("Coverage")), id = "verification", title = "Verification", collapsible = true),
            SidebarSection(listOf(item("Revision C"), item("Revision B")), id = "releases", title = "Releases", collapsible = true, defaultOpen = false),
        )
    }

    private fun ComposeUiTest.title(text: String): SemanticsNodeInteraction = onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))

    private fun ComposeUiTest.tab() {
        onRoot().performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
    }

    @Test fun tabVisitsEveryLinkAndCollapsibleTitleButSkipsAClosedGroup() = runComposeUiTest {
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                Sidebar(sections())
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        listOf(
            onNodeWithText("Overview"), onNodeWithText("Ports"), onNodeWithText("Registers"),
            title("Verification"), onNodeWithText("Regressions"), onNodeWithText("Coverage"),
            title("Releases"), onNodeWithTag("after"),
        ).forEach { next ->
            tab()
            next.assertIsFocused()
        }
    }

    @Test fun enterAndClickFollowTheHrefButSpaceDoesNot() = runComposeUiTest {
        val handler = RecordingUriHandler()
        setBtContent { WithUriHandler(handler) { Sidebar(sections()) } }
        val link = onNodeWithText("Registers")
        link.requestFocus()
        link.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(emptyList(), handler.opened)
        link.performKeyInput { pressKey(Key.Enter) }
        onNodeWithText("Overview").performClick()
        waitForIdle()
        assertEquals(listOf("https://boxtheta.com/dma/registers", "https://boxtheta.com/dma/overview"), handler.opened)
    }

    @Test fun onClickWinsOverTheHref() = runComposeUiTest {
        val handler = RecordingUriHandler()
        val picked = mutableListOf<String>()
        setBtContent { WithUriHandler(handler) { Sidebar(sections { picked += it }) } }
        onNodeWithText("Coverage").performClick()
        waitForIdle()
        assertEquals(listOf("Coverage"), picked)
        assertEquals(emptyList(), handler.opened)
    }

    @Test fun theCurrentItemIsAnnouncedAndEveryItemIsALink() = runComposeUiTest {
        setBtContent { Sidebar(sections()) }
        onNodeWithText("Ports")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Current page"))
            .assert(isHyperlink())
            .assert(hasText("14")) // the count is read with its link
        onNodeWithText("Overview")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
            .assert(isHyperlink())
    }

    @Test fun aCollapsibleTitleTogglesWithClickEnterAndSpace() = runComposeUiTest {
        setBtContent { Sidebar(sections()) }
        val verification = title("Verification")
        verification.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
        verification.performClick()
        waitForIdle()
        assertEquals(0, onAllNodesWithText("Coverage").fetchSemanticsNodes().size)
        verification.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        verification.requestFocus()
        verification.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        onNodeWithText("Coverage").assert(isFocusable())
        verification.performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(0, onAllNodesWithText("Coverage").fetchSemanticsNodes().size)
    }

    @Test fun aGroupWithDefaultOpenFalseStartsClosedAndItsLinksAreNeitherReadNorFocusable() = runComposeUiTest {
        setBtContent { Sidebar(sections()) }
        title("Releases").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        assertEquals(0, onAllNodesWithText("Revision C").fetchSemanticsNodes().size)
        title("Releases").performClick()
        waitForIdle()
        onNodeWithText("Revision C").assert(isFocusable()).assert(isHyperlink())
    }

    @Test fun aClosedGroupOpensOnceItHoldsTheCurrentItemAndNeverClosesItself() = runComposeUiTest {
        var current by mutableStateOf("Ports")
        setBtContent { Sidebar(sections(current)) }
        assertEquals(0, onAllNodesWithText("Revision B").fetchSemanticsNodes().size)
        current = "Revision B"
        waitForIdle()
        onNodeWithText("Revision B").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Current page"))
        // The reader closes it; moving the current item inside it does not reopen it.
        title("Releases").performClick()
        waitForIdle()
        current = "Revision C"
        waitForIdle()
        assertEquals(0, onAllNodesWithText("Revision C").fetchSemanticsNodes().size)
        // The current item leaving a group does not close it either.
        current = "Coverage"
        waitForIdle()
        onNodeWithText("Overview").assert(isFocusable())
        onNodeWithText("Regressions").assert(isFocusable())
    }

    @Test fun aGroupStartsOpenWhenItHoldsTheCurrentItem() = runComposeUiTest {
        setBtContent { Sidebar(sections(current = "Revision C")) }
        onNodeWithText("Revision C").assert(isFocusable())
        title("Releases").assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    @Test fun theLandmarkIsNamedByLabel() = runComposeUiTest {
        setBtContent {
            Column {
                Sidebar(sections())
                Sidebar(sections(), label = "dma_core")
            }
        }
        onNode(hasContentDescription("Sections")).assert(SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true))
        onNode(hasContentDescription("dma_core")).assert(SemanticsMatcher.expectValue(SemanticsProperties.IsTraversalGroup, true))
    }

    @Test fun itIs256WideWithItsSlotsAndLinksAt32() = runComposeUiTest {
        setBtContent {
            Sidebar(
                sections(),
                Modifier.testTag("nav"),
                header = { BtText("dma_core", Modifier.testTag("head")) },
                footer = { BtText("rev C", Modifier.testTag("foot")) },
            )
        }
        onNodeWithTag("nav").assertWidthIsEqualTo(256.dp)
        onNodeWithText("Overview").assertWidthIsEqualTo(255.dp).assertHeightIsEqualTo(32.dp)
        onNodeWithTag("head").assertHeightIsEqualTo(20.dp) // the sidebar's 13/20 text reaches the slot
        val nav = onNodeWithTag("nav").getUnclippedBoundsInRoot()
        val foot = onNodeWithTag("foot").getUnclippedBoundsInRoot()
        assertEquals(nav.bottom - 12.dp, foot.bottom) // `padding: space-3 space-4`
    }

    @Test fun aStretchedSidebarGrowsItsBodySoTheFooterSitsAtTheBottom() = runComposeUiTest {
        setBtContent {
            Row(Modifier.height(600.dp)) {
                // `align-items: stretch` in a flex row is fillMaxHeight here.
                Sidebar(sections(), Modifier.testTag("nav").fillMaxHeight(), footer = { BtText("rev C", Modifier.testTag("foot")) })
            }
        }
        onNodeWithTag("nav").assertHeightIsEqualTo(600.dp)
        assertEquals(600.dp - 12.dp, onNodeWithTag("foot").getUnclippedBoundsInRoot().bottom)
    }

    @Test fun stickyFillsTheParentHeightAndScrolls() = runComposeUiTest {
        setBtContent {
            Box(Modifier.height(200.dp)) {
                Sidebar(sections(), Modifier.testTag("nav"), sticky = true, footer = { BtText("rev C", Modifier.testTag("foot")) })
            }
        }
        onNodeWithTag("nav").assertHeightIsEqualTo(200.dp)
        assertTrue(onNodeWithTag("foot").getUnclippedBoundsInRoot().top > 200.dp)
        onNodeWithTag("nav").performScrollToNode(hasText("rev C"))
        waitForIdle()
        assertTrue(onNodeWithTag("foot").getUnclippedBoundsInRoot().bottom <= 200.dp)
    }

    @Test fun inAWindowNarrowerThanBpMdItIsFullWidth() = runComposeUiTest {
        val narrow = object : WindowInfo {
            override val isWindowFocused: Boolean get() = true
            override val containerSize: IntSize get() = IntSize(600, 800)
        }
        setBtContent {
            CompositionLocalProvider(LocalWindowInfo provides narrow) {
                Box(Modifier.testTag("frame")) { Sidebar(sections(), Modifier.testTag("nav")) }
            }
        }
        val frame = onNodeWithTag("frame").getUnclippedBoundsInRoot()
        onNodeWithTag("nav").assertWidthIsEqualTo(frame.right - frame.left)
        // No right hairline: the links span the full width; the hairline is below.
        onNodeWithText("Overview").assertWidthIsEqualTo(frame.right - frame.left)
    }
}
