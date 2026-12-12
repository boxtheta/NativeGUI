# Stepper

Where the reader is in a fixed sequence of steps.

**Props:** `steps` (`[{ id, label, description? }]`), `current` (a step id or a zero-based index), `orientation` (`horizontal` default, or `vertical`), `label` (accessible name, default "Progress").

An ordered list. Each step has a numbered square mark and a rule above it (beside it when vertical). Done steps are filled in `ink`; the current step takes `signal` and weight 600 and carries `aria-current="step"`; steps to come stay `line-strong`. Done steps are also announced as done, so the difference is never colour alone.

It shows progress and does not navigate: the view's own Back and Next buttons move between steps. Use it for a procedure with three to six steps the reader must take in order, such as formatting a store or a release checklist. For views that can be opened in any order, use `Tabs`. For progress of a running operation, use `ProgressBar`.
