package com.tms.os.launcher.ui.motion

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.TargetedFlingBehavior
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign

/** The measured springs as Compose specs. */
object IosSpring {
    fun page(): SpringSpec<Float> = spring(IosCurve.PAGE_DAMPING, IosCurve.PAGE_STIFFNESS)
    fun spotlight(): SpringSpec<Float> = spring(IosCurve.SPOTLIGHT_DAMPING, IosCurve.SPOTLIGHT_STIFFNESS, 0.0005f)
}

/** Home button: all pages run back to the first one. */
val IosHomeRun = tween<Float>(620, easing = Easing { x ->
    val k = IosCurve.HOME_RUN_PER_SECOND * 0.62f
    (1f - exp(-k * x)) / (1f - exp(-k))
})

/**
 * Motion that continues a finger's movement must already have moved in the first frame after the
 * release; starting at zero would hold the content still for one frame - a visible hitch.
 */
private const val HEAD_START_NANOS = 8_333_333L

/** Runs [frame] with the seconds since the start once per display frame until it returns false. */
private suspend inline fun everyFrame(crossinline frame: (Float) -> Boolean) {
    var start = 0L
    var running = true
    while (running) withFrameNanos { now ->
        if (start == 0L) start = now - HEAD_START_NANOS
        running = frame((now - start) / 1_000_000_000f)
    }
}

/* ------------------------------------------------------------------ pages -- */

/** SpringBoard's page turning: the flick's direction decides, one spring, a dead stop on the page. */
@Composable
fun rememberIosPagerFling(state: PagerState): TargetedFlingBehavior {
    val density = LocalDensity.current
    return remember(state, density) { IosPagerFling(state, with(density) { 350.dp.toPx() }) }
}

private class IosPagerFling(private val state: PagerState, private val flickPx: Float) : TargetedFlingBehavior {
    override suspend fun ScrollScope.performFling(initialVelocity: Float, onRemainingDistanceUpdated: (Float) -> Unit): Float {
        val info = state.layoutInfo
        val page = (info.pageSize + info.pageSpacing).toFloat()
        if (page <= 0f) return initialVelocity
        val pos = state.currentPage + state.currentPageOffsetFraction
        val distance = (pageAfterRelease(pos, initialVelocity, flickPx, state.pageCount) - pos) * page
        // Nowhere to go (first / last page): the speed is left for the rubber band.
        if (abs(distance) < 0.5f) return initialVelocity
        onRemainingDistanceUpdated(distance)
        val curve = SpringCurve(distance, initialVelocity, IosCurve.PAGE_STIFFNESS, IosCurve.PAGE_DAMPING)
        var at = 0f
        everyFrame { t ->
            val x = curve.at(t)
            val arrived = abs(distance - x) < 0.5f || (distance - x).sign != distance.sign
            val next = if (arrived) distance else x
            scrollBy(next - at)
            at = next
            onRemainingDistanceUpdated(distance - at)
            !arrived
        }
        return 0f
    }
}

/* ------------------------------------------------------------------ lists -- */

/** UIScrollView's free rolling: speed falls by the same share every millisecond (0.998). */
@Composable
fun rememberIosFling(): FlingBehavior = remember { IosFling() }

private class IosFling : FlingBehavior {
    // Compose's exponential decay runs with e^(-4.2 t) at friction 1.
    private val roll: DecayAnimationSpec<Float> = exponentialDecay(IosCurve.ROLL_PER_SECOND / 4.2f, 12f)

    override suspend fun ScrollScope.performFling(initialVelocity: Float): Float {
        if (abs(initialVelocity) < 20f) return 0f
        var left = initialVelocity
        var at = 0f
        AnimationState(0f, initialVelocity).animateDecay(roll) {
            val delta = value - at
            val used = scrollBy(delta)
            at = value
            left = velocity
            // The end of the list: the remaining speed goes into the rubber band.
            if (abs(delta - used) > 0.5f) cancelAnimation() else if (!isRunning) left = 0f
        }
        return left
    }
}

/* ------------------------------------------------------------- rubber band -- */

/** Gives every scrolling surface below it iOS' rubber band instead of a hard stop. */
object IosRubberBandFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IosRubberBand(paged = false)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x105
}

/** The rubber band for pages (same spring as a page turn). */
object IosPageRubberBandFactory : OverscrollFactory {
    override fun createOverscrollEffect(): OverscrollEffect = IosRubberBand(paged = true)
    override fun equals(other: Any?) = other === this
    override fun hashCode() = 0x106
}

class IosRubberBand(paged: Boolean) : OverscrollEffect {
    private val x = mutableFloatStateOf(0f)
    private val y = mutableFloatStateOf(0f)
    private var size = Size.Zero
    /** Every touch and every new bounce ends the bounce that is still running. */
    private var run = 0

    private val stiffness = if (paged) IosCurve.PAGE_STIFFNESS else LIST_STIFFNESS
    private val damping = if (paged) IosCurve.PAGE_DAMPING else 1f

    override val isInProgress: Boolean get() = x.floatValue != 0f || y.floatValue != 0f

    override fun applyToScroll(delta: Offset, source: NestedScrollSource, performScroll: (Offset) -> Offset): Offset {
        if (source == NestedScrollSource.UserInput) run++
        val back = Offset(giveBack(x, delta.x, size.width), giveBack(y, delta.y, size.height))
        val wanted = delta - back
        val used = performScroll(wanted)
        if (source != NestedScrollSource.UserInput) return back + used
        val rest = wanted - used
        stretch(x, rest.x, size.width)
        stretch(y, rest.y, size.height)
        return delta
    }

    /** Moving back towards the content first releases the band; returns what that used up. */
    private fun giveBack(shown: androidx.compose.runtime.MutableFloatState, delta: Float, side: Float): Float {
        val o = shown.floatValue
        if (o == 0f || delta == 0f || o.sign == delta.sign) return 0f
        val pull = rubberBandPull(o, side)
        val next = pull + delta
        return if (next.sign != pull.sign) { shown.floatValue = 0f; -pull } else { shown.floatValue = rubberBand(next, side); delta }
    }

    private fun stretch(shown: androidx.compose.runtime.MutableFloatState, rest: Float, side: Float) {
        if (abs(rest) < 0.01f || side <= 0f) return
        shown.floatValue = rubberBand(rubberBandPull(shown.floatValue, side) + rest, side)
    }

    override suspend fun applyToFling(velocity: Velocity, performFling: suspend (Velocity) -> Velocity) {
        if (!isInProgress) {
            val rest = velocity - performFling(velocity)
            if (abs(rest.x) > 60f) bounce(x, rest.x) else if (abs(rest.y) > 60f) bounce(y, rest.y)
            return
        }
        val horizontal = x.floatValue != 0f
        val shown = if (horizontal) x else y
        val side = if (horizontal) size.width else size.height
        val v = if (horizontal) velocity.x else velocity.y
        val inward = v.sign != shown.floatValue.sign && abs(v) > 300f
        coroutineScope {
            // Flicked back into the content: it rolls on while the band lets go.
            launch { performFling(if (inward) velocity else Velocity.Zero) }
            bounce(shown, if (inward) 0f else v * slope(shown.floatValue, side))
        }
    }

    /** How much of the finger's speed the stretched band still shows. */
    private fun slope(offset: Float, side: Float): Float {
        if (side <= 0f) return 0f
        val u = abs(rubberBandPull(offset, side)) * IosCurve.RUBBER / side + 1f
        return IosCurve.RUBBER / (u * u)
    }

    private suspend fun bounce(shown: androidx.compose.runtime.MutableFloatState, velocity: Float) {
        val mine = ++run
        val from = shown.floatValue
        val curve = SpringCurve(-from, velocity, stiffness, damping)
        val side = if (from != 0f) from.sign else velocity.sign
        everyFrame { t ->
            if (run != mine) return@everyFrame false
            val now = from + curve.at(t)
            val home = now.sign != side || (abs(now) < 0.5f && abs(curve.velocityAt(t)) < 30f)
            shown.floatValue = if (home) 0f else now
            !home
        }
    }

    override val node: DelegatableNode = object : Modifier.Node(), LayoutModifierNode {
        override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
            val p = measurable.measure(constraints)
            size = Size(p.width.toFloat(), p.height.toFloat())
            // Only the layer moves: nothing is measured, placed or drawn again.
            return layout(p.width, p.height) {
                p.placeWithLayer(0, 0) { translationX = x.floatValue; translationY = y.floatValue }
            }
        }
    }

    private companion object {
        /** A list's bounce: critically damped and softer than a page. */
        const val LIST_STIFFNESS = 120f
    }
}
