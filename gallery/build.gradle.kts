plugins {
    id("boxtheta.module")
}

// The graph module is optional (settings.gradle.kts includes it only where graph/ exists).
val withGraph = rootProject.findProject(":graph") != null

dependencies {
    implementation(project(":components"))
    implementation(project(":terminal"))
    if (withGraph) implementation(project(":graph"))
    implementation(project(":editors"))
    implementation(project(":testkit"))
}

// The pages that need the editors module live in a source folder of their own (the kiosk gallery, kiosk/, compiles
// src/main/kotlin without that module), and so do those that need the graph module: src/graph/kotlin with it,
// src/noGraph/kotlin (the same names, empty) without it. The graph pages' tests are in src/testGraph/kotlin.
kotlin.sourceSets.named("main") {
    kotlin.srcDir("src/editors/kotlin")
    kotlin.srcDir(if (withGraph) "src/graph/kotlin" else "src/noGraph/kotlin")
}
kotlin.sourceSets.named("test") {
    if (withGraph) kotlin.srcDir("src/testGraph/kotlin")
}

val mainClassName = "org.boxtheta.ui.gallery.MainKt"
val nativeAccess = listOf("--enable-native-access=ALL-UNNAMED")

// Plain JavaExec tasks instead of compose.desktop.application: this project has no packaging tasks at all.
tasks.register<JavaExec>("run") {
    group = "application"
    description = "Opens the component gallery window."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(mainClassName)
    jvmArgs(nativeAccess)
    systemProperty("apple.awt.application.name", "BoxTheta gallery")
    // -PkeyboardOverlay (or -PkeyboardOverlay=true): the OnScreenKeyboard page opens its keyboards inside the window.
    providers.gradleProperty("keyboardOverlay").orNull?.let {
        systemProperty("boxtheta.gallery.keyboardOverlay", (it != "false").toString())
    }
}

val screenshotsDir = rootProject.layout.projectDirectory.dir("screenshots")
tasks.register<JavaExec>("screenshots") {
    group = "verification"
    description = "Renders every gallery page headless to screenshots/ (reference and states, light/dark, 1x/2x) and writes geometry.json."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("org.boxtheta.ui.gallery.ScreenshotsKt")
    jvmArgs(nativeAccess + "-Djava.awt.headless=true")
    args(screenshotsDir.asFile.absolutePath)
    outputs.dir(screenshotsDir)
    outputs.upToDateWhen { false }
}

tasks.test {
    systemProperty("boxtheta.designSystemDir", rootProject.layout.projectDirectory.dir(
        providers.gradleProperty("boxtheta.designSystemDir").getOrElse("design-system"),
    ).asFile.absolutePath)
}

// Light and dark joined along a diagonal, one picture per desktop-only component, for the design system's pages of
// components it shows as a screenshot. Not part of `screenshots` or `test`; writes only screenshots/split/<Name>.png.
val splitScreenshotsDir = screenshotsDir.dir("split")
tasks.register<JavaExec>("splitScreenshots") {
    group = "verification"
    description = "Renders the desktop-only components headless at 2x in both themes and writes each, light and dark joined along a 45° diagonal, to screenshots/split/."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set("org.boxtheta.ui.gallery.SplitScreenshotsKt")
    jvmArgs(nativeAccess + "-Djava.awt.headless=true")
    args(splitScreenshotsDir.asFile.absolutePath)
    outputs.dir(splitScreenshotsDir)
    outputs.upToDateWhen { false }
}
