pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
        google()
    }
}

dependencyResolutionManagement {
    repositories {
        // Every dependency, asnkit's runtime for `graph` included, comes from Maven Central or Google, except JediTerm.
        mavenCentral()
        google()
        // JediTerm (the `terminal` module) is published only to JetBrains' IntelliJ dependencies repository.
        // Repositories are per resolving project, and every project that puts `:terminal` on a classpath
        // (the gallery, tests) must reach it, so it is declared once here, for that one group only:
        // nothing else is ever fetched from it, and JediTerm is never fetched from anywhere else.
        exclusiveContent {
            forRepository {
                maven("https://packages.jetbrains.team/maven/p/ij/intellij-dependencies") { name = "IntelliJDependencies" }
            }
            filter { includeGroup("org.jetbrains.jediterm") }
        }
    }
}

rootProject.name = "NativeGUI"

include(":theme", ":components", ":terminal", ":editors", ":graph", ":charts", ":testkit", ":gallery")
