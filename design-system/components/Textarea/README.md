# Textarea

A labelled multi-line text input, same frame as TextField, set in Public Sans.

**Props:** `label`, `hint`, `error`, `required`, `rows` (default 4), `maxLength` (shows a live `n / max` counter), `value` / `defaultValue`, `onChange`, plus native textarea attributes. Resizes vertically only.

`mono` sets the text in JetBrains Mono with tabular figures, the face of a `TextField`, for multi-line values: a list of hosts, a hex dump, a multi-line string.

`onSubmit` runs on Ctrl+Enter or Cmd+Enter, since Enter is a line break; say so in `hint`. `maxWidth` caps the field's width: a CSS length, or a number in px. Without it a field is capped at 320 px (none in a `Toolbar`); `'none'` lifts the cap, so the field spans its container. The field fills its container up to the cap and never grows beyond it.

Desktop (Compose): [Textarea.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Textarea.kt)
