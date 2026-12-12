package org.boxtheta.build

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.provider.Property
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.UntrackedTask
import org.w3c.dom.Element
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.http.HttpTimeoutException
import java.time.Duration
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The project's address, which the POMs give as `url` and `scm` (boxtheta.publish). The public repository, where the
 * Maven Central releases are cut from, is the default; the Gradle property `boxtheta.projectUrl` names another one
 * (a development repository that publishes elsewhere sets it in its gradle.properties).
 */
object BtProject {
    const val PUBLIC_URL = "https://github.com/boxtheta/NativeGUI"

    /** Gradle property that overrides [PUBLIC_URL]. */
    const val URL_PROPERTY = "boxtheta.projectUrl"

    /** Gradle property that skips the reachability check of `verifyCentralRelease` (see the task). */
    const val SKIP_URL_CHECK_PROPERTY = "boxtheta.centralRelease.skipUrlCheck"

    /** `https://host/owner/repo`, nothing else (no trailing slash, no `.git`): the SCM strings are derived from it. */
    fun requireValidUrl(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull()
        require(
            uri != null && uri.scheme == "https" && !uri.host.isNullOrEmpty() && uri.rawQuery == null &&
                uri.rawFragment == null && Regex("(/[A-Za-z0-9._-]+)+").matches(uri.rawPath.orEmpty()) &&
                !url.endsWith("/") && !url.endsWith(".git"),
        ) { "$URL_PROPERTY must be an https://host/owner/repository address without a trailing / or .git, not '$url'" }
        return url
    }

    fun scmConnection(url: String): String = "scm:git:$url.git"

    fun scmDeveloperConnection(url: String): String {
        val uri = URI(url)
        return "scm:git:ssh://git@${uri.host}${uri.rawPath}.git"
    }
}

/**
 * Asks once per build whether an address answers an unauthenticated GET with 200, for the `verifyCentralRelease` task
 * of every module; also prints the release banner once.
 */
abstract class CentralReleaseService : BuildService<BuildServiceParameters.None> {
    sealed interface Reachability {
        data object Ok : Reachability
        data class Status(val code: Int) : Reachability
        data class NetworkFailure(val cause: String) : Reachability
    }

    private val results = mutableMapOf<String, Reachability>()
    private var bannerShown = false

    @Synchronized
    fun reachability(url: String): Reachability = results.getOrPut(url) { probe(url) }

    @Synchronized
    fun showBannerOnce(show: () -> Unit) {
        if (!bannerShown) {
            bannerShown = true
            show()
        }
    }

    private fun probe(url: String): Reachability = try {
        val client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
        val request = HttpRequest.newBuilder(URI(url)).timeout(Duration.ofSeconds(15)).GET()
            .header("User-Agent", "boxtheta-verifyCentralRelease").build()
        val code = client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
        if (code == 200) Reachability.Ok else Reachability.Status(code)
    } catch (e: HttpTimeoutException) {
        Reachability.NetworkFailure("timed out (${e.message})")
    } catch (e: IOException) {
        Reachability.NetworkFailure("${e.javaClass.simpleName}: ${e.message}")
    } catch (e: InterruptedException) {
        Thread.currentThread().interrupt()
        Reachability.NetworkFailure("interrupted")
    }
}

/**
 * The pre-flight check of a Maven Central release, for one module (boxtheta.publish registers it in each published
 * module; `./gradlew verifyCentralRelease` runs all of them, and the Maven Central tasks depend on it). A Central
 * release cannot be changed or withdrawn, so it fails, listing every problem, unless:
 *
 * - (a) the POM's `url` and `scm` name exactly the public repository, [BtProject.PUBLIC_URL] (Central releases are
 *   cut from the public tree, never from a tree that names another repository);
 * - (b) that address answers an unauthenticated GET with 200 (a 404 means the repository is not public, or the
 *   address is wrong);
 * - (c) the version is not a SNAPSHOT;
 * - (d) every generated POM has name, description, url, licenses, developers and scm;
 * - (e) a signing route is configured (the gpg command with `signing.gnupg.keyName`, or the in-memory key
 *   `signingInMemoryKey`) and the POM's signature (`.asc`) is beside it.
 *
 * A pre-release version (`-alpha.N`, `-beta.N`, `-rc.N`) is allowed: it is printed in the banner.
 */
@UntrackedTask(because = "a pre-flight check that must look at the network and the files every time")
abstract class VerifyCentralReleaseTask : DefaultTask() {
    @get:Input abstract val coordinates: Property<String>
    @get:Input abstract val version: Property<String>
    @get:Input abstract val expectedUrl: Property<String>
    /** How the publications are signed (boxtheta.publish describes the route), absent when they are not. */
    @get:Input @get:Optional abstract val signingRoute: Property<String>
    @get:Input abstract val skipUrlCheck: Property<Boolean>

    /** The POMs the module's publications generate (each signature is expected beside its POM as `.asc`). */
    @get:InputFiles @get:PathSensitive(PathSensitivity.ABSOLUTE)
    abstract val pomFiles: ConfigurableFileCollection

    @get:Internal abstract val service: Property<CentralReleaseService>

    @TaskAction
    fun verify() {
        val version = version.get()
        val expected = expectedUrl.get()
        // Any qualifier after the release number (0.1.0-alpha.7) makes it a pre-release.
        val preRelease = '-' in version
        service.get().showBannerOnce {
            val line = "=".repeat(72)
            logger.lifecycle(
                "\n$line\n  Maven Central release, version $version" +
                    (if (preRelease) "  (a PRE-RELEASE)" else "") +
                    "\n  A release on Maven Central is permanent: it can be neither replaced nor deleted.\n$line",
            )
        }

        val problems = mutableListOf<String>()
        val report = mutableListOf<String>()
        fun result(label: String, problem: String?) {
            report += (if (problem == null) "  ok      " else "  FAILED  ") + label
            if (problem != null) problems += "(${label.substringBefore(':')}) $problem"
        }

        val poms = pomFiles.files.sortedBy { it.path }
        val parsed = poms.associateWith { parsePom(it) }

        // (a) The repository the POMs name.
        val urlProblems = parsed.flatMap { (file, pom) ->
            listOf(
                pom.text("url"),
                pom.text("scm", "url"),
                pom.text("scm", "connection"),
                pom.text("scm", "developerConnection"),
            ).zip(listOf(expected, expected, BtProject.scmConnection(expected), BtProject.scmDeveloperConnection(expected)))
                .filter { (actual, want) -> actual.second != want }
                .map { (actual, want) -> "${file.name}: ${actual.first} is '${actual.second}', not '$want'" }
        }
        result(
            "a: POM names the public repository $expected",
            if (poms.isEmpty()) "no generated POM found"
            else urlProblems.takeIf { it.isNotEmpty() }?.joinToString(
                prefix = "Maven Central releases are cut from the public tree, whose POMs name $expected; this tree " +
                    "names another repository (the Gradle property ${BtProject.URL_PROPERTY}):\n      ",
                separator = "\n      ",
            ),
        )

        // (b) The address answers publicly. Only asked when (a) holds: another repository's address says nothing.
        when {
            urlProblems.isNotEmpty() || poms.isEmpty() ->
                report += "  skipped b: $expected publicly reachable (only checked when a holds)"
            skipUrlCheck.get() -> {
                report += "  SKIPPED b: $expected publicly reachable (${BtProject.SKIP_URL_CHECK_PROPERTY} is set)"
                logger.warn("verifyCentralRelease: the reachability of $expected was NOT checked (${BtProject.SKIP_URL_CHECK_PROPERTY})")
            }
            else -> result(
                "b: $expected publicly reachable",
                when (val r = service.get().reachability(expected)) {
                    CentralReleaseService.Reachability.Ok -> null
                    is CentralReleaseService.Reachability.Status ->
                        if (r.code == 404) {
                            "$expected answers 404 Not Found to an unauthenticated request: the repository is not " +
                                "public (yet?), or the address is wrong. Every POM of a Central release points there, " +
                                "permanently: make the repository public first."
                        } else {
                            "$expected answers HTTP ${r.code} to an unauthenticated GET, not 200: the POMs would point " +
                                "at a page that does not open for everyone."
                        }
                    is CentralReleaseService.Reachability.NetworkFailure ->
                        "could not ask $expected: ${r.cause}. This is a network failure, not an answer from the " +
                            "server: check the connection and run the check again."
                },
            )
        }

        // (c) Not a snapshot.
        result(
            "c: version $version is a release version",
            if ("SNAPSHOT" in version.uppercase()) "$version is a SNAPSHOT; Maven Central releases take release versions only" else null,
        )

        // (d) What Maven Central requires of every POM.
        val missing = parsed.flatMap { (file, pom) ->
            listOfNotNull(
                "name".takeIf { pom.text("name").second.isNullOrBlank() },
                "description".takeIf { pom.text("description").second.isNullOrBlank() },
                "url".takeIf { pom.text("url").second.isNullOrBlank() },
                "licenses/license (name and url)".takeIf {
                    pom.children("licenses", "license").none { !it.childText("name").isNullOrBlank() && !it.childText("url").isNullOrBlank() }
                },
                "developers/developer".takeIf {
                    pom.children("developers", "developer").none { !it.childText("id").isNullOrBlank() || !it.childText("name").isNullOrBlank() }
                },
                "scm (url, connection, developerConnection)".takeIf {
                    listOf("url", "connection", "developerConnection").any { pom.text("scm", it).second.isNullOrBlank() }
                },
            ).map { "${file.name} (${file.parentFile.name}) has no $it" }
        }
        result(
            "d: every POM (${poms.size}) has name, description, url, licenses, developers, scm",
            when {
                poms.isEmpty() -> "no generated POM found"
                missing.isNotEmpty() -> missing.joinToString("; ")
                else -> null
            },
        )

        // (e) Signed.
        val unsigned = poms.filter { pom ->
            val asc = File(pom.path + ".asc")
            !asc.isFile || !asc.readText().startsWith("-----BEGIN PGP SIGNATURE-----")
        }
        result(
            "e: signing configured" + (signingRoute.orNull?.let { " ($it)" } ?: "") + " and the POMs signed",
            when {
                !signingRoute.isPresent ->
                    "no signing configured: Maven Central needs signed files. For a key in a GnuPG keyring, set the " +
                        "Gradle property signing.gnupg.keyName (its id or fingerprint; gpg-agent supplies the " +
                        "passphrase); or signingInMemoryKey (an ASCII-armoured secret key), with " +
                        "signingInMemoryKeyPassword when the key has a passphrase"
                unsigned.isNotEmpty() -> "no signature beside ${unsigned.joinToString { it.path }}"
                else -> null
            },
        )

        logger.lifecycle("verifyCentralRelease ${coordinates.get()}:\n" + report.joinToString("\n"))
        if (problems.isNotEmpty()) {
            throw GradleException(
                "Not ready for a Maven Central release (${coordinates.get()}):\n" +
                    problems.joinToString("\n") { "  - $it" },
            )
        }
    }

    private class Pom(val root: Element) {
        /** The path and the text of the element at [path] below the project element, null when it is absent. */
        fun text(vararg path: String): Pair<String, String?> {
            var e: Element? = root
            for (name in path) e = e?.let { child(it, name) }
            return path.joinToString("/") to e?.textContent?.trim()
        }

        fun children(parent: String, name: String): List<Element> =
            child(root, parent)?.let { p -> elements(p).filter { it.tagName == name } }.orEmpty()
    }

    private fun parsePom(file: File): Pom {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        return Pom(factory.newDocumentBuilder().parse(file).documentElement)
    }
}

private fun elements(parent: Element): List<Element> =
    (0 until parent.childNodes.length).map { parent.childNodes.item(it) }.filterIsInstance<Element>()

private fun child(parent: Element, name: String): Element? = elements(parent).firstOrNull { it.tagName == name }

private fun Element.childText(name: String): String? = child(this, name)?.textContent?.trim()
