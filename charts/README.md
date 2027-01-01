# Charts

Lines, areas, bars and shaded tables over data that an application has or works out: the entropy along a file, a table with an axis of its own, how often each byte occurs. `LineChart` shows one chart; `ChartStack` shows several over the same x axis, with one marker, one chosen range and one crosshair through all of them.

The design system has no page for charts. This page is their spec; they are built only from the system's tokens and four series colours, which stand in `theme/tokens-supplement.json` until the design system has them. The gallery shows them under `LineChart`, `ChartStack`, `Histogram` and `HeatMap` (with no browser reference to compare against).

In this module "chart" is always a picture of data. A "graph" in this library is the node editor of the `graph` module.

## LineChart and ChartStack

```kotlin
val state = rememberChartState(0.0..file.size.toDouble())
ChartStack(state, ChartAxis.address(), findings = findings, onMarkerMove = { at, dragging -> show(at.toLong(), dragging) }) {
    lines("Kinds of bytes", kinds, ChartAxis.percent(), stacked = true)
    lines("Entropy", listOf(entropy), ChartAxis.linear(0.0..1.0))
}

LineChart(
    "Ignition advance",
    listOf(ChartSeries.table("Full load", rpm, advance), ChartSeries.table("Overrun", rpm, overrun)),
    x = ChartAxis.linear(title = "Engine speed", unit = "rpm"), y = ChartAxis.linear(unit = "°"),
)
```

**Props:** `state` (`ChartState`), `x` (`ChartAxis`), `label` (accessible name; without it the titles), `findings`, `gaps`, `status`, `emptyText`, `enabled`, `onMarkerMove(at, dragging)`, `onRangeChosen(range)` (null when it is taken back), `onOpen(at)` (Enter), `onContextMenu(at, chart, position)` (of a `LineChart` without `chart`). `ChartStack` takes its charts from `lines(title, series, y, weight, stacked, nameLines)` in its content; `LineChart` takes `title`, `series`, `y`, `stacked` and `nameLines` itself. A chart fills the size it is given.

**State.** `ChartState` holds `extent` (all of the x axis), `visible` (the part that is shown), `marker` and `range`; the application may read and set all of them, and give those it begins with to `rememberChartState(extent, marker, range, visible)`. `zoomBy`, `moveBy`, `showAll` and `reveal(at)` change what is visible. Charts in different panels that are given the same state keep together, and each shows where the pointer is over the other. Setting the state calls no callback. The closest zoom is a hundred-thousandth of the axis, or 16 addresses, unless the state is given a `minSpan`.

**Series.**

| | For | Drawn as |
|---|---|---|
| `ChartSeries.even(name, values, start, step, count)` | Values at even steps: one for each block of a file, one for each sample. | A line. Where several values share a column of pixels, their mean, and behind it a band from the lowest to the highest. |
| `ChartSeries.table(name, x, y, line, points)` | A table with places of its own, which rise. | A line of 2 dp from point to point (`Straight`), or in steps (`Steps`), each series' points in a shape of their own. |
| `ChartSeries.columns(name, source, step, extent, bounds)` | More values than fit into an array, or in another form: `source` gives lowest, highest and mean for each column. Without `bounds` (its lowest and highest value; above 0 for a logarithmic axis) the y axis needs a range, and without `extent` a `LineChart` needs a state. | As `even`. |

`NaN` is a gap, and so is anything infinite. A table with far more places than there are columns of pixels is drawn with the lowest and the highest value of each.

Values are not copied and must not change; arrays are told apart by which they are, not by what is in them. While values are still being worked out, pass a new series with the same array and a larger `count`: the axis of a `LineChart` without a state reaches to the end of the array from the beginning.

**Colours.** `series-1` to `series-4`, then `ink-faint`, in the order of the series unless one names its `color`. From the sixth series on the colours come again, dashed. Two charts one above the other are easier to read by then.

**Axes.** `ChartAxis.linear(range, title, unit, steps, format)`, `.logarithmic(…)` (y axis only), `.address(title, digits)` and `.percent(title)`. Steps are round (1, 2, 2.5 or 5 of a power of ten; powers of two for addresses; quarters of 1 and 100), as many as there is room for. Their labels never overlap, and have as many places behind the point as tell them apart; large ones are in short (`10K`, `2.5M`) unless that would hide what parts them. A y axis without a range holds 0 and all values, a logarithmic one the decades of the values above 0, and neither changes with the zoom. The unit stands behind the title of the chart or of the axis, never at each step, and is never put in capitals.

**Findings** (`ChartFinding(at, name, to, state)`) are marks over all charts: a line, or with `to` a band. A `state` gives them its sign and colour. Names stand where there is room, and in the box at the pointer. **Gaps** (`ChartGap(from, to, name)`) are hatched.

**Status.** `ChartStatus.Ready`; `Working(done)`, from 0 to 1, whose rest is hatched and says how much is done; `Failed(title, text)`, an `Alert` in place of the chart. A chart without any value says `emptyText`, or "No data".

## Histogram

```kotlin
Histogram("Byte values", counts, ChartBins.bytes(), y = ChartAxis.logarithmic(), selected = marked, onSelect = { marked = it }, onOpen = { find(it) })
```

How often each value occurs, as a bar for each.

**Props:** `title`, `counts` (`LongArray`), `bins`, `y` (linear unless given), `selected` (`IntRange?`, the bars shown as chosen), `onSelect(IntRange?)`, `onOpen(bar)`, `onContextMenu(bar, position)`, `label`, `color`, `status`, `emptyText`, `enabled`. What is chosen is controlled: the chart calls `onSelect`, and the application passes the new `selected`. It may make something else of it (round it to groups, refuse it), and later than at once.

**`ChartBins`** say what the bars are: `bytes()` (`00` to `FF`, and the letter where there is one), `even(range)` (equal parts: 50 bars over 0 to 1), `whole(first)` (a whole number each) and `named(names)`, each with a `title` for the axis. How many bars there are the counts say.

From 4 dp each the bars stand apart. Narrower ones run together under one outline, and where several share a column of pixels the highest is drawn. On a logarithmic axis a value that never occurs has no bar, and one that occurs once has a small one. The box at the pointer says how often and what part of all that is; for the chosen bars both stand at the end of the title's line. `ChartStatus.Working(done)` says there how much is done, and the bars so far are shown.

## HeatMap

```kotlin
HeatMap(
    "Ignition advance", ChartBins.named(speeds, "Engine speed", "rpm"), ChartBins.named(loads, "Load", "%"), values,
    unit = "°", selected = cell, onSelect = { cell = it }, onOpen = { edit(it) },
)
```

A table with two axes, each cell in a shade of its value. As lines, a table of ten rows is ten lines that nobody tells apart; here it reads like the table itself.

**Props:** `title`, `columns` and `rows` (`ChartBins`, as for the bars), `values` (`DoubleArray`, the first row from the left, then the second; `NaN` and anything infinite is an empty cell), `unit`, `range` (which values the shades reach over; without it from the round number below the lowest value to the one above the highest), `format`, `selected` (`ChartCell(column, row)?`), `onSelect(ChartCell?)`, `onOpen(ChartCell)`, `onContextMenu(ChartCell, position)`, `label`, `status`, `emptyText`, `enabled`. Where columns and rows are both `even` or `whole`, one of them has to say its `count`.

One hue, from `surface-raised` to `signal`. The values stand in the cells, in `ink` or `surface`, whichever is better to read there, as long as all of them fit; when they do not, there is a box at the pointer. The scale stands at the side. The chosen cell has a frame of 2 dp `ink`, the one pointed at a thinner one, and its names are marked on both axes. With more cells than pixels the highest value of those that share one is drawn. The table is not turned round right to left.

## Look

- Titles in the `label` style (capitals), names and values in `data`; labels of the axes in `data` at 11 px, in `ink-faint`.
- Steps of the y axis are hairlines in `line`; the axis itself is `line-strong`. There is no line at the left.
- The marker is 2 dp of `ink` through all charts, with a handle at its top. Its place stands on the axis in `surface` on `ink`, its values in the legend.
- The chosen range lies on `signal-soft` between two lines of `signal`; what is outside fades. Its ends stand on the axis, beside the marker's place where the two would meet.
- With two to four tables the names stand at the ends of the lines too, kept apart where the lines come close, unless they would take more than 30 % of the width.
- The box at the pointer looks like a popover. It stands at the side where there is room, and clear of the lines where it can.
- Right to left, title and legend turn round. The axes do not: addresses and numbers run from left to right everywhere in the library.
- Nothing is animated.

## Pointer

| | |
|---|---|
| Point | A line through all charts at that place, and a box with the values of the chart the pointer is over |
| Click | Puts the marker there; outside of the range it takes that back too |
| Drag the marker | Moves it: `onMarkerMove(at, dragging = true)` for each place, then once with false |
| Drag elsewhere | Chooses a range |
| Drag an end of the range | Moves that end |
| Shift+click | Chooses the range from the marker to there |
| Double-click | In the range: shows it as large as it goes. Elsewhere: shows everything |
| Wheel, two fingers | Moves along, when less than everything is visible. Otherwise the wheel is left to the page around the chart |
| Ctrl/Cmd+wheel, pinch | Zooms around the pointer |
| Drag with the middle button, the scrollbar | Moves along |

In a `Histogram` a click chooses a bar, and another click on it takes that back; a drag chooses several, Shift+click reaches from the last one to there, and a double-click calls `onOpen`. It does not zoom, so the wheel is always the page's.

In a `HeatMap` a click chooses a cell, and another click on it takes that back; a double-click calls `onOpen`.

The secondary button is the application's: `onContextMenu` gets what is there and the position in the window (px), for a `ContextMenu`; of a stack also which chart it is, counted from the top. It changes neither the marker nor what is chosen. A chart that is switched off or goes in the middle of a drag keeps what was dragged so far, and tells the application.

Where all series are tables, what is pointed at is always one of their places. Addresses are always whole.

## Keyboard

All charts of a stack are one Tab stop.

| | |
|---|---|
| ← → | The marker to the next place of a table, or by one column of pixels, or to the next value where these are further apart |
| Page Up, Page Down | By a tenth of what is visible, or to the next place of a table that has none so near |
| Home, End | To the first and the last value |
| Shift with these | Chooses a range from where the marker was, and goes on with it until the marker or the range is put elsewhere |
| Ctrl/Cmd+← → | To the finding before and after |
| `+` `−` `0` | Zooms in and out around the marker, shows everything |
| Enter | `onOpen` with the marker's place |
| Menu, Shift+F10 | `onContextMenu` at the marker |
| Esc | Takes back a drag, or else the range |

In a `Histogram` ← →, Page Up, Page Down, Home and End go from bar to bar and choose it, with Shift from where it began; Enter calls `onOpen`, Menu or Shift+F10 `onContextMenu`, and Esc takes the choice back. The keyboard goes on from what the application shows as chosen. The bar it is at has the box too.

In a `HeatMap` the arrows go from cell to cell and choose it, Home and End to the ends of the row, Page Up and Page Down to those of the column; Enter, Esc and the menu as with the bars.

## Screen reader

The chart is one element with its name, and says from where to where it goes, the lowest and the highest value of each line and how many findings there are. When the marker comes to rest, its place and the values there are read out; so are a bar or a cell that was gone to, a chosen range, what is visible after zooming, a finding that was gone to, and that a choice was taken back. What was said of a place is said again when its values change.

## Much data

A million values are reduced to the columns of a wide chart in about a millisecond, once for each view: pointing, and moving the marker or a range, do not do it again. The series keeps every peak, since the band goes to the lowest and the highest value.
