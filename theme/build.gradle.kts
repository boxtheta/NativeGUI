import org.boxtheta.build.GenerateTokensTask

plugins {
    id("boxtheta.module")
    id("boxtheta.publish")
}

// One property selects the design system copy: -Pboxtheta.designSystemDir=<path> (relative to the repository root).
val designSystemDir = rootProject.layout.projectDirectory.dir(
    providers.gradleProperty("boxtheta.designSystemDir").orElse("design-system"),
)

val generateTokens = tasks.register<GenerateTokensTask>("generateTokens") {
    description = "Generates BtTokens.kt and the font resources from tokens.json and tokens-supplement.json."
    tokensFile.set(designSystemDir.map { it.file("tokens.json") })
    supplementFile.set(layout.projectDirectory.file("tokens-supplement.json"))
    designSystemFontsDir.set(designSystemDir.map { it.dir("fonts") })
    fontOverridesDir.set(rootProject.layout.projectDirectory.dir("fonts-override"))
    packageName.set("org.boxtheta.ui.theme")
    sourceOut.set(layout.buildDirectory.dir("generated/tokens/kotlin"))
    resourceOut.set(layout.buildDirectory.dir("generated/tokens/resources"))
}

kotlin {
    sourceSets.main {
        kotlin.srcDir(generateTokens.flatMap { it.sourceOut })
    }
}
sourceSets.main {
    resources.srcDir(generateTokens.flatMap { it.resourceOut })
}

// The jar and the sources jar carry the fonts (JetBrains Mono, Public Sans), which are under the SIL OFL 1.1: their
// licences go into META-INF/licenses/ of both, beside the LICENSE and NOTICE that boxtheta.publish adds.
tasks.withType<Jar>().named { it == "jar" || it == "sourcesJar" }.configureEach {
    metaInf {
        from(rootProject.layout.projectDirectory.dir("licenses")) {
            include("OFL-1.1-*.txt")
            into("licenses")
        }
    }
}

// BtAcknowledgements.text(includeLicenseTexts = true) reads the licence texts from a path of this library's own,
// boxtheta/acknowledgements/licenses/ (META-INF/LICENSE and META-INF/licenses/ are in many jars, so the class loader
// may find another library's file there): the repository's LICENSE as Apache-2.0.txt, Skia's BSD 3-Clause licence
// and the two OFL texts, copied from where they are kept. The acknowledgement texts themselves are in
// src/main/resources/boxtheta/acknowledgements/.
// Skia's licence goes only there, not into META-INF/licenses/ (above) nor NOTICE: Skia is not in any jar of this
// library but in Skiko's native libraries, which an application gets through Compose; the acknowledgement text names
// it for the application's sake.
tasks.processResources {
    into("boxtheta/acknowledgements/licenses") {
        from(rootProject.layout.projectDirectory.file("LICENSE")) { rename { "Apache-2.0.txt" } }
        from(rootProject.layout.projectDirectory.dir("licenses")) { include("OFL-1.1-*.txt", "BSD-3-Clause-Skia.txt") }
    }
}

// The acknowledgement tests compare the acknowledgement texts of every module with NOTICE, and the licence texts with
// LICENSE and licenses/; all of them are inputs of the test task, so a change to any runs it again (the build cache is
// on).
tasks.test {
    val root = rootProject.layout.projectDirectory
    systemProperty("boxtheta.repoDir", root.asFile.absolutePath)
    inputs.files(root.files("NOTICE", "LICENSE"), root.dir("licenses"))
        .withPropertyName("legalFiles").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(root.asFileTree.matching { include("*/src/main/resources/boxtheta/acknowledgements/*.txt") })
        .withPropertyName("acknowledgementTexts").withPathSensitivity(PathSensitivity.RELATIVE)
}
