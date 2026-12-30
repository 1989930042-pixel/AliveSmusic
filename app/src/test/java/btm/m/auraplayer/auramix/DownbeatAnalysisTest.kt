package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

class DownbeatAnalysisTest {
    @Test fun downbeatPhasePicksLoudestLowFrequencyBeat() {
        val sr = 16000
        val beatMs = 500.0
        val frames = sr * 4
        val buffer = AuraMixHeadBuffer(sr, 1, frames)
        val data = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
        // 每拍短促低频脉冲；每 4 拍的第 3 拍（offset=1000ms）最响。
        val phaseOffsetMs = 1000.0
        for (i in 0 until frames) {
            val tMs = i * 1000.0 / sr
            var v = 0.0
            for (k in 0 until 8) {
                val center = phaseOffsetMs + k * beatMs
                if (abs(tMs - center) < 55.0) {
                    val amp = if (k % 4 == 0) 0.75 else 0.18
                    v += amp * kotlin.math.sin(2.0 * Math.PI * 60.0 * tMs / 1000.0)
                }
            }
            data.putShort((v.coerceIn(-1.0, 1.0) * 30000).toInt().toShort())
        }
        data.flip()
        buffer.append(data)
        val offset = MixBridgeAnalysis.downbeatOffsetMs(buffer, 0, frames, 1, beatMs, 0.0)
        val expected = phaseOffsetMs % (beatMs * 4)
        assertTrue("offset=$offset expected=$expected", abs(offset - expected) < 1.0)
    }

}
