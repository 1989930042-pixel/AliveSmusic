// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.together

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream
import java.util.zip.InflaterInputStream

/**
 * 跨网直连的无服务器信令载荷：房主/成员各自生成 Offer/Answer，通过二维码或聊天文本手动交换。
 * 只包含 WebRTC SDP 与 ICE candidate，不经过任何信令服务器。
 */
internal data class TogetherP2PSignal(
    val kind: String,
    val code: String,
    val name: String,
    val sdp: String,
    val candidates: List<String>,
    // 本次邀请的随机配对令牌：应答端原样带回，房主只接受匹配当前邀请的应答码，
    // 避免同 6 位房号的旧应答/误投应答被接受。
    val token: String = "",
) {
    val isOffer: Boolean get() = kind == KIND_OFFER
    val isAnswer: Boolean get() = kind == KIND_ANSWER

    companion object {
        const val KIND_OFFER = "offer"
        const val KIND_ANSWER = "answer"
    }
}

internal object TogetherP2PSignalCodec {
    private const val PREFIX = "aura-together:1:"
    private const val MAX_ENCODED_LENGTH = 24_000
    private const val MAX_JSON_LENGTH = 32_000
    private const val MAX_CANDIDATE_COUNT = 32
    private const val MAX_CANDIDATE_LENGTH = 512
    private const val MAX_TOKEN_LENGTH = 64
    private val CODE_PATTERN = Regex("\\d{6}")
    private val TOKEN_PATTERN = Regex("[A-Za-z0-9_-]+")

    fun encode(signal: TogetherP2PSignal): String {
        val json = JSONObject()
            .put("k", signal.kind)
            .put("c", signal.code)
            .put("n", signal.name)
            .put("s", signal.sdp)
            .put("i", JSONArray(signal.candidates))
            .put("t", signal.token.take(MAX_TOKEN_LENGTH))
            .toString()
        val deflated = ByteArrayOutputStream()
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            DeflaterOutputStream(deflated, deflater).use { it.write(json.toByteArray(Charsets.UTF_8)) }
        } finally {
            deflater.end()
        }
        return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(deflated.toByteArray())
    }

    /** 从聊天文本、剪贴板等混杂内容中提取完整的 `aura-together:1:...` 信令串。 */
    fun extractEncoded(raw: String): String? {
        val compact = compactSignalText(raw)
        val start = compact.indexOf(PREFIX)
        if (start < 0) return null
        val payloadStart = start + PREFIX.length
        var end = payloadStart
        while (end < compact.length && isBase64UrlChar(compact[end])) end++
        val payloadLength = end - payloadStart
        if (payloadLength <= 0 || payloadLength > MAX_ENCODED_LENGTH) return null
        val candidate = compact.substring(start, end)
        return candidate.takeIf { decode(candidate) != null }
    }

    fun decode(raw: String): TogetherP2PSignal? {
        // 聊天软件转发时常插入换行、零宽字符或前后说明文字；容错提取出 base64url 载荷，
        // 避免用户已经复制了正确应答码却因为格式问题被提示「无效」。
        val compact = compactSignalText(raw)
        val start = compact.indexOf(PREFIX)
        if (start < 0) return null
        val payloadStart = start + PREFIX.length
        var end = payloadStart
        while (end < compact.length && isBase64UrlChar(compact[end])) end++
        val payload = compact.substring(payloadStart, end)
        if (payload.isEmpty() || payload.length > MAX_ENCODED_LENGTH) return null
        return runCatching {
            val compressed = Base64.getUrlDecoder().decode(payload)
            val bytes = InflaterInputStream(compressed.inputStream()).use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_JSON_LENGTH) return@use null
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: return null
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            val kind = json.optString("k")
            val code = json.optString("c")
            val name = json.optString("n")
            val sdp = json.optString("s")
            val token = json.optString("t").trim().take(MAX_TOKEN_LENGTH)
                .takeIf { it.isEmpty() || TOKEN_PATTERN.matches(it) }
                .orEmpty()
            val candidates = buildList {
                val array = json.optJSONArray("i") ?: JSONArray()
                val count = minOf(array.length(), MAX_CANDIDATE_COUNT)
                for (i in 0 until count) {
                    val candidate = array.optString(i)
                    if (candidate.isNotBlank() && candidate.length <= MAX_CANDIDATE_LENGTH) add(candidate)
                }
            }
            TogetherP2PSignal(
                kind = kind,
                code = code.trim(),
                name = name.trim().take(24),
                sdp = sdp,
                candidates = candidates,
                token = token,
            )
        }.getOrNull()?.takeIf { signal ->
            (signal.isOffer || signal.isAnswer) &&
                CODE_PATTERN.matches(signal.code) &&
                (signal.token.isEmpty() || TOKEN_PATTERN.matches(signal.token)) &&
                signal.sdp.isNotBlank() && signal.sdp.length <= 16_000
        }
    }

    private fun compactSignalText(raw: String): String = buildString(raw.length) {
        raw.forEach { c ->
            if (!c.isWhitespace() && c != '\u200B' && c != '\uFEFF' && c != '\u2060') append(c)
        }
    }

    private fun isBase64UrlChar(c: Char): Boolean =
        c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_'
}