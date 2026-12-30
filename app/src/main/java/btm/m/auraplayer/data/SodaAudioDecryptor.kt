// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import java.io.IOException
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 汽水音乐 PC 端 spade_a / ByteDance CENC 音频解密（AES-128-CTR 逐样本解密）。
 * 协议移植自社区逆向实现：playAuth 解码得到 AES key；然后解析 MP4 的 moov/trak/mdia/minf/stbl
 * 下的 stsz/senc/tenc/stsd，对 mdat 中每个 sample 解密，并把 stsd 的 enca 原格式恢复为 mp4a/fLaC。
 */
internal object SodaAudioDecryptor {
    private data class BoxInfo(
        val offset: Int,
        val size: Long,
        val headerSize: Int,
    ) {
        val payloadStart: Int get() = offset + headerSize
        val end: Int get() = (offset + size).toInt()
        val payloadSize: Long get() = size - headerSize
    }

    private data class SencSample(
        val iv: ByteArray,
        val subsamples: List<Pair<Int, Int>>, // clear bytes, encrypted bytes
    )

    private fun readUInt32BE(data: ByteArray, pos: Int): Long =
        ((data[pos].toLong() and 0xff) shl 24) or
            ((data[pos + 1].toLong() and 0xff) shl 16) or
            ((data[pos + 2].toLong() and 0xff) shl 8) or
            (data[pos + 3].toLong() and 0xff)

    private fun readUInt16BE(data: ByteArray, pos: Int): Int =
        ((data[pos].toInt() and 0xff) shl 8) or (data[pos + 1].toInt() and 0xff)

    private fun matchesType(data: ByteArray, typeOffset: Int, type: String): Boolean {
        if (typeOffset < 0 || typeOffset + 4 > data.size) return false
        val bytes = type.toByteArray(StandardCharsets.US_ASCII)
        return data[typeOffset] == bytes[0] && data[typeOffset + 1] == bytes[1] &&
            data[typeOffset + 2] == bytes[2] && data[typeOffset + 3] == bytes[3]
    }

    private fun findBox(data: ByteArray, boxType: String, start: Int, end: Int): BoxInfo? {
        val endPos = minOf(end, data.size)
        var pos = start
        while (pos + 8 <= endPos) {
            var size = readUInt32BE(data, pos)
            var headerSize = 8
            if (size == 1L) {
                if (pos + 16 > endPos) break
                val hi = readUInt32BE(data, pos + 8)
                val lo = readUInt32BE(data, pos + 12)
                size = (hi shl 32) or lo
                headerSize = 16
            }
            if (size < headerSize || pos.toLong() + size > endPos) break
            if (matchesType(data, pos + 4, boxType)) {
                return BoxInfo(pos, size, headerSize)
            }
            pos += size.toInt()
        }
        return null
    }

    private fun boxChildStart(data: ByteArray, boxType: String, offset: Int, headerSize: Int): Int? =
        when (boxType) {
            "moov", "trak", "mdia", "minf", "stbl", "sinf", "schi" -> offset + headerSize
            "stsd" -> offset + headerSize + 8
            "enca", "mp4a", "alac", "fLaC" -> offset + headerSize + 28
            else -> null
        }

    private fun findBoxDeep(data: ByteArray, boxType: String, start: Int, end: Int): BoxInfo? {
        val endPos = minOf(end, data.size)
        var pos = start
        while (pos + 8 <= endPos) {
            var size = readUInt32BE(data, pos)
            var headerSize = 8
            if (size == 1L) {
                if (pos + 16 > endPos) break
                val hi = readUInt32BE(data, pos + 8)
                val lo = readUInt32BE(data, pos + 12)
                size = (hi shl 32) or lo
                headerSize = 16
            }
            if (size < headerSize || pos.toLong() + size > endPos) break
            if (matchesType(data, pos + 4, boxType)) {
                return BoxInfo(pos, size, headerSize)
            }
            val currentType = String(data, pos + 4, 4, StandardCharsets.US_ASCII)
            val childStart = boxChildStart(data, currentType, pos, headerSize)
            if (childStart != null && childStart < pos + size) {
                val found = findBoxDeep(data, boxType, childStart, (pos + size).toInt())
                if (found != null) return found
            }
            pos += size.toInt()
        }
        return null
    }

    private fun parseStsz(data: ByteArray, box: BoxInfo): IntArray {
        val p = box.payloadStart
        if (p + 12 > box.end) throw IOException("SODA_DECRYPT_STSZ")
        val fixed = readUInt32BE(data, p + 4)
        val countLong = readUInt32BE(data, p + 8)
        if (countLong <= 0L || countLong > 5_000_000L) throw IOException("SODA_DECRYPT_SAMPLE_COUNT")
        val count = countLong.toInt()
        val sizes = IntArray(count)
        if (fixed != 0L) {
            if (fixed > Int.MAX_VALUE) throw IOException("SODA_DECRYPT_SAMPLE_SIZE")
            sizes.fill(fixed.toInt())
        } else {
            val start = p + 12
            if (start.toLong() + countLong * 4L > box.end.toLong()) throw IOException("SODA_DECRYPT_STSZ_TRUNC")
            for (i in 0 until count) {
                val s = readUInt32BE(data, start + i * 4)
                if (s > Int.MAX_VALUE) throw IOException("SODA_DECRYPT_SAMPLE_SIZE")
                sizes[i] = s.toInt()
            }
        }
        return sizes
    }

    private fun parseSenc(data: ByteArray, box: BoxInfo, ivSize: Int): List<SencSample> {
        val p = box.payloadStart
        if (p + 8 > box.end) throw IOException("SODA_DECRYPT_SENC")
        val flags = readUInt32BE(data, p) and 0x00ffffffL
        val countLong = readUInt32BE(data, p + 4)
        if (countLong <= 0L || countLong > 5_000_000L) throw IOException("SODA_DECRYPT_SENC_COUNT")
        val count = countLong.toInt()
        val hasSubsamples = (flags and 0x02L) != 0L
        val samples = ArrayList<SencSample>(count)
        var ptr = p + 8
        val ivLen = if (ivSize == 8 || ivSize == 16) ivSize else 8
        for (i in 0 until count) {
            if (ptr + ivLen > box.end) break
            val iv = data.copyOfRange(ptr, ptr + ivLen)
            ptr += ivLen
            val subs = ArrayList<Pair<Int, Int>>()
            if (hasSubsamples) {
                if (ptr + 2 > box.end) break
                val subCount = readUInt16BE(data, ptr)
                ptr += 2
                if (ptr + subCount * 6L > box.end) break
                for (j in 0 until subCount) {
                    val clear = readUInt16BE(data, ptr)
                    val encrypted = readUInt32BE(data, ptr + 2).toInt()
                    subs.add(clear to encrypted)
                    ptr += 6
                }
            }
            samples.add(SencSample(iv, subs))
        }
        return samples
    }

    private fun decodeBase36(b: Int): Int {
        val c = b and 0xff
        return when (c) {
            in 0x30..0x39 -> c - 0x30
            in 0x61..0x7a -> c - 0x61 + 10
            else -> 0xff
        }
    }

    private fun decryptSpadeInner(keyBytes: ByteArray): ByteArray {
        val result = ByteArray(keyBytes.size)
        val buff = ByteArray(2 + keyBytes.size)
        buff[0] = 0xfa.toByte()
        buff[1] = 0x55
        System.arraycopy(keyBytes, 0, buff, 2, keyBytes.size)
        for (i in keyBytes.indices) {
            var v = ((keyBytes[i].toInt() and 0xff) xor (buff[i].toInt() and 0xff)) - Integer.bitCount(i) - 21
            while (v < 0) v += 255
            result[i] = (v and 0xff).toByte()
        }
        return result
    }

    fun extractKeyHex(playAuth: String): String {
        val binary = try {
            Base64.getDecoder().decode(playAuth.trim())
        } catch (e: Exception) {
            throw IOException("SODA_DECRYPT_BASE64", e)
        }
        if (binary.size < 3) throw IOException("SODA_DECRYPT_AUTH_SHORT")
        val paddingLen = ((binary[0].toInt() and 0xff) xor (binary[1].toInt() and 0xff) xor (binary[2].toInt() and 0xff)) - 48
        if (paddingLen < 0 || binary.size < paddingLen + 2) throw IOException("SODA_DECRYPT_PADDING")
        val innerInput = binary.copyOfRange(1, binary.size - paddingLen)
        val tmpBuff = decryptSpadeInner(innerInput)
        if (tmpBuff.isEmpty()) throw IOException("SODA_DECRYPT_SPADE")
        val skipBytes = decodeBase36(tmpBuff[0].toInt())
        val endIndex = 1 + (binary.size - paddingLen - 2) - skipBytes
        if (endIndex > tmpBuff.size || endIndex < 1) throw IOException("SODA_DECRYPT_KEY_INDEX")
        return String(tmpBuff, 1, endIndex - 1, StandardCharsets.UTF_8)
    }

    private fun decodeHexKey(hex: String): ByteArray {
        if (hex.length != 32 || !hex.matches(Regex("[0-9a-fA-F]{32}"))) throw IOException("SODA_DECRYPT_KEY_LENGTH")
        return ByteArray(16) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    private fun ctrKeystream(key: ByteArray, iv: ByteArray, length: Int): ByteArray {
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(ByteArray(length))
    }

    private fun decryptSencSample(key: ByteArray, source: ByteArray, start: Int, size: Int, sample: SencSample): ByteArray {
        val iv = if (sample.iv.size == 16) sample.iv else ByteArray(16).also {
            System.arraycopy(sample.iv, 0, it, 0, minOf(16, sample.iv.size))
        }
        val chunk = source.copyOfRange(start, start + size)
        if (sample.subsamples.isEmpty()) {
            val cipher = Cipher.getInstance("AES/CTR/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
            return cipher.doFinal(chunk)
        }
        val totalEncrypted = sample.subsamples.sumOf { it.second.coerceAtLeast(0) }.coerceAtMost(chunk.size)
        val keystream = ctrKeystream(key, iv, totalEncrypted.coerceAtLeast(0))
        val dst = chunk.copyOf()
        var counterOffset = 0
        var pos = 0
        for ((clear, encrypted) in sample.subsamples) {
            pos += clear
            if (pos >= chunk.size) break
            val encLen = minOf(encrypted.coerceAtLeast(0), chunk.size - pos)
            if (encLen <= 0) continue
            if (counterOffset + encLen > keystream.size) break
            for (i in 0 until encLen) {
                dst[pos + i] = (chunk[pos + i].toInt() xor keystream[counterOffset + i].toInt()).toByte()
            }
            counterOffset += encLen
            pos += encLen
        }
        return dst
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, from: Int = 0): Int {
        if (needle.isEmpty() || haystack.size < needle.size) return -1
        outer@ for (i in from..haystack.size - needle.size) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    fun decryptAudio(fileData: ByteArray, playAuth: String): ByteArray {
        val key = decodeHexKey(extractKeyHex(playAuth))
        val moov = findBox(fileData, "moov", 0, fileData.size) ?: throw IOException("SODA_DECRYPT_MOOV")
        val stbl = findBoxDeep(fileData, "stbl", moov.payloadStart, moov.end) ?: throw IOException("SODA_DECRYPT_STBL")
        val stsz = findBox(fileData, "stsz", stbl.payloadStart, stbl.end) ?: throw IOException("SODA_DECRYPT_STSZ_BOX")
        val sampleSizes = parseStsz(fileData, stsz)
        var senc = findBox(fileData, "senc", stbl.payloadStart, stbl.end)
        if (senc == null) senc = findBoxDeep(fileData, "senc", moov.payloadStart, moov.end)
        if (senc == null) throw IOException("SODA_DECRYPT_SENC_BOX")
        val tenc = findBoxDeep(fileData, "tenc", stbl.offset, stbl.end)
        val ivSize = if (tenc != null && tenc.payloadStart + 8 <= tenc.end) {
            val raw = fileData[tenc.payloadStart + 7].toInt() and 0xff
            if (raw == 8 || raw == 16) raw else 8
        } else 8
        val sencSamples = parseSenc(fileData, senc, ivSize)
        val mdat = findBox(fileData, "mdat", 0, fileData.size) ?: throw IOException("SODA_DECRYPT_MDAT")
        val mdatPayloadSize = mdat.payloadSize
        if (mdatPayloadSize <= 0 || mdatPayloadSize > Int.MAX_VALUE) throw IOException("SODA_DECRYPT_MDAT_SIZE")
        val decryptedMdat = ByteArray(mdatPayloadSize.toInt())
        var readPtr = mdat.payloadStart
        var writePtr = 0
        for (i in sampleSizes.indices) {
            val size = sampleSizes[i]
            if (size <= 0) continue
            if (readPtr + size > mdat.end) break
            val chunk = if (i < sencSamples.size) {
                decryptSencSample(key, fileData, readPtr, size, sencSamples[i])
            } else {
                fileData.copyOfRange(readPtr, readPtr + size)
            }
            System.arraycopy(chunk, 0, decryptedMdat, writePtr, chunk.size)
            readPtr += size
            writePtr += chunk.size
        }
        if (writePtr < decryptedMdat.size) {
            // 样本表未覆盖的尾部（填充/元数据）原样保留，避免误判可播文件为解密失败。
            System.arraycopy(fileData, readPtr, decryptedMdat, writePtr, decryptedMdat.size - writePtr)
        }
        val out = fileData.copyOf()
        System.arraycopy(decryptedMdat, 0, out, mdat.payloadStart, decryptedMdat.size)
        val stsd = findBox(fileData, "stsd", stbl.payloadStart, stbl.end)
        if (stsd != null) {
            val stsdData = fileData.copyOfRange(stsd.offset, stsd.end)
            val encaIdx = indexOfBytes(stsdData, "enca".toByteArray(StandardCharsets.US_ASCII))
            if (encaIdx >= 4) {
                val frmaIdx = indexOfBytes(stsdData, "frma".toByteArray(StandardCharsets.US_ASCII))
                var format = "mp4a".toByteArray(StandardCharsets.US_ASCII)
                if (frmaIdx >= 4 && frmaIdx + 8 <= stsdData.size) {
                    val size = readUInt32BE(stsdData, frmaIdx - 4)
                    if (size >= 12 && frmaIdx - 4 + size <= stsdData.size) {
                        format = stsdData.copyOfRange(frmaIdx + 4, frmaIdx + 8)
                    }
                }
                System.arraycopy(format, 0, stsdData, encaIdx, 4)
                System.arraycopy(stsdData, 0, out, stsd.offset, stsdData.size)
            }
        }
        return out
    }
}
