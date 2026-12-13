# GraphEditor

A node graph to read and edit: nodes with typed input and output ports, joined by wires from an output to a compatible input.

It is a desktop (Compose) component and has no web implementation in this system: nothing in `bundle.js` or `index.d.ts`. The preview is a picture of the desktop render in both themes, light and dark split on a diagonal.

**Parameters (Kotlin):** `graph` (`Graph`), `onEdit(GraphEdit)`, `modifier`, `schema` (`GraphSchema`), `label` (default "Graph"), `viewport` (`GraphViewport`), `selection` (`GraphSelection`), `enabled`, `readOnly`, `onWireDroppedOnCanvas`, `history` (`GraphHistory`), `snapToGrid` (default on), `minimap` (default off), `nodeContent`. The state form is `GraphEditor(state, …)` with `rememberGraphEditorState(graph or json, schema, filter)`, which owns the graph and its history and reads and writes it as a `boxtheta.graph` document (JSON or XML).

Use it for data-flow pipelines, signal chains, state machines, a document drawn as boxes and wires. The `schema` gives port types, node types with their inline fields, and the connection rules: the type check, no cycles by default, one wire per single input. The application owns the data: every gesture and key becomes one `GraphEdit` passed to `onEdit`, which it applies, changes or ignores; a drag is one edit, on release.

**Anatomy.** The canvas is `surface-sunken` with a dot grid every `space-4` in `line`, every fourth dot `line-strong`. A node is a `surface-raised` panel, 192 dp wide by default, `radius-md`, with a `line` hairline (`line-strong` on hover) and a `stroke-bracket` bar along its top in the node type's `accent` role. Its header is `control-sm` high: the title in `code` at weight 600, the category as a `label` in `ink-faint`. Port rows are 24 dp, labels in `code` at 12 sp in `ink-muted`; fields sit below a hairline as `TextField`, `NumberField`, `Switch` and `Select`. Ports are 10 dp, coloured by a role (`ink`, `ink-muted`, `signal`, `nominal`, `caution`, `fault`) and shaped as a circle, square or diamond, so a type never rests on hue alone; filled when connected, a ring when free. Wires are cubic curves at `stroke-bracket` in their output's colour, 3 dp on hover. A selected node has a 2 dp `signal` border; a selected wire is `signal` over a `signal-soft` halo. A dragged node lifts with `shadow-overlay`. Comment frames are `surface` planes behind the nodes with a `line-strong` hairline and a `control-sm` title strip. The zoom controls sit bottom-right on a `surface-raised` strip as ghost `IconButton`s. The add-node menu has a `SearchField` above the types grouped by category; the context menus are `ContextMenu`; an empty graph shows an `EmptyState`. Below 50 % zoom, nodes are drawn without labels and fields. Disabled is 40 % opacity.

**Keyboard.** The canvas is one Tab stop. A cursor moves over nodes and frames, and inside a node over its ports and fields; selection follows it unless Cmd/Ctrl is held.

| Key | Does |
| --- | --- |
| ← → ↑ ↓ | To the nearest node in that direction, selecting it. Cmd/Ctrl + arrow: without selecting. |
| Space | Adds the cursor's node to the selection, or removes it. |
| Alt + arrow | Moves the node or selection to the next grid line (16 dp); with Shift, 64 dp. Cmd/Ctrl + Alt + arrow on a frame resizes it. |
| Enter | Enters the node; ↑ ↓ or Tab then move over its ports and fields. On a port: starts a connection; arrows or Tab step through compatible ports, Enter connects, Esc cancels. On a frame, Enter or F2 renames it. |
| Esc | Leaves a field, then the node; on the canvas, clears the selection. |
| Delete, Backspace | Deletes the selection; on a port, removes its wires. |
| Cmd/Ctrl + A, C, X, V, D, G | Select all; copy, cut, paste as a `boxtheta.graph` document; duplicate; frame the selection. |
| Cmd/Ctrl + Z; Shift + Cmd/Ctrl + Z, Cmd/Ctrl + Y | Undo; redo. |
| Shift + A | Opens the add-node menu: typing filters, ↑ ↓ move, Enter adds, Esc closes. |
| Menu, Shift + F10 | Context menu of the cursor's node, frame or selection. |
| F, Shift + 1 | Fits the selection; fits everything. |
| + or =, −, 0 | Zooms in, out (×1.25), back to 100 %. |

**Pointer.** Click selects a node or wire; Shift-click or Cmd-click (Ctrl-click off macOS) adds or removes. Drag a node to move it, or the selection with it; drag on empty canvas for a marquee. Drag from a port to a compatible port to connect; drop on empty canvas to open the add-node menu with the types that take the wire. Drag a connected input to move or drop its wire. Middle-drag, Space + drag or scroll to pan; Cmd/Ctrl + scroll or a two-finger pinch zooms around the pointer, 25 % to 200 %. Snapping puts dragged nodes on the 16 dp grid; Alt while dragging inverts it. A secondary click opens the context menu, or the add-node menu on empty canvas. Esc cancels a drag.

Use it where the structure is the thing being edited. Keep `signal` for the type the graph is mostly about: port colours borrow the status hues to mean a type, not a state. With `onWireDroppedOnCanvas`, a wire dropped on empty canvas goes to the application instead of the menu. In the controlled form the undo keys work only with a `history`. It has no auto-layout, reroute points or wire labels.

Desktop (Compose): [GraphEditor.kt](https://github.com/boxtheta/NativeGUI/blob/main/graph/src/main/kotlin/org/boxtheta/ui/graph/GraphEditor.kt)
