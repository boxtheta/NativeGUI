# Divider

A hairline that separates groups of content.

**Props:** `orientation` (`horizontal` default, or `vertical`), `label` (a group name set on the line, horizontal only).

A `line` hairline: an `hr` when plain, a `role="separator"` element when labelled or vertical. The label uses the `label` style and sits at the start of the line. Horizontal dividers carry `space-4` above and below; vertical ones stretch to the row they sit in.

Reach for space first: a divider is for the places where space alone leaves two groups looking like one. Between the sections of a form or a panel, not between every row of a list (tables and `DescriptionList` draw their own rules). Never as decoration.
