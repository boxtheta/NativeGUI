# Drawer

A `Dialog` docked to one edge of the window, for detail or editing beside the view it came from.

**Props:** `open`, `onClose`, `title`, `children`, `actions` (buttons in the footer), `side` (`right` default, or `left`), `inline` (renders in the page flow, for documentation).

The native `dialog` element shown modally, so focus is trapped, Esc closes, and the page behind is covered by `overlay-scrim`. 420 px wide at most, the full height of the window, square against its edge. It enters with a 160 ms slide, cut under reduced motion. The body scrolls; the title and the actions stay in place.

Use it when the reader needs the list or table behind for reference while working on one item: a row's details, a value's editor. Use `Dialog` for a short question or confirmation. One drawer at a time, and never a drawer over a dialog. Put the primary action last in `actions`.

`initialFocus` is the `id` of a control inside the drawer to focus when it opens, as on `Dialog`: an editor's first field rather than the ×. If nothing inside has that id, the browser's choice stands; with `inline` it has no effect.

Desktop (Compose): [Drawer.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Drawer.kt)
