# Badge

A count or a short marker attached to something else.

**Props:** `children` (the number or word), `tone` (`neutral` default, or `signal`), `label` (words added for assistive technology, such as "pending changes").

A small square chip in mono tabular figures, the same shape as the counts on `Tabs`, `Sidebar` and `TreeView`. `neutral` is `surface-sunken`; `signal` is `signal-soft` with `signal` text, for the one count the reader should act on.

It answers "how many" or "is there something new". State belongs to `StatusPill`, which carries a glyph and a word; metadata the reader may filter by belongs to `Tag`. A number alone means little to a screen reader, so give `label` whenever the badge is not next to the word it counts. Cap long counts in the text itself ("99+").
