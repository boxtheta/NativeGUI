package org.boxtheta.ui.editors

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Go to and Find opened again: the old text is selected, so typing replaces it. */
@OptIn(ExperimentalTestApi::class)
class HexSearchFieldTest {
    private fun ComposeUiTest.field() = onNode(isFocused() and hasSetTextAction())

    private fun ComposeUiTest.selected() = field().fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

    private fun goToAgain(toolbar: Boolean) = runComposeUiTest {
        val h = HexHost(ByteArray(100) { it.toByte() })
        showHex(h, toolbar = toolbar)
        focusHex()
        key(Key.G, primaryKey)
        typeInto("10")
        key(Key.Enter)
        assertEquals(10, h.view.cursor)
        hexBody().assertIsFocused()
        key(Key.G, primaryKey)
        field().assertTextEquals("10")
        typeInto("2")
        typeInto("0") // the second key goes after the first: only the old text was selected
        field().assertTextEquals("20")
        key(Key.Enter)
        assertEquals(20, h.view.cursor)
    }

    private fun findAgain(toolbar: Boolean) = runComposeUiTest {
        val h = HexHost("..xy..zw".toByteArray())
        showHex(h, toolbar = toolbar)
        focusHex()
        key(Key.F, primaryKey)
        typeInto("xy")
        key(Key.Enter)
        assertEquals(2..3, h.view.selection)
        key(Key.Escape)
        hexBody().assertIsFocused()
        key(Key.F, primaryKey)
        field().assertTextEquals("xy")
        typeInto("z")
        typeInto("w")
        field().assertTextEquals("zw")
        key(Key.Enter)
        assertEquals(6..7, h.view.selection)
    }

    @Test fun goToAgainReplacesTheOldTextInTheToolbar() = goToAgain(toolbar = true)
    @Test fun goToAgainReplacesTheOldTextInTheSearchBar() = goToAgain(toolbar = false)
    @Test fun findAgainReplacesTheOldTextInTheToolbar() = findAgain(toolbar = true)
    @Test fun findAgainReplacesTheOldTextInTheSearchBar() = findAgain(toolbar = false)

    @Test fun aTextTheApplicationOpensWithIsSelected() = runComposeUiTest {
        val h = HexHost(ByteArray(100) { it.toByte() })
        showHex(h)
        h.view.openGoTo("0x40")
        waitForIdle()
        field().assertTextEquals("0x40")
        assertEquals(TextRange(0, 4), selected())
        h.view.gotoText = "7" // set while the field has focus: it follows
        waitForIdle()
        field().assertTextEquals("7")
        key(Key.Enter)
        assertEquals(7, h.view.cursor)
    }

    @Test fun leavingTheFieldKeepsATextTheApplicationHasJustSet() = runComposeUiTest {
        val h = HexHost(ByteArray(100) { it.toByte() })
        showHex(h)
        h.view.openGoTo("10")
        waitForIdle()
        assertEquals(TextRange(0, 2), selected())
        val focusBody = hexBody().fetchSemanticsNode().config[SemanticsActions.RequestFocus].action!!
        runOnUiThread { // in one turn: the field still has the old text when it loses focus and reports its selection
            h.view.gotoText = ""
            focusBody()
        }
        waitForIdle()
        hexBody().assertIsFocused()
        assertEquals("", h.view.gotoText)
    }

    @Test fun aSelectionCutToAShorterTextStaysCut() = runComposeUiTest {
        val h = HexHost(ByteArray(100) { it.toByte() })
        showHex(h)
        h.view.openGoTo("0x4000")
        waitForIdle()
        assertEquals(TextRange(0, 6), selected())
        h.view.gotoText = "7"
        waitForIdle()
        assertEquals(TextRange(0, 1), selected())
        h.view.gotoText = "0x1234"
        waitForIdle()
        assertEquals(TextRange(0, 1), selected())
    }

    @Test fun aClickIntoTheFieldDoesNotSelectItsText() = runComposeUiTest {
        val h = HexHost(ByteArray(100) { it.toByte() })
        showHex(h)
        h.view.openGoTo("10", focus = false)
        waitForIdle()
        onNode(hasContentDescription("Go to offset") and hasSetTextAction()).performClick()
        waitForIdle()
        assertTrue(selected().collapsed)
    }

    @Test fun selectingTheTextAgainKeepsTheErrorAndTypingClearsIt() = runComposeUiTest {
        val h = HexHost(ByteArray(100) { it.toByte() })
        showHex(h)
        focusHex()
        key(Key.G, primaryKey)
        typeInto("0x1000")
        key(Key.Enter)
        assertNotNull(h.view.gotoError)
        focusHex()
        assertNotNull(h.view.gotoError, "leaving the field only moves its selection")
        key(Key.G, primaryKey)
        assertEquals(TextRange(0, 6), selected())
        assertNotNull(h.view.gotoError)
        typeInto("5")
        assertEquals(null, h.view.gotoError)
    }
}
