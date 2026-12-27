package btm.m.auraplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricDirtyDataTest {
    private fun line(text: String, roma: String? = null) =
        LyricLine(text, null, roma, 1000, 3000, false, null, null, null)

    @Test fun garbledThresholdsRejectBrokenText() {
        assertFalse(LyricParse.isGarbled("正常的歌词内容没有任何问题"))
        assertTrue(LyricParse.isGarbled("歌词歌词歌词\uFFFD\uFFFD\uFFFD\uFFFD"))
        assertTrue(LyricParse.isGarbled("这是一段被截断的歌词内容" + "\uFFFD".repeat(4)))
        assertFalse(LyricParse.isGarbled("短\uFFFD"))
    }

    @Test fun stripsCreditLinesButKeepsActualLyrics() {
        val lines = listOf(
            line("作词 : 张三"),
            line("作曲：李四"),
            line("编曲：王五"),
            line("Producer: Someone"),
            line("如果这是一场梦该多好"),
            line("作曲的秘密藏在风里"),
        )
        val kept = LyricParse.stripCreditLines(lines)
        assertEquals(listOf("如果这是一场梦该多好", "作曲的秘密藏在风里"), kept.map { it.text })
    }

    @Test fun discardsRomaWhenCoverageBelowThirtyPercent() {
        val lines = listOf(
            line("君の知らない物語", "kimi no shiranai monogatari"),
            line("夜空に浮かぶ星", null),
            line("もう一度だけ", null),
            line("君に会いたい", null),
        )
        val cleaned = LyricParse.validateRomaCoverage(lines)
        assertNull(cleaned[0].roma)
        assertEquals(lines.map { it.text }, cleaned.map { it.text })
    }

    @Test fun keepsRomaWhenCoverageIsHealthy() {
        val lines = listOf(
            line("君の知らない物語", "kimi no shiranai monogatari"),
            line("夜空に浮かぶ星", "yozora ni ukabu hoshi"),
            line("もう一度だけ", "mou ichido dake"),
            line("君に会いたい", null),
        )
        val cleaned = LyricParse.validateRomaCoverage(lines)
        assertNotNull(cleaned[0].roma)
        assertNotNull(cleaned[1].roma)
        assertNotNull(cleaned[2].roma)
    }

    @Test fun parseDropsMisalignedRomaTrack() {
        val body = """
            [00:01.00]君の知らない物語
            [00:03.00]夜空に浮かぶ星
            [00:05.00]もう一度だけ
            [00:07.00]君に会いたい
        """.trimIndent()
        // 只有一行与正文时间完全错开且无法覆盖可音译行，应整体弃用音译。
        val roma = "[00:20.00]totally unrelated roma line"
        val lines = LyricParse.parse(body, null, roma)
        assertEquals(4, lines.size)
        assertTrue(lines.all { it.roma == null })
    }
}
