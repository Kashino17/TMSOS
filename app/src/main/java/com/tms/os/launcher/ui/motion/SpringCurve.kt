package com.tms.os.launcher.ui.motion

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The motion constants of SpringBoard, read off iOS 27 frame by frame (simulator recordings
 * at 60 fps plus Apple's own slow-motion mode, fitted to a damped spring; fit error ≤ 1.4 %).
 */
object IosCurve {
    /** A page settling after the finger lifts, and the rubber band at the first / last page. */
    const val PAGE_STIFFNESS = 310f
    const val PAGE_DAMPING = 0.89f

    /** Spotlight: field, keyboard, headings and cards all ride this one spring. */
    const val SPOTLIGHT_STIFFNESS = 200f
    const val SPOTLIGHT_DAMPING = 0.845f

    /** Lists: share of the speed that is left after one second of free rolling is e^-2. */
    const val ROLL_PER_SECOND = 2.0f

    /** Home button: the pages run back to the first one, fast at once, with a long soft end. */
    const val HOME_RUN_PER_SECOND = 9.7f

    /** UIScrollView's rubber band: how much of the finger's way the content still follows. */
    const val RUBBER = 0.55f
}

/**
 * A damped spring from 0 to [distance], starting with [velocity] (units per second), in
 * closed form: any moment can be asked for, so nothing depends on the frame rate.
 */
class SpringCurve(
    private val distance: Float,
    private val velocity: Float,
    stiffness: Float,
    private val damping: Float
) {
    private val w = sqrt(stiffness)
    private val wd = w * sqrt((1f - damping * damping).coerceAtLeast(0f))

    fun at(t: Float): Float {
        if (t <= 0f) return 0f
        val x0 = -distance
        val x = if (wd > 0.01f) {
            exp(-damping * w * t) * (x0 * cos(wd * t) + (velocity + damping * w * x0) / wd * sin(wd * t))
        } else {
            exp(-w * t) * (x0 + (velocity + w * x0) * t)
        }
        return x + distance
    }

    fun velocityAt(t: Float): Float = (at(t + 0.0005f) - at((t - 0.0005f).coerceAtLeast(0f))) / if (t < 0.0005f) (t + 0.0005f) else 0.001f
}

/**
 * The page a released swipe goes to. [pos] is the position in pages, [velocity] in px/s
 * (positive = towards later pages). As on iOS the direction of a flick decides, however
 * short the way was; only a finger that has practically stopped leaves it to the nearest page.
 */
fun pageAfterRelease(pos: Float, velocity: Float, flickVelocity: Float, pageCount: Int): Int {
    val last = (pageCount - 1).coerceAtLeast(0)
    val nearest = pos.roundToInt()
    // Resting on a page (nothing dragged yet): a flick still means the neighbour.
    val onPage = abs(pos - nearest) < 0.002f
    val target = when {
        velocity > flickVelocity -> if (onPage) nearest + 1 else ceil(pos).toInt()
        velocity < -flickVelocity -> if (onPage) nearest - 1 else floor(pos).toInt()
        else -> nearest
    }
    return target.coerceIn(0, last)
}

/** How far content has moved when the finger is [pull] px past the edge of a [size] px view. */
fun rubberBand(pull: Float, size: Float): Float {
    if (size <= 0f) return 0f
    val d = abs(pull)
    val shown = (1f - 1f / (d * IosCurve.RUBBER / size + 1f)) * size
    return if (pull < 0f) -shown else shown
}

/** The inverse of [rubberBand]: the pull that shows [offset]. */
fun rubberBandPull(offset: Float, size: Float): Float {
    if (size <= 0f) return 0f
    val o = abs(offset).coerceAtMost(size * 0.98f)
    val pull = (1f / (1f - o / size) - 1f) * size / IosCurve.RUBBER
    return if (offset < 0f) -pull else pull
}
