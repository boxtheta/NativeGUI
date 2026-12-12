package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class ComboboxTest {
    /** The preview's options: twelve value types, `sealed` (the last) disabled. */
    private val types = listOf(
        ComboboxOption("none", hint = "0 B"), ComboboxOption("bool", hint = "1 B"), ComboboxOption("u8", hint = "1 B"),
        ComboboxOption("u16", hint = "2 B"), ComboboxOption("u32", hint = "4 B"), ComboboxOption("u64", hint = "8 B"),
        ComboboxOption("f64", hint = "8 B"), ComboboxOption("string"), ComboboxOption("bytes"), ComboboxOption("uuid", hint = "16 B"),
        ComboboxOption("timestamp", hint = "8 B"), ComboboxOption("sealed", enabled = false),
    )

    private class Log {
        val changes = mutableListOf<String>()
        val opens = mutableListOf<Boolean>()
        val parentKeys = mutableListOf<Key>()
    }

    private fun ComposeUiTest.combo(log: Log = Log(), options: List<ComboboxOption> = types, default: String? = "u32", emptyText: String = "No match") {
        setBtContent {
            Column(Modifier.onKeyEvent { e -> if (e.type == KeyEventType.KeyDown) log.parentKeys += e.key; false }) {
                Combobox(
                    "Value type", options, Modifier.width(320.dp), defaultValue = default, placeholder = "Choose a type", emptyText = emptyText,
                    onChange = { log.changes += it }, onOpenChange = { log.opens += it },
                )
                Button("Next", {}, Modifier.testTag("next"))
            }
        }
    }

    private fun ComposeUiTest.field() = onNode(hasSetTextAction())
    private fun ComposeUiTest.list() = onNode(hasContentDescription("Value type") and SemanticsMatcher.keyNotDefined(SemanticsProperties.EditableText))
    private fun ComposeUiTest.option(label: String) = onNode(hasText(label) and hasClickAction() and !hasSetTextAction())
    private fun SemanticsNodeInteraction.highlights(label: String) = assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label))
    private fun ComposeUiTest.keys(a: Key, b: Key? = null, c: Key? = null, d: Key? = null, e: Key? = null, f: Key? = null) {
        field().performKeyInput { listOfNotNull(a, b, c, d, e, f).forEach { pressKey(it) } }
        waitForIdle()
    }

    private fun ComposeUiTest.focusField() {
        field().requestFocus()
        waitForIdle()
    }

    @Test fun clickOpensTheListOnTheCurrentOptionAndKeepsFocusInTheField() = runComposeUiTest {
        val log = Log()
        combo(log)
        field().performClick()
        waitForIdle()
        list().assertExists()
        field().assertIsFocused()
        field().highlights("u32")
        option("u32").assertIsSelected()
        option("u16").assertIsNotSelected()
        assertEquals(listOf(true), log.opens)
    }

    @Test fun arrowDownOpensThenMovesAndStopsAtTheLastEnabledOption() = runComposeUiTest {
        combo()
        focusField()
        list().assertDoesNotExist()
        keys(Key.DirectionDown)
        list().assertExists()
        field().highlights("u32")
        keys(Key.DirectionDown)
        field().highlights("u64")
        keys(Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown, Key.DirectionDown)
        field().highlights("timestamp") // the disabled `sealed` below is skipped; no wrap
        keys(Key.DirectionDown)
        field().highlights("timestamp")
    }

    @Test fun arrowUpMovesAndStopsAtTheFirstOption() = runComposeUiTest {
        combo()
        focusField()
        keys(Key.DirectionDown, Key.DirectionUp)
        field().highlights("u16")
        keys(Key.DirectionUp, Key.DirectionUp, Key.DirectionUp, Key.DirectionUp)
        field().highlights("none")
    }

    @Test fun arrowUpOnAClosedListDoesNotOpenIt() = runComposeUiTest {
        combo()
        focusField()
        keys(Key.DirectionUp)
        list().assertDoesNotExist()
    }

    @Test fun pageDownAndPageUpMoveSevenRows() = runComposeUiTest {
        combo(default = "none")
        focusField()
        keys(Key.DirectionDown, Key.PageDown)
        field().highlights("string")
        keys(Key.PageDown)
        field().highlights("timestamp") // stops at the last enabled option
        keys(Key.PageUp)
        field().highlights("u16")
        keys(Key.PageUp)
        field().highlights("none")
    }

    @Test fun homeAndEndStayWithTheText() = runComposeUiTest {
        combo()
        focusField()
        keys(Key.DirectionDown, Key.DirectionDown)
        keys(Key.MoveHome)
        field().highlights("u64")
        keys(Key.MoveEnd)
        field().highlights("u64")
    }

    @Test fun enterPicksTheHighlightedOptionAndCloses() = runComposeUiTest {
        val log = Log()
        combo(log)
        focusField()
        keys(Key.DirectionDown, Key.DirectionDown, Key.Enter)
        assertEquals(listOf("u64"), log.changes)
        list().assertDoesNotExist()
        field().assertTextEquals("u64", includeEditableText = true)
        field().assertIsFocused()
    }

    @Test fun enterOnAClosedListIsLeftToTheParent() = runComposeUiTest {
        val log = Log()
        combo(log)
        focusField()
        keys(Key.Enter)
        assertTrue(log.changes.isEmpty())
        list().assertDoesNotExist()
    }

    @Test fun typingFiltersByAnyPartOfTheLabelIgnoringCaseAndOpens() = runComposeUiTest {
        combo()
        focusField()
        field().performTextReplacement("6")
        waitForIdle()
        list().assertExists()
        option("u16").assertExists()
        option("u64").assertExists()
        option("f64").assertExists()
        option("u32").assertDoesNotExist()
        field().performTextReplacement("UU")
        waitForIdle()
        option("uuid").assertExists()
        option("u16").assertDoesNotExist()
    }

    @Test fun typingHighlightsTheFirstEnabledMatchAndEnterPicksIt() = runComposeUiTest {
        val log = Log()
        combo(log)
        focusField()
        field().performTextReplacement("s")
        waitForIdle()
        field().highlights("string") // `sealed` also matches but is disabled
        keys(Key.Enter)
        assertEquals(listOf("string"), log.changes)
        field().assertTextEquals("string", includeEditableText = true)
    }

    @Test fun nothingMatchingShowsTheEmptyText() = runComposeUiTest {
        combo(emptyText = "No such type")
        focusField()
        field().performTextReplacement("zz")
        waitForIdle()
        onNode(hasText("No such type")).assertExists()
        keys(Key.Enter) // nothing to pick
        list().assertExists()
    }

    @Test fun escClosesAndPutsBackTheChosenLabelWithoutClearingTheValue() = runComposeUiTest {
        val log = Log()
        combo(log)
        focusField()
        field().performTextReplacement("by")
        waitForIdle()
        keys(Key.Escape)
        list().assertDoesNotExist()
        field().assertTextEquals("u32", includeEditableText = true)
        assertTrue(log.changes.isEmpty())
        assertTrue(Key.Escape !in log.parentKeys) // consumed while open
    }

    @Test fun escOnAClosedListIsLeftToTheParent() = runComposeUiTest {
        val log = Log()
        combo(log)
        focusField()
        keys(Key.Escape)
        assertTrue(Key.Escape in log.parentKeys)
        field().assertTextEquals("u32", includeEditableText = true)
    }

    @Test fun tabClosesDiscardsTypedTextAndMovesOn() = runComposeUiTest {
        val log = Log()
        combo(log)
        focusField()
        field().performTextReplacement("uu")
        waitForIdle()
        keys(Key.Tab)
        list().assertDoesNotExist()
        onNode(hasTestTag("next")).assertIsFocused()
        field().assertTextEquals("u32", includeEditableText = true)
        assertTrue(log.changes.isEmpty())
    }

    @Test fun clickingAnOptionPicksItAndADisabledOptionDoesNothing() = runComposeUiTest {
        val log = Log()
        combo(log)
        field().performClick()
        waitForIdle()
        field().performTextReplacement("e") // none, bytes, timestamp, sealed: all in view
        waitForIdle()
        option("sealed").performClick()
        waitForIdle()
        assertTrue(log.changes.isEmpty())
        list().assertExists()
        option("timestamp").performClick()
        waitForIdle()
        assertEquals(listOf("timestamp"), log.changes)
        list().assertDoesNotExist()
        field().assertIsFocused()
    }

    @Test fun clickOutsideClosesAndDiscardsTypedText() = runComposeUiTest {
        combo()
        focusField()
        field().performTextReplacement("u")
        waitForIdle()
        list().assertExists()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(700f, 500f)) }
        waitForIdle()
        list().assertDoesNotExist()
        field().assertTextEquals("u32", includeEditableText = true)
    }

    @Test fun clickingTheFieldWhileOpenKeepsTheListAndTheHighlight() = runComposeUiTest {
        combo()
        field().performClick()
        waitForIdle()
        keys(Key.DirectionDown)
        field().performClick()
        waitForIdle()
        list().assertExists()
        field().highlights("u64")
    }

    @Test fun aDisabledFieldDoesNotOpen() = runComposeUiTest {
        setBtContent { Combobox("Value type", types, defaultValue = "u32", enabled = false) }
        onNode(hasContentDescription("Value type")).performClick() // a disabled text field has no SetText action
        waitForIdle()
        list().assertDoesNotExist()
    }

    @Test fun placeholderShowsWhileNothingIsChosen() = runComposeUiTest {
        combo(default = null)
        onNode(hasText("Choose a type")).assertExists()
    }

    @Test fun controlledValueFollowsTheOwner() = runComposeUiTest {
        var value by mutableStateOf("u8")
        setBtContent { Combobox("Value type", types, value = value, onChange = { value = it }) }
        field().assertTextEquals("u8", includeEditableText = true)
        field().requestFocus()
        keys(Key.DirectionDown, Key.DirectionDown, Key.Enter)
        assertEquals("u16", value)
        field().assertTextEquals("u16", includeEditableText = true)
        value = "bool"
        waitForIdle()
        field().assertTextEquals("bool", includeEditableText = true)
    }

    @Test fun controlledOpenFollowsTheOwner() = runComposeUiTest {
        var open by mutableStateOf(true)
        val asked = mutableListOf<Boolean>()
        setBtContent { Box(Modifier.fillMaxSize()) { Combobox("Value type", types, defaultValue = "u32", open = open, onOpenChange = { asked += it }) } }
        list().assertExists()
        field().highlights("u32")
        field().requestFocus()
        keys(Key.Escape)
        assertEquals(listOf(false), asked)
        list().assertExists() // the owner keeps it open
        open = false
        waitForIdle()
        list().assertDoesNotExist()
    }

    @Test fun fieldExposesItsExpandedState() = runComposeUiTest {
        combo()
        field().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        field().performClick()
        waitForIdle()
        field().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
    }

    @Test fun openListGeometryFollowsTheReference() {
        val r = BtRenderer.render(400, dark = false, scale = 1) {
            Combobox("Value type", types, Modifier.width(320.dp), defaultValue = "u32", hint = "Type to filter", open = true)
        }
        fun boxes(cls: String) = r.boxes.filter { it.cls == cls }
        val box = boxes("bt-field-box").single()
        val list = boxes("bt-combo-list").single()
        // reference/captures.json Combobox-open: list 3px under the box, 320 × 240; rows 32 from 4px in; hint 16 high, 12px from the right
        assertEquals(box.y + box.h + 3f, list.y)
        assertEquals(box.x, list.x)
        assertEquals(320f, list.w)
        assertEquals(240f, list.h)
        val rows = boxes("bt-combo-option")
        assertEquals(list.y + 4f, rows.first().y)
        assertTrue(rows.all { it.h == 32f })
        val hint = boxes("bt-combo-hint").first()
        assertEquals(16f, hint.h)
        assertEquals(list.x + list.w - 12f, hint.x + hint.w, 0.5f)
        val input = boxes("bt-field-input").single()
        assertEquals(297f, input.w, 0.5f) // .bt-combo .bt-caret takes 2 + 7 + 12 px
    }
}
