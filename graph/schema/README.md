# The graph document format, version 3

`boxtheta-graph.asn` is the specification of the `boxtheta.graph` document, version 3: a document is the JER
(X.697 JSON encoding) of one `GraphDocument` value of this ASN.1 module, or its XER (X.693 XML encoding). The
`graph` module reads and writes both with asnkit's JVM runtime (`org.boxtheta:asnkitrt`), from the compiled
module. `graph/README.md` ("JSON format") describes the format for readers.

| File | What it is |
| --- | --- |
| `boxtheta-graph.asn` | The ASN.1 module: the source of truth, edited by hand. |
| `boxtheta-graph.asni` | The module compiled by asnkitcc, which the runtime loads. **Generated.** |
| `boxtheta-graph.schema.json` | JSON Schema (draft 2020-12) of the JER of `GraphDocument`. **Generated.** |
| `boxtheta-graph.xsd` | XML Schema of the XER of `GraphDocument`. **Generated.** |

The generated files are committed and never edited by hand. All four ship in the `graph` jar under
`org/boxtheta/ui/graph/schema/`; `GraphJsonFormat.asn1Module`, `.jsonSchema` and `.xmlSchema` give the text.

## Regenerating

After changing `boxtheta-graph.asn`, regenerate the other three and commit the four files together:

```text
./gradlew :graph:generateGraphSchemas
```

The task runs asnkitcc 2.0.0, the release of the runtime the module depends on (`org.boxtheta:asnkitrt:2.0.0`;
the `.asni` is format 2.2), found as `-Pasnkitcc=/path/to/asnkitcc`, else the `ASNKITCC` environment variable, else
`asnkitcc` on the `PATH`; it fails with a message saying so when there is none. It is not part of `build` or `test`.
asnkitcc is on crates.io (`cargo install asnkitcc --version 2.0.0`); asnkit's releases are at
https://github.com/boxtheta/asnkit. The `.asni` names the compiler that wrote it, release included, so regenerate
with the same release as the checked-in files, or all four change. By hand, in this directory:

```text
asnkitcc compile -o boxtheta-graph.asni boxtheta-graph.asn
asnkitcc schema --format json-schema -t GraphDocument -o boxtheta-graph.schema.json boxtheta-graph.asn
asnkitcc schema --format xsd -t GraphDocument -o boxtheta-graph.xsd boxtheta-graph.asn
```

Each prints these warnings, all expected: `JsonObject`, `JsonMember` and `JsonValue` refer to one another (asnkit
decodes at most 128 levels); the single value of `Format` and the ranges of the five REALs (`Point.x`, `Point.y`,
`Size.width`, `Size.height`, `JsonValue.number`) are not enforced by any runtime (the schemas have them, the
library's reader checks them); and, for the XML Schema only, that it does not tell the size of `Identifier`.

`GraphSchemaToolTest` fails when a checked-in file is not byte for byte what asnkitcc makes of the module now. It
and the other tool tests (documents through DER and XER and back with `asnkitcc convert`, the JVM runtime and the
tool writing the same bytes, documents validated against the JSON Schema with Python's `jsonschema` and against
the XML Schema with `xmllint`) find asnkitcc the same way, and are skipped when there is none.

## What the schemas check, and what they do not

The schemas check the members of every object (no others: there are no extension markers), their JSON or XML
types, `format` = `boxtheta.graph` (`"const"`, `xs:enumeration`), `version` = 3, ids that are not empty, a value
with exactly one of its six kinds, and the REAL ranges of the module: coordinates and numbers finite (in JSON a
number or `"-0"`, never `"INF"`, `"-INF"` or `"NaN"`; in XML no special-value element), sizes finite and greater than
0 (`"exclusiveMinimum": 0`). The JSON Schema has the default of each member with one (`"default"`), as an
annotation. They do not check, and only the library's reader does:

- unique ids (nodes, connections, frames, ports on one side of a node) and unique names in one object;
- connections that run from an existing output port to an existing input port;
- positions and sizes within the 32-bit float range (`1e39` passes the schemas);
- in XML, the text of a REAL (the XML Schema has no type for it), and the size of an id.

asnkit's decoders take `null` for an `OPTIONAL` or `DEFAULT` member as that member left out (X.697 27.3.4), and so
do the reader and the JSON Schema (`"type": ["string", "null"]` and the like); the writer never writes it.

asnkit's runtime itself checks none of the single value and the ranges (it says so when compiling); the reader
checks them after decoding. Everything else the schemas check, asnkit's strict decoders (2.0.0) refuse alone:
unknown members or elements, a value with no kind, an unknown one or two, a name or element given twice, members out
of order in XML, and in XML whatever BASIC-XER does not have (attributes, namespaces, comments, processing
instructions, CDATA sections, a document type declaration, any XML declaration but
`<?xml version="1.0" encoding="UTF-8"?>`, white space before the document element without it).

## Documents written with asnkit 2.0.0-rc9

Early versions of this module were built on a release candidate of asnkit, 2.0.0-rc9. What they wrote in JSON is
the same, byte for byte, as what the module writes now. Their XML wrote a REAL zero as `0.0E0` and minus zero as
`-0.0E0`, which are not X.680 realnumbers and which asnkit's strict decoder refuses since 2.0.0-rc91 (it writes `0`
and `-0`; nothing else of the XML changed): the reader rewrites exactly those two texts, as the whole text of an
`x`, `y`, `width`, `height` or `number` element, before decoding, so such documents still read. `GraphAsnkitTest`
keeps documents written with rc9 and checks both.

Two JSON documents that rc9 read differently, neither of which the module ever wrote: a JSON number beyond the
64-bit float range (`1e400`, `1e-400`) is now an error ("number out of range"; rc9 read them as `"INF"`, refused,
and 0), and a JSON number `-0.0` is plus zero (minus zero is only the string `"-0"`, which the writer writes).

## Building the `graph` module

The runtime, `org.boxtheta:asnkitrt:2.0.0` (MIT; it brings Jackson's CBOR format and Woodstox), comes from Maven
Central like the library's other dependencies, so building needs nothing more. asnkitcc is needed only to
regenerate the files above and for the tool tests.
