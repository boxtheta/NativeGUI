package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ScrollWheel
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.testkit.BtPicture
import org.boxtheta.ui.testkit.BtSceneInput
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.mirrorComparison
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.boxtheta.ui.theme.BtText

/**
 * In a right-to-left layout a component is the mirror image of itself: every probed box, and what is drawn in it but
 * for text. The gallery's RightToLeftTest does this for all pages; here are the cases with something of their own.
 */
@OptIn(ExperimentalTestApi::class)
class RightToLeftLayoutTest {
    private fun assertMirrored(width: Int = 600, height: Int? = null, inputs: List<BtSceneInput> = emptyList(), content: @Composable () -> Unit) {
        val c = mirrorComparison(width, height, inputs, content)
        assertTrue(c.ltr.boxes.isNotEmpty(), "there is something to compare")
        assertTrue(c.faults.isEmpty(), c.faults.joinToString("\n") { "${it.box} #${it.index} in ${it.parent} ${it.words}" })
    }

    private fun ComposeUiTest.rtl(content: @Composable () -> Unit) = setBtContent {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, content = content)
    }

    // ---- DataTable ----

    private class Value(val id: String, val name: String, val type: String, val data: String)

    private val values = listOf(Value("a", "Offset", "f64", "-12.1"), Value("b", "Path", "string", "/work/a.csv"), Value("c", "Timeout", "u32", "30"))
    private val columns = listOf(
        DataTableColumn<Value>("name", "Name", { it.name }, sortable = true),
        DataTableColumn("type", "Type", { it.type }, mono = true),
        DataTableColumn("state", "State", { it.type }, render = { _, _ -> StatusPill(Status.Nominal) }),
        DataTableColumn("data", "Data", { it.data }, numeric = true),
    )

    @Test fun theColumnsAndMarksOfADataTable() {
        assertMirrored { DataTable(columns, values, { it.id }, selectedId = "b", caption = "Values", defaultSort = DataTableSort("name"), zebra = true) }
        assertMirrored {
            DataTable(
                columns, values, { it.id }, selectedId = "b", dense = true,
                rowStyle = { DataTableRowStyle(tone = if (it.id == "c") DataTableRowTone.Fault else DataTableRowTone.Warn) },
            )
        }
        // Wider than its container: the first columns are the ones that show.
        assertMirrored(240) { DataTable(columns, values, { it.id }, columnWidths = mapOf("name" to 160.dp, "type" to 200.dp)) }
    }

    private fun ComposeUiTest.header(label: String): SemanticsNodeInteraction = onNode(isFocusable() and hasText(label.uppercase()) and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.drag(fromX: Float, dx: Float) = onNodeWithTag("t").performMouseInput {
        moveTo(Offset(fromX, 18f))
        press()
        repeat(4) { moveBy(Offset(dx / 4, 0f)) }
        release()
    }

    private fun ComposeUiTest.resizable(reported: MutableList<Map<String, Dp>>, width: Dp = 600.dp) = rtl {
        Box(Modifier.width(width)) {
            DataTable(
                columns, values, { it.id }, Modifier.testTag("t"), resizableColumns = true,
                defaultColumnWidths = mapOf("name" to 160.dp, "type" to 120.dp), onColumnWidthsChange = { reported += it },
            )
        }
    }

    @Test fun aBoundaryIsDraggedToTheLeftToWidenTheColumnAtItsRight() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        resizable(reported)
        waitForIdle()
        // The table is 600 px wide and Name, 160 px, stands at its right: the boundary is 440 px from the left.
        assertEquals(588.dp, header("Name").getBoundsInRoot().right)
        drag(440f, -40f)
        waitForIdle()
        assertEquals(200.dp, reported.last()["name"])
        drag(400f, 60f)
        waitForIdle()
        assertEquals(140.dp, reported.last()["name"])
        // The second boundary, 120 px further to the left, is Type's.
        drag(340f, -30f)
        waitForIdle()
        assertEquals(mapOf("name" to 140.dp, "type" to 150.dp), reported.last())
    }

    @Test fun theArrowKeysMoveTheBoundaryTheWayTheyPoint() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        resizable(reported)
        header("Name").requestFocus()
        header("Name").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionLeft) } }
        waitForIdle()
        assertEquals(176.dp, reported.last()["name"], "to the left: wider")
        header("Name").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionRight); pressKey(Key.DirectionRight) } }
        waitForIdle()
        assertEquals(144.dp, reported.last()["name"], "to the right: narrower")
    }

    @Test fun aTableThatScrollsBeginsAtTheRightAndGoesToTheLeft() = runComposeUiTest {
        resizable(mutableListOf(), 200.dp)
        waitForIdle()
        assertEquals(188.dp, header("Name").getBoundsInRoot().right)
        val state = onNode(hasText("DATA"))
        assertTrue(state.getUnclippedBoundsInRoot().right < 0.dp, "the last column is out of sight at the left")
        onNodeWithTag("t").performMouseInput { moveTo(Offset(100f, 60f)); scroll(-20f, ScrollWheel.Horizontal) }
        waitForIdle()
        assertTrue(header("Name").getUnclippedBoundsInRoot().left > 200.dp, "scrolled to the left the first column is out of sight at the right: ${header("Name").getUnclippedBoundsInRoot()}")
    }

    // ---- order ----

    @Test fun theTermsOfADescriptionListStandAtTheRight() {
        val items = listOf(DescriptionItem("Offset", "-12.1", mono = true), DescriptionItem("File", "/work/a.csv", mono = true))
        for (l in DescriptionListLayout.entries) assertMirrored { DescriptionList(items, layout = l) }
    }

    @Test fun theSegmentsOfASegmentedControlRunFromTheRight() {
        assertMirrored { SegmentedControl("Radix", listOf("Decimal", "Hex", "Bin"), value = "Hex") }
        assertMirrored { SegmentedControl("Radix", listOf("Decimal", "Hex", "Bin"), size = SegmentedControlSize.Sm) }
    }

    @Test fun theControlsOfAToolbarRunFromTheRight() {
        val controls: @Composable ToolbarScope.() -> Unit = {
            Button("Find", {})
            Separator()
            Button("Open a file", {}, Modifier.overflowMenuItem("Open a file") {})
            Button("Compare", {}, Modifier.overflowMenuItem("Compare") {})
            Spacer()
            TextField("Filter", placeholder = "Name")
        }
        assertMirrored { Toolbar("Actions", content = controls) }
        assertMirrored { Toolbar("Actions", dense = true, content = controls) }
        assertMirrored(300) { Toolbar("Actions", content = controls) }
        assertMirrored(420) { Toolbar("Actions", overflow = ToolbarOverflow.Menu, content = controls) }
    }

    @Test fun theTextOfAnAccordionStandsAtTheRight() {
        assertMirrored {
            Accordion(listOf(AccordionItem("a", title = { Button("Title", {}) }, defaultOpen = true) { Button("In the body", {}) }))
        }
    }

    // ---- lines and marks ----

    private val tree = listOf(
        TreeNode("a", "First", listOf(TreeNode("b", "Second", listOf(TreeNode("c", "Third"), TreeNode("d", "Fourth"))), TreeNode("e", "Fifth", hasChildren = true)), count = 2),
        TreeNode("f", "Sixth", hasChildren = true),
    )

    @Test fun theLinesOfATree() {
        assertMirrored { TreeView(tree, "Tree", defaultExpandedIds = setOf("a", "b"), defaultSelectedId = "c") }
        assertMirrored { TreeView(tree, "Tree", mono = true, lines = false, defaultExpandedIds = setOf("a", "b")) }
    }

    /** Where the middle of a glyph's ink is, from 0 at the left to 1: a glyph is text, which the comparison leaves out. */
    private fun inkCentre(layout: LayoutDirection, cls: String, content: @Composable () -> Unit): Float {
        val r = renderAtDensities(1200, 200, listOf(2f), probes = true) { CompositionLocalProvider(LocalLayoutDirection provides layout, content = content) }
        val b = r.boxes.first { it.cls == cls }
        val xs = (b.x * 2).toInt() until ((b.x + b.w) * 2).toInt()
        val ys = (b.y * 2).toInt() until ((b.y + b.h) * 2).toInt()
        val ground = r[xs.first, ys.first]
        val inked = xs.flatMap { x -> ys.map { y -> x to y } }.filter { (x, y) -> r[x, y] != ground }.map { it.first - xs.first }
        return (inked.average() / xs.count()).toFloat()
    }

    @Test fun theArrowOfAClosedBranchPointsToItsName() {
        val content: @Composable () -> Unit = { TreeView(listOf(TreeNode("a", "First", hasChildren = true)), "Tree") }
        val (ltr, rtl) = LayoutDirection.entries.map { inkCentre(it, "bt-treeview-glyph", content) }
        // More of a ▸ is at its left, and of a ◂ at its right.
        assertTrue(ltr < 0.5f && rtl > 0.5f && kotlin.math.abs(ltr + rtl - 1f) < 0.05f, "left to right $ltr, right to left $rtl")
    }

    @Test fun theDividersOfTheFields() {
        assertMirrored { TextField("Offset", value = "1", unit = "Hz") }
        assertMirrored { NumberField("Offset", value = 1.0, unit = "Hz") }
        assertMirrored { NumberField("Offset", value = 1.0) }
        assertMirrored { Textarea("Note") }
    }

    @Test fun theEdgesOfRowsToastsStepsAndTheSidebar() {
        assertMirrored { ListView({ 3 }, { it }, "Rows", 1, { _, _ -> }, Modifier.btProbe("list").height(100.dp)) { _, _ -> } }
        assertMirrored { Combobox("Gain", listOf("a", "b"), open = true, value = "a") }
        assertMirrored { Toast("Title", "Body", onDismiss = {}) }
        assertMirrored(800, 300) { Box(Modifier.size(800.dp, 300.dp)) { ToastRegion { Toast("Title", "Body", onDismiss = {}) } } }
        assertMirrored { Stepper(listOf(StepperStep("a", "One"), StepperStep("b", "Two")), 1, orientation = StepperOrientation.Vertical) }
        assertMirrored(800) {
            Sidebar(
                listOf(
                    SidebarSection(listOf(SidebarItem("#a", "One", count = 3, current = true), SidebarItem("#b", "Two")), title = "Open", collapsible = true),
                    SidebarSection(listOf(SidebarItem("#c", "Three")), title = "Closed", collapsible = true, defaultOpen = false),
                ),
            )
        }
    }

    @Test fun aLinkAndACardEndInTheirArrow() {
        assertMirrored { Link("https://example.org/", external = true) { BtText("The guide") } }
        assertMirrored { Card("Text", title = "Title", href = "https://example.org/") }
    }

    @Test fun aProgressBarWithoutAValueRunsFromTheRight() {
        assertMirrored { ProgressBar(label = "Working") }
    }

    /** The mark of the Loader is drawn as it is left to right, in one piece. */
    @Test fun theLoadersMarkIsNotTakenApart() {
        val c = mirrorComparison(200, 200) { Loader(size = LoaderSize.Lg) }
        val (ltr, rtl) = listOf(c.ltr, c.rtl).map { p -> p.boxes.first { it.cls == "bt-loader" }.let { b -> p.boxes.filter { it.cls.startsWith("bt-loader-") }.map { (it.x - b.x) to it.y } } }
        assertEquals(ltr, rtl)
        fun ink(p: BtPicture) = p.boxes.first { it.cls == "bt-loader" }.let { b ->
            (0 until b.h.toInt()).flatMap { y -> (0 until b.w.toInt()).map { x -> p.pixels[(b.y.toInt() + y) * p.width + b.x.toInt() + x] } }
        }
        assertEquals(ink(c.ltr), ink(c.rtl))
    }

    // ---- the arrow keys ----

    private fun ComposeUiTest.key(tag: String, key: Key) {
        onNodeWithTag(tag).performKeyInput { pressKey(key) }
        waitForIdle()
    }

    @Test fun inATreeTheLeftArrowOpensAndGoesInAndTheRightArrowGoesBack() = runComposeUiTest {
        val selected = mutableListOf<String>()
        val open = mutableListOf<Set<String>>()
        rtl { TreeView(tree, "Tree", Modifier.testTag("tree"), defaultSelectedId = "a", onSelect = { selected += it }, onExpandedChange = { open += it }) }
        onNodeWithTag("tree").requestFocus()
        key("tree", Key.DirectionLeft)
        assertEquals(listOf(setOf("a")), open)
        key("tree", Key.DirectionLeft)
        assertEquals("b", selected.last(), "into the open branch")
        key("tree", Key.DirectionRight)
        assertEquals("a", selected.last(), "back to the parent")
        key("tree", Key.DirectionRight)
        assertEquals(emptySet(), open.last())
    }

    @Test fun inARowOfSegmentsOrTabsTheLeftArrowGoesToTheNext() = runComposeUiTest {
        val chosen = mutableListOf<String>()
        rtl {
            Column {
                SegmentedControl("Radix", listOf("Dec", "Hex", "Bin"), defaultValue = "Dec", onChange = { chosen += it })
                Tabs(listOf(TabItem("one", "One"), TabItem("two", "Two")), onChange = { chosen += it })
            }
        }
        onNode(hasText("Dec")).requestFocus()
        onNode(hasText("Dec")).performKeyInput { pressKey(Key.DirectionLeft) }
        waitForIdle()
        onNode(hasText("Hex")).performKeyInput { pressKey(Key.DirectionRight) }
        waitForIdle()
        onNode(hasText("One")).requestFocus()
        onNode(hasText("One")).performKeyInput { pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertEquals(listOf("Hex", "Dec", "two"), chosen)
    }

    @Test fun inAToolbarTheLeftArrowGoesToTheNextControl() = runComposeUiTest {
        rtl { Toolbar("Actions") { for (n in listOf("a", "b", "c")) Button(n, {}, Modifier.testTag(n)) } }
        onNodeWithTag("a").requestFocus()
        key("a", Key.DirectionLeft)
        onNodeWithTag("b").assertIsFocused()
        key("b", Key.DirectionRight)
        onNodeWithTag("a").assertIsFocused()
    }

    @Test fun theLeftArrowOpensASubmenuWhichStandsAtTheLeft() = runComposeUiTest {
        val items = listOf(MenuItem.Submenu("new", "New", listOf(MenuItem.Submenu("more", "More", listOf(MenuItem.Action("key", "Key"))))), MenuItem.Action("x", "Delete"))
        rtl { ContextMenu(items, position = DpOffset(700.dp, 20.dp), onClose = {}) }
        waitForIdle()
        fun item(label: String) = onNode(hasText(label) and hasClickAction())
        // The menu's corner at the right is at the point it was opened at.
        assertEquals(700.dp, item("New").getBoundsInRoot().right)
        item("New").performKeyInput { pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertTrue(item("More").getBoundsInRoot().right <= item("New").getBoundsInRoot().left)
        item("New").performKeyInput { pressKey(Key.DirectionLeft) }
        waitForIdle()
        item("Key").assertExists()
        item("New").performKeyInput { pressKey(Key.DirectionRight); pressKey(Key.DirectionRight) }
        waitForIdle()
        item("More").assertDoesNotExist()
        item("New").assertExists()
    }

    /** [KeyboardAction.MoveCaret] counts characters. A panel turns it for a Hebrew text: `RightToLeftValuesTest`. */
    @Test fun aCaretActionCountsCharactersInAnyText() {
        val left = KeyboardAction.MoveCaret(-1)
        fun caret(text: String, at: Int, a: KeyboardAction) = TextFieldValue(text, TextRange(at)).applyKeyboardAction(a).selection
        assertEquals(TextRange(1), caret("-12.1", 2, left))
        val hebrew = "\u05E9\u05DC\u05D5\u05DD"
        assertEquals(TextRange(1), caret(hebrew, 2, left))
        assertEquals(TextRange(3), caret(hebrew, 2, KeyboardAction.MoveCaret(1)))
    }

    // ---- what a menu key opens, and what is revealed ----

    @Test fun theMenuKeyOpensAtTheRightCornerOfARow() = runComposeUiTest {
        val at = mutableListOf<Offset>()
        rtl {
            Column(Modifier.width(400.dp)) {
                DataTable(columns, values, { it.id }, Modifier.testTag("t"), selectedId = "a", onSelect = {}, onRowContextMenu = { _, p -> at += p })
                TreeView(tree, "Tree", Modifier.testTag("tree"), defaultSelectedId = "a", onContextMenu = { _, p -> at += p })
                ListView({ 3 }, { it }, "Rows", 1, { _, _ -> }, Modifier.testTag("list").height(100.dp), onRowContextMenu = { _, p -> at += p }) { _, _ -> }
            }
        }
        val body = onNode(isFocusable() and hasAnyAncestor(hasTestTag("t")) and !hasText("NAME"))
        body.requestFocus()
        body.performKeyInput { pressKey(MenuKey) }
        for (tag in listOf("tree", "list")) {
            onNodeWithTag(tag).requestFocus()
            key(tag, MenuKey)
        }
        waitForIdle()
        val right = onNodeWithTag("t").getBoundsInRoot().right.value * density.density
        assertEquals(listOf(right, right, right), at.map { it.x })
    }

    @Test fun theChosenTabIsScrolledIntoView() = runComposeUiTest {
        val items = listOf("Overview", "Ports", "Registers", "Timing", "Constraints").map { TabItem(it.lowercase(), it) }
        var value by mutableStateOf("constraints")
        rtl { Box(Modifier.width(240.dp)) { Tabs(items, value = value) } }
        fun hidden(label: String) = onNode(hasText(label)).fetchSemanticsNode().let { it.size.width - it.boundsInRoot.width }
        waitForIdle()
        assertTrue(hidden("Constraints") <= 1f && hidden("Overview") > 1f, "the last tab is in view, at the left")
        value = "overview"
        waitForIdle()
        assertTrue(hidden("Overview") <= 1f && hidden("Constraints") > 1f, "and the first one, at the right")
    }

    /** The titles run to the left, and submenus open there. */
    @OptIn(androidx.compose.ui.InternalComposeUiApi::class)
    @Test fun theArrowsOfAMenuBarFollowItsTitles() {
        val state = MenuBarState().apply {
            menus = listOf(
                MenuBarMenu("File", items = listOf(MenuBarItem.Submenu("Recent", listOf(MenuBarItem.Action("a", {}))), MenuBarItem.Action("Quit", {}))),
                MenuBarMenu("View", items = listOf(MenuBarItem.Action("Wrap", {}))),
                MenuBarMenu("Help", items = listOf(MenuBarItem.Action("About", {}))),
            )
        }
        fun press(key: Key) = state.onKeyEvent(androidx.compose.ui.input.key.KeyEvent(key, androidx.compose.ui.input.key.KeyEventType.KeyDown))
        for (rtl in listOf(false, true)) {
            state.rtl = rtl
            val (on, back) = if (rtl) Key.DirectionLeft to Key.DirectionRight else Key.DirectionRight to Key.DirectionLeft
            state.focusBar()
            press(on)
            assertEquals(1, state.highlightedMenu, "the next title, right to left: $rtl")
            press(back)
            assertEquals(0, state.highlightedMenu)
            press(Key.DirectionDown)
            press(on)
            assertEquals(listOf(0, 0), state.activePath, "into the submenu")
            press(back)
            assertEquals(listOf(0), state.activePath, "and out of it")
            press(back)
            assertEquals(2, state.openMenu, "the menu before")
            state.close()
        }
    }
}
