plugins {
    id("boxtheta.module")
    id("boxtheta.publish")
}

dependencies {
    api(project(":theme"))
    testImplementation(project(":testkit"))
}
// Tests named *WindowTest open real windows and drive them with posted AWT mouse, wheel and key events (no
// java.awt.Robot). `test` runs headless (convention plugin), so there they are skipped; this task runs them with a
// display. Not part of `check`: it puts small windows on screen for a moment while it runs.
tasks.register<Test>("windowTest") {
    group = "verification"
    description = "Runs the *WindowTest tests (real windows: on-screen keyboards, frame, DataTable, menus, shell) with a display."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*WindowTest") }
    systemProperty("java.awt.headless", "false")
    // The windows never ask the OS for key focus; for key input the tests tell AWT's peer layer which window is
    // focused (WindowTestHarness in testkit, as the terminal's WindowHarness does). Test JVM only.
    jvmArgs("--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt=ALL-UNNAMED")
    outputs.upToDateWhen { false }
}
