package org.boxtheta.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.window.setContent
import org.boxtheta.ui.theme.BtPlatform
import org.jetbrains.skia.impl.Library
import java.awt.Component
import java.awt.Desktop
import java.awt.Dialog
import java.awt.Frame
import java.awt.KeyEventPostProcessor
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.KeyEvent
import javax.swing.JMenuBar
import javax.swing.KeyStroke
import javax.swing.SwingUtilities

/**
 * The application's [menus] in the macOS system menu bar for the windows that have none of their own (library
 * extension): settings, an About window, a tool window. Without it such a window in front leaves the menu bar with the
 * application's own menu only. Use it once, directly inside `application { }`, beside the windows:
 *
 * ```
 * application {
 *     ApplicationMenuBar(menus)
 *     BtWindow(::exitApplication, title = "Editor", menuBar = menus) { … }
 *     if (settings) BtWindow({ settings = false }, title = "Settings") { … }
 * }
 * ```
 *
 * macOS shows these menus while the window in front has no menu bar and is not owned by one that has (a dialog or a
 * floating dock window shows its owner's), and while the application has no window on screen. A [BtWindow] with a
 * `menuBar` keeps its own. The menus follow [menus] as a window's do (labels, `enabled`, `checked`, shortcuts, actions)
 * and go when this leaves the composition. Their shortcuts work in the windows that show them, after the focused
 * element has had the key, but not in a modal dialog.
 *
 * On Windows and Linux, where each window draws its menus, this does nothing: a window without a `menuBar` has none.
 * Nor does it on macOS in an application that keeps Swing's menus out of the system menu bar
 * (`skiko.rendering.useScreenMenuBar` set to `false`).
 */
@Composable
public fun ApplicationMenuBar(menus: List<MenuBarMenu>) {
    if (systemHasDefaultMenuBar && menusGoToTheSystem()) ApplicationMenuBar(menus, Desktop.getDesktop()::setDefaultMenuBar, ::showsDefaultMenuBar)
}

/** [ApplicationMenuBar] with [show] in the system's place (null: no default menu bar) and [isShownOver] as [DefaultMenuBar]'s. */
@Composable
internal fun ApplicationMenuBar(menus: List<MenuBarMenu>, show: (JMenuBar?) -> Unit, isShownOver: (Component) -> Boolean) {
    val current by rememberUpdatedState(menus)
    val parent = rememberCompositionContext()
    DisposableEffect(Unit) {
        val bar = DefaultMenuBar(isShownOver)
        val composition = bar.setContent(parent) { NativeMenus(current) }
        val keys = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        show(bar)
        keys.addKeyEventPostProcessor(bar)
        onDispose {
            keys.removeKeyEventPostProcessor(bar)
            show(null)
            composition.dispose()
        }
    }
}

/** True on macOS with a display: the one system with a menu bar for windows that have none. */
private val systemHasDefaultMenuBar: Boolean by lazy {
    BtPlatform.isMac && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_MENU_BAR)
}

/**
 * True if Swing's menus go to the system menu bar, as AWT asks it of a menu bar (`AquaMenuBarUI`): it refuses a default
 * menu bar in an application where they do not, with an [IllegalStateException]. Skiko, Compose's graphics library, sets
 * the property when it is loaded, which can be as late as with the first window: so it is loaded here first.
 */
internal fun menusGoToTheSystem(): Boolean {
    Library.staticLoad()
    return java.lang.Boolean.getBoolean("apple.laf.useScreenMenuBar")
}

/**
 * The menu bar the system shows for windows without one. It is in no window, and that is why it handles its shortcuts
 * itself: AWT leaves a shortcut pressed in one of its windows to Swing (so that it does not run twice), and Swing asks
 * only the menu bar of that window. A key comes here after the window and its focused element have had it, unused
 * ([KeyEvent.isConsumed]), and runs its item when [isShownOver] says that the component it went to is in a window over
 * which this bar shows; a window with menus of its own has then had its turn and is left alone.
 */
internal class DefaultMenuBar(private val isShownOver: (Component) -> Boolean) : JMenuBar(), KeyEventPostProcessor {
    override fun postProcessKeyEvent(e: KeyEvent): Boolean {
        if (e.id != KeyEvent.KEY_PRESSED || e.isConsumed || !isShownOver(e.component)) return false
        // As Swing looks a key up in a window's menu bar: by the layout's own code first (JComponent.processKeyBindings).
        val ran = listOf(e.extendedKeyCode, e.keyCode).distinct().any { code ->
            processKeyBinding(KeyStroke.getKeyStroke(code, e.modifiersEx, false), e, WHEN_IN_FOCUSED_WINDOW, true)
        }
        if (ran) e.consume()
        return ran
    }
}

/**
 * True if macOS shows the default menu bar while the window of [component] is in front, and that window may use it. A
 * window shows the menu bar of its outermost owner, itself if it has none, and the default one when that owner has no
 * menu bar or is not on screen (AWT's `AWTWindow.activateWindowMenuBar`). A modal dialog waits for its answer: the
 * application's shortcuts are not for it.
 */
private fun showsDefaultMenuBar(component: Component): Boolean {
    var window = component as? Window ?: SwingUtilities.getWindowAncestor(component) ?: return false
    while (true) {
        if (window is Dialog && window.isModal) return false
        window = window.owner ?: break
    }
    val frame = window as? Frame ?: return true
    return !frame.isVisible || frame.extendedState and Frame.ICONIFIED != 0 || frame.menuBar == null
}
