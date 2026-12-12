# FieldRow

Lays fields and buttons in one row so that the fields' boxes line up, whatever labels, hints and errors sit around them.

**Props:** `children` (fields: `TextField`, `NumberField`, `SearchField`, `Select`, `Combobox`, `Textarea`, `Slider`; and other controls: `Button`, `IconButton`, `Switch`), `label` (names the row as a group for assistive technology), `className`.

Every field's box starts on one line, under the label line; a hint or an error hangs below its own field and makes the row taller without moving anything. Any other control sits in a slot as tall as a field's box (`control-md`, 36 px) and is centred in it, so a `md` button is level with the boxes and an `sm` one is centred on them. A field without a label, or with `hideLabel`, starts at the box line too. Fields take the free width, each up to its own `maxWidth` (320 px unless set); other controls keep their size. Gaps are `space-2` along the row and `space-3` between lines. When the row is too narrow it wraps; every line keeps the alignment, and a control alone on a line keeps the label line above it.

Use it for a field with its button (a file and Browse…, a host and Connect) and for a few short fields that are read together. Keep labels to one line. A field must be a direct child: a field wrapped in another element is lined up as a plain control, by its whole height. For a named group with a legend use `Fieldset`, with a `FieldRow` inside where controls share a line. Controls in a `Toolbar` already line up and need no FieldRow.

Desktop (Compose): [FieldRow.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/FieldRow.kt)
