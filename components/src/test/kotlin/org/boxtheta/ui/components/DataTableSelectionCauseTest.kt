package org.boxtheta.ui.components

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.rightClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtPlatform
import kotlin.test.Test
import kotlin.test.assertEquals

/** What `DataTable(onSelectBy = …)` says a selection was made by (library extension). */
@OptIn(ExperimentalTestApi::class)
class DataTableSelectionCauseTest {
    private val items = List(5) { "abcde"[it].toString() }
    private val columns = listOf(DataTableColumn<String>("name", "Name", { it }), DataTableColumn("size", "Size", { 1 }, numeric = true))

    /** What the table called, in order: "select a", "Click a", "activate a", "menu a", "ids [a, b]". */
    private val log = mutableListOf<String>()
    private fun logged(): List<String> = log.toList().also { log.clear() }

    private fun ComposeUiTest.table(
        selected: Any? = null,
        withOnSelect: Boolean = false,
        multiple: Boolean = false,
        withIds: Boolean = multiple,
        apply: Boolean = true,
    ) = setBtContent {
        var lead by remember { mutableStateOf(selected) }
        DataTable(
            columns, items, { it }, Modifier.width(300.dp).testTag("t"),
            selectedId = lead,
            onSelect = if (withOnSelect) ({ log += "select $it" }) else null,
            onSelectBy = { id, by -> log += "$by $id"; if (apply) lead = id },
            onActivate = { log += "activate $it" },
            onRowContextMenu = { id, _ -> log += "menu $id" },
            selectionMode = if (multiple) DataTableSelectionMode.Multiple else DataTableSelectionMode.Single,
            onSelectionChange = if (withIds) ({ log += "ids $it" }) else null,
        )
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private fun ComposeUiTest.body() = onNode(isFocusable() and !isButton and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.row(name: String) = onNode(hasContentDescription("Name: $name,", substring = true))
    private fun ComposeUiTest.selected(): List<String> =
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes()
            .map { it.config[SemanticsProperties.ContentDescription].first().substringAfter("Name: ").substringBefore(",") }

    private fun ComposeUiTest.press(key: Key, modifier: Key? = null): List<String> {
        body().performKeyInput { if (modifier == null) pressKey(key) else withKeyDown(modifier) { pressKey(key) } }
        waitForIdle()
        return logged()
    }

    private fun ComposeUiTest.click(name: String, modifier: Key? = null): List<String> {
        if (modifier != null) body().performKeyInput { keyDown(modifier) }
        row(name).performMouseInput { click() }
        if (modifier != null) body().performKeyInput { keyUp(modifier) }
        waitForIdle()
        mainClock.advanceTimeBy(1000) // so that the next click is no second half of a double-click
        return logged()
    }

    private fun ComposeUiTest.rightClick(name: String): List<String> {
        row(name).performMouseInput { rightClick() }
        waitForIdle()
        return logged()
    }

    @Test fun itAloneMakesTheTableSelectable() = runComposeUiTest {
        table()
        assertEquals(listOf("Click c"), click("c"))
        assertEquals(listOf("c"), selected())
        body().assertIsFocused()
        assertEquals(listOf("Keyboard d"), press(Key.DirectionDown))
        assertEquals(listOf("d"), selected())
    }

    @Test fun everyClickIsToldAlsoOnTheSelectedRow() = runComposeUiTest {
        table(selected = "b")
        assertEquals(listOf("Click b"), click("b"))
        assertEquals(listOf("Click b"), click("b"))
        row("d").performMouseInput { doubleClick() }
        waitForIdle()
        assertEquals(listOf("Click d", "Click d", "activate d"), logged())
        row("a").performSemanticsAction(SemanticsActions.OnClick)
        waitForIdle()
        assertEquals(listOf("Click a"), logged(), "assistive technology's click")
    }

    @Test fun theKeysThatMoveAndSpaceAreTheKeyboards() = runComposeUiTest {
        table()
        body().requestFocus()
        assertEquals(listOf("Keyboard a"), press(Key.Spacebar))
        assertEquals(listOf("Keyboard b"), press(Key.DirectionDown))
        assertEquals(listOf("Keyboard a"), press(Key.DirectionUp))
        assertEquals(emptyList(), press(Key.DirectionUp), "above the first row there is none")
        assertEquals(listOf("Keyboard e"), press(Key.MoveEnd))
        assertEquals(listOf("Keyboard e"), press(Key.MoveEnd), "the selected row again")
        assertEquals(listOf("Keyboard a"), press(Key.MoveHome))
        assertEquals(listOf("Keyboard e"), press(Key.PageDown))
        assertEquals(listOf("Keyboard a"), press(Key.PageUp))
        assertEquals(listOf("activate a"), press(Key.Enter), "Enter selects nothing")
    }

    @Test fun aRowSelectedForItsMenuIsNeitherAClickNorAKey() = runComposeUiTest {
        table()
        assertEquals(listOf("ContextMenu c", "menu c"), rightClick("c"))
        assertEquals(listOf("menu c"), rightClick("c"), "it is selected already")
        assertEquals(listOf("menu c"), press(MenuKey))
        assertEquals(listOf("menu c"), press(Key.F10, Key.ShiftLeft))
    }

    @Test fun theMenuKeyWithNothingSelectedSelectsTheFocusedRowForItsMenu() = runComposeUiTest {
        table()
        body().requestFocus()
        assertEquals(listOf("ContextMenu a", "menu a"), press(MenuKey))
        assertEquals(listOf("a"), selected())
    }

    @Test fun withBothOnSelectIsCalledFirst() = runComposeUiTest {
        table(withOnSelect = true)
        assertEquals(listOf("select b", "Click b"), click("b"))
        assertEquals(listOf("select b", "Click b"), click("b"))
        assertEquals(listOf("select c", "Keyboard c"), press(Key.DirectionDown))
        assertEquals(listOf("select e", "ContextMenu e", "menu e"), rightClick("e"))
    }

    @Test fun theApplicationKeepsTheSelection() = runComposeUiTest {
        for (multiple in listOf(false, true)) {
            table(selected = "b", apply = false, multiple = multiple, withIds = false)
            assertEquals(listOf("Click d"), click("d"))
            // selectedId is still "b", so the keys go on from there.
            assertEquals(listOf("Keyboard c"), press(Key.DirectionDown), "multiple $multiple")
        }
    }

    @Test fun inAMultiSelectionItTellsTheLead() = runComposeUiTest {
        table(multiple = true, withOnSelect = true)
        assertEquals(listOf("ids [b]", "select b", "Click b"), click("b"))
        assertEquals(listOf("Click b"), click("b"), "the lead stays, which onSelect does not tell")
        assertEquals(listOf("ids [b, d]", "select d", "Click d"), click("d", Key.CtrlLeft))
        assertEquals(listOf("ids [b]", "Click d"), click("d", Key.CtrlLeft), "taken out of the set, it is still the lead")
        assertEquals(listOf("ids [d, e]", "select e", "Click e"), click("e", Key.ShiftLeft))
        assertEquals(listOf("ids [d]", "select d", "Keyboard d"), press(Key.DirectionUp))
        assertEquals(listOf("select c", "Keyboard c"), press(Key.DirectionUp, Key.CtrlLeft), "moves the lead only")
        assertEquals(listOf("ids [d, c]", "Keyboard c"), press(Key.Spacebar, Key.CtrlLeft))
        assertEquals(listOf("ids [b, c]", "select b", "Keyboard b"), press(Key.DirectionUp, Key.ShiftLeft))
        assertEquals(listOf("ids [a, b, c, d, e]"), press(Key.A, Key.CtrlLeft), "every row, and the lead stays")
    }

    @Test fun inAMultiSelectionARowMadeTheLeadForItsMenuIsToldAsThat() = runComposeUiTest {
        var ids by mutableStateOf<Set<Any>>(setOf("a", "b"))
        setBtContent {
            var lead by remember { mutableStateOf<Any?>("a") }
            DataTable(
                columns, items, { it }, Modifier.width(300.dp).testTag("t"),
                selectedId = lead, onSelectBy = { id, by -> log += "$by $id"; lead = id },
                selectionMode = DataTableSelectionMode.Multiple, selectedIds = ids, onSelectionChange = { ids = it },
                onRowContextMenu = { id, _ -> log += "menu $id" },
            )
        }
        assertEquals(listOf("ContextMenu b", "menu b"), rightClick("b"))
        assertEquals(setOf<Any>("a", "b"), ids, "the selection stays")
        assertEquals(listOf("menu b"), rightClick("b"), "it is the lead already")
        assertEquals(listOf("ContextMenu d", "menu d"), rightClick("d"))
        assertEquals(setOf<Any>("d"), ids)
    }

    /** The lead can be out of the selection (a Ctrl+click took it out); its menu then selects it, which is told. */
    @Test fun theMenuOfALeadThatIsNotSelectedSelectsIt() = runComposeUiTest {
        table(multiple = true)
        val primary = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft
        click("b")
        click("b", primary)
        assertEquals(emptyList(), selected())
        assertEquals(listOf("ids [b]", "ContextMenu b", "menu b"), rightClick("b"))
        assertEquals(listOf("menu b"), rightClick("b"))
    }
}
