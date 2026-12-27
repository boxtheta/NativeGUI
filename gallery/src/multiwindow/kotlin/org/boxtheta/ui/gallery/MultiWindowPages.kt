package org.boxtheta.ui.gallery

import org.boxtheta.ui.gallery.pages.DockPage

/*
 * The pages of components that open windows of their own (docking's floating windows), in a source folder of their
 * own (src/multiwindow/kotlin): the kiosk gallery (kiosk/) runs in one window, compiles only src/main/kotlin and has
 * an empty list under the same name.
 */

/** The pages of components that need windows of their own, in sidebar order; [GalleryPages.all] places them after Window. */
internal val multiWindowPages: List<GalleryPage> = listOf(DockPage)
