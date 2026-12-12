# Combobox

A field that filters a list as the reader types and picks one of its options.

**Props:** `label`, `options` (strings or `{ value, label, hint?, disabled? }`), `value` / `defaultValue` / `onChange(value)`, `placeholder`, `emptyText` (default "No match"), `hint`, `error`, `required`, `disabled`.

The value is always one of the options; text that matches nothing is discarded when the field loses focus. Typing filters by any part of the label. ↓ opens the list, ↑ / ↓ move, Enter picks, Esc closes. The highlighted option carries the selection mark (`signal-soft`, a 2 px `signal` edge); the chosen one is set in weight 600. `hint` on an option shows a mono note at the end of its row, such as a size or a code.

Use it from about eight options up, where a native `Select` becomes slow to scan. Below that use `Select`, and for two to four that should all stay visible use `SegmentedControl` or `RadioGroup`. It does not accept free text and does not select several values.

`maxWidth` caps the field's width: a CSS length, or a number in px. Without it a field is capped at 320 px (none in a `Toolbar`); `'none'` lifts the cap, so the field spans its container. The field fills its container up to the cap and never grows beyond it. The open list keeps the field's width.

Desktop (Compose): [Combobox.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Combobox.kt)
