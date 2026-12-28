package btm.m.auraplayer.ui

import androidx.compose.ui.graphics.Color
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ListenTimeSlot
import btm.m.auraplayer.data.ListeningArchiveSnapshot
import btm.m.auraplayer.data.ListeningSource
import btm.m.auraplayer.data.peakWeekdayOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningStatsCopyTest {
    private fun snapshot(period: ArchivePeriod, dateLabel: String, weekday: Int? = 5) = ListeningArchiveSnapshot(
        period = period,
        sources = setOf(ListeningSource.LOCAL),
        dateLabel = dateLabel,
        totalDurationSec = 7_260L,
        totalPlayCount = 96,
        uniqueTrackCount = 42,
        peakTimeSlot = ListenTimeSlot.EVENING,
        heatmapLevels = List(30) { 1 },
        topSongs = emptyList(),
        topAlbums = emptyList(),
        peakWeekday = weekday,
    )

    @Test
    fun posterCopyFollowsSelectedPeriod() {
        val year = statsPosterCopy(snapshot(ArchivePeriod.YEAR, "2026年"))
        assertEquals("Replay'26", year.headline)
        assertEquals("你的 2026 年度故事", year.subline)
        assertEquals("年度", year.badge)
        assertTrue(year.rankTitle.contains("2026 年度最爱歌手榜"))

        val month = statsPosterCopy(snapshot(ArchivePeriod.MONTH, "2026.12"))
        assertEquals("12", month.headline)
        assertEquals("2026.12 月度报告", month.subline)
        assertEquals("月度", month.badge)
        assertEquals("本月最常听", month.topSongLabel)

        val week = statsPosterCopy(snapshot(ArchivePeriod.WEEK, "12.22 — 12.28"))
        assertEquals("WEEKLY", week.headline)
        assertEquals("12.22 — 12.28", week.subline)
        assertEquals("本周", week.badge)
        assertEquals("本周循环", week.topSongLabel)
        assertEquals("本周最爱歌手榜", week.rankTitle)
    }

    @Test
    fun posterWatermarkFollowsPeriod() {
        assertEquals("2026", statsPosterWatermark(ArchivePeriod.YEAR, statsPosterCopy(snapshot(ArchivePeriod.YEAR, "2026年")), "2026年"))
        assertEquals("12", statsPosterWatermark(ArchivePeriod.MONTH, statsPosterCopy(snapshot(ArchivePeriod.MONTH, "2026.12")), "2026.12"))
        assertEquals("WEEK", statsPosterWatermark(ArchivePeriod.WEEK, statsPosterCopy(snapshot(ArchivePeriod.WEEK, "12.22 — 12.28")), "12.22 — 12.28"))
    }

    @Test
    fun posterThemesUseDistinctPeriodPalettes() {
        val year = statsPosterTheme(ArchivePeriod.YEAR)
        val month = statsPosterTheme(ArchivePeriod.MONTH)
        val week = statsPosterTheme(ArchivePeriod.WEEK)
        assertNotEquals(year.bgTop, month.bgTop)
        assertNotEquals(month.bgTop, week.bgTop)
        assertNotEquals(year.headlineSize, month.headlineSize)
        assertTrue(month.headlineSize > year.headlineSize)
    }

    @Test
    fun activeTimeUsesPeakWeekdayAndSlot() {
        val data = snapshot(ArchivePeriod.WEEK, "12.22 — 12.28", weekday = 5)
        assertEquals("周五 夜晚", statsActiveTimeLabel(data))
        assertEquals("FRIDAY · EVENING", statsActiveTimeEnglish(data))
        assertNull(peakWeekdayOf(LongArray(7)))
        assertEquals(2, peakWeekdayOf(longArrayOf(10, 500, 300, 0, 0, 0, 0)))
        assertEquals(7, peakWeekdayOf(longArrayOf(0, 0, 0, 0, 0, 20, 80)))
    }

    @Test
    fun edgeFadeStopsAreMoreTransparentAtOuterEdgeAndReverseOnEndSide() {
        val start = homeEdgeFadeStops(1f)
        assertEquals(0f, start.first().first, 0.0001f)
        assertEquals(0f, start.first().second.alpha, 0.0001f)
        assertEquals(1f, start.last().first, 0.0001f)
        assertEquals(1f, start.last().second.alpha, 0.0001f)
        assertTrue(start[1].second.alpha > 0f && start[1].second.alpha < 1f)
        assertTrue(start.toList().zipWithNext().all { pair -> pair.first.second.alpha <= pair.second.second.alpha })

        val end = homeEdgeFadeStops(1f, reverse = true)
        assertEquals(1f, end.first().second.alpha, 0.0001f)
        assertEquals(0f, end.last().second.alpha, 0.0001f)

        // 两侧停靠点必须都按升序排列，且左右完全镜像、alpha 分布一致。
        assertTrue(start.toList().zipWithNext().all { pair -> pair.first.first < pair.second.first })
        assertTrue(end.toList().zipWithNext().all { pair -> pair.first.first < pair.second.first })
        assertEquals(start.size, end.size)
        val last = start.lastIndex
        for (index in start.indices) {
            val mirrored = start[last - index]
            assertEquals(1f - mirrored.first, end[index].first, 0.0001f)
            assertEquals(mirrored.second.alpha, end[index].second.alpha, 0.0001f)
        }

        val inactive = homeEdgeFadeStops(0f)
        assertTrue(inactive.all { it.second.alpha == 1f })
        assertEquals(32, HOME_EDGE_FADE_WIDTH_DP)
    }
}
