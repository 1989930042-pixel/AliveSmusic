package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CollectionLocateLogicTest {
    @Test
    fun rowKeyMatchesPlainRankAndMultiColumnRows() {
        assertTrue(collectionLocateRowKeyMatches("song:42", "song:42"))
        assertTrue(collectionLocateRowKeyMatches("rank-song:42", "song:42"))
        assertTrue(collectionLocateRowKeyMatches("row:song:1|song:42|song:7", "song:42"))
        assertFalse(collectionLocateRowKeyMatches("row:song:1|song:7", "song:42"))
        assertFalse(collectionLocateRowKeyMatches("playlist_hero", "song:42"))
        assertFalse(collectionLocateRowKeyMatches(null, "song:42"))
    }

    @Test
    fun rowColumnsFollowsRankAndReorderSingleColumnBranches() {
        assertEquals(1, collectionLocateRowColumns(2, listeningRank = true, canReorder = false, selectionMode = false))
        assertEquals(1, collectionLocateRowColumns(1, listeningRank = false, canReorder = true, selectionMode = false))
        assertEquals(1, collectionLocateRowColumns(2, listeningRank = false, canReorder = true, selectionMode = true))
        assertEquals(2, collectionLocateRowColumns(3, listeningRank = false, canReorder = true, selectionMode = false))
        assertEquals(2, collectionLocateRowColumns(2, listeningRank = false, canReorder = false, selectionMode = false))
    }

    @Test
    fun targetItemIndexSkipsHeroUploadAndMultiColumnRows() {
        // 普通两列歌单：第 5 首（index 4）位于第 2 个歌曲行（index 2），前面还有 hero。
        assertEquals(3, collectionLocateTargetItemIndex(4, 2, listeningRank = false, canReorder = false, selectionMode = false, hasUploadProgress = false))
        // 网盘上传进度占一个 item，整体后移一位。
        assertEquals(4, collectionLocateTargetItemIndex(4, 2, listeningRank = false, canReorder = false, selectionMode = false, hasUploadProgress = true))
        // 排行榜单列：第 5 首位于第 5 个歌曲行，索引为 hero(1) + 行偏移(4)。
        assertEquals(5, collectionLocateTargetItemIndex(4, 2, listeningRank = true, canReorder = false, selectionMode = false, hasUploadProgress = false))
        // 未命中当前歌曲时不定位。
        assertEquals(-1, collectionLocateTargetItemIndex(-1, 2, listeningRank = false, canReorder = false, selectionMode = false, hasUploadProgress = false))
    }
}
