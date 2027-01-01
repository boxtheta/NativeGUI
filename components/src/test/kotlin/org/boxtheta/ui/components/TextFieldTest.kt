package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isFocusable
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.boxtheta.ui.testkit.BtRenderer
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtColorTokens
import org.boxtheta.ui.theme.BtPlatform
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Image
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class TextFieldTest {
    private fun androidx.compose.ui.test.ComposeUiTest.input(tag: String) = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))

    /** The test host is headless (no system clipboard): an in-memory one. */
    private class MemoryClipboard : Clipboard {
        var entry: ClipEntry? = null
        override suspend fun getClipEntry(): ClipEntry? = entry
        override suspend fun setClipEntry(clipEntry: ClipEntry?) { entry = clipEntry }
    }

    private val shortcut = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft

    @Test fun typingEditsTheUncontrolledValueAndReportsEachChange() = runComposeUiTest {
        val changes = mutableListOf<String>()
        setBtContent { TextField("Target clock", Modifier.testTag("f"), defaultValue = "45", onChange = { changes += it }, unit = "MHz") }
        val f = input("f")
        f.assertTextEquals("45")
        f.performTextInputSelection(TextRange(2))
        f.performTextInput("0")
        f.assertTextEquals("450")
        assertEquals(listOf("450"), changes)
    }

    @Test fun controlledValueFollowsTheOwner() = runComposeUiTest {
        var value by mutableStateOf("100")
        val changes = mutableListOf<String>()
        setBtContent { TextField("Target clock", Modifier.testTag("f"), value = value, onChange = { changes += it }) }
        val f = input("f")
        f.performTextReplacement("250")
        waitForIdle()
        assertEquals(listOf("250"), changes)
        f.assertTextEquals("100") // the owner did not take the edit
        value = "250"
        waitForIdle()
        f.assertTextEquals("250")
    }

    // ---- the owner holds the selection ----

    @Test fun aFieldThatBeginsWithItsTextSelectedHasItReplacedByTyping() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue("old name", TextRange(0, 8)))
        setBtContent { TextField("Name", value, { value = it }, Modifier.testTag("f")) }
        input("f").performTextInput("n")
        waitForIdle()
        input("f").performTextInput("ew")
        waitForIdle()
        assertEquals(TextFieldValue("new", TextRange(3)), value)
        input("f").assertTextEquals("new")
        value = value.copy(selection = TextRange(0, 3)) // selected again by the owner
        waitForIdle()
        input("f").performTextInput("x")
        waitForIdle()
        assertEquals("x", value.text)
    }

    @Test fun aSelectionIsKeptWhenTheFocusComesAndLetGoWhenItLeaves() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue("old name", TextRange(0, 8)))
        setBtContent {
            Column {
                Button("Before", {}, Modifier.testTag("before"))
                TextField("Name", value, { value = it }, Modifier.testTag("f"))
                Button("After", {}, Modifier.testTag("after"))
            }
        }
        onNodeWithTag("before").requestFocus()
        onNodeWithTag("before").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        input("f").assertIsFocused()
        assertEquals(TextRange(0, 8), value.selection, "after Tab")
        input("f").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        onNodeWithTag("after").assertIsFocused()
        assertEquals(TextRange(8), value.selection, "after the focus has gone on")
        value = value.copy(selection = TextRange(0, 8))
        input("f").requestFocus()
        waitForIdle()
        assertEquals(TextRange(0, 8), value.selection, "after a request for the focus")
        input("f").performKeyInput { pressKey(Key.Backspace) }
        waitForIdle()
        assertEquals("", value.text, "one key deletes all that is selected")
    }

    @Test fun theOwnerOfTheSelectionHearsOfTheCaretAndDecidesWhatIsTaken() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue("450", TextRange(3)))
        val heard = mutableListOf<TextFieldValue>()
        setBtContent {
            TextField("Clock", value, { heard += it; if (it.text.all(Char::isDigit)) value = it }, Modifier.testTag("f"), unit = "MHz", error = "Too fast")
        }
        val f = input("f")
        f.requestFocus()
        f.performKeyInput { pressKey(Key.DirectionLeft) }
        waitForIdle()
        assertEquals(listOf(TextFieldValue("450", TextRange(2))), heard, "a move of the caret is reported")
        f.performTextInput("x")
        waitForIdle()
        f.assertTextEquals("450") // the owner did not take the edit
        f.performTextInput("1")
        waitForIdle()
        f.assertTextEquals("4510")
        f.assert(hasContentDescription("Clock, MHz")).assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Too fast"))
    }

    @Test fun enterSubmitsAFieldWhoseOwnerHoldsTheSelection() = runComposeUiTest {
        var value by mutableStateOf(TextFieldValue("Timeout", TextRange(0, 7)))
        val submitted = mutableListOf<String>()
        setBtContent { TextField("Name", value, { value = it }, Modifier.testTag("f"), onSubmit = { submitted += value.text }) }
        input("f").requestFocus()
        input("f").performKeyInput { pressKey(Key.Enter) }
        waitForIdle()
        assertEquals(listOf("Timeout"), submitted)
        assertEquals(TextFieldValue("Timeout", TextRange(0, 7)), value, "Enter does not replace what is selected")
    }

    @Test fun aStringFieldBeginsWithTheCaretBeforeItsText() = runComposeUiTest {
        var value by mutableStateOf("name")
        val changes = mutableListOf<String>()
        setBtContent {
            Column {
                TextField("Controlled", Modifier.testTag("c"), value = value, onChange = { value = it; changes += it })
                TextField("Uncontrolled", Modifier.testTag("u"), defaultValue = "name", onChange = { changes += it })
            }
        }
        for (f in listOf("c", "u")) {
            input(f).performTextInput("my ")
            waitForIdle()
            input(f).assertTextEquals("my name")
            input(f).performKeyInput { pressKey(Key.DirectionRight) } // the caret alone is not reported
        }
        waitForIdle()
        assertEquals(listOf("my name", "my name"), changes)
    }

    @Test fun selectionThenBackspaceDeletesTheSelectedText() = runComposeUiTest {
        setBtContent { TextField("Data width", Modifier.testTag("f"), defaultValue = "48", error = "Must be a power of two, 8 to 512.") }
        val f = input("f")
        f.performTextReplacement("64")
        f.assertTextEquals("64")
        f.performTextInputSelection(TextRange(0, 2))
        f.performKeyInput { pressKey(Key.Backspace) }
        f.assertTextEquals("")
    }

    @Test fun selectAllCopyAndPasteGoThroughTheClipboard() = runComposeUiTest {
        val clipboard = MemoryClipboard()
        setBtContent {
            CompositionLocalProvider(LocalClipboard provides clipboard) {
                Column {
                    TextField("Target clock", Modifier.testTag("src"), defaultValue = "450")
                    TextField("Copy", Modifier.testTag("dst"))
                }
            }
        }
        val src = input("src")
        val dst = input("dst")
        src.requestFocus()
        src.performKeyInput { withKeyDown(shortcut) { pressKey(Key.A) } }
        src.performKeyInput { withKeyDown(shortcut) { pressKey(Key.C) } }
        waitForIdle()
        assertNotNull(clipboard.entry, "⌘C put the selection on the clipboard")
        dst.requestFocus()
        dst.performKeyInput { withKeyDown(shortcut) { pressKey(Key.V) } }
        waitForIdle()
        dst.assertTextEquals("450")
    }

    /** The field is Compose's, which compares the modifiers as a whole. With Alt it is another key, as AltGr gives it on Windows. */
    @Test fun altWithTheShortcutKeyIsNoShortcut() = runComposeUiTest {
        val clipboard = MemoryClipboard()
        setBtContent {
            CompositionLocalProvider(LocalClipboard provides clipboard) { TextField("Target clock", Modifier.testTag("f"), defaultValue = "450") }
        }
        val f = input("f")
        f.requestFocus()
        f.performTextInputSelection(TextRange(0, 3))
        for (key in listOf(Key.C, Key.X)) {
            f.performKeyInput { withKeyDown(shortcut) { withKeyDown(Key.AltLeft) { pressKey(key) } } }
            waitForIdle()
            f.assertTextEquals("450")
            assertNull(clipboard.entry)
        }
    }

    @Test fun errorIsExposedAndShownWithItsPrefix() = runComposeUiTest {
        setBtContent { TextField("Data width", Modifier.testTag("f"), defaultValue = "48", unit = "bit", hint = "8 to 512.", error = "Must be a power of two, 8 to 512.") }
        val f = input("f")
        f.assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Must be a power of two, 8 to 512."))
        f.assert(hasContentDescription("Data width, bit"))
        onNode(androidx.compose.ui.test.hasText("■ Must be a power of two, 8 to 512.")).assertExists()
        onNode(androidx.compose.ui.test.hasText("8 to 512.")).assertExists()
    }

    @Test fun placeholderShowsOnlyWhileEmpty() = runComposeUiTest {
        setBtContent { TextField("Top module", Modifier.testTag("f"), placeholder = "dma_core") }
        val placeholder = onNode(androidx.compose.ui.test.hasText("dma_core") and !hasSetTextAction(), useUnmergedTree = true)
        placeholder.assertExists()
        input("f").performTextInput("x")
        waitForIdle()
        placeholder.assertDoesNotExist()
    }

    @Test fun disabledFieldIsSkippedByTabAndTakesNoInput() = runComposeUiTest {
        setBtContent {
            Row {
                TextField("First", Modifier.testTag("first"))
                TextField("Locked", Modifier.testTag("locked"), defaultValue = "450", enabled = false)
                TextField("Last", Modifier.testTag("last"))
            }
        }
        input("locked").assertIsNotEnabled().assert(!hasSetTextAction())
        input("first").requestFocus()
        input("first").performKeyInput { pressKey(Key.Tab) }
        waitForIdle()
        input("last").assertIsFocused()
    }

    @Test fun readOnlyKeepsItsValue() = runComposeUiTest {
        setBtContent { TextField("Part", Modifier.testTag("f"), defaultValue = "xcku5p", readOnly = true) }
        val f = input("f")
        f.assert(isFocusable())
        f.requestFocus()
        f.performKeyInput { pressKey(Key.Backspace) }
        waitForIdle()
        f.assertTextEquals("xcku5p")
    }

    @Test fun geometryFollowsTheReference() {
        val r = BtRenderer.render(600, dark = true, scale = 1) {
            TextField("Target clock", defaultValue = "450", unit = "MHz", hint = "Between 100 and 600 MHz.")
        }
        fun box(cls: String) = r.boxes.single { it.cls == cls }
        // reference/captures.json TextField: field 248.41 × 82, input 198 × 34 at +1/+1, unit 48.41 × 34
        assertEquals(82f, box("bt-field").h)
        assertTrue(box("bt-field").w in 248f..250f, "field width ${box("bt-field").w}")
        assertEquals(198f, box("bt-field-input").w)
        assertEquals(34f, box("bt-field-input").h)
        assertEquals(34f, box("bt-field-unit").h)
        assertEquals(22f, box("bt-field-box").y)

        // The unit's border-left is one crisp `line` pixel column at 1x, then `surface-sunken`.
        val bmp = Bitmap.makeFromImage(Image.makeFromEncoded(r.png))
        val unit = box("bt-field-unit")
        val y = (unit.y + unit.h / 2).toInt()
        val x = unit.x.toInt()
        val dark = BtColorTokens.dark
        assertEquals(argb(dark.line), bmp.getColor(x, y), "divider column")
        assertEquals(argb(dark.surfaceSunken), bmp.getColor(x - 1, y), "left of the divider")
        assertEquals(argb(dark.surfaceSunken), bmp.getColor(x + 1, y), "right of the divider")

        // The value's ink starts 14px inside the box, as in the reference (1px border + 12px padding + 1px).
        val fieldBox = box("bt-field-box")
        val ground = argb(dark.surfaceSunken)
        val inkX = (fieldBox.x.toInt() + 2 until x).first { cx -> (0 until 34).any { dy -> bmp.getColor(cx, fieldBox.y.toInt() + 1 + dy) != ground } }
        // The first column with ink depends on the platform's glyph rasteriser: 14 on macOS and Linux, 15 on
        // Windows, where the first antialiased column of the glyph is left empty. The layout is the same.
        val inset = inkX - fieldBox.x.toInt()
        assertTrue(inset in 14..15, "value text inset $inset")
    }

    private fun argb(c: androidx.compose.ui.graphics.Color): Int = c.toArgb()
}
