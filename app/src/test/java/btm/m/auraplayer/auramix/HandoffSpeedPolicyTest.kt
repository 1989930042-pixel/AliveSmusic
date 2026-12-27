package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HandoffSpeedPolicyTest {
    @Test fun laggingHelperSpeedsUpAndLeadingHelperSlowsDown() {
        assertTrue(HandoffSpeedPolicy.correction(-100L) > 0.0)
        assertTrue(HandoffSpeedPolicy.correction(100L) < 0.0)
        assertTrue(HandoffSpeedPolicy.targetSpeed(-100L, 1f) > 1f)
        assertTrue(HandoffSpeedPolicy.targetSpeed(100L, 1f) < 1f)
    }

    @Test fun correctionIsSymmetricAndBoundedAtTwentyPercent() {
        assertEquals(0.20, HandoffSpeedPolicy.correction(-5_000L), 1e-9)
        assertEquals(-0.20, HandoffSpeedPolicy.correction(5_000L), 1e-9)
        assertEquals(1.0, HandoffSpeedPolicy.targetSpeed(0L, 1f).toDouble(), 1e-4)
    }

    @Test fun correctionScalesFromUserPlaybackSpeed() {
        val fast = HandoffSpeedPolicy.targetSpeed(-90L, 1.5f)
        assertEquals((1.5f * (1.0 + HandoffSpeedPolicy.correction(-90L))).toFloat(), fast, 1e-3f)
        // Never exceeds the playable speed range even with a 4x user speed.
        assertTrue(HandoffSpeedPolicy.targetSpeed(-5_000L, 4f) <= 4f)
    }

    @Test fun lockBandIsInclusiveAndMaxErrorStaysAboveIt() {
        assertTrue(HandoffSpeedPolicy.isLocked(0L))
        assertTrue(HandoffSpeedPolicy.isLocked(HandoffSpeedPolicy.TOLERANCE_MS))
        assertTrue(HandoffSpeedPolicy.isLocked(-HandoffSpeedPolicy.TOLERANCE_MS))
        assertFalse(HandoffSpeedPolicy.isLocked(HandoffSpeedPolicy.TOLERANCE_MS + 1L))
        // Hysteresis: a locked helper tolerates boundary jitter, an unlocked one re-enters at 35 ms.
        assertTrue(HandoffSpeedPolicy.remainsLocked(50L, wasLocked = true))
        assertFalse(HandoffSpeedPolicy.remainsLocked(50L, wasLocked = false))
        assertFalse(HandoffSpeedPolicy.remainsLocked(HandoffSpeedPolicy.RELEASE_MS + 1L, wasLocked = true))
        assertTrue(HandoffSpeedPolicy.MAX_ERR_MS > HandoffSpeedPolicy.TOLERANCE_MS)
        assertTrue(HandoffSpeedPolicy.STOP_LEAD_MS >= HandoffSpeedPolicy.SETTLE_MS)
    }

    @Test fun oneSecondLagCanConvergeBeforeFreezeWindow() {
        // Gate lead ≈ 7 s, freeze 1 s before gate → ~6 s catch budget. At -20% a 1 s lag needs ~5 s.
        val correction = HandoffSpeedPolicy.correction(-1_000L)
        assertEquals(0.20, correction, 1e-9)
        val catchRateMsPerSecond = 60_000.0 * correction
        val secondsToCatch = 1_000.0 / catchRateMsPerSecond
        assertTrue(secondsToCatch < 6.0)
    }

    @Test fun gentleHoldNullsSlowDriftButStaysInTinyBand() {
        // 真机日志：锁定后 3 秒从 +7ms 漂到 -49ms；保持控制应持续给出温和正修正。
        assertTrue(HandoffSpeedPolicy.holdCorrection(-49L) > 0.0)
        assertTrue(HandoffSpeedPolicy.holdCorrection(49L) < 0.0)
        assertTrue(kotlin.math.abs(HandoffSpeedPolicy.holdCorrection(-49L)) <= HandoffSpeedPolicy.MAX_HOLD_CORRECTION + 1e-9)
        assertEquals(0.0, HandoffSpeedPolicy.holdCorrection(0L), 1e-9)
        assertEquals(0.0, HandoffSpeedPolicy.holdCorrection(HandoffSpeedPolicy.HOLD_DEADBAND_MS), 1e-9)
        assertEquals(1.0f, HandoffSpeedPolicy.holdSpeed(0L, 1f), 1e-4f)
    }

    @Test fun restFadeHandsSpeedBackBeforeFreezeWindow() {
        val gate = 222_246L
        val freeze = gate - HandoffSpeedPolicy.STOP_LEAD_MS
        // 远在 gate 之前：全量修正
        assertEquals(1.0, HandoffSpeedPolicy.restFade(freeze - HandoffSpeedPolicy.REST_FADE_MS, gate), 1e-9)
        // 渐隐窗中点：保留一半修正
        assertEquals(0.5, HandoffSpeedPolicy.restFade(freeze - HandoffSpeedPolicy.REST_FADE_MS / 2, gate), 1e-9)
        // 从冻结点开始恒为 0：整个冻结窗口（500 ms）不再下发任何变速修正
        assertEquals(0.0, HandoffSpeedPolicy.restFade(freeze, gate), 1e-9)
        assertEquals(0.0, HandoffSpeedPolicy.restFade(freeze + 150, gate), 1e-9)
        assertEquals(0.0, HandoffSpeedPolicy.restFade(gate, gate), 1e-9)
    }

    @Test fun blendSpeedNarrowsCorrectionTowardBaseSpeed() {
        assertEquals(1.043f, HandoffSpeedPolicy.blendSpeed(1.043f, 1f, 1.0), 1e-6f)
        assertEquals(1f, HandoffSpeedPolicy.blendSpeed(1.043f, 1f, 0.0), 1e-6f)
        assertEquals(1.0215f, HandoffSpeedPolicy.blendSpeed(1.043f, 1f, 0.5), 1e-6f)
        // 用户倍速 1.5x 时也围绕基础速率收拢，不会回到固定 1x
        assertEquals(1.5f, HandoffSpeedPolicy.blendSpeed(1.56f, 1.5f, 0.0), 1e-6f)
    }
}
