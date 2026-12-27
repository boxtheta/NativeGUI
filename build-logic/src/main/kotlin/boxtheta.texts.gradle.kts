import org.boxtheta.build.GenerateTextsTask

// For a module with words of its own, beside boxtheta.module: `src/main/texts/en.json` has them, with a file for each other
// language beside it. `Texts` is made of it, in the module's package, and the files that it reads at run time.
plugins {
    id("boxtheta.module")
}

val generateTexts = tasks.register<GenerateTextsTask>("generateTexts") {
    description = "Generates Texts.kt and the language files from src/main/texts/*.json."
    textsDir.set(layout.projectDirectory.dir("src/main/texts"))
    packageName.set("org.boxtheta.ui.${project.name}")
    resourceFolder.set("boxtheta/texts/ui-${project.name}")
    reader.set("org.boxtheta.ui.theme.BtTexts")
    sourceOut.set(layout.buildDirectory.dir("generated/texts/kotlin"))
    resourceOut.set(layout.buildDirectory.dir("generated/texts/resources"))
}

kotlin {
    sourceSets.main {
        kotlin.srcDir(generateTexts.flatMap { it.sourceOut })
    }
}
sourceSets.main {
    resources.srcDir(generateTexts.flatMap { it.resourceOut })
}
