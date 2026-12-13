package org.boxtheta.ui.graph

import java.io.File
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import org.junit.Assume.assumeTrue
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * The format against the real tool: asnkitcc (`-Pasnkitcc=…`, `ASNKITCC`, or `asnkitcc` on the PATH, as the build
 * passes it in `boxtheta.asnkitcc`). Skipped when there is none. They also show that asnkit's JVM runtime, which
 * this module reads and writes version 3 with, and the Rust tool agree. The JSON Schema is checked with Python's
 * `jsonschema` (draft 2020-12) and the XML Schema with `xmllint`, when they are installed.
 */
class GraphSchemaToolTest {
    private val asn = JerFixtures.schemaFile("boxtheta-graph.asn")
    private val s = GraphFixtures.schema()

    private class Out(val code: Int, val stdout: String, val stderr: String) {
        override fun toString() = "exit $code\n$stderr"
    }

    private fun run(command: List<String>, input: String? = null): Out {
        val p = ProcessBuilder(command).start()
        val out = CompletableFuture.supplyAsync { p.inputStream.readBytes().decodeToString() }
        val err = CompletableFuture.supplyAsync { p.errorStream.readBytes().decodeToString() }
        p.outputStream.use { if (input != null) it.write(input.encodeToByteArray()) }
        assertTrue(p.waitFor(60, TimeUnit.SECONDS), "timed out: $command")
        return Out(p.exitValue(), out.get(), err.get())
    }

    private fun tool(vararg args: String, input: String? = null): String {
        val r = run(listOf(asnkitcc!!) + args, input)
        assertEquals(0, r.code, "asnkitcc ${args.joinToString(" ")}: $r")
        return r.stdout
    }

    private fun convert(from: String, to: String, input: String, vararg extra: String): String =
        tool("convert", "-t", "GraphDocument", "--from", from, "--to", to, *extra, asn.path, input = input)

    /** JER → DER (as hex) → JER, through asnkitcc. */
    private fun throughDer(jer: String, indent: Boolean = false): String {
        val hex = convert("jer", "der", jer, "--output-hex")
        assertTrue(hex.trim().matches(Regex("[0-9a-fA-F]+")), hex)
        return convert("der", "jer", hex.trim(), "--input-hex", *(if (indent) arrayOf("--indent", "2") else emptyArray()))
    }

    @Before fun needsTheTool() {
        assumeTrue("asnkitcc not found (pass -Pasnkitcc=…, set ASNKITCC or put it on the PATH)", asnkitcc != null)
        assertTrue(asn.isFile, "no module at $asn")
    }

    /** Graphs the Kotlin writer writes, with numbers a 64-bit float holds, as asnkit holds a REAL. */
    private fun graphs() = listOf(Graph.Empty, GraphFixtures.sample(s), JerFixtures.everything(), Graph.parseJson(JerFixtures.readmeV3), Graph.parseJson(JerFixtures.v2, s).let { g ->
        g.copy(nodes = g.nodes.map { n -> n.copy(values = n.values - "big") })
    })

    @Test fun writerDocumentsSurviveDerAndComeBackEqual() {
        for (g in graphs()) {
            for (pretty in listOf(true, false)) {
                val back = throughDer(g.toJson(pretty), indent = pretty)
                assertEquals(g, Graph.parseJson(back), back)
                assertEquals(g, Graph.parseJson(back, s))
            }
        }
    }

    @Test fun theJerAsnkitWritesReads() {
        // asnkit's own JER: REALs as 40.0, 1e-05, "-0"; non-ASCII as \u escapes; members with defaults written out.
        val written = convert("jer", "jer", JerFixtures.readmeV3)
        assertTrue("\"frames\":[{\"id\":\"f1\",\"title\":\"Inputs\",\"position\":{\"x\":16.0,\"y\":-16.0}" in written, written)
        assertEquals(Graph.parseJson(JerFixtures.readmeV3), Graph.parseJson(written))
        val g = JerFixtures.everything()
        for (indent in listOf(emptyArray(), arrayOf("--indent", "2"), arrayOf("--indent", "0"))) {
            val jer = convert("jer", "jer", g.toJson(pretty = false), *indent)
            assertTrue("\\u00e9" in jer && "\"x\":\"-0\"" in jer.replace(" ", "").replace("\n", ""), jer.take(400))
            assertEquals(g, Graph.parseJson(jer))
        }
        // A document with every optional and defaulted member left out reads the same both ways.
        val bare = """{"format":"boxtheta.graph","version":3,"nodes":[{"id":"a","type":"t","position":{"x":1e-05,"y":1.5e+16}}],"connections":[]}"""
        assertEquals(Graph.parseJson(bare), Graph.parseJson(throughDer(bare)))
    }

    @Test fun theJvmRuntimeAndTheToolWriteTheSameBytes() {
        val type = "GraphDocument"
        val docs = graphs().map { it.toJson(pretty = false) } + JerFixtures.everything(JerFixtures.exactNumbers).toJson(pretty = false)
        for (ours in docs) {
            // The tool writes the members with a DEFAULT that it filled in when decoding (`"meta": []`), and so does the
            // runtime when it encodes what it decoded: compare those.
            val value = GraphAsn.jer.decode(type, ours.encodeToByteArray())
            assertEquals(GraphAsn.jer.encode(type, value).decodeToString(), convert("jer", "jer", ours).trimEnd())
            assertEquals(GraphAsn.jer.encodeIndented(type, value, 2).decodeToString(), convert("jer", "jer", ours, "--indent", "2").trimEnd())
            assertEquals(GraphAsn.xer.encode(type, value).decodeToString(), convert("jer", "xer", ours).trimEnd())
            assertEquals(GraphAsn.xer.encodeIndented(type, value, 2).decodeToString().trimEnd(), convert("jer", "xer", ours, "--indent", "2").trimEnd())
        }
        // JER and XER agree both ways: ours through the tool, and the tool's through ours.
        for (g in graphs()) {
            assertEquals(g, Graph.fromXml(convert("jer", "xer", g.toJson())).graphOrNull())
            assertEquals(g, Graph.parseJson(convert("xer", "jer", g.toXml())))
            assertEquals(Graph.parseJson(convert("xer", "jer", g.toXml())), Graph.parseJson(convert("jer", "jer", g.toJson())))
        }
        // A number beyond the float range is "INF" for both writers. Read as a JSON number, 1e400 is an error for both
        // since asnkit 2.0.0-rc91 (rc9 read it as "INF").
        val huge = JerFixtures.everything(listOf("1e400")).toJson(pretty = false)
        assertTrue("{\"number\":\"INF\"}" in huge && "{\"number\":\"INF\"}" in throughDer(huge))
        val literal = huge.replace("{\"number\":\"INF\"}", "{\"number\":1e400}")
        val r = run(listOf(asnkitcc!!, "convert", "-t", "GraphDocument", "--from", "jer", "--to", "der", "--output-hex", asn.path), literal)
        assertTrue(r.code != 0 && "too large" in r.stderr, r.toString())
        assertIs<GraphJsonResult.Failure>(Graph.fromJson(literal))
    }

    @Test fun theCheckedInModuleFilesAreWhatTheToolMakesNow() {
        for ((format, file) in listOf("json-schema" to "boxtheta-graph.schema.json", "xsd" to "boxtheta-graph.xsd")) {
            val generated = tool("schema", "--format", format, "-t", "GraphDocument", asn.path)
            assertEquals(JerFixtures.schemaFile(file).readText(), generated, "$file is not what asnkitcc generates: run ./gradlew :graph:generateGraphSchemas")
        }
        val asni = GraphFixtures.scratch("boxtheta-graph.asni").also { it.parentFile.mkdirs() }
        tool("compile", "--quiet", "-o", asni.path, asn.path)
        assertTrue(asni.readBytes().contentEquals(JerFixtures.schemaFile("boxtheta-graph.asni").readBytes()), "boxtheta-graph.asni is not what asnkitcc compiles: run ./gradlew :graph:generateGraphSchemas")
    }

    @Test fun writerDocumentsValidateAgainstTheJsonSchemaAndBrokenOnesDoNot() {
        val python = findPythonWithJsonSchema()
        assumeTrue("python3 with jsonschema not found", python != null)
        fun validate(docs: List<String>): List<String> {
            val r = run(listOf(python!!, "-I", "-c", VALIDATE_JSON, JerFixtures.schemaFile("boxtheta-graph.schema.json").path), docs.joinToString(",", "[", "]"))
            assertEquals(0, r.code, r.toString())
            return r.stdout.lines().filter { it.isNotEmpty() }.also { assertEquals(docs.size, it.size, r.stdout) }
        }
        val good = graphs().flatMap { listOf(it.toJson(), it.toJson(pretty = false)) } + JerFixtures.readmeV3
        validate(good).forEachIndexed { i, line -> assertEquals("ok", line, good[i].take(300)) }

        val base = """{"format":"boxtheta.graph","version":3,"nodes":[NODE],"connections":[]}"""
        fun node(extra: String = "") = """{"id":"a","type":"t","position":{"x":0,"y":0}$extra}"""
        fun frame(width: String, height: String) = """{"id":"f","position":{"x":"-0","y":0},"size":{"width":$width,"height":$height}}"""
        val broken = listOf(
            base.replace("NODE", node(",\"colour\":\"red\"")),
            base.replace("NODE", node(",\"values\":[{\"name\":\"v\",\"value\":{\"string\":\"a\",\"number\":1}}]")),
            base.replace("NODE", node(",\"values\":[{\"name\":\"v\",\"value\":{\"int\":1}}]")),
            base.replace("NODE", node(",\"values\":{\"v\":1}")),
            base.replace("NODE", node(",\"values\":[{\"name\":\"v\",\"value\":{\"number\":\"1\"}}]")),
            base.replace("NODE", node()).replace("boxtheta.graph", "other"),
            base.replace("NODE", node()).replace(",\"connections\":[]", ""),
            base.replace("NODE", node().replace("\"id\":\"a\"", "\"id\":\"\"")),
            base.replace("NODE", node().replace("\"x\":0", "\"x\":\"0\"")),
            base.replace("NODE", node(",\"inputs\":[{\"id\":\"i\",\"type\":\"n\",\"multiple\":\"yes\"}]")),
            // Since asnkit 2.0.0-rc91 the schema has the single value of `Format`: a misspelt format is refused (it passed
            // the size and alphabet the module gave as a workaround before).
            base.replace("NODE", node()).replace("boxtheta.graph", "boxtheta.grahp"),
            base.replace("NODE", node()).replace("boxtheta.graph", "boxtheta.graphs"),
            // And the REAL ranges of the module: coordinates and numbers finite, sizes finite and greater than 0.
            base.replace("NODE", node().replace("\"x\":0", "\"x\":\"NaN\"")),
            base.replace("NODE", node().replace("\"x\":0", "\"x\":\"INF\"")),
            base.replace("NODE", node().replace("\"y\":0", "\"y\":\"-INF\"")),
            base.replace("NODE", node(",\"values\":[{\"name\":\"v\",\"value\":{\"number\":\"INF\"}}]")),
            base.replace("NODE", node()).replace("\"connections\":[]", "\"connections\":[],\"frames\":[FRAME]").replace("FRAME", frame("0", "1")),
            base.replace("NODE", node()).replace("\"connections\":[]", "\"connections\":[],\"frames\":[FRAME]").replace("FRAME", frame("1", "\"-0\"")),
            base.replace("NODE", node()).replace("\"connections\":[]", "\"connections\":[],\"frames\":[FRAME]").replace("FRAME", frame("-1", "1")),
            base.replace("NODE", node()).replace("\"connections\":[]", "\"connections\":[],\"frames\":[FRAME]").replace("FRAME", frame("\"INF\"", "1")),
            // A graph the writer writes but the reader refuses, as a number of its values is infinite ("INF").
            JerFixtures.everything(JerFixtures.exactNumbers).toJson(),
        )
        validate(broken).forEachIndexed { i, line -> assertTrue(line.startsWith("invalid"), "valid but should not be: ${broken[i]}") }
        for (text in broken) assertIs<GraphJsonResult.Failure>(Graph.fromJson(text), text)
        // A version 2 document is not one of the module (the schema says version 3), but the reader still reads it.
        val v2 = base.replace("NODE", node()).replace("\"version\":3", "\"version\":2")
        assertTrue(validate(listOf(v2, JerFixtures.v2, JerFixtures.readmeV1)).all { it.startsWith("invalid") })
        assertIs<GraphJsonResult.Success>(Graph.fromJson(v2))

        // What the schema cannot say: the reader alone refuses these.
        val readerOnly = listOf(
            base.replace("NODE", node() + "," + node()),
            base.replace("NODE", node()).replace("\"connections\":[]", "\"connections\":[{\"id\":\"w\",\"from\":{\"node\":\"a\",\"port\":\"o\"},\"to\":{\"node\":\"b\",\"port\":\"i\"}}]"),
            base.replace("NODE", node(",\"values\":[{\"name\":\"v\",\"value\":{\"null\":null}},{\"name\":\"v\",\"value\":{\"null\":null}}]")),
            // Finite, but beyond the 32-bit float a coordinate is held as.
            base.replace("NODE", node().replace("\"x\":0", "\"x\":1e39")),
        )
        validate(readerOnly).forEachIndexed { i, line -> assertEquals("ok", line, readerOnly[i]) }
        for (text in readerOnly) assertIs<GraphJsonResult.Failure>(Graph.fromJson(text), text)

        // null for an OPTIONAL or DEFAULT member is the member left out for asnkit's decoders (X.697 27.3.4), and so
        // for the reader; since asnkit 2.0.0 the JSON Schema asnkitcc generates allows it too (boxtheta/asnkit#37).
        val nullMembers = listOf(
            base.replace("NODE", node(",\"title\":null")),
            base.replace("NODE", node(",\"meta\":null")),
            base.replace("NODE", node()).replace("\"connections\":[]", "\"connections\":[],\"frames\":null"),
        )
        validate(nullMembers).forEachIndexed { i, line -> assertEquals("ok", line, nullMembers[i]) }
        for (text in nullMembers) assertIs<GraphJsonResult.Success>(Graph.fromJson(text), text)
    }

    @Test fun theXerOfWriterDocumentsValidatesAgainstTheXmlSchema() {
        val xmllint = listOf("/usr/bin/xmllint").firstOrNull { File(it).canExecute() } ?: onPath("xmllint")
        assumeTrue("xmllint not found", xmllint != null)
        val xsd = JerFixtures.schemaFile("boxtheta-graph.xsd").path
        fun valid(xml: String) = run(listOf(xmllint!!, "--noout", "--nonet", "--schema", xsd, "-"), xml)
        // What this module writes, and what the tool writes.
        val xers = graphs().flatMap { listOf(it.toXml(), it.toXml(pretty = false), convert("jer", "xer", it.toJson(pretty = false), "--indent", "2")) }
        for (xml in xers) {
            val r = valid(xml)
            assertEquals(0, r.code, "$r\n${xml.take(1000)}")
        }
        val sample = GraphFixtures.sample(s).toXml()
        assertTrue("<version>3</version>" in sample, sample.take(300))
        val broken = listOf(
            sample.replace("<version>3</version>", ""),
            sample.replace("<version>3</version>", "<version>4</version>"),
            sample.replace("<format>boxtheta.graph</format>", "<format>other</format>"),
            sample.replace("<connections>", "<colour>red</colour><connections>"),
            // Since asnkit 2.0.0-rc91: the single value of `Format`, and the REAL ranges (no special values).
            sample.replace("<format>boxtheta.graph</format>", "<format>boxtheta.grahp</format>"),
            sample.replace(Regex("<x>[^<]*</x>"), "<x><PLUS-INFINITY /></x>"),
            sample.replace(Regex("<x>[^<]*</x>"), "<x><NOT-A-NUMBER /></x>"),
            sample.replace(Regex("<number>[^<]*</number>"), "<number><MINUS-INFINITY /></number>"),
        )
        for (xml in broken) assertTrue(valid(xml).code != 0, "valid but should not be: ${xml.take(300)}")
    }

    companion object {
        /** asnkitcc: as the build passes it, else `ASNKITCC`, else on the PATH; null when there is none. */
        val asnkitcc: String? by lazy {
            sequenceOf(System.getProperty("boxtheta.asnkitcc"), System.getenv("ASNKITCC"))
                .firstOrNull { !it.isNullOrBlank() }?.trim()?.takeIf { File(it).canExecute() }
                ?: onPath("asnkitcc")
        }

        fun onPath(name: String): String? = System.getenv("PATH").orEmpty().split(File.pathSeparator)
            .filter { it.isNotEmpty() }.map { File(it, name) }.firstOrNull { it.isFile && it.canExecute() }?.path

        fun findPythonWithJsonSchema(): String? = onPath("python3")?.takeIf {
            ProcessBuilder(it, "-I", "-c", "import jsonschema").start().waitFor() == 0
        }

        /** Reads a JSON array of documents on stdin; prints "ok" or "invalid: …" for each. */
        private val VALIDATE_JSON = """
            import json, sys
            from jsonschema import Draft202012Validator
            schema = json.load(open(sys.argv[1], encoding="utf-8"))
            Draft202012Validator.check_schema(schema)
            validator = Draft202012Validator(schema)
            for doc in json.loads(sys.stdin.buffer.read().decode("utf-8")):
                errors = list(validator.iter_errors(doc))
                print("ok" if not errors else "invalid: " + errors[0].message[:200].replace("\n", " "))
        """.trimIndent()
    }
}
