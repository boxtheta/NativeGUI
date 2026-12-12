# MenuBar

An application menu bar: the titles of the app's menus in a row along the top of a tool window, each opening a `Menu` list (ARIA `menubar` pattern).

**Props:** `menus` — `[{ id?, label, mnemonic?, disabled?, items }]`, where `items` are `Menu` items (`{ id, label, shortcut?, danger?, disabled?, onSelect?, mnemonic? }`, a submenu `{ id, label, items, disabled?, mnemonic? }`, or `{ separator: true }`); `onSelect(id)`; `label` (accessible name, default "Application menu"); `collapsible`; `className`.

`control-md` (36 px) tall on `surface` with a `line` rule under it. Titles are `body-sm` in `ink` with `space-2` either side; a hovered title steps to `line`, the open one to `signal-soft`, a disabled one is `ink-faint` and cannot be opened. A menu hangs from the bar's lower edge with no gap and is the `Menu` list: `surface-raised`, `shadow-overlay`, 32 px rows, shortcuts right-aligned as `Kbd` caps, a right chevron on submenu rows. The list stays inside the window.

**Keyboard.** The bar is one Tab stop. On a title: ← / → move to the previous and next title (wrapping, skipping disabled ones), Home / End to the first and last; ↓, Enter or Space open the menu on its first item, ↑ on its last; a letter opens the menu whose mnemonic it is, else moves to the next title that starts with it. In an open menu: ↑ / ↓ move and wrap, Home / End go to the first and last item, → opens a submenu row, else the next menu; ← closes a submenu, else opens the previous menu; Enter or Space choose; Esc closes one level, then the menu, and puts focus on its title; Tab closes the menu. A letter chooses the item whose mnemonic it is, else moves to the next item that starts with it. From anywhere in the page, Alt + a menu's mnemonic opens that menu on its first item, and F10 moves focus to the first title; F10 or Esc there go back to where focus was. With more than one bar in the page, these keys go to the bar that holds focus, else to the first. Mnemonic letters are underlined while Alt is held and while the bar is used from the keyboard. Choosing an item closes the bar, runs the item's `onSelect` and then the bar's `onSelect` with its id; focus goes back to where it was before Alt or F10, else to the title.

**Pointer.** A click on a title opens or closes its menu; while one is open, moving onto another title opens that one. A click outside closes it. Submenus open on hover, as in `Menu`.

**Collapsing.** With `collapsible`, when the titles do not fit the bar's width they fold into one title, Menu, whose list holds each menu as a submenu with its mnemonic; Alt + mnemonic then opens Menu with that submenu open on its first item. The bar unfolds when there is room again.

`shortcut` is shown, not bound: the app handles its own key shortcuts. Use one menu bar per window, at its top edge; a menu holds commands, never navigation, which belongs in a `Sidebar` or `Tabs`. Give every menu and frequent item a mnemonic, unique within its list. Keep the titles to single words in sentence case: File, Edit, View, Help.

Desktop (Compose): [MenuBar.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/MenuBar.kt)
