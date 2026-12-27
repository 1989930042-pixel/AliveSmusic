package btm.m.auraplayer.auramix

import kotlin.math.abs

/**
 * v104: pure decision policy for the muted hand-off helper's seek-free alignment.
 *
 * 真机日志证明在 helper 上做 seek 会 flush 解码器并重新缓冲约 445 ms；因此对齐改为仅通过
 * 连续微调播放速率追平位置。把纯计算抽出来便于单元测试覆盖边界条件。
 */
object HandoffSpeedPolicy {
    /** 误差进入该范围即认为位置已对齐，helper 回到主播放器速率。 */
    const val TOLERANCE_MS = 35L
    /** 已锁定后的释放带宽：避免位置读数在边界抖动导致反复失锁、永远凑不满稳定计时。 */
    const val RELEASE_MS = 60L
    /** gate 提交前允许的最大残余误差，超过则回退旧路径而不是让交接咔哒。 */
    const val MAX_ERR_MS = 80L
    /** 期望在约一个收敛窗口内追平当前误差。 */
    const val CATCH_WINDOW_MS = 900.0
    /** 最大 ±20% 的保调变速，听感上处于“尚未可闻”的隐藏区间。 */
    const val MAX_CORRECTION = 0.20
    /** 速率回到基础值后需要保持稳定的时间。 */
    const val SETTLE_MS = 300L
    /** 无 vocal bridge 的普通重叠窗口：gate 起点比窗口结束早 760 ms。 */
    const val RAMP_START_LEAD_MS = 760L
    /**
     * gate 前冻结变速的提前量。
     * v106：从 1000 ms 缩短到 500 ms。冻结后 helper 以 1x 自由运行，真机日志里 1 s 会漂
     * 20–25 ms（ramp 起点 err=-25/-29 ms）；缩短到 500 ms 后残余漂移约 10 ms，且仍早于
     * 420 ms 的 go/no-go 截止点，冻结时就绪判定不变。
     */
    const val STOP_LEAD_MS = 500L
    /**
     * V3.9.76: 冻结前提前把保持修正渐隐回 1x 的时长（从 freeze 点往前算）。
     * Media3 的 setPlaybackParameters 要等 AudioTrack 里已排队的 PCM 播完才生效
     * （DefaultAudioSink.handleBuffer → drainToEndOfStream → applyAudioProcessorPlaybackParameters…），
     * 冻结瞬间管道里若残留上一拍 -4% 的变速 PCM，会继续把 helper 拖慢 20~30 ms：
     * V3.9.75 真机日志冻结时 err=-10 ms，到 ramp 起点漂到 -38 ms。提前 400 ms 收速，
     * 让冻结窗口（500 ms）里只剩 1x PCM，gate 时两份副本的错位就能被压到 ~10 ms 以内。
     */
    const val REST_FADE_MS = 400L
    /** 已锁定后仍持续消除的漂移死区，避免主/helper 两个 ExoPlayer 时钟缓慢错开。 */
    const val HOLD_DEADBAND_MS = 8L
    /** 锁定后的微调速率上限（只作用在静音 helper 上，交接前会回到 1x）。 */
    const val MAX_HOLD_CORRECTION = 0.08

    fun isLocked(errMs: Long): Boolean = abs(errMs) <= TOLERANCE_MS

    /** 带迟滞的锁定判断：未锁定时按 TOLERANCE 进入，锁定后放宽到 RELEASE 才释放。 */
    fun remainsLocked(errMs: Long, wasLocked: Boolean): Boolean =
        abs(errMs) <= if (wasLocked) RELEASE_MS else TOLERANCE_MS

    /**
     * err = helperPos - desired。
     * - helper 落后（err < 0）→ 正修正（加速）
     * - helper 超前（err > 0）→ 负修正（减速）
     */
    fun correction(errMs: Long): Double =
        (-errMs.toDouble() / CATCH_WINDOW_MS).coerceIn(-MAX_CORRECTION, MAX_CORRECTION)

    fun targetSpeed(errMs: Long, baseSpeed: Float): Float {
        val base = baseSpeed.coerceIn(0.25f, 4f)
        return (base * (1.0 + correction(errMs))).toFloat().coerceIn(0.25f, 4f)
    }

    /** 已锁定后的保持控制：误差超过死区就温和修正，防止时钟漂移累积到释放带宽外。 */
    fun holdCorrection(errMs: Long): Double {
        if (abs(errMs) <= HOLD_DEADBAND_MS) return 0.0
        return (-errMs.toDouble() / CATCH_WINDOW_MS).coerceIn(-MAX_HOLD_CORRECTION, MAX_HOLD_CORRECTION)
    }

    fun holdSpeed(errMs: Long, baseSpeed: Float): Float {
        val base = baseSpeed.coerceIn(0.25f, 4f)
        return (base * (1.0 + holdCorrection(errMs))).toFloat().coerceIn(0.25f, 4f)
    }

    /**
     * 返回 0..1 的「修正保留系数」：距冻结点还有 ≥[REST_FADE_MS] 时为 1（全量修正），
     * 进入渐隐窗口后线性降到 0（严格回到基础速率）。冻结窗口内恒为 0。
     */
    fun restFade(positionMs: Long, gateStartMs: Long): Double {
        val freezePos = gateStartMs - STOP_LEAD_MS
        if (positionMs >= freezePos) return 0.0
        return ((freezePos - positionMs).toDouble() / REST_FADE_MS.toDouble()).coerceIn(0.0, 1.0)
    }

    /** 把目标速率向 baseSpeed 收拢：keep=1 原样返回，keep=0 严格等于 baseSpeed。 */
    fun blendSpeed(targetSpeed: Float, baseSpeed: Float, keep: Double): Float {
        if (keep >= 1.0) return targetSpeed
        val k = (if (keep <= 0.0) 0.0 else keep).toFloat()
        return baseSpeed + (targetSpeed - baseSpeed) * k
    }
}
