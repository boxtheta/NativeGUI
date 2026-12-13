import java.time.Duration

plugins {
    id("boxtheta.module")
    id("boxtheta.publish")
}

// GraphEditor: a node-based graph editor (visual scripting) with a built-in JSON model. Compose runtime,
// foundation and ui come from the convention plugin. The one other dependency, and the library's only one beyond
// Compose and JediTerm: asnkit's JVM runtime (Maven Central, MIT), which reads and writes version 3 of the document
// format (the JER and XER of graph/schema/boxtheta-graph.asn); it brings Jackson (core, CBOR) and Woodstox. The
// plain JSON reader and writer (versions 1 and 2, and JsonValue) are this module's own.
dependencies {
    api(project(":theme"))
    api(project(":components"))
    implementation("org.boxtheta:asnkitrt:2.0.0")

    testImplementation(project(":testkit"))
}

// The document format's ASN.1 module, its compiled form (the .asni the runtime loads) and the schemas generated
// from it (graph/schema/README.md), shipped in the jar beside GraphJsonFormat, which reads them.
val schemaDir: File = layout.projectDirectory.dir("schema").asFile
val schemaFiles = listOf("boxtheta-graph.asn", "boxtheta-graph.asni", "boxtheta-graph.schema.json", "boxtheta-graph.xsd")

tasks.processResources {
    from(schemaDir) {
        include(schemaFiles)
        into("org/boxtheta/ui/graph/schema")
    }
    // asnkitrt's MIT licence text, for BtAcknowledgements.text(includeLicenseTexts = true) when ui-graph is on the
    // classpath (theme's Acknowledgements.kt; the acknowledgement itself is src/main/resources/boxtheta/
    // acknowledgements/ui-graph.txt). Not in META-INF/licenses/: asnkitrt is a dependency, not inside this jar.
    from(rootProject.layout.projectDirectory.file("licenses/MIT-asnkit.txt")) {
        into("boxtheta/acknowledgements/licenses")
    }
}

/**
 * The asnkitcc to run: `-Pasnkitcc=…`, else the `ASNKITCC` environment variable, else `asnkitcc` on the PATH;
 * null when there is none. Only the schema task and the tool tests use it; the build itself never needs it.
 */
val asnkitcc: Provider<String> = providers.gradleProperty("asnkitcc")
    .orElse(providers.environmentVariable("ASNKITCC"))
    .orElse(providers.environmentVariable("PATH").map { path ->
        path.split(File.pathSeparator).filter { it.isNotEmpty() }.map { File(it, "asnkitcc") }
            .firstOrNull { it.isFile && it.canExecute() }?.absolutePath ?: ""
    })
    .map { it.trim() }

// Compiles the ASN.1 module to the .asni the runtime loads and regenerates the JSON Schema and the XML Schema from
// it. Not part of build or test: run it after changing boxtheta-graph.asn, and commit the four files together
// (GraphSchemaToolTest checks they are what asnkitcc makes of the module).
tasks.register("generateGraphSchemas") {
    group = "build"
    description = "Compiles graph/schema/boxtheta-graph.asn to .asni and generates .schema.json and .xsd from it with asnkitcc."
    val tool = asnkitcc
    val dir = schemaDir
    doLast {
        val exe = tool.orNull?.takeIf { it.isNotEmpty() } ?: throw GradleException(
            "asnkitcc not found: pass -Pasnkitcc=/path/to/asnkitcc, set ASNKITCC, or put asnkitcc on the PATH " +
                "(2.0.0 or later: the version of the runtime, which reads the .asni format it writes)",
        )
        if (!File(exe).canExecute()) throw GradleException("asnkitcc is not an executable file: $exe")
        val commands = listOf(
            listOf(exe, "compile", "-o", "boxtheta-graph.asni", "boxtheta-graph.asn"),
            listOf(exe, "schema", "--format", "json-schema", "-t", "GraphDocument", "-o", "boxtheta-graph.schema.json", "boxtheta-graph.asn"),
            listOf(exe, "schema", "--format", "xsd", "-t", "GraphDocument", "-o", "boxtheta-graph.xsd", "boxtheta-graph.asn"),
        )
        for (command in commands) {
            val code = ProcessBuilder(command).directory(dir).inheritIO().start().waitFor()
            if (code != 0) throw GradleException("asnkitcc failed ($code): ${command.joinToString(" ")}")
        }
    }
}

// The render and performance tests save what they rendered here.
tasks.test {
    systemProperty("boxtheta.scratch", layout.buildDirectory.dir("test-renders").get().asFile.also { it.mkdirs() }.absolutePath)
    // The tool tests (GraphSchemaToolTest) run asnkitcc on the checked-in module; without one they are skipped.
    systemProperty("boxtheta.schemaDir", schemaDir.absolutePath)
    systemProperty("boxtheta.asnkitcc", asnkitcc.getOrElse(""))
    // AcknowledgementsTest compares the licence text in the jar's resources with the repository's file.
    systemProperty("boxtheta.repoDir", rootProject.layout.projectDirectory.asFile.absolutePath)
    // A focus loop in a UI test spins instead of failing: stop the run rather than hang the build.
    timeout.set(Duration.ofMinutes(10))
}
