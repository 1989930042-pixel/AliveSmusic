// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.auramix

import kotlin.math.max

/**
 * 实时能量尾奏兜底：仅在在线流尾奏探测失败（无 Range / 解码失败）时启用。
 * 输入是主播放器解码后、混音增益前的输入 PCM 短时 RMS（dB），完全旁路于现有混音链。
 *
 * 判定逻辑沿用流式能量基线的稳健做法：
 *  - 只统计当前曲目、非 seek 跳变期间的样本；
 *  - 基线取已收集样本的中高分位，避免被尾奏本身拉低；
 *  - 进度过半且进入最后 45 秒后，连续约 0.6s 低于基线 5 dB 才确认尾奏；
 *  - 只触发一次，不修改任何音频数据。
 */
internal class RealtimeEnergyTracker {
    private val energiesDb = ArrayDeque<Float>()
    private var lastPositionMs = -1L
    private var baselineDb = Float.NaN
    private var currentDb = Float.NaN

    var durationMs: Long = 0L
        private set
    var tailDetected: Boolean = false
        private set
    var tailAtMs: Long = 0L
        private set

    fun reset(durationMs: Long) {
        energiesDb.clear()
        lastPositionMs = -1L
        baselineDb = Float.NaN
        currentDb = Float.NaN
        tailDetected = false
        tailAtMs = 0L
        this.durationMs = durationMs.coerceAtLeast(0L)
    }

    /** 当前曲目是否已经进入允许判定的尾段窗口（进度过半且最后 45 秒内）。 */
    fun inTailWindow(positionMs: Long): Boolean {
        if (durationMs <= 0L) return false
        val pos = positionMs.coerceIn(0L, durationMs)
        return pos * 100L >= durationMs * 55L && durationMs - pos <= TAIL_WINDOW_MS
    }

    /**
     * 喂入一次实时采样；返回 true 表示本次刚确认进入尾奏。
     * [rmsDb] 为输入 PCM 相对满刻度 dB，NaN/静音样本会被按极低能量记录以识别淡出/留白。
     */
    fun observe(positionMs: Long, rmsDb: Float, detectEnabled: Boolean = true): Boolean {
        if (durationMs <= 0L) return false
        val pos = positionMs.coerceIn(0L, durationMs)
        // seek 跳变（回退或大跨度前跳）后清空曲线，避免把前后两段能量拼在一起。
        if (lastPositionMs >= 0L && (pos + 1_200L < lastPositionMs || pos > lastPositionMs + 2_500L)) {
            energiesDb.clear()
            baselineDb = Float.NaN
        }
        lastPositionMs = pos
        if (tailDetected) return false
        val sample = if (rmsDb.isFinite()) rmsDb.coerceIn(SILENCE_FLOOR_DB, 6f) else SILENCE_FLOOR_DB
        currentDb = sample
        energiesDb.addLast(sample)
        while (energiesDb.size > MAX_BUCKETS) energiesDb.removeFirst()
        if (!detectEnabled || energiesDb.size < MIN_SAMPLES) return false
        if (!inTailWindow(pos)) return false
        val sorted = energiesDb.sorted()
        val base = sorted[(sorted.size * 0.70f).toInt().coerceIn(0, sorted.size - 1)]
        baselineDb = base
        if (base < -48f) return false
        // 连续最近若干采样都显著低于基线 → 判定进入尾奏。
        val threshold = base - LOW_DELTA_DB
        var low = true
        val start = windowStart()
        for (i in start until energiesDb.size) {
            if (energiesDb.elementAt(i) >= threshold) {
                low = false
                break
            }
        }
        if (!low) return false
        // 全部采样都极低通常意味着长时间静音/输出异常，而非正常尾奏。
        val recentAvg = (start until energiesDb.size).sumOf { energiesDb.elementAt(it).toDouble() } /
            (energiesDb.size - start).coerceAtLeast(1)
        if (recentAvg <= SILENCE_FLOOR_DB + 2f) return false
        tailDetected = true
        tailAtMs = pos
        return true
    }

    private fun windowStart(): Int = max(0, energiesDb.size - SUSTAIN_SAMPLES)

    fun diag(): String =
        "RT pos=${lastPositionMs}ms dur=${durationMs}ms base=%.1fdB cur=%.1fdB tail=$tailDetected@${tailAtMs}ms"
            .format(baselineDb, currentDb)

    companion object {
        private const val MAX_BUCKETS = 600
        private const val MIN_SAMPLES = 8
        private const val SUSTAIN_SAMPLES = 6
        private const val LOW_DELTA_DB = 5.0f
        private const val SILENCE_FLOOR_DB = -80f
        private const val TAIL_WINDOW_MS = 45_000L
    }
}
