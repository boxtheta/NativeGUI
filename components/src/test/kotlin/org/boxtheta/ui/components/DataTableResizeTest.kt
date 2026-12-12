package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** DataTable's resizable columns and set column widths (library extension). */
@OptIn(ExperimentalTestApi::class)
class DataTableResizeTest {
    private class Value(val id: String, val name: String, val type: String, val data: String)

    private val values = listOf(
        Value("a", "(Default)", "REG_SZ", "(value not set)"),
        Value("b", "Path", "REG_EXPAND_SZ", "%SystemRoot%"),
        Value("c", "Timeout", "REG_DWORD", "0x0000001e"),
    )
    private val columns = listOf(
        DataTableColumn<Value>("name", "Name", { it.name }, sortable = true),
        DataTableColumn("type", "Type", { it.type }, mono = true),
        DataTableColumn("data", "Data", { it.data }, mono = true),
    )

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)

    /** Each column's width in px, from its header cell's content box (the cell less `space-3` either side). */
    private fun ComposeUiTest.widths(tag: String = "t", pad: Float = 12f): List<Float> =
        onAllNodes(isHeading() and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.x }.map { it.size.width + 2 * pad }

    /** Each column's left edge in px, relative to the table. */
    private fun ComposeUiTest.lefts(tag: String = "t", pad: Float = 12f): List<Float> {
        val origin = onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.x
        return onAllNodes(isHeading() and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes()
            .map { it.positionInRoot.x - pad - origin }.sorted()
    }

    private fun ComposeUiTest.header(label: String) =
        onNode(isFocusable() and hasText(label.uppercase()) and hasAnyAncestor(hasTestTag("t")))

    private fun ComposeUiTest.drag(fromX: Float, dx: Float, steps: Int = 4) = onNodeWithTag("t").performMouseInput {
        moveTo(Offset(fromX, 18f))
        press()
        repeat(steps) { moveBy(Offset(dx / steps, 0f)) }
        release()
    }

    private fun ComposeUiTest.table(
        width: Dp = 600.dp,
        report: (Map<String, Dp>) -> Unit = {},
        widths: Map<String, Dp>? = null,
        defaults: Map<String, Dp> = emptyMap(),
        sorted: (DataTableSort) -> Unit = {},
    ) = setBtContent {
        Box(Modifier.width(width)) {
            DataTable(
                columns, values, { it.id }, Modifier.testTag("t"),
                defaultSort = DataTableSort("name"), onSortChange = sorted,
                resizableColumns = true, columnWidths = widths, defaultColumnWidths = defaults, onColumnWidthsChange = report,
            )
        }
    }

    @Test fun theDefaultsAreUnchangedAndAResizableTableAtRestDrawsTheSame() {
        for (dark in listOf(false, true)) for (scale in listOf(1, 2)) {
            val plain = BtRenderer.render(600, dark, scale) { DataTable(columns, values, { it.id }, selectedId = "b", caption = "Values") }
            val off = BtRenderer.render(600, dark, scale) {
                DataTable(
                    columns, values, { it.id }, selectedId = "b", caption = "Values",
                    resizableColumns = false, columnWidths = null, defaultColumnWidths = emptyMap(), onColumnWidthsChange = null,
                )
            }
            assertContentEquals(plain.png, off.png)
            val resizable = BtRenderer.render(600, dark, scale) {
                DataTable(columns, values, { it.id }, selectedId = "b", caption = "Values", resizableColumns = true)
            }
            assertContentEquals(plain.png, resizable.png, "no handle is drawn at rest")
        }
    }

    @Test fun dragSetsTheLeftColumnsWidthAndTheAutomaticColumnsTakeTheRest() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        table(report = { reported += it })
        val before = widths()
        drag(before[0], 50f)
        waitForIdle()
        assertEquals(before[0] + 50f, reported.last().getValue("name").value, 0.01f)
        assertEquals(setOf("name"), reported.last().keys)
        val after = widths()
        assertEquals(before[0] + 50f, after[0], 0.01f)
        assertEquals(600f, after.sum(), 0.01f, "the automatic columns share what is left")
        assertTrue(after[1] < before[1] && after[2] < before[2])
        // The second boundary: the type column.
        drag(after[0] + after[1], -20f)
        waitForIdle()
        assertEquals(setOf("name", "type"), reported.last().keys)
        assertEquals(after[1] - 20f, widths()[1], 0.01f)
    }

    @Test fun aDragOnABoundaryNeverSorts() = runComposeUiTest {
        val sorts = mutableListOf<DataTableSort>()
        table(sorted = { sorts += it })
        val w = widths()
        drag(w[0], 30f)
        drag(w[0] + 30f - 3f, -10f) // pressed 3 px inside the name column, on its grab area
        onNodeWithTag("t").performMouseInput { click(Offset(w[0] + 20f, 18f)) } // a click on the boundary
        waitForIdle()
        assertEquals(emptyList(), sorts)
        header("Name").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sorted ascending, width ${(w[0] + 20f).roundToInt()}"))
    }

    @Test fun aColumnStopsAtTheMinimumAndHasNoMaximum() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        table(report = { reported += it })
        val w = widths()
        drag(w[0], -500f)
        waitForIdle()
        assertEquals(DataTableSpec.MinColumnWidth, reported.last().getValue("name"))
        assertEquals(40f, widths()[0], 0.01f)
        drag(40f, 900f)
        waitForIdle()
        assertEquals(940f, widths()[0], 0.01f)
        // Wider than the container: the table scrolls, its box stays 600 wide.
        assertTrue(widths().sum() > 600f)
        onNodeWithTag("t").assertWidthIsEqualTo(600.dp)
    }

    @Test fun doubleClickFitsTheColumnToItsContent() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        setBtContent {
            Column {
                Box(Modifier.width(600.dp)) {
                    DataTable(
                        columns, values, { it.id }, Modifier.testTag("t"), resizableColumns = true,
                        defaultColumnWidths = mapOf("data" to 300.dp, "type" to 60.dp), onColumnWidthsChange = { reported += it },
                    )
                }
                // The same table in an unbounded width: every column at its max-content width.
                Box(Modifier.wrapContentWidth(unbounded = true)) { DataTable(columns, values, { it.id }, Modifier.testTag("u")) }
            }
        }
        val natural = widths("u")
        val w = widths()
        assertEquals(60f, w[1], 0.01f)
        onNodeWithTag("t").performMouseInput { doubleClick(Offset(w[0] + w[1], 18f)) }
        waitForIdle()
        assertTrue(abs(natural[1] - reported.last().getValue("type").value) <= 1f, "fit ${reported.last()} against $natural")
        assertEquals(1, reported.size, "the double-click's presses set nothing else")
    }

    @Test fun controlledWidthsOnlyReportUntilThePropChanges() = runComposeUiTest {
        var set by mutableStateOf(mapOf("name" to 100.dp))
        val reported = mutableListOf<Map<String, Dp>>()
        setBtContent {
            Box(Modifier.width(600.dp)) {
                DataTable(columns, values, { it.id }, Modifier.testTag("t"), resizableColumns = true, columnWidths = set, onColumnWidthsChange = { reported += it })
            }
        }
        assertEquals(100f, widths()[0], 0.01f)
        drag(100f, 40f)
        waitForIdle()
        assertEquals(mapOf("name" to 140.dp), reported.last())
        assertEquals(100f, widths()[0], 0.01f, "the app has not applied it")
        set = reported.last()
        waitForIdle()
        assertEquals(140f, widths()[0], 0.01f)
    }

    @Test fun uncontrolledWidthsStartAtTheDefaults() = runComposeUiTest {
        table(defaults = mapOf("type" to 150.dp))
        assertEquals(150f, widths()[1], 0.01f)
        drag(widths()[0] + 150f, 25f)
        waitForIdle()
        assertEquals(175f, widths()[1], 0.01f)
    }

    @Test fun whenEveryColumnHasAWidthTheLastTakesTheSlack() = runComposeUiTest {
        setBtContent {
            Box(Modifier.width(600.dp)) {
                DataTable(columns, values, { it.id }, Modifier.testTag("t"), columnWidths = mapOf("name" to 100.dp, "type" to 120.dp, "data" to 90.dp))
            }
        }
        assertEquals(listOf(100f, 120f, 380f), widths())
        assertEquals(listOf(0f, 100f, 220f), lefts())
    }

    @Test fun widthsApplyWithoutResizingAndNoHeaderBecomesATabStop() = runComposeUiTest {
        setBtContent {
            Box(Modifier.width(600.dp)) {
                DataTable(columns, values, { it.id }, Modifier.testTag("t"), columnWidths = mapOf("type" to 80.dp))
            }
        }
        assertEquals(80f, widths()[1], 0.01f)
        onAllNodes(isFocusable() and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(1) // the sort button only
    }

    @Test fun aNarrowSetColumnKeepsItsCellsOnOneLine() = runComposeUiTest {
        setBtContent {
            Box(Modifier.width(600.dp)) {
                DataTable(columns, values, { it.id }, Modifier.testTag("t"), columnWidths = mapOf("name" to 40.dp, "type" to 40.dp))
            }
        }
        onNode(hasContentDescription("Name: Path", substring = true)).assertHeightIsEqualTo(37.dp)
        onNodeWithTag("t").assertHeightIsEqualTo(37.dp * 4)
    }

    @Test fun altArrowsResizeTheFocusedHeaderCell() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        table(report = { reported += it })
        // The sortable Name and the resizable Type are Tab stops; Data (last, no handle) is not.
        onAllNodes(isFocusable() and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(2)
        val w = widths()
        header("Type").requestFocus()
        header("Type").assertIsFocused()
        header("Type").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Width ${w[1].roundToInt()}"))
        header("Type").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionRight) } }
        waitForIdle()
        assertEquals(w[1] + 16f, widths()[1], 0.01f)
        header("Type").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Width ${(w[1] + 16f).roundToInt()}"))
        header("Type").performKeyInput { withKeyDown(Key.AltLeft) { withKeyDown(Key.ShiftLeft) { pressKey(Key.DirectionLeft) } } }
        waitForIdle()
        assertEquals(w[1] + 16f - 64f, widths()[1], 0.01f)
        // Without Alt the arrows do nothing here.
        val count = reported.size
        header("Type").performKeyInput { pressKey(Key.DirectionRight); pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertEquals(count, reported.size)
        // A sortable header: Alt+→ resizes, Enter still sorts (ascending → descending).
        val name = widths()[0] // automatic: it took what Type gave up
        header("Name").requestFocus()
        header("Name").performKeyInput { withKeyDown(Key.AltLeft) { pressKey(Key.DirectionRight) } }
        waitForIdle()
        assertEquals(name + 16f, widths()[0], 0.01f)
        header("Name").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        header("Name").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Sorted descending, width ${(name + 16f).roundToInt()}"))
    }

    @Test fun assistiveTechnologyCanWidenNarrowAndFit() = runComposeUiTest {
        table(defaults = mapOf("type" to 200.dp))
        fun act(label: String) {
            val node = header("Type").fetchSemanticsNode()
            val action = node.config[SemanticsActions.CustomActions].single { it.label == label }
            runOnIdle { action.action() }
            waitForIdle()
        }
        act(DataTableSpec.WIDEN)
        assertEquals(216f, widths()[1], 0.01f)
        act(DataTableSpec.NARROW)
        act(DataTableSpec.NARROW)
        assertEquals(184f, widths()[1], 0.01f)
        act(DataTableSpec.FIT)
        assertTrue(widths()[1] < 184f)
    }

    @Test fun hoverAndDragShowTheHandle() = runComposeUiTest {
        val l = BtColorTokens.light
        table()
        val w = widths()
        fun px(x: Float) = onNodeWithTag("t").captureToImage().toPixelMap()[x.toInt(), 4]
        assertEquals(l.surfaceRaised, px(w[0] - 1f))
        onNodeWithTag("t").performMouseInput { moveTo(Offset(w[0] + 2f, 18f)) }
        waitForIdle()
        assertEquals(l.ink, px(w[0] - 1f), "hover: an ink hairline on the boundary")
        onNodeWithTag("t").performMouseInput { press(); moveBy(Offset(10f, 0f)) }
        waitForIdle()
        assertEquals(l.signal, px(w[0] + 9f), "dragging: signal")
        onNodeWithTag("t").performMouseInput { release(); moveTo(Offset(300f, 100f)) }
        waitForIdle()
        assertEquals(l.surfaceRaised, px(w[0] + 9f))
    }

    @Test fun virtualisedAndFillHeightTablesResizeToo() = runComposeUiTest {
        class Sig(val i: Int)
        val sigs = List(10_000) { Sig(it) }
        val cols = listOf(
            DataTableColumn<Sig>("name", "Signal", { "s${it.i}" }, mono = true, sortable = true),
            DataTableColumn("v", "Value", { it.i * 3 }, numeric = true),
            DataTableColumn("n", "Note", { "n${it.i}" }),
        )
        setBtContent {
            Box(Modifier.width(600.dp).height(400.dp)) {
                DataTable(cols, sigs, { it.i }, Modifier.testTag("t"), fillHeight = true, resizableColumns = true, onSelect = {})
            }
        }
        val w = widths()
        drag(w[0], 60f)
        waitForIdle()
        assertEquals(w[0] + 60f, widths()[0], 0.01f)
        onNodeWithTag("t").assertHeightIsEqualTo(400.dp)
        // Rows follow the header: a row is as wide as the columns.
        val row = onNode(hasContentDescription("Signal: s0,", substring = true)).fetchSemanticsNode().boundsInRoot
        assertEquals(widths().sum(), row.width, 0.01f)
        onAllNodes(isButton and hasAnyAncestor(hasTestTag("t"))).assertCountEquals(1)
    }

    @Test fun atAFractionalDensityEveryBoundaryIsOnAWholePixel() = runComposeUiTest {
        val reported = mutableListOf<Map<String, Dp>>()
        val d = 1.5625f
        setBtContent {
            CompositionLocalProvider(LocalDensity provides Density(d)) {
                Box(Modifier.width(500.dp)) {
                    DataTable(columns, values, { it.id }, Modifier.testTag("t"), resizableColumns = true, onColumnWidthsChange = { reported += it })
                }
            }
        }
        val pad = 19f // 12 dp at 1.5625x, rounded
        val w = widths(pad = pad)
        drag(w[0], 33.3f, steps = 3)
        waitForIdle()
        val set = reported.last().getValue("name").value * d
        assertEquals(set.roundToInt().toFloat(), set, 0.001f, "a set width is whole pixels")
        lefts(pad = pad).forEach { assertEquals(it.roundToInt().toFloat(), it, 0.001f, "column edges ${lefts(pad = pad)}") }
        assertEquals(set, widths(pad = pad)[0], 0.01f)
    }
}
