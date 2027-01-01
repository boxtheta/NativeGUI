# GraphEditor

A node graph to read and edit: data-flow pipelines, signal chains, state machines, a JSON document drawn as boxes and wires. Nodes carry typed input and output ports; wires join an output to an input of a compatible type.

The design system has no page for it. This page is its spec; it is built only from the system's tokens, and the gallery shows it under `GraphEditor` (with no browser reference to compare against).

**Props (controlled):** `graph` (`Graph`), `onEdit(GraphEdit)`, `modifier`, `schema` (`GraphSchema`: port types, node types, the connection rules; `GraphSchema.Default` accepts any graph), `label` (accessible name of the canvas, default "Graph"), `viewport` (`GraphViewport`: pan and zoom), `selection` (`GraphSelection`: node and wire ids), `enabled`, `readOnly`, `onWireDroppedOnCanvas(from: PortKey, at: GraphPoint)` (when set, a wire dropped on empty canvas goes to the app instead of opening the add-node menu), `history` (a `GraphHistory` the app records into; with it the undo keys work), `snapToGrid` (default on), `minimap` (default off), `nodeContent` (a slot that replaces the generated fields of every node; `GraphNodeScope` gives it the node, its type, `readOnly`, `setValue(key, value)`, `edit(GraphEdit)` for anything else, such as adding or renaming the node's own ports, and `newUndoStep()`; the default fields are `GraphNodeFields()`).

**Props (state):** `GraphEditor(state, modifier, label, enabled, readOnly, onWireDroppedOnCanvas, snapToGrid, minimap, nodeContent)` with `rememberGraphEditorState(graph or json, schema, filter)`. The state owns the graph and exposes `graph`, `apply(edit)`, `undo()`, `redo()`, `canUndo`, `canRedo`, `history`, `toJson(pretty)`, `loadJson(text)` (returns the error, or null), `toXml(pretty)`, `loadXml(text)`, `loadError`, `selection`, `viewport` and `openAddNodeMenu(at)`. `filter(graph, edit)` returns the edit to apply, another edit in its place, or null to refuse it; undo and redo do not pass through it.

The consumer owns the data. The editor never changes `graph`: every gesture and key becomes one `GraphEdit` passed to `onEdit`, and the app applies it (`graph.apply(edit)`), changes it, or ignores it. Edits are values: `AddNode`, `RemoveNodes` (with their wires), `MoveNodes`, `AddConnection`, `RemoveConnections`, `SetNodeValue`, `SetNodeTitle`, `AddPort`, `RemovePort` (with its wires), `SetPort` (relabel, retype or re-id a port; its wires follow), `AddFrame`, `RemoveFrames`, `SetFrameBounds`, `SetFrameTitle` and `Batch`. `edit.inverse(before)` gives the edit that undoes it. A drag is one edit on release, not one per frame. Selection (nodes, wires, frames) and viewport are state objects the app may hold, read and set.

## Undo and redo

`GraphHistory(limit = 200)` keeps undo steps as inverses. The state mode has one (`state.history`); in the controlled mode, call `history.record(graphBefore, edit)` where you apply an edit, pass the history to `GraphEditor(history = …)`, and the editor sends `history.undo()` and `history.redo()` through `onEdit` like any other edit (recording that edit moves the step to the other stack). Rules:

- One gesture is one step: a drag, a paste, an add from the menu, a frame resize.
- Changes to one value merge into one step: `SetNodeValue` of the same node and key, `SetNodeTitle` and `SetFrameTitle` of the same node or frame, `SetPort` of the same port, until `seal()`. The editor seals when focus enters a field or returns to the canvas, so typing in a field is one step per visit; custom content calls `newUndoStep()`.
- The history keeps the newest `limit` steps. A new edit after an undo drops the redo steps. Replacing `state.graph` or `loadJson` clears it.

## Model

`Graph` is immutable: `nodes` (in drawing order), `connections`, `frames` (comment frames, back to front) and free-form `meta`. Construction checks that ids are unique and every connection runs from an existing output to an existing input. A `GraphNode` has an `id`, a `type`, a `position` (world dp at 100 %, top-left), a `title`, `inputs` and `outputs` (`GraphPort(id, label, type, multiple)`), `values` (JSON values keyed by field) and `meta`. Ids are strings the app chooses and the editor never rewrites; `newNodeId()`, `newConnectionId()` and `newFrameId()` give the first unused `n1`, `c1`, `f1`… and `renameIds(...)` remaps ids, connections included. A `GraphFrame` has an `id`, a `title`, a `position` (top-left), a `width`, a `height` (both above 0) and `meta`; the nodes inside a frame are those whose centre is in it.

`GraphSchema` describes what may be built:

- `PortType(id, label, color, shape)`. `color` is a role, not a colour: `Ink`, `InkMuted`, `Signal`, `Nominal`, `Caution`, `Fault`. `shape` is `Circle`, `Square` or `Diamond`, so a port's type never depends on hue alone. A port type the schema does not know draws as an `InkMuted` circle.
- `NodeType(id, title, inputs, outputs, fields, defaults, category, accent, width)`. `category` groups the add-node menu. `width` (dp, default 192) widens nodes of that type. `fields` (`NodeField(key, label, kind, options, min, max, step, unit)`; kinds `Text`, `Number`, `Toggle`, `Choice`) are drawn as `TextField`, `NumberField`, `Switch` and `Select` inside the node. `newNode(typeId, id, at)` builds a node from its type.
- `compatible(output, input)`: the type rule. The default accepts equal ids, and the type `any` on either side. Pass your own to model conversions or subtyping.
- `preventCycles` (default on) refuses a wire that closes a loop. `singleInputPolicy` decides what happens to an input that already has its one wire: `Replace` (default) swaps it, `Reject` refuses.

`schema.canConnect(graph, from, to)` returns `Allowed`, `Replaces(existing)` or `Rejected(reason)` with the reason as an enum (`MissingPort`, `WrongDirection`, `SameNode`, `TypeMismatch`, `Duplicate`, `InputOccupied`, `WouldCreateCycle`). `connectEdit` turns an allowed connection into the edit; `validate(graph)` lists the rules a loaded graph breaks without refusing it.

## JSON format

The default mode reads and writes the `boxtheta.graph` document (`Graph.toJson()`, `Graph.fromJson(text, schema)`), and the same document as XML (`Graph.toXml()`, `Graph.fromXml(text, schema)`; `GraphEditorState.toXml` and `loadXml`). (The gallery's JsonGraphEditor page is something else: it edits an arbitrary JSON document drawn as a graph. Its "boxtheta.graph" tab shows this format.)

**The format is defined by the ASN.1 module [`graph/schema/boxtheta-graph.asn`](schema/boxtheta-graph.asn).** Version 3, which the writer writes, is exactly the JER (X.697 JSON encoding) of one `GraphDocument` value of that module, read and written with asnkit's JVM runtime (`org.boxtheta:asnkitrt`) from the compiled module; `toXml` writes its XER (X.693). A JSON Schema and an XML Schema generated from the module by asnkitcc sit beside it and ship in the jar (`GraphJsonFormat.asn1Module`, `.jsonSchema`, `.xmlSchema`); [`graph/schema/README.md`](schema/README.md) says how to regenerate them. Other encodings of the same value (DER, BER, OER, PER, …) are an `asnkitcc convert` away, but this library reads and writes JER and XER only.

```json
{
  "format": "boxtheta.graph",
  "version": 3,
  "nodes": [
    {
      "id": "c1",
      "type": "constant",
      "title": "Constant",
      "position": { "x": 40, "y": 40 },
      "inputs": [],
      "outputs": [
        { "id": "value", "label": "value", "type": "number", "multiple": true }
      ],
      "values": [
        { "name": "value", "value": { "number": 2 } }
      ]
    },
    {
      "id": "fmt",
      "type": "format",
      "title": "Format",
      "position": { "x": 300, "y": 40 },
      "inputs": [
        { "id": "value", "label": "value", "type": "number", "multiple": false }
      ],
      "outputs": [
        { "id": "text", "label": "text", "type": "text", "multiple": true }
      ],
      "values": [
        { "name": "template", "value": { "string": "sum = {}" } }
      ],
      "meta": [
        { "name": "note", "value": { "string": "kept as written" } }
      ]
    }
  ],
  "connections": [
    { "id": "w1", "from": { "node": "c1", "port": "value" }, "to": { "node": "fmt", "port": "value" } }
  ],
  "frames": [
    { "id": "f1", "title": "Inputs", "position": { "x": 16, "y": -16 }, "size": { "width": 240, "height": 200 } }
  ],
  "meta": [
    { "name": "app", "value": { "object": [ { "name": "revision", "value": { "number": 3 } } ] } }
  ]
}

```

- **What JER means here.** A `SEQUENCE` is an object with its members in order; `SEQUENCE OF` an array; a `CHOICE` an object with exactly one member, the alternative. Node `values` and the `meta` objects (on the document, nodes and frames) are lists of `{"name": …, "value": …}` pairs, and a value is tagged with its kind: `{"null": null}`, `{"boolean": true}`, `{"number": 2}`, `{"string": "…"}`, `{"array": [ … ]}` or `{"object": [ pairs ]}`. The writer writes characters outside ASCII as `\u` escapes and numbers as asnkit writes a `REAL` (`40.0`, `0.1`, `1e-05`, `1.5e+16`), as `asnkitcc convert` does: the JVM runtime and the tool write the same bytes.
- **Numbers are 64-bit floats in version 3**, as asnkit holds a `REAL`: a number is the float nearest its text, so more than 17 significant digits are lost and `1.50` reads back as `1.5` (equal: `JsonNumber`s compare by value). Minus zero is the string `"-0"` (a JSON number `-0` or `-0.0` is plus zero). A number in a graph built in code beyond ±1.8e308 is infinite, which the writer writes `"INF"` and the reader refuses: a JSON value has no infinity or NaN (the module says so too). A JSON number beyond the 64-bit range, as `1e400` or `1e-400`, is refused ("number out of range"). Positions and sizes are 32-bit floats, finite (`"INF"`, `"-INF"`, `"NaN"` and values beyond the float range are refused), and sizes above 0. In XML, zero is written `0` and minus zero `-0`; XML written by early versions of this module (on asnkit 2.0.0-rc9), which wrote them `0.0E0` and `-0.0E0`, still reads.
- `format` and `version` are required. A newer `version` is refused, not guessed at. **The writer always writes version 3**: it no longer writes version 1 for a graph without frames, so readers older than this one cannot read what it writes. `frames` is written only when there are frames, `values` and `meta` only when not empty, ports always (so the document reads without a schema). A node whose values are empty is written without `values`, and so reads back with its type's defaults when a schema is given.
- `title`, `inputs`, `outputs` and `values` are `OPTIONAL` in the module because their absence means something: with a schema they come from the node type, without one a missing title is the type id and missing ports and values are none; an empty list is empty. A port's `label` defaults to its id; `multiple` is `DEFAULT FALSE` on inputs (`InputPort`) and `DEFAULT TRUE` on outputs (`OutputPort`); a frame's `title` is `DEFAULT ""`; `frames` and `meta` are `DEFAULT {}`.
- **Unknown members are errors.** A misspelt `"postion"` must not load as a node at 0, 0. Data the format does not define goes in `meta`, which is kept as written. The module has no extension markers, so its JSON Schema has `"additionalProperties": false`; a later version of the format will change `version` and the module, and this reader refuses it. asnkit's JER and XER decoders (2.0.0) are strict and refuse them, as they refuse a value of two kinds or none and a name given twice; in XML they also refuse what BASIC-XER does not have: attributes, namespaces, comments, processing instructions, CDATA sections, and any XML declaration but `<?xml version="1.0" encoding="UTF-8"?>`. In version 3, `null` for a member that may be left out (`title`, `inputs`, `meta`, …) is that member left out, as JER has it.
- Errors never throw from `fromJson` or `fromXml`: they return `Failure(GraphJsonError)` with a `kind` (`Syntax`, `Format`, `Version`, `UnknownField`, `MissingField`, `WrongType`, `InvalidValue`, `DuplicateId`, `DanglingReference`), a `message`, a `path` such as `nodes[2].values[0].value.number`, and the `line` and `column` of the offending text (in XML, the start tag of the offending element), for every version and both encodings. `parseJson` throws `GraphJsonException` for code that prefers that. `toJson` and `toXml` throw `IllegalArgumentException` only for values nested deeper than asnkit encodes (see below); copying such a node to the clipboard announces that it cannot.
- A document that reads but breaks the schema's rules (a type mismatch, two wires into a single input) loads; `schema.validate` lists the problems.

**What the generated schemas enforce, and what only the reader does.** The JSON Schema and the XML Schema check every member's presence and type, no unknown members, `format` = `boxtheta.graph`, `version` = 3, non-empty ids, one kind per value, finite coordinates and numbers, and sizes above 0. Only the reader checks: unique ids (nodes, connections, frames, ports on one side of a node), connections that join an existing output to an existing input, unique names within one `values`, `meta` or `object` list, and positions and sizes within the 32-bit float range. The XML Schema also cannot check a `REAL`'s text. (asnkit's runtime does not check the single value of `format` nor the ranges of a `REAL`; the reader does.) asnkit decodes a value at most 128 levels deep, so a node's values nest at most 40 levels of objects (61 of arrays); the schemas do not say so, and a graph built in code with deeper values cannot be written.

**Versions 1 and 2** are still read, with the same strictness and the same error reporting: the encoding before version 3, where `values` and the `meta` objects were plain JSON objects (`"values": { "value": 2 }`) and numbers kept their text (so `1e400` and long integers read exactly; written as version 3 they are rounded as above). Version 2 added `frames`; `frames` in a version 1 document is an `UnknownField` error. Version 1 and 2 documents are read by this module's own strict RFC 8259 reader (no comments, trailing commas, single quotes, `NaN` or leading zeros; duplicate keys and nesting deeper than 256 are errors), which also reads every version 3 document first. The JSON Schema describes version 3 only. There is no writer for versions 1 and 2.

## Look

The canvas is `surface-sunken` with a dot grid every `space-4` (16 dp) in `line`, and a stronger dot in `line-strong` every fourth; the grid thins out rather than crowding below 50 %. Nodes are 192 dp wide (or their type's `width`) panels in the system's panel language: `surface-raised`, `radius-md`, a `line` hairline (`line-strong` on hover). The header is `control-sm` high with the title in `code` at weight 600 and the node type's category as a `label` in `ink-faint`, ruled off by a hairline; a `stroke-bracket` bar in the type's accent role runs along the top edge. Ports sit on the left and right edges, 24 dp per row, labels in `code` at 12 sp in `ink-muted`. Fields sit below a second hairline, with the standard controls at their usual size.

A selected node gets a 2 dp `signal` border: the system's selection mark. A selected wire is drawn in `signal` over a `signal-soft` halo. While a node is dragged it lifts with `shadow-overlay`, the one thing on the canvas that floats. The zoom controls sit bottom-right on a `surface-raised` strip with a `line` hairline: zoom out, the readout in `label` style, zoom in and fit, as small ghost `IconButton`s whose tooltips name their keys. An empty graph shows `EmptyState`.

Comment frames are `surface` planes behind everything else, `radius-md`, with a `line-strong` hairline (a 2 dp `signal` border when selected) and a title strip `control-sm` high, ruled off by a hairline, the title in `code` at weight 600 in `ink-muted`. The add-node menu is the menu surface (`surface-raised`, `shadow-overlay`): a search field, then the node types under their category labels as menu rows. The context menus are `ContextMenu`. The minimap (bottom-left, 192 × 128) is `surface-raised` with a `line` hairline; nodes are `line-strong` blocks (`signal` when selected), frames `line` outlines, the view a `signal` frame.

Below 50 % zoom nodes are drawn rather than composed: the same box, border, accent, header rule, title and port handles, without category, port labels and fields. Selection, hover and the keyboard cursor still show.

Ports are 10 dp, coloured by their type's role and shaped by its shape; a connected port is filled, a free one is a ring in the ground colour. The hit target is 20 dp. Wires are cubic curves at `stroke-bracket` (2 dp) in the colour of their output's type, at a constant screen width whatever the zoom; hovered wires widen to 3 dp. While a wire is dragged, its preview is dashed until it snaps to a port; ports that would take it get a hairline ring, ports that would not drop to 40 % opacity, and the port under the pointer gets the focus ring.

Port colours reuse the status hues (`nominal`, `caution`, `fault`) because the system has no data-type palette. On a graph they mean a type, not a state; keep `Signal` for the type the graph is mostly about, and let the shape carry the difference for readers who cannot tell the hues apart.

Read-only shows the same graph with no editing; fields are read-only. Disabled is 40 % opacity and leaves the Tab order. The focus ring is `btFocusRing`: on the node or port under the keyboard cursor, or drawn inset around the canvas when no node has the cursor. The editor has no animation of its own besides the colour transitions of hover and selection, which follow reduced motion. Everything is in dp, so it scales with density, and both themes come from the tokens.

## Pointer

| Gesture | Does |
| --- | --- |
| Click a node | Selects it. Shift-click or Cmd-click (Ctrl-click off macOS) adds or removes it. |
| Drag a node | Moves it, or the whole selection if it is selected. One `MoveNodes` on release. |
| Drag on empty canvas | Marquee: selects the nodes it touches (with Shift or Cmd, adds them). |
| Click empty canvas | Clears the selection. |
| Drag from a port | Draws a wire. Drop on a compatible port to connect (from an input, it runs backwards); on an incompatible port or a node, nothing; on empty canvas, opens the add-node menu with the node types that take the wire (the new node's port lands at the drop point, connected), or calls `onWireDroppedOnCanvas` when set. |
| Drag from a connected input | Picks up its wire (the last one, for a multiple input) from that end: drop on another compatible port to move it (same id), back on the input to keep it, on empty canvas to disconnect. |
| Drag a frame's title strip | Moves the frame and the nodes inside it (with the selection, if the frame is selected). Click selects it, double-click renames it. A click on the frame's body is a click on the canvas. |
| Drag a frame's edge or corner | Resizes it (not below 64 dp). |
| Alt while dragging | Turns snapping off (or on, when `snapToGrid` is false). With snapping, a dragged node's or frame's top-left corner lands on the 16 dp grid. |
| Secondary click | On a node: its context menu (Copy, Cut, Duplicate, Disconnect, Frame selection, Delete). On a wire: Disconnect. On a frame's title: Rename, Select contents, Delete frame. On empty canvas: the add-node menu at that point. |
| Click or drag on the minimap | Centres the view there. |
| Zoom controls | Zoom out, zoom in, fit (the selection, or everything). |
| Click a wire | Selects it (within 6 dp); Shift or Cmd adds it. |
| Middle drag, or Space + drag | Pans. |
| Scroll | Pans; Shift + scroll pans sideways. |
| Cmd + scroll (Ctrl + scroll off macOS), or pinch with two fingers | Zooms around the pointer, 25 % to 200 %. |
| Esc during a drag | Cancels it. |

## Keyboard

The canvas is one Tab stop. A keyboard cursor moves over nodes and, inside a node, over its ports and fields; selection follows the cursor unless Cmd (Ctrl off macOS) is held. With Alt held too (Option on macOS), a letter or a zoom key with Cmd or Ctrl is no shortcut: the key goes on to the parent. Windows reports AltGr so.

| Key | Where | Does |
| --- | --- | --- |
| ← → ↑ ↓ | Canvas | Moves the cursor to the nearest node in that direction and selects it. The first press starts at the node nearest the top-left. |
| Cmd/Ctrl + arrow | Canvas | Moves the cursor without changing the selection. |
| Space | Canvas | Adds the node under the cursor to the selection, or removes it. |
| Alt + arrow | Canvas | Moves the cursor's node, or the selection it is in, to the next grid line (16 dp; without snapping, by 16 dp). Shift + Alt moves to the next major line (64 dp). On a frame: moves the frame and its nodes. |
| Cmd/Ctrl + Alt + arrow | On a frame | Moves the frame's right or bottom edge by a grid step. |
| Enter | Canvas | Enters the node: the cursor goes to its first port. Below 50 % zoom, zooms to 100 % first. |
| Enter or F2 | On a frame | Renames it: Enter keeps the title, Esc drops the change. |
| Delete / Backspace | Canvas | Deletes the selection: nodes with their wires, selected wires, selected frames (their nodes stay). |
| Cmd/Ctrl + A | Canvas | Selects every node, wire and frame. |
| Cmd/Ctrl + Z | Anywhere but a text field | Undo. |
| Shift + Cmd/Ctrl + Z, Cmd/Ctrl + Y, Ctrl + Y | Anywhere but a text field | Redo. |
| Cmd/Ctrl + C / X / V | Canvas | Copies, cuts, pastes the selected nodes, the wires among them and selected frames, as a `boxtheta.graph` document on the system clipboard. Paste gives new ids where taken, puts the copy at the pointer (if it is over the canvas) or two grid steps from the original, and selects it. Text that is not a graph document is ignored. |
| Cmd/Ctrl + D | Canvas | Duplicates the selection (copy and paste without the clipboard). |
| Cmd/Ctrl + G | Canvas | Puts a frame titled "Comment" around the selection (under any other frame). |
| Shift + A | Canvas | Opens the add-node menu: at the right of the cursor's node, or the centre of the view. |
| Menu, Shift + F10 | Canvas | The context menu of the cursor's frame, node or selection, or of the one selected wire; otherwise the add-node menu. |
| F | Canvas | Fits the selection in the view, or everything when nothing is selected (never past 100 %). |
| Shift + 1 | Canvas | Fits everything. |
| Esc | Canvas | Clears the selection. |
| + / = / − / 0 | Canvas | Zooms in, out (×1.25 per press, around the cursor's node), and back to 100 %. |
| ↑ ↓, Tab, Shift + Tab | In a node | Moves between ports (inputs, then outputs) and the fields, wrapping. |
| ← → | In a node | Jumps to the input or output on the same row. |
| Enter | On a port | Starts a connection: the cursor goes to the nearest compatible port. |
| Delete / Backspace | On a port | Removes the port's wires. |
| Enter or Tab | On the fields | Moves focus into the first field. Tab and Shift + Tab cycle through the fields and back to the ports; they never leave the node. |
| Esc | In a field | Back to the node. |
| Esc | In a node | Leaves the node. |
| → ↓ Tab / ← ↑ Shift + Tab | Connecting | Next or previous compatible port, nearest first, wrapping. |
| Enter | Connecting | Connects. |
| Esc | Connecting | Cancels. |
| Typing | Add-node menu | Filters by title, category or id. |
| ↑ ↓, Page Up / Page Down | Add-node menu | Moves the highlighted type. |
| Enter | Add-node menu | Adds the highlighted type where the menu opened, and puts the cursor on it. |
| Esc, Tab | Add-node menu | Closes it; focus goes back to the canvas. |

Arrow movement visits nodes and frames (by their title strip); it looks in a 90° cone in that direction first, then in the half-plane. The view pans to keep the cursor's node and the connection target in sight.

## Accessibility

The canvas is named by `label` and describes the graph ("6 nodes, 6 connections, 1 selected"), followed by the last announcement in a polite live region: the node the cursor reached, "In Add: input a", "Connecting Constant.value: Add.b, 1 of 3", "Connected Constant.value to Add.b", "Disconnected Add.a", "Deleted 1 node", "Zoom 80 %", "Undone", "Pasted 2 nodes", "Framed 2 nodes; Enter renames the frame". Frames are named "Frame Title". The add-node menu is named "Add-node menu" and states the highlighted type; its search field is labelled "Add node". The zoom controls are buttons outside the Tab order (their commands are canvas keys); the minimap is one image, "Overview of the graph", and takes no focus. Below 50 % zoom nodes are drawn, so only the canvas's own description and announcements speak for them. Each node is named "Title, Type node" and states its connections ("2 of 2 inputs connected; output result to Format.value, Compare.value"); each port is named "Input a, Number" and states what it is connected to. Selected nodes and the port under the cursor carry the selected state.

## Scale

Rendering asks `GraphGeometry.visible(rect)` which nodes, wires and frames are in view; it is answered from a spatial index (512 dp cells, built once per graph) rather than a scan. Nodes are composed in 256 dp chunks around the view (plus the cursor's node and any being dragged), so panning rarely recomposes; pan and zoom only re-place node layers; the wires are one canvas that draws only wires whose box meets the view, so a wire between two off-screen nodes that crosses the view is drawn. Node heights are measured once and cached by id; nodes never measured use an estimate from their type. Below 50 % zoom nothing is composed: nodes are drawn on one canvas, titles laid out once and cached.

`GraphPerformanceTest` renders 1280 × 800 at 2x offscreen (Skia CPU raster) and writes its figures to `build/test-renders/performance.txt`. On the development laptop (median / p95, ms):

| Nodes / wires | Pan 100 % | Zoom 100–40 % | Drag 100 % | Drag 25 % | Pan 25 % |
| --- | --- | --- | --- | --- | --- |
| 200 / 300 | 3.6 / 11.1 | 5.7 / 12.6 | 5.6 / 7.1 | 5.1 / 6.3 | 4.6 / 5.6 |
| 1,000 / 1,500 | 4.3 / 7.6 | 5.7 / 11.2 | 4.6 / 5.8 | 6.5 / 7.7 | 6.3 / 7.1 |
| 5,000 / 7,500 | 3.3 / 5.2 | 4.9 / 10.6 | 4.2 / 5.5 | 6.0 / 6.9 | 6.4 / 6.9 |

The p95 spikes are frames that compose a new chunk of nodes (or cross the 50 % threshold). What costs at 25 % is drawing a few hundred node boxes and their wires; what costs at 5,000 nodes outside the frame loop is building the index and the first layout of a new graph (each `graph` value builds its index once).

## What it does not do

No auto-layout, reroute points, wire labels, nested frames as a hierarchy (a frame inside another is just two frames) or alignment guides. The history does not record selection or viewport changes. A macOS trackpad pinch is not verified: Compose desktop may deliver it as Cmd + scroll or not at all; two-finger touch pinch is handled. Below 50 % zoom, node contents are not in the semantics tree. One editor per view; the clipboard is plain text, so pasting between applications works only for `boxtheta.graph` documents.
