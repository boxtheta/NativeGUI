# CodeBlock

A block of code or a command, on `surface-sunken`, with an optional header (file name, language, Copy).

**Props:** `code` (string), `filename`, `language`, `lineNumbers`. Copy uses the Clipboard API and switches to "Copied" for 1.6 s. For syntax colours use the same mapping as the Typst `bt-code.tmTheme`: keywords `signal`, comments `ink-faint`, literals `ink-muted`, definitions bold `ink`. Inline code uses the `code` style on `surface-sunken`.
