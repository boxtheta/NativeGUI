import org.boxtheta.build.BtVersions

plugins {
    id("boxtheta.module")
    id("boxtheta.publish")
}

// Terminal: JediTerm (Swing) in a Compose frame. The only module that depends on JediTerm; its repository is
// declared in settings.gradle.kts, restricted to the org.jetbrains.jediterm group.
dependencies {
    api(project(":theme"))
    api(project(":components"))
    implementation(BtVersions.jeditermCore)
    implementation(BtVersions.jeditermUi)

    testImplementation(project(":testkit"))
}

// JediTerm, which its authors offer under the LGPL 3.0 or the Apache License 2.0, is used here under the Apache License
// 2.0, so the jar needs no licence text beyond the LICENSE and NOTICE that boxtheta.publish adds. It is not part of
// this module's jar (a dependency, resolved by the application's build, which can therefore replace it), and this
// module uses it unmodified. src/main/resources/boxtheta/acknowledgements/ui-terminal.txt is its acknowledgement for
// BtAcknowledgements (theme); NOTICE has the same.

// Tests named *WindowTest open real windows and drive them with AWT key and mouse events. `test` runs headless
// (convention plugin), so there they are skipped; this task runs them with a display. Not part of `check`:
// it puts windows on screen and takes keyboard focus while it runs.
tasks.register<Test>("windowTest") {
    group = "verification"
    description = "Runs the terminal's real-window tests (focus keys, overlays) with java.awt.headless=false."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*WindowTest") }
    systemProperty("java.awt.headless", "false")
    // As applications run it (TerminalInterop.enableOverlayBlending()).
    if (!project.hasProperty("noBlending")) systemProperty("compose.interop.blending", "true")
    // The windows do not ask the OS for key focus (another application could take it back mid-test); the tests
    // tell AWT's peer layer which window is focused (sun.lwawt.LWKeyboardFocusManagerPeer), as the OS would on
    // activation. -PosFocus asks the OS as an application does (see WindowHarness). Test JVM only.
    jvmArgs("--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt=ALL-UNNAMED")
    systemProperty("boxtheta.windowTest.out", layout.buildDirectory.dir("window-test").get().asFile.absolutePath)
    if (project.hasProperty("osFocus")) systemProperty("boxtheta.windowTest.osFocus", "true")
    outputs.upToDateWhen { false }
}

// The interop measurements again with Compose's interop blending off (an application that does not call
// TerminalInterop.enableOverlayBlending()).
tasks.register<Test>("windowTestNoBlending") {
    group = "verification"
    description = "Runs InteropWindowTest without compose.interop.blending."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    filter { includeTestsMatching("*InteropWindowTest") }
    systemProperty("java.awt.headless", "false")
    jvmArgs("--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED", "--add-opens=java.desktop/sun.awt=ALL-UNNAMED")
    systemProperty("boxtheta.windowTest.out", layout.buildDirectory.dir("window-test").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}

// The render tests save what they rendered here, for a look when one fails.
tasks.test {
    systemProperty("boxtheta.scratch", layout.buildDirectory.dir("test-renders").get().asFile.also { it.mkdirs() }.absolutePath)
}
