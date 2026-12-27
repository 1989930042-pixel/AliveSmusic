package btm.m.auraplayer.auramix

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class OfflineStemSeparatorTest {
    private fun makeBuffer(frames: Int): AuraMixHeadBuffer {
        val b = AuraMixHeadBuffer(44100, 2, frames)
        val bytes = ByteBuffer.allocateDirect(frames * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val v = (i % 200).toShort()
            bytes.putShort(v); bytes.putShort((v + 1).toShort())
        }
        bytes.flip(); b.append(bytes); b.markClosed()
        return b
    }

    @Test fun streamingLatencyAndLeadingPadAreCompensated() {
        val frames = 44100
        val src = makeBuffer(frames)
        var pending: FloatArray? = null
        var firstCall = true
        // Fake engine with the exact MssEngine contract: first call returns zeros, call k
        // returns the input chunk of call k-1.
        val out = OfflineStemSeparator.extractAligned(src, frames) { chunk, _ ->
            val ret = if (firstCall) FloatArray(chunk.size) else pending!!
            firstCall = false
            pending = chunk.copyOf()
            ret
        }
        assertNotNull(out)
        out!!
        assertEquals(frames, out.frames)
        for (pos in intArrayOf(0, 1, 4095, 4096, 12345, frames - 1)) {
            for (c in 0..1) {
                assertEquals(src.rawSample(pos, c), out.rawSample(pos, c), 0.001)
            }
        }
    }
}
