# Toast

A brief, non-blocking message about something that just happened. Stacks bottom-right in a `ToastRegion` (`aria-live="polite"`, `z-toast`).

**Props (Toast):** `tone` (`info` | `nominal` | `caution` | `fault`), `title`, `children`, `action` (one small Button), `onDismiss`. **ToastRegion:** `children`, `inline` (previews only).

Tone shows as a 3 px left edge plus the status glyph. Auto-dismiss info and nominal after ~5 s; keep caution and fault until dismissed. Never put the only copy of an error in a toast.
