# Tabs

Switches between views of the same object (ARIA `tabs` pattern).

**Props:** `items` (`[{ id, label, count?, content? }]`), `value` / `defaultValue`, `onChange(id)`, `label` (accessible name of the tablist).

Active tab: `ink`, weight 600, 2 px `signal` underline (`stroke-bracket`). ←/→ move and select, Home/End jump. Tab labels are mono and short; `count` shows a tabular badge. Use for views, not for steps in a process.

When the tabs are wider than the list, it scrolls sideways and keeps the chosen tab in view: when a tab is chosen, by the reader or through `value`, and when the list narrows.

Desktop (Compose): [Tabs.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Tabs.kt)
