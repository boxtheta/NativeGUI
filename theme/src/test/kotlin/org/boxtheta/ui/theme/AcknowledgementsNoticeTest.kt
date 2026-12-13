package org.boxtheta.ui.theme

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The acknowledgement resources of every module in this checkout (`<module>/src/main/resources/boxtheta/
 * acknowledgements/`) against NOTICE, so that the two do not drift apart. Both are written in the same layout: an
 * entry is a name line indented by two spaces, followed by detail lines indented by four (copyright, address,
 * licence).
 */
class AcknowledgementsNoticeTest {
    private val repo = File(System.getProperty("boxtheta.repoDir") ?: error("boxtheta.repoDir is not set (theme/build.gradle.kts)"))

    private class Entry(val name: String, val details: List<String>) {
        /** The lines that must match between NOTICE and a resource: copyright lines and addresses. */
        val facts: List<String> get() = details.filter { it.startsWith("Copyright") || it.startsWith("https://") }
    }

    private fun entries(text: String): List<Entry> {
        val result = mutableListOf<Entry>()
        var name: String? = null
        val details = mutableListOf<String>()
        fun close() {
            name?.let { result += Entry(it, details.toList()) }
            name = null
            details.clear()
        }
        for (line in text.lines()) {
            when {
                line.startsWith("    ") && name != null -> details += line.trim()
                line.startsWith("  ") && !line.startsWith("   ") -> { close(); name = line.trim() }
                else -> close()
            }
        }
        close()
        return result
    }

    private val notice: String get() = File(repo, "NOTICE").readText()

    private fun resourceFile(module: String): File =
        File(repo, "$module/src/main/resources/${moduleAcknowledgement(module)}")

    @Test fun headerMatchesNotice() {
        val library = File(repo, "theme/src/main/resources/$LIBRARY_ACKNOWLEDGEMENT").readLines()
        assertEquals(notice.lines().take(2), library.take(2))
    }

    @Test fun everyAcknowledgedComponentIsInNoticeWithTheSameFacts() {
        val noticeEntries = entries(notice).associateBy { it.name }
        var checked = 0
        for (module in ACKNOWLEDGEMENT_MODULES) {
            val file = resourceFile(module).takeIf { it.isFile } ?: continue
            val acknowledged = entries(file.readText())
            assertTrue(acknowledged.isNotEmpty(), "${file.path} names no component (two-space name lines)")
            for (entry in acknowledged) {
                val inNotice = noticeEntries[entry.name] ?: fail("NOTICE does not name '${entry.name}' (from ${file.path})")
                assertEquals(inNotice.facts, entry.facts, "copyright and address of '${entry.name}' in NOTICE and ${file.path}")
                checked++
            }
        }
        assertTrue(checked >= 4, "the fonts, JediTerm and asnkitrt at least ($checked checked)")
    }

    @Test fun everyComponentInNoticeIsAcknowledged() {
        val acknowledged = ACKNOWLEDGEMENT_MODULES.map(::resourceFile).filter { it.isFile }
            .flatMap { entries(it.readText()) }.map { it.name }.toSet()
        for (entry in entries(notice)) {
            assertTrue(entry.name in acknowledged, "'${entry.name}' is in NOTICE but in no module's acknowledgement resource")
        }
    }

    @Test fun jediTermIsUnderApacheInBoth() {
        val terminal = resourceFile("terminal")
        if (!terminal.isFile) fail("${terminal.path} is missing")
        for ((where, text) in listOf("NOTICE" to notice, terminal.path to terminal.readText())) {
            val flat = text.replace(Regex("\\s+"), " ")
            assertTrue("uses it under the Apache License, Version 2.0" in flat, where)
            assertTrue("JediTerm is used unmodified" in flat, where)
            assertTrue("may replace it with another interface-compatible version" in flat, where)
        }
    }

    @Test fun asnkitRuntimeIsUnderMitInBoth() {
        val graph = resourceFile("graph")
        if (!graph.isFile) fail("${graph.path} is missing")
        for ((where, text) in listOf("NOTICE" to notice, graph.path to graph.readText())) {
            val flat = text.replace(Regex("\\s+"), " ")
            assertTrue("licensed under the MIT License, not under the Apache License" in flat, where)
            assertTrue("asnkitrt is not included in the ui-graph jar" in flat, where)
        }
        assertTrue(File(repo, "licenses/MIT-asnkit.txt").readText().startsWith("MIT License\n\nCopyright (c) 2025 BoxTheta\n"))
    }

    @Test fun everyAcknowledgementResourceBelongsToAListedModule() {
        val found = repo.listFiles().orEmpty().filter { it.isDirectory }.flatMap { dir ->
            File(dir, "src/main/resources/$ACKNOWLEDGEMENTS_DIR").listFiles().orEmpty()
                .filter { it.isFile && it.name.endsWith(".txt") }.map { dir.name to it.name }
        }
        assertTrue(found.isNotEmpty())
        for ((module, name) in found) {
            if (module == "theme" && name == "library.txt") continue
            assertTrue(module in ACKNOWLEDGEMENT_MODULES, "$module ships $name but is not in ACKNOWLEDGEMENT_MODULES")
            assertEquals("ui-$module.txt", name, "$module's acknowledgement resource")
        }
    }
}
