package com.tms.os.launcher.ui.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SpringCurveTest {

    /**
     * A page swipe recorded from iOS 27 (simulator, 60 fps): seconds since the finger lifted half a
     * page before the target, and the part of the page still to go.
     */
    private val recorded = listOf(
        0.024f to 0.4577f, 0.045f to 0.3184f, 0.061f to 0.2587f, 0.078f to 0.2066f, 0.095f to 0.1625f, 0.111f to 0.1260f,
        0.128f to 0.0962f, 0.145f to 0.0724f, 0.161f to 0.0531f, 0.178f to 0.0381f, 0.195f to 0.0265f, 0.211f to 0.0182f,
        0.228f to 0.0116f, 0.245f to 0.0066f, 0.261f to 0.0033f
    )

    @Test
    fun pageTurnFollowsTheRecordedOne() {
        val curve = SpringCurve(distance = 0.5f, velocity = 1500f / 402f, IosCurve.PAGE_STIFFNESS, IosCurve.PAGE_DAMPING)
        // The first picture after the release is uncertain by one frame; from the second on it must fit.
        for ((t, left) in recorded.drop(1)) {
            val ours = 0.5f - curve.at(t)
            assertTrue("at $t s: $ours instead of $left", abs(ours - left) < 0.045f)
        }
    }

    @Test
    fun springStartsWithTheFingersSpeedAndArrives() {
        val c = SpringCurve(1000f, 3000f, IosCurve.PAGE_STIFFNESS, IosCurve.PAGE_DAMPING)
        assertEquals(0f, c.at(0f), 0.001f)
        assertEquals(3000f, c.velocityAt(0.0005f), 150f) // the spring is already pulling
        assertEquals(1000f, c.at(1f), 0.5f)
    }

    @Test
    fun criticallyDampedNeverOvershoots() {
        val c = SpringCurve(-200f, 0f, 120f, 1f)
        var t = 0f
        while (t < 2f) { assertTrue(c.at(t) >= -200.01f); t += 0.01f }
        assertEquals(-200f, c.at(2f), 0.5f)
    }

    @Test
    fun aFlickDecidesTheDirectionHoweverShortTheWay() {
        assertEquals(2, pageAfterRelease(1.06f, 1200f, 900f, 5))
        assertEquals(1, pageAfterRelease(1.94f, -1200f, 900f, 5))
        assertEquals(1, pageAfterRelease(1.4f, 300f, 900f, 5))
        assertEquals(2, pageAfterRelease(1.6f, -300f, 900f, 5))
    }

    @Test
    fun thereIsNoPageBeyondTheEnds() {
        assertEquals(0, pageAfterRelease(0f, -5000f, 900f, 3))
        assertEquals(2, pageAfterRelease(2f, 5000f, 900f, 3))
        assertEquals(0, pageAfterRelease(0f, 5000f, 900f, 1))
    }

    @Test
    fun rubberBandGivesLessAndLessAndCanBeUndone() {
        // Half a screen of pulling moves iOS' content by about a fifth of the screen.
        assertEquals(0.2157f, rubberBand(0.5f, 1f), 0.001f)
        assertTrue(rubberBand(10f, 1f) < 1f)
        for (pull in listOf(-900f, -20f, 0f, 35f, 640f)) assertEquals(pull, rubberBandPull(rubberBand(pull, 1080f), 1080f), 0.5f)
    }
}
