# DescriptionList

Facts about one thing, as name and value pairs.

**Props:** `items` (`[{ id?, term, description, mono? }]`), `layout` (`rows` default: term beside value; `stacked`: term above value, for narrow panels).

A native `dl`. Terms use the `label` style; values are set in the reading face, or with `mono` in the `code` face with tabular figures for identifiers and numbers. An `ink` rule on top and `line` rules between rows, square, like `DataTable`.

Use it for the properties of a single object: a value's type, size and path; a core's device and tool version. For several objects with the same properties, use `DataTable`. For a single headline figure, use `Readout`. Show units with every value, in the value itself.
