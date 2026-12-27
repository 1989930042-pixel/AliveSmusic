package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceSnapshotTest {
    private fun localSong(id: Long, uri: String = "content://media/external_primary/audio/media/$id") =
        Song(id, "Track $id", "Artist", "Album", uri = uri)

    @Test fun songAndSearchHitKeysAreStableAndProviderScoped() {
        val local = localSong(1)
        val netease = Song(2, "Track", "Artist", "Album", uri = "aura://netease/2", cloud = true)
        val qq = Song(3, "Track", "Artist", "Album", uri = "aura://qq/3", cloud = true, provider = PROVIDER_QQ)
        val kugou = Song(4, "Track", "Artist", "Album", uri = "https://example.com/song/abcdef?x=1", cloud = true, provider = PROVIDER_KUGOU)
        assertEquals("local:content://media/external_primary/audio/media/1", local.key)
        assertEquals("cloud:2", netease.key)
        assertEquals("cloud:qq:3", qq.key)
        assertEquals("cloud:kugou:abcdef", kugou.key)
        // key 在构造时缓存：重复访问返回同一个字符串实例，copy 新 uri 后重新计算。
        assertSame(local.key, local.key)
        assertSame(kugou.key, kugou.key)
        assertEquals("cloud:kugou:newhash", kugou.copy(uri = "https://example.com/song/newhash").key)

        val hit = MusicSearchHit(9, SearchCategory.SONG, "Title", "Artist", song = netease)
        assertEquals("cloud:SONG:9", hit.key)
        assertSame(hit.key, hit.key)
        assertTrue(MusicSearchHit(9, SearchCategory.SONG, "Title", "Artist", song = local, cloud = false)
            .key.startsWith("local:external_primary:SONG:"))
    }

    @Test fun playbackHistorySnapshotParsesBothPrefixesAndIgnoresOtherPrefs() {
        val snapshot = parsePlaybackHistorySnapshot(mapOf(
            "recent.cloud:11" to 123L,
            "count.cloud:11" to 4,
            "recent.local:foo" to 99,
            "count.local:foo" to 2L,
            "favorites" to setOf("cloud:11"),
            "playlists" to "[]",
        ))
        assertEquals(mapOf("cloud:11" to 123L, "local:foo" to 99L), snapshot.recent)
        assertEquals(mapOf("cloud:11" to 4, "local:foo" to 2), snapshot.counts)
    }

    @Test fun mergeRecentSongsCrossesStoresAndDeduplicatesByKey() {
        val first = localSong(1)
        val second = localSong(2)
        val third = localSong(3)
        val merged = mergeRecentSongs(
            profileRecent = listOf(second, first),
            localSongs = listOf(third, first, second),
            recentTimes = mapOf(second.key to 100L, first.key to 500L, third.key to 0L),
        )
        // 听歌档案顺序优先；本地历史中未出现的 second 保留首位，first 已存在不再重复，未播放的 third 不进入。
        assertEquals(listOf(second, first), merged)
    }
}
