// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

/**
 * 播放页流光/极光背景的进程级相位时钟。
 * 直接用系统运行时钟计算相位，而不是在各个 Composable 里累加 dt：
 *  - 切到后台、离开播放页、重新进入时不会从 0 重置，避免动效跳回起点；
 *  - 极光/迷雾与封面流光、材质洗色共用同一时间基线，多个背景层始终同相位；
 *  - 暂停时只是停止请求新帧，恢复后从当前进程时间继续，无需保存帧间状态。
 */
internal object AmbientMotionClock {
    private const val AMBIENT_PERIOD_MS = 12_000L
    private const val DRIFT_PERIOD_MS = 120_000L
    private const val TWO_PI = 6.283185307179586

    /** 极光/迷雾：12 秒一圈的弧度相位。 */
    fun ambientRadiansAt(nowMs: Long): Float {
        val wrapped = ((nowMs % AMBIENT_PERIOD_MS) + AMBIENT_PERIOD_MS) % AMBIENT_PERIOD_MS
        return (wrapped / AMBIENT_PERIOD_MS.toFloat() * TWO_PI).toFloat()
    }

    /** 封面流光 / 材质洗色：按秒推进、120 秒循环的慢漂移相位。 */
    fun driftPhaseAt(nowMs: Long): Float {
        val wrapped = ((nowMs % DRIFT_PERIOD_MS) + DRIFT_PERIOD_MS) % DRIFT_PERIOD_MS
        return wrapped / 1000f
    }
}
