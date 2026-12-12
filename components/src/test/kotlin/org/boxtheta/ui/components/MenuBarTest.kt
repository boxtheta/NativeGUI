package org.boxtheta.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.style.TextDecoration
import org.boxtheta.ui.testkit.setBtContent
import org.boxtheta.ui.theme.BtPlatform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MenuBarTest {
    private class Log {
        val runs = mutableListOf<String>()
    }

    /** File (New Ctrl+N, Open, Export disabled, —, Quit), View (Theme ▸ radios, —, Reduced motion toggle), Go (Previous, Next, ▸ More), Help (disabled menu? no: About). */
    private fun menus(log: Log, reduced: Boolean, theme: String, onTheme: (String) -> Unit, onReduced: (Boolean) -> Unit) = listOf(
        MenuBarMenu("File", 'F', listOf(
            MenuBarItem.Action("New run", { log.runs += "new" }, MenuShortcut(Key.N, primary = false, ctrl = true), mnemonic = 'N'),
            MenuBarItem.Action("Open", { log.runs += "open" }, mnemonic = 'O'),
            MenuBarItem.Action("Export", { log.runs += "export" }, MenuShortcut(Key.E, primary = false, ctrl = true), mnemonic = 'E', enabled = false),
            MenuBarItem.Separator,
            MenuBarItem.Action("Quit", { log.runs += "quit" }, MenuShortcut(Key.Q), mnemonic = 'Q'),
        )),
        MenuBarMenu("View", 'V', listOf(
            MenuBarItem.Submenu("Theme", listOf("System", "Light", "Dark").map { t ->
                MenuBarItem.Radio(t, theme == t, { onTheme(t) }, mnemonic = t.first())
            }, mnemonic = 'T'),
            MenuBarItem.Separator,
            MenuBarItem.Toggle("Reduced motion", reduced, onReduced, MenuShortcut(Key.M, primary = false, ctrl = true, shift = true), mnemonic = 'R'),
        )),
        MenuBarMenu("Locked", 'L', listOf(MenuBarItem.Action("Nothing", {})), enabled = false),
        MenuBarMenu("Go", 'G', listOf(
            MenuBarItem.Action("Previous page", { log.runs += "prev" }, mnemonic = 'P'),
            MenuBarItem.Action("Next page", { log.runs += "next" }, mnemonic = 'x'),
            MenuBarItem.Submenu("More", listOf(
                MenuBarItem.Action("Deep", { log.runs += "deep" }, MenuShortcut(Key.D, primary = false, ctrl = true), mnemonic = 'D'),
            ), mnemonic = 'M'),
        )),
    )

    private class Scene(val state: MenuBarState, val log: Log) {
        var theme by mutableStateOf("System")
        var reduced by mutableStateOf(false)
    }

    private fun ComposeUiTest.bar(): Scene {
        val log = Log()
        val scene = Scene(MenuBarState(), log)
        setBtContent {
            Column(Modifier.fillMaxSize().menuBarKeys(scene.state)) {
                MenuBar(menus(log, scene.reduced, scene.theme, { scene.theme = it }, { scene.reduced = it }), scene.state)
                Button("Editor", { log.runs += "editor" }, Modifier.testTag("editor"))
            }
        }
        editor().requestFocus()
        waitForIdle()
        return scene
    }

    private fun ComposeUiTest.editor() = onNode(hasTestTag("editor"))
    private fun ComposeUiTest.title(label: String) = onNode(hasText(label) and hasClickAction())
    private fun ComposeUiTest.keys(vararg k: Any) {
        editor().performKeyInput { k.forEach { pressKey(it as Key) } }
        waitForIdle()
    }
    private fun ComposeUiTest.altPlus(key: Key) {
        editor().performKeyInput { withKeyDown(Key.AltLeft) { pressKey(key) } }
        waitForIdle()
    }

    @Test fun altPressedAndReleasedAloneEntersKeyboardModeAndAgainLeaves() = runComposeUiTest {
        val s = bar()
        keys(Key.AltLeft)
        assertTrue(s.state.isKeyboardActive)
        assertEquals(0, s.state.highlightedMenu)
        assertTrue(s.state.mnemonicsShown)
        editor().assertIsFocused() // focus did not move into the bar
        keys(Key.AltLeft)
        assertFalse(s.state.isKeyboardActive)
        editor().assertIsFocused()
    }

    @Test fun f10EntersAndLeavesKeyboardMode() = runComposeUiTest {
        val s = bar()
        keys(Key.F10)
        assertTrue(s.state.isKeyboardActive)
        keys(Key.F10)
        assertFalse(s.state.isKeyboardActive)
    }

    @Test fun mnemonicsAreUnderlinedWhileAltIsHeld() = runComposeUiTest {
        val s = bar()
        fun underlined(label: String): Boolean = title(label).fetchSemanticsNode().config[SemanticsProperties.Text]
            .any { t -> t.spanStyles.any { it.item.textDecoration == TextDecoration.Underline } }
        assertFalse(underlined("File"))
        editor().performKeyInput { keyDown(Key.AltLeft) }
        waitForIdle()
        assertTrue(s.state.isAltDown && s.state.mnemonicsShown)
        assertTrue(underlined("File"))
        assertFalse(underlined("Locked"), "a disabled menu shows no mnemonic")
        editor().performKeyInput { keyUp(Key.AltLeft) }
        waitForIdle()
        assertTrue(underlined("File"), "still shown in keyboard mode")
        keys(Key.Escape)
        assertFalse(underlined("File"))
    }

    @Test fun altAndAMnemonicOpensThatMenuWithItsFirstItemActive() = runComposeUiTest {
        val s = bar()
        altPlus(Key.V)
        assertEquals(1, s.state.openMenu)
        assertEquals(listOf(0), s.state.activePath)
        onNode(hasText("Theme")).assertExists()
        assertTrue(s.state.isKeyboardActive, "the Alt release after Alt+V does not toggle")
    }

    @Test fun aDisabledMenuIsSkippedByArrowsAndMnemonics() = runComposeUiTest {
        val s = bar()
        altPlus(Key.L)
        assertEquals(-1, s.state.openMenu)
        keys(Key.F10, Key.DirectionRight, Key.DirectionRight)
        assertEquals(3, s.state.highlightedMenu, "View → Go, over Locked")
    }

    @Test fun leftAndRightMoveBetweenTitlesAndWrap() = runComposeUiTest {
        val s = bar()
        keys(Key.F10, Key.DirectionRight)
        assertEquals(1, s.state.highlightedMenu)
        keys(Key.DirectionLeft, Key.DirectionLeft)
        assertEquals(3, s.state.highlightedMenu, "wraps from File to the last enabled menu")
    }

    @Test fun downEnterOrSpaceOpenTheMarkedMenuAndUpMarksItsLastItem() = runComposeUiTest {
        val s = bar()
        keys(Key.F10, Key.DirectionDown)
        assertEquals(0, s.state.openMenu)
        assertEquals(listOf(0), s.state.activePath)
        keys(Key.Escape, Key.Enter)
        assertEquals(0, s.state.openMenu)
        keys(Key.Escape, Key.Spacebar)
        assertEquals(0, s.state.openMenu)
        keys(Key.Escape, Key.DirectionUp)
        assertEquals(listOf(4), s.state.activePath, "Quit, the last item")
    }

    @Test fun upAndDownWrapAndSkipSeparatorsAndDisabledItems() = runComposeUiTest {
        val s = bar()
        altPlus(Key.F)
        keys(Key.DirectionDown)
        assertEquals(listOf(1), s.state.activePath)
        keys(Key.DirectionDown)
        assertEquals(listOf(4), s.state.activePath, "over the disabled Export and the separator")
        keys(Key.DirectionDown)
        assertEquals(listOf(0), s.state.activePath, "wraps")
        keys(Key.DirectionUp)
        assertEquals(listOf(4), s.state.activePath)
        keys(Key.MoveHome)
        assertEquals(listOf(0), s.state.activePath)
        keys(Key.MoveEnd)
        assertEquals(listOf(4), s.state.activePath)
    }

    @Test fun rightAndLeftOpenTheNeighbourMenuWhenOneIsOpen() = runComposeUiTest {
        val s = bar()
        altPlus(Key.F)
        keys(Key.DirectionRight)
        assertEquals(1, s.state.openMenu)
        assertEquals(listOf(0), s.state.activePath)
        keys(Key.DirectionLeft)
        assertEquals(0, s.state.openMenu)
        keys(Key.DirectionLeft)
        assertEquals(3, s.state.openMenu, "wraps to Go, over the disabled menu")
    }

    @Test fun rightOpensASubmenuAndLeftOrEscClosesIt() = runComposeUiTest {
        val s = bar()
        altPlus(Key.V)
        keys(Key.DirectionRight)
        assertEquals(1, s.state.openMenu, "still View: Theme is a submenu")
        assertEquals(listOf(0, 0), s.state.activePath)
        onNode(hasText("Light")).assertExists()
        keys(Key.DirectionLeft)
        assertEquals(listOf(0), s.state.activePath)
        onNode(hasText("Light")).assertDoesNotExist()
        keys(Key.Enter)
        assertEquals(listOf(0, 0), s.state.activePath, "Enter opens a submenu too")
        keys(Key.Escape)
        assertEquals(listOf(0), s.state.activePath)
        assertEquals(1, s.state.openMenu)
    }

    @Test fun escClosesThePopupThenLeavesTheBarAndFocusIsWhereItWas() = runComposeUiTest {
        val s = bar()
        altPlus(Key.G)
        keys(Key.Escape)
        assertEquals(-1, s.state.openMenu)
        assertTrue(s.state.isKeyboardActive)
        assertEquals(3, s.state.highlightedMenu, "the title stays marked")
        keys(Key.Escape)
        assertFalse(s.state.isKeyboardActive)
        editor().assertIsFocused()
        keys(Key.Enter)
        assertEquals(listOf("editor"), s.log.runs, "keys reach the focused element again")
    }

    @Test fun enterRunsAnActionAndClosesTheBar() = runComposeUiTest {
        val s = bar()
        altPlus(Key.F)
        keys(Key.Enter)
        assertEquals(listOf("new"), s.log.runs)
        assertEquals(-1, s.state.openMenu)
        assertFalse(s.state.isKeyboardActive)
        editor().assertIsFocused()
    }

    @Test fun aMnemonicLetterInAnOpenMenuChoosesItsItem() = runComposeUiTest {
        val s = bar()
        altPlus(Key.G)
        keys(Key.X)
        assertEquals(listOf("next"), s.log.runs)
        altPlus(Key.G)
        keys(Key.M, Key.D)
        assertEquals(listOf("next", "deep"), s.log.runs, "M opens the submenu, D chooses in it")
    }

    @Test fun aDisabledItemCannotBeChosen() = runComposeUiTest {
        val s = bar()
        altPlus(Key.F)
        keys(Key.E)
        assertTrue(s.log.runs.isEmpty())
        assertEquals(0, s.state.openMenu)
        onNode(hasText("Export") and hasClickAction()).performClick()
        waitForIdle()
        assertTrue(s.log.runs.isEmpty())
    }

    @Test fun togglesAndRadioItemsReportTheirChoice() = runComposeUiTest {
        val s = bar()
        altPlus(Key.V)
        keys(Key.R)
        assertTrue(s.reduced)
        altPlus(Key.V)
        onNode(hasText("Reduced motion") and hasClickAction()).assertExists()
        val toggle = onNode(hasText("Reduced motion") and hasClickAction()).fetchSemanticsNode().config[SemanticsProperties.ToggleableState]
        assertEquals(androidx.compose.ui.state.ToggleableState.On, toggle)
        keys(Key.T, Key.D)
        assertEquals("Dark", s.theme)
        assertEquals(-1, s.state.openMenu)
    }

    @Test fun shortcutsFireWhileTheBarIsNotFocused() = runComposeUiTest {
        val s = bar()
        editor().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.N) } }
        editor().performKeyInput { withKeyDown(Key.CtrlLeft) { withKeyDown(Key.ShiftLeft) { pressKey(Key.M) } } }
        editor().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.D) } }
        waitForIdle()
        assertEquals(listOf("new", "deep"), s.log.runs, "a submenu's shortcut fires too")
        assertTrue(s.reduced)
        editor().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.E) } }
        waitForIdle()
        assertEquals(listOf("new", "deep"), s.log.runs, "a disabled item's shortcut does nothing")
        editor().performKeyInput { pressKey(Key.N) }
        waitForIdle()
        assertEquals(listOf("new", "deep"), s.log.runs, "the key alone is not the shortcut")
        val primary = if (BtPlatform.isMac) Key.MetaLeft else Key.CtrlLeft
        editor().performKeyInput { withKeyDown(primary) { pressKey(Key.Q) } }
        waitForIdle()
        assertEquals(listOf("new", "deep", "quit"), s.log.runs, "primary: ⌘ on macOS, Ctrl elsewhere")
        editor().assertIsFocused()
    }

    @Test fun tabLeavesTheBar() = runComposeUiTest {
        val s = bar()
        altPlus(Key.F)
        keys(Key.Tab)
        assertEquals(-1, s.state.openMenu)
        assertFalse(s.state.isKeyboardActive)
    }

    @Test fun aClickOpensAndClosesAMenuAndHoverSwitchesWhileOneIsOpen() = runComposeUiTest {
        val s = bar()
        title("File").performClick()
        waitForIdle()
        assertEquals(0, s.state.openMenu)
        assertEquals(listOf(-1), s.state.activePath, "no item active after a click")
        assertFalse(s.state.mnemonicsShown)
        title("View").performMouseInput { moveTo(center) }
        waitForIdle()
        assertEquals(1, s.state.openMenu, "hover switches")
        title("View").performClick()
        waitForIdle()
        assertEquals(-1, s.state.openMenu, "a click on the open title closes it")
        title("Go").performMouseInput { moveTo(center) }
        waitForIdle()
        assertEquals(-1, s.state.openMenu, "hover opens nothing when no menu is open")
    }

    @Test fun aClickOnAnItemRunsItAndAClickOutsideCloses() = runComposeUiTest {
        val s = bar()
        title("Go").performClick()
        waitForIdle()
        onNode(hasText("Previous page") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf("prev"), s.log.runs)
        assertEquals(-1, s.state.openMenu)
        title("Go").performClick()
        waitForIdle()
        onNode(hasText("More") and hasClickAction()).performMouseInput { moveTo(center) }
        waitForIdle()
        assertEquals(listOf(2, -1), s.state.activePath, "hover opens the submenu")
        onNode(hasText("Deep") and hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf("prev", "deep"), s.log.runs, "a click in a submenu is not outside the menu")
        title("Go").performClick()
        waitForIdle()
        editor().performClick()
        waitForIdle()
        assertEquals(-1, s.state.openMenu)
        assertEquals(listOf("prev", "deep"), s.log.runs, "the closing click is not delivered, as with a native menu")
    }

    @Test fun shortcutsAreShownAsTheirPlatformWritesThem() = runComposeUiTest {
        bar()
        altPlus(Key.F)
        onNode(hasText(MenuShortcut(Key.N, primary = false, ctrl = true).label())).assertExists() // Ctrl+N, or ⌃N on macOS
        onNode(hasText(MenuShortcut(Key.Q).label())).assertExists()
    }

    @Test fun shortcutLabelsAndTheNativeShortcut() {
        assertEquals("⌘S", MenuShortcut(Key.S).label(mac = true))
        assertEquals("Ctrl+S", MenuShortcut(Key.S).label(mac = false))
        assertEquals("⇧⌘S", MenuShortcut(Key.S, shift = true).label(mac = true))
        assertEquals("Ctrl+Shift+S", MenuShortcut(Key.S, shift = true).label(mac = false))
        assertEquals("⌃⌥⌘F", MenuShortcut(Key.F, alt = true, ctrl = true).label(mac = true))
        assertEquals("Ctrl+[", MenuShortcut(Key.LeftBracket).label(mac = false))
        assertEquals("Ctrl+F10", MenuShortcut(Key.F10).label(mac = false))
        assertEquals(KeyShortcut(Key.S, meta = true), MenuShortcut(Key.S).toKeyShortcut(mac = true))
        assertEquals(KeyShortcut(Key.S, ctrl = true, shift = true), MenuShortcut(Key.S, shift = true).toKeyShortcut(mac = false))
    }
}
