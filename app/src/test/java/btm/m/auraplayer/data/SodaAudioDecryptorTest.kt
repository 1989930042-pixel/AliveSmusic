package btm.m.auraplayer.data

import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class SodaAudioDecryptorTest {
    private fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArray(8 + payload.size)
        writeU32(out, 0, out.size.toLong())
        System.arraycopy(type.toByteArray(StandardCharsets.US_ASCII), 0, out, 4, 4)
        System.arraycopy(payload, 0, out, 8, payload.size)
        return out
    }

    private fun writeU32(out: ByteArray, pos: Int, value: Long) {
        out[pos] = ((value ushr 24) and 0xff).toByte()
        out[pos + 1] = ((value ushr 16) and 0xff).toByte()
        out[pos + 2] = ((value ushr 8) and 0xff).toByte()
        out[pos + 3] = (value and 0xff).toByte()
    }

    private fun makePlayAuth(keyHex: String): String {
        val keyHexBytes = keyHex.toByteArray(StandardCharsets.UTF_8)
        val tmp = ByteArray(1 + keyHexBytes.size)
        tmp[0] = '0'.code.toByte() // base36 skipBytes = 0
        System.arraycopy(keyHexBytes, 0, tmp, 1, keyHexBytes.size)
        // 解密时 buff = [0xfa, 0x55] + innerInput，因此 i >= 2 需要异或已求出的 inner[i - 2]。
        val inner = ByteArray(tmp.size)
        for (i in tmp.indices) {
            val sum = (tmp[i].toInt() and 0xff) + Integer.bitCount(i) + 21
            val mod = sum % 255
            val buffByte = when (i) {
                0 -> 0xfa
                1 -> 0x55
                else -> inner[i - 2].toInt() and 0xff
            }
            inner[i] = (mod xor buffByte).toByte()
        }
        val paddingLen = 3
        val b0 = (paddingLen + 48) xor (inner[0].toInt() and 0xff) xor (inner[1].toInt() and 0xff)
        val binary = ByteArray(1 + inner.size + paddingLen)
        binary[0] = (b0 and 0xff).toByte()
        System.arraycopy(inner, 0, binary, 1, inner.size)
        return Base64.getEncoder().encodeToString(binary)
    }

    private fun encryptSample(key: ByteArray, iv8: ByteArray, sample: ByteArray): ByteArray {
        val iv16 = ByteArray(16).also { System.arraycopy(iv8, 0, it, 0, 8) }
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv16))
        return cipher.doFinal(sample)
    }

    @Test
    fun extractKeyFromPlayAuthMatchesInverseEncoding() {
        val keyHex = "00112233445566778899aabbccddeeff"
        assertEquals(keyHex, SodaAudioDecryptor.extractKeyHex(makePlayAuth(keyHex)))
    }

    @Test
    fun decryptAudioRoundTripsSyntheticCencMp4() {
        val keyHex = "00112233445566778899aabbccddeeff"
        val key = ByteArray(16) { i -> keyHex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        val sample1 = ByteArray(32) { (it * 3 + 7).toByte() }
        val sample2 = ByteArray(48) { (it * 5 + 1).toByte() }
        val iv1 = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val iv2 = byteArrayOf(9, 10, 11, 12, 13, 14, 15, 16)
        val enc1 = encryptSample(key, iv1, sample1)
        val enc2 = encryptSample(key, iv2, sample2)

        val stszPayload = ByteArray(12 + 8)
        writeU32(stszPayload, 0, 0) // version/flags
        writeU32(stszPayload, 4, 0) // fixed sample size = 0
        writeU32(stszPayload, 8, 2) // sample count
        writeU32(stszPayload, 12, sample1.size.toLong())
        writeU32(stszPayload, 16, sample2.size.toLong())

        val sencPayload = ByteArray(8 + 16)
        writeU32(sencPayload, 0, 0)
        writeU32(sencPayload, 4, 2)
        System.arraycopy(iv1, 0, sencPayload, 8, 8)
        System.arraycopy(iv2, 0, sencPayload, 16, 8)

        val tencPayload = byteArrayOf(0, 0, 0, 0, 0, 0, 1, 8)

        // stsd -> fullbox(8) + enca sample entry containing frma/mp4a
        val frma = box("frma", "mp4a".toByteArray(StandardCharsets.US_ASCII))
        val encaPayload = ByteArray(8).also { it[7] = 1 } + frma
        val encaBox = box("enca", encaPayload)
        val stsdPayload = ByteArray(8).also { it[7] = 1 } + encaBox
        val stsdBox = box("stsd", stsdPayload)

        val stbl = box("stbl", box("stsz", stszPayload) + box("senc", sencPayload) + stsdBox + box("tenc", tencPayload))
        val minf = box("minf", stbl)
        val mdia = box("mdia", minf)
        val trak = box("trak", mdia)
        val moov = box("moov", trak)
        val mdat = box("mdat", enc1 + enc2)
        val original = moov + mdat

        val playAuth = makePlayAuth(keyHex)
        val decrypted = SodaAudioDecryptor.decryptAudio(original, playAuth)
        assertEquals(original.size, decrypted.size)

        // mdat payload starts at moov.size + 8
        val mdatPayloadStart = moov.size + 8
        assertArrayEquals(sample1, decrypted.copyOfRange(mdatPayloadStart, mdatPayloadStart + sample1.size))
        assertArrayEquals(sample2, decrypted.copyOfRange(mdatPayloadStart + sample1.size, mdatPayloadStart + sample1.size + sample2.size))

        val text = String(decrypted, StandardCharsets.ISO_8859_1)
        assertTrue(text.contains("mp4a"))
        assertFalse(text.contains("enca"))
    }

    @Test
    fun parsesVideoModelStringAndPicksQualityWithinBudget() {
        val videoModel = JSONObject()
            .put("video_list", org.json.JSONArray(listOf(
                JSONObject()
                    .put("main_url", "https://cdn.example/hq.mp4")
                    .put("video_meta", JSONObject().put("quality", "higher").put("bitrate", 320000).put("size", 900))
                    .put("encrypt_info", JSONObject().put("spade_a", "auth-hq")),
                JSONObject()
                    .put("main_url", "https://cdn.example/sq.mp4")
                    .put("video_meta", JSONObject().put("quality", "standard").put("bitrate", 128000).put("size", 400)),
                JSONObject()
                    .put("main_url", "https://cdn.example/flac.mp4")
                    .put("video_meta", JSONObject().put("quality", "lossless").put("bitrate", 900000).put("size", 4000)),
            )))
        val candidates = sodaPlayCandidatesFromVideoModel(videoModel.toString())
        assertEquals(3, candidates.size)
        val ordered128 = sodaOrderPlayCandidates(candidates, "128")
        assertEquals("https://cdn.example/sq.mp4", ordered128.first().url)
        val ordered320 = sodaOrderPlayCandidates(candidates, "320")
        assertEquals("https://cdn.example/hq.mp4", ordered320.first().url)
        assertEquals("auth-hq", ordered320.first().playAuth)
        val orderedFlac = sodaOrderPlayCandidates(candidates, "flac")
        assertEquals("https://cdn.example/flac.mp4", orderedFlac.first().url)
    }

    @Test
    fun parsesGetPlayInfoStyleRoot() {
        val root = JSONObject().put(
            "Result",
            JSONObject().put(
                "Data",
                JSONObject().put(
                    "PlayInfoList",
                    org.json.JSONArray(listOf(
                        JSONObject()
                            .put("MainPlayUrl", "https://cdn.example/a.m4a")
                            .put("BackupPlayUrl", "https://cdn.example/b.m4a")
                            .put("Quality", "standard")
                            .put("Bitrate", 128000),
                    )),
                ),
            ),
        )
        val candidate = sodaPlayCandidatesFromRoot(root).singleOrNull()
        assertNotNull(candidate)
        assertEquals("https://cdn.example/a.m4a", candidate!!.url)
        assertEquals("https://cdn.example/b.m4a", candidate.backupUrl)
    }
}
