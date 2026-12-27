// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.lyrics

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Reading lyric text off disk and checking the one piece of self-identification an LRC carries.
 *
 * Sidecars and user-imported files are often GBK/GB18030 rather than UTF-8; decoding them as
 * UTF-8 threw or produced mojibake. A [ti:...] header, when present, also names the song the
 * file was written for - a mismatch there is direct evidence of a mislabelled deck and must not
 * be shown as this song's lyric.
 */
internal object LyricText {
    fun decode(bytes: ByteArray): String {
        val decoder = StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        val text = try {
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            String(bytes, Charset.forName("GB18030"))
        }
        return text.removePrefix("\uFEFF")
    }

    fun read(file: File): String = decode(file.readBytes())

    fun titleTag(raw: String): String? =
        TITLE_TAG.find(raw)?.groupValues?.get(1)?.trim()?.takeIf { it.isNotEmpty() }

    /** True when the LRC has no title tag, or its title tag names the same song. */
    fun titleTagMatches(raw: String, title: String): Boolean {
        val tagged = titleTag(raw) ?: return true
        if (titlesAgree(tagged, title)) return true
        // 歌词站常见 [ti:歌名 - 歌手] / [ti:歌名 (Live)] / 译名括注，去掉括注与分隔后再比对；
        // 同时把括号里的中文译名也当作候选标题（双向），避免外语原名与中文译名互斥。
        val taggedVariants = variants(tagged)
        val titleVariants = variants(title)
        if (taggedVariants.any { a -> titleVariants.any { b -> titlesAgree(a, b) } }) return true
        // 只有纯中文译名、或只有外文原名时，两边都没有括注可拆，按“一边全中文、另一边不含中文”视为译名候选。
        return looksLikeTranslationPair(tagged, title)
    }

    private fun variants(value: String): List<String> {
        val out = ArrayList<String>()
        out += value.trim()
        val stripped = value.replace(BRACKET_ALL, " ").trim()
        if (stripped.isNotEmpty()) out += stripped
        for (match in BRACKET_GROUPS.findAll(value)) {
            val inner = match.groupValues[1].trim()
            if (inner.isEmpty() || VERSION_SUFFIX.containsMatchIn(inner)) continue
            out += inner
            for (part in inner.split(" - ", " – ", " — ", "/", "、", "|")) {
                val piece = part.trim()
                if (piece.isNotEmpty()) out += piece
            }
        }
        for (part in value.split(" - ", " – ", " — ", "/", "、", "|")) {
            val piece = part.trim()
            if (piece.isNotEmpty()) out += piece
        }
        for (part in stripped.split(" - ", " – ", " — ", "/", "、", "|")) {
            val piece = part.trim()
            if (piece.isNotEmpty()) out += piece
        }
        return out.distinct()
    }

    private data class ScriptProfile(val hasLetter: Boolean, val allHan: Boolean, val hasHan: Boolean)

    private fun scriptProfile(value: String): ScriptProfile {
        var hasLetter = false
        var allHan = true
        var hasHan = false
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            i += Character.charCount(cp)
            if (Character.isLetter(cp)) {
                hasLetter = true
                if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN) {
                    hasHan = true
                } else {
                    allHan = false
                }
            }
        }
        return ScriptProfile(hasLetter, hasLetter && allHan, hasHan)
    }

    private fun looksLikeTranslationPair(first: String, second: String): Boolean {
        val a = scriptProfile(first)
        val b = scriptProfile(second)
        if (!a.hasLetter || !b.hasLetter) return false
        return (a.allHan && !b.hasHan) || (b.allHan && !a.hasHan)
    }

    fun titlesAgree(first: String, second: String): Boolean {
        val a = normalize(first)
        val b = normalize(second)
        if (a.isEmpty() || b.isEmpty()) return true
        if (a == b) return true
        // Catalogue titles carry version suffixes ("一番星 (第一颗星)") around the bare name.
        return a.length >= 2 && b.length >= 2 && (a.contains(b) || b.contains(a))
    }

    private fun normalize(value: String): String =
        value.lowercase(Locale.ROOT).replace(Regex("[\\s\\p{Punct}\\p{IsPunctuation}]"), "")

    private val TITLE_TAG = Regex("(?m)^\\s*\\[ti\\s*:\\s*([^\\]]+)]")
    private val BRACKET_ALL = Regex("[(（\\[【].*?[)）\\]】]")
    private val BRACKET_GROUPS = Regex("[(（\\[【]([^()（）\\[\\]【】]+)[)）\\]】]")
    private val VERSION_SUFFIX = Regex("(?i)(?:^|[\\s/])(live|remix|acoustic|instrumental|demo|ver\\.?|version)(?:$|[\\s/])")
}
