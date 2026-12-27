package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.MenuBar
import org.boxtheta.ui.components.MenuBarItem
import org.boxtheta.ui.components.MenuBarMenu
import org.boxtheta.ui.components.MenuBarState
import org.boxtheta.ui.components.MenuShortcut
import org.boxtheta.ui.components.WindowButton
import org.boxtheta.ui.components.WindowControls
import org.boxtheta.ui.components.WindowTitleBar
import org.boxtheta.ui.components.menuBarKeys
import org.boxtheta.ui.components.rememberMenuBarState
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.testkit.ForcedState
import org.boxtheta.ui.testkit.rememberForcedInteraction
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtStroke
import org.boxtheta.ui.theme.BtText
import org.boxtheta.ui.theme.LocalBtFrozenAnimations

val WindowPage = GalleryPage(
    name = "Window",
    reference = { WindowReference() },
    states = { WindowStates() },
)

/** Window operations for a bar drawn in a page: they change [maximized] and count the rest; nothing moves. */
internal class PreviewControls(maximized: Boolean = false, override val canMinimize: Boolean = true, override val canMaximize: Boolean = true) : WindowControls {
    var maximizedState by mutableStateOf(maximized)
    override val isMaximized: Boolean get() = maximizedState
    override fun minimize() = Unit
    override fun toggleMaximize() { maximizedState = !maximizedState }
    override fun close() = Unit
    override fun moveStart(pointer: Offset) = Unit
    override fun moveTo(pointer: Offset) = Unit
    override fun moveEnd() = Unit
}

/** The gallery's own menus, as a page shows them (the actions do nothing here). */
internal fun previewMenus(): List<MenuBarMenu> = listOf(
    MenuBarMenu("File", 'F', listOf(
        MenuBarItem.Action("New run", {}, MenuShortcut(Key.N), mnemonic = 'N'),
        MenuBarItem.Action("Open…", {}, MenuShortcut(Key.O), mnemonic = 'O'),
        MenuBarItem.Action("Export", {}, enabled = false, mnemonic = 'E'),
        MenuBarItem.Separator,
        MenuBarItem.Action("Delete run", {}, danger = true, mnemonic = 'D'),
        MenuBarItem.Action("Quit", {}, MenuShortcut(Key.Q), mnemonic = 'Q'),
    )),
    MenuBarMenu("View", 'V', listOf(
        MenuBarItem.Submenu("Theme", listOf(
            MenuBarItem.Radio("System", true, {}, mnemonic = 'S'),
            MenuBarItem.Radio("Light", false, {}, mnemonic = 'L'),
            MenuBarItem.Radio("Dark", false, {}, mnemonic = 'D'),
        ), mnemonic = 'T'),
        MenuBarItem.Radio("Compact rows", false, {}, mnemonic = 'C'),
        MenuBarItem.Radio("Comfortable rows", true, {}, mnemonic = 'o'),
        MenuBarItem.Separator,
        MenuBarItem.Toggle("Reduced motion", true, {}, MenuShortcut(Key.M, shift = true), mnemonic = 'R'),
        MenuBarItem.Toggle("Status bar", false, {}, mnemonic = 'B'),
    )),
    MenuBarMenu("Go", 'G', listOf(
        MenuBarItem.Action("Previous page", {}, MenuShortcut(Key.LeftBracket), mnemonic = 'P'),
        MenuBarItem.Action("Next page", {}, MenuShortcut(Key.RightBracket), mnemonic = 'N'),
        MenuBarItem.Separator,
        MenuBarItem.Submenu("Beyond the design system", listOf(
            MenuBarItem.Action("GraphEditor", {}, mnemonic = 'G'),
            MenuBarItem.Action("OnScreenKeyboard", {}, mnemonic = 'O'),
            MenuBarItem.Action("Window", {}, mnemonic = 'W'),
        ), mnemonic = 'B'),
    )),
    MenuBarMenu("Help", 'H', listOf(MenuBarItem.Action("About BoxTheta gallery…", {}, mnemonic = 'A'))),
)

/**
 * A window as [org.boxtheta.ui.components.BtWindow] draws it on Windows and Linux, at the page's width: title bar
 * with the menu bar inline and the window buttons, the 1 px `line-strong` border, and a little content.
 */
@Composable
fun WindowReference() {
    val controls = remember { PreviewControls() }
    val state = rememberMenuBarState()
    BtStackLayout {
        PreviewWindow(controls, state, active = true)
    }
}

@Composable
private fun PreviewWindow(controls: WindowControls, state: MenuBarState, active: Boolean, contentHeight: Int = 160) {
    val menus = remember { previewMenus() }
    Column(
        Modifier
            .fillMaxWidth()
            .border(BtStroke.strokeHairline, Bt.colors.lineStrong)
            .padding(BtStroke.strokeHairline)
            .menuBarKeys(state),
    ) {
        WindowTitleBar(
            "BoxTheta component gallery",
            controls,
            active = active,
            menuBar = { MenuBar(menus, state, active = active) },
        )
        Box(Modifier.fillMaxWidth().height(contentHeight.dp).padding(BtSpace.space4)) {
            BtText("Window content", color = Bt.colors.inkMuted)
        }
    }
}

/**
 * The bar's states: active and inactive, maximised (restore glyph), hover on close and maximise, pressed minimise,
 * with an icon, a menu opened by the pointer, the bar in keyboard mode with mnemonics, a submenu opened by the
 * keyboard, and a dialog's bar (close only). Menus are held open in headless renders and closed live in the window.
 */
@Composable
fun WindowStates() {
    val headless = LocalBtFrozenAnimations.current
    val menus = remember { previewMenus() }
    BtStackLayout {
        StatesSection("Active · inactive (title, menus and glyphs in ink-faint)") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Bar(menus, active = true)
                Bar(menus, active = false)
            }
        }
        StatesSection("Maximised: the maximise button shows restore") {
            Bar(menus, controls = remember { PreviewControls(maximized = true) })
        }
        StatesSection("Hover on close (fault) · hover on maximise · pressed minimise") {
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Bar(menus, forced = mapOf(WindowButton.Close to rememberForcedInteraction(ForcedState.Hover)))
                Bar(
                    menus,
                    forced = mapOf(
                        WindowButton.Maximize to rememberForcedInteraction(ForcedState.Hover),
                        WindowButton.Minimize to rememberForcedInteraction(ForcedState.Pressed),
                    ),
                )
            }
        }
        StatesSection("With an icon · a floating dock window with one of its floatingIcons") {
            val icon = ColorPainter(Bt.colors.signal)
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space3)) {
                Bar(menus, icon = icon)
                Bar(emptyList(), title = "Log", controls = remember { PreviewControls(canMinimize = false, canMaximize = false) }, icon = icon)
            }
        }
        StatesSection("Dialog window: close button only") {
            Bar(emptyList(), title = "Measured voltage 1", controls = remember { PreviewControls(canMinimize = false, canMaximize = false) })
        }
        StatesSection("View menu opened with the pointer: radio items, a toggle, a submenu, a shortcut") {
            val state = rememberMenuBarState()
            if (headless) LaunchedEffect(Unit) { state.open(1) } // after the bar has handed the state its menus
            Box(Modifier.height(220.dp)) { Bar(menus, state = state) }
        }
        StatesSection("Keyboard mode (Alt or F10): Go marked, mnemonics underlined") {
            val state = rememberMenuBarState()
            if (headless) LaunchedEffect(Unit) { state.focusBar(2) }
            Bar(menus, state = state)
        }
        StatesSection("Opened from the keyboard (Alt+G, ↓ ↓ ↓ →): a submenu with its first item active") {
            val state = rememberMenuBarState()
            if (headless) {
                LaunchedEffect(Unit) {
                    state.open(2, fromKeyboard = true)
                    state.highlight(0, 3)
                    state.highlight(1, 0)
                }
            }
            Box(Modifier.height(200.dp)) { Bar(menus, state = state) }
        }
        StatesSection("Live: a working bar (Alt, F10 or a click; the last chosen item below)") {
            var last by remember { mutableStateOf("none") }
            val live = remember {
                previewMenus().map { m -> m.copy(items = m.items.map { liveItem(it) { label -> last = label } }) }
            }
            val state = rememberMenuBarState()
            Column(verticalArrangement = Arrangement.spacedBy(BtSpace.space2)) {
                Bar(live, state = state)
                BtText("chosen = $last", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}

/** [item] with its action reporting its label to [onChosen] (submenus recursively). */
private fun liveItem(item: MenuBarItem, onChosen: (String) -> Unit): MenuBarItem = when (item) {
    is MenuBarItem.Action -> item.copy(onClick = { onChosen(item.label) })
    is MenuBarItem.Toggle -> item.copy(onCheckedChange = { onChosen("${item.label} = $it") })
    is MenuBarItem.Radio -> item.copy(onClick = { onChosen(item.label) })
    is MenuBarItem.Submenu -> item.copy(items = item.items.map { liveItem(it, onChosen) })
    MenuBarItem.Separator -> item
}

@Composable
private fun Bar(
    menus: List<MenuBarMenu>,
    active: Boolean = true,
    title: String = "BoxTheta component gallery",
    controls: WindowControls = remember { PreviewControls() },
    state: MenuBarState = rememberMenuBarState(),
    forced: Map<WindowButton, androidx.compose.foundation.interaction.MutableInteractionSource> = emptyMap(),
    icon: Painter? = null,
) {
    Box(Modifier.fillMaxWidth().border(BtStroke.strokeHairline, Bt.colors.lineStrong).padding(BtStroke.strokeHairline).menuBarKeys(state)) {
        WindowTitleBar(
            title,
            controls,
            icon = icon,
            active = active,
            menuBar = if (menus.isEmpty()) null else ({ MenuBar(menus, state, active = active) }),
            buttonInteractions = forced,
        )
    }
}
