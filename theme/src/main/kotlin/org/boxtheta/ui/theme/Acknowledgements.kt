package org.boxtheta.ui.theme

/**
 * The open-source acknowledgements of this library as one plain-text string, for an application's About or
 * licence dialog: `BtAcknowledgements.text()`.
 *
 * The text covers:
 * - this library (BoxTheta NativeGUI, Apache License 2.0) and the libraries it is built on, which every
 *   application that uses it ships: Compose Multiplatform, the Kotlin standard library, kotlinx.coroutines and
 *   Skiko (Compose's graphics layer; all four Apache License 2.0), and Skia (BSD 3-Clause License), which Skiko's
 *   native libraries contain;
 * - what the library's modules on the application's classpath bundle or use: the fonts inside `ui-theme`
 *   (JetBrains Mono, Public Sans; SIL Open Font License 1.1), JediTerm when `ui-terminal` is present (Apache License
 *   2.0) and asnkit's JVM runtime, asnkitrt, when `ui-graph` is (MIT License). A module the application does not use
 *   adds nothing.
 *
 * It does not cover the third-party libraries inside Skia's native build (HarfBuzz, ICU, libpng and others: the
 * text names some of them and says where an application finds the list, but does not acknowledge them), the other
 * transitive dependencies of those libraries (such as the androidx libraries that Compose brings, JediTerm's own
 * dependencies, or Jackson and Woodstox, which asnkitrt brings), nor the application's own dependencies: an
 * application that shows its acknowledgements adds those itself.
 *
 * Each library module carries its part as a resource, so the text follows the modules actually present; they are
 * read with the class loader of this library's `ui-theme` classes. The text is the same on every call (it is
 * built once per class loader and kept), uses `\n` line endings, and its acknowledgement part is wrapped at 79
 * columns, readable in a monospaced or a proportional font.
 */
public object BtAcknowledgements {
    /**
     * The acknowledgements: a header for this library, its direct dependencies, then the third-party components of
     * each library module present, in module order (`ui-theme`, `ui-components`, `ui-terminal`, `ui-editors`, ...).
     *
     * With [includeLicenseTexts] the full licence texts follow, verbatim, each once under a separator and a title
     * line: the Apache License 2.0 (the library's own `LICENSE`, which also covers Compose, Kotlin, kotlinx.coroutines,
     * Skiko and JediTerm as used here), Skia's BSD 3-Clause License, the SIL Open Font License 1.1 of each bundled
     * font family and, when `ui-graph` is present, asnkitrt's MIT License.
     */
    public fun text(includeLicenseTexts: Boolean = false): String = if (includeLicenseTexts) withTexts else withoutTexts

    private val withoutTexts: String by lazy { acknowledgementsText(loader(), includeLicenseTexts = false) }
    private val withTexts: String by lazy { acknowledgementsText(loader(), includeLicenseTexts = true) }

    private fun loader(): ClassLoader = BtAcknowledgements::class.java.classLoader ?: ClassLoader.getSystemClassLoader()
}

/** Where the acknowledgement resources are; one path per module, so jars merged into one never overwrite them. */
internal const val ACKNOWLEDGEMENTS_DIR: String = "boxtheta/acknowledgements"

/** The library's own header and direct dependencies (ui-theme, always present). */
internal const val LIBRARY_ACKNOWLEDGEMENT: String = "$ACKNOWLEDGEMENTS_DIR/library.txt"

/**
 * The library's modules in the order their acknowledgements appear; each may ship `ui-<module>.txt` in
 * [ACKNOWLEDGEMENTS_DIR], and one without third-party components ships none. A module of this repository that is not
 * in a given release, or not on an application's classpath, simply has no resource there.
 */
internal val ACKNOWLEDGEMENT_MODULES: List<String> = listOf("theme", "components", "terminal", "editors", "graph")

internal fun moduleAcknowledgement(module: String): String = "$ACKNOWLEDGEMENTS_DIR/ui-$module.txt"

/**
 * A licence text in [ACKNOWLEDGEMENTS_DIR]/licenses/ (copied there by the build) and its title: in ui-theme, except
 * asnkitrt's, which ui-graph carries, so that it is there only with that module.
 */
internal class LicenseText(val file: String, val title: String) {
    val resource: String get() = "$ACKNOWLEDGEMENTS_DIR/licenses/$file"
}

/** The licence texts in the order they are appended; one that is absent is left out. */
internal val LICENSE_TEXTS: List<LicenseText> = listOf(
    LicenseText("Apache-2.0.txt", "Apache License, Version 2.0"),
    LicenseText("BSD-3-Clause-Skia.txt", "BSD 3-Clause License: Skia"),
    LicenseText("OFL-1.1-JetBrainsMono.txt", "SIL Open Font License, Version 1.1: JetBrains Mono"),
    LicenseText("OFL-1.1-PublicSans.txt", "SIL Open Font License, Version 1.1: Public Sans"),
    LicenseText("MIT-asnkit.txt", "MIT License: asnkitrt"),
)

private val SEPARATOR: String = "=".repeat(79)

/**
 * Builds the text from the resources [loader] finds: the library header, each present module's acknowledgement,
 * then (with [includeLicenseTexts]) the licence texts. Blocks are separated by one empty line; the result ends with
 * a line break.
 */
internal fun acknowledgementsText(loader: ClassLoader, includeLicenseTexts: Boolean): String {
    val blocks = mutableListOf<String>()
    (listOf(LIBRARY_ACKNOWLEDGEMENT) + ACKNOWLEDGEMENT_MODULES.map(::moduleAcknowledgement)).forEach { path ->
        readResource(loader, path)?.let { blocks += it.trim('\n') }
    }
    if (includeLicenseTexts) {
        LICENSE_TEXTS.forEach { license ->
            val text = readResource(loader, license.resource) ?: return@forEach
            blocks += "$SEPARATOR\n${license.title}\n$SEPARATOR\n\n${text.trimEnd('\n')}"
        }
    }
    return blocks.joinToString(separator = "\n\n", postfix = "\n")
}

private fun readResource(loader: ClassLoader, path: String): String? =
    loader.getResourceAsStream(path)?.use { it.readBytes().toString(Charsets.UTF_8) }?.replace("\r\n", "\n")
