package org.boxtheta.ui.theme

import java.io.File
import java.net.URL
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** BtAcknowledgements with ui-theme alone on the classpath (this module's tests do not see the other modules). */
class AcknowledgementsTest {
    private val repo = File(System.getProperty("boxtheta.repoDir") ?: error("boxtheta.repoDir is not set (theme/build.gradle.kts)"))

    private fun repoText(path: String): String = File(repo, path).readText().replace("\r\n", "\n").trimEnd('\n')

    private fun occurrences(text: String, part: String): Int = text.split(part).size - 1

    @Test fun startsWithTheLibraryHeader() {
        val text = BtAcknowledgements.text()
        assertTrue(text.startsWith("BoxTheta NativeGUI\nCopyright 2026 BoxTheta\n\n"), text.take(200))
        assertTrue("Apache License, Version 2.0" in text)
        assertTrue("https://www.apache.org/licenses/LICENSE-2.0\n" in text)
    }

    @Test fun acknowledgesTheDirectDependencies() {
        val text = BtAcknowledgements.text()
        for (part in listOf(
            "Compose Multiplatform", "https://github.com/JetBrains/compose-multiplatform",
            "Kotlin standard library", "https://github.com/JetBrains/kotlin",
            "kotlinx.coroutines", "https://github.com/Kotlin/kotlinx.coroutines",
        )) {
            assertTrue(part in text, part)
        }
    }

    @Test fun acknowledgesSkikoAndSkia() {
        val text = BtAcknowledgements.text()
        val flat = text.replace(Regex("\\s+"), " ")
        assertTrue("  Skiko (org.jetbrains.skiko), published by JetBrains\n    https://github.com/JetBrains/skiko\n    Licence: Apache License, Version 2.0\n" in text)
        assertTrue(
            "  Skia\n    Copyright (c) 2011 Google Inc. All rights reserved.\n    https://skia.org\n    Licence: BSD 3-Clause License\n" in text,
        )
        for (part in listOf(
            "Compose Multiplatform draws with Skiko. Skiko's native libraries (the skiko-awt-runtime jars), which an " +
                "application that uses BoxTheta NativeGUI includes as well, contain Skia, which is licensed under the " +
                "BSD 3-Clause License, not under the Apache License:",
            "Skia's native build also contains third-party libraries under their own licences (among them HarfBuzz, " +
                "ICU, libpng, libjpeg-turbo, libwebp, zlib, Expat and, on Linux, FreeType).",
            "so this text does not acknowledge them",
            "the DEPS file of the Skia version its Skiko is built from (https://github.com/JetBrains/skia).",
        )) {
            assertTrue(part in flat, part)
        }
        // Only the libraries the intro calls Apache-licensed come before Skia's paragraph.
        assertTrue(text.indexOf("kotlinx.coroutines (") < text.indexOf("Skiko (") && text.indexOf("Skiko (") < text.indexOf("Compose Multiplatform draws"))
        assertTrue(text.indexOf("Skia's native build") < text.indexOf("The ui-theme module bundles"), "library header before the modules")
        assertEquals(1, occurrences(text, "Copyright (c) 2011 Google Inc."), "Skia's copyright once without the licence texts")
    }

    @Test fun acknowledgesTheBundledFonts() {
        val text = BtAcknowledgements.text()
        for (part in listOf(
            "  JetBrains Mono\n    Copyright 2020 The JetBrains Mono Project Authors\n    https://github.com/JetBrains/JetBrainsMono\n",
            "  Public Sans\n    Copyright 2015 The Public Sans Project Authors\n    https://github.com/uswds/public-sans\n",
            "SIL Open Font License, Version 1.1",
        )) {
            assertTrue(part in text, part)
        }
        assertTrue(text.indexOf("Compose Multiplatform") < text.indexOf("JetBrains Mono"), "library header before the modules")
    }

    @Test fun nothingFromModulesThatAreNotOnTheClasspath() {
        val text = BtAcknowledgements.text(includeLicenseTexts = true)
        assertFalse("JediTerm" in text, "ui-terminal is not on this classpath")
        assertFalse("ui-terminal" in text)
    }

    @Test fun licenseTextsAreAppendedOnceEachAndVerbatim() {
        val plain = BtAcknowledgements.text()
        val full = BtAcknowledgements.text(includeLicenseTexts = true)
        assertTrue(full.startsWith(plain.trimEnd('\n')), "the acknowledgements come first, unchanged")
        val apache = repoText("LICENSE")
        val skia = repoText("licenses/BSD-3-Clause-Skia.txt")
        val jetBrainsMono = repoText("licenses/OFL-1.1-JetBrainsMono.txt")
        val publicSans = repoText("licenses/OFL-1.1-PublicSans.txt")
        val licences = listOf("LICENSE" to apache, "Skia BSD" to skia, "JetBrains Mono OFL" to jetBrainsMono, "Public Sans OFL" to publicSans)
        for ((name, licence) in licences) {
            assertEquals(1, occurrences(full, licence), name)
            assertFalse(licence in plain, "$name without includeLicenseTexts")
        }
        val positions = licences.map { (_, licence) -> full.indexOf(licence) }
        assertEquals(positions.sorted(), positions, "Apache, then Skia's BSD, then the two OFL texts")
        assertTrue(full.indexOf(skia) > plain.trimEnd('\n').length, "Skia's licence text after the acknowledgements")
        val separator = "=".repeat(79)
        assertEquals(8, occurrences(full, "$separator\n"), "a separator above and below each of the four titles")
        assertTrue("$separator\nApache License, Version 2.0\n$separator\n\n${apache.take(40)}" in full)
        assertTrue("$separator\nBSD 3-Clause License: Skia\n$separator\n\nCopyright (c) 2011 Google Inc. All rights reserved.\n" in full)
        assertEquals(1, occurrences(full, "Redistribution and use in source and binary forms"), "the BSD text once")
        assertTrue("$separator\nSIL Open Font License, Version 1.1: JetBrains Mono\n$separator\n" in full)
        assertTrue("$separator\nSIL Open Font License, Version 1.1: Public Sans\n$separator\n" in full)
    }

    @Test fun plainTextWithWrappedLines() {
        for (text in listOf(BtAcknowledgements.text(), BtAcknowledgements.text(includeLicenseTexts = true))) {
            assertFalse('\r' in text)
            assertTrue(text.endsWith("\n") && !text.endsWith("\n\n"))
        }
        assertFalse("\n\n\n" in BtAcknowledgements.text(), "blocks are separated by one empty line")
        val long = BtAcknowledgements.text().lines().filter { it.length > 79 }
        assertTrue(long.isEmpty(), "lines over 79 columns: $long")
    }

    @Test fun builtOnceAndTheSameEveryTime() {
        assertSame(BtAcknowledgements.text(), BtAcknowledgements.text())
        assertSame(BtAcknowledgements.text(true), BtAcknowledgements.text(true))
        val loader = javaClass.classLoader
        assertEquals(BtAcknowledgements.text(true), acknowledgementsText(loader, includeLicenseTexts = true))
    }

    @Test fun copesWithAnySubsetOfTheResources() {
        val real = javaClass.classLoader
        fun only(vararg paths: String) = object : ClassLoader(null) {
            override fun getResource(name: String): URL? = if (name in paths) real.getResource(name) else null
        }
        assertEquals("", acknowledgementsText(only(), includeLicenseTexts = true).trim())
        val headerOnly = acknowledgementsText(only(LIBRARY_ACKNOWLEDGEMENT), includeLicenseTexts = true)
        assertTrue(headerOnly.startsWith("BoxTheta NativeGUI\n"))
        assertFalse("JetBrains Mono" in headerOnly)
        assertFalse("=".repeat(79) in headerOnly)
        val fontsAndOneText = acknowledgementsText(
            only(moduleAcknowledgement("theme"), LICENSE_TEXTS.first { it.file == "OFL-1.1-PublicSans.txt" }.resource),
            includeLicenseTexts = true,
        )
        assertTrue(fontsAndOneText.startsWith("The ui-theme module bundles"))
        assertEquals(1, occurrences(fontsAndOneText, repoText("licenses/OFL-1.1-PublicSans.txt")))
        assertFalse("Apache License, Version 2.0\n" + "=".repeat(79) in fontsAndOneText)
    }

    @Test fun theLicenceTextsInTheJarAreTheRepositoryFiles() {
        val loader = javaClass.classLoader
        val expected = mapOf(
            "Apache-2.0.txt" to "LICENSE",
            "BSD-3-Clause-Skia.txt" to "licenses/BSD-3-Clause-Skia.txt",
            "OFL-1.1-JetBrainsMono.txt" to "licenses/OFL-1.1-JetBrainsMono.txt",
            "OFL-1.1-PublicSans.txt" to "licenses/OFL-1.1-PublicSans.txt",
        )
        // asnkitrt's licence is in ui-graph, not on this classpath (graph's AcknowledgementsTest checks it).
        assertEquals(expected.keys + "MIT-asnkit.txt", LICENSE_TEXTS.map { it.file }.toSet())
        assertNull(loader.getResource("$ACKNOWLEDGEMENTS_DIR/licenses/MIT-asnkit.txt"))
        for (license in LICENSE_TEXTS.filter { it.file in expected }) {
            val bytes = loader.getResourceAsStream(license.resource)?.use { it.readBytes() } ?: error("${license.resource} is missing")
            assertTrue(File(repo, expected.getValue(license.file)).readBytes().contentEquals(bytes), license.file)
        }
    }
}
