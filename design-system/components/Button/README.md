# Button

Buttons trigger an action; the label is a verb in sentence case set in JetBrains Mono.

**Variants**
- `primary` — `signal` fill, `on-signal` text, `signal-strong` on hover. The one action the view exists for; at most one per view.
- `secondary` (default) — `line-strong` border, transparent fill. Most actions.
- `ghost` — no border; toolbars and table-row actions.
- `danger` — `fault` fill, `on-fault` text. Destructive, irreversible actions only; confirm in a Dialog first.

**Props:** `variant`, `size` (`sm` 28 px · `md` 36 px · `lg` 44 px — website calls to action), `href` (renders an `<a>` with button styling), `loading` (shows a Spinner, sets `aria-busy`, disables), `disabled`, plus native button attributes. Consumer provides `children` (the label).

**Do:** "Export report", "Open log →". **Don't:** icon-only buttons without an `aria-label`; "Click here"; two primaries side by side.
