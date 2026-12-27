package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.boxtheta.ui.components.primitives.LocalProbeRecorder
import org.boxtheta.ui.components.primitives.ProbeRecorder
import org.boxtheta.ui.testkit.renderAtDensities
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** DataTable's dense rows (library extension): 24 dp instead of 37, for a tool panel. */
@OptIn(ExperimentalTestApi::class)
class DataTableDenseTest {
    private class Item(val id: Int, val name: String, val state: Status = Status.Nominal)

    private val items = List(300) { Item(it, "Value $it") }
    private val columns = listOf(
        DataTableColumn<Item>("name", "Name", { it.name }, sortable = true),
        DataTableColumn("code", "Code", { "0x%04x".format(it.id) }, mono = true),
        DataTableColumn("n", "N", { it.id }, numeric = true),
    )

    private val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
    private fun ComposeUiTest.body() = onNode(isFocusable() and !isButton and hasAnyAncestor(hasTestTag("t")))
    private fun ComposeUiTest.row(name: String, tag: String = "t") =
        onNode(hasContentDescription("Name: $name,", substring = true) and hasAnyAncestor(hasTestTag(tag)))
    private fun ComposeUiTest.rowTops(tag: String): List<Float> =
        onAllNodes(hasContentDescription("Name: ", substring = true) and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes()
            .map { it.boundsInRoot.top }.sorted()

    @Test fun theHeaderAndTheRowsAre24DpAndTheColumnsAsWide() = runComposeUiTest {
        val probes = List(2) { ProbeRecorder() }
        setBtContent {
            Column(Modifier.width(600.dp)) {
                listOf(false, true).forEachIndexed { i, dense ->
                    CompositionLocalProvider(LocalProbeRecorder provides probes[i]) {
                        DataTable(columns, items.take(4), { it.id }, Modifier.testTag("t$i"), dense = dense)
                    }
                }
            }
        }
        onNodeWithTag("t0").assertHeightIsEqualTo(37.dp * 5)
        onNodeWithTag("t1").assertHeightIsEqualTo(24.dp * 5)
        row("Value 0", "t1").assertHeightIsEqualTo(24.dp)
        assertEquals(24f, rowTops("t1")[0] - onNodeWithTag("t1").fetchSemanticsNode().boundsInRoot.top, "the header")
        for (cls in listOf("bt-mono", "bt-num")) {
            fun columnsOf(p: ProbeRecorder) = p.boxes().filter { it.cls == cls }.map { it.x to it.w }
            assertEquals(columnsOf(probes[0]), columnsOf(probes[1]), cls)
        }
    }

    @Test fun rowEdgesAreTheRoundedCumulativeEdgesAtEveryDensity() = runComposeUiTest {
        val densities = listOf(1f, 1.25f, 1.5f, 1.5625f, 1.75f, 2f, 2.5f)
        val n = 30
        setBtContent {
            Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
                Column {
                    densities.forEachIndexed { k, d ->
                        CompositionLocalProvider(LocalDensity provides Density(d)) {
                            DataTable(columns, items.take(n), { it.id }, Modifier.width(300.dp).testTag("s$k"), dense = true)
                            DataTable(
                                columns, items.take(n), { it.id }, Modifier.width(300.dp).height((24 * (n + 2)).dp).testTag("v$k"),
                                virtualize = true, dense = true,
                            )
                        }
                    }
                }
            }
        }
        densities.forEachIndexed { k, d ->
            val tops = rowTops("s$k")
            assertEquals(n, tops.size)
            tops.forEachIndexed { i, t -> assertEquals((i * 24 * d).roundToInt().toFloat(), t - tops[0], 0.01f, "edge $i at ${d}x") }
            assertEquals(setOf((24 * d).roundToInt().toFloat()), rowTops("v$k").zipWithNext { a, b -> b - a }.toSet(), "virtualised at ${d}x")
        }
    }

    @Test fun aPillMakesItsRowTallerABadgeDoesNotAndNothingIsCut() = runComposeUiTest {
        val recorders = List(2) { ProbeRecorder() }
        val withPill = columns.take(1) + DataTableColumn("state", "State", { it.state }, render = { v, _ -> StatusPill(v as Status) })
        val withBadge = columns.take(1) + DataTableColumn("b", "B", { it.id }, render = { v, _ -> Badge(v.toString()) })
        setBtContent {
            Column(Modifier.width(600.dp)) {
                DataTable(withBadge, items.take(3), { it.id }, Modifier.testTag("badge"), dense = true)
                listOf(1f, 2f).forEachIndexed { i, d ->
                    CompositionLocalProvider(LocalDensity provides Density(d), LocalProbeRecorder provides recorders[i]) {
                        DataTable(withPill, items.take(3), { it.id }, Modifier.testTag("pill$i"), dense = true)
                    }
                }
            }
        }
        onNodeWithTag("badge").assertHeightIsEqualTo(24.dp * 4)
        // 1.5 + 24.5 (the pill on the line's baseline) + 1.5 + 1 = 28.5: 24 + 28.5 n, rounded at 1x, exact at 2x.
        assertEquals(listOf(24f, 53f, 81f), rowTops("pill0").map { it - onNodeWithTag("pill0").fetchSemanticsNode().boundsInRoot.top })
        assertEquals(listOf(48f, 105f, 162f), rowTops("pill1").map { it - onNodeWithTag("pill1").fetchSemanticsNode().boundsInRoot.top })
        recorders.forEachIndexed { i, rec ->
            val pills = rec.boxes().filter { it.cls == "bt-pill" }
            val table = rec.boxes().single { it.cls == "bt-table" }
            assertEquals(List(3) { 24f }, pills.map { it.h }, "@${i + 1}x")
            pills.forEachIndexed { k, p ->
                val top = table.y + 24f + 28.5f * k
                assertTrue(p.y >= top && p.y + p.h <= top + 27.5f + 0.5f, "pill $k at ${p.y - top} @${i + 1}x")
            }
        }
    }

    @Test fun textThatWrapsOrIsScaledMakesTheRowTaller() = runComposeUiTest {
        val long = listOf(Item(0, "one two three four five six seven eight nine ten eleven twelve"))
        setBtContent {
            Column {
                DataTable(columns.take(1), long, { it.id }, Modifier.width(300.dp).testTag("wraps"), dense = true)
                CompositionLocalProvider(LocalDensity provides Density(1f, fontScale = 1.5f)) {
                    DataTable(columns.take(1), items.take(1), { it.id }, Modifier.width(300.dp).testTag("scaled"), dense = true)
                }
            }
        }
        onNodeWithTag("wraps").assertHeightIsEqualTo((24 + 44).dp)
        onNodeWithTag("scaled").assertHeightIsEqualTo((34 * 2).dp)
    }

    private var scope: CoroutineScope? = null

    @Test fun pagesAndScrollingGoByTheLowerRowsVirtualisedOrNot() = runComposeUiTest {
        for (virtualize in listOf(false, true)) {
            var selected: Any? = null
            val scroller = DataTableScroller()
            setBtContent {
                scope = rememberCoroutineScope()
                var s by remember { mutableStateOf<Any?>(0) }
                DataTable(
                    columns, items, { it.id }, Modifier.width(400.dp).height(300.dp).testTag("t"),
                    selectedId = s, onSelect = { s = it; selected = it }, virtualize = virtualize, scroller = scroller, dense = true,
                )
            }
            fun press(key: Key) { body().performKeyInput { pressKey(key) }; waitForIdle() }
            fun assertShown(id: Any?) {
                val view = onNodeWithTag("t").fetchSemanticsNode().boundsInRoot
                val r = row("Value $id").fetchSemanticsNode().boundsInRoot
                assertTrue(r.top >= view.top + 23.5f && r.bottom <= view.bottom + 0.5f, "$id at ${r.top}..${r.bottom} in $view, virtualize $virtualize")
                assertEquals(24f, r.height)
            }
            body().requestFocus()
            // 300 − 24 = 276 px of 24 px rows: 11 whole rows in view, a page is 10.
            press(Key.PageDown)
            assertEquals(10, selected, "virtualize $virtualize")
            press(Key.PageDown)
            assertEquals(20, selected)
            assertShown(20)
            press(Key.PageUp)
            assertEquals(10, selected)
            press(Key.MoveEnd)
            assertEquals(299, selected)
            assertShown(299)
            var found: Boolean? = null
            scope!!.launch { found = scroller.scrollToRow(150) }
            waitForIdle()
            assertEquals(true, found)
            assertShown(150)
        }
    }

    @Test fun theRingTheSelectionEdgeTheToneMarkerAndTheRulesFillTheLowerRow() = runComposeUiTest {
        val l = BtColorTokens.light
        setBtContent {
            DataTable(
                columns, items.take(3), { it.id }, Modifier.width(400.dp).testTag("t"), selectedId = 1, onSelect = {}, dense = true,
                rowStyle = { DataTableRowStyle(tone = DataTableRowTone.Fault) },
            )
        }
        val still = onNodeWithTag("t").captureToImage().toPixelMap()
        assertEquals(l.ink, still[390, 23], "the header's rule")
        assertEquals(l.line, still[390, 47], "the first row's rule")
        // The second row, 48..72: edge, marker and ground from its top down to its rule.
        for (y in listOf(48, 60, 70)) {
            assertEquals(l.signal, still[0, y], "edge at $y")
            assertEquals(l.fault, still[2, y], "marker at $y")
            assertEquals(l.signalSoft, still[390, y], "ground at $y")
        }
        body().requestFocus()
        body().performKeyInput { pressKey(Key.Spacebar) }
        waitForIdle()
        val focused = onNodeWithTag("t").captureToImage().toPixelMap()
        for (y in listOf(48, 49, 70)) assertEquals(l.focus, focused[390, y], "ring at $y")
        assertEquals(l.signalSoft, focused[390, 60])
    }

    @Test fun aColumnIsResizedFromTheLowerHeader() = runComposeUiTest {
        var widths by mutableStateOf(mapOf("name" to 150.dp))
        setBtContent {
            DataTable(
                columns, items.take(3), { it.id }, Modifier.width(500.dp).testTag("t"), dense = true,
                resizableColumns = true, columnWidths = widths, onColumnWidthsChange = { widths = it },
            )
        }
        fun drag(y: Float) {
            onNodeWithTag("t").performMouseInput {
                moveTo(Offset(150f, y)); press(); repeat(4) { moveBy(Offset(10f, 0f)) }; release()
            }
            waitForIdle()
        }
        drag(30f) // on the first row: no handle there
        assertEquals<Dp>(150.dp, widths.getValue("name"))
        drag(21f)
        assertEquals(190f, widths.getValue("name").value, 0.01f)
    }

    @Test fun theCaptionKeepsItsPadding() = runComposeUiTest {
        setBtContent { DataTable(columns, items.take(2), { it.id }, Modifier.width(400.dp).testTag("t"), dense = true, caption = "Two values") }
        onNodeWithTag("t").assertHeightIsEqualTo((24 * 3 + 36).dp)
        val caption = onNode(hasText("Two values")).fetchSemanticsNode().boundsInRoot
        assertEquals(24f * 3 + 8f, caption.top - onNodeWithTag("t").fetchSemanticsNode().boundsInRoot.top, 0.5f)
    }

    /** Switched while it is shown, the table draws what it draws when it starts that way. */
    @Test fun itCanBeSwitchedWhileItIsShown() {
        for (virtualize in listOf(false, true)) {
            var dense by mutableStateOf(false)
            fun render(steps: List<() -> Unit>, isDense: () -> Boolean) = renderAtDensities(400, 200, listOf(1f), steps = steps) {
                DataTable(columns, items.take(20), { it.id }, Modifier.width(400.dp).height(200.dp), selectedId = 1, dense = isDense(), virtualize = virtualize)
            }
            val low = render(emptyList()) { true }
            val high = render(emptyList()) { false }
            assertTrue(low.diff(high) > 0)
            assertEquals(0, render(listOf({ dense = true })) { dense }.diff(low), "to dense, virtualize $virtualize")
            assertEquals(0, render(listOf({ dense = false })) { dense }.diff(high), "and back, virtualize $virtualize")
        }
    }
}
