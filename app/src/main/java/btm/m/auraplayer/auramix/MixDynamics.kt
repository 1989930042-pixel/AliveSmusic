// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.auramix

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * v106 过渡期动态能量补偿。
 *
 * V3.9.65 日志复盘：交接 helper 已经稳定（全部 frozen → ramp → swap committed，无 v85 回退），
 * 真正让用户听到“切歌时声音变小一下”的是窗口内的电平：dyn 被 0.86 下限主动压低约 1.5 秒
 * （A 正常、B 前奏偏轻时），随后又顶到 1.30 上限仍补不回结构性缺口（B 前奏偏重低音时）。
 *
 * 本版三条约束：
 *  1. 不再主动 duck：动态补偿下限抬到 0.94（最多 -0.5 dB），只修正结构性缺口；
 *  2. 上限抬到 1.45（约 +3.2 dB），足以托平新 eq3 互补曲线下最极端的素材分布缺口；
 *  3. 以 gate 进度为锚点提前收口到 1.0：窗口时长 5–9 s 对应 gate p≈0.85–0.92，在 gate 前
 *     约 0.8%–1.2% 窗口处彻底回到 1.0，保证与 helper 原始电平严丝合缝，不在最后 1 秒掉音量。
 *
 * 三方（当前 A 全频能量、当前 B 全频能量、实际混合输出能量）都用 130 ms 功率包络跟随，
 * 目标按等功率过渡取 target(p)=cos²(pπ/2)·A_env² + sin²(pπ/2)·B_env²；素材自身变轻/变响
 * 会同时进入目标，不会把自然动态拉平。
 */
internal class MixDynamics(sampleRate: Int) {
    private val sr = sampleRate.coerceAtLeast(8_000).toDouble()
    private val envPole = 1.0 - exp(-1.0 / (sr * 0.130))
    private val gainPole = 1.0 - exp(-1.0 / (sr * 0.085))
    private val releasePole = 1.0 - exp(-1.0 / (sr * 0.045))

    private var aEnvSq = Double.NaN
    private var bEnvSq = Double.NaN
    private var outEnvSq = Double.NaN
    private var makeup = 1.0

    var lastMakeup: Double = 1.0
        private set

    fun reset() {
        aEnvSq = Double.NaN
        bEnvSq = Double.NaN
        outEnvSq = Double.NaN
        makeup = 1.0
        lastMakeup = 1.0
    }

    /**
     * One frame. Energies are mean-square over channels at unity gain domain.
     * [gateProgress] is the window progress where the hand-off gate begins (1 - 760 ms / window).
     */
    fun next(
        aFrameSq: Double,
        bFrameSq: Double,
        mixedFrameSq: Double,
        p: Double,
        gateProgress: Double = 0.90,
        /** Pre-window A output mean-square. When finite, the transition won't sink far below it. */
        referenceSq: Double = Double.NaN,
    ): Double {
        val progress = p.coerceIn(0.0, 1.0)
        val gateP = gateProgress.coerceIn(0.70, 0.96)
        val aSq = if (aFrameSq.isFinite() && aFrameSq > 0.0) aFrameSq else 0.0
        val bSq = if (bFrameSq.isFinite() && bFrameSq > 0.0) bFrameSq else 0.0
        val mixSq = if (mixedFrameSq.isFinite() && mixedFrameSq > 0.0) mixedFrameSq else 0.0

        aEnvSq = if (aEnvSq.isNaN()) aSq else aEnvSq + envPole * (aSq - aEnvSq)
        bEnvSq = if (bEnvSq.isNaN()) bSq else bEnvSq + envPole * (bSq - bEnvSq)
        outEnvSq = if (outEnvSq.isNaN()) mixSq else outEnvSq + envPole * (mixSq - outEnvSq)

        if (progress >= gateP) {
            makeup = 1.0
            lastMakeup = 1.0
            return 1.0
        }
        if (!aEnvSq.isFinite() || !bEnvSq.isFinite() || !outEnvSq.isFinite() || outEnvSq <= 1e-10) {
            makeup = 1.0
            lastMakeup = 1.0
            return 1.0
        }
        val theta = progress * PI * 0.5
        val c = cos(theta)
        val s = sin(theta)
        var targetSq = c * c * aEnvSq + s * s * bEnvSq
        // V3.9.68: equal-power target still follows a quiet incoming intro down (the original
        // cause of the audible "dip" in the 22:22/22:23 logs). When the pre-window A level is
        // known, hold a conservative floor under it while B is actually sounding, so the
        // overlap keeps the listener's perceived level and only releases just before the gate.
        if (referenceSq.isFinite() && referenceSq > 1e-8 && bEnvSq > referenceSq * B_AUDIBLE_RATIO) {
            targetSq = max(targetSq, referenceSq * HOLD_FLOOR)
        }
        var desired = sqrt(targetSq.coerceAtLeast(0.0) / outEnvSq.coerceIn(1e-10, 4.0))
            .coerceIn(MIN_MAKEUP, MAX_MAKEUP)
        // Release compensation just before the gate so the main output is exactly raw B at unity.
        val settleStart = (gateP - 0.065).coerceAtLeast(0.70)
        val settleEnd = (gateP - 0.012).coerceAtLeast(settleStart + 0.01)
        val settle = smooth01((progress - settleStart) / (settleEnd - settleStart))
        desired = 1.0 + (desired - 1.0) * (1.0 - settle)
        val pole = when {
            desired >= makeup -> gainPole
            progress >= settleStart -> releasePole
            else -> gainPole * 1.4
        }
        makeup += pole * (desired - makeup)
        lastMakeup = makeup
        return makeup
    }

    private fun smooth01(x: Double): Double {
        val t = x.coerceIn(0.0, 1.0)
        return t * t * (3.0 - 2.0 * t)
    }

    companion object {
        const val MIN_MAKEUP = 0.94
        // V3.9.73: new log showed dyn pinned at the old 1.70 cap while the real mix still sank
// 5–9 dB mid-window (R1 -18 → -29.3 dB, R2 -17.8 → -25.5 dB) because B's intro and A's outro
// were both momentarily quieter than the recent reference. Allow up to +12 dB of temporary
// make-up until B's body arrives; the processor's final limiter still caps peaks.
        const val MAX_MAKEUP = 4.0
        const val HOLD_FLOOR = 0.92
        const val B_AUDIBLE_RATIO = 0.02
    }
}