package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtBreakpoint
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class ResponsiveTest {
    @Test fun classesChangeAtBpMdAndBpLg() {
        assertEquals(720.dp, BtWidthClassSpec.MediumMin)
        assertEquals(BtBreakpoint.bpLg, BtWidthClassSpec.ExpandedMin)
        assertEquals(BtWidthClass.Compact, BtWidthClass.of(0.dp))
        assertEquals(BtWidthClass.Compact, BtWidthClass.of(719.9.dp))
        assertEquals(BtWidthClass.Medium, BtWidthClass.of(720.dp))
        assertEquals(BtWidthClass.Medium, BtWidthClass.of(1199.dp))
        assertEquals(BtWidthClass.Expanded, BtWidthClass.of(1200.dp))
        assertEquals(BtWidthClass.Expanded, BtWidthClass.of(Dp.Infinity))
    }

    @Test fun withoutAWindowTheLocalIsExpanded() = runComposeUiTest {
        var seen: BtWidthClass? = null
        setBtContent { seen = LocalBtWidthClass.current }
        waitForIdle()
        assertEquals(BtWidthClass.Expanded, seen)
    }

    /** BtResponsive in a box whose width the test sets: the class at each breakpoint, on resize, and what recomposes. */
    @Test fun btResponsiveFollowsItsWidthAndKeepsState() = runComposeUiTest {
        var width by mutableStateOf(400.dp)
        var passed: BtWidthClass? = null
        var local: BtWidthClass? = null
        var compositions = 0
        var counter: androidx.compose.runtime.MutableIntState? = null
        setBtContent {
            // The width is read at layout only, so a resize does not recompose this caller.
            Box(Modifier.layout { m, _ -> val w = width.roundToPx(); val p = m.measure(Constraints(minWidth = w, maxWidth = w)); layout(p.width, p.height) { p.place(0, 0) } }) {
                BtResponsive { cls ->
                    passed = cls
                    local = LocalBtWidthClass.current
                    val kept = remember { mutableIntStateOf(0) }
                    counter = kept
                    SideEffect { compositions++ }
                }
            }
        }
        waitForIdle()
        assertEquals(BtWidthClass.Compact, passed)
        assertEquals(BtWidthClass.Compact, local)
        counter!!.intValue = 7
        val before = compositions
        width = 719.dp
        waitForIdle()
        assertEquals(before, compositions, "a resize inside a class does not recompose the content")
        for ((w, expected) in listOf(720.dp to BtWidthClass.Medium, 1199.dp to BtWidthClass.Medium, 1200.dp to BtWidthClass.Expanded, 719.dp to BtWidthClass.Compact)) {
            width = w
            waitForIdle()
            assertEquals(expected, passed, "at $w")
            assertEquals(expected, local, "local at $w")
        }
        assertEquals(7, counter!!.intValue, "the content's state survives changes of class")
    }
}
