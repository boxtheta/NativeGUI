# OnScreenKeyboard

On-screen keyboards for touch HMI screens: a numeric pad and a text keyboard, each also as an editor with its own input box, and as a secondary window that fields can open.

Built for HMI screens on desktops and touch panels, and tested in kiosk mode. The layout is plain and there is no design-system spec behind it.

**Keys:** `NumericKeypad(onKey, layout = KeyboardLayouts.Numeric, enabled, state)` and `TextKeyboard(onKey, layout = KeyboardLayouts.Qwerty, enabled, state, masked)`. Each key reports a `KeyboardAction` to `onKey`: `Insert(text)`, `Backspace`, `Enter`, `MoveCaret(delta)`, `Clear`, `ToggleMask`. `masked` says whether the text being typed is a password: `true` draws the Show / Hide key as "Show", `false` as "Hide", `null` (the default) leaves it out. `TextFieldValue.applyKeyboardAction(action, maxLength)` applies one to a value as a text field would (the selection is replaced, Backspace deletes it, an arrow collapses it).

**Editors:** `NumericKeypadPanel(value, onConfirm, onCancel, title, options, layout, autoFocus)` and `TextKeyboardPanel(value, onConfirm, onCancel, title, options, layout, autoFocus)`. Top to bottom: the title, a prompt line ("Enter a number (for example, 1.2e-3):"), the input box with the whole value selected so the first key replaces it, the keys, then Cancel and the primary "Use value" ("Use text"). `NumericEntryOptions`: `min`, `max`, `step`, `decimals`, `unit`, `required`, `prompt`; the value is checked as it changes, an invalid one is flagged under the box and "Use value" is disabled. Scientific notation is a number (`1.2e-3`, `-4E+6`). `TextEntryOptions`: `maxLength` (with an `n / max` count), `password` (masked), `singleLine` (false: Enter types a line break), `prompt`, `revealLastCharacter` (see Passwords). A hardware keyboard works in the box: Enter confirms, Esc cancels.

**Windows:** `NumericKeypadWindow(open, title, value, onConfirm, onCancel, options, layout)` and `TextKeyboardWindow(…)`. A decorated window titled with the label of the value being edited, holding the editor. Esc, Cancel and the window's close button cancel.

**Fields:** wrap a window's content in `OnScreenKeyboardProvider(enabled = true, textLayout, numericLayout, overlay = false) { … }`. A tap on an editable `TextField`, `SearchField`, `Textarea` or `NumberField` then opens the fitting window (numeric for `NumberField`, text otherwise; `Textarea` multi-line with its `maxLength`, `NumberField` checked against its `min`, `max` and `required`), pre-filled with the field's value. "Use value" writes the result through the field's normal `onChange`; Cancel changes nothing. Without a provider (the default) the fields behave exactly as before. With `overlay = true` the same panel opens inside the window instead of in a window of its own: a modal layer (`ModalOverlay`: scrim, focus trapped, Esc and Cancel cancel) with the panel at the bottom centre, the field's label as its title. Use it on a kiosk compositor that cannot show a second window (see Limits: cage).

## Layouts

A layout is data: `KeyboardLayout(name, layers)`, each `KeyboardLayer(name, rows)` a list of rows of `KeyboardKey(label, kind, weight, name)`. `kind` is `Text(output, shiftedOutput)`, `Backspace`, `Clear`, `Enter`, `CaretLeft`, `CaretRight`, `ToggleMask(unmaskedLabel, unmaskedName)`, `Shift` or `Layer(name)`; `weight` is the key's share of its row; `name` is what assistive technology and UI tests call it. AZERTY or a hex pad is another value, not more code.

Shipped in `KeyboardLayouts`:

- `Numeric`, the default pad, follows the user's reference pad: 7 8 9 Backspace / 4 5 6 Clear / 1 2 3 e / − 0 . +. Calculator order; − and + type the character (for exponents), they do not toggle the sign.
- `Integer`: the same without `e`, `.` and `+`.
- `Qwerty` and `Qwertz` (with ü, ö, ä): letters, Shift, Backspace, then `123`, ← → caret, space, Enter and Show / Hide (password only); `123` switches to a numbers-and-symbols layer and `ABC` back.

## Passwords

With `TextEntryOptions(password = true)` the input box is masked and the last key of the bottom row (both layers) is a toggle: "Show" (named "Show password") while masked, "Hide" ("Hide password") while shown; its toggleable state is on while the text is shown. It starts masked every time the panel or window opens. Without `password` the key is not drawn and the space bar takes its width. There is no key that hides the keyboard: Cancel, Esc and the window's close button do that.

While masked, a character typed on a key or a hardware keyboard is shown in clear at its place for `OnScreenKeyboardSpec.REVEAL_LAST_CHARACTER_MS` (1000 ms, on the composition's frame clock), then becomes a bullet, as on phones. Only the latest character is shown: typing the next masks it, and so do Backspace, a caret key (even with nowhere to move), Clear, any edit that is not one typed character (paste, several characters at once), a selection change, Show / Hide, confirm, cancel and the input box losing focus. A line break is never shown. It is a `VisualTransformation` with one output character per input character, so caret and selection are unchanged. Set `revealLastCharacter = false` for screens that are watched over the operator's shoulder.

## Behaviour

- **Keys act on press-down,** not on release, as HMI panels do; the key shows pressed while a finger or the button is down.
- **Repeat:** Backspace and the caret arrows repeat while held, after 500 ms, every 50 ms.
- **Shift** is on for one character. A second tap within 400 ms, or holding it for 500 ms, locks it (Caps Lock); a tap then turns it off. A layer switch turns it off.
- **Multi-touch:** every key follows its own pointer, so a second finger on another key registers while the first is still down.
- **Focus:** keys are never focusable and not Tab stops; pressing one leaves focus where it was. Each is a button with a name for assistive technology and UI tests.
- **No hover state.** Pressed: `surface-raised` ground, `ink` border. Shift on: `signal-soft`; Caps Lock: `signal` with `on-signal` text.
- **Look:** key caps like `Kbd` at touch size (`line` border, heavier bottom edge, `radius-sm`, `surface`) on a `surface-sunken` tray; single characters in `data-lg`, words in `data`. Keys are 48 dp tall (56 dp on the numeric pad) and at least 48 dp wide per unit of weight. No animation, so reduced motion needs nothing.

## How the windows work

Each is a `BtDialogWindow` (see `Window.md`): the native title bar on macOS and BoxTheta's own (the field's label and a close button) on Windows and Linux, owned by the window that opens it, so it stays above that window and focus returns to it when it closes; it does not block that window, which keeps taking input and updating while the keyboard is open (`modal = true` on `NumericKeypadWindow` and `TextKeyboardWindow` blocks it, for a value that must be answered first); not resizable; sized to its content and placed at the bottom centre of the owner (where the user moves it, it stays while open). Its input box has focus on open. A window is a new composition root, so the owner's theme (dark, reduced motion) is passed to it again. In a headless JVM the window functions show nothing.

## Limits

- Not tried on a touch screen. AWT delivers most touch panels as a mouse, so a field opens its keyboard on any tap or click under a provider; Tab focus opens nothing. Press-down and multi-touch were tested with Compose's injected touch input only.
- Fields open the window on a tap; placing it so it does not cover the field is not attempted.
- A plain `BasicTextField` an application writes itself is not wired to the provider; use the windows or panels directly from its own tap handler.
- `Combobox`, `Select` and other inputs do not open a keyboard.
- SearchField's result is set as typed text; it does not run `onSearch`.
- The decimal separator is `.` only, as in `NumberField`. A layout with a `,` key types a comma that the numeric check refuses.
- Compose 1.13 sets a text field's Password semantics once, from its first composition: after Show, assistive technology still reports the box as a password (obfuscated) although the text is drawn in clear. Copy and cut follow the drawing: off while masked (a revealed character never has a selection), on while shown.
- One keyboard window at a time under a provider. It is not modal. A tap on another field while it is open does nothing by default (`whileOpen = OnScreenKeyboardWhileOpen.Ignore`), so a stray tap cannot lose what was typed; with `Replace` the keyboard moves to the tapped field and what was typed for the first is dropped without a question. Other controls of the owner window work as usual while it is open.
- With `overlay = true` the panel is a modal layer inside the window, so there the rest of the window takes no input while it is open (it still updates).
- **cage (the Wayland kiosk compositor) cannot use the keyboard windows; use `overlay = true` there.** Measured with cage 0.2.0 (wlroots 0.18, Xwayland 24.1, AWT on X11); cage's main branch (read 2026-12-10) still neither answers XWayland configure requests nor restacks XWayland windows. Cage maximises the application's first window and never grants an XWayland window's own requests to resize, move or raise it. AWT creates a dialog's X window while it is still 0 × 0 and then asks for its size, so the keyboard window stays 1 × 1 (invisible). Even a window created at its size gets no pointer or touch input: wlroots puts every newly mapped XWayland window at the bottom of the X stacking order and cage never raises it, so the maximised main window, which covers the screen, takes every pointer event. An override-redirect window does take input, but cage draws it at the screen's top-left corner whatever its position.
- The real-window test (`./gradlew :components:windowTest`) runs on a desktop session with posted AWT mouse events; it is skipped by `./gradlew test`, which runs headless.
