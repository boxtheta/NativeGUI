# HexEditor

An editor for the bytes of a value or a small file, shown as offsets, hex pairs and text side by side.

It is a desktop (Compose) component and has no web implementation in this system: nothing in `bundle.js` or `index.d.ts`. The preview is a picture of the desktop render in both themes, light and dark split on a diagonal.

**Parameters (Kotlin):** `bytes` (`HexBytes`), `onEdit(HexEdit)`, `modifier`, `saved` (the save point changed marks compare against), `history` (`HexHistory`), `label` (default "Hex editor"), `toolbar` (`HexEditorToolbar.Full`, `Compact` or `None`), `statusBar`, `enabled`, `readOnly`, `resizable`, `maxSize`, `bytesPerRow` (null: Auto), `defaultEndianness`, `regions` (`List<HexRegion>`), `maxVisibleRows` (default 16), `view` (`HexEditorView`), `inspector` (`HexInspectorFields`). The state form is `HexEditor(state, …)` with `rememberHexEditorState(initial, bytesPerRow, defaultEndianness, filter, mode)`.

It is for bytes an application holds in memory, from a value in a dialog to a small file; it stays responsive at 4 MB. The application owns the bytes: every key and gesture becomes one `HexEdit` (`Overwrite`, `Insert`, `Delete`, `Batch`) passed to `onEdit`, which the application applies, changes or ignores; an ignored edit puts the cursor back and is announced, "Edit refused".

**Anatomy.** Toolbar, body, status bar, top to bottom. The body is `surface-sunken`, in `code`, one 20 dp line per row, with `space-3` padding across and `space-1` above and below. Three columns, separated by `line` hairlines: offsets in eight hex digits, `ink-faint`; the bytes as upper-case hex pairs, with a wider gap after every eighth; the same bytes as text (printable ASCII, `.` for the rest), `ink-muted`. The selection is `signal-soft` in both columns. Bytes changed since `saved` are `caution`. The cursor byte has a `signal` outline, `stroke-bracket` in the column the keys go to and a hairline in the other; a half-typed byte shows its first digit and `_` in `signal`. A region is a soft ground (`line` for `Neutral`, `nominal-soft`, `caution-soft`, `fault-soft`) with a hairline underline and a start tick in the tone's line colour (`line-strong`, `nominal`, `caution`, `fault`); hovering it shows its label in a `Tooltip`. The focus ring is drawn inset around the body.

The full `Toolbar` holds Undo (↩) and Redo (↪) `IconButton`s, Go to and Find `SearchField`s with previous and next buttons, an Overwrite | Insert `SegmentedControl`, a bytes-per-row `Select` (Auto, 4, 8, 16, 32) and an LE | BE `SegmentedControl` for the inspector. `Compact`, one row at 520 dp, keeps Undo, Redo, the mode and the byte order, and moves Go to and Find into a More `Menu`. The `StatusBar` shows the offset, the selection, the region, the inspector's values (u8 to f64), the last refusal in `fault`, "N bytes changed" and the size, on at most two lines. Auto is 16 bytes per row when the width holds them, else 8, else 4. Disabled is 40 % opacity; there is no animation.

**Keyboard.** The editor is one Tab stop.

| Key | Does |
| --- | --- |
| ← → ↑ ↓, Home / End, Page Up / Page Down | Moves by a byte, a row, to the row's ends, by a viewport. Shift extends the selection. Cmd/Ctrl + Home / End: start or end of the bytes. |
| Tab, Shift + Tab | Hex column to text column, then out; back the same way. Cmd/Ctrl + Tab leaves at once. |
| 0–9, A–F | Hex column: the first digit is held (`A_`), the second writes the byte. |
| Any character | Text column: writes its UTF-8 bytes. |
| Insert, Cmd/Ctrl + I | Toggles Overwrite and Insert; refused when the size is fixed. |
| Backspace / Delete | Insert: removes the selection, or the byte before / under the cursor. Overwrite: moves back a byte / writes 00. |
| Esc | Drops a half-typed byte, else clears the selection, else passes to the dialog around. |
| Cmd/Ctrl + Z; Shift + Cmd/Ctrl + Z, Cmd/Ctrl + Y | Undo; redo. |
| Cmd/Ctrl + A, C, X, V | Select all; copy (hex pairs from the hex column, characters from the text column); cut, in Insert only; paste (hex bytes into the hex column, UTF-8 into the text column). |
| Cmd/Ctrl + G | Go to an offset: hex with `0x`, `$`, `#`, a trailing `h` or any of A–F; decimal when digits only. |
| Cmd/Ctrl + F, F3, Shift + F3 | Find bytes or text; next; previous. The search wraps. |

**Pointer.** A click moves the cursor to the byte in the column clicked; a drag selects, scrolling past the edges; Shift-click extends; a double-click selects the byte in the hex column or the run of letters, digits and `_` in the text column; the wheel scrolls.

Use it to inspect and patch raw bytes; the application reads and writes files. Set `resizable = false` or `maxSize` for a value of fixed or bounded size; typing past it is refused and shown in the status bar. `readOnly` makes a viewer in which selection, copy, find, go to and the inspector still work. Regions are display-only and may not overlap. For typed rows and columns use `TableEditor`. It has no find and replace, no IME in the text column, no base address and no structure templates.

Desktop (Compose): [HexEditor.kt](https://github.com/boxtheta/NativeGUI/blob/main/editors/src/main/kotlin/org/boxtheta/ui/editors/HexEditor.kt)
