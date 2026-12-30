package btm.m.auraplayer.ui

import btm.m.auraplayer.audio.EqBand
import org.junit.Assert.assertEquals
import org.junit.Test

class TenBandEqTest {
    @Test
    fun emptyConfigExpandsToStandardTenBandsAtZeroGain() {
        val bands = buildTenBandEqBands(emptyList())
        assertEquals(TEN_BAND_EQ_FREQS.toList(), bands.map { it.frequency })
        assertEquals(10, bands.size)
        assertEquals(listOf(0.0), bands.map { it.gainDb }.distinct())
    }

    @Test
    fun existingNearbyGainIsPreservedAndOutOfRangeGainClamped() {
        val source = listOf(
            EqBand(1000.0, 3.5),
            EqBand(8100.0, -2.0),
            EqBand(31.0, 9.0),
        )
        val bands = buildTenBandEqBands(source)
        assertEquals(10, bands.size)
        assertEquals(3.5, bands.first { it.frequency == 1000.0 }.gainDb, 0.0)
        assertEquals(-2.0, bands.first { it.frequency == 8000.0 }.gainDb, 0.0)
        assertEquals(6.0, bands.first { it.frequency == 31.0 }.gainDb, 0.0)
        assertEquals(0.0, bands.first { it.frequency == 16000.0 }.gainDb, 0.0)
    }

    @Test
    fun tenBandExpansionIsStableWhenAlreadyTenBands() {
        val once = buildTenBandEqBands(listOf(EqBand(125.0, 1.5), EqBand(4000.0, -1.0)))
        val twice = buildTenBandEqBands(once)
        assertEquals(once.map { it.frequency to it.gainDb }, twice.map { it.frequency to it.gainDb })
    }
}
