package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/** DataTable's multi-selection (library extension). */
@OptIn(ExperimentalTestApi::class)
class DataTableMultiSelectTest {
    private class Item(val id: String, val name: String, val size: Int)

    // Displayed by name: alpha, bravo, charlie, delta, echo, foxtrot (ids a..f); by size descending: f, b, d, a, e, c.
    private val items = listOf(
        Item("d", "delta", 30), Item("a", "alpha", 20), Item("f", "foxtrot", 90),
        Item("c", "charlie", 5), Item("e", "echo", 10), Item("b", "bravo", 60),
    )
    private val columns = listOf(
        DataTableColumn<Item>("name", "Name", { it.name }, sortable = true),
        DataTableColumn("size", "Size", { it.size }, numeric = true, sortable = true),
    )

    private class Seen {
        var ids: Set<Any>? = null
        val leads = mutableListOf<Any>()
        val activated = mutableListOf<Any>()
        val menus = mutableListOf<Any>()
        var reports = 0
    }

    private fun ComposeUiTest.table(
        seen: Seen,
        controlled: Boolean = false,
        initial: Set<Any> = emptySet(),
        sort: DataTableSort = DataTableSort("name"),
        applyControlled: Boolean = true,
    ) = setBtContent {
        var ids by remember { mutableStateOf(initial) }
        var lead by remember { mutableStateOf<Any?>(null) }
        Box(Modifier.width(500.dp)) {
            DataTable(
                columns, items, { it.id }, Modifier.testTag("t"),
                selectedId = lead, onSelect = { lead = it; seen.leads += it },
                onActivate = { seen.activated += it },
                defaultSort = sort,
                onRowContextMenu = { id, _ -> seen.menus += id },
                selectionMode = DataTableSelectionMode.Multiple,
                selectedIds = if (controlled) ids else null,
                onSelectionChange = { seen.ids = it; seen.reports++; if (controlled && applyControlled) ids = it },
            )
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private fun ComposeUiTest.body() = onNode(isFocusable() and !isButton and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.row(name: String) = onNode(hasContentDescription("Name: $name,", substring = true) and hasAnyAncestor(hasTestTag("t")))

    /** The names of the selected rows, in displayed order. */
    private fun ComposeUiTest.selected(): List<String> =
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { it.config[SemanticsProperties.ContentDescription].first().substringAfter("Name: ").substringBefore(",") }

    private fun SemanticsNodeInteraction.keys(k0: Key, k1: Key? = null, k2: Key? = null, mods: List<Key> = emptyList()) = performKeyInput {
        val k = listOfNotNull(k0, k1, k2)
        fun go(i: Int) { if (i == mods.size) k.forEach { pressKey(it) } else withKeyDown(mods[i]) { go(i + 1) } }
        go(0)
    }

    private fun ComposeUiTest.clickWith(name: String, m0: Key? = null, m1: Key? = null) {
        val mods = listOfNotNull(m0, m1)
        mods.forEach { m -> body().performKeyInput { keyDown(m) } }
        row(name).performMouseInput { click() }
        mods.forEach { m -> body().performKeyInput { keyUp(m) } }
        waitForIdle()
    }

    @Test fun clickSelectsOneCtrlClickTogglesShiftClickSelectsARange() = runComposeUiTest {
        val seen = Seen()
        table(seen)
        row("bravo").performMouseInput { click() }
        waitForIdle()
        assertEquals(listOf("bravo"), selected())
        body().assertIsFocused()
        clickWith("delta", Key.CtrlLeft)
        assertEquals(listOf("bravo", "delta"), selected())
        clickWith("foxtrot", Key.ShiftLeft) // from the anchor, delta
        assertEquals(listOf("delta", "echo", "foxtrot"), selected())
        clickWith("alpha", Key.CtrlLeft, Key.ShiftLeft) // adds alpha..delta
        assertEquals(listOf("alpha", "bravo", "charlie", "delta", "echo", "foxtrot"), selected())
        clickWith("echo", Key.MetaLeft) // Cmd toggles as Ctrl does
        assertEquals(listOf("alpha", "bravo", "charlie", "delta", "foxtrot"), selected())
        clickWith("charlie")
        assertEquals(listOf("charlie"), selected())
        assertEquals(listOf<Any>("b", "d", "f", "a", "e", "c"), seen.leads, "onSelect reports the lead")
        assertEquals(setOf<Any>("c"), seen.ids)
    }

    @Test fun rangesFollowTheDisplayedOrder() = runComposeUiTest {
        val seen = Seen()
        table(seen, sort = DataTableSort("size", SortDirection.Desc)) // f, b, d, a, e, c
        row("bravo").performMouseInput { click() }
        waitForIdle()
        clickWith("echo", Key.ShiftLeft)
        assertEquals(listOf("bravo", "delta", "alpha", "echo"), selected())
        body().keys(Key.DirectionDown, mods = listOf(Key.ShiftLeft))
        assertEquals(listOf("bravo", "delta", "alpha", "echo", "charlie"), selected())
    }

    @Test fun arrowsSelectOneShiftExtendsCtrlMovesTheLeadOnly() = runComposeUiTest {
        val seen = Seen()
        table(seen)
        body().requestFocus()
        body().keys(Key.Spacebar); waitForIdle()
        assertEquals(listOf("alpha"), selected())
        body().keys(Key.DirectionDown); waitForIdle()
        assertEquals(listOf("bravo"), selected())
        body().keys(Key.DirectionDown, Key.DirectionDown, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(listOf("bravo", "charlie", "delta"), selected())
        body().keys(Key.DirectionUp, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(listOf("bravo", "charlie"), selected(), "the range shrinks back towards the anchor")
        body().keys(Key.MoveEnd, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(listOf("bravo", "charlie", "delta", "echo", "foxtrot"), selected())
        body().keys(Key.MoveHome, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(listOf("alpha", "bravo"), selected())
        // Ctrl+↓ moves the lead without selecting; Ctrl+Space toggles it.
        body().keys(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, mods = listOf(Key.CtrlLeft)); waitForIdle()
        assertEquals(listOf("alpha", "bravo"), selected())
        assertEquals("d", seen.leads.last())
        body().keys(Key.Spacebar, mods = listOf(Key.CtrlLeft)); waitForIdle()
        assertEquals(listOf("alpha", "bravo", "delta"), selected())
        body().keys(Key.Spacebar, mods = listOf(Key.MetaLeft)); waitForIdle()
        assertEquals(listOf("alpha", "bravo"), selected())
        // Shift+PageDown and Shift+PageUp extend (a table with no viewport pages by 10 rows).
        body().keys(Key.MoveHome); waitForIdle()
        body().keys(Key.PageDown, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(listOf("alpha", "bravo", "charlie", "delta", "echo", "foxtrot"), selected())
        body().keys(Key.PageUp, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(listOf("alpha"), selected())
        // Ctrl+A and Cmd+A select every row.
        body().keys(Key.A, mods = listOf(Key.CtrlLeft)); waitForIdle()
        assertEquals(6, selected().size)
        body().keys(Key.DirectionDown); waitForIdle()
        assertEquals(listOf("bravo"), selected())
        body().keys(Key.A, mods = listOf(Key.MetaLeft)); waitForIdle()
        assertEquals(6, selected().size)
        // With Alt neither does: AltGr+A on Windows is Ctrl+Alt+A.
        body().keys(Key.DirectionDown); waitForIdle()
        for (command in listOf(Key.CtrlLeft, Key.MetaLeft)) {
            body().keys(Key.A, mods = listOf(command, Key.AltLeft)); waitForIdle()
            assertEquals(1, selected().size)
        }
    }

    @Test fun escIsLeftToTheParentAndEnterActivatesTheLead() = runComposeUiTest {
        val seen = Seen()
        var esc = 0
        setBtContent {
            var ids by remember { mutableStateOf<Set<Any>>(emptySet()) }
            Box(Modifier.width(500.dp).onKeyEvent { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) esc++; false }) {
                DataTable(
                    columns, items, { it.id }, Modifier.testTag("t"), defaultSort = DataTableSort("name"),
                    onActivate = { seen.activated += it },
                    selectionMode = DataTableSelectionMode.Multiple, selectedIds = ids, onSelectionChange = { ids = it },
                )
            }
        }
        body().requestFocus()
        body().keys(Key.Spacebar, Key.DirectionDown); waitForIdle()
        body().keys(Key.DirectionDown, mods = listOf(Key.ShiftLeft)); waitForIdle()
        body().keys(Key.Escape); waitForIdle()
        assertEquals(1, esc)
        assertEquals(listOf("bravo", "charlie"), selected())
        body().keys(Key.Enter); waitForIdle()
        assertEquals(listOf<Any>("c"), seen.activated, "the lead (kept by the table: no onSelect)")
        row("echo").performMouseInput { doubleClick() }
        waitForIdle()
        assertEquals(listOf<Any>("c", "e"), seen.activated)
        assertEquals(listOf("echo"), selected())
    }

    @Test fun aSecondaryPressKeepsTheSelectionInsideItAndSelectsOneOutsideIt() = runComposeUiTest {
        val seen = Seen()
        table(seen, controlled = true, initial = setOf("b", "c", "d"))
        row("charlie").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(listOf("bravo", "charlie", "delta"), selected())
        assertEquals(listOf<Any>("c"), seen.menus)
        assertEquals("c", seen.leads.last(), "the pressed row becomes the lead")
        assertEquals(0, seen.reports)
        row("foxtrot").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(listOf("foxtrot"), selected())
        assertEquals(listOf<Any>("c", "f"), seen.menus)
        // The menu key: the lead's menu, inside the selection.
        body().keys(Key.DirectionUp, mods = listOf(Key.ShiftLeft)); waitForIdle()
        body().keys(MenuKey); waitForIdle()
        assertEquals(listOf("echo", "foxtrot"), selected())
        assertEquals(listOf<Any>("c", "f", "e"), seen.menus)
    }

    @Test fun controlledSelectionOnlyReportsUntilThePropChanges() = runComposeUiTest {
        val seen = Seen()
        table(seen, controlled = true, initial = setOf("a"), applyControlled = false)
        assertEquals(listOf("alpha"), selected())
        body().requestFocus()
        clickWith("bravo", Key.CtrlLeft)
        assertEquals(setOf<Any>("a", "b"), seen.ids)
        assertEquals(listOf("alpha"), selected(), "the app has not applied it")
    }

    @Test fun uncontrolledSelectionIsKeptByTheTable() = runComposeUiTest {
        val seen = Seen()
        table(seen)
        row("alpha").performMouseInput { click() }
        waitForIdle()
        clickWith("charlie", Key.ShiftLeft)
        assertEquals(listOf("alpha", "bravo", "charlie"), selected())
        assertEquals(setOf<Any>("a", "b", "c"), seen.ids)
    }

    @Test fun semanticsMarkEachSelectedRowAndTheTableSaysHowMany() = runComposeUiTest {
        val seen = Seen()
        table(seen, controlled = true, initial = setOf("a", "c", "e"))
        assertEquals(listOf("alpha", "charlie", "echo"), selected())
        row("bravo").assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
        onNode(hasStateDescription("Multiple selection, 3 selected") and hasAnyAncestor(hasTestTag("t"))).assertExists()
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion) and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(0)
        clickWith("bravo")
        onNode(hasStateDescription("Multiple selection, 1 selected") and hasAnyAncestor(hasTestTag("t"))).assertExists()
    }

    @Test fun aStaticMultiSelectionTableShowsItsSelectionAndIsNoTabStop() = runComposeUiTest {
        setBtContent {
            DataTable(columns, items, { it.id }, Modifier.width(500.dp).testTag("t"), selectionMode = DataTableSelectionMode.Multiple, selectedIds = setOf("a", "b"))
        }
        onAllNodes(isFocusable() and !isButton and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(0)
        row("alpha").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    /** The colour at [x] px from the table's left edge and [dy] px above the bottom of the row named [name]. */
    private fun ComposeUiTest.pixelAbove(name: String, x: Int, dy: Int = 1): Color {
        val px = onNodeWithTag("t").captureToImage().toPixelMap()
        val origin = onNodeWithTag("t").fetchSemanticsNode().boundsInRoot
        val r = row(name).fetchSemanticsNode().boundsInRoot
        return px[(r.left - origin.left).toInt() + x, (r.bottom - origin.top).toInt() - dy]
    }

    @Test fun adjacentSelectedRowsReadAsOneBlock() = runComposeUiTest {
        val l = BtColorTokens.light
        setBtContent {
            DataTable(
                columns, items, { it.id }, Modifier.width(500.dp).testTag("t"), defaultSort = DataTableSort("name"), zebra = true,
                selectionMode = DataTableSelectionMode.Multiple, selectedIds = setOf("a", "b", "d"), onSelectionChange = {},
            )
        }
        // alpha and bravo are one block: no rule between them, the signal edge runs through.
        assertEquals(l.signalSoft, pixelAbove("alpha", 300))
        assertEquals(l.signal, pixelAbove("alpha", 0))
        // bravo ends the block, delta stands alone: their rules are drawn.
        assertEquals(l.line, pixelAbove("bravo", 300))
        assertEquals(l.line, pixelAbove("delta", 300))
        assertEquals(l.signalSoft, pixelAbove("delta", 300, dy = 3))
    }

    @Test fun shiftRangesAcrossUnrenderedRowsOfAVirtualisedTable() = runComposeUiTest {
        class Sig(val i: Int)
        val sigs = List(10_000) { Sig(it) }
        val cols = listOf(DataTableColumn<Sig>("v", "Value", { it.i }, numeric = true, sortable = true))
        var ids: Set<Any> = emptySet()
        setBtContent {
            var sel by remember { mutableStateOf<Set<Any>>(emptySet()) }
            DataTable(
                cols, sigs, { it.i }, Modifier.testTag("t").height(400.dp), defaultSort = DataTableSort("v", SortDirection.Desc),
                selectionMode = DataTableSelectionMode.Multiple, selectedIds = sel, onSelectionChange = { sel = it; ids = it },
            )
        }
        body().requestFocus()
        body().keys(Key.Spacebar); waitForIdle()
        assertEquals(setOf<Any>(9_999), ids)
        body().keys(Key.PageDown, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals((9_991..9_999).toSet(), ids)
        body().keys(Key.MoveEnd, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(10_000, ids.size)
        onNode(hasContentDescription("Value: 0", substring = false) and isSelected()).assertIsDisplayed()
        body().keys(Key.MoveEnd); waitForIdle()
        body().keys(Key.PageUp, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals((0..8).toSet(), ids)
        body().keys(Key.MoveHome, mods = listOf(Key.ShiftLeft)); waitForIdle()
        assertEquals(10_000, ids.size)
        assertEquals(9_999, ids.first(), "in displayed order")
        body().keys(Key.A, mods = listOf(Key.CtrlLeft)); waitForIdle()
        assertEquals(10_000, ids.size)
    }

    @Test fun singleModeIsTheDefault() {
        for (dark in listOf(false, true)) {
            val plain = BtRenderer.render(500, dark, 1) { DataTable(columns, items, { it.id }, selectedId = "b", onSelect = {}, zebra = true) }
            val single = BtRenderer.render(500, dark, 1) {
                DataTable(
                    columns, items, { it.id }, selectedId = "b", onSelect = {}, zebra = true,
                    selectionMode = DataTableSelectionMode.Single, selectedIds = null, onSelectionChange = null,
                )
            }
            assertContentEquals(plain.png, single.png)
        }
    }

    @Test fun rowStyleAndZebraStillDrawWithASelection() = runComposeUiTest {
        val l = BtColorTokens.light
        setBtContent {
            DataTable(
                columns, items, { it.id }, Modifier.width(500.dp).testTag("t"), defaultSort = DataTableSort("name"), zebra = true,
                rowStyle = { if (it.id == "b") DataTableRowStyle(tone = DataTableRowTone.Fault) else null },
                selectionMode = DataTableSelectionMode.Multiple, selectedIds = setOf("a", "b"), onSelectionChange = {},
            )
        }
        assertEquals(l.fault, pixelAbove("bravo", 3, dy = 5), "the tone's marker beside the selection edge")
        assertEquals(l.signal, pixelAbove("bravo", 0, dy = 5))
        assertEquals(l.tableZebraB, pixelAbove("delta", 300, dy = 5), "zebra (b, 4th row) on an unselected row")
    }
}
