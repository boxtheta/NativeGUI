# Gauge

An arc dial for one live value read against its range: where the value sits between its limits, at a glance.

**Props:** `value`, `min` (default 0), `max` (default 100), `label` (uppercase, also the accessible name), `unit`, `valueText` (the pre-formatted figure, fixed decimals), `sweep` (`270` default, or `180` for a half dial), `size` (`sm` 96 px | `md` 144 px | `lg` 192 px; half dials are 128 / 176 / 240 px wide), `zones` (`[{ from, to, state }]`, state `nominal` | `caution` | `fault`), `state` (a StatusPill under the dial), `target` (a mark across the band), `ticks` (number of scale divisions), `showRange` (default true: `min` and `max` printed at the arc's ends; `minText` / `maxText` format them, e.g. "3.0"), `live`, `critical`, `acknowledged`, `detail`.

A 2 px scale line in `line-strong` carries the range and a thick band in `ink` carries the value, so the two are told apart by weight, not hue. Ends are cut square. The figure in the centre is the `data` style with its unit beneath in `ink-faint`; a gauge never appears without the number.

**State.** `zones` draws the limit bands outside the scale: `fault` solid, `caution` dashed, so they differ in more than hue. When `state` is not given, the zone the value sits in sets it; `state` overrides. A state colours the band and always adds the `StatusPill` with its glyph and word. With no state the band stays `ink`.

**Live.** `live` puts the band and the figure in `signal`. Use it on the one gauge the operator is watching, as on `Readout`; a console of gauges is otherwise mono.

**No reading.** Without `value` the band is empty and the figure is an em dash; pass `state="standby"` to say why.

**Critical sensors.** `critical` marks a sensor whose loss is itself a fault: a coolant pump, a rail monitor, a watchdog input. With a reading it looks like any other gauge. Without one, the figure alternates between a bold `!` and the dash, both in `fault` (1.6 s cycle: 1 s `!`, 0.6 s dash), the scale line turns `fault`, and the pill reads ■ No signal, so a lost critical sensor stands out in a row of dashes. `state` still overrides the pill; the `!` stays. The blink is the system's one repeating alarm motion: well under three flashes a second, and under `prefers-reduced-motion` the `!` stays put. Nothing else on the gauge moves.

**Acknowledged.** Once the operator has acknowledged the loss, pass `acknowledged`: the blink stops and the figure holds on the `!`. The `fault` colour and the No signal pill stay, because the sensor is still lost; acknowledging silences the alarm, it does not clear it. Say who and when in `detail` ("ack 14:03:40Z"). `acknowledged` has no effect while there is a reading or without `critical`. The gauge keeps no state of its own: clear the flag when the reading returns, so the next loss blinks again. Set `critical` per sensor, from the system's own criticality list, and sparingly: if every gauge is critical, none is. The gauge only shows the loss; raise the `Alert` or `Toast` yourself.

Use it where position in a range matters more than the last digit: a rail voltage inside its tolerance, a junction temperature approaching its limit, bus load, CPU load, margin to a deadline. Where the exact figure is the point, use `Readout`; for progress of a task with an end, `ProgressBar`; for a share of a whole in a row or a panel header, `RingGauge`. Keep one size per row of gauges, and use `sweep={180}` where vertical space is short.

Geometry, for other implementations: angles run clockwise from 3 o'clock. The 270° dial starts at 135°, the half dial at 180°. The viewBox is the pixel size; radius = size / 2 − 8 − band / 2, with band 6 / 8 / 10 px by size. The value band is the scale path with `pathLength="100"` and `stroke-dasharray: <percent> 100`. Zones sit 4 px outside the band, ticks 3 px inside it. The dial is an SVG with `role="meter"` and `aria-valuemin` / `aria-valuemax` / `aria-valuenow` / `aria-valuetext` (figure, unit, state word; "No signal, critical sensor" when a critical reading is lost, plus "acknowledged"); the visible figure is `aria-hidden`.
