# Alert

An inline message about system or task state, with a glyph, a mono title and optional body.

Tones: `info` (signal), `nominal`, `caution`, `fault`. The consumer provides `title` (what happened, as a statement) and `children` (what to do next). No apologies, no exclamation marks. `fault` alerts are announced to assistive tech immediately.
