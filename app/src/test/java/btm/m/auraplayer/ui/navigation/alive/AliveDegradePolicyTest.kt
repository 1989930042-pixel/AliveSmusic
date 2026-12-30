package btm.m.auraplayer.ui.navigation.alive

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AliveDegradePolicyTest {
    @Test fun jankEntersDegradeWindowThenRecoversAfterCooldown() {
        val policy = AliveDegradePolicy(cooldownMs = 8_000L, reportThrottleMs = 500L)
        policy.reportJank(1_000L)
        assertTrue(policy.isDegraded(1_000L))
        assertTrue(policy.isDegraded(8_999L))
        assertFalse(policy.isDegraded(9_000L))
    }

    @Test fun repeatedJankReportsAreThrottledButExtendWindow() {
        val policy = AliveDegradePolicy(cooldownMs = 8_000L, reportThrottleMs = 500L)
        policy.reportJank(1_000L)
        policy.reportJank(1_200L) // 500ms 内节流，不延长窗口
        assertFalse(policy.isDegraded(9_000L))
        policy.reportJank(1_600L) // 超过节流窗口，延长到 9_600ms
        assertTrue(policy.isDegraded(9_100L))
        assertFalse(policy.isDegraded(9_600L))
    }

    @Test fun resetClearsDegradeState() {
        val policy = AliveDegradePolicy()
        policy.reportJank(100L)
        policy.reset()
        assertFalse(policy.isDegraded(100L))
    }
}
