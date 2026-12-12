# SearchField

A text field for a query, with a clear button.

**Props:** `label` (required, even when hidden), `hideLabel` (keeps the label for assistive technology only), `value` / `defaultValue` / `onChange(text)`, `onSearch(text)` (Enter), `placeholder`, `hint`, and native input attributes.

A native `type="search"` input in the `TextField` shell. `×` appears once there is text and clears it; Esc does the same. `onChange` is for filtering as the reader types; `onSearch` is for a search that costs something and should wait for Enter. Use one or the other.

Write the placeholder as what can be found, "Find a key or value", not "Search…". Hide the label only where the field's place makes its purpose plain, as in a `Toolbar`. Results belong in the view the field filters; say how many matched in a `StatusBar` or beside the list.

`onSubmit` is for a SearchField used as a form's field, such as the text to find in a dialog: Enter calls `onSearch(text)` when it is given, otherwise `onSubmit()`, never both. `maxWidth` caps the field's width: a CSS length, or a number in px. Without it a field is capped at 320 px (none in a `Toolbar`); `'none'` lifts the cap, so the field spans its container. The field fills its container up to the cap and never grows beyond it.

Desktop (Compose): [SearchField.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/SearchField.kt)
