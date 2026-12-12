package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.boxtheta.ui.components.KeyboardAction.Backspace
import org.boxtheta.ui.components.KeyboardAction.Clear
import org.boxtheta.ui.components.KeyboardAction.Enter
import org.boxtheta.ui.components.KeyboardAction.Insert
import org.boxtheta.ui.components.KeyboardAction.MoveCaret
import org.boxtheta.ui.components.KeyboardAction.ToggleMask
import org.boxtheta.ui.testkit.setBtContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class OnScreenKeyboardTest {
    private fun ComposeUiTest.key(name: String) = onNode(hasContentDescription(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    private fun ComposeUiTest.tap(vararg names: String) = names.forEach { key(it).performTouchInput { click() } }
    private fun ComposeUiTest.panelInput() = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasContentDescription("Setpoint"))
    private fun ComposeUiTest.fieldInput(tag: String) = onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(hasTestTag(tag)))
    private fun SemanticsNodeInteraction.text() = fetchSemanticsNode().config[SemanticsProperties.EditableText].text

    // --- Keys, through the callback form -------------------------------------------------------------------------

    @Test fun numericKeysReportTheirActionOnPressDown() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { NumericKeypad(onKey = { actions += it }) }
        key("7").performTouchInput { down(center) }
        assertEquals(listOf<KeyboardAction>(Insert("7")), actions, "acts on press-down, before release")
        key("7").performTouchInput { up() }
        assertEquals(1, actions.size, "release adds nothing")
        tap("Backspace", "Clear", "Exponent e", "Minus", "Plus", "Decimal point", "0")
        assertEquals(listOf(Insert("7"), Backspace, Clear, Insert("e"), Insert("-"), Insert("+"), Insert("."), Insert("0")), actions)
    }

    @Test fun textKeysReportEveryKindOfAction() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }, masked = true) }
        tap("q", "Space", "Caret left", "Caret right", "Backspace", "Enter", "Show password")
        assertEquals(listOf(Insert("q"), Insert(" "), MoveCaret(-1), MoveCaret(1), Backspace, Enter, ToggleMask), actions)
    }

    @Test fun keysAreButtonsForAssistiveTechnologyAndNotFocusable() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }) }
        key("a").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Focused))
        key("a").assert(SemanticsMatcher.keyNotDefined(SemanticsActions.RequestFocus))
        key("a").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(listOf<KeyboardAction>(Insert("a")), actions)
    }

    @Test fun shiftIsOneShot() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }) }
        tap("Shift")
        key("Shift").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, OnScreenKeyboardSpec.SHIFT_ON))
        tap("Q") // the label (and name) is upper case while Shift is on
        tap("w")
        assertEquals(listOf<KeyboardAction>(Insert("Q"), Insert("w")), actions)
        key("Shift").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test fun doubleTapOnShiftLocksIt() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }) }
        tap("Shift", "Shift")
        key("Shift").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, OnScreenKeyboardSpec.SHIFT_LOCKED))
        tap("Q", "W")
        tap("Shift")
        tap("e")
        assertEquals(listOf<KeyboardAction>(Insert("Q"), Insert("W"), Insert("e")), actions)
    }

    @Test fun twoSlowShiftTapsDoNotLock() = runComposeUiTest {
        setBtContent { TextKeyboard(onKey = {}) }
        tap("Shift")
        mainClock.advanceTimeBy(OnScreenKeyboardSpec.DOUBLE_TAP_MS + 200)
        tap("Shift")
        key("Shift").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.StateDescription))
    }

    @Test fun longPressOnShiftLocksIt() = runComposeUiTest {
        mainClock.autoAdvance = false
        setBtContent { TextKeyboard(onKey = {}) }
        key("Shift").performTouchInput { down(center) }
        mainClock.advanceTimeBy(OnScreenKeyboardSpec.LONG_PRESS_MS + 50)
        key("Shift").performTouchInput { up() }
        mainClock.advanceTimeByFrame()
        key("Shift").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, OnScreenKeyboardSpec.SHIFT_LOCKED))
    }

    @Test fun theSymbolsLayerAndBack() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }) }
        tap("Shift", "Numbers and symbols")
        tap("1", "@")
        tap("Letters", "a")
        assertEquals(listOf<KeyboardAction>(Insert("1"), Insert("@"), Insert("a")), actions, "a layer switch turns Shift off")
    }

    @Test fun backspaceAndArrowsRepeatWhileHeldOnTheVirtualClock() = runComposeUiTest {
        mainClock.autoAdvance = false
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }) }
        key("Backspace").performTouchInput { down(center) }
        mainClock.advanceTimeBy(OnScreenKeyboardSpec.REPEAT_DELAY_MS - 20)
        assertEquals(1, actions.size, "no repeat before the delay")
        mainClock.advanceTimeBy(20 + 4 * OnScreenKeyboardSpec.REPEAT_INTERVAL_MS + 10)
        assertEquals(6, actions.size, "press, first repeat at the delay, then one per interval: $actions")
        key("Backspace").performTouchInput { up() }
        mainClock.advanceTimeBy(1000)
        assertEquals(6, actions.size, "stops on release")
        assertTrue(actions.all { it == Backspace })

        actions.clear()
        key("Caret left").performTouchInput { down(center) }
        mainClock.advanceTimeBy(OnScreenKeyboardSpec.REPEAT_DELAY_MS + OnScreenKeyboardSpec.REPEAT_INTERVAL_MS + 10)
        key("Caret left").performTouchInput { up() }
        assertEquals(List<KeyboardAction>(3) { MoveCaret(-1) }, actions)

        actions.clear()
        key("q").performTouchInput { down(center) }
        mainClock.advanceTimeBy(2000)
        key("q").performTouchInput { up() }
        assertEquals(listOf<KeyboardAction>(Insert("q")), actions, "letters do not repeat")
    }

    @Test fun aSecondFingerOnAnotherKeyRegistersWhileTheFirstIsDown() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }) }
        key("q").performTouchInput { down(0, center) }
        key("w").performTouchInput { down(1, center) }
        key("e").performTouchInput { down(2, center) }
        assertEquals(listOf<KeyboardAction>(Insert("q"), Insert("w"), Insert("e")), actions)
        key("q").performTouchInput { up(0) }
        key("w").performTouchInput { up(1) }
        key("e").performTouchInput { up(2) }
        tap("r")
        assertEquals(4, actions.size)
    }

    @Test fun aDisabledKeyboardReportsNothing() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { NumericKeypad(onKey = { actions += it }, enabled = false) }
        tap("7")
        key("7").assertIsNotEnabled()
        assertTrue(actions.isEmpty())
    }

    // --- Layouts and the edit ------------------------------------------------------------------------------------

    @Test fun layoutsAreData() {
        val integer = KeyboardLayouts.Integer.layers.single().rows.flatten().map { it.name }
        assertFalse("Exponent e" in integer || "Decimal point" in integer || "Plus" in integer, "the integer pad has no e, . or +")
        assertEquals(listOf("7", "8", "9", "Backspace"), KeyboardLayouts.Numeric.layers.single().rows[0].map { it.label })
        assertEquals("z", KeyboardLayouts.Qwertz.layer(KeyboardLayouts.LETTERS).rows[0][5].label)
        assertEquals("y", KeyboardLayouts.Qwerty.layer(KeyboardLayouts.LETTERS).rows[0][5].label)
        for (layout in listOf(KeyboardLayouts.Qwerty, KeyboardLayouts.Qwertz)) {
            for (layer in layout.layers) {
                val last = layer.rows.last().last()
                assertEquals(KeyboardKey("Show", KeyboardKeyKind.ToggleMask("Hide", "Hide password"), 1.25f, "Show password"), last, "${layout.name} ${layer.name}")
                assertTrue(layer.rows.flatten().none { it.label == "Hide" }, "no key hides the keyboard")
            }
        }
        val hex = KeyboardLayout("Hex", listOf(KeyboardLayer("hex", listOf("0123".map { KeyboardKey(it.toString()) }, "ABCDEF".map { KeyboardKey(it.toString()) }))))
        assertEquals(10, hex.layers.single().rows.flatten().size)
    }

    @Test fun theEditFollowsTextFieldRules() {
        val v = TextFieldValue("abcd", TextRange(1, 3))
        assertEquals(TextFieldValue("aXd", TextRange(2)), v.applyKeyboardAction(Insert("X")), "insert replaces the selection")
        assertEquals(TextFieldValue("ad", TextRange(1)), v.applyKeyboardAction(Backspace), "backspace deletes the selection")
        assertEquals(TextRange(1), v.applyKeyboardAction(MoveCaret(-1)).selection, "left collapses to the start")
        assertEquals(TextRange(3), v.applyKeyboardAction(MoveCaret(1)).selection, "right collapses to the end")
        val caret = TextFieldValue("abcd", TextRange(2))
        assertEquals(TextFieldValue("acd", TextRange(1)), caret.applyKeyboardAction(Backspace))
        assertEquals(TextRange(0), caret.applyKeyboardAction(MoveCaret(-5)).selection, "the caret stops at the start")
        assertEquals(TextRange(4), caret.applyKeyboardAction(MoveCaret(9)).selection, "and at the end")
        assertEquals(TextFieldValue(""), caret.applyKeyboardAction(Clear))
        assertEquals(caret, caret.applyKeyboardAction(Enter))
        assertEquals(caret, caret.applyKeyboardAction(ToggleMask))
        assertEquals(TextFieldValue("abXcd", TextRange(3)), caret.applyKeyboardAction(Insert("XYZ"), maxLength = 5), "cut to maxLength")
        assertEquals(caret, caret.applyKeyboardAction(Insert("X"), maxLength = 4), "full: nothing typed")
        val emoji = TextFieldValue("a😀", TextRange(3))
        assertEquals(TextFieldValue("a", TextRange(1)), emoji.applyKeyboardAction(Backspace), "a surrogate pair is one character")
    }

    @Test fun numbersAreCheckedWithScientificNotation() {
        val o = NumericEntryOptions(min = -1e7, max = 1e7)
        assertEquals(NumericCheck.Valid(0.0012), checkNumber("1.2e-3", o))
        assertEquals(NumericCheck.Valid(-4e6), checkNumber("-4E+6", o))
        assertIs<NumericCheck.Invalid>(checkNumber("1.2e", o))
        assertIs<NumericCheck.Invalid>(checkNumber("--1", o))
        assertIs<NumericCheck.Invalid>(checkNumber("2e7", o))
        assertEquals(NumericCheck.Valid(null), checkNumber("", o))
        assertIs<NumericCheck.Invalid>(checkNumber("", o.copy(required = true)))
        assertIs<NumericCheck.Invalid>(checkNumber("0.125", NumericEntryOptions(decimals = 2)))
        assertEquals(NumericCheck.Valid(0.25), checkNumber("0.25", NumericEntryOptions(decimals = 2)))
        assertEquals(NumericCheck.Valid(3.5), checkNumber("3.5", NumericEntryOptions(min = 0.5, step = 1.0)))
        assertIs<NumericCheck.Invalid>(checkNumber("3", NumericEntryOptions(min = 0.5, step = 1.0)))
    }

    // --- Editor panels -------------------------------------------------------------------------------------------

    @Test fun numericPanelReplacesTheSelectedValueAndConfirms() = runComposeUiTest {
        var confirmed: Double? = -1.0
        setBtContent { NumericKeypadPanel(0.0, onConfirm = { confirmed = it }, onCancel = {}, title = "Setpoint", autoFocus = true) }
        panelInput().assertTextEquals("0")
        panelInput().assertIsFocused()
        tap("1", "Decimal point", "2", "Exponent e", "Minus", "3")
        panelInput().assertTextEquals("1.2e-3")
        panelInput().assertIsFocused() // keys never take focus
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_VALUE)).performClick()
        assertEquals(0.0012, confirmed)
    }

    @Test fun numericPanelFlagsAnInvalidValueAndBlocksConfirm() = runComposeUiTest {
        var confirmed: Double? = null
        setBtContent {
            NumericKeypadPanel(10.0, onConfirm = { confirmed = it }, onCancel = {}, title = "Setpoint", options = NumericEntryOptions(min = 0.0, max = 50.0, unit = "V"), autoFocus = true)
        }
        onNode(hasText("From 0 to 50 V")).assertExists()
        tap("6", "0")
        panelInput().assertTextEquals("60")
        onNode(hasText("At most 50 V.", substring = true)).assertExists()
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_VALUE)).assertIsNotEnabled()
        panelInput().performKeyInput { pressKey(Key.Enter) }
        assertNull(confirmed, "Enter does not confirm an invalid value")
        tap("Backspace")
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_VALUE)).assertIsEnabled()
        panelInput().performKeyInput { pressKey(Key.Enter) }
        assertEquals(6.0, confirmed)
    }

    @Test fun numericPanelTakesAHardwareKeyboardAndFiltersIt() = runComposeUiTest {
        setBtContent { NumericKeypadPanel(5.0, onConfirm = {}, onCancel = {}, title = "Setpoint", autoFocus = true) }
        panelInput().performTextInput("4x2")
        panelInput().assertTextEquals("5") // the whole edit is refused: it holds a letter a number cannot
        panelInput().performTextInput("42")
        panelInput().assertTextEquals("42")
    }

    @Test fun cancelAndEscCancel() = runComposeUiTest {
        var cancels = 0
        var confirms = 0
        setBtContent { TextKeyboardPanel("abc", onConfirm = { confirms++ }, onCancel = { cancels++ }, title = "Setpoint", autoFocus = true) }
        onNode(hasText(OnScreenKeyboardPanelSpec.CANCEL)).performClick()
        panelInput().performKeyInput { pressKey(Key.Escape) }
        assertEquals(2, cancels)
        assertEquals(0, confirms)
    }

    @Test fun textPanelCaretSelectionAndEnter() = runComposeUiTest {
        var confirmed: String? = null
        setBtContent { TextKeyboardPanel("abc", onConfirm = { confirmed = it }, onCancel = {}, title = "Setpoint", autoFocus = true) }
        tap("x") // replaces the selected value
        tap("Caret left", "y", "Caret right", "z")
        panelInput().assertTextEquals("yxz")
        tap("Caret left", "Backspace")
        panelInput().assertTextEquals("yz")
        panelInput().assertIsFocused()
        tap("Enter")
        assertEquals("yz", confirmed)
    }

    // --- Passwords: Show / Hide and the brief reveal ------------------------------------------------------------

    /** What the input box draws (the visual text: bullets where masked). */
    private fun ComposeUiTest.drawn() = panelInput().text()

    private fun ComposeUiTest.real() = panelInput().fetchSemanticsNode().config[SemanticsProperties.InputText].text

    private fun ComposeUiTest.isMasked() = panelInput().fetchSemanticsNode().config.contains(SemanticsProperties.Password)

    /** Taps keys with the clock stopped, one frame after each so the panel recomposes. */
    private fun ComposeUiTest.press(vararg names: String) = names.forEach {
        key(it).performTouchInput { click() }
        mainClock.advanceTimeByFrame()
    }

    private fun ComposeUiTest.passwordPanel(
        value: String = "",
        options: TextEntryOptions = TextEntryOptions(password = true),
        autoFocus: Boolean = false,
        onConfirm: (String) -> Unit = {},
        onCancel: () -> Unit = {},
    ) {
        mainClock.autoAdvance = false
        setBtContent { TextKeyboardPanel(value, onConfirm = onConfirm, onCancel = onCancel, title = "Setpoint", options = options, autoFocus = autoFocus) }
        mainClock.advanceTimeByFrame()
    }

    @Test fun showAndHideToggleTheMasking() = runComposeUiTest {
        var confirmed: String? = null
        setBtContent { TextKeyboardPanel("abc", onConfirm = { confirmed = it }, onCancel = {}, title = "Setpoint", options = TextEntryOptions(password = true)) }
        assertTrue(isMasked())
        assertEquals("•••", drawn())
        key("Show password").assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        key("Hide password").assertDoesNotExist()
        tap("Show password")
        assertEquals("abc", drawn()) // (Compose keeps the Password semantics from the first composition)
        key("Hide password").assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.On))
        key("Show password").assertDoesNotExist()
        tap("Hide password")
        assertTrue(isMasked())
        assertEquals("•••", drawn())
        key("Show password").assert(SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, ToggleableState.Off))
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_TEXT)).performClick()
        assertEquals("abc", confirmed, "Show / Hide does not edit or cancel")
    }

    @Test fun aPasswordStartsMaskedEachTimeThePanelOpens() = runComposeUiTest {
        var open by mutableStateOf(true)
        setBtContent { if (open) TextKeyboardPanel("abc", onConfirm = {}, onCancel = {}, title = "Setpoint", options = TextEntryOptions(password = true)) }
        tap("Show password")
        assertEquals("abc", drawn())
        open = false
        waitForIdle()
        open = true
        waitForIdle()
        assertTrue(isMasked())
        assertEquals("•••", drawn())
        key("Show password").assertExists()
    }

    @Test fun withoutAPasswordThereIsNoShowKeyAndSpaceTakesItsRoom() = runComposeUiTest {
        var password by mutableStateOf(false)
        setBtContent { TextKeyboardPanel("abc", onConfirm = {}, onCancel = {}, title = "Setpoint", options = TextEntryOptions(password = password)) }
        key("Show password").assertDoesNotExist()
        key("Hide password").assertDoesNotExist()
        val wide = key("Space").fetchSemanticsNode().boundsInRoot.width
        val enter = key("Enter").fetchSemanticsNode().boundsInRoot.right
        password = true
        waitForIdle()
        key("Show password").assertExists()
        val narrow = key("Space").fetchSemanticsNode().boundsInRoot.width
        assertTrue(wide > narrow * 1.2f, "space $wide without the key, $narrow with it")
        assertTrue(kotlin.math.abs(enter - key("Show password").fetchSemanticsNode().boundsInRoot.right) < 1f, "the row keeps its width")
        tap("Numbers and symbols")
        key("Show password").assertExists() // on the symbols layer too
    }

    @Test fun theCharacterJustTypedIsShownThenMaskedOnTheVirtualClock() = runComposeUiTest {
        var confirmed: String? = null
        passwordPanel(onConfirm = { confirmed = it })
        press("a")
        assertEquals("a", drawn())
        assertTrue(isMasked(), "still a password while one character shows")
        press("b")
        assertEquals("•b", drawn(), "the next character masks the one before at once")
        mainClock.advanceTimeBy(OnScreenKeyboardSpec.REVEAL_LAST_CHARACTER_MS - 100)
        assertEquals("•b", drawn())
        mainClock.advanceTimeBy(200)
        assertEquals("••", drawn())
        press("Shift", "C")
        assertEquals("••C", drawn())
        assertEquals("abC", real())
        press("Enter")
        assertEquals("abC", confirmed, "the real text is confirmed")
        assertEquals("•••", drawn(), "confirm masks")
    }

    @Test fun anyOtherEditMasksAtOnce() = runComposeUiTest {
        passwordPanel(value = "abc")
        press("x")
        assertEquals("x", drawn(), "one character typed over the selected value shows")
        press("y", "Backspace")
        assertEquals("•", drawn(), "Backspace")
        press("z", "Caret left")
        assertEquals("••", drawn(), "caret left")
        press("Caret right", "w", "Caret right")
        assertEquals("•••", drawn(), "caret right, even with nothing to move over")
        press("u", "Show password", "Hide password")
        assertEquals("••••", drawn(), "Show and Hide")
        assertEquals("xzwu", real())
    }

    @Test fun pastedAndMultiCharacterInsertsAreNeverShown() = runComposeUiTest {
        passwordPanel(value = "abc", autoFocus = true)
        panelInput().performTextInput("xy") // replaces the selected value with several characters, as a paste does
        mainClock.advanceTimeByFrame()
        assertEquals("••", drawn())
        panelInput().performTextInput("z") // one character on a hardware keyboard shows, as on the keys
        mainClock.advanceTimeByFrame()
        assertEquals("••z", drawn())
        panelInput().performTextInput("pq")
        mainClock.advanceTimeByFrame()
        assertEquals("•••••", drawn())
        assertEquals("xyzpq", real())
    }

    @Test fun cancelAndLosingFocusMaskAtOnce() = runComposeUiTest {
        mainClock.autoAdvance = false
        var cancels = 0
        setBtContent {
            Column {
                TextKeyboardPanel("", onConfirm = {}, onCancel = { cancels++ }, title = "Setpoint", options = TextEntryOptions(password = true), autoFocus = true)
                TextField("Other", Modifier.testTag("other"))
            }
        }
        mainClock.advanceTimeByFrame()
        panelInput().assertIsFocused()
        press("a")
        assertEquals("a", drawn())
        fieldInput("other").requestFocus()
        mainClock.advanceTimeByFrame()
        assertEquals("•", drawn(), "losing focus")
        press("b")
        assertEquals("•b", drawn())
        onNode(hasText(OnScreenKeyboardPanelSpec.CANCEL)).performClick()
        mainClock.advanceTimeByFrame()
        assertEquals(1, cancels)
        assertEquals("••", drawn(), "cancel")
    }

    @Test fun theRevealCanBeTurnedOff() = runComposeUiTest {
        passwordPanel(options = TextEntryOptions(password = true, revealLastCharacter = false))
        press("a", "b")
        assertEquals("••", drawn())
        assertEquals("ab", real())
    }

    @Test fun shownTextIsNotRevealedCharacterByCharacter() = runComposeUiTest {
        passwordPanel()
        press("Show password", "a", "Hide password")
        assertEquals("•", drawn(), "a character typed while shown is not revealed after Hide")
    }

    @Test fun textPanelLimitsLengthAndMasksPasswords() = runComposeUiTest {
        var confirmed: String? = null
        setBtContent {
            TextKeyboardPanel("", onConfirm = { confirmed = it }, onCancel = {}, title = "Setpoint", options = TextEntryOptions(maxLength = 3, password = true))
        }
        tap("a", "b", "c", "d")
        onNode(hasText("3 / 3")).assertExists()
        panelInput().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password))
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_TEXT)).performClick()
        assertEquals("abc", confirmed)
    }

    @Test fun multiLineEnterTypesALineBreak() = runComposeUiTest {
        var confirmed: String? = null
        setBtContent { TextKeyboardPanel("", onConfirm = { confirmed = it }, onCancel = {}, title = "Setpoint", options = TextEntryOptions(singleLine = false)) }
        tap("a", "Enter", "b")
        assertEquals("a\nb", panelInput().text())
        assertNull(confirmed)
    }

    @Test fun anotherLayoutIsAValue() = runComposeUiTest {
        val actions = mutableListOf<KeyboardAction>()
        setBtContent { TextKeyboard(onKey = { actions += it }, layout = KeyboardLayouts.Qwertz) }
        tap("ü", "z")
        assertEquals(listOf<KeyboardAction>(Insert("ü"), Insert("z")), actions)
    }

    // --- Fields opting in through LocalOnScreenKeyboard ----------------------------------------------------------

    @Test fun tappingAFieldRequestsTheFittingKeyboardAndConfirmWritesBack() = runComposeUiTest {
        val requests = mutableListOf<OnScreenKeyboardRequest>()
        val texts = mutableListOf<String>()
        val numbers = mutableListOf<Double?>()
        val notes = mutableListOf<String>()
        val queries = mutableListOf<String>()
        setBtContent {
            CompositionLocalProvider(LocalOnScreenKeyboard provides OnScreenKeyboard { requests += it }) {
                Column {
                    TextField("Name", Modifier.testTag("t"), defaultValue = "abc", onChange = { texts += it })
                    NumberField("Voltage", Modifier.testTag("n"), defaultValue = 1.5, min = 0.0, max = 5.0, unit = "V", onChange = { numbers += it })
                    Textarea("Notes", Modifier.testTag("a"), defaultValue = "one", maxLength = 20, onChange = { notes += it })
                    SearchField("Find", Modifier.testTag("s"), onChange = { queries += it })
                }
            }
        }
        fieldInput("t").performTouchInput { click() }
        val t = assertIs<OnScreenKeyboardRequest.Text>(requests.single())
        assertEquals("Name", t.title)
        assertEquals("abc", t.value)
        assertEquals(TextEntryOptions(), t.options)
        fieldInput("t").assertIsFocused() // the tap still focuses the field
        runOnIdle { t.onConfirm("xyz") }
        fieldInput("t").assertTextEquals("xyz")
        assertEquals(listOf("xyz"), texts)

        fieldInput("n").performTouchInput { click() }
        val n = assertIs<OnScreenKeyboardRequest.Numeric>(requests.last())
        assertEquals(1.5, n.value)
        assertEquals(NumericEntryOptions(min = 0.0, max = 5.0, unit = "V"), n.options)
        runOnIdle { n.onConfirm(2.5) }
        fieldInput("n").assertTextEquals("2.5")
        assertEquals(listOf<Double?>(2.5), numbers)

        fieldInput("a").performTouchInput { click() }
        val a = assertIs<OnScreenKeyboardRequest.Text>(requests.last())
        assertEquals(TextEntryOptions(maxLength = 20, singleLine = false), a.options)
        runOnIdle { a.onConfirm("two\nthree") }
        fieldInput("a").assertTextEquals("two\nthree")
        assertEquals(listOf("two\nthree"), notes)

        fieldInput("s").performTouchInput { click() }
        val s = assertIs<OnScreenKeyboardRequest.Text>(requests.last())
        assertEquals("Find", s.title)
        runOnIdle { s.onConfirm("fifo") }
        fieldInput("s").assertTextEquals("fifo")
        assertEquals(listOf("fifo"), queries)
        assertEquals(4, requests.size)
    }

    @Test fun cancelChangesNothingAndTheHardwareKeyboardStillWorks() = runComposeUiTest {
        val requests = mutableListOf<OnScreenKeyboardRequest>()
        val texts = mutableListOf<String>()
        setBtContent {
            CompositionLocalProvider(LocalOnScreenKeyboard provides OnScreenKeyboard { requests += it }) {
                TextField("Name", Modifier.testTag("t"), defaultValue = "abc", onChange = { texts += it })
            }
        }
        fieldInput("t").performTouchInput { click() } // the request is dropped: a cancel never calls onConfirm
        assertEquals(1, requests.size)
        fieldInput("t").assertTextEquals("abc")
        assertTrue(texts.isEmpty())
        fieldInput("t").performTextInput("d")
        assertEquals(1, texts.size)
    }

    @Test fun keyboardFocusDisabledAndReadOnlyFieldsOpenNothing() = runComposeUiTest {
        val requests = mutableListOf<OnScreenKeyboardRequest>()
        setBtContent {
            CompositionLocalProvider(LocalOnScreenKeyboard provides OnScreenKeyboard { requests += it }) {
                Column {
                    TextField("Name", Modifier.testTag("t"))
                    TextField("Off", Modifier.testTag("d"), enabled = false)
                    NumberField("Fixed", Modifier.testTag("r"), defaultValue = 1.0, readOnly = true)
                }
            }
        }
        fieldInput("t").requestFocus()
        fieldInput("d").performTouchInput { click() }
        fieldInput("r").performTouchInput { click() }
        assertTrue(requests.isEmpty())
    }

    // --- OnScreenKeyboardProvider(overlay = true): the panel in a modal layer of the same window --------------------

    @Test fun theOverlayOpensThePanelInTheWindowAndConfirmWritesBack() = runComposeUiTest {
        val texts = mutableListOf<String>()
        val numbers = mutableListOf<Double?>()
        setBtContent {
            OnScreenKeyboardProvider(overlay = true) {
                Column {
                    TextField("Name", Modifier.testTag("t"), defaultValue = "ab", onChange = { texts += it })
                    NumberField("Voltage", Modifier.testTag("n"), defaultValue = 1.5, onChange = { numbers += it })
                }
            }
        }
        onNode(isDialog()).assertDoesNotExist()
        fieldInput("t").performTouchInput { click() }
        onNode(isDialog()).assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Name"))
        onNode(hasText("Name") and hasAnyAncestor(isDialog())).assertExists() // the label is the panel's title
        tap("c") // the value starts selected: the first key replaces it
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_TEXT)).performClick()
        onNode(isDialog()).assertDoesNotExist()
        fieldInput("t").assertTextEquals("c")
        assertEquals(listOf("c"), texts)

        fieldInput("n").performTouchInput { click() }
        tap("7")
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_VALUE)).performClick()
        onNode(isDialog()).assertDoesNotExist()
        fieldInput("n").assertTextEquals("7")
        assertEquals(listOf<Double?>(7.0), numbers)
    }

    @Test fun theOverlayCancelsOnCancelAndEsc() = runComposeUiTest {
        val texts = mutableListOf<String>()
        setBtContent {
            OnScreenKeyboardProvider(overlay = true) {
                TextField("Name", Modifier.testTag("t"), defaultValue = "ab", onChange = { texts += it })
            }
        }
        fieldInput("t").performTouchInput { click() }
        tap("c")
        onNode(hasText(OnScreenKeyboardPanelSpec.CANCEL)).performClick()
        onNode(isDialog()).assertDoesNotExist()
        fieldInput("t").performTouchInput { click() }
        onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText) and hasAnyAncestor(isDialog())).performKeyInput { pressKey(Key.Escape) }
        onNode(isDialog()).assertDoesNotExist()
        fieldInput("t").assertTextEquals("ab")
        assertTrue(texts.isEmpty())
    }

    @Test fun withoutAKeyboardATapOnlyFocusesTheField() = runComposeUiTest {
        val texts = mutableListOf<String>()
        setBtContent { TextField("Name", Modifier.testTag("t"), defaultValue = "abc", onChange = { texts += it }) }
        fieldInput("t").performTouchInput { click() }
        fieldInput("t").assertIsFocused()
        fieldInput("t").assertTextEquals("abc")
        assertTrue(texts.isEmpty())
    }

    // --- OnScreenKeyboardProvider(whileOpen): a request made while a keyboard is open ------------------------------

    private fun requestWhileOpen(whileOpen: OnScreenKeyboardWhileOpen?, expected: String) = runComposeUiTest {
        var keyboard: OnScreenKeyboard? = null
        val confirmed = mutableListOf<String>()
        setBtContent {
            val content = @Composable { keyboard = LocalOnScreenKeyboard.current }
            if (whileOpen == null) OnScreenKeyboardProvider(overlay = true, content = content)
            else OnScreenKeyboardProvider(overlay = true, whileOpen = whileOpen, content = content)
        }
        fun open(title: String) = runOnIdle {
            keyboard!!.open(OnScreenKeyboardRequest.Text(title, "", TextEntryOptions()) { confirmed += "$title=$it" })
        }
        open("First")
        onNode(isDialog()).assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "First"))
        open("Second")
        onNode(isDialog()).assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, expected))
        tap("c")
        onNode(hasText(OnScreenKeyboardPanelSpec.USE_TEXT)).performClick()
        onNode(isDialog()).assertDoesNotExist()
        assertEquals(listOf("$expected=c"), confirmed)
        // Once it has closed, the next request opens.
        open("Third")
        onNode(isDialog()).assert(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Third"))
    }

    @Test fun aRequestWhileAKeyboardIsOpenIsIgnoredByDefault() = requestWhileOpen(null, "First")

    @Test fun aRequestWhileAKeyboardIsOpenIsIgnoredWithIgnore() = requestWhileOpen(OnScreenKeyboardWhileOpen.Ignore, "First")

    @Test fun aRequestWhileAKeyboardIsOpenReplacesItWithReplace() = requestWhileOpen(OnScreenKeyboardWhileOpen.Replace, "Second")
}
