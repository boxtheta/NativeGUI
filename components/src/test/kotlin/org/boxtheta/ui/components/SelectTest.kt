package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalTestApi::class)
class SelectTest {
    private val families = listOf(
        SelectOption("a7", "Artix-7"),
        SelectOption("ku", "Kintex UltraScale+", hint = "16 nm"),
        SelectOption("agx", "Agilex 7"),
        SelectOption("versal", "Versal Premium", enabled = false),
        SelectOption("ecp5", "ECP5"),
        SelectOption("pf", "PolarFire"),
    )

    /** Twelve grades for paging (PageUp/PageDown move 7 rows), the 4th disabled. */
    private val grades = (1..12).map { SelectOption("g$it", "Grade $it", enabled = it != 4) }

    private class Log { val changes = mutableListOf<String>() }

    private fun ComposeUiTest.family(log: Log = Log(), options: List<SelectOption> = families, default: String = "ku") {
        setBtContent {
            Column {
                Select("Target family", options, Modifier.testTag("sel"), defaultValue = default, onChange = { log.changes += it })
                Button("Next", {}, Modifier.testTag("next"))
            }
        }
    }

    private fun ComposeUiTest.field() = onNode(hasClickAction() and hasAnyAncestor(hasTestTag("sel")))
    private fun ComposeUiTest.list() = onNode(hasContentDescription("Target family options"))
    private fun SemanticsNodeInteraction.shows(label: String) = assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, label))
    private fun ComposeUiTest.keys(a: Key, b: Key? = null, c: Key? = null) {
        field().performKeyInput { listOfNotNull(a, b, c).forEach { pressKey(it) } }
        waitForIdle()
    }

    private fun ComposeUiTest.focused() {
        field().requestFocus()
        field().assertIsFocused()
    }

    @Test fun arrowDownOpensOnTheCurrentOptionThenMovesSkippingDisabledAndEnterPicks() = runComposeUiTest {
        val log = Log()
        family(log)
        focused()
        keys(Key.DirectionDown) // opens on Kintex
        list().assertExists()
        field().shows("Kintex UltraScale+")
        keys(Key.DirectionDown, Key.DirectionDown) // Agilex 7, then over the disabled Versal to ECP5
        keys(Key.Enter)
        list().assertDoesNotExist()
        field().shows("ECP5")
        field().assertIsFocused()
        assertEquals(listOf("ecp5"), log.changes)
    }

    @Test fun arrowUpOpensAndMovesUp() = runComposeUiTest {
        family()
        focused()
        keys(Key.DirectionUp, Key.DirectionUp, Key.Enter)
        field().shows("Artix-7")
    }

    @Test fun homeAndEndGoToTheFirstAndLastEnabledOption() = runComposeUiTest {
        family(options = families + SelectOption("off", "Spartan-3", enabled = false))
        focused()
        keys(Key.Enter, Key.MoveEnd, Key.Enter)
        field().shows("PolarFire") // the last option is disabled
        keys(Key.Enter, Key.MoveHome, Key.Enter)
        field().shows("Artix-7")
    }

    @Test fun pageDownAndPageUpMoveSevenEnabledOptionsAndStopAtTheEnds() = runComposeUiTest {
        family(options = grades, default = "g1")
        focused()
        keys(Key.Enter, Key.PageDown, Key.Enter)
        field().shows("Grade 9") // 2, 3, 5, 6, 7, 8, 9: seven enabled options, the disabled 4 skipped
        keys(Key.Enter, Key.PageDown, Key.Enter)
        field().shows("Grade 12") // stops at the end
        keys(Key.Enter, Key.PageUp, Key.Enter)
        field().shows("Grade 5") // 11, 10, 9, 8, 7, 6, 5
        keys(Key.Enter, Key.PageUp, Key.Enter)
        field().shows("Grade 1")
    }

    @Test fun spaceOpensAndPicks() = runComposeUiTest {
        val log = Log()
        family(log)
        focused()
        keys(Key.Spacebar)
        list().assertExists()
        keys(Key.DirectionUp, Key.Spacebar)
        list().assertDoesNotExist()
        field().shows("Artix-7")
        assertEquals(listOf("a7"), log.changes)
    }

    @Test fun escapeClosesWithoutAChange() = runComposeUiTest {
        val log = Log()
        family(log)
        focused()
        keys(Key.Spacebar, Key.DirectionDown, Key.Escape)
        list().assertDoesNotExist()
        field().shows("Kintex UltraScale+")
        field().assertIsFocused()
        assertEquals(emptyList(), log.changes)
    }

    @Test fun tabClosesWithoutAChangeAndMovesOn() = runComposeUiTest {
        val log = Log()
        family(log)
        focused()
        keys(Key.DirectionDown, Key.DirectionDown, Key.Tab)
        list().assertDoesNotExist()
        onNode(hasTestTag("next")).assertIsFocused()
        field().shows("Kintex UltraScale+")
        assertEquals(emptyList(), log.changes)
    }

    @Test fun typeAheadMovesInTheOpenListAndSkipsDisabledOptions() = runComposeUiTest {
        family()
        focused()
        keys(Key.DirectionDown, Key.E, Key.Enter)
        field().shows("ECP5")
        keys(Key.DirectionDown, Key.V, Key.Enter)
        field().shows("ECP5") // "Versal Premium" is disabled: no match, nothing moves
        keys(Key.DirectionDown, Key.P, Key.Enter)
        field().shows("PolarFire")
    }

    @Test fun typeAheadOnTheClosedFieldPicksDirectly() = runComposeUiTest {
        val log = Log()
        family(log)
        focused()
        keys(Key.A)
        list().assertDoesNotExist()
        field().shows("Agilex 7") // one character searches from the option after the current one (Kintex)
        mainClock.advanceTimeBy(600) // the typed query resets after 500 ms
        keys(Key.A)
        field().shows("Artix-7") // the next "a…", wrapping
        assertEquals(listOf("agx", "a7"), log.changes)
    }

    @Test fun clickOpensClickingAnOptionPicksAndClickingTheFieldAgainCloses() = runComposeUiTest {
        val log = Log()
        family(log)
        field().performClick()
        waitForIdle()
        list().assertExists()
        onNode(hasText("16 nm")).assertExists() // the option's hint shows in the list
        onNode(hasText("Versal Premium")).performClick() // disabled: nothing happens
        waitForIdle()
        list().assertExists()
        onNode(hasText("Agilex 7")).performClick()
        waitForIdle()
        list().assertDoesNotExist()
        field().shows("Agilex 7")
        assertEquals(listOf("agx"), log.changes)
        field().performClick()
        waitForIdle()
        list().assertExists()
        field().performClick()
        waitForIdle()
        list().assertDoesNotExist()
    }

    @Test fun clickOutsideCloses() = runComposeUiTest {
        setBtContent {
            Box(Modifier.fillMaxSize()) { Select("Target family", families, Modifier.testTag("sel"), defaultValue = "ku") }
        }
        field().performClick()
        waitForIdle()
        list().assertExists()
        onAllNodes(isRoot()).onFirst().performMouseInput { click(Offset(700f, 500f)) }
        waitForIdle()
        list().assertDoesNotExist()
    }

    @Test fun controlledValueFollowsTheOwner() = runComposeUiTest {
        var value by mutableStateOf("a7")
        val changes = mutableListOf<String>()
        setBtContent { Select("Target family", families, Modifier.testTag("sel"), value = value, onChange = { changes += it }) }
        focused()
        keys(Key.DirectionDown, Key.DirectionDown, Key.Enter)
        assertEquals(listOf("ku"), changes)
        field().shows("Artix-7") // the owner did not take it
        value = "pf"
        waitForIdle()
        field().shows("PolarFire")
    }

    @Test fun placeholderShowsWhenNoOptionMatches() = runComposeUiTest {
        setBtContent { Select("Speed grade", listOf("-1", "-2", "-3"), Modifier.testTag("sel"), defaultValue = "", placeholder = "Select…", error = "Choose a speed grade.") }
        field().shows("Select…")
        field().assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Choose a speed grade."))
        onNode(hasText("■ Choose a speed grade.")).assertExists()
    }

    @Test fun exposesRoleAndExpandedState() = runComposeUiTest {
        family()
        field().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.DropdownList))
        field().assert(hasContentDescription("Target family"))
        field().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Expand))
        focused()
        keys(Key.DirectionDown)
        field().assert(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse))
        field().assert(SemanticsMatcher.keyNotDefined(SemanticsActions.Expand))
    }

    @Test fun disabledSelectIsSkippedByTabAndDoesNotOpen() = runComposeUiTest {
        setBtContent {
            Column {
                Button("First", {}, Modifier.testTag("first"))
                Select("Target family", families, Modifier.testTag("sel"), enabled = false)
                Button("Last", {}, Modifier.testTag("last"))
            }
        }
        field().assertIsNotEnabled().assert(!isFocusable())
        onNode(hasTestTag("first")).requestFocus()
        onNode(hasTestTag("first")).performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNode(hasTestTag("last")).assertIsFocused()
        field().performClick()
        waitForIdle()
        list().assertDoesNotExist()
    }
}
