// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.data.CloudHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/** 在线音频流首块头信息探测结果；未识别字段保持 0/空，不覆盖原接口元数据。 */
internal data class ProbedStreamHeader(
    val codec: String,
    val bitrate: Int,
    val sampleRate: Int,
    val bits: Int,
)

/**
 * 用 HTTP Range 抓取音频流首 64KB（必要时补抓尾部 moov），从容器头直接读取真实的
 * 编码格式 / 码率 / 采样率 / 位深，用于校正接口返回的 StreamInfo，不阻塞播放。
 */
internal object StreamHeaderProbe {
    const val MAX_PROBE_BYTES = 64 * 1024
    private const val MP3_FRAME_SCAN = 64 * 1024

    /** 接口/缓存已给出完整技术参数时不需要再发 Range 探测；试听片段仍保留探测。 */
    fun isMetadataComplete(info: StreamInfo?): Boolean {
        if (info == null || info.isTrial) return false
        return info.codec.isNotBlank() && info.bitrate > 0 && info.sampleRate > 0
    }

    fun fetch(url: String, timeoutMs: Long = 2_500L): ProbedStreamHeader? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        return runCatching {
            val client = CloudHttpClient.media
            val head = requestRange(client, url, 0L, MAX_PROBE_BYTES - 1L, timeoutMs) ?: return null
            val parsed = parse(head.bytes, head.totalBytes)
            if (parsed != null) return parsed
            // 部分 M4A 把 moov 放在文件末尾；头部只有 ftyp 时再抓一次尾部 Range。
            if (head.totalBytes > MAX_PROBE_BYTES && looksLikeMp4(head.bytes)) {
                val tailStart = (head.totalBytes - MAX_PROBE_BYTES).coerceAtLeast(0L)
                val tail = requestRange(client, url, tailStart, head.totalBytes - 1L, timeoutMs) ?: return null
                return parseM4a(tail.bytes, head.totalBytes)
            }
            null
        }.getOrNull()
    }

    private data class RangeChunk(val bytes: ByteArray, val totalBytes: Long)

    private fun requestRange(client: okhttp3.OkHttpClient, url: String, start: Long, end: Long, timeoutMs: Long): RangeChunk? {
        val request = Request.Builder()
            .url(url)
            .header("Range", "bytes=$start-$end")
            .header("Referer", "https://music.163.com/")
            .build()
        val call = client.newCall(request)
        call.timeout().timeout(timeoutMs, TimeUnit.MILLISECONDS)
        call.execute().use { response ->
            if (!response.isSuccessful) return null
            val total = parseContentRangeTotal(response.header("Content-Range")) ?: -1L
            val body = response.body ?: return null
            val bytes = body.byteStream().use { input ->
                val out = ByteArray(MAX_PROBE_BYTES)
                var read = 0
                while (read < out.size) {
                    val n = input.read(out, read, out.size - read)
                    if (n <= 0) break
                    read += n
                }
                out.copyOf(read)
            }
            if (bytes.isEmpty()) return null
            val realTotal = if (total > 0L) total else {
                if (response.code == 200) bytes.size.toLong() else -1L
            }
            return RangeChunk(bytes, realTotal)
        }
    }

    private fun parseContentRangeTotal(header: String?): Long? {
        if (header.isNullOrBlank()) return null
        return header.substringAfterLast('/', "").trim().toLongOrNull()?.takeIf { it > 0L }
    }

    fun parse(bytes: ByteArray, totalBytes: Long = -1L): ProbedStreamHeader? =
        parseFlac(bytes, totalBytes)
            ?: parseWav(bytes)
            ?: (if (looksLikeMp4(bytes)) parseM4a(bytes, totalBytes) else null)
            ?: parseMp3(bytes)
            ?: parseM4a(bytes, totalBytes)
            ?: parseOgg(bytes, totalBytes)

    private fun parseFlac(bytes: ByteArray, totalBytes: Long): ProbedStreamHeader? {
        if (bytes.size < 42 || !matches(bytes, 0, "fLaC")) return null
        var pos = 4
        while (pos + 4 <= bytes.size) {
            val head = bytes[pos].toInt() and 0xFF
            val last = head and 0x80 != 0
            val type = head and 0x7F
            val len = ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                ((bytes[pos + 2].toInt() and 0xFF) shl 8) or (bytes[pos + 3].toInt() and 0xFF)
            val data = pos + 4
            if (type == 0 && len >= 34 && data + 34 <= bytes.size) {
                val b10 = bytes[data + 10].toInt() and 0xFF
                val b11 = bytes[data + 11].toInt() and 0xFF
                val b12 = bytes[data + 12].toInt() and 0xFF
                val b13 = bytes[data + 13].toInt() and 0xFF
                val sampleRate = (b10 shl 12) or (b11 shl 4) or (b12 ushr 4)
                val bits = (((b12 and 1) shl 4) or (b13 ushr 4)) + 1
                var totalSamples = (b13 and 0x0F).toLong() shl 32
                for (i in 14..17) totalSamples = (totalSamples shl 8) or (bytes[data + i].toLong() and 0xFF)
                if (sampleRate <= 0) return null
                val bitrate = if (totalBytes > 0L && totalSamples > 0L) {
                    (totalBytes * 8.0 / (totalSamples.toDouble() / sampleRate) / 1000.0).roundToInt()
                } else 0
                return ProbedStreamHeader("FLAC", bitrate, sampleRate, bits)
            }
            if (last) break
            pos = data + len
        }
        return null
    }

    private fun parseWav(bytes: ByteArray): ProbedStreamHeader? {
        if (bytes.size < 44 || !matches(bytes, 0, "RIFF") || !matches(bytes, 8, "WAVE")) return null
        var pos = 12
        while (pos + 8 <= bytes.size) {
            val size = le32(bytes, pos + 4)
            val data = pos + 8
            if (matches(bytes, pos, "fmt ") && size >= 16 && data + 16 <= bytes.size) {
                val format = le16(bytes, data)
                val channels = le16(bytes, data + 2).coerceAtLeast(1)
                val sampleRate = le32(bytes, data + 4).toInt()
                val bits = le16(bytes, data + 14)
                if ((format == 1 || format == 0xFFFE) && sampleRate > 0 && bits > 0) {
                    val bitrate = sampleRate * channels * bits / 1000
                    return ProbedStreamHeader("PCM", bitrate, sampleRate, bits)
                }
                return null
            }
            if (size < 0) break
            pos = data + size + (size and 1)
        }
        return null
    }

    private fun parseMp3(bytes: ByteArray): ProbedStreamHeader? {
        if (bytes.size < 4) return null
        var start = 0
        if (matches(bytes, 0, "ID3") && bytes.size >= 10) {
            val size = ((bytes[6].toInt() and 0x7F) shl 21) or
                ((bytes[7].toInt() and 0x7F) shl 14) or
                ((bytes[8].toInt() and 0x7F) shl 7) or (bytes[9].toInt() and 0x7F)
            start = 10 + size
        }
        val limit = minOf(bytes.size - 4, start + MP3_FRAME_SCAN)
        var pos = start.coerceAtLeast(0)
        while (pos <= limit) {
            val frame = mp3HeaderAt(bytes, pos)
            if (frame != null) {
                val next = pos + frame.frameSize
                if (next + 4 > bytes.size || mp3HeaderAt(bytes, next) != null || bytes[next] == 0.toByte()) return frame.header
            }
            pos++
        }
        return null
    }

    private data class Mp3Frame(val header: ProbedStreamHeader, val frameSize: Int)

    private fun mp3HeaderAt(bytes: ByteArray, pos: Int): Mp3Frame? {
        if (pos + 4 > bytes.size) return null
        val b0 = bytes[pos].toInt() and 0xFF
        val b1 = bytes[pos + 1].toInt() and 0xFF
        val b2 = bytes[pos + 2].toInt() and 0xFF
        if (b0 != 0xFF || (b1 and 0xE0) != 0xE0) return null
        val versionBits = (b1 ushr 3) and 3
        val layerBits = (b1 ushr 1) and 3
        if (versionBits == 1 || layerBits == 0) return null
        val bitrateIdx = (b2 ushr 4) and 0xF
        val srIdx = (b2 ushr 2) and 3
        if (bitrateIdx == 0 || bitrateIdx == 15 || srIdx == 3) return null
        val mpeg1 = versionBits == 3
        val layer = when (layerBits) {
            3 -> 1
            2 -> 2
            else -> 3
        }
        val bitrateKbps = when {
            layer == 1 -> intArrayOf(0, 32, 64, 96, 128, 160, 192, 224, 256, 288, 320, 352, 384, 416, 448)[bitrateIdx]
            layer == 2 -> if (mpeg1) intArrayOf(0, 32, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 384)[bitrateIdx]
                else intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)[bitrateIdx]
            else -> if (mpeg1) intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)[bitrateIdx]
                else intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)[bitrateIdx]
        }
        val baseRates = intArrayOf(44100, 48000, 32000)
        val sampleRate = when (versionBits) {
            3 -> baseRates[srIdx]
            2 -> baseRates[srIdx] / 2
            else -> baseRates[srIdx] / 4
        }
        val padding = (b2 ushr 1) and 1
        val frameSize = when {
            layer == 1 -> ((12 * bitrateKbps * 1000 / sampleRate) + padding) * 4
            layer == 2 || mpeg1 -> 144 * bitrateKbps * 1000 / sampleRate + padding
            else -> 72 * bitrateKbps * 1000 / sampleRate + padding
        }
        if (frameSize < 24) return null
        val codec = when (layer) { 1 -> "MP1"; 2 -> "MP2"; else -> "MP3" }
        return Mp3Frame(ProbedStreamHeader(codec, bitrateKbps * 1000, sampleRate, 16), frameSize)
    }

    private fun looksLikeMp4(bytes: ByteArray): Boolean = bytes.size >= 12 && matches(bytes, 4, "ftyp")

    private fun parseM4a(bytes: ByteArray, totalBytes: Long): ProbedStreamHeader? {
        if (bytes.size < 12) return null
        val audioTypes = listOf("mp4a", "alac", "fLaC", "Opus", "ac-3", "ec-3")
        var codec = ""
        var sampleRate = 0
        var channels = 0
        var bits = 0
        var entryPos = -1
        for (type in audioTypes) {
            var from = 0
            while (true) {
                val p = indexOf(bytes, type, from)
                if (p < 0) break
                if (p >= 4 && p + 36 <= bytes.size) {
                    val size = be32(bytes, p - 4).toLong() and 0xFFFFFFFFL
                    if (size >= 36 && size <= bytes.size + 64L) {
                        val ch = be16(bytes, p + 20)
                        val sampleSize = be16(bytes, p + 22)
                        val sr = (be32(bytes, p + 28) ushr 16) and 0xFFFF
                        if (ch in 1..8 && sr in 8_000..192_000) {
                            codec = when (type) {
                                "mp4a" -> "AAC"
                                "alac" -> "ALAC"
                                "fLaC" -> "FLAC"
                                "Opus" -> "Opus"
                                "ac-3" -> "AC-3"
                                "ec-3" -> "E-AC-3"
                                else -> type.uppercase()
                            }
                            sampleRate = sr
                            channels = ch
                            bits = when (codec) {
                                "FLAC", "ALAC", "PCM" -> sampleSize
                                else -> 0
                            }
                            entryPos = p
                            break
                        }
                    }
                }
                from = p + 4
            }
            if (entryPos >= 0) break
        }
        val hasMoov = indexOf(bytes, "moov", 0) >= 0 || indexOf(bytes, "mvhd", 0) >= 0
        if (entryPos < 0 && !hasMoov) return null
        if (codec.isEmpty() && hasMoov) {
            codec = "AAC"
        }
        val esdsBitrate = parseEsdsAvgBitrate(bytes)
        val mvhdDurationSec = parseMvhdDurationSec(bytes)
        var bitrate = esdsBitrate
        if (bitrate <= 0 && totalBytes > 0L && mvhdDurationSec > 0.0) {
            bitrate = (totalBytes * 8.0 / mvhdDurationSec / 1000.0).roundToInt()
        }
        if (codec.isEmpty() && bitrate <= 0 && sampleRate <= 0) return null
        return ProbedStreamHeader(codec, bitrate, sampleRate, bits)
    }

    private fun parseEsdsAvgBitrate(bytes: ByteArray): Int {
        val p = indexOf(bytes, "esds", 0)
        if (p < 0) return 0
        var pos = p + 4 + 4 // box type + version/flags
        // 跳过 ES_Descriptor (tag 0x03) 的可变长度与 ES_ID/flags
        var guard = 0
        while (pos + 2 < bytes.size && guard++ < 32) {
            val tag = bytes[pos].toInt() and 0xFF
            var len = 0
            var q = pos + 1
            var count = 0
            while (q < bytes.size && count < 4) {
                val b = bytes[q].toInt() and 0xFF
                len = (len shl 7) or (b and 0x7F)
                q++
                count++
                if (b and 0x80 == 0) break
            }
            if (tag == 0x04 && q + 13 <= bytes.size) {
                // DecoderConfigDescriptor: objectType(1) streamType(1) bufferSize(3) maxBitrate(4) avgBitrate(4)
                val avg = (be32(bytes, q + 9).toLong() and 0xFFFFFFFFL).toInt()
                if (avg in 16_000..20_000_000) return avg
                return 0
            }
            if (tag == 0x03 && q + 3 <= bytes.size) {
                val flags = bytes[q + 2].toInt() and 0xFF
                pos = q + 3 + when {
                    flags and 0x80 != 0 -> 2
                    flags and 0x20 != 0 -> 11
                    else -> 0
                }
            } else {
                pos = q + len
            }
        }
        return 0
    }

    private fun parseMvhdDurationSec(bytes: ByteArray): Double {
        val p = indexOf(bytes, "mvhd", 0)
        if (p < 0) return 0.0
        val version = bytes[p + 4].toInt() and 0xFF
        return if (version == 1 && p + 36 <= bytes.size) {
            val timescale = be32(bytes, p + 24).toLong() and 0xFFFFFFFFL
            val duration = be64(bytes, p + 28)
            if (timescale > 0L && duration > 0L) duration.toDouble() / timescale else 0.0
        } else if (p + 28 <= bytes.size) {
            val timescale = be32(bytes, p + 16).toLong() and 0xFFFFFFFFL
            val duration = be32(bytes, p + 20).toLong() and 0xFFFFFFFFL
            if (timescale > 0L && duration > 0L) duration.toDouble() / timescale else 0.0
        } else 0.0
    }

    private fun parseOgg(bytes: ByteArray, totalBytes: Long): ProbedStreamHeader? {
        if (bytes.size < 16 || !matches(bytes, 0, "OggS")) return null
        val vorbis = indexOf(bytes, "\u0001vorbis", 0, max = 512)
        if (vorbis >= 0 && vorbis + 24 <= bytes.size) {
            val sr = le32(bytes, vorbis + 12)
            val nominal = le32(bytes, vorbis + 20)
            return ProbedStreamHeader("Vorbis", nominal, sr, 0)
        }
        val opus = indexOf(bytes, "OpusHead", 0, max = 512)
        if (opus >= 0) {
            return ProbedStreamHeader("Opus", 0, 48000, 0)
        }
        return null
    }

    private fun matches(bytes: ByteArray, offset: Int, text: String): Boolean {
        if (offset < 0 || offset + text.length > bytes.size) return false
        for (i in text.indices) if ((bytes[offset + i].toInt() and 0xFF) != text[i].code) return false
        return true
    }

    private fun indexOf(bytes: ByteArray, text: String, from: Int, max: Int = Int.MAX_VALUE): Int {
        val limit = minOf(bytes.size - text.length, from + max)
        var i = from.coerceAtLeast(0)
        while (i <= limit) {
            var ok = true
            for (j in text.indices) {
                if ((bytes[i + j].toInt() and 0xFF) != text[j].code) { ok = false; break }
            }
            if (ok) return i
            i++
        }
        return -1
    }

    private fun le16(bytes: ByteArray, pos: Int): Int = (bytes[pos].toInt() and 0xFF) or ((bytes[pos + 1].toInt() and 0xFF) shl 8)
    private fun le32(bytes: ByteArray, pos: Int): Int = (bytes[pos].toInt() and 0xFF) or
        ((bytes[pos + 1].toInt() and 0xFF) shl 8) or
        ((bytes[pos + 2].toInt() and 0xFF) shl 16) or
        ((bytes[pos + 3].toInt() and 0xFF) shl 24)
    private fun be16(bytes: ByteArray, pos: Int): Int = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
    private fun be32(bytes: ByteArray, pos: Int): Int = ((bytes[pos].toInt() and 0xFF) shl 24) or
        ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
        ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
        (bytes[pos + 3].toInt() and 0xFF)
    private fun be64(bytes: ByteArray, pos: Int): Long {
        var value = 0L
        for (i in 0..7) value = (value shl 8) or (bytes[pos + i].toLong() and 0xFF)
        return value
    }
}
