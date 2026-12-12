# TextField

A labelled single-line input with an optional unit, hint and error. Values are set in mono with tabular figures.

The consumer provides `label` (rendered UPPERCASE in `label` style), `value`/`onChange` or `defaultValue`, and optionally `unit` (shown in `ink-faint` inside the field — always give one for physical quantities), `hint`, and `error` (turns the border `fault` and prefixes ■). Inputs sit on `surface-sunken` with a `line-strong` border.

`maxWidth` caps the field's width: a CSS length, or a number in px. Without it a field is capped at 320 px (none in a `Toolbar`); `'none'` lifts the cap, so the field spans its container. The field fills its container up to the cap and never grows beyond it.

`onSubmit` runs on Enter (not with Ctrl, Cmd or Alt, and not while an input method is composing) and keeps the key from the surrounding form. Use it to apply a single field or to submit a dialog from its fields; without it Enter does what the browser does.

Desktop (Compose): [TextField.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/TextField.kt)
