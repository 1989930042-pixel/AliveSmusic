package btm.m.auraplayer.data

import org.junit.Assert.*
import org.junit.Test

class HomeLibraryTest {
    private fun song(id: Long, album: Long, artist: Long, added: Long = 2000, volume: String = "external_primary") =
        Song(id, "Track $id", "Artist $artist", "Album $album", albumId = album, artistId = artist,
            uri = "content://media/$volume/audio/media/$id", added = added, track = id.toInt(), volume = volume)

    @Test fun recentSectionsUseAddedDateAndIncludeTheFullAlbum() {
        val old = song(1, 10, 20, 500)
        val new = song(2, 10, 20, 2500)
        val latest = song(3, 11, 21, 3000)
        val home = HomeLibrary.from(listOf(old, new, latest), emptySet(), emptyMap(), emptyMap(), 1000, 100000)
        assertEquals(listOf(latest, new), home.added)
        assertEquals(listOf("Album 11", "Album 10"), home.recentAlbums.map { it.title })
        assertEquals(listOf(old, new), home.recentAlbums[1].songs)
        assertTrue(home.topAlbums.isEmpty())
    }

    @Test fun topSectionsUseRealPlayCountsAndSuggestionsExcludeRecentlyPlayedSongs() {
        val first = song(1, 10, 20)
        val second = song(2, 11, 21)
        val third = song(3, 12, 22)
        val home = HomeLibrary.from(listOf(first, second, third), setOf(second.key),
            mapOf(first.key to 90000L, second.key to 150000L), mapOf(first.key to 2, second.key to 8), 0, 100000)
        assertEquals(listOf(second, first), home.history)
        assertEquals(listOf(second, first), home.mostPlayed)
        assertEquals(listOf("Album 11", "Album 10"), home.topAlbums.map { it.title })
        assertEquals(listOf(first, third), home.suggestionPool)
        assertEquals(listOf(second), home.favorites)
    }

    @Test fun albumAndArtistIdsFromDifferentVolumesAreNotMerged() {
        val first = song(1, 10, 20)
        val second = song(1, 10, 20, volume = "abcd-1234")
        val home = HomeLibrary.from(listOf(first, second), emptySet(), emptyMap(), emptyMap(), 0, 100000)
        assertEquals(2, home.recentAlbums.size)
        assertEquals(2, home.recentArtists.size)
        assertEquals(listOf(first), home.recentAlbums.first().songs)
    }

    @Test fun artistsAndAlbumsKeepFullCatalogAndStableTieOrder() {
        val a1 = song(1, 10, 7, added = 100)
        val a2 = song(2, 11, 7, added = 300)
        val a3 = song(3, 10, 7, added = 200)
        val b = song(4, 12, 8, added = 100)
        val home = HomeLibrary.from(
            listOf(a1, a2, a3, b), emptySet(),
            emptyMap(), mapOf(a1.key to 1, b.key to 3), 0, 100000,
        )
        // 同 added 时保持输入顺序；最近添加的专辑按首次命中的歌曲顺序排列。
        assertEquals(listOf(a2, a3, a1, b), home.added)
        assertEquals(listOf("Album 11", "Album 10", "Album 12"), home.recentAlbums.map { it.title })
        assertEquals(listOf(a1, a3), home.recentAlbums[1].songs)
        // 最近艺人带完整曲目，不只包含榜单命中的那几首。
        assertEquals(listOf(a1, a2, a3, b), home.recentArtists.flatMap { it.songs })
        // 最多播放榜按真实次数排序，艺人也带完整目录。
        assertEquals(listOf(b, a1), home.mostPlayed)
        assertEquals(listOf(b), home.topArtists[0].songs)
        assertEquals(listOf(a1, a2, a3), home.topArtists[1].songs)
    }

    @Test fun mostPlayedIsCappedAtOneHundredAndEmptyLibraryIsSafe() {
        val songs = (1L..105L).map { song(it, it, it) }
        val counts = songs.associate { it.key to it.id.toInt() }
        val home = HomeLibrary.from(songs, emptySet(), emptyMap(), counts, 100000, 100000)
        assertEquals(100, home.mostPlayed.size)
        assertEquals(105L, home.mostPlayed.first().id)
        assertEquals(6L, home.mostPlayed.last().id)

        val empty = HomeLibrary.from(emptyList(), emptySet(), emptyMap(), emptyMap(), 0, 100000)
        assertTrue(empty.history.isEmpty())
        assertTrue(empty.added.isEmpty())
        assertTrue(empty.suggestionPool.isEmpty())
    }
}
