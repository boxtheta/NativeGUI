# HexEditor and TableEditor

Two editors for data an application holds in memory: `HexEditor`, the bytes of a value or a small file as hex and text, and `TableEditor`, a grid of typed text cells edited in place like a spreadsheet. Both are sized for the common case first (a value in a dialog: a few bytes to a few kilobytes, a few dozen rows) and stay responsive well past it (4 MB, 10,000 × 20).

The design system has no page for either. This page is their spec; they are built only from the system's tokens and the library's components, and the gallery shows them under `HexEditor` and `TableEditor` (with no browser reference to compare against). The module is `editors` (artifact `org.boxtheta:ui-editors`); it depends on `theme` and `components` only.

Both follow the graph editor's pattern: the data is immutable, every change is an edit value with an inverse, the composable comes in a controlled form and a state form, and view state (cursor, selection, scroll) lives in a view object the app may hold.

# HexEditor

**Props (controlled):** `bytes` (`HexBytes`), `onEdit(HexEdit)`, `modifier`, `saved` (the save point the changed marks compare against; null: no marks), `history` (a `HexHistory` the app records into; with it the undo keys and buttons work), `label` (accessible name, default "Hex editor"), `toolbar` (`HexEditorToolbar`: `Full`, the default, `Compact` or `None`; the alpha.2 `toolbar: Boolean` overloads stay, `true` being `Full` and `false` `None`), `statusBar` (default on), `enabled`, `readOnly`, `resizable` (default true; false keeps the size and allows overwrite only), `maxSize` (typing and pasting past it is refused), `bytesPerRow` (null: the view's choice, Auto by default; 4, 8, 16 or 32 fixes it and hides the toolbar's choice), `defaultEndianness` (the inspector's byte order, default little-endian), `regions` (`List<HexRegion>`), `maxVisibleRows` (default 16), `view` (`HexEditorView`), `inspector` (`HexInspectorFields`, the values the status bar shows: `All` by default, `None`, `Unsigned`, or `HexInspectorFields.of(HexNumberType.U32, HexNumberType.I32)`).

**Props (state):** `HexEditor(state, modifier, label, toolbar, statusBar, enabled, readOnly, resizable, maxSize, bytesPerRow, regions, maxVisibleRows, inspector)` with `rememberHexEditorState(initial: ByteArray, bytesPerRow, defaultEndianness, filter, mode)` (`mode`: the editing mode to start in, `Overwrite` by default). The state exposes, all observable: `initial` (what it started with or last `load`ed), `bytes` (current), `saved`, `hasChanges` (the bytes differ from the save point), `changedCount`, `canUndo`, `canRedo`, `history`, `view`, `mode` (settable: the view's mode, so an app can switch Overwrite and Insert from its own control); and `apply(edit)`, `undo()`, `redo()`, `markSaved()` (the changed marks clear; the history stays), `load(bytes)` (new initial and save point, history cleared), `toByteArray()`. `filter(bytes, edit)` returns the edit to apply, another in its place, or null to refuse it; undo and redo do not pass through it.

The consumer owns the bytes. The editor never changes them: every key and gesture becomes one `HexEdit` passed to `onEdit`, and the app applies it (`bytes = bytes.apply(edit)`), changes it, or ignores it. An edit the app ignores (the bytes are the same object two frames later) puts the cursor back and is announced, "Edit refused". Edits are values: `Overwrite(offset, bytes)`, `Insert(offset, bytes)`, `Delete(offset, length)`, `Batch(edits)`; `edit.inverse(before)` undoes it and `edit.sizeDelta` says how the size changes. New `bytes` from outside (a reload) are shown as they come; the cursor and selection are kept inside them.

The view (`HexEditorView(bytesPerRow, endianness, mode)`, or `rememberHexEditorView`) holds `cursor`, `anchor` (the selection runs from it to the cursor, inclusive; null: none), `selection`, `column` (`Hex` or `Text`), `mode` (`Overwrite` or `Insert`), `bytesPerRow`, `endianness`, `pendingNibble` (a half-typed byte), the Find and Go to texts and messages, and `moveTo(offset)`, `select(range)`, `openFind(query, focus)`, `openGoTo(text, focus)`.

## Model

`HexBytes` is an immutable byte sequence stored as a persistent rope of slices of the arrays it was built from (an AVL tree of pieces): `get`, `slice`, `insert`, `delete`, `overwrite` cost O(log pieces) and share everything they do not touch, so typing into 4 MB copies a few nodes, not the 4 MB. `HexBytes.of(array)` copies the array once; `toByteArray()` and `copyInto(...)` read it out; `indexOf` and `lastIndexOf` search; `contentEquals` compares piece by piece without copying.

Changed marks are by provenance, not by value: `HexChanges(saved)` knows which slices of which arrays the saved bytes hold, and a byte is changed when it does not come from the same place. So a byte typed over with the same value is changed, bytes an insert moves are not, and undoing back to the save point clears the marks.

`HexHistory(limit = 500)` keeps undo steps as inverses. In the controlled form, call `history.record(bytesBefore, edit)` where you apply an edit and pass the history to the editor; it sends `undo()` and `redo()` through `onEdit` like any other edit. Rules: a run of typing is one step (overwrites or inserts at the next offset; Backspace and Delete runs) until the run is sealed; moving the cursor, switching column or mode, focus, a paste and every other command seal it. A new edit after an undo drops the redo steps. Setting `state.bytes` or `load` clears it.

`HexRegion(range, label, tone, description)` labels a stretch of bytes for display only: tinted in both columns, named in a tooltip and the status bar, and read out. Regions may not overlap (`HexRegion.validate(regions)` throws, and the editor calls it); a region past the end is drawn to the end. `HexRegionTone` is `Neutral`, `Nominal`, `Caution` or `Fault`.

`HexInspector.read(bytes, order)` gives u8 and i8; u16, i16; u32, i32, f32; u64, i64, f64 as far as the bytes go (up to 8), in the given byte order. Negative numbers use the minus sign (−); floats print NaN, ∞ and −∞. `HexText` formats and parses: `parseBytes` (hex pairs with optional spaces, commas, colons, dashes and `0x`), `parseOffset`, `parseQuery`.

## Look

Toolbar, body, status bar, top to bottom. The body is `surface-sunken`, in the `code` face (13/20 mono), with three columns separated by `line` hairlines running its full height: offsets (eight hex digits or more, `ink-faint`), the bytes as two upper-case hex digits with a wider gap after every eighth, and the same bytes as text (printable ASCII, `.` for the rest, `ink-muted`; one character per byte, the face's ligatures are off). Every row is one line of 20 dp; padding is `space-3` across and `space-1` above and below, column gaps `space-3`; every rectangle is snapped to whole pixels at 1x and 2x.

The selection is `signal-soft` in both columns, joined across the gaps between bytes. Bytes changed since the save point are `caution` in both columns. The cursor byte has a `signal` outline in both columns: `stroke-bracket` (2 dp) in the column the keys go to, a hairline in the other. A half-typed byte shows its first digit and `_` in `signal`. Regions are a soft ground in both columns (`line` for Neutral, so it shows on the sunken body in both themes, `nominal-soft`, `caution-soft`, `fault-soft`) with a hairline underline in the tone's full colour, and a boundary where each region starts: a `stroke-hairline` tick the row's height in the tone's line colour (`line-strong` for Neutral) before its first byte, in both columns, on the row where it starts after a wrap too; where a region ends right before the next one on the same row, its ground and underline stop a hairline short, so two adjacent regions of the same tone read as two. Ticks and gaps are snapped to whole pixels (one device pixel at 1x and 2x); the selection paints over the ground and the underline over the selection, so a region still shows inside a selection and the changed marks (text colour) show over both. The focus ring is drawn inset around the body.

The full toolbar (`HexEditorToolbar.Full`, `Toolbar`) holds Undo (↩) and Redo (↪) icon buttons, the Go to field ("Go to 0x…") and the Find field ("Find bytes or text") as `SearchField`s with Find's previous and next buttons and its message, then on the right the Overwrite | Insert `SegmentedControl` (not when the size is fixed or read-only), the bytes-per-row `Select` (Auto, 4, 8, 16, 32 per row), and the LE | BE `SegmentedControl` for the inspector. It wraps to two rows below about 900 dp. The compact toolbar (`HexEditorToolbar.Compact`, for a narrow dialog: one row at 520 dp) holds Undo, Redo, the Overwrite | Insert and LE | BE controls, and a ghost "More" `Menu` on the right with Go to offset… (Cmd/Ctrl+G), Find… (Cmd/Ctrl+F), Find next (F3) and Find previous (Shift+F3); Go to and Find then open the dense bar. Without the toolbar (`None`), or in Compact, Cmd/Ctrl+F and Cmd/Ctrl+G open a dense one-field bar above the body that Esc closes.

The status bar (`StatusBar`) shows the cursor offset in hex, the selection length, the region under the cursor, the inspector's values for the selection's first bytes (or the bytes from the cursor) as far as `inspector` asks, the byte order (left out with `HexInspectorFields.None`), the mode (when there is no toolbar: a control, "Overwrite" or "Insert", that a click toggles when the size may change), the last refusal or error in `fault`, then on the right "N bytes changed" and the size. It takes at most two lines (`HexEditorSpec.STATUS_MAX_LINES`): when the items do not fit, they are left out in `HexEditorSpec.STATUS_DROP_ORDER` (f64, i64, u64, f32, i16, i8, i32, u16, u8, then u32, the byte order, the region, the changed count and the selection); the offset, the mode, the size and a message always stay. The screen reader reads them all.

Bytes per row: Auto is 16 when the width holds 16 (with the scrollbar), else 8, else 4; the grid stays aligned at every width. A fixed row too wide for the panel is cut off at its edge, never wrapped. The body grows with its rows up to `maxVisibleRows`, then scrolls (an 8 dp overlay scrollbar); a height from the modifier or the parent wins. There is no large minimum: at 520 dp wide, 8 per row fits with room to spare. Read-only hides the mode control and the undo buttons. Disabled is 40 % opacity and leaves the Tab order. No animation; both themes come from the tokens.

## Pointer

| Gesture | Does |
| --- | --- |
| Click a byte | Moves the cursor there, in the column clicked, and focuses the editor. |
| Drag | Selects from the press to the pointer; dragging above or below the body scrolls. |
| Shift-click | Extends the selection to the byte clicked. |
| Double-click | In the hex column, selects the byte; in the text column, the run of letters, digits and `_` around it (a word in a string). |
| Wheel | Scrolls. |
| Drag the scrollbar, or press beside its thumb | Scrolls, and leaves the cursor and selection alone. |
| Hover a region | A tooltip with its label and description. |

## Keyboard

The editor is one Tab stop. With Alt held too (Option on macOS), a letter with Cmd or Ctrl is no shortcut: the key goes on to the parent. Windows reports AltGr so.

| Key | Does |
| --- | --- |
| ← → ↑ ↓ | Moves the cursor by a byte or a row. With Shift, extends the selection. |
| Home / End | Start / end of the row. Cmd/Ctrl + Home / End: start / end of the bytes (the append position when they can grow). |
| Page Up / Page Down | A viewport of rows. |
| Tab | From the hex column to the text column; from the text column, leaves the editor. Shift + Tab goes back the same way: to the hex column, then out. Cmd/Ctrl + Tab leaves at once, from either column. |
| 0–9, A–F | In the hex column: the first digit is held (shown as `A_`), the second writes the byte and moves on. |
| Any character | In the text column: writes its UTF-8 bytes. A sign typed with AltGr, or with Option on macOS, is a character and no shortcut. |
| Insert, or Cmd/Ctrl + I | Toggles Overwrite and Insert (refused when the size is fixed); Cmd/Ctrl + I is for keyboards without an Insert key. |
| Backspace | Insert: removes the selection, or the byte before the cursor. Overwrite: moves back a byte without changing anything (overwrite never changes the size). |
| Delete | Insert: removes the selection, or the byte under the cursor. Overwrite: writes 00 over the selection or the cursor byte. |
| Esc | Drops a half-typed byte; else clears the selection; else does nothing, so a dialog around the editor gets it. |
| Cmd/Ctrl + Z; Shift + Cmd/Ctrl + Z, Cmd/Ctrl + Y | Undo; redo. |
| Cmd/Ctrl + A | Selects everything. |
| Cmd/Ctrl + C | Copies the selection (or the cursor byte): from the hex column as hex pairs ("DE AD BE EF"), from the text column as the characters shown. |
| Cmd/Ctrl + X | Insert mode: copies and removes. Overwrite mode: copies only (and says cut removes bytes in insert mode only). |
| Cmd/Ctrl + V | In the hex column, the clipboard must read as hex bytes (else "Paste refused: the clipboard does not hold hex bytes" is announced and shown); in the text column it is written as UTF-8. Insert mode replaces the selection or inserts; overwrite mode writes from the selection's start, appending what runs past the end when the bytes can grow. |
| Cmd/Ctrl + G | Go to: hex with `0x`, `$`, `#` or a trailing `h`, or with any of A–F; decimal when it is digits only. Enter goes there; an offset past the end is an error under the field. Opened again, its old text is selected, so typing replaces it. |
| Cmd/Ctrl + F | Find: a quoted query is text; one that reads as hex bytes ("DE AD", "dead") is bytes; anything else is UTF-8 text. Enter and F3 find the next match after the selection's start, Shift + Enter and Shift + F3 the previous; the search wraps (and says so); "Not found" otherwise. Esc in either field returns to the bytes. Opened again, its old text is selected, as in Go to. |

Typing past `maxSize`, or past the end of a fixed size, is refused, announced and shown in the status bar ("Refused: more than the maximum of 65,536 bytes"). Read-only takes no edits but selection, copy, find, go to and the inspector all work.

## Accessibility

The body is named by `label` and states the size, cursor offset and its byte, the column, the selection, the region with its description, the mode and the list of regions, followed by the last announcement in a polite live region ("Insert mode", "Copied 4 bytes as hex", "Wrapped to the start", "Edit refused"). It is a collection of rows × bytes per row; each visible row is a node read as "Row 0x00000020: AB D0 F5 1A …; text ….?d." with its row index, selected when the selection reaches it. Only visible rows have nodes.

## Scale

Only the visible rows are drawn, from one draw pass, with text laid out through a cache. A keystroke is one rope edit (O(log pieces), no copy of the bytes), and the changed marks ask only for the visible rows. `EditorsPerformanceTest` renders 1280 × 800 at 2x offscreen (Skia CPU raster) and writes `build/test-renders/editors-performance.txt`. On the development laptop, 4 MB (median / p95, ms):

| Type (overwrite) | Type (insert) | Wheel scroll | Page Down |
| --- | --- | --- | --- |
| 2.6 / 5.5 | 1.6 / 2.3 | 1.3 / 1.7 | 2.0 / 2.6 |

`hasChanges` compares the rope piece by piece, without copying; after thousands of scattered edits the rope has as many pieces, and each costs a little more.

# TableEditor

**Props (controlled):** `table` (`Table`), `onEdit(TableEdit)`, `modifier`, `history` (`TableHistory`), `label` (default "Table editor"), `toolbar`, `statusBar`, `enabled`, `readOnly`, `columnsEditable` (default true), `rowsEditable` (default true), `maxRows`, `firstRowNumber` (`Int?`, default null: the view's `firstRowNumber`, 1 unless set; a number given here is written to the view), `zebra` (default false), `maxVisibleRows` (default 12), `onImportRequest`, `onExportRequest`, `view` (`TableEditorView`).

**Props (state):** `TableEditor(state, …)` with `rememberTableEditorState(initial, filter)`. The state exposes, all observable: `initial`, `table` (current), `saved`, `hasChanges`, `isValid`, `firstProblem` (`TableProblem(row, column, message)`), `canUndo`, `canRedo`, `history`, `view`; and `apply(edit)`, `undo()`, `redo()`, `markSaved()`, `load(table)`, `focusCell(row, column)` (makes it the active cell, scrolls to it, focuses the grid). `filter(table, edit)` vetoes or replaces edits, as for the hex editor; `edit.isStructural` tells row and column changes from cell text.

The consumer owns the table; every change is one `TableEdit`: `SetCells(row, column, values)` (a rectangle), `InsertRows(at, rows)`, `RemoveRows(at, count)`, `MoveRows(from, count, to)`, `InsertColumns(at, columns, cells)`, `RemoveColumns(at, count)`, `SetColumn(index, column)` (rename, retype, width, flags), `Batch(edits)`, each with `inverse(before)`. An edit the app ignores is announced, "Edit refused". This is how a structural edit is vetoed: refuse it in `filter` (state form) or do not apply it (controlled form). The locks below only hide what cannot be done.

The view (`TableEditorView`) holds the active cell (`row`, `column`; `row` equals the row count on the new-row line), the selection's other corner (`extentRow`, `extentColumn`), `selection` (`TableRange`), `editing`, and `focusCell`, `select(row, column, toRow, toColumn)`, `edit(text)`, `openChoices()`, `openMenu(position)`. Column widths set by dragging live in the view, not in the table: they are not edits and are not undone.

TableEditor is a spreadsheet-like editor of text cells. It is not a list of records with composable cells, activation and sorting: that is `DataTable`.

## Model

`Table(columns, rows)` is immutable; each row is a list of cell texts, one per column. `TableColumn(id, name, type, width, editable, required)`: ids are unique; `width` null shares the width the other columns leave equally (not below 96 dp; a single such column takes the whole width); `required` makes an empty cell invalid. Cells are always text, kept exactly as typed; a type only says whether the text fits:

- `Text`: anything.
- `Number(min, max, decimals)`: an optional sign, digits with an optional `.` fraction, an optional exponent; no spaces or thousands separators. Read as an exact `BigDecimal`, never a `Double`, so 18446744073709551615 and 9007199254740993 are compared exactly; `min` and `max` are `BigDecimal`s or strings; `decimals` caps the digits after the point as typed (`0`: "not a whole number"). Right-aligned, in `data` (tabular figures).
- `Choice(options)`: one of the options, exactly.
- `Boolean`: `true` or `false` (any case), shown as a checkbox.
- `Custom(name, validate, align, monospace, placeholder)`: the app's own check (`validate(text)` returns the message or null); for u64, hex integers, exact floats, ids. Shown like the built-in types, `name` in the header.

Text that does not fit is kept and marked, never refused. Changing a column's type keeps every cell's text and marks the misfits. `table.problemAt(row, column)`, `table.firstProblem`, `table.isValid` and `table.validate()` report them. `Table.cellName(row, column, firstRowNumber)` names a cell A1-style with the row as the gutter numbers it: with `firstRowNumber = 0` the first cell is A0, and the status bar, the cells' accessible names and the announcements say A0. The numbering is part of the view: `TableEditorView(firstRowNumber)`, `rememberTableEditorView(firstRowNumber)`, `rememberTableEditorState(initial, filter, firstRowNumber)`, `state.firstRowNumber` (settable). `TableProblem` carries the `firstRowNumber` it is described with: `table.firstProblem` numbers from 1, `state.firstProblem` from the view's numbering, so `state.firstProblem?.describe()` says "B3: not a number" for the fourth row of an editor numbered from 0, as its status bar does; `describe(n)` still names it from `n`.

`TableHistory(limit = 500)`: every edit is its own step (a paste, a fill, a row move, a commit of one cell).

## CSV

`Table.fromCsv(text, separator = ',', header = true, columns = null)` returns `TableCsvResult.Success(table, raggedRows)` or `Failure(line, column, message)`; `table.toCsv(separator, header, lineEnding = "\r\n")`. RFC 4180: records end with CRLF, LF or CR; a field starting with `"` runs to the next lone quote, `""` is a quote inside it, and it may hold separators and line breaks; a quote inside an unquoted field is text; text after a closing quote, and a quote that never closes, are failures with their position. A byte order mark is skipped; a last line break makes no empty record. Short records are padded with empty cells and reported in `raggedRows`; with `columns` given, long ones are cut. Without a header (or for missing names) columns are named A, B, C… When writing, a field is quoted when it holds the separator, a quote, CR or LF, or starts or ends with a space. Any separator but a quote or line break works (`;`, tab).

The toolbar's Import CSV and Export buttons appear only when `onImportRequest` / `onExportRequest` are given; they call them and do nothing else (no file dialogs: the app reads and writes files). Import CSV is hidden when read-only. The clipboard carries ranges as TSV (tabs, LF, CSV quoting where needed), so ranges paste to and from spreadsheets. What the table copies comes back as it was: a first cell that begins with U+FEFF is quoted, since a byte order mark before a text from elsewhere is skipped, and a column that ends with an empty cell has a last line end.

## Look

Toolbar, grid, status bar. The grid is the DataTable look made dense for editing: rows `control-sm` (28 dp) high with the rule included, cells padded `space-2` across, body text 14/20 (`data` for numbers, `code` for monospace columns), `line` rules between rows and columns. The header is `surface-raised` with an `ink` rule below; each column shows its name in the 11 sp `label` style in `ink-muted` and its type in `ink-faint` (the type is left out when both do not fit). The row-number gutter is `surface-raised`, numbers right-aligned in `data`, `ink-faint` (`ink` for the active and selected rows), and `+` on the new-row line, whose first cell says "New row" in `ink-faint`.

The active cell has a 2 dp `signal` outline; while it is edited, it also takes the `surface` ground under the cell editor (a plain text field). A range is `signal-soft`, its rows and columns marked the same in the gutter and header. A cell whose text does not fit has a `fault` hairline outline and `fault` ink; the status bar names the first ("B4: not a number"). Checkbox cells show the library's checkbox box (`CheckboxMark`). Line breaks inside a cell show as ⏎ (cells are one line). `zebra` alternates the library tokens `table-zebra-a` (rows 0, 2, …; equal to `surface`) and `table-zebra-b` (rows 1, 3, …), as DataTable's flag does; both come from `theme/tokens-supplement.json` until the design system carries them. The choice list is a listbox on the overlay surface below the cell; the context menu is `ContextMenu`. With no columns the grid is an `EmptyState` (with Add column when allowed); with no rows and no new-row line it says "No rows".

The grid grows with its rows up to `maxVisibleRows`, then scrolls both ways with 8 dp overlay scrollbars; the gutter and header stay put. The toolbar (`Toolbar`, small controls): Undo, Redo; Add row, Add column, Delete, move rows up and down; Import CSV and Export on the right. The status bar: the active cell (and "editing"), the selection size, the first invalid cell, the last refusal, then "N rows, M columns". Read-only hides the editing controls; disabled is 40 % opacity and leaves the Tab order; no animation; both themes from the tokens.

## Locks and limits

`columnsEditable = false`: no add, delete, rename, retype; the toolbar's Add column and the menu's column entries disappear. `rowsEditable = false`: no add, delete or move; the new-row line, Add row and the move controls disappear, and a paste that would add rows is cut (and says so). `maxRows`: the new-row line disappears at the maximum; adding past it is refused and announced ("Refused: at most 50 rows"), a paste is cut at it. Cells of a column with `editable = false` keep their text through typing, paste and clear.

## Pointer

| Gesture | Does |
| --- | --- |
| Click a cell | Makes it the active cell and focuses the grid. A click on an active choice cell opens its list (on release); a click on a checkbox's box toggles it. |
| Click or drag in the cell being edited | Places the caret, or selects text; a double-click selects a word, a secondary click opens the text's own menu. A press anywhere else in the grid commits the edit, but one on a scrollbar. |
| Drag | Selects a range; past an edge it scrolls. |
| Shift-click | Extends the range to the cell. |
| Double-click a cell | Edits it, keeping its text (a choice cell opens its list, a checkbox toggles). |
| Click a row number / a header | Selects the row / the column; Shift-click or drag extends to more. Click the corner: everything. |
| Double-click a header | Renames the column (Enter or Tab keeps the name, Esc drops it). In the name's field the mouse does what it does in a cell being edited. |
| Drag a header's right border | Resizes the column (not below 40 dp). |
| Secondary click | The context menu, for the selection (a click outside it moves the active cell first): Insert row above / below, Insert column left / right, Move rows up / down, Copy, Paste, Clear cells, Rename column…, Type: text / number / choice / checkbox, Delete rows, Delete columns. A new Choice column offers the column's distinct values. |
| Wheel | Scrolls; Shift + wheel scrolls sideways. |
| Drag a scrollbar, or press beside its thumb | Scrolls, and leaves the selection, a cell being edited and the focus alone. |

## Keyboard

The grid is one Tab stop: when no cell is edited, Tab and Shift + Tab leave the grid. With Alt held too (Option on macOS), a letter with Cmd or Ctrl is no shortcut: the key goes on to the parent. Windows reports AltGr so.

| Key | Does |
| --- | --- |
| ← → ↑ ↓ | Moves the active cell. With Shift, extends the range. |
| Cmd/Ctrl + arrow | To the first or last row or column (the new-row line counts as last for ↓). With Shift, extends to it. |
| Home / End | First / last column. Cmd/Ctrl + Home / End: A1 / the last cell. |
| Page Up / Page Down | A viewport of rows. |
| Typing | Edits the active cell, replacing its text with what is typed. On the new-row line, appends a row. A sign typed with AltGr, or with Option on macOS, is typing and no shortcut. |
| Enter, F2 | Edits the active cell keeping its text. On a choice cell, opens the list; on a checkbox, toggles. |
| Enter (editing) | Commits and moves down (Shift: up). |
| Tab (editing) | Commits and moves right (Shift: left), wrapping to the next or previous row. |
| ↑ ↓ (editing) | Commit and move. ← → move the caret, except in a cell started by typing, where they commit and move until a press in the cell has placed the caret. |
| Esc | Editing: drops the change. Else: collapses a range to the active cell; else does nothing, so a dialog around the grid gets it. |
| Delete, Backspace | Empties the selected cells. |
| Space | On a checkbox: sets every checkbox of the range to the opposite of the active one. On a choice cell: opens the list. |
| ↑ ↓, Enter or Space, Esc | In the choice list: move, pick, close. |
| Alt + ↑ / ↓ | Moves the selected rows up or down. |
| Cmd/Ctrl + Z; Shift + Cmd/Ctrl + Z, Cmd/Ctrl + Y | Undo; redo. |
| Cmd/Ctrl + A | Selects every cell. |
| Cmd/Ctrl + C, X, V | Copies the range as TSV; cuts (copies and empties); pastes: one value into a larger range fills it, a block goes from the range's corner, rows past the last are added (up to `maxRows`), columns past the last are dropped (and announced). |

Alt + ↓ moves rows; the choice list opens with Enter, Space or a click instead (a spreadsheet's Alt + ↓ for lists would clash with moving rows, which the first consumer needed).

## Accessibility

The grid is named by `label`, is a collection of rows (the header counts as row 0) × columns, and states the counts, the active cell ("B3, Voltage: 1.200"), whether it is invalid and why, editing, and the range, followed by the last announcement in a polite live region ("Editing B3", "Pasted 3 × 2", "Row moved to 2", "Refused: at most 5 rows", "Edit refused"). Each visible cell is a node named "B3, Voltage: 1.200" (or "empty") with its row and column index, selected when in the range, toggleable for checkboxes, and with an error for invalid text. Header cells are headings named "Voltage, number" (with "required" and "read only"). The cell editor is named after its cell. Only visible cells have nodes.

## Scale

Only the visible rows and columns are composed and drawn; a cell edit copies the list of row references and one row. `firstProblem` scans the table once per new table (only when shown or asked for). At 10,000 rows × 20 columns (median / p95, ms):

| Type + Enter per cell | Arrow keys | Wheel scroll |
| --- | --- | --- |
| 5.5 / 9.2 | 4.3 / 8.3 | 2.8 / 3.6 |

# What they do not do

Neither: sorting and filtering (out of scope: the table's row order is the data), file dialogs, memory-mapped or streaming files (the bytes are in memory), find and replace, IME composition in the hex editor's text column (characters are taken from key presses; the table's cell editor is a text field and takes IME input) and right-to-left text. HexEditor: no base address, word grouping, read-only sub-ranges, overlapping or nested regions, or structure templates. TableEditor: no formulas, merged cells, multi-line cells, frozen columns, column reordering, or drag to move rows (Alt + arrows, the toolbar and the context menu move them); column widths are view state, not saved in the table. Verified headlessly only (Compose UI tests and offscreen renders): not in a real window, with a screen reader, a touch screen or a trackpad.
