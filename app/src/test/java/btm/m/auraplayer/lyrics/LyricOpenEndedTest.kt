package btm.m.auraplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricOpenEndedTest {
    @Test fun boundsAnOpenEndedFinalLineByTheRecordingDuration() {
        val durationMs = 216_078L
        val body = """
            [00:02.93]外套泛了黄
            [03:33.86]…………………………………
        """.trimIndent()

        val lines = LyricParse.parse(body, null, null, durationMs)

        assertEquals(2, lines.size)
        val last = lines.last()
        assertEquals(213_860, last.start)
        assertEquals(216_078, last.end)
        assertTrue(last.hasWords())
        assertTrue(last.sylEnd!!.all { it in last.start..216_078 })
        assertTrue(fitsLyricDuration(durationMs, lines))
    }

    @Test fun endsNonFinalOpenLinesAtTheNextLineInsteadOfTheRecordingEnd() {
        val lines = LyricParse.parse(
            "[00:01.00]first\n[00:03.00]second",
            null,
            null,
            60_000L,
        )

        assertEquals(2, lines.size)
        assertEquals(lines[1].start, lines[0].end)
        assertNotEquals(Int.MAX_VALUE, lines[0].end)
        assertEquals(60_000, lines[1].end)
    }

    @Test fun durationGuardStillRejectsAGenuinelyLateExplicitEnd() {
        val lines = LyricParse.parse(
            "[1000,2000](1000,3000,0)early (2000,3000,0)line\n" +
                "[300000,60000](300000,40000,0)late (340000,20000,0)line",
            null,
            null,
            216_078L,
        )

        assertTrue(lines.any { it.end > 216_078 })
        assertFalse(fitsLyricDuration(216_078L, lines))
    }

    @Test fun durationGuardTreatsTheOpenEndedMarkerAsUnknownNotAsATimestamp() {
        val openEnded = LyricLine(
            "last", null, 213_860, Int.MAX_VALUE, false,
            null, null, null,
        )
        val explicitLateEnd = LyricLine(
            "late", null, 300_000, 305_000, false,
            null, null, null,
        )

        assertTrue(fitsLyricDuration(216_078L, listOf(openEnded)))
        assertFalse(fitsLyricDuration(216_078L, listOf(explicitLateEnd)))
    }
}
