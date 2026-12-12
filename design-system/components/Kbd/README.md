# Kbd

A key, or a combination of keys, as the reader would press it.

**Props:** `children` (one key), or `keys` (an array, joined with `+`).

Each key is a `kbd` element in the system's key style: mono, a `line` border with a heavier bottom edge. It is the same style `Menu` uses for shortcuts and `Terminal` for its hint.

Name keys as they are printed: `Enter`, `Esc`, `Shift`, `Tab`, `F2`, `↑`. Write combinations with `keys` so the plus signs are drawn, not read out. On Apple platforms show `⌘` where the app maps the shortcut to Command. Use it in help text, tooltips and empty states; inside a `Menu`, pass `shortcut` instead.
