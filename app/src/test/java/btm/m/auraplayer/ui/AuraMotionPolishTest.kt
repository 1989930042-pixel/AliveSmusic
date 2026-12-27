package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraMotionPolishTest {
    @Test
    fun smoothstepMaskStopsCoversRangeMonotonically() {
        val stops = smoothstepMaskStops(start = .54f, end = 1f, startAlpha = 1f, endAlpha = .4f)
        assertEquals(0f, stops.first().first, 0f)
        assertEquals(1f, stops.last().first, 0f)
        for (i in 1 until stops.size) {
            assertTrue(stops[i].first >= stops[i - 1].first)
        }
        assertEquals(1f, stops.first().second.alpha, .001f)
        assertEquals(.4f, stops.last().second.alpha, .001f)
        assertTrue(stops.size >= 13)
    }

    @Test
    fun scaledTweenHonorsDelayAndReducedMotion() {
        val previous = AuraMotion.reduced
        try {
            AuraMotion.setReducedMotion(false)
            val normal = AuraMotion.scaledTween<Float>(280, delayMillis = 120)
            assertEquals(280, normal.durationMillis)
            AuraMotion.setReducedMotion(true)
            val reduced = AuraMotion.scaledTween<Float>(280, delayMillis = 120)
            assertEquals(0, reduced.durationMillis)
        } finally {
            AuraMotion.setReducedMotion(previous)
        }
    }
}
