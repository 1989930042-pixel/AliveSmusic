package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListeningMbtiTest {
    private fun song(id: Long, title: String, artist: String) = Song(
        id = id,
        title = title,
        artist = artist,
        album = "Album $id",
        duration = 200_000L,
        uri = "aura://netease/$id",
        cloud = true,
    )

    @Test
    fun analyzeProducesFourAxesAndDeterministicType() {
        val topSong = ArchiveSongStat(song(1, "One Last Time", "Ariana Grande"), ListeningSource.QQ, 12, 2_000L)
        val snapshot = ListeningArchiveSnapshot(
            period = ArchivePeriod.YEAR,
            sources = setOf(ListeningSource.LOCAL, ListeningSource.QQ, ListeningSource.KUGOU),
            dateLabel = "2026年",
            totalDurationSec = 36_000L,
            totalPlayCount = 40,
            uniqueTrackCount = 24,
            peakTimeSlot = ListenTimeSlot.LATE_NIGHT,
            heatmapLevels = List(30) { if (it % 3 == 0) 3 else 1 },
            topSongs = listOf(topSong),
            topAlbums = emptyList(),
            topArtists = listOf(
                ArchiveArtistStat(
                    key = "qq:artist:1", name = "Ariana Grande", artwork = "", source = ListeningSource.QQ,
                    playCount = 16, durationSec = 3_000L, representativeSong = topSong.song,
                ),
            ),
            topPlaylists = listOf(
                ArchivePlaylistStat(
                    key = "qq:playlist:1", title = "超好听的英文歌", artwork = "", source = ListeningSource.QQ,
                    playCount = 20, durationSec = 4_000L, representativeSong = topSong.song,
                ),
            ),
        )
        val result = ListeningMbtiAnalyzer.analyze(snapshot)
        assertEquals(4, result.axes.size)
        assertEquals(4, result.type.length)
        assertTrue(result.axes.all { it.percentA in 1..99 })
        assertEquals(result, ListeningMbtiAnalyzer.analyze(snapshot))
        assertTrue(result.analysis.any { it.contains("超好听的英文歌") })
        assertTrue(result.analysis.any { it.contains("Ariana Grande") })
        assertFalse(result.title.isBlank())
    }

    @Test
    fun extendedSourcesArePartOfAllSources() {
        assertTrue(ListeningSource.SODA in ListeningSource.ALL_SET)
        assertTrue(ListeningSource.BODIAN in ListeningSource.ALL_SET)
        assertTrue(ListeningSource.KUWO in ListeningSource.ALL_SET)
        val record = ListeningProfileRecord(
            id = "id", source = ListeningSource.SODA, songKey = "cloud:soda:123", songId = 123,
            title = "Song", artist = "Artist", album = "Album", albumId = 0, artistId = 0,
            albumRemoteId = "", artwork = "", uri = "aura://soda/123", durationSec = 200, playedSec = 200,
            timestampMs = 1L, playlistKey = "cloud:soda:playlist:9", playlistTitle = "My Playlist",
        )
        assertEquals(PROVIDER_SODA, record.toSong().provider)
        assertTrue(record.toSong().cloud)
    }
}
