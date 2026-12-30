package btm.m.auraplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistSearchQueueTest {
    @Test fun searchResultInsertsRightAfterCurrentTrack() {
        assertEquals(1, playlistSearchInsertIndex(currentIndex = 0, itemCount = 5))
        assertEquals(3, playlistSearchInsertIndex(currentIndex = 2, itemCount = 3))
        assertEquals(0, playlistSearchInsertIndex(currentIndex = -1, itemCount = 3))
        assertEquals(0, playlistSearchInsertIndex(currentIndex = 0, itemCount = 0))
    }
}
