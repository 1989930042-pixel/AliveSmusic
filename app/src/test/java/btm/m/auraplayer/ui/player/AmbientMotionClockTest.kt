package btm.m.auraplayer.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientMotionClockTest {
    @Test fun ambientPhaseWrapsSeamlessly() {
        val start = AmbientMotionClock.ambientRadiansAt(0L)
        val later = AmbientMotionClock.ambientRadiansAt(6_000L)
        val wrapped = AmbientMotionClock.ambientRadiansAt(12_000L)
        assertEquals(0f, start, 0.0001f)
        assertEquals(3.1415927f, later, 0.0001f)
        assertEquals(0f, wrapped, 0.0001f)
        // 进程时钟连续性：同一时间戳多次读取结果一致。
        assertEquals(AmbientMotionClock.ambientRadiansAt(123_456L), AmbientMotionClock.ambientRadiansAt(123_456L), 0f)
    }

    @Test fun driftPhaseDrivenByAbsoluteUptime() {
        assertEquals(2f, AmbientMotionClock.driftPhaseAt(2_000L), 0.0001f)
        assertEquals(119f, AmbientMotionClock.driftPhaseAt(119_000L), 0.0001f)
        assertEquals(0f, AmbientMotionClock.driftPhaseAt(120_000L), 0.0001f)
        assertTrue(AmbientMotionClock.driftPhaseAt(500L) < AmbientMotionClock.driftPhaseAt(1_500L))
    }
}
