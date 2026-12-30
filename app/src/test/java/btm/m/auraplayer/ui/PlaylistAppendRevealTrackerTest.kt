package btm.m.auraplayer.ui

import btm.m.auraplayer.data.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistAppendRevealTrackerTest {
    private fun song(id: Long, title: String = "s$id") =
        Song(id = id, title = title, artist = "a", album = "", duration = 1000, uri = "aura://$id", cloud = true)

    @Test fun firstPageNeverReveals() {
        val tracker = PlaylistAppendRevealTracker { 0L }
        tracker.onTracks(listOf(song(1), song(2)))
        assertEquals(-1, tracker.consumeOrder(song(1).key))
    }

    @Test fun appendedSongsRevealInDisplayedSortOrder() {
        var clock = 0L
        val tracker = PlaylistAppendRevealTracker { clock }
        tracker.onTracks(listOf(song(2), song(4)))
        clock = 100L
        // 原始追加 [3, 1]，按歌名排序后新歌落在列表前部与中部。
        tracker.onTracks(listOf(song(1), song(2), song(3), song(4)))
        // 按屏幕上从上到下的首次组合顺序领取：1 -> 0，旧歌不参与，3 -> 1。
        assertEquals(0, tracker.consumeOrder(song(1).key))
        assertEquals(-1, tracker.consumeOrder(song(2).key))
        assertEquals(1, tracker.consumeOrder(song(3).key))
        assertEquals(-1, tracker.consumeOrder(song(4).key))
        assertEquals(-1, tracker.consumeOrder(song(1).key))
    }


    @Test fun prependedPageStillRevealsTopToBottomEvenWhenConsumedBottomUp() {
        val tracker = PlaylistAppendRevealTracker { 0L }
        // 默认倒序：首屏展示 [4,3]，下一页加载后新页 prepend 成 [6,5,4,3]。
        tracker.onTracks(listOf(song(4), song(3)))
        tracker.onTracks(listOf(song(6), song(5), song(4), song(3)))
        // Lazy 列表可能在旧锚点上方从下往上组合：先组合 5 再组合 6。
        assertEquals(1, tracker.consumeOrder(song(5).key))
        assertEquals(0, tracker.consumeOrder(song(6).key))
        assertEquals(-1, tracker.consumeOrder(song(4).key))
        assertEquals(-1, tracker.consumeOrder(song(5).key))
    }

    @Test fun sortSwitchRebuildsBaselineInsteadOfRevealing() {
        val tracker = PlaylistAppendRevealTracker { 0L }
        tracker.onTracks(listOf(song(1), song(2), song(3)))
        // 仅顺序变化（集合不变）：视为排序切换，不能触发揭示。
        tracker.onTracks(listOf(song(3), song(2), song(1)))
        assertEquals(-1, tracker.consumeOrder(song(1).key))
        assertEquals(-1, tracker.consumeOrder(song(3).key))
    }

    @Test fun unfetchedOldRowsExpire() {
        var clock = 0L
        val tracker = PlaylistAppendRevealTracker { clock }
        tracker.onTracks(listOf(song(1)))
        clock = 100L
        tracker.onTracks(listOf(song(1), song(2), song(3)))
        clock = 2_000L
        assertEquals(-1, tracker.consumeOrder(song(2).key))
        assertEquals(-1, tracker.consumeOrder(song(3).key))
    }

    @Test fun expiredPendingIsDroppedBeforeNextPageStartsOrdering() {
        var clock = 0L
        val tracker = PlaylistAppendRevealTracker { clock }
        tracker.onTracks(listOf(song(1)))
        clock = 100L
        tracker.onTracks(listOf(song(1), song(2), song(3)))
        clock = 2_000L
        // 新一页到达时先清掉过期 pending，新页序号从 0 重新开始，而不是接在旧页隐藏行之后。
        tracker.onTracks(listOf(song(1), song(2), song(3), song(4), song(5)))
        assertEquals(-1, tracker.consumeOrder(song(2).key))
        assertEquals(-1, tracker.consumeOrder(song(3).key))
        assertEquals(0, tracker.consumeOrder(song(4).key))
        assertEquals(1, tracker.consumeOrder(song(5).key))
    }
    @Test fun appendAfterRemovalRebuildsBaselineThenNextAppendReveals() {
        val tracker = PlaylistAppendRevealTracker { 0L }
        tracker.onTracks(listOf(song(1), song(2), song(3)))
        // 同一长度但替换了 1 -> 4：不能把 4 当追加揭示，重建基线。
        tracker.onTracks(listOf(song(2), song(3), song(4)))
        assertEquals(-1, tracker.consumeOrder(song(4).key))
        // 下一次纯追加 5，只需要揭示 5。
        tracker.onTracks(listOf(song(2), song(3), song(4), song(5)))
        assertEquals(0, tracker.consumeOrder(song(5).key))
        assertEquals(-1, tracker.consumeOrder(song(4).key))
    }

}
