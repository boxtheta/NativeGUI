package org.boxtheta.ui.gallery

import org.boxtheta.ui.gallery.pages.ChartStackPage
import org.boxtheta.ui.gallery.pages.ChartStackReference
import org.boxtheta.ui.gallery.pages.HeatMapPage
import org.boxtheta.ui.gallery.pages.HeatMapReference
import org.boxtheta.ui.gallery.pages.HistogramPage
import org.boxtheta.ui.gallery.pages.HistogramReference
import org.boxtheta.ui.gallery.pages.LineChartPage
import org.boxtheta.ui.gallery.pages.LineChartReference

/**
 * The pages that need the `charts` module, in sidebar order; [GalleryPages.all] places them after the editors pages.
 * The kiosk gallery (`kiosk/`), built without that module, does not compile src/charts/kotlin and declares an empty
 * `chartsPages` of its own.
 */
internal val chartsPages: List<GalleryPage> = listOf(LineChartPage, ChartStackPage, HistogramPage, HeatMapPage)

/** The split screenshots that need the `charts` module, after the others (SplitScreenshots.kt). */
internal val chartsSplitScenes: List<SplitScene> = listOf(
    SplitScene("LineChart", 960) { Framed { LineChartReference() } },
    SplitScene("ChartStack", 960) { Framed { ChartStackReference() } },
    SplitScene("Histogram", 960) { Framed { HistogramReference() } },
    SplitScene("HeatMap", 960) { Framed { HeatMapReference() } },
)
