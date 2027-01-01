# Changes

Versions of `org.boxtheta:ui-theme`, `ui-components`, `ui-terminal`, `ui-editors`, `ui-graph` and `ui-charts`, the newest first.

## 0.6.0 (2027-01-01)

A new module for charts, and mends of the menus, the Menu key and the editors' keys. Most applications have nothing to change: what to look at stands in
"To upgrade from 0.5.2" below.

### New

- **Module `ui-charts`**, for charts of data (`charts/README.md`):
  - `LineChart`: curves of a table or a million measured values. Where several values share a column of pixels, the line is their mean, and a band behind it
    reaches from the lowest to the highest, so that no peak is lost.
  - `ChartStack`: charts one below the other over the same x axis, such as a file's addresses, with one marker, one chosen range and one zoom, and with what
    an analysis found marked above them. Lines, or areas that add up.
  - `Histogram`: a bar for each value, linear or logarithmic.
  - `HeatMap`: a table with two axes, each cell in a shade of its value.
  - All of them work with the pointer and with the keyboard, have a place for the application's context menu, are read out by a screen reader, and say when
    they are empty, still at work or have failed.
- **`ui-theme`:** four colours for the lines of a chart, `series1` to `series4`. They keep apart for people who do not tell red from green, on both grounds.
- **`KeyEvent.isContextMenuKey`:** true for the Menu key and for Shift+F10, for an application that opens a menu of its own by key.

### Mended

- **The Menu key opens the context menus.** In a real window it did nothing: Java reports it under another code than Compose's `Key.Menu`, which the library
  waited for. Shift+F10 always worked. This concerns `ContextMenu`, `DataTable`, `DescriptionList`, `DockLayout`, `ListView`, `TreeView` and `GraphEditor`.
- **`Menu`, `ContextMenu`: the menu closes first, and then what was chosen runs**, as in the menu bar. Before, it closed only when that had returned, so it
  stayed in the window behind a system dialog (`FileDialog`) until the dialog was answered. A choice can now also open the same menu again, at another place.
- **`TableEditor`, `HexEditor`, `GraphEditor`: Alt with Ctrl and a letter is no longer taken for Ctrl with that letter.** Windows reports AltGr as Ctrl with
  Alt. Since 0.5.2 a letter that types a sign with AltGr was typing, but one that types nothing was still a shortcut: on a German keyboard AltGr+X cut the
  selected cell. Now none of their letters is a shortcut while Alt is held, on any system (Cmd+Option on macOS as well), nor are the graph editor's zoom
  keys with Cmd or Ctrl (AltGr+0 types } on a German keyboard, and zoomed to 100 %). The arrows keep what they do with Alt.
- **`GraphEditor`:** a zoom button that lies over the edge of a frame can be pressed. Before, the press was lost, as was a drag that began in the moment
  in which the pointer left such an edge.

### To upgrade from 0.5.2

- **A `Menu` or `ContextMenu` whose closing clears something:** `onClose` of a `ContextMenu`, and `onOpenChange(false)` of a `Menu`, now come before the
  item's `onSelect` and the menu's, not after. If `onClose` clears what the menu was opened for and `onSelect` reads it, it is gone by then: let the items
  take it with them when the menu opens, or clear only the position. The compiler does not find these places. A pause before a dialog (`yield()`) is no
  longer needed, and does no harm.
- **Colours of your own:** the constructor of `BtColors` has four more parameters, `series1` to `series4`, and none of them has a default. An application
  that makes a `BtColors` itself has to give them and to be compiled again. This is the only thing that was changed or removed in the API: everything else
  that was compiled against 0.5.2 runs with 0.6.0.
- **Keys of your own:** an application that compares with `Key.Menu` has the same fault as the library had, and can ask `isContextMenuKey` instead. A
  shortcut of its own with Ctrl+Alt or Cmd+Option and a letter now also works while one of the three editors has the focus, which took the key before.
- **The pointer over a `GraphEditor`** is always the editor's own: the arrow, or the one for an edge. Before, one that the application had set around the
  editor showed there.

### Known gaps

- The x axis of a chart is linear only, and the y axis does not zoom.
- Tested on macOS, Linux and Windows. The charts were tried by hand on macOS alone, without a trackpad's pinch and without a screen reader.

## 0.5.2 (2026-12-29)

Mends the keyboard and the mouse in the editors. No source has to change.

- **`TableEditor`, `HexEditor`, `GraphEditor`: AltGr on Windows is no longer taken for Ctrl.** Windows reports AltGr as Ctrl with Alt. On a Polish
  keyboard AltGr+X (ź) cut the selected cell, AltGr+A (ą) selected everything and AltGr+Z (ż) undid the last change. Now such a letter begins the cell,
  as any other does, and is written into the hex editor's text column. The same holds for Option on macOS, which did nothing there.
- **`TableEditor`:**
  - A press inside the cell that is being edited places the text cursor, a drag selects text, a double-click a word, and a secondary click opens the
    text's own menu. Before, the press closed the cell. A press anywhere else, but one on a scrollbar, still takes what was typed.
  - A key without a character (Shift alone, F1) no longer opens the selected cell.
  - Copied cells come back as they were: a first cell that begins with U+FEFF keeps that sign, and a column that ends with an empty cell keeps that cell.
  - The field that renames a column takes the mouse in the same way. Before, a press inside it closed it.
  - A press or drag on a scrollbar only scrolls. Before, it also selected the cells beside it and closed the cell that was being edited.
  - A column's border follows the mouse for the whole drag. Before, the column took the first movement and stopped there.
- The API is unchanged: what was compiled against 0.5.1 runs with 0.5.2.
- Tested on macOS. AltGr, the mouse in an open cell and the copies were tried by hand on Windows 11 too. Not run on Linux.

## 0.5.1 (2026-12-27)

**Why the number jumps.** The versions between 0.1.1 and 0.5.1 were made and used in private. We went on building our own applications with the
library, changed it as they needed it, and gave every round a number. None of those versions was released, and nothing of them is missing here:
0.5.1 holds all of it, and what follows is everything since 0.1.1. On Maven Central the version before this one is 0.1.0, because 0.1.1 was only
ever published as source, in this repository.

### New

- **`DockLayout`:** docked panels in tabbed groups, splits and floating windows, moved by dragging or with the keyboard. A panel that was closed or
  floating comes back to its place with the size it had. An application stores the layout as text (`components/Dock.md`).
- **`ListView`:** a list of any length whose rows the application draws (`components/ListView.md`).
- **`ApplicationMenuBar`:** keeps the application's menus in the macOS menu bar while a window without menus is in front.
- **`MatrixSpinner`:** a panel or a region is loading: a small matrix of cells between brackets, in three sizes and two patterns. It stands between
  `Spinner`, for a button or a row, and `Loader`, for a whole view.
- **`MiddleEllipsisText`:** cuts a long path in its middle, so that its beginning and its end stay readable.
- **Languages:** the library's own words come in English and Polish. `BtLanguage.current` chooses, also while the application runs; it is English
  unless the application sets it. How to add a language: README, "Languages".
- **Right to left:** in an application in Hebrew or Arabic the components are mirrored, while numbers, units, dates and paths read as they are
  written (README, "From right to left"). A left-to-right application is not concerned.
- **`ui-graph`**, the node graph editor, is on Maven Central for the first time.

### More in what was there

- **`DataTable`:** a dense form (`dense`); rows that the application has sorted itself (`sortsRows = false`), a million of them at once; `onSelectBy` says
  how a row was selected.
- **`DescriptionList`:** values that can be copied (`copyable`). **`Toast`:** where its button stands (`actionPlacement`). **`Switch`:** a spoken name of
  its own (`accessibleName`). **`TextField`, `SearchField`:** forms that take a `TextFieldValue`, for whoever holds the selection too.
- **`BtWindow`, `BtDialogWindow`:** `icons`. While a floating dock window or a dialog that is not modal has the keyboard, the shortcuts of the window
  that owns it work there too.
- **`ScrollArea`:** Tab reaches every control in it, and Shift+Tab leaves it again.
- **`Tooltip`:** takes line breaks, lets the pointer through and stays inside its window.
- **`HexEditor`:** a key without a character (Shift alone, F1) no longer types; rows never wrap; Go to and Find open with their old text selected.
- **Windows and Linux:** a window with the library's title bar that opens maximised can be restored.
- A field with a hint and an error shows both.

### Security

- On macOS, a menu label that begins with `<html>` is shown as text. Before, it was drawn as a page, and could load images from the network. Whoever puts
  text from outside into menu labels (file names, say) should upgrade.

### To upgrade from 0.1

- **Compile everything again** that uses the library. Many functions have new parameters, so what was compiled against 0.1 does not run with 0.5.1.
- **Most sources compile as they are.** Two kinds have to be written otherwise:
  - The last lambda of `Toast`, `BtWindow` or `BtDialogWindow`, where it stands inside the parentheses and without its name: put it after them, or name it.
  - The library's words where Kotlin asks for a constant (an annotation, a `const val`): the texts in `WindowText`, `MenuBarSpec` and the like depend on
    the language now and are read when they are asked for.
- **Drawn otherwise:** labels in right-to-left text have their real width, so some buttons and pills are wider. Spoken numbers in the editors have a
  comma from 1,000 on, whatever the computer's locale is.

### Known gaps

- Right to left, `TableEditor` and the graph editor are not mirrored: a cell is edited beside its place, and the names of ports and their dots do not
  stand together.
- 0.5.1 was tested on macOS. Parts of it were tried by hand on Windows before, and the new parts have not been run on Linux.

## 0.1.1 (2026-12-13, source only)

- `ui-graph` can be built from public sources alone, now that asnkit's JVM runtime is on Maven Central. No change to the API.

## 0.1.0 (2026-12-12)

- The first release on Maven Central: `ui-theme`, `ui-components`, `ui-terminal` and `ui-editors`.
