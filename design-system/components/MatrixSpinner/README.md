# MatrixSpinner

A panel or a region is loading and the wait has no known length. Square brackets around a 4×4 matrix of cells: filled cells in `signal`, hollow cells and the brackets in `currentColor` (`ink` by default). The cells form a plain weave that a passing change inverts and then restores.

**Props:** `size` (`sm` 31 × 21 px · `md` 62 × 42 px · `lg` 93 × 63 px, default `md`), `pattern` (`shuttle` | `sweep`, default `shuttle`), `label` (status text, default "Loading"), `showLabel` (shows it under the matrix in the `label` style, e.g. "Reading store"; otherwise it is visually hidden).

**Patterns.** At rest, filled and hollow cells alternate like a chessboard, the top-left cell filled. Every 2 s a change crosses the matrix and inverts each cell it passes, rests, then comes back the way it went and restores them. `shuttle` goes row by row from the top, 100 ms apart, and returns from the bottom row. `sweep` goes diagonal by diagonal from the top-left corner, 60 ms apart, and returns from the bottom-right corner. A cell changes in 300 ms by closing or opening its hole. The two patterns mean the same thing.

**Use** it where a Spinner is too small to be noticed and a Loader is too much: a panel, a card, a table or a pane waiting for its data. Small, inline waits (a button, a row, a status line) use **Spinner**; a full screen or a whole view uses **Loader**. If progress is known, use ProgressBar. The filled cells are `signal`, so a running MatrixSpinner counts as the view's accent.

**Geometry.** Every length is a multiple of one unit *u* (1, 2 and 3 px for `sm`, `md` and `lg`): cell 3u, gap 1u, hollow ring 1u around a 1u hole, bracket stroke 2u, bracket arm 6u, 6u between a bracket and the matrix, 1u above and below it. Overall 31u × 21u.

**Motion.** Row or diagonal *i*, counted from 0, starts to change at *i* × step and starts to change back at 1 s + (last − *i*) × step, where step is 100 ms and last is 3 for `shuttle`, 60 ms and 6 for `sweep`. Easing is `cubic-bezier(.2, 0, 0, 1)`. Under `prefers-reduced-motion` the weave holds still and the matrix fades gently, as the Loader's brackets do.
