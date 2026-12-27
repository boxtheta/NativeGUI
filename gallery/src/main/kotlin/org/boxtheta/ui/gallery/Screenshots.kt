package org.boxtheta.ui.gallery

import org.boxtheta.ui.testkit.BtRender
import org.boxtheta.ui.testkit.BtRenderer
import java.io.File
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.system.exitProcess

private val themes = listOf("light", "dark")
private val scales = listOf(1, 2)

/**
 * Renders every gallery page headless: the reference section to `<out>/<Name>-<theme>@<n>x.png`, each variant
 * to `<out>/<Variant>-<theme>@<n>x.png`, the states section to `<out>/states/<Name>-<theme>@<n>x.png`, and the
 * probe boxes of the reference and variant renders to `<out>/geometry.json` (except pages listed in
 * [GalleryPages.withoutBrowserReference] and variants without a browser reference). Writes only those files
 * (overwriting them); deletes nothing.
 */
fun main(args: Array<String>) {
    val out = File(args.firstOrNull() ?: "screenshots")
    val statesDir = File(out, "states")
    statesDir.mkdirs()
    val results = mutableListOf<String>()
    for (page in GalleryPages.all) for (theme in themes) for (scale in scales) {
        val file = "${page.name}-$theme@${scale}x.png"
        val ref = BtRenderer.render(REFERENCE_WIDTH_DP, dark = theme == "dark", scale = scale) { page.reference() }
        File(out, file).writeBytes(ref.png)
        // Pages without a browser reference stay out of geometry.json (GalleryPages.withoutBrowserReference).
        if (GalleryPages.hasBrowserReference(page)) results += resultJson(page.name, theme, scale, file, ref)
        println("screenshots: $file ${ref.widthDp}x${ref.heightDp} dp, ${ref.boxes.size} probe boxes")
        val states = BtRenderer.render(REFERENCE_WIDTH_DP, dark = theme == "dark", scale = scale, inputs = page.statesInputs) { page.states() }
        File(statesDir, file).writeBytes(states.png)
        println("screenshots: states/$file ${states.widthDp}x${states.heightDp} dp")
        for (variant in page.variants) {
            val vFile = "${variant.name}-$theme@${scale}x.png"
            val v = BtRenderer.render(variant.widthDp, dark = theme == "dark", scale = scale, heightDp = variant.heightDp) { variant.content() }
            File(out, vFile).writeBytes(v.png)
            if (GalleryPages.hasBrowserReference(page) && variant.browserReference) results += resultJson(variant.name, theme, scale, vFile, v)
            println("screenshots: $vFile ${v.widthDp}x${v.heightDp} dp, ${v.boxes.size} probe boxes")
        }
    }
    File(out, "geometry.json").writeText("{\"results\":[\n" + results.joinToString(",\n") + "\n]}\n")
    println("screenshots: wrote ${results.size} reference renders and geometry.json to ${out.absolutePath}")
    exitProcess(0) // Skia/AWT helper threads would otherwise keep the JVM alive
}

private fun num(v: Float): String = BigDecimal(v.toDouble()).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

private fun str(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

private fun resultJson(component: String, theme: String, scale: Int, file: String, r: BtRender): String {
    val boxes = r.boxes.joinToString(",") { b ->
        "{\"cls\":${str(b.cls)},\"index\":${b.index},\"x\":${num(b.x)},\"y\":${num(b.y)},\"w\":${num(b.w)},\"h\":${num(b.h)}}"
    }
    return "{\"component\":${str(component)},\"theme\":${str(theme)},\"scale\":$scale,\"file\":${str(file)}," +
        "\"width\":${r.widthDp},\"height\":${r.heightDp},\"boxes\":[$boxes]}"
}
