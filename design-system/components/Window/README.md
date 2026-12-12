# Window

A top-level desktop window with the BoxTheta frame: a title bar drawn from the tokens, with the application's menu bar inline and the window buttons at its end.

It is a desktop (Compose) component and has no web implementation in this system: nothing in `bundle.js` or `index.d.ts`. The preview is a picture of the desktop render in both themes, light and dark split on a diagonal.

**Parameters (Kotlin):** `BtWindow(onCloseRequest, state, title, icon, menuBar, dark, reducedMotion, decoration, visible, resizable, minimumSize, menuBarState, onPreviewKeyEvent, onKeyEvent, content)` in place of Compose's `Window`; `BtDialogWindow(…, resizable, modal, …)` for a tool window or dialog, document-modal while `modal` (the default), with a close button only. `menuBar` is a list of `MenuBarMenu(label, mnemonic, items, enabled)`; items are `MenuBarItem.Action`, `Toggle`, `Radio`, `Submenu` and `Separator`, with an optional `MenuShortcut`. `decoration` (`BtWindowDecoration`): `Auto` (default) is `Native` on macOS, where the menus go to the system menu bar, and `Custom` on Windows and Linux; `None` draws no frame, for kiosk screens, and menu shortcuts still work.

**Anatomy.** The title bar is `control-md` (36 dp) high on `surface`, with a `line` hairline under it. From the start: the icon (`space-4` square; without one, a `space-2` gap), the menu titles, the title in `body-sm`, then minimise, maximise or restore, and close, each `control-lg` (44 dp) wide, drawn as JetBrains Mono glyphs at 16 sp: − □ ×, restore as two overlapping squares. A custom frame that is neither maximised nor full screen has a `stroke-hairline` border in `line-strong`; full screen hides the bar and the border.

Hover grounds a button in `line`, pressed in `line-strong`; close hovers in `fault` with an `on-fault` ×, pressed `fault-soft` with a `fault` ×. An open menu title is `signal-soft`; a hovered title, or one marked from the keyboard, is `line`. In an inactive window the title, the menu titles and the glyphs are `ink-faint`. The lists are `Menu`'s, hanging from the bar with no gap: ✓ on a checked toggle, ● on the selected radio item, a caret on a submenu, shortcuts right-aligned in the `Kbd` look as the platform writes them (⇧⌘M, Ctrl+Shift+M). The window menu (Restore, Minimise, Maximise, Close) is a `ContextMenu`. When the menus do not fit beside the buttons and a `space-12` drag area, they fold into one title, Menu.

**Keyboard.** The bar reads keys from the window's own hook before the focused element does, so focus never moves into it. Menu titles and window buttons are not Tab stops; the buttons are named for assistive technology.

- Alt pressed and released alone, or F10: marks the first menu; again, leaves. Mnemonics are underlined while Alt is held and while the bar is active.
- Alt + mnemonic: opens that menu, first item active.
- Bar active: ← → mark the previous or next menu; ↓, Enter or Space open it, ↑ on its last item; a mnemonic letter opens that menu; Esc leaves; Tab leaves and moves on.
- Menu open: ↑ ↓ move, wrapping over separators and disabled items; Home / End; Enter or Space choose; → opens a submenu, else the next menu; ← closes a submenu, else opens the previous menu; a mnemonic letter chooses; Esc closes one level, then returns to the marked title; Tab closes.
- A shortcut fires wherever focus is. Alt+Space opens the window menu of a custom frame.

The bar ignores keys while a modal `Dialog` is open. Disabled menus and items never run, by key, click or shortcut.

**Pointer.** Drag the bar to move the window; dragging a maximised window restores it under the pointer. Double-click toggles maximise; a secondary click opens the window menu. A click on a title opens or closes its menu; while one is open, hovering another title opens that one; a click outside closes them and is not delivered. A custom frame resizes from an 8 dp band inside its edges, down to `minimumSize` (480 × 320 dp by default).

Use `BtWindow` for every window of a desktop application and `BtDialogWindow` for its secondary windows. Each window is a new composition root: pass the theme the application uses (`dark`, `reducedMotion`). The menus are data rebuilt on each composition; the application keeps the state of toggles and radio groups. On macOS the native title bar follows the system appearance only if `apple.awt.application.appearance` is `system` before AWT starts. An undecorated window on Windows 11 loses snap layouts, drag-to-edge snap, rounded corners and the shadow.

Desktop (Compose): [Window.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Window.kt), [WindowTitleBar.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/WindowTitleBar.kt)
