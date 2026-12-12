package org.boxtheta.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.boxtheta.ui.gallery.pages.ButtonPage
import org.boxtheta.ui.theme.BtSpace

/**
 * One gallery page. [name] is the design-system component name (`design-system/components/<name>/`);
 * [reference] reproduces that component's `preview.html` instance for instance at 1000 px (with the page's
 * root padding and background); [states] shows every remaining state. [statesInputs] is input the headless
 * states render sends before capturing (e.g. a click that opens a Select, which has no `open` property);
 * [variants] are extra reference captures of the component (`reference/components.json` extras).
 */
class GalleryPage(
    val name: String,
    val reference: @Composable () -> Unit,
    val states: @Composable () -> Unit,
    val statesInputs: List<org.boxtheta.ui.testkit.BtSceneInput> = emptyList(),
    val variants: List<GalleryVariant> = emptyList(),
)

/**
 * A harness-made reference capture of a page's component, such as `Dialog-modal`: [name] is the capture name
 * (the screenshot is `<name>-<theme>@<n>x.png`), [heightDp] its fixed viewport height (null: measured).
 */
class GalleryVariant(val name: String, val heightDp: Int?, val content: @Composable () -> Unit)

/** Every gallery page, in sidebar order. */
object GalleryPages {
    val all: List<GalleryPage> = listOf(
        ButtonPage,
        org.boxtheta.ui.gallery.pages.KbdPage,
        org.boxtheta.ui.gallery.pages.BadgePage,
        org.boxtheta.ui.gallery.pages.StatusPillPage,
        org.boxtheta.ui.gallery.pages.TagPage,
        org.boxtheta.ui.gallery.pages.BracketPage,
        org.boxtheta.ui.gallery.pages.GaugePage,
        org.boxtheta.ui.gallery.pages.TextFieldPage,
        org.boxtheta.ui.gallery.pages.SelectPage,
        org.boxtheta.ui.gallery.pages.MenuPage,
        org.boxtheta.ui.gallery.pages.DialogPage,
        org.boxtheta.ui.gallery.pages.ReadoutPage,
        org.boxtheta.ui.gallery.pages.DataTablePage,
        org.boxtheta.ui.gallery.pages.TreeViewPage,
        org.boxtheta.ui.gallery.pages.LinkPage,
        org.boxtheta.ui.gallery.pages.BreadcrumbsPage,
        org.boxtheta.ui.gallery.pages.CardPage,
        org.boxtheta.ui.gallery.pages.EmptyStatePage,
        org.boxtheta.ui.gallery.pages.DescriptionListPage,
        org.boxtheta.ui.gallery.pages.SpinnerPage,
        org.boxtheta.ui.gallery.pages.LoaderPage,
        org.boxtheta.ui.gallery.pages.SkeletonPage,
        org.boxtheta.ui.gallery.pages.ProgressBarPage,
        org.boxtheta.ui.gallery.pages.DividerPage,
        org.boxtheta.ui.gallery.pages.AlertPage,
        org.boxtheta.ui.gallery.pages.SliderPage,
        org.boxtheta.ui.gallery.pages.IconButtonPage,
        org.boxtheta.ui.gallery.pages.SegmentedControlPage,
        org.boxtheta.ui.gallery.pages.TextareaPage,
        org.boxtheta.ui.gallery.pages.SearchFieldPage,
        org.boxtheta.ui.gallery.pages.NumberFieldPage,
        org.boxtheta.ui.gallery.pages.CheckboxPage,
        org.boxtheta.ui.gallery.pages.RadioGroupPage,
        org.boxtheta.ui.gallery.pages.SwitchPage,
        org.boxtheta.ui.gallery.pages.FieldsetPage,
        org.boxtheta.ui.gallery.pages.TooltipPage,
        org.boxtheta.ui.gallery.pages.ToastPage,
        org.boxtheta.ui.gallery.pages.DrawerPage,
        org.boxtheta.ui.gallery.pages.StepperPage,
        org.boxtheta.ui.gallery.pages.CodeBlockPage,
        org.boxtheta.ui.gallery.pages.RingGaugePage,
        org.boxtheta.ui.gallery.pages.SidebarPage,
        org.boxtheta.ui.gallery.pages.SplitPanePage,
        org.boxtheta.ui.gallery.pages.StatusBarPage,
        org.boxtheta.ui.gallery.pages.TabsPage,
        org.boxtheta.ui.gallery.pages.AccordionPage,
        org.boxtheta.ui.gallery.pages.ToolbarPage,
        org.boxtheta.ui.gallery.pages.PaginationPage,
        org.boxtheta.ui.gallery.pages.ComboboxPage,
        org.boxtheta.ui.gallery.pages.ContextMenuPage,
        org.boxtheta.ui.gallery.pages.PopoverPage,
        org.boxtheta.ui.gallery.pages.TerminalPage,
        // GraphEditor and JsonGraphEditor (src/graph/kotlin GraphPages.kt; empty in a build without the graph
        // module), then HexEditor and TableEditor (src/editors/kotlin EditorsPages.kt). The kiosk gallery (kiosk/)
        // compiles this file without the graph and editors modules and supplies empty lists instead.
        *graphPages.toTypedArray(),
        *editorsPages.toTypedArray(),
        org.boxtheta.ui.gallery.pages.OnScreenKeyboardPage,
        org.boxtheta.ui.gallery.pages.WindowPage,
        org.boxtheta.ui.gallery.pages.ResponsivePage,
        org.boxtheta.ui.gallery.pages.ScrollAreaPage,
    )

    /**
     * Pages of components this library adds that `design-system/` has no web preview for, so there is no
     * browser reference to compare with: either no `preview.html`, or one that only shows a picture of the
     * desktop render (the design system's Desktop cards: Window, OnScreenKeyboard, HexEditor, TableEditor,
     * GraphEditor). `screenshots` still renders them (reference section and states, both themes, 1x and 2x) but
     * leaves them out of `geometry.json`, so `tools/compare` neither compares them nor lists them as missing a
     * reference; GalleryPagesTest does not look for their `preview.html`; the gallery labels their first section
     * as having no browser reference. Keep this list short: a component that gains a web preview leaves it. The
     * graph pages (GraphEditor, JsonGraphEditor) are all on it, and only where the build has them.
     */
    val withoutBrowserReference: Set<String> =
        setOf("HexEditor", "TableEditor", "OnScreenKeyboard", "Window", "Responsive", "ScrollArea") + graphPages.map { it.name }

    fun hasBrowserReference(page: GalleryPage): Boolean = page.name !in withoutBrowserReference

    fun byName(name: String): GalleryPage? = all.firstOrNull { it.name == name }
}

/** The width the browser reference renders previews at (reference/capture.mjs `--width 1000`). */
const val REFERENCE_WIDTH_DP = 1000

/**
 * `.bt-row` (bundle.css): wrapping flex row, `gap: space-3`, items centred on each line, `padding: space-4`.
 * The root of most preview.html files.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BtRowLayout(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier.fillMaxWidth().padding(BtSpace.space4),
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space3),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space3),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { content() }
}

/** `.bt-stack` (bundle.css): a grid column with `gap: space-4` and `padding: space-4`. */
@Composable
fun BtStackLayout(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(BtSpace.space4), verticalArrangement = Arrangement.spacedBy(BtSpace.space4)) { content() }
}
