package org.boxtheta.ui.graph

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import org.boxtheta.asnkitrt.ConstraintsException
import org.boxtheta.asnkitrt.DecodeException
import org.boxtheta.asnkitrt.Specification
import org.boxtheta.asnkitrt.Value
import org.boxtheta.asnkitrt.ValueException

/**
 * The graphs of the documents in `src/test/resources/org/boxtheta/ui/graph/rc9`: what this library wrote of each with
 * asnkit 2.0.0-rc9 (`<name>.json`, `<name>.min.json`, `<name>.xml`, `<name>.min.xml`: [Graph.toJson] and [Graph.toXml],
 * pretty and not), kept to show that what it wrote is still read, and what of its output changed.
 */
object Rc9Samples {
    /** Positions, sizes and numbers at the edges of what a REAL holds in this format: zeros, whole numbers, exponents. */
    fun reals(): Graph = Graph(
        nodes = listOf(
            GraphNode(
                "zero", "t", GraphPoint(0f, -0f), "Zero",
                values = linkedMapOf(
                    "numbers" to JsonArray(
                        listOf(
                            "0", "-0", "1", "-1", "2", "40", "16777216", "9007199254740992", "1e16", "1.5e16", "1e21", "1e22",
                            "1e308", "1.7976931348623157e308", "5e-324", "2.2250738585072014e-308", "1e-7", "1e-5", "1e-4",
                            "0.1", "123.456", "-0.75", "3.141592653589793", "100", "1e15", "999999999999999",
                        ).map(::JsonNumber),
                    ),
                ),
            ),
            GraphNode("big", "t", GraphPoint(Float.MAX_VALUE, -Float.MAX_VALUE), "Big"),
            GraphNode("small", "t", GraphPoint(Float.MIN_VALUE, -1e-30f), "Small"),
            GraphNode("whole", "t", GraphPoint(40f, -200f), "Whole"),
            GraphNode("frac", "t", GraphPoint(0.5f, 0.1f), "Frac"),
        ),
        frames = listOf(
            GraphFrame("f0", "", GraphPoint(0f, 0f), 1f, 1f),
            GraphFrame("f1", "tiny", GraphPoint(-0f, 16f), Float.MIN_VALUE, 1e-3f),
            GraphFrame("f2", "huge", GraphPoint(-16f, -0.25f), Float.MAX_VALUE, 3e38f),
        ),
    )

    /** Each sample's graph, by the name of its files. `exact` has numbers that are infinite as 64-bit floats. */
    fun graphs(): List<Pair<String, Graph>> {
        val s = GraphFixtures.schema()
        return listOf(
            "empty" to Graph.Empty,
            "sample" to GraphFixtures.sample(s),
            "everything" to JerFixtures.everything(),
            "readme" to Graph.parseJson(JerFixtures.readmeV3),
            "v2" to Graph.parseJson(JerFixtures.v2, s),
            "reals" to reals(),
            "exact" to JerFixtures.everything(JerFixtures.exactNumbers),
        )
    }

    fun text(file: String): String =
        (Rc9Samples::class.java.getResourceAsStream("rc9/$file") ?: error("no sample $file")).use { it.readBytes().decodeToString() }
}

/**
 * What asnkit's runtime (2.0.0) does alone, which the reader relies on, and the documents written with 2.0.0-rc9.
 * The bare decoder is [GraphAsn.jer] or [GraphAsn.xer] with its constraint check, as the reader runs it.
 */
class GraphAsnkitTest {
    private fun bare(spec: Specification, text: String): Value =
        spec.decode("GraphDocument", text.encodeToByteArray()).also { spec.checkConstraints("GraphDocument", it) }

    private val base = """{"format":"boxtheta.graph","version":3,"nodes":[NODE],"connections":[]}"""
    private fun node(extra: String = "") = """{"id":"a","type":"t","position":{"x":0,"y":0}$extra}"""
    private fun doc(node: String = node(), rest: String = "") = base.replace("NODE", node).replace("\"connections\":[]", "\"connections\":[]$rest")
    private val ports = node(""","inputs":[{"id":"i","type":"n"}],"outputs":[{"id":"o","type":"n"}]""")
    private val wire = """{"id":"w","from":{"node":"a","port":"o"},"to":{"node":"a","port":"i"}}"""
    private val frame = """{"id":"f","position":{"x":0,"y":0},"size":{"width":1,"height":1}}"""
    private fun value(v: String) = doc(node(""","values":[{"name":"v","value":$v}]"""))

    @Test fun documentsWrittenWithRc9AreStillRead() {
        for ((name, g) in Rc9Samples.graphs()) {
            for (file in listOf("$name.json", "$name.min.json", "$name.xml", "$name.min.xml")) {
                val text = Rc9Samples.text(file)
                val r = if (file.endsWith(".json")) Graph.fromJson(text) else Graph.fromXml(text)
                if (name == "exact") {
                    // As with rc9: its values have "INF", which a JSON value cannot hold.
                    assertIs<GraphJsonResult.Failure>(r, file)
                    assertEquals(GraphJsonErrorKind.InvalidValue to "nodes[0].values[1].value.array[0].number", r.error.kind to r.error.path, file)
                } else {
                    assertEquals(JerFixtures.rounded(g), r.graphOrNull(), "$file: $r")
                }
            }
        }
        // rc9 wrote zero in XER as 0.0E0 and minus zero as -0.0E0, which asnkit 2.0.0 alone does not read: they are rewritten.
        val reals = Rc9Samples.text("reals.xml")
        assertTrue("<x>0.0E0</x>" in reals && "<y>-0.0E0</y>" in reals && "<number>-0.0E0</number>" in reals)
        val e = assertFailsWith<DecodeException> { bare(GraphAsn.xer, reals) }
        assertTrue("Expected a real" in e.message.orEmpty(), e.message)
        val zero = Graph.fromXml(reals).graphOrNull()!!.node("zero")!!
        assertEquals(0f.toBits() to (-0f).toBits(), zero.position.x.toBits() to zero.position.y.toBits())
        assertEquals("-0", ((zero.values["numbers"] as JsonArray).items[1] as JsonNumber).text)
    }

    @Test fun theWriterWritesWhatItWroteWithRc9ButZerosInXml() {
        for ((name, g) in Rc9Samples.graphs()) {
            for (pretty in listOf(true, false)) {
                val suffix = if (pretty) "" else ".min"
                // JSON: the same bytes.
                assertEquals(Rc9Samples.text("$name$suffix.json"), g.toJson(pretty), "$name$suffix.json")
                // XML: the same bytes but for zero, now 0 and -0 (X.680 realnumbers), where rc9 wrote 0.0E0 and -0.0E0.
                val rc9 = Rc9Samples.text("$name$suffix.xml")
                assertEquals(Rc9Xer.normalize(rc9), g.toXml(pretty), "$name$suffix.xml")
                val zeros = name in setOf("everything", "reals", "v2", "exact")
                assertEquals(zeros, rc9 != g.toXml(pretty), "$name$suffix.xml")
            }
        }
    }

    @Test fun onlyTheZerosRc9WroteAreRewritten() {
        val xml = Graph(listOf(GraphNode("a", "t", GraphPoint(1f, 2f), "0.0E0", values = mapOf("s" to JsonString("0.0E0"), "n" to JsonNumber.of(1))))).toXml(pretty = false)
        assertTrue("<title>0.0E0</title>" in xml && "<string>0.0E0</string>" in xml, xml)
        val g = Graph.fromXml(xml.replace("<x>1.0E0</x>", "<x>-0.0E0</x>").replace("<number>1.0E0</number>", "<number>0.0E0</number>")).graphOrNull()!!
        val a = g.node("a")!!
        assertEquals((-0f).toBits(), a.position.x.toBits())
        assertEquals("0.0E0", a.title)
        assertEquals(mapOf("s" to JsonString("0.0E0"), "n" to JsonNumber("0")), a.values)
        // Other texts that are not realnumbers, which rc9 did not write, are refused as before.
        for (other in listOf("-0.0E5", "0.0", "0E0", "00", "1E05", "0.0e0", " 0.0E0")) {
            val e = Graph.fromXml(xml.replace("<x>1.0E0</x>", "<x>$other</x>"))
            assertIs<GraphJsonResult.Failure>(e, other)
            assertEquals(GraphJsonErrorKind.WrongType to "nodes[0].position.x", e.error.kind to e.error.path, other)
        }
        // A size of 0.0E0 reads as 0, which a size cannot be.
        val frame = Graph(frames = listOf(GraphFrame("f", "", GraphPoint.Zero, 1f, 1f))).toXml().replace("<width>1.0E0</width>", "<width>0.0E0</width>")
        assertEquals(GraphJsonErrorKind.InvalidValue to "frames[0].size.width", (Graph.fromXml(frame) as GraphJsonResult.Failure).error.let { it.kind to it.path })
    }

    /**
     * Everything the reader's own checks before decoding refused (the JSON shapes of the module, the XML Schema), the
     * decoder of asnkit (since 2.0.0-rc91) refuses alone, so those checks are gone.
     */
    @Test fun theDecoderAloneRefusesWhatTheChecksBeforeItDid() {
        val json = listOf(
            // Unknown members, of every SEQUENCE of the module.
            doc(rest = ",\"colour\":1"),
            doc(node(",\"titel\":\"A\"")),
            doc("""{"id":"a","type":"t","position":{"x":0,"y":0,"z":0}}"""),
            doc(node(",\"inputs\":[{\"id\":\"i\",\"type\":\"n\",\"kind\":1}]")),
            doc(node(",\"outputs\":[{\"id\":\"o\",\"type\":\"n\",\"kind\":1}]")),
            doc(ports, "").replace("\"connections\":[]", "\"connections\":[${wire.replace("\"port\":\"o\"}", "\"port\":\"o\",\"x\":1}")}]"),
            doc(ports, "").replace("\"connections\":[]", "\"connections\":[${wire.dropLast(1)},\"label\":\"x\"}]"),
            doc(rest = ",\"frames\":[${frame.dropLast(1)},\"colour\":1}]"),
            doc(rest = ",\"frames\":[${frame.replace("\"height\":1}", "\"height\":1,\"depth\":1}")}]"),
            value("{\"null\":null},\"extra\":1"),
            doc(rest = ",\"meta\":[{\"nmae\":\"v\",\"value\":{\"null\":null}}]"),
            // A value with no alternative, an unknown one, two.
            value("{}"),
            value("{\"int\":1}"),
            value("{\"string\":\"a\",\"number\":1}"),
            value("{\"array\":[{\"null\":null,\"boolean\":true}]}"),
            // A name given twice (this module's reader refuses it first, as a syntax error).
            base.replace("\"version\":3", "\"version\":3,\"version\":3").replace("NODE", node()),
            value("{\"number\":1,\"number\":2}"),
            // Wrong types and missing members, as before.
            value("{\"array\":{}}"),
            value("1"),
            doc(node(",\"inputs\":[{\"id\":\"i\",\"type\":\"n\",\"multiple\":\"yes\"}]")),
            doc("""{"id":"a","type":"t"}"""),
            doc(node(",\"values\":[{\"name\":\"v\"}]")),
        )
        for (text in json) {
            assertFailsWith<DecodeException>(text) { bare(GraphAsn.jer, text) }
            assertIs<GraphJsonResult.Failure>(Graph.fromJson(text), text)
        }
        val xml = Graph.parseJson(JerFixtures.readmeV3).toXml()
        val multiple = Regex("<multiple>\\s*<false />\\s*</multiple>")
        val xers = listOf(
            xml.replace("<title>Format</title>", "<title>Format</title><colour>red</colour>"),
            xml.replace("<string>sum = {}</string>", "<string>sum = {}</string><number>1.0E0</number>"),
            xml.replace("<string>sum = {}</string>", "<int>1</int>"),
            xml.replace("<string>sum = {}</string>", ""),
            xml.replace("<string>sum = {}</string>", "<array><JsonValue><null /></JsonValue></array>"),
            xml.replace("<string>sum = {}</string>", "<null>x</null>"),
            xml.replace("<title>Format</title>", "<title>Format</title><title>F</title>"),
            xml.replace(Regex("<format>boxtheta.graph</format>(\\s*)<version>3</version>"), "<version>3</version>$1<format>boxtheta.graph</format>"),
            xml.replace("<version>3</version>", ""),
            xml.replace("<version>3</version>", "<version>three</version>"),
            xml.replace("<Node>", "<Nod>").replace("</Node>", "</Nod>"),
            xml.replace("<GraphDocument>", "<Graph>").replace("</GraphDocument>", "</Graph>"),
            xml.replace("<position>", "<position>x"),
            xml.replace("<title>Format</title>", "<title>Form<b />at</title>"),
            xml.replace(multiple, "<multiple>yes</multiple>"),
            xml.replace(multiple, "<multiple><true /><false /></multiple>"),
            xml.replace("<x>4.0E1</x>", "<x><MINUS-ZERO /></x>"),
            xml.replace("<nodes>", "<nodes a=\"1\">"),
            xml.replace("<GraphDocument>", "<GraphDocument xmlns=\"urn:x\">"),
            xml.replace("<nodes>", "<nodes><!-- c -->"),
            xml.replace("<nodes>", "<nodes><?pi x?>"),
            xml.replace("<title>Format</title>", "<title><![CDATA[Format]]></title>"),
            "<!DOCTYPE GraphDocument [<!ENTITY x \"y\">]>$xml",
            xml.replace("</nodes>", "</nodez>"),
        )
        for (text in xers) {
            assertFailsWith<DecodeException>(text) { bare(GraphAsn.xer, text) }
            assertIs<GraphJsonResult.Failure>(Graph.fromXml(text), text)
        }
        for (version in listOf("2", "4")) {
            val text = xml.replace("<version>3</version>", "<version>$version</version>")
            assertFailsWith<ConstraintsException>(text) { bare(GraphAsn.xer, text) }
            assertEquals(GraphJsonErrorKind.Version, (Graph.fromXml(text) as GraphJsonResult.Failure).error.kind)
        }
    }

    /**
     * What asnkit's runtime takes by design and the reader refuses after decoding: a single value of a string and the
     * values of a REAL, which no runtime checks (the schemas have them), and what the module cannot say. If a runtime
     * starts to refuse one of these, the reader's own check of it can go.
     */
    @Test fun theDecoderTakesWhatOnlyTheReaderRefuses() {
        val xml = Graph.parseJson(JerFixtures.readmeV3).toXml()
        val cases = listOf(
            doc().replace("boxtheta.graph", "boxtheta.grahp") to GraphJsonErrorKind.Format,
            doc().replace("\"x\":0", "\"x\":\"INF\"") to GraphJsonErrorKind.InvalidValue,
            doc().replace("\"x\":0", "\"x\":\"NaN\"") to GraphJsonErrorKind.InvalidValue,
            doc().replace("\"x\":0", "\"x\":1e39") to GraphJsonErrorKind.InvalidValue,
            value("{\"number\":\"-INF\"}") to GraphJsonErrorKind.InvalidValue,
            doc(rest = ",\"frames\":[${frame.replace("\"width\":1", "\"width\":0")}]") to GraphJsonErrorKind.InvalidValue,
            doc(rest = ",\"frames\":[${frame.replace("\"width\":1", "\"width\":\"-0\"")}]") to GraphJsonErrorKind.InvalidValue,
            doc(rest = ",\"frames\":[${frame.replace("\"width\":1", "\"width\":-1")}]") to GraphJsonErrorKind.InvalidValue,
            doc(node() + "," + node()) to GraphJsonErrorKind.DuplicateId,
            value("{\"object\":[{\"name\":\"k\",\"value\":{\"null\":null}},{\"name\":\"k\",\"value\":{\"null\":null}}]}") to GraphJsonErrorKind.DuplicateId,
            doc(ports).replace("\"connections\":[]", "\"connections\":[${wire.replace("\"port\":\"o\"", "\"port\":\"x\"")}]") to GraphJsonErrorKind.DanglingReference,
        )
        for ((text, kind) in cases) {
            bare(GraphAsn.jer, text)
            assertEquals(kind, (Graph.fromJson(text) as GraphJsonResult.Failure).error.kind, text)
        }
        val xers = listOf(
            xml.replace("<format>boxtheta.graph</format>", "<format>boxtheta.grahp</format>") to GraphJsonErrorKind.Format,
            xml.replace("<x>4.0E1</x>", "<x><PLUS-INFINITY /></x>") to GraphJsonErrorKind.InvalidValue,
            xml.replace("<number>2.0E0</number>", "<number><NOT-A-NUMBER /></number>") to GraphJsonErrorKind.InvalidValue,
            xml.replace("<width>2.4E2</width>", "<width>-0</width>") to GraphJsonErrorKind.InvalidValue,
            xml.replace("<id>fmt</id>", "<id>c1</id>") to GraphJsonErrorKind.DuplicateId,
        )
        for ((text, kind) in xers) {
            assertNotEquals(text, xml)
            bare(GraphAsn.xer, text)
            assertEquals(kind, (Graph.fromXml(text) as GraphJsonResult.Failure).error.kind, text)
        }
    }

    @Test fun theReaderPlacesAnErrorWhereTheDecoderDoes() {
        // asnkit tells the path of an error and, since 2.0.0, its offset in the UTF-8 of the data (boxtheta/asnkit#38;
        // 2.0.0-rc91 gave 0). The reader parses the text again for its own message, line and column, at the same place.
        val text = doc(node(",\"titel\":\"A\""))
        val e = assertFailsWith<ValueException> { bare(GraphAsn.jer, text) }
        assertEquals("GraphDocument.nodes[0].titel", e.path)
        assertEquals(text.indexOf("\"titel\""), (e as DecodeException).offset)
        val r = (Graph.fromJson(text) as GraphJsonResult.Failure).error
        assertEquals(text.indexOf("\"titel\""), r.offset)
        assertEquals("unknown member \"titel\" (put free-form data in \"meta\")", r.message)
    }
}
