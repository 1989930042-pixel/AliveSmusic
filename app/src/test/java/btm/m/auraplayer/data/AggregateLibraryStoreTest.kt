package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AggregateLibraryStoreTest {
    private fun song(id: Long, provider: String, title: String, uri: String) = Song(
        id = id,
        title = title,
        artist = "Artist",
        album = "Album",
        albumId = 10L,
        artistId = 20L,
        duration = 180_000L,
        uri = uri,
        artwork = "https://example.com/$id.jpg",
        cloud = true,
        provider = provider,
    )

    @Test fun mergeFavoriteSongsKeepsDifferentSourcesAndDeduplicates() {
        val kugou = song(1L, "kugou", "Kugou Song", "https://kugou/1")
        val qq = song(2L, "qq", "QQ Song", "https://qq/2")
        val (merged, added) = mergeFavoriteSongs(listOf(kugou), listOf(kugou, qq))
        assertEquals(1, added)
        assertEquals(listOf(qq.key, kugou.key), merged.map { it.key })
        assertTrue(merged[0].title == "QQ Song")
        assertTrue(merged[1].title == "Kugou Song")
    }

    @Test fun mergePlaylistsAddsNewPlaylistsAndMergesSongsWithoutDuplicates() {
        val a = song(1L, "kugou", "A", "https://kugou/a")
        val b = song(2L, "qq", "B", "https://qq/b")
        val existing = AggregatePlaylist(id = "p1", name = "旧歌单", songs = listOf(a), createdAt = 100L)
        val incoming = AggregatePlaylist(id = "p1", name = "新歌单", songs = listOf(a, b), artwork = "cover", createdAt = 0L)
        val fresh = AggregatePlaylist(id = "p2", name = "收藏歌单", songs = listOf(b), provider = "qq")
        val (merged, added) = mergePlaylists(listOf(existing), listOf(incoming, fresh))
        assertEquals(1, added)
        assertEquals(2, merged.size)
        assertEquals(listOf(a.key, b.key), merged[0].songs.map { it.key })
        assertEquals("cover", merged[0].artwork)
        assertEquals(100L, merged[0].createdAt)
        assertEquals("p2", merged[1].id)
    }

    @Test fun aggregateDataJsonRoundTripPreservesSongSnapshotAndCrossSourcePlaylists() {
        val kugou = song(1L, "kugou", "Kugou Song", "https://kugou/1")
        val qq = song(2L, "qq", "QQ Song", "https://qq/2")
        val data = AggregateData(
            favoriteSongs = listOf(kugou, qq),
            createdPlaylists = listOf(AggregatePlaylist("c1", "混合歌单", songs = listOf(kugou, qq))),
            collectedPlaylists = listOf(AggregatePlaylist("r1", "他人歌单", provider = "kugou", cloudId = 9L)),
            collectedAlbums = listOf(
                AggregateAlbum(
                    key = "cloud:album:qq:42",
                    album = CatalogAlbum(
                        id = 42L,
                        title = "专辑",
                        artwork = "cover",
                        artistId = 7L,
                        artist = "歌手",
                        count = 1,
                        provider = "qq",
                        remoteId = "42",
                        tracks = listOf(qq),
                    ),
                    songs = listOf(qq),
                ),
            ),
        )
        val decoded = decodeAggregateData(encodeAggregateData(data))
        assertEquals(2, decoded.favoriteSongs.size)
        assertEquals(listOf("kugou", "qq"), decoded.favoriteSongs.map { it.provider })
        assertEquals("Kugou Song", decoded.favoriteSongs[0].title)
        assertEquals("https://kugou/1", decoded.favoriteSongs[0].uri)
        assertEquals(180_000L, decoded.favoriteSongs[0].duration)
        assertEquals(listOf(kugou.key, qq.key), decoded.createdPlaylists.single().songs.map { it.key })
        assertEquals(9L, decoded.collectedPlaylists.single().cloudId)
        val album = decoded.collectedAlbums.single()
        assertNotNull(album)
        assertEquals("专辑", album.album.title)
        assertEquals("qq", album.album.provider)
        assertEquals(qq.key, album.songs.single().key)
        assertFalse(decoded.favoriteSongs.isEmpty())
    }

    @Test fun bottomNavigationIncludesAggregateWithStableLegacyOrdinals() {
        assertEquals(0, BottomNavigationTab.HOME.ordinal)
        assertEquals(1, BottomNavigationTab.CLOUD.ordinal)
        assertEquals(2, BottomNavigationTab.LOCAL.ordinal)
        assertEquals(3, BottomNavigationTab.MY.ordinal)
        assertEquals(4, BottomNavigationTab.GUESS.ordinal)
        assertTrue(BottomNavigationTab.AGGREGATE in BottomNavigationTab.defaults)
        assertEquals("aggregate", BottomNavigationTab.AGGREGATE.key)
    }
}