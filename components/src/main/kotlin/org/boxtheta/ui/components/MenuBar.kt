package org.boxtheta.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.KeyShortcut
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.FrameWindowScope
import androidx.compose.ui.window.MenuBarScope
import androidx.compose.ui.window.MenuScope
import androidx.compose.ui.window.PopupPositionProvider
import org.boxtheta.ui.components.primitives.AnchoredOverlay
import org.boxtheta.ui.components.primitives.BtGlyphs
import org.boxtheta.ui.components.primitives.Caret
import org.boxtheta.ui.components.primitives.CaretDirection
import org.boxtheta.ui.components.primitives.Glyph
import org.boxtheta.ui.components.primitives.ListBoxRow
import org.boxtheta.ui.components.primitives.OverlayDismissReason
import org.boxtheta.ui.components.primitives.PositionedOverlay
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.components.primitives.forWords
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtPlatform
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.LocalBtTextStyle
import org.boxtheta.ui.theme.btContentColor
import org.boxtheta.ui.theme.btFocusRing
import org.boxtheta.ui.theme.btModalRegistry
import java.awt.event.KeyEvent as AwtKeyEvent
import javax.swing.plaf.basic.BasicHTML
import androidx.compose.ui.window.MenuBar as ComposeMenuBar

/**
 * One menu of a [MenuBar]: its [label] in the bar, the [mnemonic] letter that Alt+letter opens it with (underlined
 * while Alt is held or the bar is in keyboard mode; null: none), and its [items]. A disabled menu is drawn faint
 * and cannot be opened.
 */
@Immutable
public data class MenuBarMenu(
    val label: String,
    val mnemonic: Char? = null,
    val items: List<MenuBarItem>,
    val enabled: Boolean = true,
)

/**
 * One entry of a [MenuBarMenu]. The fields follow [MenuItem.Action] (label, shortcut, enabled, danger); the shortcut
 * is a [MenuShortcut] (key and modifiers, the primary one per platform) so that the same model can be drawn and
 * handed to the native macOS menu bar, and the action is `onClick`. Every item but [Separator] has a [mnemonic] letter, chosen inside an open menu with the letter alone.
 */
public sealed interface MenuBarItem {
    /** An action: [onClick] when chosen; [danger] sets it in `fault` (in the drawn bar only). */
    @Immutable
    public data class Action(
        val label: String,
        val onClick: () -> Unit,
        val shortcut: MenuShortcut? = null,
        val mnemonic: Char? = null,
        val enabled: Boolean = true,
        val danger: Boolean = false,
    ) : MenuBarItem

    /** An on/off item with a ✓ while [checked]; choosing it calls [onCheckedChange] with the other value. */
    @Immutable
    public data class Toggle(
        val label: String,
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
        val shortcut: MenuShortcut? = null,
        val mnemonic: Char? = null,
        val enabled: Boolean = true,
    ) : MenuBarItem

    /**
     * One choice of a radio group, with a ● while [selected]; choosing it calls [onClick] (the owner selects it and
     * clears the others). A group is the run of Radio items between separators.
     */
    @Immutable
    public data class Radio(
        val label: String,
        val selected: Boolean,
        val onClick: () -> Unit,
        val shortcut: MenuShortcut? = null,
        val mnemonic: Char? = null,
        val enabled: Boolean = true,
    ) : MenuBarItem

    /** A nested menu: opens to the side with → (or Enter), a click or a hover; ← or Esc closes it. */
    @Immutable
    public data class Submenu(
        val label: String,
        val items: List<MenuBarItem>,
        val mnemonic: Char? = null,
        val enabled: Boolean = true,
    ) : MenuBarItem

    /** A 1 px `line` rule between groups. */
    public data object Separator : MenuBarItem
}

internal val MenuBarItem.label: String?
    get() = when (this) {
        is MenuBarItem.Action -> label
        is MenuBarItem.Toggle -> label
        is MenuBarItem.Radio -> label
        is MenuBarItem.Submenu -> label
        MenuBarItem.Separator -> null
    }

internal val MenuBarItem.mnemonic: Char?
    get() = when (this) {
        is MenuBarItem.Action -> mnemonic
        is MenuBarItem.Toggle -> mnemonic
        is MenuBarItem.Radio -> mnemonic
        is MenuBarItem.Submenu -> mnemonic
        MenuBarItem.Separator -> null
    }

internal val MenuBarItem.shortcut: MenuShortcut?
    get() = when (this) {
        is MenuBarItem.Action -> shortcut
        is MenuBarItem.Toggle -> shortcut
        is MenuBarItem.Radio -> shortcut
        else -> null
    }

/** True for an item the keyboard can stop on: anything enabled but a separator. */
internal val MenuBarItem.isSelectable: Boolean
    get() = when (this) {
        is MenuBarItem.Action -> enabled
        is MenuBarItem.Toggle -> enabled
        is MenuBarItem.Radio -> enabled
        is MenuBarItem.Submenu -> enabled
        MenuBarItem.Separator -> false
    }

/**
 * The keyboard shortcut of a menu item: [key] with the platform's [primary] modifier (⌘ on macOS, Ctrl elsewhere)
 * and [shift], [alt] (⌥), and, where a shortcut needs the other one too, [ctrl] (⌃ on macOS) or [meta]. Written as
 * the platform writes it ([label]: `⇧⌘S`, `Ctrl+Shift+S`), matched against key events ([matches]) and handed to the
 * native menu bar as Compose's [KeyShortcut] ([toKeyShortcut]). Compose's own `KeyShortcut` keeps its key and
 * modifiers internal, so the model holds this one.
 */
@Immutable
public data class MenuShortcut(
    val key: Key,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val primary: Boolean = true,
    val ctrl: Boolean = false,
    val meta: Boolean = false,
) {
    private fun ctrlOn(mac: Boolean) = ctrl || (primary && !mac)
    private fun metaOn(mac: Boolean) = meta || (primary && mac)

    /** Compose's [KeyShortcut] for this shortcut on the platform ([mac]). */
    public fun toKeyShortcut(mac: Boolean = BtPlatform.isMac): KeyShortcut =
        KeyShortcut(key, ctrl = ctrlOn(mac), meta = metaOn(mac), alt = alt, shift = shift)

    /** As the platform writes it in menus: ⌃⌥⇧⌘ glyphs then the key on macOS, `Ctrl+Alt+Shift+Meta+Key` elsewhere. */
    public fun label(mac: Boolean = BtPlatform.isMac): String {
        val name = keyName(key.nativeKeyCode, mac)
        return if (mac) {
            buildString {
                if (ctrlOn(mac)) append('⌃')
                if (alt) append('⌥')
                if (shift) append('⇧')
                if (metaOn(mac)) append('⌘')
                append(name)
            }
        } else {
            buildList {
                if (ctrlOn(mac)) add(Texts.keys.ctrl)
                if (alt) add(Texts.keys.alt)
                if (shift) add(Texts.keys.shift)
                if (metaOn(mac)) add(Texts.keys.meta)
                add(name)
            }.joinToString("+")
        }
    }

    /** True when [event] is a press of [key] with exactly this shortcut's modifiers on the platform ([mac]). */
    public fun matches(event: KeyEvent, mac: Boolean = BtPlatform.isMac): Boolean =
        event.type == KeyEventType.KeyDown &&
            event.key.nativeKeyCode == key.nativeKeyCode &&
            event.isCtrlPressed == ctrlOn(mac) &&
            event.isMetaPressed == metaOn(mac) &&
            event.isAltPressed == alt &&
            event.isShiftPressed == shift

    private companion object {
        fun keyName(code: Int, mac: Boolean): String = when (code) {
            in AwtKeyEvent.VK_A..AwtKeyEvent.VK_Z, in AwtKeyEvent.VK_0..AwtKeyEvent.VK_9 -> code.toChar().toString()
            in AwtKeyEvent.VK_F1..AwtKeyEvent.VK_F12 -> "F${code - AwtKeyEvent.VK_F1 + 1}"
            AwtKeyEvent.VK_LEFT -> if (mac) "←" else Texts.keys.left
            AwtKeyEvent.VK_RIGHT -> if (mac) "→" else Texts.keys.right
            AwtKeyEvent.VK_UP -> if (mac) "↑" else Texts.keys.up
            AwtKeyEvent.VK_DOWN -> if (mac) "↓" else Texts.keys.down
            AwtKeyEvent.VK_OPEN_BRACKET -> "["
            AwtKeyEvent.VK_CLOSE_BRACKET -> "]"
            AwtKeyEvent.VK_COMMA -> ","
            AwtKeyEvent.VK_PERIOD -> "."
            AwtKeyEvent.VK_SLASH -> "/"
            AwtKeyEvent.VK_BACK_SLASH -> "\\"
            AwtKeyEvent.VK_MINUS -> "-"
            AwtKeyEvent.VK_EQUALS -> "="
            AwtKeyEvent.VK_PLUS -> "+"
            AwtKeyEvent.VK_SEMICOLON -> ";"
            AwtKeyEvent.VK_QUOTE -> "'"
            AwtKeyEvent.VK_BACK_QUOTE -> "`"
            AwtKeyEvent.VK_ENTER -> if (mac) "↩" else Texts.keys.enter
            AwtKeyEvent.VK_ESCAPE -> Texts.keys.esc
            AwtKeyEvent.VK_TAB -> Texts.keys.tab
            AwtKeyEvent.VK_SPACE -> Texts.keys.space
            AwtKeyEvent.VK_DELETE -> if (mac) "⌦" else Texts.keys.del
            AwtKeyEvent.VK_BACK_SPACE -> if (mac) "⌫" else Texts.keys.backspace
            AwtKeyEvent.VK_HOME -> Texts.keys.home
            AwtKeyEvent.VK_END -> Texts.keys.end
            AwtKeyEvent.VK_PAGE_UP -> Texts.keys.pageUp
            AwtKeyEvent.VK_PAGE_DOWN -> Texts.keys.pageDown
            AwtKeyEvent.VK_INSERT -> Texts.keys.ins
            else -> AwtKeyEvent.getKeyText(code)
        }
    }
}

/**
 * The state of a [MenuBar]: which menu is open, the active row of each open list, keyboard mode and the Alt key.
 * Keyboard mode ([isKeyboardActive]) is the bar "having focus" as a Windows menu bar has it: the bar takes the
 * arrows, Enter and Esc while keyboard focus stays on the element that had it, so leaving the bar returns there
 * without having moved. Feed it every key event of the window with [onKeyEvent] ([BtWindow] does;
 * [menuBarKeys] does it for content shown without one).
 */
@Stable
public class MenuBarState {
    /** True while the bar is in keyboard mode (after Alt, F10 or Alt+mnemonic, or Esc out of an open menu). */
    public var isKeyboardActive: Boolean by mutableStateOf(false)
        private set

    /** The index of the open menu, or -1. */
    public var openMenu: Int by mutableIntStateOf(-1)
        private set

    /** The menu title marked in keyboard mode, or -1. */
    public var highlightedMenu: Int by mutableIntStateOf(-1)
        private set

    /** True while Alt is held. */
    public var isAltDown: Boolean by mutableStateOf(false)
        private set

    /** Mnemonics are underlined while Alt is held or the bar is in keyboard mode. */
    public val mnemonicsShown: Boolean get() = isAltDown || isKeyboardActive

    internal val path = mutableStateListOf<Int>()

    /** The active row of each open list, outermost first (indices into the items, separators included; -1: none). */
    public val activePath: List<Int> get() = path.toList()

    /** The menus as given; while [collapsed], [menus] is the one Menu menu made from them. */
    private var given: List<MenuBarMenu> = emptyList()
    private var collapsedView: Pair<List<MenuBarMenu>, List<MenuBarMenu>>? = null

    /** The menus the bar shows and the keys act on: as given, or while [collapsed] one menu holding them as submenus. */
    internal var menus: List<MenuBarMenu>
        get() = if (collapsed) collapsedMenus() else given
        set(value) { given = value }

    /**
     * True while a collapsible [MenuBar] has folded its menus into one ([MenuBarSpec.COLLAPSED_LABEL]) because their
     * titles do not fit (library extension). Set by the bar when it lays out.
     */
    public var isCollapsed: Boolean
        get() = collapsed
        internal set(value) {
            if (value == collapsed) return
            collapsed = value
            close() // the open menu's index belongs to the other form
        }

    private var collapsed = false

    private fun collapsedMenus(): List<MenuBarMenu> {
        val g = given
        // The title is a word of the library, so the view is made again when the language changes.
        collapsedView?.let { (from, view) -> if (from === g && view.single().label == MenuBarSpec.COLLAPSED_LABEL) return view }
        val view = listOf(MenuBarMenu(MenuBarSpec.COLLAPSED_LABEL, null, g.map { MenuBarItem.Submenu(it.label, it.items, it.mnemonic, it.enabled) }))
        collapsedView = g to view
        return view
    }

    /** False while a modal layer is open over the window: the bar then ignores keys, as an owner window does. */
    internal var enabled: Boolean = true

    /** True while the bar is drawn from the right to the left. */
    internal var rtl: Boolean = false

    private var altAlone = false
    internal var pointerOnBar = false
    internal val pointerInLevels = HashSet<Int>()

    /** Opens menu [index]; [fromKeyboard] also marks its first enabled item and enters keyboard mode. */
    public fun open(index: Int, fromKeyboard: Boolean = false) {
        val menu = menus.getOrNull(index) ?: return
        if (!menu.enabled) return
        openMenu = index
        highlightedMenu = index
        path.clear()
        path.add(if (fromKeyboard) step(menu.items, -1, 1) else -1)
        isKeyboardActive = fromKeyboard
    }

    /** Enters keyboard mode with menu [index] marked (no menu open), as Alt or F10 do with the first menu. */
    public fun focusBar(index: Int = stepMenu(-1, 1)) {
        openMenu = -1
        path.clear()
        isKeyboardActive = true
        highlightedMenu = index
    }

    /**
     * Makes row [index] of open list [level] the active row, as the pointer does when it enters it; a submenu row
     * opens its submenu (with no active row).
     */
    public fun highlight(level: Int, index: Int): Unit = onRowHover(level, index)

    /** Closes every open menu and leaves keyboard mode; focus is where it was before. */
    public fun close() {
        openMenu = -1
        path.clear()
        isKeyboardActive = false
        highlightedMenu = -1
    }

    /**
     * Handles one key event of the window; true if the bar used it. Alt pressed and released alone, or F10, enters
     * or leaves keyboard mode; Alt+mnemonic opens a menu; in keyboard mode ←/→ move between menus and ↓, ↑, Enter
     * or Space open; in an open menu ↑/↓ (wrapping, skipping disabled items), Home/End, → (into a submenu, else the
     * next menu), ← (out of a submenu, else the previous menu), Enter or Space choose, a mnemonic letter chooses,
     * Esc closes one level and then leaves the bar; Tab leaves. Outside keyboard mode, an item's shortcut fires it. In a
     * right-to-left layout ← and → change places, as the menus do.
     */
    public fun onKeyEvent(event: KeyEvent): Boolean {
        if (menus.isEmpty()) return false
        if (event.key == Key.AltLeft || event.key == Key.AltRight) return onAlt(event)
        if (event.type != KeyEventType.KeyDown) return false
        altAlone = false
        if (isAltDown && !event.isAltPressed) isAltDown = false // Alt released while another window had the keys
        if (!enabled) return false
        if (event.key == Key.F10 && !event.isShiftPressed && !event.isCtrlPressed && !event.isAltPressed && !event.isMetaPressed) {
            toggleKeyboardMode()
            return true
        }
        if (openMenu >= 0) return onMenuKey(event)
        if (event.isAltPressed && !event.isCtrlPressed && !event.isMetaPressed && openByMnemonic(event)) return true
        if (isKeyboardActive) return onBarKey(event)
        return fireShortcut(event)
    }

    /** Fires the enabled item whose shortcut [event] is (menus, then their submenus, in order); true if one fired. */
    public fun fireShortcut(event: KeyEvent): Boolean {
        if (!enabled || event.type != KeyEventType.KeyDown) return false
        for (menu in menus) {
            if (!menu.enabled) continue
            val item = findShortcut(menu.items, event) ?: continue
            close()
            run(item)
            return true
        }
        return false
    }

    /** The window lost focus: Alt can no longer be released here, and an open menu closes. */
    internal fun windowDeactivated() {
        isAltDown = false
        altAlone = false
        close()
    }

    private fun onAlt(event: KeyEvent): Boolean = when (event.type) {
        KeyEventType.KeyDown -> {
            if (!isAltDown) {
                isAltDown = true
                altAlone = true
            }
            false
        }
        KeyEventType.KeyUp -> {
            val alone = altAlone
            isAltDown = false
            altAlone = false
            if (alone && enabled) {
                toggleKeyboardMode()
                true
            } else {
                false
            }
        }
        else -> false
    }

    private fun toggleKeyboardMode() {
        if (openMenu >= 0 || isKeyboardActive) {
            close()
        } else {
            isKeyboardActive = true
            highlightedMenu = stepMenu(-1, 1)
        }
    }

    /** The key of [event] as in a left-to-right bar: ← and → change places in a right-to-left one, whose titles run to the left. */
    private fun keyOf(event: KeyEvent): Key = when (event.key) {
        Key.DirectionLeft -> if (rtl) Key.DirectionRight else Key.DirectionLeft
        Key.DirectionRight -> if (rtl) Key.DirectionLeft else Key.DirectionRight
        else -> event.key
    }

    private fun onBarKey(event: KeyEvent): Boolean {
        when (keyOf(event)) {
            Key.DirectionLeft -> highlightedMenu = stepMenu(highlightedMenu, -1)
            Key.DirectionRight -> highlightedMenu = stepMenu(highlightedMenu, 1)
            Key.DirectionDown, Key.Enter, Key.NumPadEnter, Key.Spacebar -> open(highlightedMenu, fromKeyboard = true)
            Key.DirectionUp -> {
                open(highlightedMenu, fromKeyboard = true)
                if (path.isNotEmpty()) path[0] = step(menus[openMenu].items, -1, -1)
            }
            Key.Escape -> close()
            Key.Tab -> {
                close()
                return false
            }
            else -> {
                if (fireShortcut(event)) return true
                if (!event.isCtrlPressed && !event.isMetaPressed) openByMnemonic(event)
            }
        }
        return true // keyboard mode keeps other keys from the focused element, as a native menu bar does
    }

    private fun onMenuKey(event: KeyEvent): Boolean {
        val level = path.lastIndex
        val items = itemsAt(level)
        if (level < 0 || items == null) {
            close()
            return true
        }
        val active = path[level]
        when (keyOf(event)) {
            Key.DirectionDown -> path[level] = step(items, active, 1)
            Key.DirectionUp -> path[level] = step(items, active, -1)
            Key.MoveHome -> path[level] = step(items, -1, 1)
            Key.MoveEnd -> path[level] = step(items, -1, -1)
            Key.DirectionRight -> {
                val item = items.getOrNull(active)
                if (item is MenuBarItem.Submenu && item.isSelectable) openSubmenu(level, active, item, fromKeyboard = true) else switchMenu(1)
            }
            Key.DirectionLeft -> if (level > 0) path.removeAt(level) else switchMenu(-1)
            Key.Enter, Key.NumPadEnter, Key.Spacebar -> if (active >= 0) choose(level, active, fromKeyboard = true)
            Key.Escape -> if (level > 0) {
                path.removeAt(level)
            } else {
                val menu = openMenu
                close()
                isKeyboardActive = true
                highlightedMenu = menu
            }
            Key.Tab -> close()
            else -> if (!event.isCtrlPressed && !event.isMetaPressed) {
                val i = items.indexOfFirst { it.isSelectable && event.matchesMnemonic(it.mnemonic) }
                if (i >= 0) {
                    choose(level, i, fromKeyboard = true)
                } else if (event.isAltPressed) {
                    openByMnemonic(event)
                }
            }
        }
        return true // an open menu takes the keys, as a native one does
    }

    private fun switchMenu(direction: Int) {
        val next = stepMenu(openMenu, direction)
        if (next >= 0) open(next, fromKeyboard = true)
    }

    private fun openSubmenu(level: Int, index: Int, item: MenuBarItem.Submenu, fromKeyboard: Boolean) {
        while (path.size > level + 1) path.removeAt(path.lastIndex)
        path[level] = index
        path.add(if (fromKeyboard) step(item.items, -1, 1) else -1)
    }

    /** Chooses row [index] of open list [level]: opens a submenu, or closes the bar and runs the item. */
    internal fun choose(level: Int, index: Int, fromKeyboard: Boolean) {
        val item = itemsAt(level)?.getOrNull(index) ?: return
        if (!item.isSelectable) return
        if (item is MenuBarItem.Submenu) {
            openSubmenu(level, index, item, fromKeyboard)
            return
        }
        close()
        run(item)
    }

    private fun run(item: MenuBarItem) {
        when (item) {
            is MenuBarItem.Action -> item.onClick()
            is MenuBarItem.Toggle -> item.onCheckedChange(!item.checked)
            is MenuBarItem.Radio -> item.onClick()
            else -> Unit
        }
    }

    /** A click on title [index]: opens it, or closes it if it is the open one. */
    internal fun onTitleClick(index: Int) {
        if (openMenu == index) close() else open(index, fromKeyboard = false)
    }

    /** The pointer entered title [index]: while a menu is open, that menu opens instead. */
    internal fun onTitleHover(index: Int) {
        if (openMenu >= 0 && openMenu != index && menus.getOrNull(index)?.enabled == true) open(index, fromKeyboard = isKeyboardActive)
    }

    /** The pointer entered row [index] of list [level]: it becomes the active row; a submenu opens. */
    internal fun onRowHover(level: Int, index: Int) {
        if (path.size <= level) return
        if (path[level] == index && path.size > level + 1) return // its submenu is already open
        while (path.size > level + 1) path.removeAt(path.lastIndex)
        path[level] = index
        val item = itemsAt(level)?.getOrNull(index)
        if (item is MenuBarItem.Submenu && item.isSelectable) path.add(-1)
    }

    /** A press outside the open menu: closes it, unless it is on the bar (the title's click decides) or in a submenu. */
    internal fun onOutsidePress() {
        if (pointerOnBar || pointerInLevels.any { it > 0 }) return
        close()
    }

    /** A press anywhere in the window outside the bar while in keyboard mode with no menu open leaves the bar. */
    internal fun onWindowPress() {
        if (isKeyboardActive && openMenu < 0 && !pointerOnBar) close()
    }

    internal fun isSubmenuOpen(level: Int, index: Int): Boolean = path.size > level + 1 && path[level] == index

    /** The items of open list [level]: the open menu's, or the submenus' along [path]. */
    internal fun itemsAt(level: Int): List<MenuBarItem>? {
        var items = menus.getOrNull(openMenu)?.items ?: return null
        for (k in 0 until level) {
            val sub = items.getOrNull(path.getOrNull(k) ?: return null) as? MenuBarItem.Submenu ?: return null
            items = sub.items
        }
        return items
    }

    private fun menuWithMnemonic(event: KeyEvent): Int = menus.indexOfFirst { it.enabled && event.matchesMnemonic(it.mnemonic) }

    /**
     * Opens the menu whose mnemonic [event] is; while [collapsed], the Menu menu with that menu's submenu open on its
     * first item. True if one opened.
     */
    private fun openByMnemonic(event: KeyEvent): Boolean {
        if (!collapsed) {
            val i = menuWithMnemonic(event)
            if (i >= 0) open(i, fromKeyboard = true)
            return i >= 0
        }
        val items = menus.firstOrNull()?.items ?: return false
        val i = items.indexOfFirst { it.isSelectable && event.matchesMnemonic(it.mnemonic) }
        if (i < 0) return false
        open(0, fromKeyboard = true)
        openSubmenu(0, i, items[i] as MenuBarItem.Submenu, fromKeyboard = true)
        return true
    }

    private fun stepMenu(from: Int, direction: Int): Int {
        val n = menus.size
        if (n == 0) return -1
        var i = if (from < 0) (if (direction > 0) -1 else n) else from
        repeat(n) {
            i = ((i + direction) % n + n) % n
            if (menus[i].enabled) return i
        }
        return -1
    }

    private fun findShortcut(items: List<MenuBarItem>, event: KeyEvent): MenuBarItem? {
        for (item in items) {
            if (!item.isSelectable) continue
            if (item is MenuBarItem.Submenu) {
                findShortcut(item.items, event)?.let { return it }
            } else if (item.shortcut?.matches(event) == true) {
                return item
            }
        }
        return null
    }

    internal companion object {
        /** The next selectable item from [from] in [direction] (±1), wrapping; from -1 the first (or last); -1 if none. */
        fun step(items: List<MenuBarItem>, from: Int, direction: Int): Int {
            val n = items.size
            if (n == 0) return -1
            var i = if (from < 0) (if (direction > 0) -1 else n) else from
            repeat(n) {
                i = ((i + direction) % n + n) % n
                if (items[i].isSelectable) return i
            }
            return -1
        }
    }
}

/** True when this key event is the key of mnemonic [c] (letters and digits, by key code: Alt does not change it). */
private fun KeyEvent.matchesMnemonic(c: Char?): Boolean =
    c != null && key.nativeKeyCode == AwtKeyEvent.getExtendedKeyCodeForChar(c.uppercaseChar().code)

/** Remembers a [MenuBarState]. */
@Composable
public fun rememberMenuBarState(): MenuBarState = remember { MenuBarState() }

/**
 * For a [MenuBar] shown without a [BtWindow] (which wires this itself): passes every key event under this element
 * to [state] first, and leaves keyboard mode on a press outside the bar. Put it on the root of the window content.
 * Keys reach it only while something under it has focus; [BtWindow] uses the window's own key hook instead, which
 * also sees keys when nothing has focus.
 */
@Composable
public fun Modifier.menuBarKeys(state: MenuBarState): Modifier = this
    .onPreviewKeyEvent { state.onKeyEvent(it) }
    .menuBarPointer(state)

/** Leaves keyboard mode on a press outside the bar (see [MenuBarState.onWindowPress]). */
internal fun Modifier.menuBarPointer(state: MenuBarState): Modifier = pointerInput(state) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            if (e.type == PointerEventType.Press) state.onWindowPress()
        }
    }
}

/** Tracks whether the pointer is inside this element (for the outside-press rules of [MenuBarState]). */
internal fun Modifier.trackPointer(onChange: (Boolean) -> Unit): Modifier = pointerInput(onChange) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            when (e.type) {
                PointerEventType.Enter -> onChange(true)
                PointerEventType.Exit -> onChange(false)
                else -> Unit
            }
        }
    }
}

/**
 * A menu bar drawn in the window, as on Windows and Linux: the titles of [menus] in a row, each opening its list
 * under it with the [Menu] list's look (`surface-raised`, `shadow-overlay`, 32 px rows, shortcuts right-aligned
 * as key caps, a ✓ or ● column for toggles and radio items, a caret on submenus). [active] false draws the titles
 * in `ink-faint`, as for an inactive window. Titles are not Tab stops: the bar is reached with Alt or F10 (see
 * [MenuBarState.onKeyEvent]); a click opens or closes a menu, hovering another title while one is open switches to
 * it, and a press outside closes it. The bar's height comes from the layout it is placed in ([BtWindow] gives it
 * the title bar's, or `control-md` as a bar of its own).
 *
 * [collapsible] (library extension): when the titles do not fit the width the bar is given, they fold into one
 * title, Menu ([MenuBarSpec.COLLAPSED_LABEL]), whose list holds each menu as a submenu ([MenuBarItem.Submenu]) with
 * its mnemonic; Alt+mnemonic then opens Menu with that submenu open, and the other keys work as on any menu.
 * [MenuBarState.isCollapsed] says which form is shown. [BtWindow] makes its bar collapsible.
 */
@Composable
public fun MenuBar(
    menus: List<MenuBarMenu>,
    state: MenuBarState,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    collapsible: Boolean = false,
) {
    state.menus = menus
    state.enabled = btModalRegistry.openCount == 0
    state.rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val focusedBefore = remember { booleanArrayOf(windowFocused) }
    LaunchedEffect(windowFocused) {
        if (focusedBefore[0] && !windowFocused) state.windowDeactivated()
        focusedBefore[0] = windowFocused
    }
    if (!collapsible) {
        state.isCollapsed = false
        MenuBarTitles(menus, state, modifier, active)
        return
    }
    val measurer = rememberTextMeasurer()
    val style = Bt.type.bodySm
    // The titles' width, as MenuBarTitle lays them out: the label on one line and the padding either side.
    SubcomposeLayout(modifier) { constraints ->
        val padding = 2 * WindowSpec.MenuTitlePadding.roundToPx()
        val needed = menus.sumOf { measurer.measure(it.label, style, maxLines = 1, softWrap = false, density = this).size.width + padding }
        val collapse = constraints.hasBoundedWidth && needed > constraints.maxWidth
        state.isCollapsed = collapse
        val placeables = subcompose(collapse) {
            MenuBarTitles(if (collapse) state.menus else menus, state, Modifier, active)
        }.map { it.measure(constraints.copy(minWidth = 0)) }
        val w = (placeables.maxOfOrNull { it.width } ?: 0).coerceIn(constraints.minWidth, constraints.maxWidth)
        val h = (placeables.maxOfOrNull { it.height } ?: 0).coerceIn(constraints.minHeight, constraints.maxHeight)
        layout(w, h) { placeables.forEach { it.placeRelative(0, 0) } }
    }
}

/** The bar's row of titles ([menus] as shown: the given ones, or the one collapsed menu). */
@Composable
private fun MenuBarTitles(menus: List<MenuBarMenu>, state: MenuBarState, modifier: Modifier, active: Boolean) {
    Row(
        modifier.trackPointer { state.pointerOnBar = it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        menus.forEachIndexed { i, menu -> MenuBarTitle(state, i, menu, active) }
    }
}

/**
 * The menu bar as a bar of its own (under a native title bar on Windows and Linux): [MenuBar] `control-md` tall on
 * `surface` with a `line` rule under it. [collapsible] as for [MenuBar].
 */
@Composable
public fun MenuBarStrip(
    menus: List<MenuBarMenu>,
    state: MenuBarState,
    modifier: Modifier = Modifier,
    active: Boolean = true,
    collapsible: Boolean = false,
) {
    Box(modifier.height(WindowSpec.BarHeight).background(Bt.colors.surface).bottomRule(Bt.colors.line)) {
        MenuBar(menus, state, Modifier.fillMaxHeight(), active, collapsible)
    }
}

/** MenuBar words without a design-system source. */
public object MenuBarSpec {
    /** The one title a collapsed [MenuBar] shows: the word SiteHeader's narrow form uses for its button. */
    public val COLLAPSED_LABEL: String get() = Texts.navigation.menuBar.collapsedTitle
}

@Composable
private fun MenuBarTitle(state: MenuBarState, index: Int, menu: MenuBarMenu, active: Boolean) {
    val c = Bt.colors
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    LaunchedEffect(hovered) { if (hovered) state.onTitleHover(index) }
    val open = state.openMenu == index
    val marked = state.isKeyboardActive && state.highlightedMenu == index && !open
    val bg = when {
        open -> c.signalSoft
        hovered && menu.enabled || marked -> c.line
        else -> Color.Transparent
    }
    val fg = if (active && menu.enabled) c.ink else c.inkFaint
    Box(Modifier.fillMaxHeight()) {
        Box(
            Modifier
                .fillMaxHeight()
                .background(bg)
                .btFocusRing(marked, inset = true, keyboardOnly = false)
                .focusProperties { canFocus = false } // not a Tab stop: Alt or F10 reach the bar
                .clickable(source, indication = null, enabled = menu.enabled, role = Role.Button) { state.onTitleClick(index) }
                .semantics { if (open) collapse { state.close(); true } else expand { state.open(index, fromKeyboard = true); true } }
                .padding(horizontal = WindowSpec.MenuTitlePadding),
            contentAlignment = Alignment.Center,
        ) {
            MnemonicText(menu.label, menu.mnemonic, state.mnemonicsShown && menu.enabled, style = Bt.type.bodySm, color = fg)
        }
        AnchoredOverlay(
            open = open,
            onDismissRequest = { reason -> if (reason == OverlayDismissReason.OutsideClick) state.onOutsidePress() else state.close() },
            gap = WindowSpec.MenuGap,
            focusable = false, // keys stay with the window and reach MenuBarState.onKeyEvent; hover still reaches the bar
        ) {
            MenuBarList(state, level = 0, items = menu.items)
        }
    }
}

@Composable
private fun MenuBarList(state: MenuBarState, level: Int, items: List<MenuBarItem>) {
    DisposableEffect(state, level) { onDispose { state.pointerInLevels.remove(level) } }
    val marks = items.any { it is MenuBarItem.Toggle || it is MenuBarItem.Radio }
    MenuListFrame(Modifier.trackPointer { inside -> if (inside) state.pointerInLevels.add(level) else state.pointerInLevels.remove(level) }) {
        items.forEachIndexed { i, item ->
            if (item == MenuBarItem.Separator) MenuSeparator() else MenuBarRow(state, level, i, item, marks)
        }
    }
}

@Composable
private fun MenuBarRow(state: MenuBarState, level: Int, index: Int, item: MenuBarItem, marks: Boolean) {
    val submenu = item as? MenuBarItem.Submenu
    val shortcut = item.shortcut
    val label = item.label ?: return
    Box {
        ListBoxRow(
            Modifier
                .focusProperties { canFocus = false }
                .semantics {
                    when (item) {
                        is MenuBarItem.Toggle -> toggleableState = ToggleableState(item.checked)
                        is MenuBarItem.Radio -> toggleableState = ToggleableState(item.selected)
                        is MenuBarItem.Submenu -> if (state.isSubmenuOpen(level, index)) collapse { false } else expand { state.choose(level, index, fromKeyboard = true); true }
                        else -> Unit
                    }
                },
            active = state.path.getOrNull(level) == index,
            enabled = item.isSelectable,
            danger = (item as? MenuBarItem.Action)?.danger == true,
            onClick = { state.choose(level, index, fromKeyboard = false) },
            onHover = { state.onRowHover(level, index) },
            role = when (item) {
                is MenuBarItem.Toggle -> Role.Checkbox
                is MenuBarItem.Radio -> Role.RadioButton
                else -> Role.Button
            },
            trailing = when {
                submenu != null -> { { Caret(color = Bt.colors.inkMuted, angle = CaretDirection.Right.cssAngle) } }
                shortcut != null -> { { MenuShortcut(shortcut.label()) } }
                else -> null
            },
        ) {
            if (marks) {
                Box(Modifier.width(BtSpace.space4), contentAlignment = Alignment.Center) {
                    when {
                        item is MenuBarItem.Toggle && item.checked -> Glyph(WindowSpec.CHECK_GLYPH)
                        item is MenuBarItem.Radio && item.selected -> Glyph(BtGlyphs.NOMINAL)
                    }
                }
            }
            MnemonicText(label, item.mnemonic, state.mnemonicsShown, Modifier.weight(1f))
        }
        if (submenu != null && state.isSubmenuOpen(level, index)) {
            val padding = with(LocalDensity.current) { BtSpace.space1.roundToPx() }
            val parent = LocalParentSubmenu.current
            val provider = remember(padding, parent) { SubmenuPositionProvider(padding, parent) }
            PositionedOverlay(open = true, positionProvider = provider, onDismissRequest = {}, dismissOnOutsideClick = false) {
                CompositionLocalProvider(LocalParentSubmenu provides provider) { MenuBarList(state, level + 1, submenu.items) }
            }
        }
    }
}

/**
 * A submenu beside its row: to the right (the start side in RTL), or the other side when it does not fit; its
 * first row level with the parent row (up by the list's [listPaddingPx]); kept inside the window. A submenu of a
 * submenu that went to the other side goes on that way while it fits (as cascading menus do), instead of opening
 * back over the lists it came from ([parent]: the provider of the submenu it opens from, null for the first level).
 */
internal class SubmenuPositionProvider(private val listPaddingPx: Int, private val parent: SubmenuPositionProvider? = null) : PopupPositionProvider {
    /** True when the last placement went to the other side than the reading direction's. */
    var flipped: Boolean = false
        private set

    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val w = popupContentSize.width
        val h = popupContentSize.height
        val after = anchorBounds.right
        val before = anchorBounds.left - w
        val fitsAfter = after + w <= windowSize.width
        val fitsBefore = before >= 0
        val reversed = parent?.flipped == true
        val ltr = layoutDirection == LayoutDirection.Ltr
        val x = if (ltr != reversed) {
            if (fitsAfter || !fitsBefore) after else before
        } else {
            if (fitsBefore || !fitsAfter) before else after
        }
        flipped = (x == before) == ltr
        val y = anchorBounds.top - listPaddingPx
        return IntOffset(x.coerceIn(0, (windowSize.width - w).coerceAtLeast(0)), y.coerceIn(0, (windowSize.height - h).coerceAtLeast(0)))
    }
}

/** The provider of the submenu whose list this is (null outside a submenu): its side for the next level. */
internal val LocalParentSubmenu = staticCompositionLocalOf<SubmenuPositionProvider?> { null }

/** [label] on one line with its [mnemonic] letter (first match, any case) underlined while [show]. */
@Composable
internal fun MnemonicText(
    label: String,
    mnemonic: Char?,
    show: Boolean,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalBtTextStyle.current ?: Bt.type.bodySm,
    color: Color = Color.Unspecified,
) {
    val at = if (show && mnemonic != null) label.indexOfFirst { it.equals(mnemonic, ignoreCase = true) } else -1
    val text = if (at < 0) {
        AnnotatedString(label)
    } else {
        buildAnnotatedString {
            append(label)
            addStyle(SpanStyle(textDecoration = TextDecoration.Underline), at, at + 1)
        }
    }
    val c = color.takeOrElse { style.color.takeOrElse { btContentColor() } }
    BasicText(text, modifier.btProbe("bt-mnemonic"), style.merge(TextStyle(color = c)).forWords(label), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
}

/**
 * The [menus] in the macOS system menu bar (Compose's native `MenuBar`), for a window that draws no bar of its own:
 * actions, toggles (check items), radio items, separators and submenus, with their mnemonics, enabled states and
 * shortcuts ([MenuShortcut.primary] becomes ⌘; the system draws the glyphs). `danger` has
 * no native equivalent and is dropped. A label is only ever text, also one that begins with `<html>`.
 *
 * The menus are this window's (and those of the windows it owns): for windows without any, see [ApplicationMenuBar].
 */
@Composable
public fun FrameWindowScope.NativeMenuBar(menus: List<MenuBarMenu>) {
    ComposeMenuBar { NativeMenus(menus) }
}

/**
 * [label] as Swing's menus are given it: as it is, or, where Swing would take it for a page of HTML, with a zero-width
 * space before it, which nobody sees. A label can be a name the application did not choose (a file, a project), and
 * Swing lays out one that begins with `<html>` as HTML and loads the images in it, over the network too, when the
 * menu is built. (The items' `html.disable` property would have to be there before their text, and Compose makes them.)
 */
internal fun nativeMenuText(label: String): String = if (BasicHTML.isHTMLString(label)) "\u200B$label" else label

/**
 * [menus] as Swing's, for a window's menu bar ([NativeMenuBar]) and for the application's ([ApplicationMenuBar]).
 * Every label goes through [nativeMenuText].
 */
@Composable
internal fun MenuBarScope.NativeMenus(menus: List<MenuBarMenu>) {
    menus.forEach { m ->
        Menu(text = nativeMenuText(m.label), mnemonic = m.mnemonic, enabled = m.enabled) { NativeItems(m.items) }
    }
}

@Composable
private fun MenuScope.NativeItems(items: List<MenuBarItem>) {
    items.forEach { item ->
        when (item) {
            is MenuBarItem.Action -> Item(
                nativeMenuText(item.label), enabled = item.enabled, mnemonic = item.mnemonic, shortcut = item.shortcut?.toKeyShortcut(),
                onClick = item.onClick,
            )
            is MenuBarItem.Toggle -> CheckboxItem(
                nativeMenuText(item.label), item.checked, enabled = item.enabled, mnemonic = item.mnemonic, shortcut = item.shortcut?.toKeyShortcut(),
                onCheckedChange = item.onCheckedChange,
            )
            is MenuBarItem.Radio -> RadioButtonItem(
                nativeMenuText(item.label), item.selected, enabled = item.enabled, mnemonic = item.mnemonic, shortcut = item.shortcut?.toKeyShortcut(),
                onClick = item.onClick,
            )
            is MenuBarItem.Submenu -> Menu(nativeMenuText(item.label), enabled = item.enabled, mnemonic = item.mnemonic) { NativeItems(item.items) }
            MenuBarItem.Separator -> Separator()
        }
    }
}
