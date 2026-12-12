# TableEditor

A spreadsheet-like grid of typed text cells, edited in place.

It is a desktop (Compose) component and has no web implementation in this system: nothing in `bundle.js` or `index.d.ts`. The preview is a picture of the desktop render in both themes, light and dark split on a diagonal.

**Parameters (Kotlin):** `table` (`Table`), `onEdit(TableEdit)`, `modifier`, `history` (`TableHistory`), `label` (default "Table editor"), `toolbar`, `statusBar`, `enabled`, `readOnly`, `columnsEditable`, `rowsEditable`, `maxRows`, `firstRowNumber`, `zebra`, `maxVisibleRows` (default 12), `onImportRequest`, `onExportRequest`, `view` (`TableEditorView`). The state form is `TableEditor(state, …)` with `rememberTableEditorState(initial, filter)`.

It is for small tables an application holds in memory, such as a few dozen rows in a dialog, and stays responsive at 10,000 rows × 20 columns. Each `TableColumn(id, name, type, width, editable, required)` has a type: `Text`, `Number` (an exact `BigDecimal`, with `min`, `max`, `decimals`), `Choice(options)`, `Boolean` (a checkbox) or `Custom` (the application's own `validate`). Cells are always text, kept as typed: text that does not fit its column is marked, never refused. The application owns the table: every change is one `TableEdit` passed to `onEdit`, applied, changed or ignored; an ignored edit is announced, "Edit refused". It is not a list of records with sorting and activation: that is `DataTable`.

**Anatomy.** Toolbar, grid, status bar. The `Toolbar`, in small controls: Undo (↩) and Redo (↪) `IconButton`s; Add row, Add column and Delete as ghost `Button`s; move rows up and down; Import CSV and Export at the end, shown only when `onImportRequest` / `onExportRequest` are given. The grid is the `DataTable` look made dense: rows and header `control-sm` (28 dp) high, rule included, cells padded `space-2` across, `line` rules between rows and columns, on `surface`. Text is `body-sm` on a 20 dp line, numbers right-aligned in `data`, `Custom` monospace columns in `code`. The header is `surface-raised` with an `ink` rule below; each column shows its name in the `label` style at 11 sp in `ink-muted` and its type in `ink-faint`. The row-number gutter is `surface-raised`, numbers in `data`, `ink-faint` (`ink` for the active and selected rows); the last line, `+` and "New row", appends a row. The active cell has a 2 dp `signal` outline; a range is `signal-soft`, marked in the gutter and header too. An invalid cell has a `fault` hairline outline and `fault` ink. Checkbox cells use `CheckboxMark`; the context menu is a `ContextMenu`; a table with no columns is an `EmptyState`. `zebra` alternates `table-zebra-a` and `table-zebra-b`. The `StatusBar` names the active cell, the selection size, the first invalid cell, the last refusal, and "N rows, M columns". Disabled is 40 % opacity; there is no animation.

**Keyboard.** The grid is one Tab stop: when no cell is edited, Tab and Shift + Tab leave it.

| Key | Does |
| --- | --- |
| ← → ↑ ↓, Home / End, Page Up / Page Down | Moves the active cell; Shift extends the range. Cmd/Ctrl + arrow: to the first or last row or column. Cmd/Ctrl + Home / End: the first or last cell. |
| Typing | Replaces the active cell's text; on the new-row line, appends a row. |
| Enter, F2 | Edits the cell, keeping its text; opens a choice list; toggles a checkbox. |
| Enter / Tab (editing) | Commits and moves down / right; Shift: up / left. ↑ ↓ commit and move; ← → too in a cell started by typing. |
| Esc | Editing: drops the change. Else collapses a range, else passes to the dialog around. |
| Delete, Backspace | Empties the selected cells. |
| Space | Checkbox: sets the range's checkboxes to the opposite of the active one. Choice: opens the list. |
| Alt + ↑ / ↓ | Moves the selected rows. |
| Cmd/Ctrl + Z; Shift + Cmd/Ctrl + Z, Cmd/Ctrl + Y | Undo; redo. |
| Cmd/Ctrl + A, C, X, V | Select all; copy as tab-separated text; cut; paste (one value fills a range; rows past the last are added up to `maxRows`). |

In a choice list, ↑ ↓ move, Enter or Space pick, Esc closes.

**Pointer.** A click makes a cell active; a drag selects a range; Shift-click extends; a double-click edits. A click on a row number or a header selects the row or column; double-click a header to rename it; drag a header's right border to resize (not below 40 dp). A secondary click opens the context menu: insert, move and delete rows and columns, copy, paste, clear, rename, and the column's type.

Use it where people edit a short table of typed values. The application reads and writes files: `Table.fromCsv` and `toCsv` convert, and the toolbar buttons only call back. `columnsEditable = false`, `rowsEditable = false` and `maxRows` hide what cannot be done; refuse anything else in `filter` or by not applying it. It has no sorting or filtering, formulas, merged cells, multi-line cells, frozen columns or column reordering.

Desktop (Compose): [TableEditor.kt](https://github.com/boxtheta/NativeGUI/blob/main/editors/src/main/kotlin/org/boxtheta/ui/editors/TableEditor.kt)
