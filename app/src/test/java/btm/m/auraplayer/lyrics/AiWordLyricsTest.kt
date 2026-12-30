package btm.m.auraplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiWordLyricsTest {
    private fun plain(text: String, start: Int, end: Int) =
        LyricLine(text, null, start, end, false, null, null, null)

    @Test fun synthesizedPlainLrcIsNotNativeWordTiming() {
        val line = plain("冷夜星光", 1000, 3000)
        assertTrue(line.hasWordTiming())
        assertFalse(line.hasRealWordTiming())
        assertFalse(AiWordLyrics.hasNativeWordTiming(listOf(line)))
    }

    @Test fun withWordTimingMarksRealWordTiming() {
        val line = plain("冷夜星光", 1000, 3000)
        val timing = AiWordTiming(
            sylStart = intArrayOf(1000, 1400, 1800, 2200),
            sylEnd = intArrayOf(1400, 1800, 2200, 2600),
            charEnd = intArrayOf(1, 2, 3, 4),
        )
        val timed = AiWordLyrics.withWordTiming(line, timing)
        assertTrue(timed.hasRealWordTiming())
        assertTrue(AiWordLyrics.hasNativeWordTiming(listOf(timed)))
    }

    @Test fun tokenizesChineseWithPunctuationAttached() {
        val tokens = AiWordLyrics.tokenize("冷夜，星光", AiWordLanguage.ZH)
        assertEquals(listOf("冷", "夜，", "星", "光"), tokens.map { "冷夜，星光".substring(it.startChar, it.endChar) })
    }

    @Test fun sanitizeCompressesTimingWithinNextLine() {
        val timing = AiWordTiming(
            sylStart = intArrayOf(1000, 5000, 9000),
            sylEnd = intArrayOf(4000, 8000, 12000),
            charEnd = intArrayOf(1, 2, 3),
        )
        val clean = AiWordLyrics.sanitizeTiming(timing, textLength = 3, minStartMs = 1000, maxEndMs = 5000)
        assertNotNull(clean)
        clean!!
        assertEquals(3, clean.sylStart.size)
        assertTrue(clean.sylStart[0] >= 1000)
        assertTrue(clean.sylEnd.last() <= 5000)
        for (i in 1 until clean.sylStart.size) {
            assertTrue(clean.sylStart[i] >= clean.sylEnd[i - 1])
            assertTrue(clean.sylEnd[i] > clean.sylStart[i])
        }
        assertEquals(3, clean.charEnd.last())
    }

    @Test fun borrowsRealWordTimingWithGlobalShift() {
        val sourceTiming = AiWordTiming(
            sylStart = intArrayOf(1500, 1900, 2300, 2700),
            sylEnd = intArrayOf(1900, 2300, 2700, 3100),
            charEnd = intArrayOf(1, 2, 3, 4),
        )
        val other = listOf(
            LyricLine("冷夜星光", null, null, 1500, 3500, false,
                sourceTiming.sylStart, sourceTiming.sylEnd, sourceTiming.charEnd),
        )
        val own = listOf(plain("冷夜星光", 1000, 3000))
        val result = AiWordLyrics.borrowWordTimingResult(own, other)
        assertNotNull(result)
        result!!
        assertEquals(1, result.matchedLines)
        assertEquals(1, result.exactLines)
        val timed = result.lines.single()
        assertTrue(timed.hasRealWordTiming())
        assertEquals(1000, timed.syllableStarts!!.first())
        assertEquals(2600, timed.syllableEnds!!.last())
        assertEquals(4, timed.characterEnds!!.last())
    }

    @Test fun introDotsOnlyBeforeFirstSungLineAndDisableForShortIntro() {
        val lines = listOf(plain("制作人：测试", 0, 500), plain("第一句", 2400, 3400))
        assertTrue(LyricIntro.enabled(lines))
        assertTrue(LyricIntro.active(lines, 100))
        assertFalse(LyricIntro.active(lines, 2400))
        assertFalse(LyricIntro.handoff(lines, 1000))
        assertTrue(LyricIntro.handoff(lines, 2200))
        val short = listOf(plain("第一句", 600, 1400))
        assertFalse(LyricIntro.enabled(short))
        assertFalse(LyricIntro.active(short, 100))
    }

    @Test fun languageSupportSkipsUnsupportedScripts() {
        assertEquals(AiWordLanguage.ZH, AiWordLyrics.detectLanguage(listOf(plain("冷夜星光", 0, 1000))))
        assertEquals(AiWordLanguage.JA, AiWordLyrics.detectLanguage(listOf(plain("君のそばにいる", 0, 1000))))
        assertEquals(AiWordLanguage.EN, AiWordLyrics.detectLanguage(listOf(plain("hello world", 0, 1000))))
    }
}
