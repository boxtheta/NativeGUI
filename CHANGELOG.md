# Changes

Versions of `org.boxtheta:ui-theme`, `ui-components`, `ui-terminal`, `ui-editors` and `ui-graph`, the newest first.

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
