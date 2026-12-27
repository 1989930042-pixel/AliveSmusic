package btm.m.auraplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class StreamHeaderProbeTest {
    private fun putAscii(dst: ByteArray, offset: Int, text: String) {
        for (i in text.indices) dst[offset + i] = text[i].code.toByte()
    }

    @Test fun parsesFlacStreamInfo() {
        val sr = 44100
        val totalSamples = 441000L
        val bytes = ByteArray(42)
        putAscii(bytes, 0, "fLaC")
        bytes[4] = 0x80.toByte()
        bytes[5] = 0
        bytes[6] = 0
        bytes[7] = 34
        val d = 8
        bytes[d + 10] = ((sr ushr 12) and 0xFF).toByte()
        bytes[d + 11] = ((sr ushr 4) and 0xFF).toByte()
        val b12 = ((sr and 0xF) shl 4) or (((2 - 1) and 7) shl 1) or (((24 - 1) ushr 4) and 1)
        bytes[d + 12] = b12.toByte()
        bytes[d + 13] = ((((24 - 1) and 0xF) shl 4) or ((totalSamples ushr 32).toInt() and 0xF)).toByte()
        bytes[d + 14] = ((totalSamples ushr 24) and 0xFF).toByte()
        bytes[d + 15] = ((totalSamples ushr 16) and 0xFF).toByte()
        bytes[d + 16] = ((totalSamples ushr 8) and 0xFF).toByte()
        bytes[d + 17] = (totalSamples and 0xFF).toByte()
        val header = StreamHeaderProbe.parse(bytes, 5_000_000L)
        assertNotNull(header)
        assertEquals("FLAC", header!!.codec)
        assertEquals(44100, header.sampleRate)
        assertEquals(24, header.bits)
        assertEquals(4000, header.bitrate)
    }

    @Test fun parsesMp3FrameHeader() {
        val frameSize = 144 * 128000 / 44100
        val bytes = ByteArray(frameSize + 8)
        val header = byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x00)
        header.copyInto(bytes, 0)
        header.copyInto(bytes, frameSize)
        val parsed = StreamHeaderProbe.parse(bytes)
        assertNotNull(parsed)
        assertEquals("MP3", parsed!!.codec)
        assertEquals(128000, parsed.bitrate)
        assertEquals(44100, parsed.sampleRate)
        assertEquals(16, parsed.bits)
    }

    @Test fun parsesMp4AudioSampleEntry() {
        val bytes = ByteArray(160)
        bytes[3] = 24
        putAscii(bytes, 4, "ftyp")
        putAscii(bytes, 8, "M4A ")
        val p = 60
        bytes[p - 4] = 0
        bytes[p - 3] = 0
        bytes[p - 2] = 0
        bytes[p - 1] = 36
        putAscii(bytes, p, "mp4a")
        bytes[p + 20] = 0
        bytes[p + 21] = 2
        bytes[p + 22] = 0
        bytes[p + 23] = 16
        val sr = 44100
        bytes[p + 28] = ((sr ushr 8) and 0xFF).toByte()
        bytes[p + 29] = (sr and 0xFF).toByte()
        val parsed = StreamHeaderProbe.parse(bytes)
        assertNotNull(parsed)
        assertEquals("AAC", parsed!!.codec)
        assertEquals(44100, parsed.sampleRate)
        assertEquals(0, parsed.bits)
    }

    @Test fun skipsProbeOnlyWhenTechnicalMetadataIsCompleteAndNotTrial() {
        assertEquals(false, StreamHeaderProbe.isMetadataComplete(null))
        assertEquals(false, StreamHeaderProbe.isMetadataComplete(StreamInfo("standard", "", 0, 0)))
        assertEquals(false, StreamHeaderProbe.isMetadataComplete(StreamInfo("standard", "AAC", 128, 0)))
        assertEquals(false, StreamHeaderProbe.isMetadataComplete(StreamInfo("standard", "AAC", 128, 44100, isTrial = true)))
        assertEquals(true, StreamHeaderProbe.isMetadataComplete(StreamInfo("standard", "AAC", 128, 44100)))
        assertEquals(64 * 1024, StreamHeaderProbe.MAX_PROBE_BYTES)
    }
}
