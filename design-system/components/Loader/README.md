# Loader

A mark in motion, for full-screen and whole-view loads: app start-up, a route or report loading, a board connecting. The mark is three dots in a row; the outer two turn half a revolution around the fixed centre dot, in the plane of the mark — ease in, ease out, hold for a beat, repeat (1.2 s). The pair looks the same after half a turn, so the loop is seamless. Colour is `ink`.

**Props:** `size` (`md` 48 px · `lg` 64 px · `xl` 96 px, default `lg`), `variant` (`plain` | `tile` — the mark in `surface` on an `ink` tile), `label` (status text, default "Loading"), `showLabel` (shows it under the mark in the `label` style, e.g. "Connecting to board"), `overlay` (covers the viewport on `surface` at `z-modal`, mark centred — the full-screen form), `inline` (overlay inside its container instead of the viewport; previews and panels).

**Use** one Loader per screen, never next to content that is already usable. Small, inline waits (a button, a table row, a status line) use **Spinner**, the three-cell register. If progress is known, use ProgressBar instead.

**Motion:** under reduced motion the outer dots stay still and fade gently.
