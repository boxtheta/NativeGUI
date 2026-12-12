# Readout

A console tile for one live value: label, value with unit, optional state and detail line.

The consumer provides `label`, `value` (pre-formatted, fixed decimals), `unit`, and optionally `state` (a StatusPill), `detail` (min/max, timestamp) and `live` (value in `signal` — use on the one value the operator is watching). Values use tabular figures so they don't jitter while updating. Sits on `surface-raised` with a `line` border.
