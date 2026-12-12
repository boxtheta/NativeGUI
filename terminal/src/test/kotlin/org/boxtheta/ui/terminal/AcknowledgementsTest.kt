package org.boxtheta.ui.terminal

import org.boxtheta.ui.theme.BtAcknowledgements
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** BtAcknowledgements with ui-terminal on the classpath: its JediTerm acknowledgement joins the theme's. */
class AcknowledgementsTest {
    private val flat: String get() = BtAcknowledgements.text().replace(Regex("\\s+"), " ")

    @Test fun acknowledgesJediTerm() {
        val text = BtAcknowledgements.text()
        assertTrue("  JediTerm (org.jetbrains.jediterm:jediterm-core, jediterm-ui)\n    https://github.com/JetBrains/jediterm\n" in text)
        for (part in listOf(
            "Its authors offer it under the GNU Lesser General Public License, Version 3.0, or the Apache License, " +
                "Version 2.0, at the user's option; BoxTheta NativeGUI uses it under the Apache License, Version 2.0.",
            "JediTerm is used unmodified and is not included in the ui-terminal jar",
            "so an application may replace it with another interface-compatible version or build of JediTerm.",
        )) {
            assertTrue(part in flat, part)
        }
    }

    @Test fun afterTheLibraryAndTheFonts() {
        val text = BtAcknowledgements.text()
        assertTrue(text.startsWith("BoxTheta NativeGUI\n"))
        assertTrue(text.indexOf("Public Sans") < text.indexOf("JediTerm"))
        assertEquals(1, text.split("The ui-terminal module uses JediTerm").size - 1)
    }

    @Test fun addsNoLicenceTextOfItsOwn() {
        val full = BtAcknowledgements.text(includeLicenseTexts = true)
        assertTrue(full.startsWith(BtAcknowledgements.text().trimEnd('\n')))
        val titles = full.lines().zipWithNext().filter { (a, _) -> a == "=".repeat(79) }.map { it.second }
            .filter { it != "=".repeat(79) && it.isNotEmpty() }
        assertEquals(
            listOf(
                "Apache License, Version 2.0",
                "BSD 3-Clause License: Skia",
                "SIL Open Font License, Version 1.1: JetBrains Mono",
                "SIL Open Font License, Version 1.1: Public Sans",
            ),
            titles,
        )
        assertEquals(1, full.split("TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION").size - 1, "the Apache text once")
        assertFalse("GNU LESSER GENERAL PUBLIC LICENSE" in full)
        assertFalse("GNU GENERAL PUBLIC LICENSE" in full)
    }
}
