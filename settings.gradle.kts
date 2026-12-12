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
        // An additional Maven registry, given by the Gradle property `boxtheta.registry` (a URL), when it is set;
        // without it no other repository is declared. It serves only the modules that the Gradle property
        // `boxtheta.registryModules` names (`group:name`, comma-separated: dependencies in no public repository,
        // such as the optional `graph` module's), and those modules come from nowhere else; nothing else is fetched
        // from it. Reading needs no credentials. boxtheta.publish publishes there too.
        providers.gradleProperty("boxtheta.registry").orNull?.let { registry ->
            val modules = providers.gradleProperty("boxtheta.registryModules").getOrElse("")
                .split(',').map { it.trim() }.filter { it.isNotEmpty() }
                .map { it.split(':').also { p -> require(p.size == 2) { "boxtheta.registryModules: '$it' is not group:name" } } }
            require(modules.isNotEmpty()) { "boxtheta.registry is set, so boxtheta.registryModules must name what comes from it" }
            exclusiveContent {
                forRepository {
                    maven(registry) { name = "BoxTheta" }
                }
                filter { modules.forEach { (group, name) -> includeModule(group, name) } }
            }
        }
    }
}

rootProject.name = "NativeGUI"

include(":theme", ":components", ":terminal", ":editors", ":testkit", ":gallery")
// The graph editor module is optional: a checkout without graph/ builds everything else, and the gallery leaves
// its pages out (gallery/build.gradle.kts).
if (file("graph/build.gradle.kts").isFile) include(":graph")
