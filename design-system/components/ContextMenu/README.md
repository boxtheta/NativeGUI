# ContextMenu

The `Menu` list opened at a point: on right-click, or wherever the app places it.

**Props:** `items` (the same items as `Menu`: `{ id, label, shortcut?, danger?, disabled?, onSelect? }`, a submenu `{ id, label, items, disabled? }` or `{ separator: true }`), `onSelect(id)`, `label` (accessible name, default "Context menu"), `children` (the region that opens it), or instead of children `position` (`{ x, y }` in viewport px, `null` when closed) with `onClose`.

Two ways to use it. Wrap a region and the menu opens on right-click and on the context-menu key, at the pointer or under the focused element. Or render it with `position` and no children, which is how a `TreeView` or `DataTable` row opens it from its own handler. It stays inside the viewport, takes focus on its first item, and gives focus back when it closes. ↑ / ↓ / Home / End move, Esc and Tab close, as do a click outside, a scroll and a resize.

A context menu is a shortcut, never the only way to reach an action: every item must also be available from a visible control. Keep it to about seven items, destructive ones last and marked `danger`. The list is positioned with `position: fixed`, so do not place it inside a transformed ancestor.

Submenus behave as in `Menu`: → , Enter or Space open a submenu row's list beside it on its first item, the pointer opens it on entering the row, ← or Esc close that level only (Esc in the first list closes the menu), and the list opens to the left when it does not fit to the right. Tab closes the whole menu from any level. An action chosen in a submenu runs its `onSelect`, then the menu's `onSelect`, and the menu closes.

Desktop (Compose): [ContextMenu.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/ContextMenu.kt), [Menu.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Menu.kt)
