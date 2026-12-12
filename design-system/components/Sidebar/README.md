# Sidebar

Section navigation down the left edge of tooling UI and documents: the views of one core, the chapters of one report.

**Props:** `sections` (`[{ id?, title?, items: [{ href, label, count?, current? }], collapsible?, defaultOpen? }]`), `label` (accessible name of the `nav`, default "Sections"), `header` and `footer` (nodes: a project name, a StatusPill, a revision), `sticky` (pins it to the viewport at `--bt-sidebar-top`, default `0px`; set that to `var(--header-height)` under a sticky SiteHeader).

The app decides which item is current (usually from the route) and sets `current: true`; the sidebar only draws it. The current item gets `aria-current="page"`, a `signal-soft` ground, a 2 px `signal` edge and weight 600, the same mark as the selected table row and the highlighted menu item. Group titles use the `label` style. `collapsible` groups are native `details`/`summary`. They start open unless `defaultOpen: false`, and a group that starts closed opens once it holds the current item. The sidebar never closes a group; only the reader does. `count` shows a tabular badge, as on Tabs.

256 px wide with a `line` hairline on the right, `surface` ground. Below `bp-md` (720 px) it becomes a full-width block above the content; the page layout provides the stacking (a flex row with `flex-wrap`, or a column). The focus ring is drawn inset, because the sidebar's scroll area would clip an outer ring.

Keep it to two levels (group → item) and about seven items a group. Use Tabs for views of one object inside a panel, SiteHeader for site-wide pages. Status belongs in the content or the footer, not as colour on items.
