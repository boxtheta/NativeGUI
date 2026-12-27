# ScrollArea and Scrollbar

A scrolling region with a visible scrollbar, and the scrollbar itself. The design system has no such component: its
web side scrolls with the browser's native scrollbars, and `bundle.css` styles none except the Terminal's (xterm.js).
The look below comes from the tokens and from the scrollbars this library already drew (DataTable, HexEditor,
TableEditor, the gallery), which now all use `Scrollbar`.

**ScrollArea:** `ScrollArea(modifier, axes = ScrollAxes.Vertical, verticalState, horizontalState, gutter = false, label = null, content)`.
It scrolls `content` along `axes` (`Vertical`, `Horizontal`, `Both`) with `verticalScroll` / `horizontalScroll`
semantics, and shows a bar for each axis on which the content overflows. A bar is there only while its axis
overflows; content that fits gives an area exactly the content's size, with no bar or gutter. The area takes the
content's size up to its bounds, so it needs a bounded size on each scrolling axis (`height`, `heightIn(max = …)`, a
weight). The content is placed as in a Box. The `ScrollState`s are hoistable (`rememberScrollState()` by default);
the one for an axis the area does not scroll is ignored.

**Bars:** by default a bar overlays the content's end edge (the bottom edge for the horizontal bar), as DataTable's,
the editors', macOS's and xterm.js's do; a bar appearing never moves the content. With `gutter = true` the bar sits
in a strip of its own, reserved only while the bar shows. With both bars, each stops short of the other and the
corner stays empty. In a right-to-left layout the vertical bar is on the left.

**Scrollbar:** `Scrollbar(state, orientation, modifier, reverseLayout = false, interactionSource = null)` for a
`ScrollState` or a `LazyListState`, and `Scrollbar(adapter, …)` for content that scrolls by its own means (Compose's
`v2.ScrollbarAdapter`). It wraps Compose's desktop `VerticalScrollbar` / `HorizontalScrollbar`:

| | |
|---|---|
| Thickness | 8 dp (`ScrollbarSpec.Thickness`; no token) |
| Thumb | `radius-sm` corners; length = visible part of the content, at least 16 dp (`ScrollbarSpec.MinThumbLength`; no token) |
| Track | none drawn; no arrows |
| Colour at rest | `line-strong` |
| Hovered or dragged | `ink-muted`, `duration-fast` linear change, none under reduced motion |
| Content that fits | nothing drawn (the bar still takes its thickness in a layout; ScrollArea leaves it out) |

Colours: the Terminal's xterm.js theme in `bundle.js` uses `line` at rest and `line-strong` hovered and dragged.
This bar is one step darker because `tokens.json` keeps `line` decorative, never the only boundary of a control,
while `line-strong` meets 3:1 on every surface. Hover and drag look the same, as in that theme.

**Pointer:** drag the thumb; a press on the bar beside the thumb scrolls one viewport towards the press, repeating
while held (Compose's behaviour). The wheel and trackpad scroll over the content and over the bar (Shift + wheel
sideways). A `Scrollbar` for an adapter leaves the wheel to the content.

**Keyboard:** the area never takes a Tab stop from its content. When Tab, or a request for the focus of an area that can
scroll, reaches an area whose content holds focusable elements, focus goes on to the first of them in Tab order,
wherever it is laid out; Shift+Tab from the element after the area goes to the last. Shift+Tab from the first leaves the
area, and any area this one is in. Nothing outside the area gets the focus on the way. (An area whose content fits is no
focus target: Compose answers a request for it with one of its controls, chosen by place and not by order.) When the
content holds nothing focusable (or only disabled controls), the area is a Tab stop while it can scroll (as Chrome makes
such a scroller focusable, and as CodeBlock does), with an inset 2 px `focus` ring (as the design system draws rings
inside scrolling regions, see Sidebar), and:

| Key | Action |
|---|---|
| ↑ ↓ | 40 dp (Chrome's step for a focused scroller) |
| ← → | 40 dp sideways |
| Page Up, Page Down; Shift+Space, Space | 87.5 % of the visible height (Chrome's page step) |
| Home, End | Start, end |

With only the horizontal axis, the page keys and Home / End work sideways. A key at the end it would move towards
is left to the parent. A click does not focus the area.

**Semantics:** the scrolling node has Compose's scroll semantics (axis ranges, a scroll-by action; with both axes,
one action for both) and `label` as its content description; name an area that is a Tab stop of its own. The bars
add no semantics nodes.

**Not built:** auto-hiding (fading) bars, a visible track, bar styling parameters, `LazyGridState` and text-field
overloads, smooth (animated) keyboard scrolling.
