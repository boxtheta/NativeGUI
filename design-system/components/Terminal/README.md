# Terminal

A live terminal for tooling UI: a shell on a build host, a simulator console, a board's UART bridged over a WebSocket.

It is xterm.js (full VT100/xterm emulation: colours, cursor movement, full-screen programs, resize) in a BoxTheta frame: a header with the title and a StatusPill, and the screen on `surface-sunken` in `code`-sized JetBrains Mono. Its sixteen colours come from the `ansi-*` tokens and follow the theme.

**Props:** `transport` (where the bytes go, below), `title` (header text and accessible name, default "Terminal"), `height` (CSS length, default 360 px), `fontSize` (default 13), `scrollback` (lines, default 5000), `autoConnect` (default `true`; `false` shows a Connect button), `readOnly` (output only: logs, CI streams), `onStatusChange(status, detail)`. A ref exposes `connect()`, `disconnect()`, `write(data)`, `clear()` and `focus()`.

**Transports.** The component talks to a small interface, `{ connect(handlers), send(data), resize?(cols, rows), close() }`, so any service can be wired in. Two come with it:

- `Terminal.webSocket(url, { protocols?, binary?, encodeResize? })` — a raw stream: every frame is terminal data in both directions. Binary frames are passed to xterm as bytes, so UTF-8 split across frames decodes correctly. `binary: true` sends keystrokes as bytes; `encodeResize(cols, rows)` returns a frame for services that accept resizes (for example a JSON message).
- `Terminal.loopback({ prompt?, banner?, commands? })` — a local echo shell with `help`, `echo`, `clear` and your own commands. For previews, demos and tests.

Create the transport once (outside render, or memoised): a new transport object reconnects. Every transport must accept `connect()` again after `close()`.

**Status** shows in the header as a StatusPill with a word: Not connected (standby), Connecting (info), Connected (nominal), Disconnected (standby), Error (fault). Errors and abnormal closes also show a one-line detail under the header. After a close or an error the header offers Reconnect.

**Keyboard.** The frame is one Tab stop. Enter moves into the terminal, which then takes every key, Tab included, as a terminal must. Shift+Esc hands focus back to the frame, and the next Tab moves on, so keyboard users are never trapped. Clicking the screen also moves into the terminal. The header shows both keys. Inside the terminal the focus ring is drawn inset.

Use it for live sessions. For a fixed snippet use CodeBlock; for structured results use DataTable or Readout.
