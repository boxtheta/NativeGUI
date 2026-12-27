package org.boxtheta.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.boxtheta.ui.components.primitives.btFocusRing
import org.boxtheta.ui.components.primitives.btProbe
import org.boxtheta.ui.theme.Bt
import org.boxtheta.ui.theme.BtRadius
import org.boxtheta.ui.theme.BtSpace
import org.boxtheta.ui.theme.LocalBtContentColor

/** Breadcrumbs values bundle.css and bundle.js set without a token. */
internal object BreadcrumbsSpec {
    /** `.bt-crumbs ol { font-family: var(--font-mono); font-size: 12px }`; `line-height: normal` (16px). */
    val FontSize = 12.sp

    /** `.bt-crumbs a:hover { text-decoration: underline }`: thickness `auto`, which Chrome draws 1px for this font. */
    val UnderlineHover = 1.dp

    /** bundle.js: `h('span', { className: 'bt-crumb-sep', 'aria-hidden': 'true' }, '/')`. */
    const val SEPARATOR = "/"

    /** bundle.js: `nav aria-label="Breadcrumb"`. */
    val NAV_LABEL: String get() = Texts.navigation.breadcrumbs.label

    /** What `aria-current="page"` is announced as. */
    val CURRENT: String get() = Texts.navigation.currentPage
}

/**
 * One breadcrumb: [label], and the page it links to ([href], opened through `LocalUriHandler`, or [onClick],
 * which wins). [interactionSource] receives the link's hover and focus (galleries force states through it).
 */
@Immutable
public data class BreadcrumbItem(
    val label: String,
    val href: String? = null,
    val onClick: (() -> Unit)? = null,
    val interactionSource: MutableInteractionSource? = null,
)

/**
 * Where a page sits in the hierarchy, as a "Breadcrumb" navigation landmark: [items] from the top, the last one
 * the current page (`ink`, not a link, announced as the current page). Every other item is a link and a Tab stop,
 * in order; an item with neither href nor onClick is an anchor without href (not focusable). Mono 12px, `/`
 * separators in `ink-faint`; links in `ink-muted`, `ink` and underlined on hover. Use on pages two or more
 * levels deep, never as the only navigation.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
public fun Breadcrumbs(items: List<BreadcrumbItem>, modifier: Modifier = Modifier) {
    val base = Bt.type.code.merge(TextStyle(fontSize = BreadcrumbsSpec.FontSize))
    val style = base.copy(lineHeight = rememberCssNormalLineHeight(base))
    FlowRow(
        modifier
            .btProbe("bt-crumbs")
            .semantics {
                contentDescription = BreadcrumbsSpec.NAV_LABEL
                isTraversalGroup = true
            },
        // `.bt-crumbs ol { display: flex; flex-wrap: wrap; align-items: center; gap: var(--space-2) }`
        horizontalArrangement = Arrangement.spacedBy(BtSpace.space2),
        verticalArrangement = Arrangement.spacedBy(BtSpace.space2),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        items.forEachIndexed { i, item ->
            key(i) {
                val last = i == items.lastIndex
                // `.bt-crumbs li { display: inline-flex; gap: var(--space-2); align-items: center }`
                Row(horizontalArrangement = Arrangement.spacedBy(BtSpace.space2), verticalAlignment = Alignment.CenterVertically) {
                    if (last) {
                        CompositionLocalProvider(LocalBtContentColor provides Bt.colors.ink) {
                            BtUnderlinedText(
                                item.label,
                                style,
                                underline = null,
                                modifier = Modifier.semantics { stateDescription = BreadcrumbsSpec.CURRENT },
                            )
                        }
                    } else {
                        Crumb(item, style)
                        CompositionLocalProvider(LocalBtContentColor provides Bt.colors.inkFaint) {
                            BtUnderlinedText(
                                BreadcrumbsSpec.SEPARATOR,
                                style,
                                underline = null,
                                modifier = Modifier.btProbe("bt-crumb-sep").clearAndSetSemantics { },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** `.bt-crumbs a`: `ink-muted`, no underline; on hover `ink` and underlined 3px below the baseline. */
@Composable
private fun Crumb(item: BreadcrumbItem, style: TextStyle) {
    val source = item.interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val hot = hovered // `a:hover` matches an anchor without href too
    val fg = if (hot) Bt.colors.ink else Bt.colors.inkMuted
    CompositionLocalProvider(LocalBtContentColor provides fg) {
        BtUnderlinedText(
            item.label,
            style,
            underline = if (hot) BtUnderline(fg, BreadcrumbsSpec.UnderlineHover) else null,
            modifier = Modifier
                .btFocusRing(source, radius = BtRadius.radius0)
                .btLinkBehavior(item.href, item.onClick, source),
        )
    }
}
