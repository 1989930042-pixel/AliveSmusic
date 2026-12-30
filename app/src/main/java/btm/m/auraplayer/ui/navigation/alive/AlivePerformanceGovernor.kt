// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.navigation.alive

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 短时降级窗口：检测到连续掉帧后压低 Alive 着色器负载，冷却后自动恢复完整材质。 */
internal class AliveDegradePolicy(
    private val cooldownMs: Long = 8_000L,
    private val reportThrottleMs: Long = 500L,
) {
    private var untilMs = 0L
    private var lastReportMs = Long.MIN_VALUE

    fun reportJank(nowMs: Long) {
        if (lastReportMs != Long.MIN_VALUE && nowMs - lastReportMs in 0 until reportThrottleMs) return
        lastReportMs = nowMs
        untilMs = maxOf(untilMs, nowMs + cooldownMs)
    }

    fun isDegraded(nowMs: Long): Boolean = nowMs < untilMs

    fun reset() {
        untilMs = 0L
        lastReportMs = Long.MIN_VALUE
    }
}

/**
 * Alive 材质自适应降级总闸：
 * - 一镜展开/收起帧监控或其它热路径检测到连续超过 22ms 的帧时报告掉帧；
 * - 8 秒内跳过 shadow pass、降低 backdrop 模糊并跳过按压跟手光重绘，保证可交互性；
 * - 冷却结束自动恢复完整 Alive 材质，不持久改变用户设置。
 */
internal object AlivePerformanceGovernor {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val policy = AliveDegradePolicy()

    var degraded by mutableStateOf(false)
        private set

    private val expiryRunnable = Runnable {
        degraded = policy.isDegraded(SystemClock.uptimeMillis())
    }

    fun reportJank() {
        val now = SystemClock.uptimeMillis()
        policy.reportJank(now)
        if (!degraded) degraded = true
        mainHandler.removeCallbacks(expiryRunnable)
        mainHandler.postDelayed(expiryRunnable, 8_500L)
    }

    internal fun reportJankAt(nowMs: Long) {
        policy.reportJank(nowMs)
        degraded = policy.isDegraded(nowMs)
    }

    internal fun resetForTest() {
        policy.reset()
        degraded = false
    }
}
