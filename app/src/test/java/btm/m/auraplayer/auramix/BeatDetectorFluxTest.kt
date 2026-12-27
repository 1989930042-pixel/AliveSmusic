package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class BeatDetectorFluxTest {
    @Test fun steadyBassWithHighBandPulseStillFindsTempo() {
        val sr = 44100
        val seconds = 8.0
        val total = (sr * seconds).toInt()
        val samples = FloatArray(total)
        var seed = 12345
        fun nextNoise(): Float {
            seed = seed * 1103515245 + 12345
            return ((seed ushr 16) and 0x7fff) / 16384f - 1f
        }
        val beatPeriod = 0.5 // 120 BPM
        for (i in 0 until total) {
            val t = i.toDouble() / sr
            val bass = 0.45 * sin(2.0 * PI * 80.0 * t)
            val bed = 0.015 * nextNoise()
            val phase = t % beatPeriod
            val pulse = if (phase < 0.035) 0.10 * nextNoise() else 0.0
            samples[i] = (bass + bed + pulse).toFloat()
        }
        val detector = BeatDetector(sr, 1)
        detector.acceptInterleaved(samples, total)
        val beat = detector.finish(0L)
        assertTrue("expected reliable tempo, got ${beat.bpm} conf=${beat.confidence}", beat.bpm > 0.0)
        assertTrue("bpm=${beat.bpm} conf=${beat.confidence}", beat.bpm in 112.0..128.0)
        assertTrue("confidence=${beat.confidence}", beat.confidence >= 0.20)
    }

    @Test fun silenceReturnsNoTempo() {
        val detector = BeatDetector(44100, 1)
        detector.acceptInterleaved(FloatArray(44100 * 3), 44100 * 3)
        val beat = detector.finish(0L)
        assertEquals(0.0, beat.bpm, 1e-9)
        assertEquals(-1L, beat.firstBeatMs)
    }
}
