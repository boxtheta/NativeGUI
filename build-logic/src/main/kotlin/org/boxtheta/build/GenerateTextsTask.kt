package org.boxtheta.build

import groovy.json.JsonException
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

/**
 * Makes of a module's texts, `<tag>.json` for each language in [textsDir], what the program reads: a `.properties` file for
 * each, and a Kotlin object `Texts` with a member for each text of `en.json`, which is the one that is written by hand.
 *
 * A text is `"key": "words with {name}"`, in objects that group them. An object of plural forms (`one`, `other`, and what
 * else a language needs) is one text that goes by a number, `{n}`. A key that begins with `@` is a note for whoever
 * translates and nothing else: `"@open"` is about `"open"`.
 *
 * The build fails for a translation that has a text English does not have, or other names in braces: these would be seen
 * only by those who use that language. What a translation lacks is shown in English, and is a warning here.
 */
@CacheableTask
abstract class GenerateTextsTask : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val textsDir: DirectoryProperty

    @get:Input abstract val packageName: Property<String>

    /** Where on the class path the languages are. */
    @get:Input abstract val resourceFolder: Property<String>

    /** The class that reads them, with its package. */
    @get:Input abstract val reader: Property<String>

    @get:OutputDirectory abstract val sourceOut: DirectoryProperty
    @get:OutputDirectory abstract val resourceOut: DirectoryProperty

    @TaskAction
    fun generate() {
        val files = textsDir.get().asFile.listFiles { file -> file.extension == "json" }.orEmpty().sortedBy { it.name }
        val languages = files.associate { it.nameWithoutExtension to read(it) }
        val english = languages["en"] ?: throw GradleException("${textsDir.get().asFile}: there is no en.json")
        for ((tag, texts) in languages) if (tag != "en") compare(tag, texts, english)

        val resources = resourceOut.get().asFile.also { it.deleteRecursively() }.resolve(resourceFolder.get()).also { it.mkdirs() }
        for ((tag, texts) in languages) resources.resolve("$tag.properties").writeText(properties(texts))
        val sources = sourceOut.get().asFile.also { it.deleteRecursively() }.resolve(packageName.get().replace('.', '/')).also { it.mkdirs() }
        sources.resolve("Texts.kt").writeText(kotlin(english, languages.keys.sorted()))
    }

    private sealed interface Entry
    private class Group(val entries: Map<String, Entry>) : Entry

    /** One text: its [forms] by their names, or a single one under "" where it goes by no number. */
    private class Text(val forms: Map<String, String>, val note: String?) : Entry {
        val isCounted get() = "" !in forms
        val said get() = forms[""] ?: forms.getValue("other")
        val names get() = forms.values.flatMap { PLACE.findAll(it).map { place -> place.groupValues[1] } }.distinct()
    }

    private fun read(file: File): Group = try {
        group(JsonSlurper().parse(file, "UTF-8"), file.name)
    } catch (e: JsonException) {
        throw GradleException("${file.name}: ${e.message}", e)
    }

    private fun group(json: Any?, path: String): Group {
        val all = json as? Map<*, *> ?: throw GradleException("$path: neither a text nor an object with texts")
        return Group(all.entries.filter { !"${it.key}".startsWith("@") }.associate { (key, value) ->
            val name = "$key"
            if (!NAME.matches(name)) throw GradleException("$path.$name: a key is a name in Kotlin: letters and digits, the first a small letter")
            val note = all["@$name"]?.toString()
            name to when {
                value is String -> Text(mapOf("" to value), note)
                value is Map<*, *> && "other" in value && value.keys.all { it in FORMS } ->
                    Text(FORMS.filter { it in value }.associateWith { "${value[it]}" }, note)
                else -> group(value, "$path.$name")
            }
        })
    }

    /** All texts with their whole keys. */
    private fun flat(group: Group, before: String = ""): Map<String, Text> = buildMap {
        for ((name, entry) in group.entries) when (entry) {
            is Text -> put("$before$name", entry)
            is Group -> putAll(flat(entry, "$before$name."))
        }
    }

    private fun compare(tag: String, texts: Group, english: Group) {
        val (there, wanted) = flat(texts) to flat(english)
        val wrong = there.flatMap { (key, text) ->
            val meant = wanted[key] ?: return@flatMap listOf("$key: English has no such text")
            // One of the forms may do without the number: "one mark".
            val strange = text.names - meant.names.toSet() - (if (meant.isCounted) setOf("n") else emptySet())
            val lost = meant.names - text.names.toSet() - "n"
            listOfNotNull(
                "$key: it is ${if (meant.isCounted) "one" else "none"} that goes by a number".takeIf { text.isCounted != meant.isCounted },
                strange.takeIf { it.isNotEmpty() }?.let { "$key: nothing fills ${it.joinToString { name -> "{$name}" }}" },
                lost.takeIf { it.isNotEmpty() }?.let { "$key: ${it.joinToString { name -> "{$name}" }} is lost" },
            )
        }
        if (wrong.isNotEmpty()) throw GradleException("$tag.json:\n" + wrong.joinToString("\n") { "  $it" })
        val missing = wanted.keys - there.keys
        if (missing.isNotEmpty()) logger.warn("$tag.json lacks ${missing.size} of ${wanted.size} texts, which are shown in English: ${missing.take(5).joinToString()}…")
    }

    private fun properties(texts: Group): String = flat(texts).entries.joinToString("") { (key, text) ->
        text.forms.entries.joinToString("") { (form, words) -> "${if (form.isEmpty()) key else "$key.$form"}=${escaped(words)}\n" }
    }

    private fun escaped(words: String): String =
        words.replace("\\", "\\\\").replace("\n", "\\n").replace("\r", "\\r").replace("\t", "\\t").let { if (it.startsWith(" ")) "\\$it" else it }

    private fun kotlin(english: Group, tags: List<String>): String = buildString {
        appendLine("// GENERATED by build-logic GenerateTextsTask from en.json. Do not edit.")
        appendLine("@file:Suppress(\"unused\", \"ClassName\", \"RedundantVisibilityModifier\")")
        appendLine()
        appendLine("package ${packageName.get()}")
        appendLine()
        appendLine("import ${reader.get()}")
        appendLine()
        appendLine("/** The module's texts, in the language that is chosen. Each member has its English as its description. */")
        appendLine("internal object Texts {")
        // No key and no value can have a name like this one, and hide it.
        appendLine("    private val _files = ${reader.get().substringAfterLast('.')}(Texts::class.java, \"${resourceFolder.get()}\")")
        appendLine()
        appendLine("    /** The languages the module comes with. */")
        appendLine("    val languages: List<String> = listOf(${tags.joinToString { "\"$it\"" }})")
        write(english, "", "    ")
        appendLine("}")
    }

    private fun StringBuilder.write(group: Group, path: String, indent: String) {
        for ((name, entry) in group.entries) {
            when (entry) {
                is Group -> {
                    appendLine()
                    appendLine("${indent}object `$name` {")
                    write(entry, "$path$name.", "$indent    ")
                    appendLine("$indent}")
                }
                is Text -> {
                    appendLine("$indent/** ${described(entry)} */")
                    val names = entry.names - (if (entry.isCounted) setOf("n") else emptySet())
                    val parameters = (if (entry.isCounted) listOf("n: Number") else emptyList()) + names.map { "`$it`: Any" }
                    val values = names.joinToString("") { ", \"$it\" to `$it`" }
                    appendLine(
                        when {
                            entry.isCounted -> "${indent}fun `$name`(${parameters.joinToString()}): String = _files.count(\"$path$name\", n.toLong()$values)"
                            names.isEmpty() -> "${indent}val `$name`: String get() = _files[\"$path$name\"]"
                            else -> "${indent}fun `$name`(${parameters.joinToString()}): String = _files.with(\"$path$name\"$values)"
                        },
                    )
                }
            }
        }
    }

    private fun described(text: Text): String =
        (text.said + (text.note?.let { " ($it)" } ?: "")).replace("*/", "*&#47;").replace("/*", "/&#42;").replace('\n', ' ')

    private companion object {
        val NAME = Regex("[a-z][A-Za-z0-9]*")
        val PLACE = Regex("\\{([a-z][A-Za-z0-9]*)\\}")
        val FORMS = listOf("zero", "one", "two", "few", "many", "other")
    }
}
