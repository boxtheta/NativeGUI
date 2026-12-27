package org.boxtheta.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The way of the focus through a ScrollArea: Tab reaches every control of its content in order, Shift+Tab the same way
 * back, whatever the layout, and no control but the one arrived at hears of a focus on the way. An area with nothing
 * to focus in it keeps the focus.
 */
@OptIn(ExperimentalTestApi::class)
class ScrollAreaFocusTest {
    /** Every control that got the focus, in order. */
    private val heard = mutableListOf<String>()

    @Composable
    private fun Stop(name: String, modifier: Modifier = Modifier, enabled: Boolean = true) {
        Button(name, {}, modifier.testTag(name).onFocusChanged { if (it.isFocused) heard += name }, enabled = enabled)
    }

    /** "before", an area of 300 × 100 dp called "area" with [content], and "after". */
    private fun ComposeUiTest.between(axes: ScrollAxes = ScrollAxes.Vertical, state: ScrollState = ScrollState(0), content: @Composable () -> Unit) = setBtContent {
        Column {
            Stop("before")
            ScrollArea(Modifier.size(300.dp, 100.dp), axes = axes, verticalState = state, label = "area") { content() }
            Stop("after")
        }
    }

    /** The test tag or, for an area, the label of what has the focus. */
    private fun ComposeUiTest.focused(): String? {
        waitForIdle()
        val config = onAllNodes(isFocused()).fetchSemanticsNodes().singleOrNull()?.config ?: return null
        return config.getOrNull(SemanticsProperties.TestTag) ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
    }

    private fun ComposeUiTest.tab(back: Boolean = false): String? {
        onNode(isFocused()).performKeyInput { if (back) withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } else pressKey(Key.Tab) }
        return focused()
    }

    /** Tabs from [from] once for each of [stops] and asserts them; then what was heard is exactly those. */
    private fun ComposeUiTest.assertTabs(from: String, vararg stops: String, back: Boolean = false) {
        onNodeWithTag(from).requestFocus()
        waitForIdle()
        heard.clear()
        assertEquals(stops.toList(), stops.map { tab(back) })
        assertEquals(stops.filterNot { it.startsWith("area") }, heard, "controls that got the focus on the way")
    }

    /** Forwards and backwards through [stops] between "before" and "after". */
    private fun ComposeUiTest.assertRoundTrip(vararg stops: String) {
        assertTabs("before", *stops, "after")
        assertTabs("after", *stops.reversedArray(), "before", back = true)
    }

    // ---- every control, in order ----

    @Test fun tabReachesAControlAtTheEndOfTheFirstLineBeforeOneAtTheStartOfTheNext() = runComposeUiTest {
        between {
            Column {
                Row { Spacer(Modifier.width(180.dp)); Stop("first") }
                Stop("second")
                Spacer(Modifier.height(200.dp))
                Stop("third")
            }
        }
        assertRoundTrip("first", "second", "third")
    }

    @Test fun tabReachesControlsSideBySideAndBelowEachOther() = runComposeUiTest {
        between {
            Column {
                Row { Stop("a1"); Stop("a2"); Stop("a3") }
                Spacer(Modifier.height(60.dp))
                Row { Stop("b1"); Stop("b2") }
                Spacer(Modifier.height(200.dp))
                Row { Stop("c1"); Stop("c2") }
            }
        }
        assertRoundTrip("a1", "a2", "a3", "b1", "b2", "c1", "c2")
    }

    @Test fun tabReachesTheFirstOfSeveralControlsThatStartAtTheRight() = runComposeUiTest {
        between {
            Column {
                for (i in 1..6) Row(Modifier.padding(start = (240 - 40 * i).coerceAtLeast(0).dp)) { Stop("s$i") }
            }
        }
        assertRoundTrip("s1", "s2", "s3", "s4", "s5", "s6")
    }

    @Test fun tabReachesControlsBelowTheFold() = runComposeUiTest {
        val state = ScrollState(0)
        between(state = state) {
            Column {
                Spacer(Modifier.height(300.dp))
                Row { Spacer(Modifier.width(150.dp)); Stop("first") }
                Stop("second")
            }
        }
        assertRoundTrip("first", "second")
        onNodeWithTag("before").requestFocus()
        tab()
        assertTrue(state.value > 0, "the control arrived at is scrolled into view")
    }

    @Test fun tabReachesTheFirstControlOfAnAreaThatIsScrolledDown() = runComposeUiTest {
        between(state = ScrollState(250)) {
            Column {
                Stop("first")
                Spacer(Modifier.height(200.dp))
                Stop("second")
                Spacer(Modifier.height(100.dp))
            }
        }
        assertTabs("before", "first", "second", "after")
    }

    @Test fun tabPassesOverAFirstControlThatIsDisabled() = runComposeUiTest {
        between {
            Column {
                Stop("off", enabled = false)
                Row { Spacer(Modifier.width(150.dp)); Stop("first") }
                Stop("second")
                Spacer(Modifier.height(200.dp))
            }
        }
        assertRoundTrip("first", "second")
    }

    @Test fun tabGoesThroughASidewaysArea() = runComposeUiTest {
        between(ScrollAxes.Horizontal) {
            Row {
                Column { Spacer(Modifier.height(60.dp)); Stop("first", Modifier.width(120.dp)) }
                Stop("second")
                Spacer(Modifier.width(500.dp))
                Stop("third")
            }
        }
        assertRoundTrip("first", "second", "third")
    }

    @Test fun tabGoesThroughARightToLeftArea() = runComposeUiTest {
        between {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column {
                    Stop("first")
                    Row { Spacer(Modifier.width(120.dp)); Stop("second"); Stop("third") }
                    Spacer(Modifier.height(200.dp))
                }
            }
        }
        assertRoundTrip("first", "second", "third")
    }

    // ---- nested ----

    @Test fun tabGoesThroughAnAreaInAnArea() = runComposeUiTest {
        between {
            Column {
                Row { Spacer(Modifier.width(150.dp)); Stop("o1") }
                ScrollArea(Modifier.size(280.dp, 60.dp), label = "area 2") {
                    Column {
                        Row { Spacer(Modifier.width(150.dp)); Stop("i1") }
                        Stop("i2")
                        Spacer(Modifier.height(200.dp))
                    }
                }
                Stop("o2")
                Spacer(Modifier.height(200.dp))
            }
        }
        assertRoundTrip("o1", "i1", "i2", "o2")
    }

    @Test fun tabGoesThroughAnAreaThatIsTheFirstThingInAnArea() = runComposeUiTest {
        between {
            Column {
                ScrollArea(Modifier.size(280.dp, 60.dp), label = "area 2") {
                    Column {
                        Row { Spacer(Modifier.width(150.dp)); Stop("i1") }
                        Stop("i2")
                        Spacer(Modifier.height(200.dp))
                    }
                }
                Stop("o1")
                Spacer(Modifier.height(200.dp))
            }
        }
        assertRoundTrip("i1", "i2", "o1")
    }

    @Test fun anAreaWithNothingToFocusInAnAreaIsAStopOfItsOwn() = runComposeUiTest {
        between {
            Column {
                ScrollArea(Modifier.size(280.dp, 60.dp), label = "area 2") { Spacer(Modifier.height(200.dp)) }
                Stop("o1")
                Spacer(Modifier.height(200.dp))
            }
        }
        assertRoundTrip("area 2", "o1")
    }

    // ---- arrival by other ways, and nothing to focus ----

    @Test fun aRequestForTheAreaGoesToItsFirstControl() = runComposeUiTest {
        val area = FocusRequester()
        setBtContent {
            Column {
                Stop("before")
                ScrollArea(Modifier.size(300.dp, 100.dp).focusRequester(area), label = "area") {
                    Column {
                        Row { Spacer(Modifier.width(150.dp)); Stop("first") }
                        Stop("second")
                        Spacer(Modifier.height(200.dp))
                    }
                }
                Stop("after")
            }
        }
        runOnIdle { area.requestFocus() }
        assertEquals("first", focused())
        assertEquals(listOf("first"), heard)
    }

    @Test fun anAreaWithNothingToFocusKeepsTheFocusAndNothingOutsideHearsOfIt() = runComposeUiTest {
        between { Column { Stop("off", enabled = false); Box(Modifier.size(200.dp, 400.dp)) } }
        assertTabs("before", "area")
        assertEquals("after", tab())
        assertTabs("after", "area", back = true)
        assertEquals("before", tab(back = true))
    }

    @Test fun anAreaWithNothingToFocusAndNothingAfterItKeepsTheFocus() = runComposeUiTest {
        setBtContent {
            Column {
                Stop("before")
                ScrollArea(Modifier.size(300.dp, 100.dp), label = "area") { Box(Modifier.size(200.dp, 400.dp)) }
            }
        }
        assertTabs("before", "area")
        assertEquals("before", tab(back = true))
    }

    @Test fun theFocusLeavesAnAreaThatKeptItWhenAnotherControlAsksForIt() = runComposeUiTest {
        val after = FocusRequester()
        setBtContent {
            Column {
                Stop("before")
                ScrollArea(Modifier.size(300.dp, 100.dp), label = "area") { Box(Modifier.size(200.dp, 400.dp)) }
                Stop("after", Modifier.focusRequester(after))
            }
        }
        assertTabs("before", "area")
        runOnIdle { after.requestFocus() }
        assertEquals("after", focused())
    }

    // ---- controls that move the focus themselves, and what the caller says of the area's focus ----

    /** Textarea takes Tab before anything around it sees the key, and moves the focus itself. */
    @Test fun shiftTabLeavesAnAreaWhoseFirstControlIsATextarea() = runComposeUiTest {
        between {
            Column {
                Textarea("Notes", defaultValue = "", onChange = {})
                Stop("second")
                Spacer(Modifier.height(200.dp))
            }
        }
        onNodeWithTag("second").requestFocus()
        waitForIdle()
        tab(back = true)
        heard.clear()
        assertEquals("before", tab(back = true))
        assertEquals(listOf("before"), heard)
    }

    @Test fun andSoFromAnAreaThatIsFirstInAnArea() = runComposeUiTest {
        between {
            Column {
                ScrollArea(Modifier.size(280.dp, 60.dp), label = "area 2") {
                    Column {
                        Textarea("Notes", defaultValue = "", onChange = {})
                        Stop("second")
                    }
                }
                Spacer(Modifier.height(200.dp))
            }
        }
        onNodeWithTag("second").requestFocus()
        waitForIdle()
        tab(back = true)
        assertEquals("before", tab(back = true))
    }

    @Test fun aMoveBackByTheApplicationLeavesTheAreaToo() = runComposeUiTest {
        lateinit var manager: FocusManager
        between {
            manager = LocalFocusManager.current
            Column {
                Stop("first")
                Spacer(Modifier.height(200.dp))
            }
        }
        onNodeWithTag("first").requestFocus()
        waitForIdle()
        runOnIdle { manager.moveFocus(FocusDirection.Previous) }
        assertEquals("before", focused())
    }

    @Test fun whatTheCallerSaysOfTheFocusIsSaidOfTheArea() = runComposeUiTest {
        var self = false
        var able by mutableStateOf(true)
        setBtContent {
            Column {
                Stop("before")
                ScrollArea(
                    Modifier.size(300.dp, 100.dp).focusProperties { canFocus = able }.onFocusChanged { self = it.isFocused },
                    label = "area",
                ) { Box(Modifier.size(200.dp, 400.dp)) }
                Stop("after")
            }
        }
        assertTabs("before", "area")
        assertTrue(self, "the area has the focus itself")
        onNodeWithTag("before").requestFocus()
        able = false
        waitForIdle()
        assertEquals("after", tab())
    }

    @Test fun aCallerThatSaysTheAreaCanHaveTheFocusChangesNothing() = runComposeUiTest {
        setBtContent {
            Column {
                Stop("before")
                ScrollArea(Modifier.size(300.dp, 100.dp).focusProperties { canFocus = true }, label = "area") {
                    Column {
                        Row { Spacer(Modifier.width(150.dp)); Stop("first") }
                        Stop("second")
                        Spacer(Modifier.height(200.dp))
                    }
                }
            }
        }
        assertTabs("before", "first", "second")
        assertTabs("second", "first", "before", back = true)
    }
}
