package com.tms.os.launcher.ui.motion

import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Blurs everything below by [sigma] px (standard deviation), read while drawing. The blur works on
 * a quarter-size copy - 16x fewer pixels than blurring the full picture in every frame - and
 * the copy covers the sharp content within the first few px, where the two look alike.
 */
fun Modifier.growingBlur(sigma: Density.() -> Float): Modifier =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) this else then(GrowingBlurElement(sigma))

private const val SHRINK = 4f

private data class GrowingBlurElement(val sigma: Density.() -> Float) : ModifierNodeElement<GrowingBlurNode>() {
    override fun create() = GrowingBlurNode(sigma)
    override fun update(node: GrowingBlurNode) { node.sigma = sigma }
    override fun InspectorInfo.inspectableProperties() { name = "growingBlur" }
}

private class GrowingBlurNode(var sigma: Density.() -> Float) : Modifier.Node(), DrawModifierNode {
    private var sharp: GraphicsLayer? = null
    private var small: GraphicsLayer? = null

    override fun onAttach() {
        sharp = requireGraphicsContext().createGraphicsLayer()
        small = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        sharp?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        small?.let { requireGraphicsContext().releaseGraphicsLayer(it) }
        sharp = null; small = null
    }

    override fun ContentDrawScope.draw() {
        val s = sigma()
        val content = sharp
        val copy = small
        if (s < 0.5f || content == null || copy == null || size.width < 1f || size.height < 1f) { drawContent(); return }
        content.record { this@draw.drawContent() }
        val cover = (s / 2.5.dp.toPx()).coerceIn(0f, 1f)
        if (cover < 1f) drawLayer(content)
        // Android takes a radius; the measured values are standard deviations.
        val r = ((s / SHRINK - 0.5f) / 0.57735f).coerceAtLeast(0.5f)
        copy.renderEffect = BlurEffect(r, r, TileMode.Decal)
        copy.alpha = cover
        copy.record(size = IntSize((size.width / SHRINK).roundToInt().coerceAtLeast(1), (size.height / SHRINK).roundToInt().coerceAtLeast(1))) {
            scale(1f / SHRINK, 1f / SHRINK, pivot = Offset.Zero) { drawLayer(content) }
        }
        scale(SHRINK, SHRINK, pivot = Offset.Zero) { drawLayer(copy) }
    }
}
