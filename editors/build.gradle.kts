import java.time.Duration

plugins {
    id("boxtheta.module")
    id("boxtheta.publish")
}

// HexEditor and TableEditor: editing surfaces most users of the design system do not need, so they are a module
// of their own (artifact ui-editors). Compose runtime, foundation and ui come from the convention plugin; nothing
// else besides the theme and the components.
dependencies {
    api(project(":theme"))
    api(project(":components"))

    testImplementation(project(":testkit"))
}

// The render and performance tests save what they rendered here.
tasks.test {
    systemProperty("boxtheta.scratch", layout.buildDirectory.dir("test-renders").get().asFile.also { it.mkdirs() }.absolutePath)
    // A focus loop in a UI test spins instead of failing: stop the run rather than hang the build.
    timeout.set(Duration.ofMinutes(15))
}

// Tests named *WindowTest open real windows and drive the editors with posted AWT mouse, wheel and key events (no
// java.awt.Robot); `test` runs headless and skips them. As `:components:windowTest`: not part of `check`.
tasks.register<Test>("windowTest") {
    group = "verification"
    description = "Runs the editors' real-window tests (HexEditor, TableEditor, in a dialog) with a display."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*WindowTest") }
    systemProperty("java.awt.headless", "false")
    jvmArgs("--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt=ALL-UNNAMED")
    timeout.set(Duration.ofMinutes(10))
    outputs.upToDateWhen { false }
}
