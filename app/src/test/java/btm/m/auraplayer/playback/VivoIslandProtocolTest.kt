// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.lyrics.LyricLine
import org.junit.Assert.assertEquals
import org.junit.Test

class VivoIslandProtocolTest {

    @Test
    fun loopModesRoundTripThroughVivoValues() {
        assertEquals(VivoIslandProtocol.LOOP_LIST, VivoIslandProtocol.vivoLoopMode(0))
        assertEquals(VivoIslandProtocol.LOOP_RANDOM, VivoIslandProtocol.vivoLoopMode(1))
        assertEquals(VivoIslandProtocol.LOOP_SINGLE, VivoIslandProtocol.vivoLoopMode(2))
        assertEquals(VivoIslandProtocol.LOOP_LIST, VivoIslandProtocol.vivoLoopMode(3))
        assertEquals(VivoIslandProtocol.LOOP_LIST, VivoIslandProtocol.vivoLoopMode(4))

        assertEquals(0, VivoIslandProtocol.playbackMode(VivoIslandProtocol.LOOP_LIST))
        assertEquals(1, VivoIslandProtocol.playbackMode(VivoIslandProtocol.LOOP_RANDOM))
        assertEquals(2, VivoIslandProtocol.playbackMode(VivoIslandProtocol.LOOP_SINGLE))
    }

    @Test
    fun lyricSnapshotUsesCentisecondTimestampsAndSkipsBlankLines() {
        VivoIslandLyrics.update(
            "song-1",
            listOf(
                line("   ", 0),
                line("  Hello  \nworld\r\n", 61_500),
                line("Next", 123_444),
            ),
        )

        assertEquals("song-1", VivoIslandLyrics.mediaId)
        assertEquals(
            "[01:01.50]Hello   world\n[02:03.44]Next\n",
            VivoIslandLyrics.lrc,
        )
    }

    @Test
    fun clearingLyricsRemovesThePreviousTrackSnapshot() {
        VivoIslandLyrics.update("old-track", listOf(line("Old", 0)))

        VivoIslandLyrics.update(null, null)

        assertEquals(null, VivoIslandLyrics.mediaId)
        assertEquals("", VivoIslandLyrics.lrc)
    }

    private fun line(text: String, start: Int): LyricLine =
        LyricLine(text, null, start, start + 5_000, false, null, null, null)
}
