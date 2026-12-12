# Design system

The parts of the BoxTheta design system that this library is built from and specified by:

- `tokens.json`: every token (colours per theme, type styles and font files, spacing, radius, stroke, size,
  breakpoints, z-index, durations). The `theme` module generates its Kotlin tokens from it at build time
  (`build-logic` GenerateTokensTask, with `theme/tokens-supplement.json` for what tokens.json lacks).
  `api/tokens.md` lists the tokens with their usage.
- `fonts/`: JetBrains Mono and Public Sans (SIL Open Font License 1.1, `../licenses/`); the Public Sans WOFF2 files
  are replaced by the TTFs in `../fonts-override/`.
- `components/<Name>/README.md`: the specification of each component: what it is for, its properties, anatomy,
  states and keyboard contract. `components/<Name>/preview.html` holds the instances of the design system's web
  preview of the component; the gallery's first section of each page reproduces them instance for instance. The web
  implementation those previews render with is not part of this repository.

Rules that hold across the components:

- Shape: controls `radius-sm`, surfaces `radius-md`, overlays `radius-lg`, tables `radius-0`. The pill is only
  `StatusPill`; metadata chips are the square `Tag`; radios are the one round control.
- Controls share `control-sm` / `control-md` / `control-lg` heights, so a Button, a TextField and a Select line up.
- One accent, `signal`, for what the viewer can act on or should look at now. `nominal`, `caution` and `fault` mean
  state only, and every status also carries a glyph (● ▲ ■ ○) and a word.
- Floating layers (Menu, ContextMenu, Popover, Combobox list, Tooltip, Toast, Dialog, Drawer) are the only things
  with `shadow-overlay`, stacked by the `z-*` tokens.
- Focus: `focus-ring` on every interactive element. Motion is functional only and cut under reduced motion.

## Iconography

No icon library is used. The few glyphs the components need come from JetBrains Mono itself: status ● ▲ ■ ○,
arrows → ↗ ↓ ↑, signs × + −, the alarm `!` (a lost critical reading on `Gauge`), disclosure ▸ ▾ (`TreeView` only),
and `[ ]` brackets.
