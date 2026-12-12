package org.boxtheta.ui.gallery

import org.boxtheta.ui.gallery.pages.HexEditorPage
import org.boxtheta.ui.gallery.pages.TableEditorPage

/**
 * The pages that need the `editors` module, in sidebar order; [GalleryPages.all] places them after the graph pages.
 * The kiosk gallery (`kiosk/`), built without that module, does not compile src/editors/kotlin and declares an
 * empty `editorsPages` of its own.
 */
internal val editorsPages: List<GalleryPage> = listOf(HexEditorPage, TableEditorPage)
