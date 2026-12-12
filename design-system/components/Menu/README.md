# Menu

A button that opens a list of actions (ARIA `menu` pattern).

**Props:** `label` (trigger text), `items` — `[{ id, label, shortcut?, danger?, disabled?, onSelect? } | { id, label, items, disabled? } | { separator: true }]`, `onSelect(id)`, `open` / `onOpenChange` (controlled; omit for uncontrolled), `align` (`start` | `end`), `variant`, `size` of the trigger.

**Behaviour:** click toggles; opening focuses the first item; ↑/↓ move, Esc closes and returns focus to the trigger; clicking outside closes. Items highlight with `signal-soft` and a 2 px `signal` edge. Floating surface uses `shadow-overlay` and `z-dropdown`.

Use for secondary actions only — navigation belongs in SiteHeader or Tabs.

**Submenus.** An item with `items` is a submenu row: a right chevron in `ink-muted` instead of a shortcut, `aria-haspopup="menu"` and `aria-expanded`. → , Enter or Space open its list beside the row and focus its first enabled item; the pointer opens it on entering the row, with no delay. In the submenu ↑ / ↓ move and wrap, Home / End go to the first and last item, ← or Esc close that level only and put focus back on the row. While a submenu is open its row keeps the selection mark. Moving the pointer onto another row closes the open submenu after 250 ms, so the pointer can cross other rows on its way into it. The list opens to the right of its row with its first item level with the row; when it does not fit it opens to the left, and deeper levels go on that way while they fit; it moves up to stay inside the window. An action chosen in a submenu runs as one of the menu's own: its `onSelect`, then the menu's `onSelect` with its id, and the whole menu closes. A submenu row with `disabled` is dimmed and does not open. Submenus work the same in `ContextMenu` and in `MenuBar`.

Keep submenus to one level where you can, two at most; a submenu holds related choices (a theme, an export format), never the only copy of a frequent action.

Desktop (Compose): [Menu.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Menu.kt)
