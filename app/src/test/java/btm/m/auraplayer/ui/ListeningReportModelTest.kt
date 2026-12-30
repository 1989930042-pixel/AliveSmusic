package btm.m.auraplayer.ui

import btm.m.auraplayer.data.ArchiveArtistStat
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ArchivePlaylistStat
import btm.m.auraplayer.data.ArchiveSongStat
import btm.m.auraplayer.data.ListenTimeSlot
import btm.m.auraplayer.data.ListeningArchiveSnapshot
import btm.m.auraplayer.data.ListeningMbtiAnalyzer
import btm.m.auraplayer.data.ListeningSource
import btm.m.auraplayer.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningReportModelTest {
    private fun song(id: Long, title: String) = Song(
        id = id,
        title = title,
        artist = "Artist $id",
        album = "Album $id",
        duration = 200_000L,
        uri = "aura://test/$id",
        artwork = "",
        cloud = true,
    )

    private fun snapshot(
        period: ArchivePeriod = ArchivePeriod.YEAR,
        dateLabel: String = "2026年",
        heatmap: List<Int> = List(30) { index -> if (index < 18) 2 else 0 },
        withTopData: Boolean = true,
    ): ListeningArchiveSnapshot {
        val topSong = ArchiveSongStat(song(1, "First Song"), ListeningSource.LOCAL, 398, 12_000L)
        return ListeningArchiveSnapshot(
            period = period,
            sources = setOf(ListeningSource.LOCAL),
            dateLabel = dateLabel,
            totalDurationSec = 704_760L,
            totalPlayCount = 3_359,
            uniqueTrackCount = 38,
            peakTimeSlot = ListenTimeSlot.LATE_NIGHT,
            heatmapLevels = heatmap,
            topSongs = if (withTopData) listOf(topSong) else emptyList(),
            topAlbums = emptyList(),
            topArtists = if (withTopData) {
                listOf(
                    ArchiveArtistStat(
                        key = "local:artist:1",
                        name = "Artist 1",
                        artwork = "",
                        source = ListeningSource.LOCAL,
                        playCount = 520,
                        durationSec = 24_000L,
                        representativeSong = topSong.song,
                    ),
                )
            } else {
                emptyList()
            },
            topPlaylists = if (withTopData) {
                listOf(
                    ArchivePlaylistStat(
                        key = "local:playlist:1",
                        title = "循环歌单",
                        artwork = "",
                        source = ListeningSource.LOCAL,
                        playCount = 620,
                        durationSec = 30_000L,
                        representativeSong = topSong.song,
                    ),
                )
            } else {
                emptyList()
            },
            peakWeekday = 5,
        )
    }

    @Test
    fun fullSnapshotIncludesEveryReportPageInOrder() {
        val data = snapshot()
        val pages = buildListeningReportPages(data, ListeningMbtiAnalyzer.analyze(data))
        assertEquals(
            listOf(
                ListeningReportPageKind.OPENING,
                ListeningReportPageKind.DURATION,
                ListeningReportPageKind.TOP_SONG,
                ListeningReportPageKind.TOP_ARTIST,
                ListeningReportPageKind.COLLECTION,
                ListeningReportPageKind.RHYTHM,
                ListeningReportPageKind.MBTI,
                ListeningReportPageKind.CLOSING,
            ),
            pages,
        )
    }

    @Test
    fun sparseSnapshotSkipsPagesWithoutData() {
        val data = snapshot(withTopData = false)
        assertEquals(
            listOf(
                ListeningReportPageKind.OPENING,
                ListeningReportPageKind.DURATION,
                ListeningReportPageKind.RHYTHM,
                ListeningReportPageKind.CLOSING,
            ),
            buildListeningReportPages(data, null),
        )
        assertEquals(
            listOf(
                ListeningReportPageKind.OPENING,
                ListeningReportPageKind.DURATION,
                ListeningReportPageKind.RHYTHM,
                ListeningReportPageKind.MBTI,
                ListeningReportPageKind.CLOSING,
            ),
            buildListeningReportPages(data, ListeningMbtiAnalyzer.analyze(data)),
        )
    }

    @Test
    fun figuresAndHeaderFollowSnapshotPeriod() {
        val data = snapshot()
        assertEquals("11,746", formatReportNumber(reportMinutes(data)))
        assertEquals("3,359", formatReportNumber(data.totalPlayCount.toLong()))
        assertEquals(18, reportListeningDays(data))
        assertEquals(30, reportHeatmapCells(data).size)
        assertEquals(0, reportHeatmapCells(data).last())

        assertEquals("AliveSmusic 2026 年度听歌报告", reportHeaderTitle(data))
        assertEquals("AliveSmusic Annual Report 2026", reportHeaderSubtitle(data))

        val week = snapshot(period = ArchivePeriod.WEEK, dateLabel = "12.22 — 12.28")
        assertEquals("AliveSmusic 本周听歌报告", reportHeaderTitle(week))
        assertEquals("AliveSmusic Weekly Report", reportHeaderSubtitle(week))
    }

    @Test
    fun reportVisualStyleVariesByPeriodAndMotionTone() {
        val week = reportVisualStyle(ArchivePeriod.WEEK)
        val month = reportVisualStyle(ArchivePeriod.MONTH)
        val year = reportVisualStyle(ArchivePeriod.YEAR)
        assertEquals(ReportPeriodTone.WEEKLY, week.tone)
        assertEquals(ReportPeriodTone.MONTHLY, month.tone)
        assertEquals(ReportPeriodTone.YEARLY, year.tone)
        assertTrue(week.editorial.not())
        assertTrue(month.editorial)
        assertNotEquals(week.cardRadius, month.cardRadius)
        assertNotEquals(month.cardRadius, year.cardRadius)
        assertEquals("WEEKLY", week.badge)
        assertEquals("MONTHLY", month.badge)
        assertEquals("ANNUAL", year.badge)
    }
}
