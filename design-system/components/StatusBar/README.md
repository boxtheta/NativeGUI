# StatusBar

The strip along the bottom of a tool window that states facts about what is open.

**Props:** `items` (`[{ id?, label?, value, align? }]`; `align: 'end'` places an item at the far end), `label` (accessible name, default "Status"), `children` (extra content at the far end, such as a `StatusPill`).

One row, 28 px high, on `surface` with a `line` hairline above. Mono 12 px with tabular figures; labels in `ink-faint`, values in `ink`. It wraps on narrow widths.

It reports and never acts: no buttons, no links. Keep each item to a short label and a value with its unit, most stable facts first, the fact about the current selection at the end. State that needs attention uses a `StatusPill` as the value. Messages about something that just happened belong in a `Toast`.
