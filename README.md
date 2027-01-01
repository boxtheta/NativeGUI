# NativeGUI

BoxTheta desktop component library in Compose Multiplatform.

- `./gradlew run` opens the component gallery. `./gradlew run -PkeyboardOverlay` (or the system property
  `-Dboxtheta.gallery.keyboardOverlay=true`) makes its OnScreenKeyboard page open the keyboards inside the window,
  as a kiosk compositor that shows one window (cage) needs.
- `./gradlew test` runs the keyboard and render tests; `./gradlew check` runs them and the public API check
  (`checkKotlinAbi`, see "Public API" below).
- `./gradlew :terminal:windowTest` runs the terminal's real-window tests (they open windows);
  `:components:windowTest` and `:editors:windowTest` do the same for the components and the editors.
- `./gradlew screenshots` renders every gallery page headless to `screenshots/` (both themes, 1x and 2x);
  `./gradlew splitScreenshots` writes the light-and-dark pictures of the desktop-only components to
  `screenshots/split/`.

Building needs JDK 25. Every dependency comes from Maven Central and Google's Maven repository, except JediTerm (for
`terminal`), which comes from JetBrains' IntelliJ dependencies repository; Gradle plugins also come from the Gradle
Plugin Portal. `settings.gradle.kts` (and `build-logic/settings.gradle.kts`) declare them.

Modules: `theme` (tokens, fonts, `BtTheme`), `components` (the components), `terminal` (Terminal, on JetBrains
JediTerm), `editors` (HexEditor and TableEditor), `graph` (GraphEditor, a node graph editor; its document format is
read and written with asnkit's JVM runtime), `charts` (LineChart, ChartStack, Histogram and HeatMap), `testkit` (headless renderer, test host), `gallery` (the gallery,
`./gradlew screenshots` and `./gradlew splitScreenshots`).

`design-system/` holds the design system the library implements: `tokens.json` and the fonts, from which
`theme` generates its tokens at build time, and a specification per component (`components/<Name>/README.md`).
The gallery's first section of a page reproduces that component's `preview.html` instance for instance. Comments in
the sources cite the design system's web implementation (`bundle.css`, `bundle.js`, `index.d.ts`) and parts of the
development repository that are not in the public release either: the browser reference renderings the gallery is
compared with (`reference/`, `tools/compare`) and a kiosk build of the gallery (`kiosk/`).

## Terminal

`org.boxtheta.ui.terminal.Terminal` (module `terminal`) shows a JediTerm screen in a BoxTheta frame:

```kotlin
val transport = remember { TerminalTransports.webSocket("wss://host/tty") } // or TerminalTransports.loopback()
val state = rememberTerminalState()
Terminal(transport, title = "dma_core · sim", height = 360.dp, state = state, onStatusChange = { status, detail -> })
// state.status, state.connect(), state.disconnect(), state.write("…"), state.clear(), state.focus()
```

Any data source can be a `TerminalTransport` (`connect`, `send`, optional `resize`, `close`). The frame is
one Tab stop: Enter or a click moves focus into the screen, which then takes every key including Tab;
Shift+Esc comes back. In a window the screen is a Swing component (`SwingPanel`). Call
`TerminalInterop.enableOverlayBlending()` first thing in `main` (the gallery does) so that Menu lists,
Tooltips and Dialogs draw above it; without that call the screen covers any Compose content that overlaps
it. The call sets Compose's experimental `compose.interop.blending` property.
On macOS a click on an overlay where it covers the screen still goes to the terminal, so keep clickable
overlays off it.
Rectangular clipping and scrolling containers do clip it. JediTerm comes from JetBrains' repository
(declared in `settings.gradle.kts`, limited to `org.jetbrains.jediterm`).

## Other modules and specs

The `graph` module is a node graph editor for visual scripting (spec: `graph/README.md`; its document format:
`graph/schema/boxtheta-graph.asn`).
The `editors` module has a hex editor for bytes held in memory and a spreadsheet-like table editor of typed text
cells with CSV import and export (spec: `editors/README.md`). The `charts` module draws data: lines and areas over a shared axis, bars, and tables in shades (spec:
`charts/README.md`). On-screen numeric and text keyboards for touch panels
are in `components` (spec: `components/OnScreenKeyboard.md`). Windows with a BoxTheta title bar and
menu bar (`BtWindow`, `BtDialogWindow`; native frame and system menu bar on macOS, where `ApplicationMenuBar` keeps the
application's menus there for windows that have none) are in `components` (spec:
`components/Window.md`). `ScrollArea` scrolls its content vertically, horizontally or both with a visible scrollbar
per overflowing axis (for example a long text such as `BtAcknowledgements.text(includeLicenseTexts = true)` in a
fixed-height block), and `Scrollbar` puts the same bar beside a `LazyColumn` or other scrolling content (spec:
`components/ScrollArea.md`). `ListView` is a list of any length, a million rows too, with one row selected, whose rows the
application draws (spec: `components/ListView.md`). `DockLayout` docks panels as an IDE does: tabbed groups in splits, rearranged by
dragging tabs or from a panel menu, and floating windows that are real windows owned by the main one; the layout is
an immutable model an application can store as text (spec: `components/Dock.md`). Floating needs real windows, so
docking does not suit a single-window kiosk.

## Using the library

Each module is its own artifact, `org.boxtheta:ui-<module>`, so an application takes only what it uses. Releases
are published to Maven Central, from 0.1.0 on; `CHANGELOG.md` says what is in each. Compose's own dependencies also need Google's Maven repository. To use
a build of your own instead, `./gradlew publishToMavenLocal` installs every module in the local Maven repository
(`~/.m2/repository`), and `./gradlew publishAllPublicationsToCheckRepository` writes the same files to
`build/publish-check`, a Maven repository directory that a build can also point at.

```kotlin
repositories {
    mavenCentral()
    google()
    // Only for ui-terminal (JediTerm):
    maven("https://packages.jetbrains.team/maven/p/ij/intellij-dependencies")
}

dependencies {
    implementation("org.boxtheta:ui-components:0.6.0") // brings ui-theme
    implementation("org.boxtheta:ui-terminal:0.6.0")   // optional
    implementation("org.boxtheta:ui-editors:0.6.0")    // optional: HexEditor, TableEditor
    implementation("org.boxtheta:ui-graph:0.6.0")      // optional: GraphEditor
    implementation("org.boxtheta:ui-charts:0.6.0")     // optional: LineChart, ChartStack, Histogram, HeatMap
}
```

`ui-charts` (the `charts` module) is there from 0.6.0 on. It needs nothing but the components.

`ui-graph` (the `graph` module) is on Maven Central from 0.5.1 on: 0.1.0 was released without it. It brings
asnkit's JVM runtime, `org.boxtheta:asnkitrt`, which is on Maven Central too.

The jars are built for JDK 25 and Compose Multiplatform 1.13.0. Each module is published with a sources jar and a
javadoc jar (Dokka HTML). To publish a release: raise `version` in
`build-logic/src/main/kotlin/boxtheta.module.gradle.kts` (Maven Central does not replace a published version);
`publishAllPublicationsToCheckRepository` writes the files to `build/publish-check` to look at first.
`./gradlew verifyCentralRelease` checks, before anything is uploaded, what cannot be corrected once a release is on
Maven Central: that the POMs' project and SCM addresses are exactly this repository's,
`https://github.com/boxtheta/NativeGUI` (the default of the Gradle property `boxtheta.projectUrl`), that this address
opens for anyone (an unauthenticated request answers 200), that the version is not a SNAPSHOT, that every generated
POM has a name, description, URL, licence, developer and SCM, and that the files are signed. It prints the version
being released; a pre-release (`-alpha.N`) may go to Maven Central. It is the only task that contacts the
repository's address: `build` and `check` do not. `./gradlew publishToMavenCentral` runs it first, then uploads every
module to the Maven Central Portal as one deployment, to be released on central.sonatype.com
(`publishAndReleaseToMavenCentral` releases it directly); it needs the Gradle properties `mavenCentralUsername` and
`mavenCentralPassword` (a Portal user token), set in `~/.gradle/gradle.properties` or as `ORG_GRADLE_PROJECT_<name>`
environment variables, and a signing key, by one of two routes:

- A key kept in a GnuPG keyring is used through the local `gpg` command and gpg-agent, so the secret key never
  leaves the keyring and no property carries its passphrase: `./gradlew publishToMavenCentral
  -Psigning.gnupg.keyName=<key id or fingerprint>` (Gradle's own `signing.gnupg.*` properties; also
  `signing.gnupg.homeDir`, an absolute path, for a keyring other than the default one, and `signing.gnupg.executable`
  when `gpg` is not on the `PATH`). Gradle runs `gpg --local-user <key> --no-tty --batch --detach-sign` for each
  file, and gpg asks gpg-agent for the passphrase: from its cache, or else through the agent's pinentry. A graphical
  pinentry (pinentry-mac, pinentry-gnome3, …) asks once and the agent keeps the passphrase for the rest of the run;
  a terminal pinentry (curses, tty) cannot be relied on under Gradle, which gives gpg no terminal, so with one of
  those, put the passphrase in the agent's cache first by signing anything with the key in a terminal, e.g.
  `echo x | gpg --local-user <key> --clearsign >/dev/null`, shortly before (by default the agent keeps it 10 minutes
  after its last use, 2 hours at most). With no cached passphrase and no usable pinentry the first signing task
  fails (`gpg: signing failed: No pinentry`, or `Inappropriate ioctl for device` from a terminal pinentry) before
  anything is uploaded.
- An ASCII-armoured secret key in the Gradle property `signingInMemoryKey`, with `signingInMemoryKeyPassword` (its
  passphrase, when it has one), for example from a CI secret.

When both are set, `signingInMemoryKey` wins. With either set, every publish signs its files (`.asc`); with neither,
nothing is signed, so building, testing and `publishAllPublicationsToCheckRepository` need no key. No other task
publishes to Maven Central.

## Public API

The public API of each published module is recorded in `<module>/api/<module>.api` (the Kotlin Gradle plugin's ABI
validation; the modules are compiled in explicit API mode, so every public declaration says so). `./gradlew check`
(or `./gradlew checkKotlinAbi` alone) fails when the compiled public API differs from those files;
`./gradlew updateKotlinAbi` writes them again. Update them deliberately when the API changes, and review the diff: a
removed or changed line breaks binary compatibility with code built against an earlier release.

## Acknowledgements in an application

`org.boxtheta.ui.theme.BtAcknowledgements` (module `theme`) returns the library's open-source acknowledgements as
one plain-text string, for an application's About or licence dialog:

```kotlin
val text = BtAcknowledgements.text()                            // acknowledgements only
val full = BtAcknowledgements.text(includeLicenseTexts = true)  // followed by the full licence texts
```

It covers this library, the libraries it is built on (Compose Multiplatform, Kotlin, kotlinx.coroutines, and
Skiko, Compose's graphics layer), Skia (BSD 3-Clause License), which Skiko's native libraries contain and every
application therefore ships, and what the modules on the application's classpath bundle or use (the fonts; JediTerm
when `ui-terminal` is there; asnkit's JVM runtime, asnkitrt, when `ui-graph` is). With `includeLicenseTexts = true`
the Apache License 2.0, Skia's BSD licence and the fonts' OFL texts follow, and asnkitrt's MIT licence when `ui-graph`
is there. It does not cover the third-party libraries inside Skia's native build (HarfBuzz, ICU, libpng and others;
the text says where to find their list), other transitive dependencies (such as the androidx libraries Compose
brings, JediTerm's own, or Jackson and Woodstox, which asnkitrt brings) nor the application's own dependencies, which
the application adds itself.

## Languages

The library has words of its own: what a screen reader is told ("Sorted ascending"), the buttons of the on-screen keyboards, the menus of the
editors, "No panels open". They are in English, and an application that is translated says which language it speaks:

```kotlin
BtLanguage.current = "de"   // a BCP 47 tag; at the start or at any time after, since what is on screen follows
```

The library does not go by the system's language by itself: an application without a translation would come out in two languages. What a
translation lacks is shown in English. The library comes with English and Polish.

**To translate it,** put a file for the language beside `en.json` in `src/main/texts/` of `components`, `editors`, `graph`, `charts` and `terminal`: `de.json`,
with the same keys. Values in braces (`{title}`) stay as they are; a text that goes by a number has a form for each case the language tells apart
(`one`, `few`, `many`, `other`, … as Unicode's CLDR names them); a key with `@` before it is a note for whoever translates. The build fails when a
translation has a key or a value in braces that English does not have, and says how much is missing. An application can also bring a language
the library lacks: `boxtheta/texts/ui-components/de.properties` on its class path, with the lines that the build makes of such a file
(`dock.close=Schließen`).

**To see what is not translated,** set `BtLanguage.PSEUDO`: every text of the library comes out as `[Çļöšé·]`, longer than it is, so that what has no
accents is somebody else's, and what is cut off has no room for a longer language.

**From right to left:** the library does not turn round by itself with the language. An application in Hebrew or Arabic provides the direction, around
its windows and at the start of their content:

```kotlin
CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { … }
```

The components are mirrored then, and values keep their direction: numbers, units, paths and code read from left to right. A value inside a sentence is
the application's to mark, with U+2066 before it and U+2069 after it, or `40 °C` in a Hebrew sentence is shown as `C° 40`. The editors and the graph
are not mirrored; of a chart the title is, and its axes run from left to right.

**In the library's own code** a word on screen comes from `Texts`, which the build makes of `en.json` (`boxtheta.texts` in `build-logic`):
`Texts.dock.closePanel(title = …)`. Ask for it when it is shown, and keep none in a `val` or in `remember`, or it stays in the old language. Errors for
whoever calls the library wrongly or writes a document by hand (`require`, the graph format's messages) are in English and not translated.

## License

Apache License 2.0: see `LICENSE` and `NOTICE`. The bundled fonts (JetBrains Mono, Public Sans) are under the SIL Open Font License 1.1 (`licenses/`). `terminal` uses JediTerm, by JetBrains and contributors, which its authors offer under the GNU LGPL 3.0 or the Apache License 2.0 and which this library uses under the Apache License 2.0, unmodified, as a separate dependency that an application can replace. `graph` uses asnkit's JVM runtime (`org.boxtheta:asnkitrt`, by BoxTheta), which is under the MIT License (`licenses/MIT-asnkit.txt`), as a separate dependency. The BoxTheta name and logo are not covered by the Apache License. `BtAcknowledgements.text()` (above) gives an application the same acknowledgements as text, and also acknowledges Skia (BSD 3-Clause License, `licenses/BSD-3-Clause-Skia.txt`), which is not part of this library's jars but of Skiko's native libraries, which every Compose Multiplatform application ships.
