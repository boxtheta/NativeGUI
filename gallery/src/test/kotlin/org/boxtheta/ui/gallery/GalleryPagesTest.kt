package org.boxtheta.ui.gallery

import org.boxtheta.ui.gallery.pages.ButtonPage
import org.boxtheta.ui.testkit.BtRenderer
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GalleryPagesTest {
    private val components = File(System.getProperty("boxtheta.designSystemDir"), "components")

    /**
     * A web preview: `preview.html` exists and renders something itself (a script). The design system's Desktop
     * cards only show a picture of the desktop render (an `<img>`, no script), which is no browser reference; a copy
     * of the design system may also leave those cards out.
     */
    private fun hasWebPreview(name: String): Boolean {
        val f = File(components, "$name/preview.html")
        return f.isFile && "<script" in f.readText()
    }

    @Test fun everyPageIsADesignSystemComponent() {
        GalleryPages.all.filter { GalleryPages.hasBrowserReference(it) }.forEach { p ->
            assertTrue(hasWebPreview(p.name), "${p.name} has no design-system web preview.html")
        }
        assertEquals(GalleryPages.all.size, GalleryPages.all.map { it.name }.toSet().size, "page names are unique")
    }

    @Test fun theNoReferenceListNamesOnlyPagesWithoutAPreview() {
        for (name in GalleryPages.withoutBrowserReference) {
            assertTrue(GalleryPages.byName(name) != null, "$name is not a gallery page")
            assertTrue(!hasWebPreview(name), "$name has a web preview.html: take it off the list")
        }
    }

    @Test fun desktopPictureCardsAreNotWebPreviews() {
        val cards = listOf("Window", "OnScreenKeyboard", "HexEditor", "TableEditor", "GraphEditor")
            .filter { File(components, "$it/preview.html").isFile }
        for (name in cards) assertTrue(!hasWebPreview(name), "$name: picture card read as a web preview")
        assertTrue(hasWebPreview("Button"))
    }

    @Test fun buttonReferenceMatchesTheBrowserLayout() {
        val r = BtRenderer.render(REFERENCE_WIDTH_DP, dark = true, scale = 2) { ButtonPage.reference() }
        assertEquals(124, r.heightDp) // 16 + 44 + 12 + 36 + 16: two rows at 1000 px, like the reference capture
        val btn = r.boxes.filter { it.cls == "bt-btn" }
        assertEquals(8, btn.size)
        assertEquals(listOf(44f, 36f, 36f, 36f, 36f, 28f, 36f, 36f), btn.map { it.h })
        assertEquals(193f, btn[0].w)
        assertEquals(62f, btn[5].w)
    }

    /** Every page inside the real gallery shell (a vertically scrolling column), as `./gradlew run` shows it. */
    @Test fun everyPageOpensInTheGalleryWindow() {
        val failures = mutableListOf<String>()
        for (page in GalleryPages.all) {
            val scene = androidx.compose.ui.ImageComposeScene(1360, 900, androidx.compose.ui.unit.Density(1f))
            try {
                scene.setContent { GalleryApp(page.name, {}, GalleryTheme.Dark, {}, true, {}) }
                scene.render(0).close()
                scene.render(16_000_000).close()
            } catch (t: Throwable) {
                failures += "${page.name}: ${t.message?.take(120)}"
            } finally {
                runCatching { scene.close() }
            }
        }
        assertTrue(failures.isEmpty(), failures.joinToString("\n"))
    }
}
