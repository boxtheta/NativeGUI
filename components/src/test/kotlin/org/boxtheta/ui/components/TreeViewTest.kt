package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.boxtheta.ui.components.primitives.TypeAhead
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TreeViewTest {
    /** preview.html's registry: eth0 selected, hw, net and ifaces open, clock and app lazy, boot disabled. */
    private val registry = listOf(
        TreeNode(
            "hw", "hw",
            children = listOf(
                TreeNode(
                    "hw/net", "net",
                    children = listOf(
                        TreeNode("hw/net/ifaces", "ifaces", count = 2, children = listOf(TreeNode("hw/net/ifaces/eth0", "eth0"), TreeNode("hw/net/ifaces/eth1", "eth1"))),
                        TreeNode("hw/net/routes", "routes"),
                    ),
                ),
                TreeNode("hw/clock", "clock", hasChildren = true),
            ),
        ),
        TreeNode("app", "app", hasChildren = true),
        TreeNode("boot", "boot", disabled = true),
    )
    private val open = setOf("hw", "hw/net", "hw/net/ifaces")

    private class Events {
        val selected = mutableListOf<String>()
        val activated = mutableListOf<String>()
        val renamed = mutableListOf<Pair<String, String>>()
        val moved = mutableListOf<Pair<String, String>>()
        val menus = mutableListOf<Pair<String, Offset>>()
        val expanded = mutableListOf<Set<String>>()
    }

    private fun ComposeUiTest.tree(
        ev: Events = Events(),
        nodes: List<TreeNode> = registry,
        withMove: Boolean = true,
        loadChildren: (suspend (String) -> List<TreeNode>)? = { id -> delay(50); listOf(TreeNode("$id/source", "source"), TreeNode("$id/drift", "drift")) },
        extra: Boolean = false,
    ): Events {
        setBtContent {
            Column {
                TreeView(
                    nodes, label = "Registry", mono = true, modifier = Modifier.testTag("tree").size(280.dp, 360.dp),
                    defaultSelectedId = "hw/net/ifaces/eth0", onSelect = { ev.selected += it },
                    defaultExpandedIds = open, onExpandedChange = { ev.expanded += it },
                    loadChildren = loadChildren,
                    onActivate = { ev.activated += it },
                    onRename = { id, l -> ev.renamed += id to l },
                    onMove = if (withMove) ({ id, p -> ev.moved += id to p }) else null,
                    onContextMenu = { id, p -> ev.menus += id to p },
                )
                if (extra) Button("Other", {}, Modifier.testTag("other"))
            }
        }
        return ev
    }

    private fun ComposeUiTest.treeNode() = onNode(isFocusable() and hasContentDescription("Registry"))
    private fun ComposeUiTest.row(label: String) = onNode(hasText(label) and hasAnyAncestor(hasTestTag("tree")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
    private fun ComposeUiTest.selected(label: String) = onNode(isSelected() and hasText(label) and hasAnyAncestor(hasTestTag("tree"))).assertExists()
    private fun ComposeUiTest.keys(k0: Key, k1: Key? = null, k2: Key? = null) = treeNode().performKeyInput { listOfNotNull(k0, k1, k2).forEach { pressKey(it) } }
    private fun ComposeUiTest.rowCenter(label: String): Offset = row(label).fetchSemanticsNode().boundsInRoot.center
    private fun SemanticsNodeInteraction.state(text: String) = assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, text))

    @Test fun treeIsOneTabStop() = runComposeUiTest {
        tree()
        onAllNodes(isFocusable() and hasAnyAncestor(hasTestTag("tree"))).assertCountEquals(0) // rows are not Tab stops
        treeNode().assertExists()
    }

    @Test fun upDownHomeEndMoveAndSkipDisabled() = runComposeUiTest {
        val ev = tree()
        treeNode().requestFocus()
        selected("eth0")
        keys(Key.DirectionDown); selected("eth1")
        keys(Key.DirectionUp, Key.DirectionUp); selected("ifaces")
        keys(Key.MoveHome); selected("hw")
        keys(Key.MoveEnd); selected("app") // boot is disabled: End stops on app
        keys(Key.DirectionDown); selected("app") // and ↓ cannot land on it
        assertEquals(listOf("hw/net/ifaces/eth1", "hw/net/ifaces/eth0", "hw/net/ifaces", "hw", "app"), ev.selected)
    }

    @Test fun rightOpensThenEntersLeftClosesThenGoesToTheParent() = runComposeUiTest {
        val ev = tree()
        treeNode().requestFocus()
        keys(Key.DirectionLeft); selected("ifaces") // a leaf: ← goes to the parent
        row("ifaces").state("${TreeViewSpec.EXPANDED}, Level 3, 1 of 2")
        keys(Key.DirectionLeft); selected("ifaces") // open: ← closes
        row("eth0").assertDoesNotExist()
        row("ifaces").state("${TreeViewSpec.COLLAPSED}, Level 3, 1 of 2")
        keys(Key.DirectionRight); row("eth0").assertExists(); selected("ifaces") // → opens
        keys(Key.DirectionRight); selected("eth0") // → again enters the first child
        assertEquals(listOf(setOf("hw", "hw/net"), open), ev.expanded)
    }

    @Test fun rowsReportLevelPositionAndExpandCollapseActions() = runComposeUiTest {
        tree()
        row("eth1").state("Level 4, 2 of 2")
        row("app").state("${TreeViewSpec.COLLAPSED}, Level 1, 2 of 3")
        row("boot").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Disabled))
        row("net").performSemanticsAction(SemanticsActions.Collapse)
        waitForIdle()
        row("ifaces").assertDoesNotExist()
        row("net").performSemanticsAction(SemanticsActions.Expand)
        waitForIdle()
        row("ifaces").assertExists()
    }

    @Test fun lazyChildrenShowTheSpinnerThenLoad() = runComposeUiTest {
        mainClock.autoAdvance = false // the spinner animates forever
        tree(loadChildren = { id -> delay(1_000); listOf(TreeNode("$id/source", "source"), TreeNode("$id/drift", "drift")) })
        mainClock.advanceTimeByFrame()
        treeNode().requestFocus()
        keys(Key.MoveEnd); mainClock.advanceTimeByFrame(); selected("app")
        keys(Key.DirectionRight)
        repeat(3) { mainClock.advanceTimeByFrame() }
        row("app").state("${TreeViewSpec.LOADING}, Level 1, 2 of 3")
        onAllNodes(hasContentDescription("Loading") and hasAnyAncestor(hasTestTag("tree"))).assertCountEquals(1)
        row("source").assertDoesNotExist()
        mainClock.advanceTimeBy(1_100)
        row("source").state("Level 2, 1 of 2")
        row("app").state("${TreeViewSpec.EXPANDED}, Level 1, 2 of 3")
        onAllNodes(hasContentDescription("Loading") and hasAnyAncestor(hasTestTag("tree"))).assertCountEquals(0)
        keys(Key.DirectionRight); mainClock.advanceTimeByFrame(); selected("source")
    }

    @Test fun aFailedLoadIsRetriedWhenTheNodeOpensAgain() = runComposeUiTest {
        var calls = 0
        tree(loadChildren = { id ->
            calls++
            delay(10)
            if (calls == 1) error("offline") else listOf(TreeNode("$id/x", "x"))
        })
        treeNode().requestFocus()
        keys(Key.MoveEnd, Key.DirectionRight) // app opens, the load fails
        waitForIdle()
        assertEquals(1, calls)
        row("x").assertDoesNotExist()
        row("app").state("${TreeViewSpec.EXPANDED}, Level 1, 2 of 3") // open and empty, as in bundle.js
        keys(Key.DirectionLeft) // closing clears the failure
        waitForIdle()
        keys(Key.DirectionRight)
        waitForIdle()
        assertEquals(2, calls)
        row("x").assertExists()
    }

    @Test fun cancellationReachesTheLoaderAndIsNotTreatedAsAFailure() = runComposeUiTest {
        var show by mutableStateOf(true)
        var cancelled = false
        setBtContent {
            if (show) {
                TreeView(
                    registry, label = "Registry", modifier = Modifier.testTag("tree"),
                    defaultExpandedIds = setOf("app"),
                    loadChildren = { _ ->
                        try { delay(10_000); emptyList() } catch (e: CancellationException) { cancelled = true; throw e }
                    },
                )
            }
        }
        mainClock.autoAdvance = false
        mainClock.advanceTimeBy(100)
        show = false
        mainClock.advanceTimeBy(100)
        assertTrue(cancelled)
    }

    @Test fun enterAndDoubleClickActivate() = runComposeUiTest {
        val ev = tree()
        treeNode().requestFocus()
        keys(Key.Enter)
        assertEquals(listOf("hw/net/ifaces/eth0"), ev.activated)
        row("net").performMouseInput { doubleClick() } // also closes it
        waitForIdle()
        assertEquals(listOf("hw/net/ifaces/eth0", "hw/net"), ev.activated)
        row("ifaces").assertDoesNotExist()
        selected("net")
    }

    @Test fun clickSelectsAndTheGlyphTogglesWithoutSelecting() = runComposeUiTest {
        tree()
        row("routes").performMouseInput { click() }
        waitForIdle()
        selected("routes")
        treeNode().assertIsFocused()
        // The glyph is the 12 px slot after 8 + 16 × (level − 1) px of indent: net is level 2.
        row("ifaces").performMouseInput { click(Offset((8 + 32 + 6).dp.toPx(), center.y)) } // ifaces is level 3
        waitForIdle()
        row("eth0").assertDoesNotExist()
        selected("routes")
        row("boot").performMouseInput { click() } // disabled: nothing
        waitForIdle()
        selected("routes")
    }

    @Test fun typingJumpsToTheNextMatchingLabel() = runComposeUiTest {
        tree()
        treeNode().requestFocus()
        keys(Key.R); selected("routes")
        mainClock.advanceTimeBy(TypeAhead.DEFAULT_TIMEOUT_MILLIS + 100)
        keys(Key.H); selected("hw")
        keys(Key.W); selected("hw") // "hw" within the timeout still matches hw
        mainClock.advanceTimeBy(TypeAhead.DEFAULT_TIMEOUT_MILLIS + 100)
        keys(Key.B); selected("hw") // only boot starts with b, and it is disabled
    }

    @Test fun f2RenamesAndEnterCommits() = runComposeUiTest {
        val ev = tree()
        treeNode().requestFocus()
        keys(Key.F2)
        val input = onNode(hasSetTextAction() and hasContentDescription(TreeViewSpec.renameLabel("eth0")))
        input.assertIsFocused()
        input.performTextReplacement("  eth9 ")
        input.performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("hw/net/ifaces/eth0" to "eth9"), ev.renamed) // trimmed; the app applies it
        onAllNodes(hasSetTextAction()).assertCountEquals(0)
        treeNode().assertIsFocused()
    }

    @Test fun escapeCancelsARename() = runComposeUiTest {
        val ev = tree()
        treeNode().requestFocus()
        keys(Key.F2)
        val input = onNode(hasSetTextAction())
        input.performTextReplacement("nope")
        input.performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertEquals(emptyList(), ev.renamed)
        onAllNodes(hasSetTextAction()).assertCountEquals(0)
        selected("eth0")
        treeNode().assertIsFocused()
    }

    @Test fun leavingTheFieldCancelsARenameAndKeepsTheNewFocus() = runComposeUiTest {
        val ev = tree(extra = true)
        treeNode().requestFocus()
        keys(Key.F2)
        val input = onNode(hasSetTextAction())
        input.assertIsFocused()
        input.performTextReplacement("eth7")
        onNodeWithTag("other").requestFocus()
        waitForIdle()
        assertEquals(emptyList(), ev.renamed)
        onAllNodes(hasSetTextAction()).assertCountEquals(0)
        onNodeWithTag("other").assertIsFocused()
        treeNode().assertIsNotFocused()
    }

    @Test fun dragAndDropMovesANodeIntoAnother() = runComposeUiTest {
        val ev = tree()
        val from = rowCenter("eth1")
        val to = rowCenter("routes")
        row("eth1").performMouseInput {
            moveTo(center)
            press()
            repeat(5) { moveBy(Offset(0f, (to.y - from.y) / 5)) }
            release()
        }
        waitForIdle()
        assertEquals(listOf("hw/net/ifaces/eth1" to "hw/net/routes"), ev.moved)
        assertEquals(emptyList(), ev.selected, "dragging does not select")
    }

    @Test fun aNodeCannotBeDroppedOnItselfBelowItselfOrOnADisabledNode() = runComposeUiTest {
        val ev = tree()
        fun drag(source: String, target: String) {
            val from = rowCenter(source)
            val to = rowCenter(target)
            row(source).performMouseInput {
                moveTo(center)
                press()
                moveBy(Offset(30f, 0f)) // past the touch slop
                repeat(4) { moveBy(Offset((to.x - from.x - 30f) / 4, (to.y - from.y) / 4)) }
                release()
            }
            waitForIdle()
        }
        drag("hw", "eth0") // its own descendant
        drag("net", "net") // itself
        drag("eth0", "boot") // disabled
        drag("boot", "app") // a disabled node does not drag
        assertEquals(emptyList(), ev.moved)
        drag("eth0", "hw") // its grandparent is fine
        assertEquals(listOf("hw/net/ifaces/eth0" to "hw"), ev.moved)
    }

    @Test fun withoutOnMoveAPressAndMoveIsNotADrag() = runComposeUiTest {
        val ev = tree(withMove = false)
        val from = rowCenter("eth1")
        val to = rowCenter("routes")
        row("eth1").performMouseInput { moveTo(center); press(); moveBy(Offset(0f, to.y - from.y)); release() }
        waitForIdle()
        assertEquals(emptyList(), ev.moved)
    }

    @Test fun rightClickSelectsAndReportsTheContextMenuInWindowCoordinates() = runComposeUiTest {
        val ev = tree()
        val bounds = row("routes").fetchSemanticsNode().boundsInWindow
        row("routes").performMouseInput { rightClick(Offset(40f, 10f)) }
        waitForIdle()
        selected("routes")
        assertEquals(1, ev.menus.size)
        assertEquals("hw/net/routes", ev.menus[0].first)
        assertEquals(bounds.left + 40f, ev.menus[0].second.x, 0.5f)
        assertEquals(bounds.top + 10f, ev.menus[0].second.y, 0.5f)
        row("boot").performMouseInput { rightClick() } // disabled: nothing
        waitForIdle()
        assertEquals(1, ev.menus.size)
    }

    @Test fun shiftF10AndTheMenuKeyOpenTheContextMenuBelowTheRow() = runComposeUiTest {
        val ev = tree()
        val bounds = row("eth0").fetchSemanticsNode().boundsInWindow
        treeNode().requestFocus()
        treeNode().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) } }
        keys(MenuKey)
        assertEquals(2, ev.menus.size)
        ev.menus.forEach { (id, p) ->
            assertEquals("hw/net/ifaces/eth0", id)
            assertEquals(bounds.left, p.x, 0.5f)
            assertEquals(bounds.bottom, p.y, 0.5f)
        }
    }

    @Test fun controlledSelectionAndExpansionOnlyReport() = runComposeUiTest {
        val selected = mutableListOf<String>()
        val expanded = mutableListOf<Set<String>>()
        setBtContent {
            TreeView(
                registry, label = "Registry", modifier = Modifier.testTag("tree"),
                selectedId = "hw", onSelect = { selected += it },
                expandedIds = setOf("hw"), onExpandedChange = { expanded += it },
            )
        }
        treeNode().requestFocus()
        keys(Key.DirectionRight) // hw is open: → goes to net, which the app does not select
        assertEquals(listOf("hw/net"), selected)
        selected("hw")
        keys(Key.DirectionLeft) // the focus is on net (closed): ← goes to hw, which is already selected
        assertEquals(listOf("hw/net"), selected)
        keys(Key.DirectionLeft) // hw open: ← asks to close it, the app keeps it open
        assertEquals(listOf(emptySet<String>()), expanded)
        row("net").assertExists()
    }

    @Test fun geometryMatchesTheReferenceBoxes() {
        val r = BtRenderer.render(320, dark = false, scale = 1) {
            TreeView(registry, label = "Registry", mono = true, modifier = Modifier.size(280.dp, 360.dp), defaultSelectedId = "hw/net/ifaces/eth0", defaultExpandedIds = open)
        }
        fun boxes(cls: String) = r.boxes.filter { it.cls == cls }
        assertEquals(List(9) { 28f }, boxes("bt-treeview-row").map { it.h }) // control-sm
        assertEquals(List(9) { it * 28f }, boxes("bt-treeview-row").map { it.y })
        // Glyph slots at 8 + 16 × (level − 1), labels 20 px after them (reference captures.json).
        assertEquals(listOf(8f, 24f, 40f, 56f, 56f, 40f, 24f, 8f, 8f), boxes("bt-treeview-glyph").map { it.x })
        assertEquals(listOf(28f, 44f, 60f, 76f, 76f, 60f, 44f, 28f, 28f), boxes("bt-treeview-label").map { it.x })
        val count = boxes("bt-treeview-count").single()
        assertEquals(20f, count.h) // the tree's 20 px line box, not the Badge's 18
        assertEquals(17f, count.w) // 5 + one 6.6 px mono digit + 5, no 18 px minimum
        assertEquals(272f, count.x + count.w) // flush with the 8 px right padding
        assertEquals(emptyList(), boxes("bt-badge"), "the count is not a .bt-badge in the DOM")
    }
}
