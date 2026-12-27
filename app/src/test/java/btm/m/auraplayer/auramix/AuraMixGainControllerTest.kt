package btm.m.auraplayer.auramix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraMixGainControllerTest {
    @Test fun armedHeadMixGainCanBeUpdatedBeforeWindowWithoutDroppingFadeOut() {
        val ctrl = AuraMixGainController()
        val head = AuraMixHeadBuffer(44100, 2, 4410)
        ctrl.armOverlapTransition(fadeStartMs = 10_000, fadeEndMs = 14_000, buffer = head, bGain = 1.0)
        val first = ctrl.headMix!!
        val fade = ctrl.fadeOut
        assertNotNull(fade)

        assertTrue(ctrl.updateArmedHeadMixGain(0.5))
        val updated = ctrl.headMix!!
        assertEquals(0.5, updated.bGain, 1e-6)
        assertTrue(updated.seq > first.seq)
        assertEquals(first.startUs, updated.startUs)
        assertEquals(first.endUs, updated.endUs)
        assertEquals(fade!!.seq, ctrl.fadeOut!!.seq)
        assertTrue(ctrl.audioEnvelopeActive)
    }

    @Test fun updateArmedHeadMixGainIsNoOpForSameOrNonFiniteGain() {
        val ctrl = AuraMixGainController()
        val head = AuraMixHeadBuffer(44100, 2, 4410)
        ctrl.armOverlapTransition(1000, 2000, head, bGain = 0.75)
        val seq = ctrl.headMix!!.seq

        assertFalse(ctrl.updateArmedHeadMixGain(0.75))
        assertFalse(ctrl.updateArmedHeadMixGain(Double.NaN))
        assertEquals(seq, ctrl.headMix!!.seq)

        // No armed command yet: update is refused instead of creating a stray command.
        val empty = AuraMixGainController()
        assertFalse(empty.updateArmedHeadMixGain(0.5))
        assertEquals(null, empty.headMix)
    }

    @Test fun updateArmedHeadMixGainClampsToControllerRange() {
        val ctrl = AuraMixGainController()
        val head = AuraMixHeadBuffer(44100, 2, 4410)
        ctrl.armOverlapTransition(1000, 2000, head, bGain = 1.0)
        assertTrue(ctrl.updateArmedHeadMixGain(0.01))
        assertEquals(Math.pow(10.0, AuraMixGainController.MIN_GAIN_DB / 20.0), ctrl.headMix!!.bGain, 1e-6)
        assertTrue(ctrl.updateArmedHeadMixGain(100.0))
        assertEquals(Math.pow(10.0, AuraMixGainController.MAX_GAIN_DB / 20.0), ctrl.headMix!!.bGain, 1e-6)
    }

    @Test fun updateArmedHeadMixGainAlsoRefreshesReferencePower() {
        val ctrl = AuraMixGainController()
        val head = AuraMixHeadBuffer(44100, 2, 4410)
        ctrl.armOverlapTransition(1000, 2000, head, bGain = 0.5, aRefSq = 0.02)
        val first = ctrl.headMix!!

        assertTrue(ctrl.updateArmedHeadMixGain(0.5, 0.08))
        val updated = ctrl.headMix!!
        assertEquals(0.5, updated.bGain, 1e-6)
        assertEquals(0.08, updated.aRefSq, 1e-6)
        assertTrue(updated.seq > first.seq)

        // Identical gain + reference must remain a no-op.
        assertFalse(ctrl.updateArmedHeadMixGain(0.5, 0.08))
    }

    @Test fun setLoudnessCanPreserveFixedTrimAcrossHandoffManagerInit() {
        val ctrl = AuraMixGainController()
        ctrl.setLoudness(false, clearFixedTrim = false)
        ctrl.setFixedGain(5.5)
        ctrl.setLoudness(false, clearFixedTrim = false)
        assertEquals(5.5, ctrl.fixedGainDb, 1e-6)

        ctrl.setLoudness(false, clearFixedTrim = true)
        assertTrue(ctrl.fixedGainDb.isNaN())
    }

    @Test fun armHandoffFadeInAndCurveSwitchReissueCommandsWithNewSeq() {
        val ctrl = AuraMixGainController()
        assertFalse(ctrl.isActive)
        ctrl.armHandoffFadeIn(1_000L, 1_300L)
        val first = ctrl.handoffFadeIn!!
        assertEquals(1_000_000L, first.startUs)
        assertEquals(1_300_000L, first.endUs)
        assertTrue("默认等功率（与主门控同一套规则）", first.equalPower)
        assertTrue("armed 渐入门控要激活处理器", ctrl.isActive)

        ctrl.setHandoffFadeInCurve(true)
        assertEquals("同值不应重发命令", first.seq, ctrl.handoffFadeIn!!.seq)
        ctrl.setHandoffFadeInCurve(false)
        assertFalse(ctrl.handoffFadeIn!!.equalPower)
        assertTrue("换曲线要新 seq 让音频线程重新采纳", ctrl.handoffFadeIn!!.seq > first.seq)
        assertEquals("窗口边界保持不变", first.startUs to first.endUs, ctrl.handoffFadeIn!!.startUs to ctrl.handoffFadeIn!!.endUs)

        ctrl.clearHandoffFadeIn()
        assertEquals(null, ctrl.handoffFadeIn)
        assertFalse(ctrl.isActive)
    }

    @Test fun shiftHandoffFadeInMovesWindowByMeasuredErrWithNewSeq() {
        val ctrl = AuraMixGainController()
        ctrl.armHandoffFadeIn(7_350L, 7_650L)
        val first = ctrl.handoffFadeIn!!

        // helper 落后 30 ms（err=-30）：渐入窗整体提前 30 ms，才能在可听时间轴上与主路 cos 对齐。
        ctrl.shiftHandoffFadeIn(-30L)
        val shifted = ctrl.handoffFadeIn!!
        assertEquals(7_320_000L, shifted.startUs)
        assertEquals(7_620_000L, shifted.endUs)
        assertTrue("平移窗口要新 seq 让音频线程重新采纳", shifted.seq > first.seq)
        assertEquals("曲线与长度保持不变", first.equalPower, shifted.equalPower)
        assertEquals(first.endUs - first.startUs, shifted.endUs - shifted.startUs)

        // delta=0 不重发。
        ctrl.shiftHandoffFadeIn(0L)
        assertEquals(shifted.seq, ctrl.handoffFadeIn!!.seq)

        // 起点不能被推成负数。
        ctrl.shiftHandoffFadeIn(-10_000L)
        assertEquals(0L, ctrl.handoffFadeIn!!.startUs)
        assertTrue(ctrl.handoffFadeIn!!.endUs > ctrl.handoffFadeIn!!.startUs)
    }
}