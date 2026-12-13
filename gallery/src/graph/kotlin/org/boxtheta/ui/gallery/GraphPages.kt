package org.boxtheta.ui.gallery

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.gallery.pages.GraphEditorExample
import org.boxtheta.ui.gallery.pages.GraphEditorPage
import org.boxtheta.ui.gallery.pages.JsonGraphEditorPage
import org.boxtheta.ui.graph.GraphEditor
import org.boxtheta.ui.graph.GraphEditorState
import org.boxtheta.ui.graph.GraphPoint
import org.boxtheta.ui.graph.GraphSelection
import org.boxtheta.ui.graph.GraphViewport

/*
 * Everything of the gallery that needs the `graph` module, in a source folder of its own (src/graph/kotlin) so that
 * src/main/kotlin compiles without that module: the kiosk gallery (kiosk/) compiles only src/main/kotlin and has its
 * own empty lists under the same names.
 */

/** The pages that need the `graph` module, in sidebar order; [GalleryPages.all] places them after Terminal. */
internal val graphPages: List<GalleryPage> = listOf(GraphEditorPage, JsonGraphEditorPage)

/** The split screenshots that need the `graph` module, after the others (SplitScreenshots.kt). */
internal val graphSplitScenes: List<SplitScene> = listOf(SplitScene("GraphEditor", 960) { GraphEditorSplit() })

/** The gallery's example graph, moved to fit 912 dp, with the Format node selected. */
@Composable
private fun GraphEditorSplit() {
    val ex = GraphEditorExample
    val state = remember {
        val x = mapOf("c1" to 16f, "c2" to 16f, "add" to 248f, "fmt" to 480f, "cmp" to 480f, "log" to 704f)
        val graph = ex.graph.copy(nodes = ex.graph.nodes.map { n -> n.copy(position = GraphPoint(x.getValue(n.id), n.position.y - 16f)) })
        GraphEditorState(graph, ex.schema, GraphViewport(), GraphSelection(setOf("fmt")))
    }
    Framed { GraphEditor(state, Modifier.fillMaxWidth().height(400.dp)) }
}
