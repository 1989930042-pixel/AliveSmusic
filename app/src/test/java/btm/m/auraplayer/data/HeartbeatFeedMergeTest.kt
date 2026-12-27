package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartbeatFeedMergeTest {
    private fun song(id: Long) = Song(id, "Track $id", "Artist", "Album", uri = "cloud://$id", cloud = true)

    @Test
    fun failureReturnsNullSoPageShowsRetry() {
        assertNull(HeartbeatFeedMerge.append(listOf(song(1)), null))
    }

    @Test
    fun newSongsAreAppendedDedupedAndKeepOrder() {
        val seen = listOf(song(1), song(2))
        val merged = HeartbeatFeedMerge.append(seen, listOf(song(2), song(3), song(3), song(4)))!!
        assertEquals(listOf(1L, 2L, 3L, 4L), merged.map { it.id })
    }

    @Test
    fun emptyFreshShufflesExistingTailSoListNeverEnds() {
        val seen = (1L..30L).map { song(it) }
        val merged = HeartbeatFeedMerge.append(seen, emptyList())!!
        assertEquals(30 + HeartbeatFeedMerge.FALLBACK_TAKE, merged.size)
        assertEquals(seen, merged.take(30))
        val tailIds = merged.drop(30).map { it.id }
        assertEquals(HeartbeatFeedMerge.FALLBACK_TAKE, tailIds.size)
        assertEquals(HeartbeatFeedMerge.FALLBACK_TAKE, tailIds.toSet().size)
        assertTrue(tailIds.all { it in 1L..30L })
    }

    @Test
    fun shortListFallbackRepeatsWhatExists() {
        val seen = (1L..5L).map { song(it) }
        val merged = HeartbeatFeedMerge.append(seen, listOf(song(1)))!!
        assertEquals(10, merged.size)
        assertEquals(seen, merged.take(5))
    }
}