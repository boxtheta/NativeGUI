import org.boxtheta.build.BtVersions
import org.boxtheta.build.installMaterialGuard
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

// Convention plugin applied by every BoxTheta module: Kotlin JVM on JDK 25, Compose (compiler + Gradle plugin),
// the shared Compose dependencies (runtime, foundation, ui; never Material), JUnit 4 tests, and the Material guard.
plugins {
    `java-library`
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

group = "org.boxtheta"
// Raised for every publish: Maven Central (like any Maven repository here) does not let a published version be replaced.
version = "0.1.1"

kotlin {
    jvmToolchain(BtVersions.JDK)
}

dependencies {
    api(BtVersions.composeRuntime)
    api(BtVersions.composeFoundation)
    api(BtVersions.composeUi)
    implementation(BtVersions.coroutinesSwing)

    testImplementation(kotlin("test"))
    testImplementation(BtVersions.composeUiTestJunit4)
    testImplementation(BtVersions.junit4)
}

tasks.withType<Test>().configureEach {
    useJUnit()
    systemProperty("java.awt.headless", "true")
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    testLogging {
        events("failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}

installMaterialGuard()

configurations.configureEach {
    resolutionStrategy.dependencySubstitution {
        BtVersions.androidxRedirects.forEach { (fork, google) ->
            substitute(module(fork)).using(module(google)).because("the JetBrains fork only redirects to the Google artefact")
        }
    }
}
