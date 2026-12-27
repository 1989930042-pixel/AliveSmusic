package btm.m.auraplayer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraTopBlurBandTest {
    @Test
    fun bandCoversStatusBarAndOneButtonRow() {
        assertEquals(56.dp, AuraTopBarRowHeight)
        assertEquals(80.dp, auraTopBlurBandHeight(statusTop = 24.dp))
    }

    @Test
    fun bandGradientFadesMonotonicallyToTransparent() {
        val tint = Color.White.copy(alpha = 0.2f)
        val stops = auraTopBlurGradient(tint)
        assertEquals(0f, stops.first().first)
        assertEquals(1f, stops.last().first)
        assertEquals(tint.alpha, stops.first().second.alpha, 0.0001f)
        assertEquals(0f, stops.last().second.alpha, 0.0001f)
        for (i in 1 until stops.size) {
            assertTrue(stops[i].first > stops[i - 1].first)
            assertTrue(stops[i].second.alpha <= stops[i - 1].second.alpha + 0.0001f)
        }
    }
}
