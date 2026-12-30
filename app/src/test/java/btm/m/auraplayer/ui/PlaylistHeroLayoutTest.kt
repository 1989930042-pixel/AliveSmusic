package btm.m.auraplayer.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistHeroLayoutTest {
    @Test
    fun phonePortraitUsesFullWidthSquareHero() {
        assertEquals(360f, playlistHeroCoverHeight(360.dp, 800.dp).value, 0.01f)
        assertEquals(358.8f, playlistHeroCoverHeight(360.dp, 780.dp).value, 0.01f)
    }

    @Test
    fun shortScreenFollowsHeightFraction() {
        assertEquals(294.4f, playlistHeroCoverHeight(320.dp, 640.dp).value, 0.01f)
    }

    @Test
    fun clampsExtremeWidthsAndHeights() {
        assertEquals(220f, playlistHeroCoverHeight(200.dp, 400.dp).value, 0.01f)
        assertEquals(420f, playlistHeroCoverHeight(800.dp, 1280.dp).value, 0.01f)
        assertEquals(220f, playlistHeroCoverHeight(800.dp, 360.dp).value, 0.01f)
    }
}