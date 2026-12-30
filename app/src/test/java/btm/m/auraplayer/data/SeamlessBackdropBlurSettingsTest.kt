package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SeamlessBackdropBlurSettingsTest {
    @Test fun seamlessBackdropBlurSupportsUpTo200Percent() {
        assertEquals(0f, SEAMLESS_BACKDROP_BLUR_RANGE.start, 0f)
        assertEquals(2f, SEAMLESS_BACKDROP_BLUR_RANGE.endInclusive, 0f)
        assertEquals(1f, DEFAULT_SEAMLESS_BACKDROP_BLUR, 0f)
        val clamped = Appearance(seamlessBackdropBlur = 2.4f)
            .seamlessBackdropBlur.coerceIn(SEAMLESS_BACKDROP_BLUR_RANGE)
        assertEquals(2f, clamped, 0f)
    }
}
