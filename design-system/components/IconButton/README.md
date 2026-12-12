# IconButton

A square button that shows one glyph, for actions that repeat along a row or sit in a `Toolbar`.

**Props:** `label` (required: the accessible name, also shown as the native tooltip), `children` (the glyph), `variant` (default `ghost`), `size`, and every `Button` prop.

The system has no icon library, so the glyph comes from the mono set: `×` close, `+` add, `−` remove, `→` `↗` `↓` `↑` direction. Use it only where the glyph is unambiguous in its place, such as `×` on a panel or `+` at the head of a list. Anywhere else, write the word in a `Button`. It is square at the control heights (28, 36, 44 px) so it lines up with fields and buttons. Never two icon buttons with the same label in one view.
