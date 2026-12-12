package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Row pitch at fractional densities: a 37 dp row (8 + 20 + 8 + 1) is the rounded 37 dp, not the sum of its
 * separately rounded parts (at 1.5625x that was 13 + 31.25 + 13 + 2 = 59.25 px instead of 57.8125).
 */
@OptIn(ExperimentalTestApi::class)
class DataTableDensityTest {
    private class V(val i: Int)

    private val columns = listOf(DataTableColumn<V>("v", "Value", { "0x%04x".format(it.i) }, mono = true))
    private val densities = listOf(1f, 1.25f, 1.5f, 1.5625f, 1.75f, 2f, 2.5f)
    private val n = 40
    private val rows = List(n) { V(it) }

    private fun ComposeUiTest.rowTops(tag: String): List<Float> =
        onAllNodes(hasContentDescription("Value: ", substring = true) and hasAnyAncestor(hasTestTag(tag))).fetchSemanticsNodes()
            .map { it.boundsInRoot.top }.sorted()

    private fun ComposeUiTest.tables(d: Float? = null) = setBtContent {
        Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true)) {
            Column {
                densities.forEachIndexed { k, density ->
                    if (d == null || d == density) {
                        CompositionLocalProvider(LocalDensity provides Density(density)) {
                            DataTable(columns, rows, { it.i }, Modifier.width(120.dp).testTag("s$k"))
                            DataTable(columns, rows, { it.i }, Modifier.width(120.dp).height((37 * (n + 1) + 40).dp).testTag("v$k"), virtualize = true)
                        }
                    }
                }
            }
        }
    }

    @Test fun rowEdgesAreTheRoundedCumulativeEdgesAtEveryDensity() = runComposeUiTest {
        tables()
        waitForIdle()
        densities.forEachIndexed { k, d ->
            val css = 37 * d
            // Not virtualised: every row edge is the rounded cumulative edge, so the mean pitch is 37 dp exactly.
            val tops = rowTops("s$k")
            assertEquals(n, tops.size)
            tops.forEachIndexed { i, t -> assertEquals((i * css).roundToInt().toFloat(), t - tops[0], 0.01f, "edge $i at ${d}x") }
            assertEquals(css, (tops.last() - tops.first()) / (n - 1), 0.5f / (n - 1) + 0.001f, "mean pitch at ${d}x")
            // Virtualised rows round separately: each is the rounded 37 dp, whatever the density.
            val lazy = rowTops("v$k")
            assertTrue(lazy.size > 10)
            assertEquals(setOf(css.roundToInt().toFloat()), lazy.zipWithNext { a, b -> b - a }.toSet(), "virtualised pitch at ${d}x")
        }
    }

    @Test fun rowRulesAreWholePixelsAtAFractionalDensity() = runComposeUiTest {
        val l = BtColorTokens.light
        tables(1.5625f)
        waitForIdle()
        val k = densities.indexOf(1.5625f)
        val px = onNodeWithTag("s$k").captureToImage().toPixelMap()
        val origin = onNodeWithTag("s$k").fetchSemanticsNode().boundsInRoot.top
        val x = px.width - 3
        // Every row's 2 px rule (1 dp rounded) is solid `line` on whole pixels, with plain ground right above it.
        val inside = rowTops("s$k").drop(1).filter { (it - origin).roundToInt() < px.height }
        assertTrue(inside.size >= 8)
        inside.forEach { top ->
            val y = (top - origin).roundToInt()
            assertEquals(l.line, px[x, y - 1], "rule above row at $y")
            assertEquals(l.line, px[x, y - 2], "rule above row at $y")
            assertEquals(l.surface, px[x, y - 3], "ground above the rule at $y")
            assertEquals(l.surface, px[x, y], "ground below the rule at $y")
        }
    }
}
