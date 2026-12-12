package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalTestApi::class)
class DataTableTest {
    private class Param(val id: String, val name: String, val type: String, val bytes: Int)

    private val params = listOf(
        Param("mtu", "mtu", "u32", 4),
        Param("dhcp", "dhcp", "bool", 1),
        Param("mac", "mac", "bytes", 6),
        Param("label", "label", "string", 6),
    )
    private val paramColumns = listOf(
        DataTableColumn<Param>("name", "Name", { it.name }, mono = true, sortable = true),
        DataTableColumn("type", "Type", { it.type }, mono = true, sortable = true),
        DataTableColumn("size", "Size", { it.bytes }, numeric = true, sortable = true, text = { "${it.bytes} B" }),
    )

    private class Sig(val i: Int)

    private val signals = List(10_000) { Sig(it) }
    private val signalColumns = listOf(
        DataTableColumn<Sig>("name", "Signal", { "s${it.i}" }, mono = true),
        DataTableColumn("v", "Value", { it.i * 3 }, numeric = true),
    )

    /** The preview's Picker: selectable, sortable by name (dhcp, label, mac, mtu), mtu selected. */
    private fun ComposeUiTest.picker(onActivate: (Any) -> Unit = {}, onSort: (DataTableSort) -> Unit = {}) {
        setBtContent {
            var selected by remember { mutableStateOf<Any>("mtu") }
            DataTable(
                paramColumns, params, { it.id }, Modifier.testTag("t"),
                selectedId = selected, onSelect = { selected = it }, onActivate = onActivate,
                defaultSort = DataTableSort("name"), onSortChange = onSort, caption = "Parameters",
            )
        }
    }

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private fun ComposeUiTest.body(tag: String = "t") = onNode(isFocusable() and !isButton and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.row(text: String) = onNode(hasContentDescription(text, substring = true))
    private fun ComposeUiTest.selectedRow(text: String) = onNode(isSelected() and hasContentDescription(text, substring = true)).assertExists()
    private fun ComposeUiTest.selectedDescription(tag: String = "t"): String? =
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes()
            .firstOrNull()?.config?.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.firstOrNull()
    private fun SemanticsNodeInteraction.keys(k0: Key, k1: Key? = null, k2: Key? = null) = performKeyInput { listOfNotNull(k0, k1, k2).forEach { pressKey(it) } }
    private fun ComposeUiTest.header(label: String) = onNode(isButton and hasText(label.uppercase()) and hasAnyAncestor(hasTestTag("t")))

    @Test fun bodyIsOneTabStopAndSortHeadersAreButtons() = runComposeUiTest {
        picker()
        // Three sortable headers (bundle.js renders them as <button>s, so each is a Tab stop) and the body.
        onAllNodes(isFocusable() and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(4)
        onAllNodes(isFocusable() and isButton and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(3)
        header("Name").requestFocus()
        header("Name").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        header("Type").assertIsFocused()
        header("Type").performKeyInput { pressKey(Key.Tab); pressKey(Key.Tab) }
        waitForIdle()
        body().assertIsFocused()
    }

    @Test fun staticTableHasNoTabStopAndNoSelectionSemantics() = runComposeUiTest {
        setBtContent { DataTable(signalColumns, signals.take(3), { it.i }, Modifier.testTag("t"), selectedId = 1) }
        onAllNodes(isFocusable() and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(0)
        onAllNodes(isSelected() and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(0)
        row("Signal: s1, Value: 3").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
    }

    @Test fun rowsAnnounceColumnAndValue() = runComposeUiTest {
        picker()
        row("Name: mac, Type: bytes, Size: 6 B").assertExists()
    }

    @Test fun upDownHomeEndMoveTheSelection() = runComposeUiTest {
        picker()
        body().requestFocus()
        selectedRow("Name: mtu")
        body().keys(Key.DirectionUp); selectedRow("Name: mac")
        body().keys(Key.MoveHome); selectedRow("Name: dhcp")
        body().keys(Key.DirectionUp); selectedRow("Name: dhcp") // stays at the top
        body().keys(Key.DirectionDown); selectedRow("Name: label")
        body().keys(Key.MoveEnd); selectedRow("Name: mtu")
        body().keys(Key.DirectionDown); selectedRow("Name: mtu") // stays at the bottom
    }

    @Test fun withNothingSelectedSpaceSelectsTheFirstRowAndDownTheSecond() = runComposeUiTest {
        setBtContent {
            var selected by remember { mutableStateOf<Any?>(null) }
            DataTable(paramColumns, params, { it.id }, Modifier.testTag("t"), selectedId = selected, onSelect = { selected = it })
        }
        body().requestFocus()
        body().keys(Key.DirectionDown) // bundle.js: the first row holds the Tab stop, ↓ goes to the next one
        selectedRow("Name: dhcp")
        body().keys(Key.MoveHome, Key.Spacebar)
        selectedRow("Name: mtu")
    }

    @Test fun enterActivatesTheSelectedRow() = runComposeUiTest {
        val opened = mutableListOf<Any>()
        picker(onActivate = { opened += it })
        body().requestFocus()
        body().keys(Key.MoveHome, Key.Enter)
        assertEquals(listOf<Any>("dhcp"), opened)
        body().keys(Key.DirectionDown, Key.NumPadEnter)
        assertEquals(listOf<Any>("dhcp", "label"), opened)
    }

    @Test fun clickSelectsAndFocusesDoubleClickActivates() = runComposeUiTest {
        val opened = mutableListOf<Any>()
        picker(onActivate = { opened += it })
        row("Name: label").performMouseInput { click() }
        waitForIdle()
        selectedRow("Name: label")
        body().assertIsFocused()
        assertEquals(emptyList(), opened)
        row("Name: mac").performMouseInput { doubleClick() }
        waitForIdle()
        selectedRow("Name: mac")
        assertEquals(listOf<Any>("mac"), opened)
    }

    @Test fun clickOnASortableHeaderCyclesAscendingAndDescending() = runComposeUiTest {
        val reported = mutableListOf<DataTableSort>()
        picker(onSort = { reported += it })
        header("Name").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, DataTableSpec.SORTED_ASC))
        header("Size").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, DataTableSpec.NOT_SORTED))
        header("Name").performClick()
        waitForIdle()
        header("Name").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, DataTableSpec.SORTED_DESC))
        assertEquals(listOf("mtu", "mac", "label", "dhcp"), rowOrder())
        header("Size").performClick() // another column: ascending, ties (mac, label at 6 B) in their given order
        waitForIdle()
        assertEquals(listOf("dhcp", "mtu", "mac", "label"), rowOrder())
        header("Name").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, DataTableSpec.NOT_SORTED))
        header("Size").performClick()
        waitForIdle()
        assertEquals(listOf("mac", "label", "mtu", "dhcp"), rowOrder())
        assertEquals(
            listOf(DataTableSort("name", SortDirection.Desc), DataTableSort("size"), DataTableSort("size", SortDirection.Desc)),
            reported,
        )
    }

    @Test fun enterAndSpaceOnASortHeaderSort() = runComposeUiTest {
        picker()
        header("Type").requestFocus()
        header("Type").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("dhcp", "mac", "label", "mtu"), rowOrder()) // bool, bytes, string, u32
        header("Type").performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        assertEquals(listOf("mtu", "label", "mac", "dhcp"), rowOrder())
    }

    @Test fun controlledSortOnlyReportsUntilThePropChanges() = runComposeUiTest {
        var sort by mutableStateOf(DataTableSort("name"))
        val reported = mutableListOf<DataTableSort>()
        setBtContent {
            DataTable(paramColumns, params, { it.id }, Modifier.testTag("t"), sort = sort, onSortChange = { reported += it })
        }
        header("Name").performClick()
        waitForIdle()
        assertEquals(listOf(DataTableSort("name", SortDirection.Desc)), reported)
        assertEquals(listOf("dhcp", "label", "mac", "mtu"), rowOrder(), "the app has not applied it yet")
        sort = reported.last()
        waitForIdle()
        assertEquals(listOf("mtu", "mac", "label", "dhcp"), rowOrder())
    }

    @Test fun sortComparesNumbersAsNumbersTextAsTextAndKeepsTies() {
        class R(val id: Int, val v: Any?)
        val cols = listOf(DataTableColumn<R>("v", "V", { it.v }, sortable = true), DataTableColumn("w", "W", { it.v }, sortable = true, sortValue = { -it.id }))
        val rows = listOf(R(1, 10), R(2, 9), R(3, 10), R(4, 100))
        assertEquals(listOf(2, 1, 3, 4), sortDataTableRows(rows, cols, DataTableSort("v")).map { it.id })
        assertEquals(listOf(4, 1, 3, 2), sortDataTableRows(rows, cols, DataTableSort("v", SortDirection.Desc)).map { it.id })
        val text = listOf(R(1, "10"), R(2, "9"), R(3, null), R(4, 100))
        assertEquals(listOf(3, 1, 4, 2), sortDataTableRows(text, cols, DataTableSort("v")).map { it.id }, "mixed: compared as text, null as \"\"")
        assertEquals(listOf(4, 3, 2, 1), sortDataTableRows(rows, cols, DataTableSort("w")).map { it.id }, "sortValue wins")
        assertEquals(rows, sortDataTableRows(rows, cols, DataTableSort("nope")))
        assertEquals(DataTableSort("v", SortDirection.Desc), nextDataTableSort("v", DataTableSort("v")))
        assertEquals(DataTableSort("v"), nextDataTableSort("v", DataTableSort("v", SortDirection.Desc)))
        assertEquals(DataTableSort("w"), nextDataTableSort("w", DataTableSort("v")))
    }

    @Test fun columnWidthsFollowCssAutomaticLayout() {
        // Reference second table: max-content widths (padding included) 64.52, 70.8, 156.6, 64.52 in 968 px.
        val max = floatArrayOf(64.52f, 70.8f, 156.6f, 64.52f)
        val w = dataTableColumnWidths(max, max, 968f)
        listOf(175.19f, 192.3f, 425.28f, 175.23f).forEachIndexed { i, ref -> assertEquals(ref, w[i], 0.05f) }
        // Too narrow for the max widths: grow each column from its minimum in proportion to (max - min).
        val n = dataTableColumnWidths(floatArrayOf(50f, 50f), floatArrayOf(150f, 50f), 150f)
        assertEquals(listOf(100f, 50f), n.toList())
        // Too narrow even for the minimums: every column at its minimum (the wrapper scrolls).
        assertEquals(listOf(50f, 50f), dataTableColumnWidths(floatArrayOf(50f, 50f), floatArrayOf(150f, 50f), 80f).toList())
    }

    @Test fun headerAndRowsAre37WithTheirRules() = runComposeUiTest {
        setBtContent {
            Column(Modifier.width(600.dp)) {
                DataTable(paramColumns, params, { it.id }, Modifier.testTag("t"))
            }
        }
        // Header: 8 + 20 (th inherits the table's 20 px line) + 8 + 1 px ink rule; rows the same with a line rule.
        onNodeWithTag("t").assertHeightIsEqualTo(37.dp * 5)
        row("Name: mtu").assertHeightIsEqualTo(37.dp)
    }

    private class Run(val id: String, val t: String, val state: Status)

    /** The preview's first table, Test and State columns: a StatusPill in every row. */
    private val runs = listOf(Run("t1", "dma_basic", Status.Nominal), Run("t2", "dma_backpressure", Status.Caution), Run("t3", "dma_err_inject", Status.Fault))
    private val runColumns = listOf(
        DataTableColumn<Run>("t", "Test", { it.t }, mono = true),
        DataTableColumn("state", "State", { it.state }, text = { it.state.word }, render = { v, _ -> StatusPill(v as Status) }),
    )

    @Test fun statusPillRowsAreFortyOneAndAHalfWithThePillOnTheBaseline() = runComposeUiTest {
        val recorders = List(2) { ProbeRecorder() }
        setBtContent {
            Column(Modifier.width(600.dp)) {
                listOf(1f, 2f).forEachIndexed { i, d ->
                    CompositionLocalProvider(LocalDensity provides Density(d), LocalProbeRecorder provides recorders[i]) {
                        DataTable(runColumns, runs, { it.id })
                    }
                }
            }
        }
        waitForIdle()
        // Line box max(15, 14.5) + max(5, 9.5) = 24.5 (CssText.kt), so a row is 8 + 24.5 + 8 + 1 = 41.5 and the
        // pill's top is 8 + 0.5 below the row's. At 2x that is exact; at 1x the row edges are the rounded
        // cumulative edges (37 + 41.5 n: 78.5 → 79, 120, 161.5 → 162), and the pills land where Chrome paints them.
        val expected = mapOf(
            1 to Triple(listOf(42f, 41f, 42f), listOf(9f, 8f, 9f), 162f),
            2 to Triple(listOf(41.5f, 41.5f, 41.5f), listOf(8.5f, 8.5f, 8.5f), 161.5f),
        )
        recorders.forEachIndexed { i, rec ->
            val (rowH, pillDy, tableH) = expected.getValue(i + 1)
            val boxes = rec.boxes()
            val rows = boxes.filter { it.cls == "bt-mono" }
            val pills = boxes.filter { it.cls == "bt-pill" }
            val table = boxes.single { it.cls == "bt-table" }
            assertEquals(rowH, rows.map { it.h }, "row heights @${i + 1}x")
            assertEquals(pillDy, pills.indices.map { pills[it].y - rows[it].y }, "pill offsets @${i + 1}x")
            assertEquals(tableH, table.h, "table height @${i + 1}x")
            assertEquals(37f, rows[0].y - table.y)
            assertEquals(List(3) { 24f }, pills.map { it.h })
        }
    }

    private class Setting(val id: String, val name: String, val type: String, val value: String, val bytes: Int)

    @Test fun textColumnsAreSizedFromUnroundedAdvances() = runComposeUiTest {
        // The preview's Picker in a 968 px wrap at 1x. Reference widths 175.19, 192.3, 425.28, 175.23: from the
        // max-content widths 64.52, 70.8, 156.6, 64.52. Rounding each text width up first (65, 71, 157, 65)
        // gave 176, 192, 424, 176.
        val rec = ProbeRecorder()
        val settings = listOf(
            Setting("mtu", "mtu", "u32", "1500", 4), Setting("dhcp", "dhcp", "bool", "true", 1),
            Setting("mac", "mac", "bytes", "02 00 5e 10 a4 01", 6), Setting("label", "label", "string", "uplink", 6),
        )
        val columns = listOf(
            DataTableColumn<Setting>("name", "Name", { it.name }, mono = true, sortable = true),
            DataTableColumn("type", "Type", { it.type }, mono = true, sortable = true),
            DataTableColumn("value", "Value", { it.value }, mono = true),
            DataTableColumn("size", "Size", { it.bytes }, numeric = true, sortable = true, render = { _, r -> BtText("${r.bytes} B") }),
        )
        setBtContent {
            CompositionLocalProvider(LocalDensity provides Density(1f), LocalProbeRecorder provides rec) {
                DataTable(columns, settings, { it.id }, Modifier.width(968.dp), defaultSort = DataTableSort("name"))
            }
        }
        waitForIdle()
        val first = rec.boxes().filter { it.cls == "bt-mono" }.take(3).map { it.w }
        val size = rec.boxes().first { it.cls == "bt-num" }.w
        assertEquals(listOf(175f, 192f, 426f), first)
        assertEquals(175f, size)
    }

    @Test fun virtualisedEndScrollsTheLastRowIntoViewAndHomeBack() = runComposeUiTest {
        var selected: Any? = null
        setBtContent {
            var s by remember { mutableStateOf<Any?>(null) }
            DataTable(signalColumns, signals, { it.i }, Modifier.testTag("t").height(400.dp), selectedId = s, onSelect = { s = it; selected = it })
        }
        assertEquals(10_000, signals.size)
        onAllNodesWithText("s9999").assertCountEquals(0) // virtualised: the last row is not composed
        body().requestFocus()
        body().keys(Key.MoveEnd)
        waitForIdle()
        assertEquals(9_999, selected)
        selectedRow("Signal: s9999").assertIsDisplayed()
        body().keys(Key.MoveHome)
        waitForIdle()
        selectedRow("Signal: s0").assertIsDisplayed()
    }

    @Test fun pageDownAndPageUpMoveByTheRowsInView() = runComposeUiTest {
        var selected: Any? = null
        setBtContent {
            var s by remember { mutableStateOf<Any?>(0) }
            DataTable(signalColumns, signals, { it.i }, Modifier.testTag("t").height(400.dp), selectedId = s, onSelect = { s = it; selected = it })
        }
        body().requestFocus()
        // 400 − 37 header = 363 px of 37 px rows: 9 whole rows in view, a page is 8 (one row of context).
        body().keys(Key.PageDown)
        waitForIdle()
        assertEquals(8, selected)
        body().keys(Key.PageDown)
        waitForIdle()
        assertEquals(16, selected)
        selectedRow("Signal: s16").assertIsDisplayed()
        body().keys(Key.PageUp)
        waitForIdle()
        assertEquals(8, selected)
        body().keys(Key.PageUp, Key.PageUp)
        waitForIdle()
        assertEquals(0, selected, "PageUp stops at the first row")
        body().keys(Key.MoveEnd, Key.PageUp)
        waitForIdle()
        assertEquals(9_991, selected)
        selectedRow("Signal: s9991").assertIsDisplayed()
    }

    @Test fun withoutOnActivateEnterIsNotConsumed() = runComposeUiTest {
        var outer = 0
        setBtContent {
            var s by remember { mutableStateOf<Any?>(null) }
            DataTable(
                paramColumns, params, { it.id },
                Modifier.testTag("t").then(Modifier.onEnter { outer++ }),
                selectedId = s, onSelect = { s = it },
            )
        }
        body().requestFocus()
        body().keys(Key.Enter)
        assertEquals(1, outer)
        assertNull(selectedDescription())
    }

    private fun ComposeUiTest.rowOrder(): List<String> =
        onAllNodes(hasContentDescription("Name: ", substring = true) and hasAnyAncestor(hasTestTag("t"))).fetchSemanticsNodes()
            .sortedBy { it.boundsInRoot.top }
            .map { it.config[SemanticsProperties.ContentDescription].first().substringAfter("Name: ").substringBefore(",") }
}

/** Counts Enter key-downs that reach this element (i.e. that the table did not consume). */
private fun Modifier.onEnter(action: () -> Unit): Modifier = onKeyEvent { e ->
    if (e.type == KeyEventType.KeyDown && e.key == Key.Enter) action()
    false
}
