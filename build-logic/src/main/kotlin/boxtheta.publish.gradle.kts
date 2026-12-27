import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.KotlinJvm
import com.vanniktech.maven.publish.SourcesJar
import org.boxtheta.build.BtProject
import org.boxtheta.build.CentralReleaseService
import org.boxtheta.build.VerifyCentralReleaseTask
import org.gradle.api.credentials.HttpHeaderCredentials
import org.gradle.api.publish.maven.tasks.GenerateMavenPom
import org.gradle.authentication.http.HttpHeaderAuthentication
import org.gradle.plugins.signing.Sign

// Maven publishing for the library modules (each module that applies it): org.boxtheta:ui-<module>, with a sources
// jar, a javadoc jar holding the Dokka HTML API docs, and the POM Maven Central requires. Applied beside
// boxtheta.module; the gallery and the testkit are not published. The publication itself comes from vanniktech's
// maven-publish plugin (its base plugin: everything is configured here, nothing from gradle.properties).
//
//   ./gradlew publishAllPublicationsToCheckRepository      writes build/publish-check in the root project, to look at
//   ./gradlew publishAllPublicationsToBoxthetaRepository   an additional registry, only when the Gradle property
//                                                          `boxtheta.registry` gives its URL (no such task without it)
//   ./gradlew verifyCentralRelease                         the pre-flight check of a Maven Central release (below);
//                                                          the two Central tasks run it first
//   ./gradlew publishToMavenCentral                        uploads every module as one Central Portal deployment,
//                                                          which is then released by hand on central.sonatype.com
//   ./gradlew publishAndReleaseToMavenCentral              the same, released without that manual step
//
// Neither a registry nor Maven Central takes a version twice: raise `version` in boxtheta.module.gradle.kts first.
//
// The POM's `url` and `scm` name the project's repository: the Gradle property `boxtheta.projectUrl`, by default the
// public repository (BtProject.PUBLIC_URL), where Maven Central releases are cut from. A development repository that
// publishes elsewhere sets the property to its own address, so that its artifacts name the repository they were
// built from; verifyCentralRelease then refuses a Central release from it.
// Credentials come from Gradle properties (~/.gradle/gradle.properties, or ORG_GRADLE_PROJECT_<name> in the
// environment) or the environment, never from a file of this project:
//   boxtheta.registryToken                                       the additional registry's publish token, sent as the
//                                                                header `Authorization: Bearer <value>`; else the
//                                                                environment variable named by the Gradle property
//                                                                `boxtheta.registryTokenEnv` (default
//                                                                BOXTHETA_REGISTRY_TOKEN)
//   mavenCentralUsername, mavenCentralPassword                   a Central Portal user token
// Signing, by one of two routes (a key is needed for Maven Central, nowhere else):
//   signing.gnupg.keyName                                        the gpg route, for a key kept in a GnuPG keyring: the
//                                                                key id or fingerprint, signed with by the local `gpg`
//                                                                command (Gradle's useGpgCmd()), so the secret key
//                                                                never leaves the keyring and gpg-agent supplies its
//                                                                passphrase. Optional, Gradle's own: signing.gnupg.
//                                                                executable (default `gpg`), signing.gnupg.homeDir
//                                                                (absolute: Gradle resolves a relative one in each
//                                                                module; default GnuPG's own), signing.gnupg.passphrase
//                                                                (not wanted here: leave the passphrase to the agent)
//   signingInMemoryKey, signingInMemoryKeyPassword               the in-memory route: an ASCII-armoured PGP secret key
//                                                                and its passphrase in Gradle properties
//                                                                (signingInMemoryKeyId too when the key is a subkey;
//                                                                no passphrase property for a key without one)
// When both are set, the in-memory key wins and signing.gnupg.* is ignored.
//
// The gpg route runs, for each file, `gpg [--homedir <dir>] --local-user <keyName> --no-tty --batch --detach-sign`
// with the file on stdin (Gradle 9.8's GnupgSignatory; Gradle armours the signature into the .asc). Without
// signing.gnupg.passphrase there is no --pinentry-mode=loopback, so gpg asks gpg-agent for the passphrase: the agent
// answers from its cache (by default 10 minutes after the last use, 2 hours at most), or else starts its pinentry
// program, which it still does under --batch: a graphical pinentry (pinentry-mac, pinentry-gnome3, …) asks once per
// run, and the agent keeps the passphrase for the other files. A terminal pinentry (curses, tty) cannot be relied on
// under Gradle, which gives gpg no terminal; with one of those, cache the passphrase first by signing anything with
// the key in a terminal, e.g. `echo x | gpg --local-user <key> --clearsign >/dev/null`. With no cached passphrase
// and no usable pinentry the first sign task fails (`gpg: signing failed: No pinentry`, or `Inappropriate ioctl for device` from a terminal
// pinentry; then "Process 'command 'gpg'' finished with non-zero exit value 2"), and nothing that depends on it
// (verifyCentralRelease, any upload) runs.
//
// With either route every publication is signed (.asc beside each file), whichever repository it goes to; without
// one nothing is signed, so build, test and the check repository need no key. Maven Central needs a Portal token and
// a key.
//
// verifyCentralRelease, in each module (`./gradlew verifyCentralRelease` runs them all), fails unless (a) the POMs name
// exactly the public repository, (b) that address answers an unauthenticated GET with 200 (a repository that is not
// public yet answers 404), (c) the version is not a SNAPSHOT, (d) every generated POM has name, description, url,
// licenses, developers and scm, and (e) a signing route is set and the POM was signed. A pre-release version
// (0.1.0-alpha.7) may go to Central; the check prints the version in a banner. It is part of neither build nor check:
// nothing else here touches the network. (b) can be skipped with -Pboxtheta.centralRelease.skipUrlCheck=true, for
// the rare case where the address is known to be public but cannot be reached from where the release is made.
plugins {
    `java-library`
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish.base")
}

val projectUrl = BtProject.requireValidUrl(providers.gradleProperty(BtProject.URL_PROPERTY).getOrElse(BtProject.PUBLIC_URL))

// The Central tasks run only when a task whose name contains "MavenCentral" is named on the command line (as in the
// two commands above). Otherwise they are skipped, so a routine `publish` (or anything else that reaches them)
// neither stages nor uploads anything to Maven Central.
val centralRequested = gradle.startParameter.taskNames.any { "MavenCentral" in it.substringAfterLast(':') }
// The signing route (see above): the in-memory key when signingInMemoryKey is set, else the gpg command when
// signing.gnupg.keyName is, else none. A blank value counts as unset.
val inMemoryKeySet = !providers.gradleProperty("signingInMemoryKey").orNull.isNullOrBlank()
val gpgKeyName = providers.gradleProperty("signing.gnupg.keyName").orNull?.takeIf { it.isNotBlank() }
val useGpgCommand = !inMemoryKeySet && gpgKeyName != null
val signingMethod: String? = when {
    inMemoryKeySet -> "in-memory key signingInMemoryKey"
    useGpgCommand -> "gpg command, signing.gnupg.keyName $gpgKeyName"
    else -> null
}

if (centralRequested) {
    // signingInMemoryKeyPassword is not required: a PGP secret key may legitimately have no passphrase (vanniktech's
    // plugin then signs with an empty one). Neither is anything for the gpg route but the key's name: gpg-agent has
    // the passphrase. Whether the key and its passphrase fit together shows when verifyCentralRelease, which every
    // Central task depends on, signs the POMs: before anything is uploaded.
    val missing = listOf("mavenCentralUsername", "mavenCentralPassword")
        .filter { !providers.gradleProperty(it).isPresent }
        .plus(listOfNotNull("signing.gnupg.keyName (for a key in a GnuPG keyring) or signingInMemoryKey".takeIf { signingMethod == null }))
    if (missing.isNotEmpty()) {
        throw GradleException(
            "Publishing to Maven Central needs the Gradle properties ${missing.joinToString()} " +
                "(in ~/.gradle/gradle.properties, with -P on the command line, or as ORG_GRADLE_PROJECT_<name> " +
                "environment variables)",
        )
    }
}

mavenPublishing {
    configure(
        KotlinJvm(
            javadocJar = JavadocJar.Dokka("dokkaGeneratePublicationHtml"),
            sourcesJar = SourcesJar.Sources(),
        ),
    )
    // Group and version are those of boxtheta.module.
    coordinates(artifactId = "ui-${project.name}")
    pom {
        name.set("BoxTheta UI ${project.name}")
        description.set("BoxTheta desktop component library for Compose Multiplatform: the ${project.name} module.")
        url.set(projectUrl)
        licenses {
            license {
                name.set("Apache-2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("boxtheta")
                name.set("BoxTheta")
                url.set("https://github.com/boxtheta")
            }
        }
        scm {
            url.set(projectUrl)
            connection.set(BtProject.scmConnection(projectUrl))
            developerConnection.set(BtProject.scmDeveloperConnection(projectUrl))
        }
    }
    // Uploads go to the Central Portal and wait there for a manual release; publishAndReleaseToMavenCentral releases.
    publishToMavenCentral(automaticRelease = false)
    // signAllPublications() applies Gradle's signing plugin, signs every publication (required unless the version is
    // a SNAPSHOT) and, when signingInMemoryKey is set, configures the in-memory key itself; otherwise it leaves the
    // SigningExtension's signatory as it is, which the gpg route sets just below.
    if (signingMethod != null) signAllPublications()
}

// The gpg route: Gradle's GnuPG signatory, which reads signing.gnupg.* (keyName, executable, homeDir, passphrase).
// After signAllPublications(), which applies the signing plugin; the Sign tasks look the signatory up only when they
// run, so it holds for all of them. Never together with the in-memory key, which wins.
if (useGpgCommand) {
    extensions.configure<org.gradle.plugins.signing.SigningExtension> { useGpgCmd() }
}

val centralReleaseService = gradle.sharedServices.registerIfAbsent("boxthetaCentralRelease", CentralReleaseService::class) {}
val verifyCentralRelease = tasks.register<VerifyCentralReleaseTask>("verifyCentralRelease") {
    group = "publishing"
    description = "Checks that this module can be released to Maven Central (public POM URLs, reachable, " +
        "not a SNAPSHOT, complete POM, signed). Contacts the project's address."
    coordinates.set(provider { "${project.group}:ui-${project.name}:${project.version}" })
    version.set(provider { project.version.toString() })
    expectedUrl.set(BtProject.PUBLIC_URL)
    signingMethod?.let { signingRoute.set(it) }
    skipUrlCheck.set(providers.gradleProperty(BtProject.SKIP_URL_CHECK_PROPERTY).map { it != "false" }.orElse(false))
    pomFiles.from(tasks.withType<GenerateMavenPom>())
    // With a key, the POMs (and everything else) are signed first: (e) looks for the POM's signature.
    dependsOn(tasks.withType<Sign>())
    service.set(centralReleaseService)
    usesService(centralReleaseService)
}

tasks.named {
    it == "prepareMavenCentralPublishing" || it.endsWith("ToMavenCentralRepository") ||
        it == "publishToMavenCentral" || it == "publishAndReleaseToMavenCentral"
}.configureEach {
    if (name == "prepareMavenCentralPublishing" || name.endsWith("ToMavenCentralRepository")) {
        onlyIf("a Maven Central task is named on the command line") { centralRequested }
    }
    // Only then: a `publish` that reaches the (skipped) Central tasks does not run the check, nor touch the network.
    if (centralRequested) dependsOn(verifyCentralRelease)
}

dokka {
    moduleName.set("ui-${project.name}")
}

// The public API of each published module is recorded in api/<module>.api, by the Kotlin Gradle plugin's own ABI
// validation (an experimental DSL in Kotlin 2.5, hence the opt-in; new features go there, while the separate
// binary-compatibility-validator plugin is in maintenance mode). `check` runs checkKotlinAbi, which fails when the compiled public API differs
// from the dump; updateKotlinAbi writes the dump again: run it deliberately when the API changes, and review the diff.
// Explicit API mode (strict): every public declaration states its visibility (and its type), so nothing becomes
// public API by omission.
kotlin {
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation()
    explicitApi()
}

// LICENSE and NOTICE of the repository go into META-INF/ of every jar this module publishes (main, sources, javadoc).
// org.gradle.jvm.tasks.Jar, not the default-imported bundling.Jar: the javadoc jar task is only the former.
val legalFiles = rootProject.layout.projectDirectory.files("LICENSE", "NOTICE")
tasks.withType<org.gradle.jvm.tasks.Jar>().named { it in setOf("jar", "sourcesJar", "dokkaJavadocJar") }.configureEach {
    metaInf { from(legalFiles) }
}

publishing {
    repositories {
        maven {
            name = "check"
            url = uri(rootProject.layout.buildDirectory.dir("publish-check"))
        }
        // An additional registry to publish to, when the Gradle property `boxtheta.registry` gives its URL. Only a
        // publishing target: no build resolves anything from it (settings.gradle.kts does not declare it).
        providers.gradleProperty("boxtheta.registry").orNull?.let { registry ->
            maven {
                name = "boxtheta"
                url = uri(registry)
                val tokenEnv = providers.gradleProperty("boxtheta.registryTokenEnv").getOrElse("BOXTHETA_REGISTRY_TOKEN")
                val token = providers.gradleProperty("boxtheta.registryToken").orElse(providers.environmentVariable(tokenEnv))
                credentials(HttpHeaderCredentials::class) {
                    name = "Authorization"
                    value = token.map { "Bearer $it" }.orNull
                }
                authentication { create<HttpHeaderAuthentication>("header") }
            }
        }
    }
}
