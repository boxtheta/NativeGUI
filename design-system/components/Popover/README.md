# Popover

A small panel anchored to the control that opens it, for detail or a few settings that do not deserve a dialog.

**Props:** `trigger` (one element, usually a `Button`), `children` (the panel content), `label` (required: the panel's accessible name), `open` / `defaultOpen` / `onOpenChange`, `side` (`bottom` default, or `top`), `align` (`start` default, or `end`).

Non-modal: the page behind stays usable. A click on the trigger toggles it; Esc closes it and returns focus to the trigger; a click outside closes it. `surface-raised` with `shadow-overlay`, `radius-md`, at most 360 px wide. It opens on the given side and does not flip, so choose the side that has room.

Use it for a legend, a filter set, extra facts about one item. For a list of actions use `Menu`. For a hint of a few words use `Tooltip`. For anything that must be answered before going on, or that holds a form with its own submit, use `Dialog`.
