# SegmentedControl

One choice out of two to four, with every option visible.

**Props:** `label` (required: the accessible name), `options` (strings or `{ value, label, disabled? }`), `value` / `defaultValue` / `onChange(value)`, `size` (`sm` for dense toolbars), `disabled`.

A radio group drawn as joined square segments: `role="radiogroup"` with `role="radio"` buttons. The chosen segment is filled in `ink`, like a selected `Tag`; it is not `signal`, which stays free for the view's one accent. One Tab stop; ← / → / Home / End move and choose at once.

Use it to switch how the same content is shown: decimal or hex, list or tree, light or dark. Labels are one or two words of equal weight. For switching between different content, use `Tabs`. For more than four options or longer labels, use `Select` or `RadioGroup`. For on and off, use `Switch`.
