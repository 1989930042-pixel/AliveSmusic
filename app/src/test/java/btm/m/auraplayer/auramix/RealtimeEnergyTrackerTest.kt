package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealtimeEnergyTrackerTest {
    @Test fun detectsSustainedTailDropOnlyInTailWindow() {
        val tracker = RealtimeEnergyTracker()
        tracker.reset(200_000L)
        // 只在尾段窗口内（进度>=55% 且剩<=45s）才允许判定。
        assertFalse(tracker.inTailWindow(100_000L))
        assertTrue(tracker.inTailWindow(160_000L))

        // 连续播放到 155s：全程正常音量，且不触发。
        for (pos in 0..155_000 step 1_000) {
            assertFalse("must not detect early at $pos", tracker.observe(pos.toLong(), -12f))
        }
        // 进入尾段后连续低于基线 6 个采样（156..161s）才触发。
        var detectedAt = -1L
        for (pos in 156_000..165_000 step 1_000) {
            if (tracker.observe(pos.toLong(), -25f, detectEnabled = true)) {
                detectedAt = pos.toLong()
                break
            }
        }
        assertEquals(161_000L, detectedAt)
        assertTrue(tracker.tailDetected)
        assertEquals(161_000L, tracker.tailAtMs)
        // 只触发一次
        assertFalse(tracker.observe(166_000L, -25f, detectEnabled = true))
    }

    @Test fun waitsForDetectEnabledAndIgnoresSeekJumpHistory() {
        val tracker = RealtimeEnergyTracker()
        tracker.reset(200_000L)
        for (pos in 0..155_000 step 1_000) tracker.observe(pos.toLong(), -12f)
        // 尾段低能量但探测尚未 settle：只采样不判定
        for (pos in 156_000..164_000 step 1_000) {
            assertFalse(tracker.observe(pos.toLong(), -25f, detectEnabled = false))
        }
        assertTrue(tracker.observe(165_000L, -25f, detectEnabled = true))
    }
}
