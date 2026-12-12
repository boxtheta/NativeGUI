# RingGauge

A closed ring for a share of a whole (utilization, coverage, quota used), small enough for a table row or a panel header.

**Props:** `value`, `max` (default 100), `label` (uppercase, also the accessible name), `valueText` (e.g. "1 820 / 2 400 LUT"), `size` (`sm` 20 px | `md` 48 px | `lg` 80 px), `tone` (`nominal` | `caution` | `fault`), `showValue` (default true).

The ring fills clockwise from 12 o'clock: a thin `line-strong` circle for the whole, a thick `ink` band for the share, cut square. `md` and `lg` print the rounded percentage inside the ring; `sm` is too small for that and prints the value beside it. `label` and `valueText` sit to the right of the ring. Always give the number: the ring shows proportion, the text says how much.

`tone` colours the band to show state, as on `ProgressBar`. Tone alone is not a status: where the state matters, put a `StatusPill` in the same row.

Use it for a bounded quantity that is not a task: LUT or BRAM utilization, code coverage, stack or heap high-water mark, bus load in a list of nodes. For a task that will finish use `ProgressBar`; for a physical value against limits and a target use `Gauge`. Don't use rings to compare several values with each other; a `DataTable` column reads better.

The dial is an SVG with `role="meter"` and `aria-valuenow` / `aria-valuetext`; the visible text is `aria-hidden`. Geometry: viewBox is the pixel size, radius = size / 2 − band / 2 with band 3 / 4 / 6 px, value as `pathLength="100"` with `stroke-dasharray: <percent> 100`.
