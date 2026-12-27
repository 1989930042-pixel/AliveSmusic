// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.data.PROVIDER_QQ
import btm.m.auraplayer.playback.PlaybackPreferences.Companion.DEFAULT_CELLULAR_DOWNGRADE
import btm.m.auraplayer.playback.PlaybackPreferences.Companion.resolveEffectiveQuality
import btm.m.auraplayer.playback.StreamQuality.HIGH
import btm.m.auraplayer.playback.StreamQuality.HIGHER
import btm.m.auraplayer.playback.StreamQuality.LOSSLESS
import btm.m.auraplayer.playback.StreamQuality.MASTER
import btm.m.auraplayer.playback.StreamQuality.STANDARD
import org.junit.Assert.assertEquals
import org.junit.Test

/** V3.9.79 移动网络自动降档：三音源（网易 / QQ / 酷狗）判据。 */
class PlaybackEffectiveQualityTest {
    private val netease = ""
    private val qq = PROVIDER_QQ
    private val kugou = PROVIDER_KUGOU

    @Test fun wifiKeepsRequestedQuality() {
        assertEquals(MASTER, resolveEffectiveQuality(qq, MASTER, metered = false, cap = HIGH))
        assertEquals(LOSSLESS, resolveEffectiveQuality(kugou, LOSSLESS, metered = false, cap = HIGH))
    }

    @Test fun switchOffFollowsDefault() {
        assertEquals(MASTER, resolveEffectiveQuality(qq, MASTER, metered = true, cap = null))
        assertEquals(LOSSLESS, resolveEffectiveQuality(kugou, LOSSLESS, metered = true, cap = null))
        assertEquals(LOSSLESS, resolveEffectiveQuality(netease, LOSSLESS, metered = true, cap = null))
    }

    @Test fun meteredCapsAboveLimitForAllThreeProviders() {
        assertEquals(HIGH, resolveEffectiveQuality(netease, LOSSLESS, metered = true, cap = HIGH))
        assertEquals(HIGH, resolveEffectiveQuality(qq, MASTER, metered = true, cap = HIGH))
        // 酷狗没有 exhigh 档：上限「极高(320k)」在酷狗落成 higher(320)，避免同一个 320k 存两份缓存 key
        assertEquals(HIGHER, resolveEffectiveQuality(kugou, LOSSLESS, metered = true, cap = HIGH))
    }

    @Test fun requestedAtOrBelowCapIsUntouched() {
        assertEquals(STANDARD, resolveEffectiveQuality(netease, STANDARD, metered = true, cap = HIGH))
        assertEquals(HIGHER, resolveEffectiveQuality(kugou, HIGHER, metered = true, cap = HIGH))
        assertEquals(LOSSLESS, resolveEffectiveQuality(qq, LOSSLESS, metered = true, cap = LOSSLESS))
    }

    @Test fun capAtLowestFallsBackToStandard() {
        assertEquals(STANDARD, resolveEffectiveQuality(qq, MASTER, metered = true, cap = STANDARD))
        assertEquals(STANDARD, resolveEffectiveQuality(kugou, LOSSLESS, metered = true, cap = STANDARD))
    }

    @Test fun defaultDowngradeTargetAndOptions() {
        assertEquals(HIGH, DEFAULT_CELLULAR_DOWNGRADE)
        assertEquals(
            listOf(STANDARD, HIGHER, HIGH, LOSSLESS),
            PlaybackPreferences.CELLULAR_DOWNGRADE_OPTIONS,
        )
    }
}