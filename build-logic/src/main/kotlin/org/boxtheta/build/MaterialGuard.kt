package org.boxtheta.build

import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

/** Dependency groups that may never appear on a classpath of this project. */
private val MATERIAL_GROUP_PREFIXES = listOf("org.jetbrains.compose.material", "androidx.compose.material")

internal fun isMaterialGroup(group: String): Boolean = MATERIAL_GROUP_PREFIXES.any { group.startsWith(it) }

/**
 * Configurations the guard does not check. Scope: only what the Compose Hot Reload plugin (applied by the
 * Compose Gradle plugin 1.13) creates: any configuration whose name contains `HotReload`, and the
 * configurations of its `dev` compilation (`dev*`, e.g. `devRuntimeClasspath`, and `*Dev`, e.g.
 * `kotlinCompilerPluginClasspathDev`), which depend on `org.jetbrains.compose.desktop:desktop` and through it
 * on Material. No module has a `src/dev`; those classpaths are used only by `hotDev`/`hotRun`, never by
 * `main`, `test`, `run` or `screenshots`.
 */
internal fun isGuardExempt(configuration: Configuration): Boolean {
    val n = configuration.name
    return n.contains("hotreload", ignoreCase = true) || Regex("^dev[A-Z]").containsMatchIn(n) || n.endsWith("Dev")
}

/**
 * Fails dependency resolution of any non-exempt configuration (compile, runtime and test classpaths alike)
 * as soon as a Material artefact is requested, and registers `verifyNoMaterial`, which resolves every
 * resolvable `*Classpath` configuration of the module so the check runs before tests even when nothing
 * else would resolve a given classpath.
 */
internal fun Project.installMaterialGuard() {
    val projectPath = path
    configurations.configureEach {
        if (isGuardExempt(this)) return@configureEach
        val configurationName = name
        resolutionStrategy.eachDependency {
            if (isMaterialGroup(requested.group)) {
                throw GradleException(
                    "Material is not allowed in BoxTheta: ${requested.group}:${requested.name}:${requested.version} " +
                        "was requested on $projectPath:$configurationName",
                )
            }
        }
    }

    val checked = configurations.matching {
        it.isCanBeResolved && !isGuardExempt(it) && it.name.endsWith("Classpath", ignoreCase = true)
    }
    val verify = tasks.register("verifyNoMaterial") {
        group = "verification"
        description = "Resolves every resolvable *Classpath configuration (hot-reload ones excepted) and fails on Material."
        doLast {
            val names = mutableListOf<String>()
            checked.forEach { configuration ->
                names += configuration.name
                configuration.incoming.resolutionResult.allComponents.forEach { component ->
                    val id = component.id
                    if (id is ModuleComponentIdentifier && isMaterialGroup(id.group)) {
                        throw GradleException("Material is not allowed in BoxTheta: ${id.displayName} on $projectPath:${configuration.name}")
                    }
                }
            }
            logger.info("verifyNoMaterial: checked ${names.sorted().joinToString()}")
        }
    }
    tasks.matching { it.name == "check" || it.name == "test" }.configureEach { dependsOn(verify) }
}
