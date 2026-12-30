package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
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
    fun blurRadiusQuantizesToEightLevelsAndReusesEffectCache() {
        assertEquals(0f, quantizeAuraBlurRadius(0.3f), 0f)
        assertEquals(0f, quantizeAuraBlurRadius(Float.NaN), 0f)
        assertEquals(1f, quantizeAuraBlurRadius(0.7f), 0f)
        assertEquals(4f, quantizeAuraBlurRadius(3.4f), 0f)
        assertEquals(8f, quantizeAuraBlurRadius(6f), 0f)
        assertEquals(16f, quantizeAuraBlurRadius(14f), 0f)
        assertEquals(128f, quantizeAuraBlurRadius(200f), 0f)
        val levels = mutableSetOf<Float>()
        var radius = 0.6f
        while (radius <= 200f) {
            levels += quantizeAuraBlurRadius(radius)
            radius *= 1.07f
        }
        assertEquals(8, levels.size)
        val first = sharedBlurEffect(6f)
        assertSame(first, sharedBlurEffect(6.4f))
        assertSame(first, sharedBlurEffect(5.7f))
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
