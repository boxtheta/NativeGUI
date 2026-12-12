# Select

A labelled native `<select>` in the TextField frame, with a chevron caret.

**Props:** `label`, `options` (`string[]` or `[{ value, label, disabled? }]`), `placeholder` (a disabled first option), `hint`, `error`, `required`, `value` / `defaultValue`, `onChange`, plus native select attributes.

Native select keeps keyboard, screen-reader and mobile behaviour for free — prefer it over a custom listbox. Use RadioGroup when there are five options or fewer and they should all be visible.

`hideLabel` keeps the label for assistive technology only, as on `SearchField`; hide it only where the place makes the purpose plain, as in a `Toolbar`. `maxWidth` caps the field's width: a CSS length, or a number in px. Without it a field is capped at 320 px (none in a `Toolbar`); `'none'` lifts the cap, so the field spans its container. The field fills its container up to the cap and never grows beyond it.

Desktop (Compose): [Select.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Select.kt)
