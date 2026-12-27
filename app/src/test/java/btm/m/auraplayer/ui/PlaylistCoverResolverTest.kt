package btm.m.auraplayer.ui

import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.SongSort
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistCoverResolverTest {
    private fun song(id: Long, title: String, artwork: String) = Song(
        id = id,
        title = title,
        artist = "a",
        album = "",
        duration = 1000,
        uri = "aura://$id",
        artwork = artwork,
        cloud = true,
    )

    @Test fun coverFollowsCurrentSortAndReverseOrderForEveryPlaylist() {
        val songs = listOf(
            song(1, "b", "cover-b"),
            song(2, "a", "cover-a"),
            song(3, "c", ""),
        )
        // 默认排序 + 默认倒序：展示顺序为 [c(无封面), a, b]，跳过空封面取 a。
        assertEquals(
            "cover-a",
            resolvePlaylistCoverUri(
                officialArtwork = "official",
                rawTracks = songs,
                sort = SongSort.DEFAULT,
                reverseOrder = true,
                reversedPaging = false,
            ),
        )
        // 标题升序 + 默认倒序：展示顺序 [c, b, a]，首张非空封面是 b。
        assertEquals(
            "cover-b",
            resolvePlaylistCoverUri(
                officialArtwork = "official",
                rawTracks = songs,
                sort = SongSort.TITLE_ASC,
                reverseOrder = true,
                reversedPaging = false,
            ),
        )
        // 关闭倒序后标题升序展示 [a, b, c]，首张非空封面是 a。
        assertEquals(
            "cover-a",
            resolvePlaylistCoverUri(
                officialArtwork = "official",
                rawTracks = songs,
                sort = SongSort.TITLE_ASC,
                reverseOrder = false,
                reversedPaging = false,
            ),
        )
    }

    @Test fun coverRespectsReversedPagingOrderLikeDetailList() {
        val paged = listOf(song(3, "c", "cover-c"), song(2, "b", "cover-b"), song(1, "a", "cover-a"))
        // 倒序分页已存成默认倒序展示顺序，不应再反转。
        assertEquals(
            "cover-c",
            resolvePlaylistCoverUri(
                officialArtwork = "",
                rawTracks = paged,
                sort = SongSort.DEFAULT,
                reverseOrder = true,
                reversedPaging = true,
            ),
        )
        // 切到正序展示时首曲为 a。
        assertEquals(
            "cover-a",
            resolvePlaylistCoverUri(
                officialArtwork = "",
                rawTracks = paged,
                sort = SongSort.DEFAULT,
                reverseOrder = false,
                reversedPaging = true,
            ),
        )
    }

    @Test fun coverFallsBackToOfficialWhenSongsHaveNoArtwork() {
        val songs = listOf(song(1, "a", ""), song(2, "b", " "))
        assertEquals(
            "official",
            resolvePlaylistCoverUri("official", songs, SongSort.DEFAULT, false, false),
        )
        // 列表为空（歌曲未加载）同样回退官方封面兜底。
        assertEquals(
            "official",
            resolvePlaylistCoverUri("official", emptyList(), SongSort.DEFAULT, true, false),
        )
    }

    @Test fun regularPlaylistAlsoUsesFirstTrackCoverOverOfficialArtwork() {
        val songs = listOf(song(1, "a", "track-cover"))
        // V3.9.78 起普通歌单不再保留官方封面，固定使用当前排序第一首歌曲封面。
        assertEquals(
            "track-cover",
            resolvePlaylistCoverUri("official", songs, SongSort.DEFAULT, true, false),
        )
        // 没有歌曲封面时才用官方封面兜底。
        assertEquals(
            "official",
            resolvePlaylistCoverUri("official", listOf(song(1, "a", "")), SongSort.DEFAULT, true, false),
        )
    }

    @Test fun duplicateTracksAreDeduplicatedBeforePickingCover() {
        val duplicate = song(1, "a", "cover-a")
        val songs = listOf(duplicate, duplicate.copy(artwork = "cover-dup"))
        assertEquals(
            "cover-a",
            resolvePlaylistCoverUri("", songs, SongSort.TITLE_ASC, reverseOrder = false, reversedPaging = false),
        )
    }
}