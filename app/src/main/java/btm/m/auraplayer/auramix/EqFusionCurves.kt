// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.auramix

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class EqFusionBandGains(
    val aLow: Double,
    val aMid: Double,
    val aHigh: Double,
    val bLow: Double,
    val bMid: Double,
    val bHigh: Double,
)

/**
 * v106 eq3-fusion 三频段交接曲线。
 *
 * V3.9.65 真机日志里，旧曲线 A 用 1-smooth01 线性淡出、B 用 sin(smooth01) 淡入，且低/中频
 * 拖到窗口后段（0.60–0.96）才交接：两首歌在 55%–80% 区间会出现 -3～-9 dB 的结构性空档，
 * 当 A 尾奏偏弱、B 前奏偏重低音时动态补偿顶到上限也拉不回来，听感就是“切歌时声音变小一下”。
 *
 * 现在每个频段都使用同一进度 s，A 取 cos(s·π/2)、B 取 sin(s·π/2)，保证逐频段严格互补
 * (A² + B² = 1)，并提前起音：高频先建空气感、中频随后、低频在 34%–86% 完成交接，gate
 * (≥5 s 窗口起点 p≈0.85) 前 B 已全频段到位、A 已完全退出，交给 helper 时电平连续。
 * 保留 8% 的 A 低频轻微收薄作听感层次，由动态补偿小幅托平。
 */
internal object EqFusionCurves {
    const val HIGH_START = 0.06
    const val HIGH_END = 0.64
    const val MID_START = 0.22
    const val MID_END = 0.78
    const val LOW_START = 0.34
    const val LOW_END = 0.86
    const val A_LOW_THIN_DEPTH = 0.08

    fun gains(progress: Double): EqFusionBandGains {
        val p = progress.coerceIn(0.0, 1.0)
        val highMix = smooth01((p - HIGH_START) / (HIGH_END - HIGH_START))
        val midMix = smooth01((p - MID_START) / (MID_END - MID_START))
        val lowMix = smooth01((p - LOW_START) / (LOW_END - LOW_START))
        val highTheta = highMix * PI * 0.5
        val midTheta = midMix * PI * 0.5
        val lowTheta = lowMix * PI * 0.5
        val aLowThin = 1.0 - A_LOW_THIN_DEPTH * smooth01((p - 0.10) / 0.34)
        return EqFusionBandGains(
            aLow = aLowThin * cos(lowTheta),
            aMid = cos(midTheta),
            aHigh = cos(highTheta),
            bLow = sin(lowTheta),
            bMid = sin(midTheta),
            bHigh = sin(highTheta),
        )
    }

    private fun smooth01(x: Double): Double {
        val t = x.coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }
}