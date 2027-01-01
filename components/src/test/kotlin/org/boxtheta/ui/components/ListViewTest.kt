package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.revealItem
import org.boxtheta.ui.testkit.BtSceneRoot
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The list whose rows the application draws. Rows are 28 dp high, ten to a list of 280 dp, unless a test says otherwise. */
@OptIn(ExperimentalTestApi::class)
class ListViewTest {
    /** An application that keeps the selected row by its index, and what it was told. */
    private class App(selected: Int? = null) {
        var selected by mutableStateOf(selected)
        val state = LazyListState()
        val log = mutableListOf<String>()
        val places = mutableListOf<Offset>()

        fun select(index: Int, cause: SelectionCause) {
            log += "select $index $cause"
            selected = index
        }

        /** What was logged since the last time. */
        fun told(): List<String> = log.toList().also { log.clear() }
    }

    @Composable
    private fun Numbers(app: App, count: Int, modifier: Modifier = Modifier, isSelectable: (Int) -> Boolean = { true }) = ListView(
        { count }, { it }, "Numbers", app.selected, app::select, modifier.width(300.dp).height(280.dp).testTag("l"),
        onActivate = { app.log += "activate $it" },
        onRowContextMenu = { i, at ->
            app.log += "menu $i"
            app.places += at
        },
        isSelectable = isSelectable,
        state = app.state,
    ) { i, _ -> BtText("row $i") }

    private fun ComposeUiTest.list(): SemanticsNodeInteraction = onNodeWithTag("l")
    private fun ComposeUiTest.row(text: String) = onNode(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo))

    /** Presses the keys one after the other on whatever has the focus. */
    private fun ComposeUiTest.press(first: Key, second: Key? = null, third: Key? = null, fourth: Key? = null) {
        for (key in listOfNotNull(first, second, third, fourth)) {
            onNode(isRoot()).performKeyInput { pressKey(key) }
            waitForIdle()
        }
    }

    /** What is on the rows on screen, from the top, those that are only partly there too. */
    private fun ComposeUiTest.shown(): List<String> =
        onAllNodes(hasAnyAncestor(hasTestTag("l")) and SemanticsMatcher.keyIsDefined(SemanticsProperties.CollectionItemInfo)).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0 }.sortedBy { it.positionInRoot.y }
            .map { it.config[SemanticsProperties.Text].first().text }

    private fun ComposeUiTest.selectedRows(): List<String> =
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("l"))).fetchSemanticsNodes().map { it.config[SemanticsProperties.Text].first().text }

    private fun ComposeUiTest.topOf(text: String): Float = row(text).fetchSemanticsNode().positionInRoot.y

    // ---- Very many rows ---------------------------------------------------------------------------------------

    @Test fun ofAMillionRowsOnlyThoseOnScreenAreMade() = runComposeUiTest {
        val app = App()
        val made = HashSet<Int>()
        var asked = 0
        setBtContent {
            ListView(
                { 1_000_000 }, { it.also { asked++ } }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"),
                isSelectable = { asked++; true }, state = app.state,
            ) { i, _ ->
                made += i
                BtText("row $i")
            }
        }
        waitForIdle()
        assertTrue(made.size <= 15, "$made were made")
        assertTrue(asked < 2_000, "$asked rows were asked about")
        assertEquals(1_000_000, list().fetchSemanticsNode().config[SemanticsProperties.CollectionInfo].rowCount)

        list().requestFocus()
        made.clear()
        asked = 0
        press(Key.MoveEnd)
        assertEquals(999_999, app.selected)
        assertEquals("row 999999", shown().last())
        press(Key.PageUp)
        assertEquals(999_990, app.selected)
        // Changed by the application, to a row far away, which is then the one the keys go on from.
        app.selected = 500_000
        waitForIdle()
        press(Key.DirectionDown)
        assertEquals(500_001, app.selected)
        assertEquals(listOf("row 500001"), selectedRows())
        assertTrue(made.size <= 80, "${made.size} were made")
        assertTrue(asked < 10_000, "$asked rows were asked about")
    }

    @Test fun aStepOfTheSelectionDrawsOnlyTheTwoRowsAnew() = runComposeUiTest {
        val app = App(3)
        val drawn = mutableListOf<Int>()
        // Made once, out here: one that is made with each selection is another one, and all rows are drawn by it.
        val row: @Composable (Int, ListRowState) -> Unit = { i, state ->
            drawn += i
            BtText(if (state.selected) "row $i, selected" else "row $i")
        }
        setBtContent {
            ListView({ 1_000 }, { "n$it" }, "Numbers", app.selected, app::select, Modifier.height(280.dp).testTag("l"), state = app.state, row = row)
        }
        list().requestFocus()
        waitForIdle()
        drawn.clear()
        press(Key.DirectionDown)
        assertEquals(setOf(3, 4), drawn.toSet())
    }

    // ---- Keyboard ---------------------------------------------------------------------------------------------

    @Test fun theKeysMoveTheSelection() = runComposeUiTest {
        val app = App(0)
        setBtContent { Numbers(app, 100) }
        list().requestFocus()
        press(Key.DirectionDown, Key.DirectionDown, Key.DirectionUp)
        assertEquals(listOf("select 1 Keyboard", "select 2 Keyboard", "select 1 Keyboard"), app.told())
        // Ten rows are on screen: a page leaves one of them in sight.
        press(Key.PageDown, Key.PageDown, Key.PageUp)
        assertEquals(listOf("select 10 Keyboard", "select 19 Keyboard", "select 10 Keyboard"), app.told())
        press(Key.MoveEnd, Key.PageDown, Key.DirectionDown)
        assertEquals(listOf("select 99 Keyboard", "select 99 Keyboard"), app.told(), "↓ on the last row selects nothing")
        press(Key.MoveHome, Key.PageUp, Key.DirectionUp)
        assertEquals(listOf("select 0 Keyboard", "select 0 Keyboard"), app.told(), "nor does ↑ on the first")
        press(Key.Spacebar)
        assertEquals(listOf("select 0 Keyboard"), app.told(), "each time, also the selected row")
        press(Key.Enter, Key.NumPadEnter)
        assertEquals(listOf("activate 0", "activate 0"), app.told())
        onNode(isRoot()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.DirectionDown); pressKey(Key.Enter) } }
        onNode(isRoot()).performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.MoveEnd) } }
        waitForIdle()
        assertEquals(emptyList(), app.told(), "with a modifier they are not the list's")
    }

    @Test fun withoutASelectionTheKeysGoFromTheFirstRowAndPastTheEndFromTheLast() = runComposeUiTest {
        val app = App()
        setBtContent { Numbers(app, 30) }
        list().requestFocus()
        press(Key.Spacebar)
        assertEquals(0, app.selected)
        app.selected = null
        waitForIdle()
        press(Key.DirectionDown)
        assertEquals(1, app.selected)
        app.selected = 30
        waitForIdle()
        assertEquals(emptyList(), selectedRows())
        press(Key.DirectionUp)
        assertEquals(28, app.selected)
    }

    @Test fun theSelectedRowIsShownByTheLeastMovement() = runComposeUiTest {
        val app = App(8)
        setBtContent { Numbers(app, 100) }
        list().requestFocus()
        press(Key.DirectionDown)
        assertEquals("row 0", shown().first(), "row 9 is on screen as it is")
        press(Key.DirectionDown)
        assertEquals("row 1" to "row 10", shown().first() to shown().last())
        repeat(9) { press(Key.DirectionUp) }
        assertEquals(1, app.selected)
        assertEquals("row 1", shown().first())
        press(Key.DirectionUp)
        assertEquals("row 0", shown().first())
    }

    @Test fun theListIsOneTabStop() = runComposeUiTest {
        val app = App(2)
        setBtContent {
            Column {
                Button("before", {}, Modifier.testTag("before"))
                Numbers(app, 5)
                Button("after", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        press(Key.Tab)
        list().assertIsFocused()
        press(Key.Tab)
        onNodeWithTag("after").assertIsFocused()
    }

    @Test fun theApplicationGivesTheListTheFocus() = runComposeUiTest {
        val app = App(2)
        val focus = FocusRequester()
        setBtContent { ListView({ 5 }, { it }, "Numbers", app.selected, app::select, Modifier.height(280.dp).testTag("l"), rowsFocus = focus) { i, _ -> BtText("row $i") } }
        runOnIdle { focus.requestFocus() }
        list().assertIsFocused()
        press(Key.DirectionDown)
        assertEquals(3, app.selected)
    }

    // ---- Keys of the application ------------------------------------------------------------------------------

    /** A tree of ten groups of 20, laid out by the application, with the keys of the library's TreeView. */
    private class Groups {
        val open = mutableStateMapOf<Int, Boolean>()
        var selected by mutableStateOf<String?>("g0")
        val asked = mutableListOf<String>()
        val rows: List<String> get() = (0 until 10).flatMap { g -> listOf("g$g") + if (open[g] == true) List(20) { "g$g/$it" } else emptyList() }

        fun onKey(index: Int, e: KeyEvent): Boolean {
            assertEquals(KeyEventType.KeyDown, e.type, "a key counts once")
            val name = rows[index]
            asked += "$name ${e.key.keyCode}"
            val group = name.substringBefore('/').drop(1).toInt()
            when {
                e.key == Key.DirectionRight && name.contains('/') -> return false
                e.key == Key.DirectionRight -> if (open[group] == true) selected = "$name/0" else open[group] = true
                e.key == Key.DirectionLeft -> if (name.contains('/')) selected = "g$group" else open[group] = false
                e.key == Key.C && e.isCtrlPressed -> selected = "g9"
                e.key == Key.MoveEnd -> Unit
                else -> return false
            }
            return true
        }
    }

    @Test fun theApplicationIsAskedFirstAndWhatItSelectsIsShown() = runComposeUiTest {
        val groups = Groups()
        val state = LazyListState()
        setBtContent {
            val rows = groups.rows
            ListView(
                { rows.size }, { rows[it] }, "Groups", groups.selected?.let(rows::indexOf), { i, _ -> groups.selected = rows[i] },
                Modifier.width(300.dp).height(280.dp).testTag("l"), onRowKey = groups::onKey, state = state,
            ) { i, _ -> BtText(rows[i]) }
        }
        list().requestFocus()
        press(Key.DirectionRight)
        assertEquals("g0/0", shown()[1], "opened")
        press(Key.DirectionRight)
        assertEquals("g0/0", groups.selected)
        repeat(15) { press(Key.DirectionDown) }
        assertEquals("g0/15", groups.selected)
        assertTrue("g0" !in shown())
        press(Key.DirectionLeft)
        assertEquals(listOf("g0"), selectedRows())
        assertEquals("g0", shown().first(), "what the application selected with a key is scrolled to")
        runOnIdle { state.requestScrollToItem(12) }
        waitForIdle()
        press(Key.MoveEnd)
        assertEquals("g0", groups.selected, "taken by the application, it is not the list's any more")
        assertEquals("g0/11", shown().first(), "and scrolls nothing when the same row stays selected")
        onNode(isRoot()).performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        waitForIdle()
        assertEquals("g9", shown().last(), "keys with a modifier are asked about too")
        assertTrue(groups.asked.last().startsWith("g0 "), "it is told the row the key meant: ${groups.asked.last()}")
    }

    @Test fun aSelectionTheApplicationChangesByItselfDoesNotScrollAndItCanScrollToARow() = runComposeUiTest {
        val app = App(0)
        lateinit var scope: CoroutineScope
        setBtContent {
            scope = rememberCoroutineScope()
            Numbers(app, 1_000)
        }
        app.selected = 500
        waitForIdle()
        assertEquals("row 0", shown().first())
        runOnIdle { scope.launch { app.state.revealItem(500) } }
        waitForIdle()
        assertEquals("row 500", shown().last())
    }

    // ---- Pointer ----------------------------------------------------------------------------------------------

    @Test fun aClickSelectsAndTakesTheFocusAndADoubleClickActivates() = runComposeUiTest {
        val app = App()
        setBtContent { Numbers(app, 100) }
        row("row 3").performClick()
        waitForIdle()
        assertEquals(listOf("select 3 Click"), app.told())
        list().assertIsFocused()
        mainClock.advanceTimeBy(1_000)
        row("row 3").performClick()
        waitForIdle()
        assertEquals(listOf("select 3 Click"), app.told(), "a click on the selected row is one too")
        mainClock.advanceTimeBy(1_000)
        row("row 5").performMouseInput { doubleClick() }
        waitForIdle()
        assertEquals(listOf("select 5 Click", "select 5 Click", "activate 5"), app.told())
        press(Key.DirectionDown)
        assertEquals(listOf("select 6 Keyboard"), app.told())
    }

    @Test fun twoClicksOnTwoRowsAreNoDoubleClick() = runComposeUiTest {
        val app = App()
        val names = mutableStateListOf("a", "b", "c")
        setBtContent {
            ListView(
                { names.size }, { names[it] }, "Names", null, { i, _ -> app.log += "select ${names[i]}" }, Modifier.width(300.dp).height(280.dp).testTag("l"),
                onActivate = { app.log += "activate ${names[it]}" },
            ) { i, _ -> BtText(names[i]) }
        }
        list().performMouseInput { moveTo(Offset(40f, 10f)); press(); release() }
        waitForIdle()
        // Another row comes under the pointer, and what has shown "a" shows it: a lazy list uses its rows again.
        names.clear()
        names.addAll(listOf("x", "y", "z"))
        waitForIdle()
        list().performMouseInput { press(); release() }
        waitForIdle()
        names.removeAt(0)
        waitForIdle()
        list().performMouseInput { press(); release() }
        waitForIdle()
        assertEquals(listOf("select a", "select x", "select y"), app.told())
    }

    @Test fun aClickOnARowThatIsPartlyInViewShowsAllOfIt() = runComposeUiTest {
        val app = App()
        setBtContent { Numbers(app, 100, Modifier.heightIn(max = 270.dp)) }
        list().performMouseInput { moveTo(Offset(40f, 260f)); press(); release() }
        waitForIdle()
        assertEquals(9, app.selected)
        assertEquals(list().fetchSemanticsNode().boundsInRoot.bottom, row("row 9").fetchSemanticsNode().let { it.positionInRoot.y + it.size.height })
    }

    @Test fun theContextMenuOfARow() = runComposeUiTest {
        val app = App(1)
        setBtContent { Numbers(app, 100) }
        val bounds = row("row 4").fetchSemanticsNode().boundsInWindow
        row("row 4").performMouseInput { rightClick(Offset(40f, 10f)) }
        waitForIdle()
        assertEquals(listOf("select 4 ContextMenu", "menu 4"), app.told())
        assertEquals(Offset(bounds.left + 40f, bounds.top + 10f), app.places.last())
        list().assertIsFocused()
        row("row 4").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(listOf("menu 4"), app.told(), "it is selected as it is")

        press(MenuKey)
        onNode(isRoot()).performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) } }
        waitForIdle()
        assertEquals(listOf("menu 4", "menu 4"), app.told())
        assertEquals(listOf(bounds.bottomLeft, bounds.bottomLeft), app.places.takeLast(2))

        // Of a row that is not in view, and not selected yet: it is shown first, and the menu is where it is then.
        app.selected = null
        runOnIdle { app.state.requestScrollToItem(50) }
        waitForIdle()
        press(MenuKey)
        assertEquals(listOf("select 0 ContextMenu", "menu 0"), app.told())
        assertEquals("row 0", shown().first())
        assertEquals(row("row 0").fetchSemanticsNode().boundsInWindow.bottomLeft, app.places.last())
    }

    // ---- Rows that cannot be selected -------------------------------------------------------------------------

    /** Every fifth row is a heading, the first one too. */
    private val notFifth: (Int) -> Boolean = { it % 5 != 0 }

    @Test fun headingsAreSteppedOver() = runComposeUiTest {
        val app = App()
        setBtContent { Numbers(app, 101, isSelectable = notFifth) }
        list().requestFocus()
        press(Key.Spacebar)
        assertEquals(1, app.selected, "the first row that can be selected")
        app.selected = 4
        waitForIdle()
        press(Key.DirectionDown)
        assertEquals(6, app.selected)
        press(Key.PageDown)
        assertEquals(16, app.selected, "15 is a heading")
        press(Key.DirectionUp)
        assertEquals(14, app.selected)
        press(Key.PageUp, Key.PageUp)
        assertEquals(1, app.selected, "nothing can be selected at the top itself")
        press(Key.MoveEnd)
        assertEquals(99, app.selected)
        assertEquals("row 100", shown().last(), "no key leads to the heading at the end, so it is shown with the last row")
        press(Key.DirectionDown, Key.PageDown)
        assertEquals(99, app.selected)
        press(Key.MoveHome)
        assertEquals(1, app.selected)
        assertEquals("row 0", shown().first())
    }

    @Test fun aHeadingTakesNoClickAndHasNoSelection() = runComposeUiTest {
        val app = App()
        setBtContent {
            ListView(
                { 3 }, { it }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"),
                onRowContextMenu = { i, _ -> app.log += "menu $i" }, isSelectable = { it > 0 },
            ) { i, _ -> BtText("row $i", if (i == 0) Modifier.semantics { heading() } else Modifier) }
        }
        row("row 0").performMouseInput { doubleClick(); rightClick() }
        waitForIdle()
        assertEquals(emptyList(), app.told())
        val title = row("row 0").fetchSemanticsNode().config
        assertNull(title.getOrNull(SemanticsProperties.Selected))
        assertNull(title.getOrNull(SemanticsActions.OnClick))
        assertTrue(SemanticsProperties.Heading in title, "what the application says of its row is said of the row")
    }

    @Test fun aListWithNothingToSelectLeavesTheKeysAlone() = runComposeUiTest {
        val app = App()
        setBtContent { Numbers(app, 5, isSelectable = { false }) }
        list().requestFocus()
        press(Key.DirectionDown, Key.MoveEnd, Key.Enter, MenuKey)
        assertEquals(emptyList(), app.told())
    }

    // ---- Rows that change -------------------------------------------------------------------------------------

    /** Rows with names of their own, the selected one kept by its name. */
    private class Names(count: Int) {
        val rows = mutableStateListOf<String>().apply { repeat(count) { add("n$it") } }
        var selected by mutableStateOf<String?>(null)
        var told = 0
        val state = LazyListState()
    }

    @Composable
    private fun NameList(names: Names) = ListView(
        { names.rows.size }, { names.rows[it] }, "Names", names.selected?.let(names.rows::indexOf)?.takeIf { it >= 0 },
        { i, _ ->
            names.told++
            names.selected = names.rows[i]
        },
        Modifier.width(300.dp).height(280.dp).testTag("l"), state = names.state,
    ) { i, _ -> BtText(names.rows[i]) }

    @Test fun rowsThatComeAndGoAboveLeaveTheSelectionAndTheViewWhereTheyAre() = runComposeUiTest {
        val names = Names(100)
        names.selected = "n55"
        setBtContent { NameList(names) }
        list().requestFocus()
        runOnIdle { names.state.requestScrollToItem(50) }
        waitForIdle()
        val top = topOf("n55")
        names.rows.addAll(0, List(20) { "new$it" })
        waitForIdle()
        assertEquals(listOf("n55"), selectedRows())
        assertEquals(top, topOf("n55"))
        names.rows.removeRange(0, 30)
        waitForIdle()
        assertEquals(listOf("n55"), selectedRows())
        assertEquals(top, topOf("n55"))
        assertEquals(0, names.told, "the application is not told of what it did")
        press(Key.DirectionDown)
        assertEquals("n56", names.selected)
    }

    @Test fun rowsThatComeAboveASelectionOutOfViewDoNotScrollToIt() = runComposeUiTest {
        val names = Names(100)
        names.selected = "n5"
        setBtContent { NameList(names) }
        runOnIdle { names.state.requestScrollToItem(50) }
        waitForIdle()
        names.rows.add(0, "new")
        waitForIdle()
        assertEquals("n50", shown().first())
    }

    @Test fun theSelectedRowGoes() = runComposeUiTest {
        val names = Names(100)
        names.selected = "n3"
        setBtContent { NameList(names) }
        list().requestFocus()
        names.rows.remove("n3")
        waitForIdle()
        assertEquals(emptyList(), selectedRows())
        press(Key.DirectionDown)
        assertEquals("n1", names.selected, "from the first row, when the application has put none in its place")
    }

    @Test fun rowsThatGoAreNotAskedFor() = runComposeUiTest {
        val names = Names(100)
        setBtContent { NameList(names) }
        runOnIdle { names.state.requestScrollToItem(90) }
        waitForIdle()
        // Each row reads the list itself, and would fail for an index that is not there any more.
        names.rows.removeRange(5, 100)
        waitForIdle()
        assertEquals(listOf("n0", "n1", "n2", "n3", "n4"), shown())
        names.rows.clear()
        waitForIdle()
        assertEquals(emptyList(), shown())
    }

    @Test fun withAnotherStateTheRowsAreMadeAfresh() = runComposeUiTest {
        var state by mutableStateOf(LazyListState())
        var made = 0
        setBtContent {
            ListView({ 3 }, { it }, "Numbers", null, { _, _ -> }, Modifier.height(280.dp).testTag("l"), state = state) { i, _ ->
                remember { made++ }
                BtText("row $i")
            }
        }
        list().requestFocus()
        assertEquals(3, made)
        state = LazyListState()
        waitForIdle()
        assertEquals(6, made)
        list().assertIsFocused()
    }

    // ---- What the list is without rows ------------------------------------------------------------------------

    @Test fun withoutRowsTheListShowsWhatItIsGivenAndKeepsTheFocus() = runComposeUiTest {
        var count by mutableStateOf(3)
        val app = App()
        setBtContent {
            ListView({ count }, { it }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"), empty = { BtText("Nothing here") }) { i, _ ->
                BtText("row $i")
            }
        }
        onNodeWithText("Nothing here").assertDoesNotExist()
        list().requestFocus()
        count = 0
        waitForIdle()
        onNodeWithText("Nothing here").assertExists()
        list().assertIsFocused()
        press(Key.DirectionDown, MenuKey)
        assertEquals(emptyList(), app.told())
        assertEquals(BtColorTokens.light.focus, pixel(1f, 100f), "the focus is shown on the list")
        count = 3
        waitForIdle()
        onNodeWithText("Nothing here").assertDoesNotExist()
        press(Key.DirectionDown)
        assertEquals(1, app.selected)
    }

    // ---- Semantics --------------------------------------------------------------------------------------------

    @Test fun assistiveTechnologyIsToldOfTheListAndItsRows() = runComposeUiTest {
        val app = App(1)
        setBtContent { Numbers(app, 200) }
        val list = list().fetchSemanticsNode().config
        assertEquals(listOf("Numbers"), list[SemanticsProperties.ContentDescription])
        assertEquals(200 to 1, list[SemanticsProperties.CollectionInfo].let { it.rowCount to it.columnCount })
        for (i in 0..2) {
            val row = row("row $i").fetchSemanticsNode().config
            assertEquals(i, row[SemanticsProperties.CollectionItemInfo].rowIndex)
            assertEquals(i == 1, row[SemanticsProperties.Selected])
        }
        row("row 2").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(listOf("select 2 Click"), app.told())
        list().assertIsFocused()
    }

    // ---- Look -------------------------------------------------------------------------------------------------

    private fun ComposeUiTest.pixel(x: Float, y: Float): Color = list().captureToImage().toPixelMap()[x.toInt(), y.toInt()]

    @Test fun theListDrawsTheStatesOfItsRows() = runComposeUiTest {
        val app = App(1)
        val c = BtColorTokens.light
        setBtContent(reducedMotion = true) { Numbers(app, 5) }
        assertEquals(c.surface, pixel(200f, 14f))
        assertEquals(c.signal to c.signalSoft, pixel(1f, 42f) to pixel(200f, 42f), "the selection mark")
        list().performMouseInput { moveTo(Offset(200f, 70f)) }
        waitForIdle()
        assertEquals(c.surfaceRaised, pixel(250f, 70f))
        list().requestFocus()
        press(Key.DirectionDown)
        assertEquals(c.focus, pixel(299f, 70f), "the focus ring")
        assertEquals(c.surface, pixel(299f, 42f))
    }

    @Test fun toldNotToTheListLeavesTheStatesToTheRow() = runComposeUiTest {
        val app = App(1)
        val c = BtColorTokens.light
        val states = HashMap<Int, ListRowState>()
        setBtContent(reducedMotion = true) {
            ListView(
                { 5 }, { it }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"),
                rowPadding = PaddingValues(), drawsRowStates = false,
            ) { i, state ->
                states[i] = state
                BtText("row $i", Modifier.fillMaxSize().background(if (state.hovered) c.caution else c.surface))
            }
        }
        list().performMouseInput { moveTo(Offset(200f, 42f)) }
        waitForIdle()
        // Under the text, where the list's selection mark would be, and at the other end.
        assertEquals(c.caution to c.caution, pixel(1f, 53f) to pixel(299f, 42f), "the row's own, over all of it")
        list().requestFocus()
        waitForIdle()
        fun ListRowState.all() = Triple(selected, focused, hovered)
        assertEquals(Triple(true, true, true), states.getValue(1).all())
        assertEquals(Triple(false, false, false), states.getValue(2).all())
    }

    @Test fun rowsAreAsHighAsToldOrAsTheirContent() = runComposeUiTest {
        var height by mutableStateOf<Dp?>(24.dp)
        setBtContent {
            ListView(
                { 3 }, { it }, "Numbers", null, { _, _ -> }, Modifier.width(300.dp).heightIn(max = 280.dp).testTag("l"), rowHeight = height,
                rowPadding = PaddingValues(5.dp), contentPadding = PaddingValues(vertical = 4.dp),
            ) { i, _ -> BtText("row $i", Modifier.height((10 * (i + 1)).dp)) }
        }
        fun heights() = List(3) { row("row $it").fetchSemanticsNode().size.height }
        assertEquals(listOf(24, 24, 24), heights())
        assertEquals(3 * 24 + 8, list().fetchSemanticsNode().size.height, "no higher than its rows")
        height = null
        waitForIdle()
        assertEquals(listOf(20, 30, 40), heights())
        assertEquals(90 + 8, list().fetchSemanticsNode().size.height)
    }

    // ---- Controls in a row ------------------------------------------------------------------------------------

    @Test fun aControlInARowKeepsItsPressesAndItsKeys() = runComposeUiTest {
        val app = App(0)
        setBtContent {
            ListView(
                { 5 }, { it }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"),
                onActivate = { app.log += "activate $it" }, onRowKey = { i, _ -> app.log += "key $i"; false },
            ) { i, _ ->
                Row {
                    BtText("row $i")
                    if (i == 2) Button("Clear", { app.log += "clear" }, Modifier.testTag("clear"), ButtonVariant.Ghost, ButtonSize.Sm)
                }
            }
        }
        onNodeWithTag("clear").performClick()
        waitForIdle()
        assertEquals(listOf("clear"), app.told())
        list().assertIsNotFocused()
        list().requestFocus()
        press(Key.Tab)
        onNodeWithTag("clear").assertIsFocused()
        list().assertIsNotFocused()
        app.told()
        press(Key.Enter, Key.DirectionDown)
        assertEquals(listOf("clear"), app.told())
        assertEquals(0, app.selected)
    }

    @Test fun theFocusRingOfAControlIsNotCoveredByTheRowBelow() = runComposeUiTest {
        val app = App(2)
        val c = BtColorTokens.light
        setBtContent {
            ListView({ 5 }, { it }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"), rowPadding = PaddingValues()) { i, _ ->
                if (i == 1) Button("Clear", {}, Modifier.testTag("clear"), ButtonVariant.Ghost, ButtonSize.Sm) else BtText("row $i")
            }
        }
        list().requestFocus()
        press(Key.Tab)
        onNodeWithTag("clear").assertIsFocused()
        // The ring lies outside the button, which is as high as its row: 2 dp of ground, then 2 dp of signal.
        assertEquals(c.signal, pixel(30f, 56f + 3f))
        assertEquals(c.signalSoft, pixel(200f, 56f + 3f), "row 2 is selected")
    }

    // ---- Right to left ----------------------------------------------------------------------------------------

    @Test fun rightToLeft() = runComposeUiTest {
        val app = App(0)
        val asked = mutableListOf<Key>()
        setBtContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                ListView(
                    { 100 }, { it }, "Numbers", app.selected, app::select, Modifier.width(300.dp).height(280.dp).testTag("l"),
                    onRowKey = { _, e -> asked += e.key; e.key == Key.DirectionLeft }, rowPadding = PaddingValues(start = 20.dp),
                ) { i, _ -> BtText("row $i", Modifier.testTag("text$i")) }
            }
        }
        val list = list().fetchSemanticsNode().boundsInRoot
        val text = onNode(hasTestTag("text3"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals(list.right - 20f, text.right, "a row starts on the right")
        val at = Offset(4f, 8f)
        assertEquals(BtColorTokens.light.lineStrong, pixel(at.x, at.y), "the scrollbar is on the left")
        assertNotEquals(BtColorTokens.light.lineStrong, pixel(list.width - 4f, at.y))
        list().requestFocus()
        press(Key.DirectionDown, Key.DirectionLeft)
        assertEquals(1, app.selected)
        assertEquals(listOf(Key.DirectionDown, Key.DirectionLeft), asked, "the keys as they were pressed")
    }

    // ---- Rows that change before the list is composed again ---------------------------------------------------

    /** A list of [count] rows whose application takes rows out in the middle of what the list tells it. */
    private fun ComposeUiTest.shrinking(app: App, count: MutableIntState, onSelect: (Int, SelectionCause) -> Unit, onRowKey: ((Int) -> Boolean)? = null) = setBtContent {
        ListView(
            { count.intValue }, { it }, "Numbers", app.selected,
            { i, by -> app.select(i, by); onSelect(i, by) },
            Modifier.width(300.dp).height(280.dp).testTag("l"),
            onActivate = { app.log += "activate $it" },
            onRowKey = if (onRowKey == null) null else { i, _ -> onRowKey(i) },
            onRowContextMenu = { i, _ -> app.log += "menu $i" },
            state = app.state,
        ) { i, _ -> BtText("row $i") }
    }

    /**
     * Rows that change between a press and what follows it, before the list is composed again: driven by hand, since the
     * Compose test host composes in between.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun aPressOnARowThatHasGoneMeanwhileIsNotReported() {
        val app = App()
        val rows = mutableStateListOf<String>().apply { repeat(10) { add("n$it") } }
        val scene = ImageComposeScene(400, 400, Density(1f)) {
            BtSceneRoot(false) {
                ListView(
                    { rows.size }, { rows[it] }, "Names", app.selected, app::select, Modifier.width(300.dp).height(280.dp),
                    onRowContextMenu = { i, _ -> app.log += "menu $i" }, state = app.state,
                ) { i, _ -> BtText(rows[i]) }
            }
        }
        try {
            var now = 0L
            fun frames() = repeat(5) { now += 16_000_000; scene.render(now).close() }
            fun send(type: PointerEventType, button: PointerButton? = null) = scene.sendPointerEvent(
                type, Offset(40f, 8 * 28f + 10f), timeMillis = now / 1_000_000, button = button ?: PointerButton.Primary,
                buttons = PointerButtons(
                    isPrimaryPressed = type == PointerEventType.Press && button == PointerButton.Primary,
                    isSecondaryPressed = type == PointerEventType.Press && button == PointerButton.Secondary,
                ),
            )
            frames()
            send(PointerEventType.Move)
            send(PointerEventType.Press, PointerButton.Primary)
            send(PointerEventType.Release, PointerButton.Primary)
            assertEquals(listOf("select 8 Click"), app.told(), "with the rows as they were")
            app.selected = null
            frames()

            send(PointerEventType.Press, PointerButton.Primary)
            rows.removeRange(3, 10)
            send(PointerEventType.Release, PointerButton.Primary)
            assertEquals(emptyList(), app.told(), "row 8 of 3")
            repeat(7) { rows.add("m$it") }
            frames()

            rows.add(0, "new")
            send(PointerEventType.Press, PointerButton.Secondary)
            assertEquals(emptyList(), app.told(), "row 8 is now the one that was drawn above the one pressed")
        } finally {
            scene.close()
        }
    }

    @Test fun whatTheApplicationTakesOutAsARowIsSelectedIsNotAskedForAgain() = runComposeUiTest {
        val app = App(200)
        val count = mutableIntStateOf(100)
        shrinking(app, count, { _, _ -> count.intValue = 5 })
        list().requestFocus()
        press(MenuKey)
        assertEquals(listOf("select 99 ContextMenu"), app.told(), "no menu of a row that is not there any more")

        count.intValue = 10
        waitForIdle()
        row("row 8").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(listOf("select 8 ContextMenu"), app.told())
    }

    @Test fun whatTheApplicationTakesOutInOnRowKeyIsNotSelected() = runComposeUiTest {
        val app = App(9)
        val count = mutableIntStateOf(10)
        var left = 3
        shrinking(app, count, { _, _ -> }, onRowKey = { count.intValue = left; false })
        list().requestFocus()
        press(Key.Spacebar)
        assertEquals(listOf("select 2 Keyboard"), app.told())
        left = 0
        press(Key.PageDown)
        assertEquals(emptyList(), app.told())
    }
}
