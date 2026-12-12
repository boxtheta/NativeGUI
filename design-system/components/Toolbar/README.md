# Toolbar

A named row of controls that act on the view below it.

**Props:** `label` (required: the accessible name), `children`, `dense` (tighter padding and gaps, for a second row), `overflow` (`'none'` default, or `'menu'`), `verticalAlign` (`'center'` default, `'top'` or `'bottom'`). `Toolbar.Separator` draws a hairline between groups; `Toolbar.Spacer` pushes what follows to the far end. `Toolbar.Item` wraps one control to give it layout options: `weight`, `align` and `menuItem`.

`surface-raised` ground with a `line` hairline below. Controls keep their own sizes: use the default 36 px controls, or `sm` throughout a `dense` bar, never mixed. ← / → / Home / End move focus between the buttons; text fields and selects inside keep their own arrow keys. Fields in a toolbar are not capped at the form width.

One primary button at most, placed last. Group related controls and separate groups with `Toolbar.Separator`; more than about seven controls means some belong in a `Menu`. The toolbar wraps on narrow widths. Status goes in a `StatusBar`, not here.

**Overflow.** With `overflow: 'menu'` the row stays one row as long as it can: controls that do not fit move, from the end, into a More menu (a ghost `Menu` labelled "More", `sm` in a `dense` bar) after the last control that stays, and come back when there is room. Only a control wrapped in `Toolbar.Item` with `menuItem` can move: `menuItem` is `{ label, disabled?, onSelect? }`, the control's row in the menu, dimmed and skipped when `disabled`. Without `onSelect` the row clicks the moved control. A control without `menuItem` never moves; when those alone do not fit, the row still wraps. A separator moves with the controls after it once they have all moved, and becomes a rule in the menu, never first, last or doubled. Moved controls are hidden, so neither drawn nor reached by ← / →; the More button is a control like the others for the arrow keys, and its menu is reached with Enter, Space or ↓. A row's width is measured again when the toolbar is resized.

**Alignment.** `verticalAlign` places every control in its row. `'bottom'` puts a labelled field's box and a button on one level at the row's bottom (when the field has no hint or error under its box), and centres a control shorter than that level (a `Switch`, a `Checkbox`, an `sm` button beside `md` ones) on the band of the row's control boxes: such a control sits in a slot as tall as a field's box (`control-md`, `control-sm` when `dense`). `Toolbar.Item` `align` (`'top'`, `'center'`, `'bottom'`) places one control differently; `'control'` centres it on the control band. A field is lined up by its box only as a direct child or alone in a `Toolbar.Item`. For fields and buttons lined up outside a toolbar, with hints and errors under the fields, use `FieldRow`.

**Weight.** `Toolbar.Item` `weight` (a positive number) lets a control take the free width of its row, measured at its own width first and grown by its share; weighted items share the free width by weight, and each `Toolbar.Spacer` counts as weight 1. A field in a weighted item grows past its `maxWidth`. Use it for a filter field that fills what the buttons leave.

Desktop (Compose): [Toolbar.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Toolbar.kt)
