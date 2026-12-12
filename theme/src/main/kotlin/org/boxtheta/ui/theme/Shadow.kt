package org.boxtheta.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import kotlin.math.max
import kotlin.math.pow

/**
 * The corner radius CSS gives a box-shadow with [spread] around a box with corner radius [radius]
 * (CSS Backgrounds 3, "spread distance"): r + s, softened when r < s so sharp corners stay sharp.
 */
public fun cssSpreadRadius(radius: Float, spread: Float): Float = when {
    spread < 0f -> max(radius + spread, 0f)
    spread == 0f || radius >= spread -> radius + spread
    else -> radius + spread * (1f + (radius / spread - 1f).pow(3))
}

/**
 * Paints one hard (blur 0) outer CSS box-shadow layer: the box grown by its spread and moved by its offset,
 * minus the element's own border box (CSS never paints an outer shadow under the element).
 */
public fun DrawScope.drawCssHardShadow(layer: BtShadowLayer, radius: Dp) {
    val r = radius.toPx()
    val s = layer.spread.toPx()
    val dx = layer.offsetX.toPx()
    val dy = layer.offsetY.toPx()
    val outerR = cssSpreadRadius(r, s)
    val outer = RoundRect(-s + dx, -s + dy, size.width + s + dx, size.height + s + dy, CornerRadius(outerR))
    val inner = RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))
    val path = Path().apply {
        fillType = PathFillType.EvenOdd
        addRoundRect(outer)
        addRoundRect(inner)
    }
    drawPath(path, layer.color)
}

/**
 * CSS `box-shadow` with [layers] around a box with corner radius [radius], in CSS paint order (the first layer
 * on top). Hard layers (blur 0, e.g. the 1px ring of `shadow-overlay`) are painted exactly; blurred layers use
 * Compose's drop shadow. Inset layers are not supported (no token uses one).
 */
public fun Modifier.btBoxShadow(layers: List<BtShadowLayer>, radius: Dp): Modifier {
    require(layers.none { it.inset }) { "inset box-shadow layers are not supported" }
    var m = this
    // Modifiers earlier in the chain paint below later ones: add the last CSS layer first.
    for (layer in layers.asReversed()) {
        m = if (layer.blur.value == 0f) {
            m.drawBehind { drawCssHardShadow(layer, radius) }
        } else {
            m.dropShadow(
                RoundedCornerShape(radius),
                Shadow(radius = layer.blur, color = layer.color, spread = layer.spread, offset = DpOffset(layer.offsetX, layer.offsetY)),
            )
        }
    }
    return m
}

/**
 * `shadow-overlay` for floating layers. As in CSS, the blurred drop shadow is painted over the 1px ring,
 * so the ring's lower edge is darkened by it (the spike drew the ring on top, which left it crisp).
 */
@Composable
public fun Modifier.btOverlayShadow(radius: Dp = BtRadius.radiusMd): Modifier = btBoxShadow(Bt.shadows.shadowOverlay, radius)
