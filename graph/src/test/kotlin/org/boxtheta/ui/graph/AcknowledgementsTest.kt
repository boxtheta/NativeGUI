package org.boxtheta.ui.graph

import org.boxtheta.ui.theme.BtAcknowledgements
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * BtAcknowledgements with ui-graph on the classpath: asnkit's runtime, with the copyright lines of its licence
 * (asnkit's `packages/asnkitrt-jvm/LICENSE-RUNTIMES`; its jar and POM carry none), and its MIT licence text, which
 * this module's jar carries.
 */
class AcknowledgementsTest {
    private val repo = File(System.getProperty("boxtheta.repoDir") ?: error("boxtheta.repoDir is not set (graph/build.gradle.kts)"))

    @Test fun acknowledgesAsnkitRuntime() {
        val text = BtAcknowledgements.text()
        val entry = "  asnkitrt (org.boxtheta:asnkitrt)\n    Copyright (c) 2025 BoxTheta\n" +
            "    Copyright (c) 2017-2019 Erik Moqvist\n    https://github.com/boxtheta/asnkit\n    Licence: MIT License\n"
        assertTrue(entry in text, text)
        assertTrue(text.indexOf("Public Sans") < text.indexOf("asnkitrt"))
        assertFalse("JediTerm" in text, "ui-terminal is not on graph's classpath")
        assertTrue(text.lines().none { it.length > 79 })
    }

    @Test fun theMitTextFollowsTheOthersOnceAndVerbatim() {
        val plain = BtAcknowledgements.text()
        val full = BtAcknowledgements.text(includeLicenseTexts = true)
        val mit = File(repo, "licenses/MIT-asnkit.txt").readText()
        assertFalse(mit.trimEnd() in plain)
        val separator = "=".repeat(79)
        val block = "$separator\nMIT License: asnkitrt\n$separator\n\n${mit.trimEnd('\n')}\n"
        assertTrue(full.endsWith(block), "asnkitrt's licence comes last")
        assertEquals(1, full.split(mit.trimEnd('\n')).size - 1, "the MIT text once")
        assertTrue(full.indexOf("SIL Open Font License, Version 1.1: Public Sans") < full.indexOf("MIT License: asnkitrt"))
        val inJar = javaClass.classLoader.getResourceAsStream("boxtheta/acknowledgements/licenses/MIT-asnkit.txt")!!.use { it.readBytes() }
        assertTrue(File(repo, "licenses/MIT-asnkit.txt").readBytes().contentEquals(inJar))
    }
}
