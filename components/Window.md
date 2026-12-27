# Window

Top-level windows with a BoxTheta frame: a title bar drawn in the design system's tokens with the application's menu bar inline, on Windows and Linux; the native frame and the system menu bar on macOS. One menu model serves both.

**Windows:** `BtWindow(onCloseRequest, state, title, icon, menuBar, dark, reducedMotion, decoration, visible, resizable, minimumSize, menuBarState, onPreviewKeyEvent, onKeyEvent, icons, content)` wraps Compose's `Window` and is used where that is, inside `application { }`. `BtDialogWindow(onCloseRequest, state, title, icon, dark, reducedMotion, decoration, visible, resizable = false, modal = true, onPreviewKeyEvent, onKeyEvent, icons, content)` wraps `DialogWindow`: document-modal when `modal` (owned by and above the window that opens it), modeless otherwise; its title bar has a close button only. Both provide `BtTheme(dark, reducedMotion)` and the overlay stack themselves, since a window is a new composition root: pass the theme the application uses. `dark` defaults to the system's appearance. `minimumSize` defaults to 480 × 320 dp.

**Decoration** (`BtWindowDecoration`):

| Value | macOS | Windows, Linux |
|---|---|---|
| `Auto` (default) | `Native` | `Custom` |
| `Native` | System frame; menus in the system menu bar | System frame; the menu bar drawn as a strip under it |
| `Custom` | BoxTheta title bar, menus in it | BoxTheta title bar, menus in it |
| `None` | Undecorated, nothing drawn: kiosk screens | The same |

**Title bar** (`WindowTitleBar(title, controls, modifier, icon, active, menuBar, windowMenuOpen, onWindowMenuOpenChange, buttonInteractions)`, also usable alone with any `WindowControls`): `control-md` tall on `surface` with a `line` hairline under it. In order: the icon (`space-4` square), the menu bar, the title in `body-sm`, then minimise, maximise / restore and close, each `control-lg` wide with JetBrains Mono glyphs (− □ ×; restore is two overlapping squares). Hover grounds a button in `line`, pressed in `line-strong`; close hovers in `fault` with `on-fault`, pressed `fault-soft` with `fault`. While the window is inactive the title, the menu titles and the glyphs are `ink-faint`. The buttons are not Tab stops (native caption buttons are not) but are buttons with names (Minimise, Maximise or Restore, Close) for assistive technology and UI tests. A custom frame that is neither maximised nor full screen has a 1 px `line-strong` border.

**Icons:** `icon` is one picture, `icons` (library extension) are pictures of the same icon for several sizes, in any order. A floating dock window has the ones of `DockLayout`'s `floatingIcons`.

| Given | The system (taskbar, window switcher) has | The drawn title bar shows |
|---|---|---|
| `icon` | That picture, drawn at whatever size is asked for | It |
| `icons` | Each picture at its own intrinsic size (192 px for a painter without one), and takes the one that suits it | The smallest that is at least `space-4` in the screen's pixels (16 at 100 %, 24 at 150 %), else the largest |
| Both | `icons` | `icon` |
| Neither | What the application sets as the window's `iconImages`, else Java's icon or the owner window's | None |

A native title bar shows what the system picks (Windows, Linux) or no icon (macOS).

**Pointer on the bar:** drag to move; a drag of a maximised window restores it under the pointer (at the same fraction across) and goes on moving. Double-click toggles maximise. A secondary click, or Alt+Space, opens the window menu (Restore, Minimise, Maximise, Close) as a `ContextMenu`. Full screen hides the bar.

## Menu bar

`menuBar` is a list of `MenuBarMenu(label, mnemonic, items, enabled)`. Items (`MenuBarItem`):

- `Action(label, onClick, shortcut, mnemonic, enabled, danger)`
- `Toggle(label, checked, onCheckedChange, shortcut, mnemonic, enabled)`: a check mark while on.
- `Radio(label, selected, onClick, shortcut, mnemonic, enabled)`: consecutive radios are a group; the application keeps one selected.
- `Submenu(label, items, mnemonic, enabled)`
- `Separator`

`MenuShortcut(key, shift, alt, primary = true, ctrl, meta)`: `primary` is ⌘ on macOS and Ctrl elsewhere; `ctrl` and `meta` ask for those keys literally. Shown right-aligned in the `Kbd` look as the platform writes it (⇧⌘M, Ctrl+Shift+M). Rows, separators and the list frame are `Menu`'s, at `Menu`'s sizes; a menu opens under its title with no gap.

The menus are data, rebuilt on each composition: a `checked` or `enabled` read from state is current when the menu opens.

**Keys** are read before the focused element sees them (the window's `onPreviewKeyEvent`), so shortcuts work wherever focus is, and focus does not move into the bar: leaving it leaves focus where it was.

| Key | Bar not active | Bar active (keyboard mode) | Menu open |
|---|---|---|---|
| Alt pressed and released alone | Activates the bar, first menu marked | Leaves | Closes, leaves |
| F10 | Activates | Leaves | Closes, leaves |
| Alt+mnemonic | Opens that menu, first item active | The same | Switches to that menu |
| ← → | – | Mark the previous / next menu (wrapping) | Open the previous / next menu; → opens a submenu, ← closes one |
| ↓, Enter, Space | – | Open the marked menu, first item active | ↓ ↑ move (wrapping, over separators and disabled items); Enter and Space choose |
| ↑ | – | Opens the marked menu, last item active | |
| Home, End | – | – | First, last item |
| A mnemonic letter | – | Opens that menu | Chooses that item (opens a submenu) |
| Esc | – | Leaves | Closes the innermost menu; at the top, back to the marked title |
| Tab | – | Leaves (Tab goes on) | Closes, leaves |
| A shortcut | Fires | Fires | Fires |

Mnemonics are underlined while Alt is held and while the bar is active. Disabled menus and items are skipped and never run, by key, click or shortcut. Choosing an item closes the menus and leaves the bar. Pointer: a click on a title opens or closes its menu; while one is open, hovering another title opens that one; a click outside closes them, and is not delivered (as with a native menu). The bar ignores keys while a modal `Dialog` is open. `MenuBarState` (`rememberMenuBarState()`) exposes the state for tests and for drawing the bar elsewhere (`MenuBar`, `Modifier.menuBarKeys`).

**macOS:** with the native frame, the menus become Compose's `MenuBar` in the system menu bar: actions, check items, radio items, submenus and separators, shortcuts with ⌘. Mnemonics are not shown there (macOS has none). Nothing is drawn in the window. The native title bar follows the theme only through `apple.awt.application.appearance`, which AWT reads once at start-up: set it to `system` before any AWT call (the gallery does); a window cannot then follow a later in-app theme switch.

A label is always text. The menus on macOS are Swing's, which lays out a label that begins with `<html>` as a page and fetches the images in it; such a label (a file can be named so) gets a zero-width space before it, in the system menu bar only.

**In a window that this one owns** (library extension): while a floating dock window or a `BtDialogWindow` that is not modal has the keyboard, a shortcut in the menus of the window that owns it runs too, on every system: after the focused element, the window's content and its `onKeyEvent` have had the key and not used it. In a modal dialog none does: it waits for its answer. For the menus in the system menu bar that also goes for a Compose `Window` with a `MenuBar` of its own around a `DockLayout`.

**Windows without menus on macOS:** the menus in the system menu bar are those of the window in front, or of the outermost window that owns it (a dialog, a floating dock window). One that has none, such as a settings window, leaves the bar with the application's own menu only. `ApplicationMenuBar(menus)` (library extension), used once and directly inside `application { }`, gives the bar the application's menus then, and also while no window is on screen:

```kotlin
application {
    ApplicationMenuBar(menus)
    BtWindow(::exitApplication, title = "Editor", menuBar = menus) { … }
    if (settings) BtWindow({ settings = false }, title = "Settings") { … }
}
```

A window with a `menuBar` keeps its own, which may be the same list. The menus follow the list as a window's do, and go when the composable leaves the composition. A shortcut runs once: from the window's own menus where it has some, else from these, after the focused element has had the key; in a modal dialog these do not run. Not automatic, since a window without a `menuBar` may mean to have none, and only the application knows which menus are its. On Windows and Linux it does nothing: there the menus are drawn in the windows that have them.

## How the custom frame works

The window is undecorated (Compose's `WindowDecoration.Undecorated`); everything else is plain AWT and Compose:

- **Move:** `Window.setLocation` from the pointer's screen position on each OS drag event. Compose's synthetic moves (sent when the window moves under the pointer) are ignored.
- **Resize:** Compose's own edge resizer for undecorated windows (an 8 dp band inside the edges and corners; it sets the resize cursor and follows the pointer). It is turned off while maximised and for windows that are not resizable. `minimumSize` sets the AWT minimum, which it respects.
- **Maximise:** the window manager's maximised state (`Frame.MAXIMIZED_BOTH`) where AWT says it is supported. On Windows the frame's maximised bounds are first set to the screen's work area, as an undecorated window would otherwise cover the taskbar. Where it is not supported (an X server with no window manager) the window is set to the work area's bounds and the old bounds are kept for restore.
- **Minimise:** `Frame.ICONIFIED`; the button is not drawn where AWT says the state is unsupported.
- **Active:** Compose's window focus.

## Limits

What an undecorated window loses, and what is recovered:

| | Windows 11 | Linux | Recovered here |
|---|---|---|---|
| Snap layouts (hover on maximise) | Lost | – | No: needs `WM_NCHITTEST` returning `HTMAXBUTTON`, native code or JBR's custom title bar |
| Aero snap (drag to an edge), shake | Lost: the move is ours, not the system's | Compositor moves are lost the same way | No: needs a system move (`WM_NCLBUTTONDOWN`/`HTCAPTION`, `_NET_WM_MOVERESIZE`), native code or JBR |
| Alt+Space system menu | Lost | Lost | Our own window menu on Alt+Space and secondary click |
| Rounded corners, shadow | Lost (square, no shadow) | Lost | No: needs DWM attributes (native) |
| Maximised bounds | Would cover the taskbar | Depends on the window manager | `maximizedBounds` set to the work area on Windows |
| Edge resize | Lost | Lost | Compose's resizer (inside the window, not outside it as on Windows 11) |
| Double-click to maximise | Lost | Lost | Yes |
| Window-manager keyboard (Win+arrows, Super+drag) | Not observed: expected to act on the frame state, without snapping | Depends on the window manager | Unverified |

- On Linux the window manager or compositor decides much of this. Under Wayland, AWT runs through XWayland: the window is an X11 window, positions are XWayland's, and moving it with `setLocation` may be refused or ignored by the compositor. Linux was not tried.
- JetBrains Runtime has a custom title bar API (`JBR.getWindowDecorations()`) that keeps snap layouts, system moves and the native resize border. It needs the JBR JDK and is not used: the library runs on any JDK 25.
- Not tried on Windows: neither built nor run there, so the custom frame, maximised bounds against the taskbar, HiDPI drag and the Windows rows above are expectations from AWT's and Compose's sources, not observations.
- On macOS, `Custom` (only on request) gives a borderless window: no traffic lights, no system full-screen button, and minimise does iconify it.
- A drag by touch moves with the touch's screen position only if AWT delivers it as a mouse.
- The window menu has no Move and Size entries (keyboard moving and resizing).
- Compose's resizer follows `MouseInfo`, so it cannot be driven by posted events: the real-window test checks that it is on and off, not a resize.
- `ApplicationMenuBar` is AWT's default menu bar (`Desktop.setDefaultMenuBar`), which macOS changes to as a window comes to the front: one that is added or removed while a window without menus is in front shows, or goes, at the next change of window. Its items can be chosen with the pointer while a modal dialog without an owner is open (AWT disables only the menus of a window). All this is read from AWT's sources (JDK 25), not observed.
- In a floating dock window or a dialog that is not modal, only the shortcuts of the owner's menus work, not Alt, F10 or Alt+letter: those are the bar's, which is in the other window.
- The menu bar does not overflow: menus that do not fit the bar are clipped.

## Tests

`MenuBarTest` (every key above, mnemonics, shortcuts without bar focus, disabled items, toggles, radios, submenus, pointer) and `WindowTitleBarTest` (buttons, names, Tab order, double-click, drag, window menu, inactive ink) run headless with fake `WindowControls`. `NativeMenuBarTest` (labels as text) and `ApplicationMenuBarTest` (entries, states, actions, changes, shortcuts, leaving) build the Swing menus in no window, and `WindowIconsTest` the pictures of a window. `OwnerMenusTest` looks a shortcut up in Swing's menus and in drawn ones. `CustomFrameWindowTest` opens a real undecorated `BtWindow` with posted AWT mouse events (no `java.awt.Robot`) and checks the frame, a drag move, maximise and restore, double-click, close and minimise; `OwnerMenusWindowTest` presses shortcuts in floating windows and dialogs, `WindowIconsWindowTest` reads the pictures of real windows, and `ApplicationMenuBarWindowTest` (macOS) presses a shortcut in windows with and without menus. They run in `./gradlew :components:windowTest` and are skipped headless.
