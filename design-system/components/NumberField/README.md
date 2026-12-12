# NumberField

A field for one number, with its unit and step buttons.

**Props:** `label`, `value` / `defaultValue` / `onChange(value)` (a number, or `null` when empty), `min`, `max`, `step`, `unit`, `hint`, `error`, `required`, `disabled`, and native input attributes.

A native `type="number"` input in the `TextField` shell: mono, tabular, right-aligned so digits line up down a form. The unit sits after the value in `ink-faint`, as everywhere in the system. `−` and `+` step by `step` and respect `min` and `max`; ↑ and ↓ do the same from the keyboard, so the buttons are not Tab stops.

Use it for a quantity the reader may nudge: a width, a count, a timeout. For identifiers that happen to be digits (a port list, a register address in hex) use `TextField`. For a value picked by feel within a range, use `Slider`. State the range in `hint` when it is not obvious, and report a value outside it with `error`.

`maxWidth` caps the field's width: a CSS length, or a number in px. Without it a field is capped at 320 px (none in a `Toolbar`); `'none'` lifts the cap, so the field spans its container. The field fills its container up to the cap and never grows beyond it.

Desktop (Compose): [NumberField.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/NumberField.kt)
