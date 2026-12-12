package org.boxtheta.ui.gallery

/*
 * A build without the `graph` module: no graph pages and no graph split screenshot. This source folder
 * (src/noGraph/kotlin) stands in for src/graph/kotlin when the build has no `:graph` project
 * (gallery/build.gradle.kts).
 */

/** No pages need the `graph` module in this build. */
internal val graphPages: List<GalleryPage> = emptyList()

/** No split screenshots need the `graph` module in this build. */
internal val graphSplitScenes: List<SplitScene> = emptyList()
