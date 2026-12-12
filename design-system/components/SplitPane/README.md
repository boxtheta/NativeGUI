# SplitPane

Two panes side by side, or one above the other, with a divider the reader can move.

**Props:** `children` (exactly two), `orientation` (`horizontal` default: left and right; `vertical`: top and bottom), `size` / `defaultSize` (280) / `onSizeChange(px)` (the first pane's width or height), `min` (120), `max` (640), `label` (accessible name of the divider, default "Resize panes").

The divider is a `line` hairline with an 8 px grab area. It turns `ink` on hover and `signal` when focused. Drag it, or focus it and press the arrow keys (16 px a step, 64 px with Shift), Home and End for the limits; a double-click returns to `defaultSize`. It is a `role="separator"` with the current size as its value. Each pane scrolls on its own.

The component fills its parent's height, so give the parent one. Use it for a navigator beside its content: a `TreeView` and a `DataTable`, a file list and an editor. The first pane is the fixed one; the second takes the rest. Keep the size per reader with `onSizeChange`. Below `bp-md`, stack the panes instead of splitting.
