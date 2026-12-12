package org.boxtheta.ui.gallery.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import org.boxtheta.ui.components.Pagination
import org.boxtheta.ui.gallery.BtRowLayout
import org.boxtheta.ui.gallery.BtStackLayout
import org.boxtheta.ui.gallery.GalleryPage
import org.boxtheta.ui.gallery.StatesSection
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtText

val PaginationPage = GalleryPage(
    name = "Pagination",
    reference = { PaginationReference() },
    states = { PaginationStates() },
)

/** design-system/components/Pagination/preview.html, instance for instance. */
@Composable
fun PaginationReference() {
    BtRowLayout {
        Pagination(24, defaultPage = 7)
    }
}

private val labelWidth = 200.dp

@Composable
private fun Labelled(label: String, content: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
        BtText(label, Modifier.width(labelWidth), style = Bt.type.code, color = Bt.colors.inkMuted)
        content()
    }
}

/** The ends (Previous / Next disabled), near the ends, few pages, keyboard focus, and a controlled pager. */
@Composable
fun PaginationStates() {
    BtStackLayout {
        StatesSection("Gap rule: first, last, current ±1 and … gaps (bundle.js pageList)") {
            Labelled("page 1 of 24 (Previous disabled)") { Pagination(24, defaultPage = 1) }
            Labelled("page 3 of 24") { Pagination(24, defaultPage = 3) }
            Labelled("page 4 of 24") { Pagination(24, defaultPage = 4) }
            Labelled("page 22 of 24") { Pagination(24, defaultPage = 22) }
            Labelled("page 24 of 24 (Next disabled)") { Pagination(24, defaultPage = 24) }
        }
        StatesSection("Few pages") {
            Labelled("1 page") { Pagination(1) }
            Labelled("2 of 3 pages") { Pagination(3, defaultPage = 2) }
            Labelled("3 of 5 pages") { Pagination(5, defaultPage = 3) }
        }
        StatesSection("Keyboard focus on ← Previous") {
            val focus = remember { FocusRequester() }
            Pagination(24, Modifier.focusRequester(focus), defaultPage = 7)
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
        StatesSection("Controlled: the owner holds the page") {
            var page by remember { mutableIntStateOf(12) }
            Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space6), verticalAlignment = Alignment.CenterVertically) {
                Pagination(120, page = page, onChange = { page = it })
                BtText("page = $page", style = Bt.type.code, color = Bt.colors.inkMuted)
            }
        }
    }
}
