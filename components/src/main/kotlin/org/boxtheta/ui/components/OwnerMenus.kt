package org.boxtheta.ui.components

import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.type
import java.awt.Component
import java.awt.Dialog
import java.awt.Window
import javax.swing.JFrame
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.KeyStroke

// The shortcuts of a window's menus in the windows that it owns and that do not block it: floating dock windows and dialogs
// that are not modal. A key goes to one window only, and neither Swing nor a drawn menu bar looks further than that.

/** The menus that the [BtWindow] around draws itself, null outside of one and in a modal dialog. */
internal val LocalOwnerMenus: ProvidableCompositionLocal<MenuBarState?> = staticCompositionLocalOf { null }

/**
 * Runs the item whose shortcut [event] is in the menus of the window that owns [window]: those that are Swing's (in the
 * system menu bar on macOS), else the [drawn] ones. False when nothing ran. For a key that [window] had no use for. Alt and
 * F10, which open a drawn bar, stay with the window that has it.
 */
internal fun runOwnerShortcut(window: Window?, drawn: MenuBarState?, event: KeyEvent): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    var owner = window?.owner
    while (owner != null) {
        if (owner is Dialog && owner.isModal) return false // it waits for its answer, and so do the menus behind it
        val bar = (owner as? JFrame)?.jMenuBar
        if (bar != null) {
            @OptIn(ExperimentalComposeUiApi::class)
            return event.awtEventOrNull?.let(bar::runShortcut) ?: false
        }
        owner = owner.owner
    }
    return drawn?.fireShortcut(event) ?: false
}

/**
 * Runs the first item of this bar whose accelerator [event] is, as Swing does for a key in the bar's own window: by the code
 * that the keyboard's layout gives the key, or else by the key's own; not an item that is disabled or in a disabled menu.
 */
internal fun JMenuBar.runShortcut(event: java.awt.event.KeyEvent): Boolean {
    val strokes = listOf(event.extendedKeyCode, event.keyCode).distinct().map { KeyStroke.getKeyStroke(it, event.modifiersEx, false) }
    fun find(components: Array<Component>, stroke: KeyStroke): JMenuItem? = components.firstNotNullOfOrNull { c ->
        when {
            !c.isEnabled -> null
            c is JMenu -> find(c.menuComponents, stroke)
            c is JMenuItem && c.accelerator == stroke -> c
            else -> null
        }
    }
    val item = strokes.firstNotNullOfOrNull { find(components, it) } ?: return false
    item.doClick(0)
    return true
}
