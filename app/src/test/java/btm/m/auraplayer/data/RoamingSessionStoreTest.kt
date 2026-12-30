package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RoamingSessionStoreTest {
    private fun song(id: Long, duration: Long = 180_000L) = Song(
        id = id,
        title = "song-$id",
        artist = "artist",
        album = "album",
        duration = duration,
        uri = "aura://$id",
        cloud = true,
    )

    private fun snapshot(
        songs: List<Song>,
        index: Int,
        positionMs: Long,
    ) = RoamingSessionStore.Snapshot(
        provider = "",
        songs = songs,
        index = index,
        positionMs = positionMs,
        seenKeys = songs.map { it.key },
        updatedAtMs = 1L,
    )

    @Test
    fun noStartKeyRestoresSavedCurrentTrackAndProgress() {
        val songs = listOf(song(1), song(2), song(3))
        val target = resolveRoamingRestoreTarget(snapshot(songs, index = 1, positionMs = 42_000L), startKey = null)
        assertEquals(RoamingRestoreTarget(1, 42_000L), target)
    }

    @Test
    fun savedPositionNearTrackEndIsClampedToLeaveRoomForSeek() {
        val songs = listOf(song(1, duration = 100_000L))
        val target = resolveRoamingRestoreTarget(snapshot(songs, index = 0, positionMs = 99_900L), startKey = null)
        assertEquals(RoamingRestoreTarget(0, 99_200L), target)
    }

    @Test
    fun matchingStartKeyOnCurrentTrackKeepsProgressForResume() {
        val songs = listOf(song(1), song(2), song(3))
        val target = resolveRoamingRestoreTarget(snapshot(songs, index = 2, positionMs = 77_000L), songs[2].key)
        assertEquals(RoamingRestoreTarget(2, 77_000L), target)
    }

    @Test
    fun matchingOtherTrackInSavedQueueStartsFromZero() {
        val songs = listOf(song(1), song(2), song(3))
        val target = resolveRoamingRestoreTarget(snapshot(songs, index = 2, positionMs = 77_000L), songs[0].key)
        assertEquals(RoamingRestoreTarget(0, 0L), target)
    }

    @Test
    fun unknownStartKeyKeepsSavedSessionInsteadOfRestartingFromFirstTrack() {
        val songs = listOf(song(1), song(2))
        assertEquals(
            RoamingRestoreTarget(1, 12_000L),
            resolveRoamingRestoreTarget(snapshot(songs, index = 1, positionMs = 12_000L), "unknown:key"),
        )
        assertNull(resolveRoamingRestoreTarget(snapshot(emptyList(), index = 0, positionMs = 0L), null))
    }
}
