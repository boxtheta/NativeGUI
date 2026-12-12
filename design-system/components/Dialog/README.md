# Dialog

A modal that asks for a decision or a short input. Built on the native `dialog` element (`showModal()`), which gives focus trapping, Esc to close and a top-layer backdrop (`overlay-scrim`).

**Props:** `open`, `onClose`, `title`, `children`, `actions` (Buttons, primary last), `inline` (renders in flow — previews and docs only). `radius-lg`, `shadow-overlay`, a 2 px `ink` rule on top.

Title is the question or the action ("Withdraw revision C?"); the primary button repeats the verb ("Withdraw"), never "OK".

`initialFocus` is the `id` of a control inside the dialog to focus when it opens, instead of the first focusable element (the ×): for a form, its first field. Give the field that `id`; `TextField` and the other fields pass it to their input. If nothing inside has that id, the browser's choice stands; with `inline` it has no effect. Focus trapping and Esc are unchanged.

`fieldMaxWidth` caps the fields in the body, as each field's `maxWidth` does (a CSS length, or px); `'none'` lets them span the body, for a form that edits one value at length. A field's own `maxWidth` still wins.

Desktop (Compose): [Dialog.kt](https://github.com/boxtheta/NativeGUI/blob/main/components/src/main/kotlin/org/boxtheta/ui/components/Dialog.kt)
