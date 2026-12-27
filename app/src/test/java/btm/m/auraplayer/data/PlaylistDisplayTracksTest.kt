package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class PlaylistDisplayTracksTest {
    private fun song(id: Long, title: String) =
        Song(id = id, title = title, artist = "a", album = "", duration = 1000, uri = "aura://$id", cloud = true)

    @Test fun reversedPagedSongsAreNotDoubleReversedOnDefaultDisplay() {
        val raw = listOf(song(3, "c"), song(2, "b"), song(1, "a"))
        // 倒序分页已把 songs 存成官方倒序；默认倒序展示应原样使用。
        assertEquals(listOf(3L, 2L, 1L), playlistDisplayTracks(raw, SongSort.DEFAULT, reversed = true, reversedPaging = true).map { it.id })
        // 关掉倒序时还原为官方正序。
        assertEquals(listOf(1L, 2L, 3L), playlistDisplayTracks(raw, SongSort.DEFAULT, reversed = false, reversedPaging = true).map { it.id })
    }

    @Test fun reversedPagingPreservesOtherSortSemantics() {
        val raw = listOf(song(3, "b"), song(2, "c"), song(1, "a"))
        // 官方正序基准 [1:a, 2:c, 3:b]；按标题升序并默认倒序 -> [2:c, 3:b, 1:a]。
        assertEquals(
            listOf(2L, 3L, 1L),
            playlistDisplayTracks(raw, SongSort.TITLE_ASC, reversed = true, reversedPaging = true).map { it.id },
        )
    }

    @Test fun defaultDisplayUsesZeroCopyViews() {
        val raw = listOf(song(3, "c"), song(2, "b"), song(1, "a"))
        assertSame(raw, playlistDisplayTracks(raw, SongSort.DEFAULT, reversed = true, reversedPaging = true))
        assertSame(raw, playlistDisplayTracks(raw, SongSort.DEFAULT, reversed = false, reversedPaging = false))
        val reversedView = playlistDisplayTracks(raw, SongSort.DEFAULT, reversed = false, reversedPaging = true)
        assertEquals(listOf(1L, 2L, 3L), reversedView.map { it.id })
    }
}
