package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudPlaylistPagingTest {
    @Test fun reversePagingStartsAtLastPageBoundary() {
        // 743 首网易云歌单：首屏从 700 开始取最后 43 首，随后逐页向前取。
        assertEquals(700, CloudPlaylistPaging.initialOffset(743, provider = "", reversed = true))
        assertEquals(0, CloudPlaylistPaging.initialOffset(100, provider = "", reversed = true))
        assertEquals(100, CloudPlaylistPaging.initialOffset(101, provider = "", reversed = true))
        // 酷狗每页 50，末页起点也必须是整页边界。
        assertEquals(700, CloudPlaylistPaging.initialOffset(743, provider = PROVIDER_KUGOU, reversed = true))
        assertEquals(0, CloudPlaylistPaging.initialOffset(743, provider = "", reversed = false))
    }

    @Test fun reversePagingMovesBackwardUntilZero() {
        assertEquals(600, CloudPlaylistPaging.nextReverseOffset(700, provider = ""))
        assertEquals(650, CloudPlaylistPaging.nextReverseOffset(700, provider = PROVIDER_KUGOU))
        assertEquals(0, CloudPlaylistPaging.nextReverseOffset(0, provider = ""))
        assertEquals(0, CloudPlaylistPaging.nextReverseOffset(20, provider = PROVIDER_KUGOU))
    }

    @Test fun reversePageIsFlippedBeforeAppendingToBottom() {
        val firstPage = listOf("a", "b", "c")
        assertEquals(listOf("c", "b", "a"), CloudPlaylistPaging.pageItemsForDisplay(firstPage, reversedPaging = true))
        assertEquals(listOf("a", "b", "c"), CloudPlaylistPaging.pageItemsForDisplay(firstPage, reversedPaging = false))
    }

    @Test fun appendPageDeduplicatesAndAppendsInSinglePass() {
        val existing = listOf("a", "b")
        val incoming = listOf("c", "b", "d", "c")
        val (added, merged) = CloudPlaylistPaging.appendPage(existing, incoming) { it }
        assertEquals(listOf("c", "d"), added)
        assertEquals(listOf("a", "b", "c", "d"), merged)
    }

    @Test fun appendPageWithNoNewItemsKeepsExistingListInstance() {
        val existing = listOf("a", "b")
        val (added, merged) = CloudPlaylistPaging.appendPage(existing, listOf("b", "a")) { it }
        assertEquals(emptyList<String>(), added)
        assertSame(existing, merged)
    }

    @Test fun reverseHasMoreKeepsFetchingUntilZeroPageIsFetched() {
        // 120 首：首屏 offset=100 的下一页是 0，但 offset=0 这一页还必须继续取。
        assertTrue(CloudPlaylistPaging.reverseHasMore(100))
        assertFalse(CloudPlaylistPaging.reverseHasMore(0))
        // 多页场景逐页判断，确保 743 首最终会走到 0。
        var offset = CloudPlaylistPaging.initialOffset(743, provider = "", reversed = true)
        var pages = 0
        while (true) {
            pages++
            if (!CloudPlaylistPaging.reverseHasMore(offset)) break
            offset = CloudPlaylistPaging.nextReverseOffset(offset, provider = "")
        }
        assertEquals(8, pages)
        assertEquals(0, offset)
    }

    @Test fun shiftedOffsetFollowsLikedStatusChanges() {
        assertEquals(201, CloudPlaylistPaging.shiftedOffset(200, hasMore = true, delta = 1))
        assertEquals(99, CloudPlaylistPaging.shiftedOffset(100, hasMore = true, delta = -1))
        assertEquals(0, CloudPlaylistPaging.shiftedOffset(0, hasMore = true, delta = -1))
        assertEquals(100, CloudPlaylistPaging.shiftedOffset(100, hasMore = false, delta = 1))
    }
}
