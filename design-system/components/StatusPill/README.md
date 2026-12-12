# StatusPill

A pill showing a system or document state: glyph + word, in the theta's stadium shape.

States: `nominal` ●, `caution` ▲, `fault` ■, `standby` ○, `info` ●. The glyph and word are mandatory — colour alone never carries status (nominal and fault are close in lightness). Pass `children` to override the default word ("Online", "Degraded", "Released"). Keep it to one or two words. The pill shape is reserved for this component.
