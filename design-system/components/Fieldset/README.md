# Fieldset

A named group of form controls.

**Props:** `legend`, `hint`, `children`, `inline` (lay the controls in a wrapping row, aligned on their baselines), `disabled` (disables every control inside).

A native `fieldset` with its `legend` in the `label` style, so assistive technology announces the group name with each control. Controls stack with `space-4` between them. No border and no ground: groups are separated by space and, between major sections, a `Divider`.

Use it whenever two or more controls answer one question together: an address, a range, a set of related switches. `RadioGroup` already is a fieldset; do not wrap it in another. Keep legends to a few words and put the explanation in `hint`.
