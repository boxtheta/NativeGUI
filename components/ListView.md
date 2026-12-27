# ListView

A list of very many rows that the application draws, with one of them selected. The design system has no such component.
Its rows look and behave as the rows of `TreeView`, and its keys, focus and context menu are those of `DataTable`. Rows
that have columns with names belong in a `DataTable` (with `sortsRows = false` for very many), a hierarchy that is at
hand as a whole in a `TreeView`.

**ListView:** `ListView(count, key, label, selectedIndex, onSelect, modifier, onActivate = null, onRowKey = null,
onRowContextMenu = null, isSelectable = { true }, rowHeight = 28.dp, rowPadding, contentPadding, drawsRowStates = true,
state, rowsFocus = null, empty = null, row)`. The list needs a bounded height (`height`, `heightIn(max = …)`, a weight)
and is no higher than its rows. `label` is its accessible name.

**Rows** go by their index. `row(index, state)` draws one, and is called only for those in view (and the few that a lazy
list makes ahead), so a million rows cost what ten do. Nothing goes over all rows: not the layout, not the semantics,
not the search for the selected row.

| | |
|---|---|
| `count` | A function, `{ rows.size }`: it is asked when it matters, so that rows that are Compose state can change between two compositions. Give it and `key` from the same rows |
| `key` | Names a row for as long as it is there. Rows put in or taken out above those in view then leave these where they are, up to some hundred at once, which is as far as a lazy list looks for them; for more, scroll `state` |
| `rowHeight` | `control-sm` (28 dp), as in TreeView; `null` for rows as high as their content |
| `rowPadding` | `space-3` on both sides, as DataTable's cells; at the end it clears the scrollbar, which lies over the rows |
| `contentPadding` | None. Room above the first row and below the last, for a control in a row whose focus ring reaches out of it |
| `state` | A `LazyListState`: where the list is scrolled to, for the application to keep, set and read |
| `empty` | Shown while there are no rows. The list keeps its Tab stop and its focus, with an inset ring on the list |

The content of a row is centred in its height and has `body-sm` text in `ink`.

**Selection** is the application's. `selectedIndex` is the selected row (`null` for none), and `onSelect(index, cause)`
reports which row is to be, and by what: `SelectionCause.Click`, `Keyboard` or `ContextMenu`. So an application that
shows the row elsewhere can do that for a click, and not for each step of an arrow key or for a menu. An index is found
without looking for it, but it is a place and not a row. Where rows can be put in or taken out above the selected one,
keep that row's own name and give the index it has now; where they cannot, the index is enough. An index past the last
row selects none, and the keys go on from the last row. A selected row that is taken out is the application's to
replace. A click, a double-click or a menu on a row that has gone, or that another has taken the place of, before the list
was composed again is not reported.

A row for which `isSelectable` is false, a heading over a group for example, is stepped over by the keys, takes no
click, opens no context menu and has no hover ground. Its content can still hold controls.

**Keyboard:** one Tab stop. The keys mean the selected row, and without one the first row that can be selected, which
then has the focus ring.

| Key | Action |
|---|---|
| any | `onRowKey(index, event)` first, when it goes down, with its modifiers. `true`: it was the application's |
| ↑ ↓ | The row before, the row after |
| Page Up, Page Down | By the rows that fit in the view, less one |
| Home, End | The first row, the last |
| Space | Selects the row the keys mean |
| Enter | `onActivate(index)`; it selects nothing |
| Menu, Shift+F10 | `onRowContextMenu` at the row's bottom corner at its start (left; right in a right-to-left layout), after the row is selected (`ContextMenu`, if it was not) and shown |

A key that selects a row reports it each time, also the row that is selected already (Home on the first row, Space); ↑
on the first row and ↓ on the last select nothing. The row is scrolled into view by the least distance; when no other
row can be selected beyond it, what is there (the heading over the first group) is shown with it. With Ctrl, Cmd or Alt
the keys are left to the parent. `onRowKey` is where a tree whose rows the application lays out has its ← and →, where
Delete, copying and type-ahead (`TypeAhead`) go, and Enter if it is to do something else than a double-click; when it
selects another row, that is scrolled into view too. The arrow keys come as they are pressed, also right to left.

What can be focused in a row is a Tab stop of its own after the list, and has its keys for itself. Such a row is drawn
over those beside it while the focus is in it.

**Pointer:** a press on a row gives the list the focus, a click selects the row and shows all of it (each click is
reported, also on the selected row), a double-click calls `onActivate(index)` after its two clicks. A press that a
control in the row takes does none of this. A secondary press selects the row (`ContextMenu`, if it was not) and calls
`onRowContextMenu` with the pointer's position in window pixels, as in DataTable.

**Look:** `surface` for the ground and the overlay `Scrollbar`. Of a row the list draws what TreeView does: the hover
ground (`surface-raised`, `duration-fast`), over it the selection mark (`signal-soft` with a `stroke-bracket` `signal`
edge), and for keyboard focus the inset 2 px `focus` ring. With `drawsRowStates = false` it draws none of the three, and
the row does by its `ListRowState`: `selected`, `focused` (the list has the focus and its keys mean this row) and
`hovered`.

**From the application:** `state.revealItem(index)` (of the `primitives` package) scrolls to a row by the least
distance, `state.scrollToItem(index)` puts it at the top. A selection that the application changes by itself does not
scroll. `rowsFocus` gives the list the keyboard focus. With another `state` object the rows are made afresh, for a list
that shows something else.

**Semantics:** the list has `label` as its content description and a collection of `count` rows; a row merges its
content and has its index, whether it is selected, and a click action. A row that cannot be selected has only its index.
What the application says in a row (`heading()`, a state description, expand and collapse) is said of the row.

**Not built:** selecting several rows, dragging rows, headings that stay at the top, a height without bounds, type-ahead
of its own, rows side by side. At most 10,000 rows in a run that cannot be selected are stepped over by a key.
