package org.boxtheta.ui.gallery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import org.boxtheta.ui.gallery.pages.ButtonPage
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.BtThemeValues
import org.boxtheta.ui.theme.LocalBt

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
 * (the screenshot is `<name>-<theme>@<n>x.png`), [heightDp] its fixed viewport height (null: measured). Or, with
 * [browserReference] false, a window of its own size ([widthDp]) that the browser reference has nothing for, such as
 * `Tooltip-narrow`: rendered like the others and left out of `geometry.json`.
 */
class GalleryVariant(
    val name: String,
    val heightDp: Int?,
    val widthDp: Int = REFERENCE_WIDTH_DP,
    val browserReference: Boolean = true,
    val content: @Composable () -> Unit,
)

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
        org.boxtheta.ui.gallery.pages.MatrixSpinnerPage,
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
        // GraphEditor and JsonGraphEditor (src/graph/kotlin GraphPages.kt), then HexEditor and TableEditor
        // (src/editors/kotlin EditorsPages.kt), then the charts (src/charts/kotlin ChartsPages.kt). The kiosk gallery
        // (kiosk/) compiles this file without the graph, editors and charts modules and supplies empty lists instead.
        *graphPages.toTypedArray(),
        *editorsPages.toTypedArray(),
        *chartsPages.toTypedArray(),
        org.boxtheta.ui.gallery.pages.OnScreenKeyboardPage,
        org.boxtheta.ui.gallery.pages.WindowPage,
        // Dock (src/multiwindow/kotlin MultiWindowPages.kt): its floating windows are windows of their own. The kiosk
        // gallery (kiosk/), one window, supplies an empty list instead.
        *multiWindowPages.toTypedArray(),
        org.boxtheta.ui.gallery.pages.ResponsivePage,
        org.boxtheta.ui.gallery.pages.ScrollAreaPage,
        org.boxtheta.ui.gallery.pages.ListViewPage,
        org.boxtheta.ui.gallery.pages.RightToLeftPage,
    )

    /**
     * Pages of components this library adds that `design-system/` has no web preview for, so there is no
     * browser reference to compare with: either no `preview.html`, or one that only shows a picture of the
     * desktop render (the design system's Desktop cards: Window, OnScreenKeyboard, HexEditor, TableEditor,
     * GraphEditor). `screenshots` still renders them (reference section and states, both themes, 1x and 2x) but
     * leaves them out of `geometry.json`, so `tools/compare` neither compares them nor lists them as missing a
     * reference; GalleryPagesTest does not look for their `preview.html`; the gallery labels their first section
     * as having no browser reference. Keep this list short: a component that gains a web preview leaves it. The
     * graph pages (GraphEditor, JsonGraphEditor), the charts pages and the multi-window pages (Dock) are all on it (the
     * kiosk gallery has none).
     */
    val withoutBrowserReference: Set<String> =
        setOf("HexEditor", "TableEditor", "OnScreenKeyboard", "Window", "Responsive", "ScrollArea", "ListView", "RightToLeft") + graphPages.map { it.name } +
            chartsPages.map { it.name } + multiWindowPages.map { it.name }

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

/**
 * [content] with the reduced-motion preference on, in the theme around it. A page uses this and not a `BtTheme` of its
 * own, which would undo what a test sets in the theme (RightToLeftTest renders the pages without the ink of their
 * text).
 */
@Composable
fun ReducedMotion(content: @Composable () -> Unit) {
    val bt = LocalBt.current
    CompositionLocalProvider(LocalBt provides BtThemeValues(bt.colors, bt.shadows, bt.type, reducedMotion = true), content = content)
}

/**
 * [content] as in a right-to-left layout. When the page itself is laid out right to left, as RightToLeftTest does with
 * every page, it is laid out left to right, so that the page is the mirror image of itself with such a section too.
 */
@Composable
fun RightToLeft(content: @Composable () -> Unit) {
    val other = if (LocalLayoutDirection.current == LayoutDirection.Ltr) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides other, content = content)
}
