package btm.m.auraplayer.together

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class TogetherArchiveTest {
    private val zone = ZoneId.of("Asia/Shanghai")

    private fun wallMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        ZonedDateTime.of(year, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun durationUsesCompactChineseUnits() {
        assertEquals("不到 1 分钟", formatTogetherArchiveDuration(0L))
        assertEquals("不到 1 分钟", formatTogetherArchiveDuration(59_999L))
        assertEquals("1 分钟", formatTogetherArchiveDuration(60_000L))
        assertEquals("59 分钟", formatTogetherArchiveDuration(59L * 60_000L + 59_000L))
        assertEquals("1 小时", formatTogetherArchiveDuration(60L * 60_000L))
        assertEquals("1 小时 18 分钟", formatTogetherArchiveDuration(78L * 60_000L))
        assertEquals("不到 1 分钟", formatTogetherArchiveDuration(-5_000L))
    }

    @Test
    fun dateAndMetaKeepStartDateAndSameDayTimeRange() {
        val start = wallMs(2026, 12, 30, 20, 14)
        val end = wallMs(2026, 12, 30, 21, 32)
        assertEquals("2026.12.30", formatTogetherArchiveDate(start, zone))
        assertEquals(
            "20:14 – 21:32 · 1 小时 18 分钟",
            formatTogetherArchiveMeta(start, end, 78L * 60_000L, zone),
        )
    }

    @Test
    fun metaHandlesShortSessionsAndCrossMidnight() {
        val shortStart = wallMs(2026, 12, 30, 23, 59)
        assertEquals(
            "23:59 · 不到 1 分钟",
            formatTogetherArchiveMeta(shortStart, shortStart + 20_000L, 20_000L, zone),
        )
        val end = wallMs(2026, 12, 31, 0, 25)
        assertEquals(
            "23:50 – 12.31 00:25 · 35 分钟",
            formatTogetherArchiveMeta(wallMs(2026, 12, 30, 23, 50), end, 35L * 60_000L, zone),
        )
    }

    @Test
    fun memberLineMarksHostAndCollapsesOverflow() {
        val two = listOf(
            TogetherArchiveMember("我的手机", isHost = true),
            TogetherArchiveMember("朋友的手机", isHost = false),
        )
        assertEquals("我的手机（房主）、朋友的手机", togetherArchiveMemberLine(two))

        val seven = (0 until 7).map { index ->
            TogetherArchiveMember("朋友$index", isHost = index == 0)
        }
        val line = togetherArchiveMemberLine(seven)
        assertTrue(line.contains("朋友0（房主）"))
        assertTrue(line.endsWith("等 7 人"))
        assertEquals("房主", togetherArchiveMemberLine(emptyList()))
    }

    @Test
    fun archiveModeLabelsAreHumanReadable() {
        val base = TogetherArchive(
            mode = TogetherListenManager.Mode.P2P,
            startedAtWallMs = 0L,
            endedAtWallMs = 0L,
            durationMs = 0L,
            hostName = "房主",
            members = emptyList(),
            songs = emptyList(),
        )
        assertEquals("跨网直连", base.modeLabel)
        assertEquals("同一 Wi-Fi", base.copy(mode = TogetherListenManager.Mode.LAN).modeLabel)
    }
}
