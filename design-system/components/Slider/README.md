# Slider

A native range input for choosing a value by feel within a range.

**Props:** `label`, `value` / `defaultValue` / `onChange(value)`, `min` (default 0), `max` (default 100), `step`, `unit`, `showValue` (default true), `hint`, `disabled`.

A 4 px square track, filled in `ink` up to the value, with a square thumb. The value is always shown beside it in the `data` style with its unit, because a slider alone does not tell the reader the number. Keyboard behaviour is the browser's: arrows step, Home and End jump to the ends.

Use it where the exact number matters less than the position: a brightness, a zoom, a threshold being tuned live. Where the reader will type an exact figure, use `NumberField`, or pair the two on one value. Not for ranges with two ends. The fill is `ink`, not `signal`: a slider is a control, not the one thing to look at.
