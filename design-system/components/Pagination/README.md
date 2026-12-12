# Pagination

Moves through a long, ordered list (regression runs, changelog).

**Props:** `count` (pages), `page` / `defaultPage`, `onChange(page)`. Shows first, last, current ±1 and … gaps. Current page is an `ink` block with `aria-current="page"`. Prefer "Load more" for feeds; pagination when position matters.
