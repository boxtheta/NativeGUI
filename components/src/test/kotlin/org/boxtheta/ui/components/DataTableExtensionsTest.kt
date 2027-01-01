package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.MenuKey
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtContentColor
import org.boxtheta.ui.theme.LocalBtTextStyle
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** DataTable's library extensions for application lists: row and empty-area context menus, fillHeight, rowStyle. */
@OptIn(ExperimentalTestApi::class)
class DataTableExtensionsTest {
    private class Value(val id: String, val name: String, val type: String, val data: String)

    private val values = listOf(
        Value("a", "(Default)", "REG_SZ", "(value not set)"),
        Value("b", "Path", "REG_EXPAND_SZ", "%SystemRoot%"),
        Value("c", "Timeout", "REG_DWORD", "0x0000001e"),
    )
    private val columns = listOf(
        DataTableColumn<Value>("name", "Name", { it.name }),
        DataTableColumn("type", "Type", { it.type }, mono = true),
        DataTableColumn("data", "Data", { it.data }, mono = true),
    )

    private class Events {
        val log = mutableListOf<String>()
        val positions = mutableListOf<Offset>()
    }

    private fun ComposeUiTest.table(
        ev: Events,
        rows: List<Value> = values,
        initial: String? = null,
        selectable: Boolean = true,
        fill: Boolean = false,
        virtualize: Boolean = false,
        caption: String? = null,
    ) = setBtContent {
        var selected by remember { mutableStateOf<Any?>(initial) }
        Box(Modifier.width(600.dp).height(400.dp)) {
            DataTable(
                columns, rows, { it.id }, Modifier.testTag("t"),
                selectedId = selected,
                caption = caption,
                onSelect = if (selectable) ({ ev.log += "select $it"; selected = it }) else null,
                onRowContextMenu = { id, p -> ev.log += "menu $id"; ev.positions += p },
                onEmptyContextMenu = { p -> ev.log += "empty"; ev.positions += p },
                fillHeight = fill,
                virtualize = virtualize,
            )
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private fun ComposeUiTest.body() = onNode(isFocusable() and !isButton and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.row(text: String) = onNode(hasContentDescription(text, substring = true) and hasAnyAncestor(hasTestTag("t")))

    @Test fun theDefaultsAreUnchanged() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val plain = BtRenderer.render(600, dark, scale) { DataTable(columns, values, { it.id }, selectedId = "b", caption = "Values", zebra = true) }
            val off = BtRenderer.render(600, dark, scale) {
                DataTable(
                    columns, values, { it.id }, selectedId = "b", caption = "Values", zebra = true,
                    onRowContextMenu = null, onEmptyContextMenu = null, fillHeight = false, rowStyle = null,
                )
            }
            assertContentEquals(plain.png, off.png)
            // A rowStyle that styles nothing draws the same table.
            val none = BtRenderer.render(600, dark, scale) {
                DataTable(columns, values, { it.id }, selectedId = "b", caption = "Values", zebra = true, rowStyle = { null })
            }
            assertContentEquals(plain.png, none.png)
        }
    }

    @Test fun rightClickSelectsTheRowThenReportsItInWindowCoordinates() = runComposeUiTest {
        val ev = Events()
        table(ev, initial = "a")
        val bounds = row("Name: Path").fetchSemanticsNode().boundsInWindow
        row("Name: Path").performMouseInput { rightClick(Offset(40f, 10f)) }
        waitForIdle()
        assertEquals(listOf("select b", "menu b"), ev.log)
        assertEquals(bounds.left + 40f, ev.positions[0].x, 0.5f)
        assertEquals(bounds.top + 10f, ev.positions[0].y, 0.5f)
        onNode(isSelected() and hasContentDescription("Name: Path", substring = true)).assertExists()
        body().assertIsFocused()
        // On the row that is already selected: no second select.
        row("Name: Path").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(listOf("select b", "menu b", "menu b"), ev.log)
    }

    @Test fun rightClickOnARowOfAStaticTableStillReports() = runComposeUiTest {
        val ev = Events()
        table(ev, selectable = false)
        row("Name: Timeout").performMouseInput { rightClick() }
        waitForIdle()
        assertEquals(listOf("menu c"), ev.log)
    }

    @Test fun theMenuKeyAndShiftF10OpenTheFocusedRowsMenuBelowIt() = runComposeUiTest {
        val ev = Events()
        table(ev)
        body().requestFocus()
        // Nothing selected: the focused row is the first, which is selected before the menu.
        body().performKeyInput { pressKey(MenuKey) }
        waitForIdle()
        assertEquals(listOf("select a", "menu a"), ev.log)
        val a = row("Name: (Default)").fetchSemanticsNode().boundsInWindow
        assertEquals(a.left, ev.positions[0].x, 0.5f)
        assertEquals(a.bottom, ev.positions[0].y, 0.5f)
        body().performKeyInput { pressKey(Key.DirectionDown) }
        body().performKeyInput { withKeyDown(Key.ShiftLeft) { pressKey(Key.F10) } }
        waitForIdle()
        assertEquals(listOf("select a", "menu a", "select b", "menu b"), ev.log)
        val b = row("Name: Path").fetchSemanticsNode().boundsInWindow
        assertEquals(b.bottom, ev.positions[1].y, 0.5f)
    }

    @Test fun withoutHooksTheMenuKeysAreLeftToTheParent() = runComposeUiTest {
        var seen = 0
        setBtContent {
            Box(Modifier.width(600.dp).onKeyEventCounter { seen++ }) {
                DataTable(columns, values, { it.id }, Modifier.testTag("t"), onSelect = {})
            }
        }
        body().requestFocus()
        body().performKeyInput { pressKey(MenuKey) }
        waitForIdle()
        assertEquals(1, seen)
    }

    @Test fun fillHeightTakesTheGivenHeightWithTheCaptionRightUnderTheRows() = runComposeUiTest {
        val ev = Events()
        table(ev, fill = true, caption = "3 values")
        onNodeWithTag("t").assertHeightIsEqualTo(400.dp)
        val table = onNodeWithTag("t").fetchSemanticsNode().boundsInRoot
        val first = row("Name: (Default)").fetchSemanticsNode().boundsInRoot
        assertEquals(table.top + 37f, first.top, 0.5f) // right under the 37 px header
        val last = row("Name: Timeout").fetchSemanticsNode().boundsInRoot
        val caption = onNode(hasText("3 values")).fetchSemanticsNode().boundsInRoot
        assertEquals(last.bottom + 8f, caption.top, 1f) // `space-2` above the caption line, as without fillHeight
        assertEquals(table.left, caption.left, 0.5f)
        assertTrue(caption.bottom < table.bottom - 100f, "the empty area is below the caption")
    }

    /**
     * With fillHeight the table draws what a table of its rows draws without it (not virtualised), the rest of the
     * height empty: the caption right under the rows (the reported case: an empty table, caption under the header).
     */
    @Test fun fillHeightDrawsTheCaptionWhereTheTableWithoutItDoes() {
        for (rows in listOf(emptyList(), values)) for (scale in listOf(1, 2)) {
            fun render(fill: Boolean, virtualize: Boolean) = renderAtDensities(600 * scale, 300 * scale, listOf(scale.toFloat())) {
                Box(Modifier.width(600.dp).height(300.dp)) {
                    DataTable(columns, rows, { it.id }, caption = "No values in hw", fillHeight = fill, virtualize = virtualize, onSelect = {})
                }
            }
            val reference = render(fill = false, virtualize = false)
            for (virtualize in listOf(false, true)) {
                assertEquals(0, render(fill = true, virtualize).diff(reference), "${rows.size} rows, virtualize $virtualize, ${scale}x")
            }
        }
    }

    @Test fun fillHeightHasNoEffectInAnUnboundedHeight() {
        val fill = BtRenderer.render(600, false, 1) {
            Column(Modifier.verticalScroll(rememberScrollState())) { DataTable(columns, values, { it.id }, fillHeight = true, caption = "c") }
        }
        val plain = BtRenderer.render(600, false, 1) {
            Column(Modifier.verticalScroll(rememberScrollState())) { DataTable(columns, values, { it.id }, caption = "c") }
        }
        assertContentEquals(plain.png, fill.png)
    }

    @Test fun rightClickBelowTheLastRowIsTheEmptyAreasMenu() = runComposeUiTest {
        for (virtualize in listOf(false, true)) {
            val ev = Events()
            table(ev, initial = "a", fill = true, virtualize = virtualize)
            val table = onNodeWithTag("t").fetchSemanticsNode().boundsInWindow
            onNodeWithTag("t").performMouseInput { rightClick(Offset(100f, 300f)) }
            waitForIdle()
            assertEquals(listOf("empty"), ev.log, "virtualize = $virtualize")
            assertEquals(table.left + 100f, ev.positions[0].x, 0.5f)
            assertEquals(table.top + 300f, ev.positions[0].y, 0.5f)
            // The header is not the empty area; a row is the row's menu.
            onNodeWithTag("t").performMouseInput { rightClick(Offset(100f, 10f)) }
            row("Name: Timeout").performMouseInput { rightClick() }
            waitForIdle()
            assertEquals(listOf("empty", "select c", "menu c"), ev.log, "virtualize = $virtualize")
        }
    }

    @Test fun anEmptyTableReportsTheEmptyAreaByPointerAndByKey() = runComposeUiTest {
        val ev = Events()
        table(ev, rows = emptyList(), fill = true)
        onNodeWithTag("t").performMouseInput { rightClick(Offset(100f, 100f)) }
        waitForIdle()
        assertEquals(listOf("empty"), ev.log)
        body().requestFocus()
        body().performKeyInput { pressKey(MenuKey) }
        waitForIdle()
        assertEquals(listOf("empty", "empty"), ev.log)
        val table = onNodeWithTag("t").fetchSemanticsNode().boundsInWindow
        assertEquals(table.top + 37f, ev.positions[1].y, 0.5f) // the body's top-left, under the header
    }

    private val styled = { v: Value ->
        when (v.id) {
            "a" -> DataTableRowStyle(ink = DataTableRowInk.Faint)
            "b" -> DataTableRowStyle(tone = DataTableRowTone.Fault, ink = DataTableRowInk.Muted, strikethrough = true)
            else -> null
        }
    }

    @Test fun rowStyleIsTheRowsStateDescription() = runComposeUiTest {
        setBtContent {
            DataTable(columns, values, { it.id }, Modifier.width(600.dp).testTag("t"), rowStyle = { v ->
                if (v.id == "c") DataTableRowStyle(tone = DataTableRowTone.Warn, stateDescription = "Changed") else styled(v)
            })
        }
        row("Name: (Default)").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Faint"))
        row("Name: Path").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Fault, Muted, Struck through"))
        row("Name: Timeout").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Changed"))
    }

    @Test fun anUnstyledRowHasNoStateDescription() = runComposeUiTest {
        setBtContent { DataTable(columns, values, { it.id }, Modifier.width(600.dp).testTag("t"), rowStyle = styled) }
        row("Name: Timeout").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test fun cellsFollowTheRowsInkAndStrikethroughAndRenderedCellsSeeTheStyle() = runComposeUiTest {
        val seen = mutableMapOf<String, Triple<Color, TextDecoration?, DataTableRowStyle?>>()
        val cols = columns + DataTableColumn("x", "X", { it.id }, render = { v, _ ->
            seen[v as String] = Triple(LocalBtContentColor.current, LocalBtTextStyle.current?.textDecoration, LocalDataTableRowStyle.current)
            BtText("·")
        })
        setBtContent { DataTable(cols, values, { it.id }, Modifier.width(700.dp), rowStyle = styled) }
        waitForIdle()
        val l = BtColorTokens.light
        assertEquals(Triple(l.inkFaint, null, styled(values[0])), seen["a"])
        assertEquals(Triple(l.inkMuted, TextDecoration.LineThrough, styled(values[1])), seen["b"])
        assertEquals(Triple(l.ink, null, null), seen["c"])
    }

    /** The colours at [x] px from the row's left edge, [y] px below its top, per displayed row. */
    private fun ComposeUiTest.ground(x: Int, y: Int = 3): List<Color> {
        val px = onNodeWithTag("t").captureToImage().toPixelMap()
        val origin = onNodeWithTag("t").fetchSemanticsNode().boundsInRoot
        return onAllNodes(hasContentDescription("Name: ", substring = true) and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { n -> px[(n.boundsInRoot.left - origin.left).toInt() + x, (n.boundsInRoot.top - origin.top).toInt() + y] }
    }

    @Test fun aToneTintsTheGroundAndMarksTheRowInsideTheSelectionEdge() = runComposeUiTest {
        val l = BtColorTokens.light
        var selected by mutableStateOf<Any?>(null)
        val tones = mapOf("a" to DataTableRowTone.Signal, "b" to DataTableRowTone.Fault, "c" to DataTableRowTone.Ok)
        setBtContent {
            DataTable(columns, values, { it.id }, Modifier.width(600.dp).testTag("t"), selectedId = selected, onSelect = { selected = it }, zebra = true,
                rowStyle = { DataTableRowStyle(tone = tones.getValue(it.id)) })
        }
        // Ground (far right): Signal has none (its soft colour is the selection's), Fault and Ok their soft tint,
        // also over the zebra stripe of the second row (the first row is on table-zebra-a).
        assertEquals(listOf(l.tableZebraA, l.faultSoft, l.nominalSoft), ground(500))
        // Marker: 2 px from 2 px in; the first 2 px are the selection edge's.
        assertEquals(listOf(l.signal, l.fault, l.nominal), ground(2))
        assertEquals(listOf(l.tableZebraA, l.faultSoft, l.nominalSoft), ground(0))
        // Selected: the selection ground and edge, the tone's marker still beside the edge.
        selected = "b"
        waitForIdle()
        assertEquals(l.signalSoft, ground(500)[1])
        assertEquals(l.signal, ground(0)[1])
        assertEquals(l.fault, ground(3)[1])
        // Hovered: the hover ground covers the tint, the marker stays.
        val c = row("Name: Timeout").fetchSemanticsNode().boundsInRoot
        onNodeWithTag("t").performMouseInput { moveTo(Offset(300f, c.center.y - onNodeWithTag("t").fetchSemanticsNode().boundsInRoot.top)) }
        waitForIdle()
        assertEquals(l.surfaceRaised, ground(500)[2])
        assertEquals(l.nominal, ground(2)[2])
    }

    @Test fun theFocusRingStillShowsOnAStyledRow() = runComposeUiTest {
        val l = BtColorTokens.light
        setBtContent {
            DataTable(columns, values, { it.id }, Modifier.width(600.dp).testTag("t"), selectedId = "c", onSelect = {},
                rowStyle = { DataTableRowStyle(tone = DataTableRowTone.Warn, ink = DataTableRowInk.Muted) })
        }
        body().requestFocus()
        body().performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        // The 2 px inset focus ring on the row's top edge, over the selection ground; the marker still beside it.
        assertEquals(l.focus, ground(300, y = 0)[2])
        assertEquals(l.signalSoft, ground(300, y = 5)[2])
        assertEquals(l.caution, ground(3, y = 5)[2])
    }
}

private fun Modifier.onKeyEventCounter(onKey: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && e.key == MenuKey) onKey()
    false
}
