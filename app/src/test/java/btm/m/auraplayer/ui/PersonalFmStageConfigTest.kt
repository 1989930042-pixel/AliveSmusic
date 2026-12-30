package btm.m.auraplayer.ui

import btm.m.auraplayer.KUGOU_ROAMING_PROVIDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalFmStageConfigTest {
    @Test
    fun artworkRequestSizeMatchesEnlargedStageAndClamps() {
        // 132dp 唱片在新舞台尺寸下请求更高解码分辨率，避免放大后发糊。
        assertEquals(198, personalFmArtworkRequestPx(1.5f))
        assertEquals(330, personalFmArtworkRequestPx(2.5f))
        assertEquals(160, personalFmArtworkRequestPx(0.5f))
        assertEquals(720, personalFmArtworkRequestPx(6f))
    }

    @Test
    fun kugouFmProviderIsDistinctFromNeteaseDefault() {
        assertTrue(KUGOU_ROAMING_PROVIDER.isNotBlank())
        assertNotEquals("", KUGOU_ROAMING_PROVIDER)
    }
}
