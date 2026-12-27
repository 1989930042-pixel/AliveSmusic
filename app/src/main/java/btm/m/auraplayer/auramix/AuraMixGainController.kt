package btm.m.auraplayer.auramix

import java.util.concurrent.atomic.AtomicLong
import kotlin.math.pow

/**
 * Lock-free control surface between the main-thread AuraMix planner and the audio-thread
 * gain stage. Fade-out is expressed as media-time bounds, so the PCM envelope is exact even
 * when the renderer writes audio ahead of the AudioTrack playback head.
 */
class AuraMixGainController {
    data class FadeOutCommand(val seq: Long, val startUs: Long, val endUs: Long)
    data class FadeInCommand(val seq: Long, val durationMs: Int)

    /**
     * Overlap-mix command: inside the same media-time window as the armed fade-out, the PCM
     * processor adds [buffer]'s head frames (B) on top of the fading current stream (A) with an
     * equal-power curve, so both tracks are audible at once. [bGain] carries B's loudness match.
     */
    data class HeadMixCommand(
        val seq: Long,
        val buffer: AuraMixHeadBuffer,
        val startUs: Long,
        val endUs: Long,
        val bGain: Double,
        /** v84: frames of leading silence skipped at the start of the head buffer. */
        val startFrameOffset: Int = 0,
        /** v84: 3-band EQ-swap fusion (bass late, highs early) instead of plain full-band crossfade. */
        val eqFusion: Boolean = true,
        /** v92: beat-locked fusion (bass swap on a beat, sidechain pump, beat-gated entry). */
        val beatMash: Boolean = false,
        val beatMs: Double = 0.0,
        val beatAnchorUs: Long = 0L,
        val nextBeatMs: Double = 0.0,
        val nextBeatAnchorUs: Long = 0L,
        val bassSwapAtUs: Long = 0L,
        val bassSwapLenUs: Long = 0L,
        /** v93: 0..1 timbre/style distance between the two tracks; adaptive fusion curve. */
        val styleDistance: Double = 0.0,
        /** V3.9.68: pre-window A output mean-square (after norm gain), used as loudness hold anchor. */
        val aRefSq: Double = Double.NaN,
    )

    /**
     * v86 seamless hand-off gate: a media-time ramp (1 -> 0) applied AFTER every other gain and
     * independent of stream-change/flush cleanup. It lets the audio thread close the current
     * track's output exactly on its media clock (matching the audible playback head) while a
     * pre-aligned helper player takes over the next track, so no flush/seek gap is ever heard.
     */
    data class HandoffGateCommand(
        val seq: Long,
        val startUs: Long,
        val endUs: Long,
        /**
         * V3.9.75: true = equal-power curve (cos/sin 互补，两份副本错位时功率和恒为 1)；
         * false = 线性互补（仅在主/helper 两份同曲副本逐样本对齐时总和才恒为 1）。
         * 真机上两份独立解码的副本通常相差 20~60 ms（互不相关），线性互补中点会掉 2.5~3 dB。
         */
        val equalPower: Boolean = true,
    )

    /**
     * V3.9.77: helper 侧的门控渐入（0 -> 1），跑在 **helper 自己的音频线程** 上，窗口用 helper
     * 自己的媒体时间（毫秒，与 helper 的 currentPosition 同一坐标系）。
     *
     * 旧实现由主线程 20 ms 轮询主播放器 position 再写 `helper.volume`：一旦主线程卡顿（真机
     * 20% 超预算帧、最大 600 ms），主路的 cos 门控已在音频线程按媒体时间衰减到接近 0，而 helper
     * 的音量还停在 0 → 听感「淡出」；卡顿结束后的下一个 tick frac 直接 ≈1 → helper 瞬间满量
     * → 听感「淡入」。把渐入下沉到音频线程后，两侧都由各自的媒体时钟驱动，主线程晚 tick 只推迟
     * 代理换主（听不出来），不会再造成电平台阶。
     */
    data class HandoffFadeInCommand(
        val seq: Long,
        val startUs: Long,
        val endUs: Long,
        val equalPower: Boolean = true,
    )

    /**
     * v88 smart-source replan bridge: when a source switch or replan cancels an overlap that is
     * already audible (or armed inside the renderer look-ahead), the audio thread must not drop
     * the head mix instantly. It fades the old head out and restores A's full spectrum over
     * [durationMs] from the exact envelope state it had reached, then clears the old commands.
     */
    data class ReplanBridgeCommand(val seq: Long, val durationMs: Int)

    /**
     * v96 vocal-aware arranged bridge: inside [startUs, endUs] the processor replaces P1's output
     * with the pre-rendered [buffer] (A outro + B intro arrangement) and hands over to the
     * pre-aligned helper at the end. [gain] is a linear trim (normally 1.0).
     */
    data class VocalBridgeCommand(
        val seq: Long,
        val buffer: AuraMixHeadBuffer,
        val startUs: Long,
        val endUs: Long,
        val gain: Double = 1.0,
    )

    @Volatile var loudnessEnabled: Boolean = false
        private set
    @Volatile var targetLufs: Double = TARGET_LUFS
        private set
    @Volatile var offlineGainDb: Double = Double.NaN
    /**
     * v98: bridge-only static trim used when global loudness matching is off. The helper player
     * must reproduce the exact tail gain of the arranged bridge (B trim) even without global
     * normalisation; the processor applies this as a fixed norm target while loudness is off.
     * Cleared by [setLoudness] when the helper is promoted to the main player, so B later glides
     * back to its normal unity level.
     */
    @Volatile var fixedGainDb: Double = Double.NaN
        private set

    /** Sample rate / channel count of the PCM the main processor is actually rendering. */
    @Volatile var inputSampleRate: Int = 0
    @Volatile var inputChannels: Int = 0

    @Volatile internal var fadeOut: FadeOutCommand? = null
    @Volatile internal var headMix: HeadMixCommand? = null
    @Volatile internal var vocalBridge: VocalBridgeCommand? = null
    @Volatile internal var pendingFadeIn: FadeInCommand? = null
    @Volatile internal var cancelRevision: Long = 0L
    @Volatile internal var replanBridge: ReplanBridgeCommand? = null
    @Volatile internal var vocalBridgeRevision: Long = 0L

    /** v86 hand-off gate state (audio thread reads these directly every block). */
    @Volatile internal var handoffGate: HandoffGateCommand? = null
    /** V3.9.77 helper 侧渐入门控（与主路 gate 的 cos 互补的 sin 曲线，按 helper 媒体时间）。 */
    @Volatile internal var handoffFadeIn: HandoffFadeInCommand? = null
    @Volatile var handoffActive: Boolean = false
        private set
    @Volatile var handoffStayMuted: Boolean = false
        private set
    /** Set by AuraMixManager; invoked from the audio thread when the stream changes mid hand-off. */
    @Volatile var streamChangeHook: (() -> Unit)? = null
    /**
     * v86: when false, shared audio side channels (visualizer waveform, AuraSing, smart-style
     * reporting, USB status) are skipped for this player. Helper players start muted here and
     * are enabled when they are promoted to the active player.
     */
    @Volatile var sideChannelsEnabled: Boolean = true
    private val handoffSequence = AtomicLong()
    private val bridgeSequence = AtomicLong()

    /**
     * Bumped by [clearHeadMix] so the audio thread drops the head mix it already picked up.
     * Separate from [cancelRevision] because clearing the head must not disturb the armed fade-out.
     */
    @Volatile internal var headRevision: Long = 0L

    /** Window of the last armed fade-out; survives [consumeFadeOut] so head mix can still attach. */
    @Volatile private var armedFadeStartUs: Long = -1L
    @Volatile private var armedFadeEndUs: Long = -1L

    /** Written by the audio thread only when the PCM fade envelope is actually active. */
    @Volatile internal var audioEnvelopeActive: Boolean = false

    /**
     * v84: number of head-mix frames already rendered in the current overlap window (written by
     * the audio thread once per PCM block; reset to 0 whenever a head mix is armed). When the
     * player lands on the next item before our own hand-off seek fires, this tells the planner
     * exactly where in the head the listener already is, so the corrective seek continues from
     * there instead of replaying the track from its beginning.
     */
    @Volatile var headMixRenderedFrames: Int = 0
        private set

    /** v96: frames of the arranged bridge already rendered (used when landing early on next). */
    @Volatile var vocalBridgeRenderedFrames: Int = 0
        private set

    /** A's live output RMS in dBFS (input RMS + loudness gain), written by the audio thread. */
    @Volatile var liveOutputRmsDb: Float = Float.NaN
    /** 实时尾奏兜底的 PCM 输入能量旁路：仅在线尾奏探测失败时由混音管理器开启。 */
    @Volatile var realtimeInputEnergyEnabled: Boolean = false
    @Volatile var liveInputRmsDb: Float = Float.NaN
    /**
     * V3.9.68: allow the bypass path to keep [liveOutputRmsDb] fresh during the few seconds
     * before an overlap window. Without crossing the PCM payload we could not measure A's
     * actual output level when DSP is idle, so the transition loudness match fell back to 1.0.
     */
    @Volatile var liveOutputRmsEnabled: Boolean = false

    /**
     * 当前 PCM 输出包络（门控 × 淡出 × 响度），由音频线程每块写入。
     * 仅用于播放服务的静音看门狗：正常播放为 1 左右，被门控/淡出卡死时会停在 0。
     */
    @Volatile var outputEnvelope: Float = 1f

    private val sequence = AtomicLong()

    /** True while any PCM gain stage work is needed; false keeps the original passthrough path. */
    val isActive: Boolean
        get() = loudnessEnabled || fixedGainDb.isFinite() || fadeOut != null || pendingFadeIn != null || headMix != null ||
            vocalBridge != null || audioEnvelopeActive || handoffActive || handoffStayMuted || handoffGate != null ||
            handoffFadeIn != null

    fun setLoudness(enabled: Boolean, target: Double = targetLufs, clearFixedTrim: Boolean = true) {
        loudnessEnabled = enabled
        targetLufs = target.coerceIn(-30.0, -8.0)
        // v98: a promoted helper must not keep the bridge-only trim forever; the processor
        // smoothly releases from its current normGain to the normal target. V3.9.73: handoff
        // promotion opts out so the level-matched track keeps the same gain instead of dipping.
        if (clearFixedTrim) fixedGainDb = Double.NaN
        if (!enabled) offlineGainDb = Double.NaN
    }

    fun setOfflineGain(gainDb: Double?) {
        offlineGainDb = if (gainDb != null && gainDb.isFinite()) {
            gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        } else {
            Double.NaN
        }
    }

    fun setFixedGain(gainDb: Double?) {
        fixedGainDb = if (gainDb != null && gainDb.isFinite()) {
            gainDb.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        } else {
            Double.NaN
        }
    }

    /**
     * Arm the fade-out early (when the plan is known) so the audio thread sees the command
     * before it writes the fade region ahead of the AudioTrack playback head.
     */
    fun armFadeOut(fadeStartMs: Long, fadeEndMs: Long) {
        if (fadeEndMs <= fadeStartMs) return
        val startUs = (fadeStartMs * 1_000L).coerceAtLeast(0L)
        val endUs = (fadeEndMs * 1_000L).coerceAtLeast(startUs + 1L)
        replanBridge = null
        armedFadeStartUs = startUs
        armedFadeEndUs = endUs
        fadeOut = FadeOutCommand(sequence.incrementAndGet(), startUs, endUs)
        audioEnvelopeActive = true
    }

    /** Armed when the transition is committed; consumed by the next audio sink flush. */
    fun armFadeIn(fadeInMs: Int) {
        replanBridge = null
        pendingFadeIn = FadeInCommand(sequence.incrementAndGet(), fadeInMs.coerceIn(40, 12_000))
        audioEnvelopeActive = true
    }

    fun armTransition(fadeStartMs: Long, fadeEndMs: Long, fadeInMs: Int) {
        armFadeOut(fadeStartMs, fadeEndMs)
        armFadeIn(fadeInMs)
    }

    /**
     * Arm a true overlap transition: fade-out window plus the next track's head PCM mixed in.
     * The head command is published first so the audio thread never sees the fade-out without
     * its matching overlap data.
     */
    fun armOverlapTransition(
        fadeStartMs: Long,
        fadeEndMs: Long,
        buffer: AuraMixHeadBuffer,
        bGain: Double,
        startFrameOffset: Int = 0,
        beatMash: Boolean = false,
        beatMs: Double = 0.0,
        beatAnchorUs: Long = 0L,
        nextBeatMs: Double = 0.0,
        nextBeatAnchorUs: Long = 0L,
        bassSwapAtUs: Long = 0L,
        bassSwapLenUs: Long = 0L,
        styleDistance: Double = 0.0,
        aRefSq: Double = Double.NaN,
    ) {
        if (fadeEndMs <= fadeStartMs) return
        val startUs = (fadeStartMs * 1_000L).coerceAtLeast(0L)
        val endUs = (fadeEndMs * 1_000L).coerceAtLeast(startUs + 1L)
        replanBridge = null
        armedFadeStartUs = startUs
        armedFadeEndUs = endUs
        headMixRenderedFrames = 0
        headMix = HeadMixCommand(
            seq = sequence.incrementAndGet(), buffer = buffer, startUs = startUs, endUs = endUs,
            bGain = if (bGain.isFinite()) bGain.coerceIn(GAIN_LINEAR_MIN, GAIN_LINEAR_MAX) else 1.0,
            startFrameOffset = startFrameOffset.coerceAtLeast(0),
            beatMash = beatMash, beatMs = beatMs, beatAnchorUs = beatAnchorUs,
            nextBeatMs = nextBeatMs, nextBeatAnchorUs = nextBeatAnchorUs,
            bassSwapAtUs = bassSwapAtUs, bassSwapLenUs = bassSwapLenUs,
            styleDistance = if (styleDistance.isFinite()) styleDistance.coerceIn(0.0, 1.0) else 0.0,
            aRefSq = if (aRefSq.isFinite() && aRefSq > 0.0) aRefSq.coerceIn(0.0, 16.0) else Double.NaN,
        )
        fadeOut = FadeOutCommand(sequence.incrementAndGet(), startUs, endUs)
        audioEnvelopeActive = true
    }

    /**
     * Attach (or upgrade) the head mix to a fade-out that is already armed for the same window.
     * The armed fade-out command itself may already have been consumed by the audio thread, so
     * the window is remembered separately. Returns false when the armed window is different.
     */
    fun armHeadMixOnly(
        fadeStartMs: Long,
        fadeEndMs: Long,
        buffer: AuraMixHeadBuffer,
        bGain: Double,
        startFrameOffset: Int = 0,
        beatMash: Boolean = false,
        beatMs: Double = 0.0,
        beatAnchorUs: Long = 0L,
        nextBeatMs: Double = 0.0,
        nextBeatAnchorUs: Long = 0L,
        bassSwapAtUs: Long = 0L,
        bassSwapLenUs: Long = 0L,
        styleDistance: Double = 0.0,
        aRefSq: Double = Double.NaN,
    ): Boolean {
        val startUs = (fadeStartMs * 1_000L).coerceAtLeast(0L)
        val endUs = (fadeEndMs * 1_000L).coerceAtLeast(startUs + 1L)
        if (armedFadeStartUs != startUs || armedFadeEndUs != endUs) return false
        headMixRenderedFrames = 0
        headMix = HeadMixCommand(
            seq = sequence.incrementAndGet(), buffer = buffer, startUs = startUs, endUs = endUs,
            bGain = if (bGain.isFinite()) bGain.coerceIn(GAIN_LINEAR_MIN, GAIN_LINEAR_MAX) else 1.0,
            startFrameOffset = startFrameOffset.coerceAtLeast(0),
            beatMash = beatMash, beatMs = beatMs, beatAnchorUs = beatAnchorUs,
            nextBeatMs = nextBeatMs, nextBeatAnchorUs = nextBeatAnchorUs,
            bassSwapAtUs = bassSwapAtUs, bassSwapLenUs = bassSwapLenUs,
            styleDistance = if (styleDistance.isFinite()) styleDistance.coerceIn(0.0, 1.0) else 0.0,
            aRefSq = if (aRefSq.isFinite() && aRefSq > 0.0) aRefSq.coerceIn(0.0, 16.0) else Double.NaN,
        )
        audioEnvelopeActive = true
        return true
    }

    /**
     * V3.9.72: refresh the overlap head gain after arming but before the window starts. The arm
     * happens 8 s ahead while A's reference level may only finish sampling later; without this the
     * audio thread would keep the placeholder 1.0 and ignore the computed level match. Must only be
     * called before [HeadMixCommand.startUs] so resetting the rendered-frame counter is safe.
     */
    fun updateArmedHeadMixGain(bGain: Double, aRefSq: Double = Double.NaN): Boolean {
        val current = headMix ?: return false
        if (!bGain.isFinite()) return false
        val clamped = bGain.coerceIn(GAIN_LINEAR_MIN, GAIN_LINEAR_MAX)
        val newRef = if (aRefSq.isFinite() && aRefSq > 0.0) aRefSq.coerceIn(0.0, 16.0) else current.aRefSq
        val refChanged = when {
            newRef.isFinite() && current.aRefSq.isFinite() ->
                kotlin.math.abs(newRef - current.aRefSq) > 1e-9
            newRef.isFinite() != current.aRefSq.isFinite() -> true
            else -> false
        }
        if (kotlin.math.abs(clamped - current.bGain) < 0.005 && !refChanged) return false
        headMix = current.copy(seq = sequence.incrementAndGet(), bGain = clamped, aRefSq = newRef)
        headMixRenderedFrames = 0
        return true
    }

    internal fun publishHeadMixRendered(frames: Int) {
        headMixRenderedFrames = frames.coerceAtLeast(0)
    }

    internal fun publishVocalBridgeRendered(frames: Int) {
        vocalBridgeRenderedFrames = frames.coerceAtLeast(0)
    }

    /**
     * v96: arm the arranged vocal bridge. Clears any stale head-mix/fade-out so the processor
     * renders only the bridge buffer during [startMs, endMs]; the hand-off gate is armed later
     * with the bridge-specific short ramp.
     */
    fun armVocalBridge(startMs: Long, endMs: Long, buffer: AuraMixHeadBuffer, gain: Double = 1.0) {
        if (endMs <= startMs) return
        val startUs = (startMs * 1_000L).coerceAtLeast(0L)
        val endUs = (endMs * 1_000L).coerceAtLeast(startUs + 1L)
        replanBridge = null
        if (fadeOut != null) fadeOut = null
        if (pendingFadeIn != null) pendingFadeIn = null
        if (headMix != null) {
            headMix = null
            headRevision++
        }
        vocalBridgeRenderedFrames = 0
        vocalBridge = VocalBridgeCommand(
            seq = sequence.incrementAndGet(),
            buffer = buffer,
            startUs = startUs,
            endUs = endUs,
            gain = if (gain.isFinite()) gain.coerceIn(GAIN_LINEAR_MIN, GAIN_LINEAR_MAX) else 1.0,
        )
        armedFadeStartUs = startUs
        armedFadeEndUs = endUs
        audioEnvelopeActive = true
    }

    fun clearVocalBridge() {
        if (vocalBridge == null) return
        vocalBridge = null
        vocalBridgeRevision++
        vocalBridgeRenderedFrames = 0
    }

    fun clearHeadMix() {
        if (headMix == null) return
        headMix = null
        headRevision++
    }

    fun cancelTransition() {
        val hadWork = fadeOut != null || pendingFadeIn != null || headMix != null || vocalBridge != null ||
            audioEnvelopeActive || replanBridge != null
        fadeOut = null
        pendingFadeIn = null
        replanBridge = null
        if (headMix != null) {
            headMix = null
            headRevision++
        }
        if (vocalBridge != null) {
            vocalBridge = null
            vocalBridgeRevision++
            vocalBridgeRenderedFrames = 0
        }
        armedFadeStartUs = -1L
        armedFadeEndUs = -1L
        if (hadWork) cancelRevision++
    }

    /**
     * v88: smoothly release whatever overlap envelope is currently armed/audible. The audio thread
     * keeps its latched head buffer without a revision bump, ramps old B out and A back to full
     * over [durationMs], then drops the old commands itself. Used when smart source switching
     * replaces a track and the mix has to be re-glued to the new source.
     */
    fun beginBridgeRelease(durationMs: Int = REPLAN_BRIDGE_MS) {
        val active = fadeOut != null || pendingFadeIn != null || headMix != null ||
            vocalBridge != null || audioEnvelopeActive
        if (!active) return
        replanBridge = ReplanBridgeCommand(bridgeSequence.incrementAndGet(), durationMs.coerceIn(80, 600))
        fadeOut = null
        pendingFadeIn = null
        // Deliberately no headRevision / cancelRevision bump: the audio thread owns the latched
        // activeHeadMix buffer until the bridge ramp finishes.
        headMix = null
        if (vocalBridge != null) {
            // The arranged bridge cannot be re-glued to another source; drop it immediately.
            vocalBridge = null
            vocalBridgeRevision++
            vocalBridgeRenderedFrames = 0
        }
        armedFadeStartUs = -1L
        armedFadeEndUs = -1L
        audioEnvelopeActive = true
    }

    /** v88: mark the hand-off gate armed (stream-change mute hook) without starting its ramp yet. */
    fun prepareHandoffGate() {
        handoffActive = true
        handoffStayMuted = false
    }

    /**
     * v86: arm the media-time hand-off gate window [startMs, endMs]. The audio thread ramps its
     * master gain 1 -> 0 across that window (and stays 0 past endMs until cleared).
     * V3.9.75: [equalPower] 选择曲线——默认等功率（cos），只有确认两份副本逐样本对齐时才用线性互补。
     */
    fun armHandoffGateWindow(startMs: Long, endMs: Long, equalPower: Boolean = true) {
        if (endMs <= startMs) return
        val startUs = (startMs * 1_000L).coerceAtLeast(0L)
        val endUs = (endMs * 1_000L).coerceAtLeast(startUs + 1L)
        handoffGate = HandoffGateCommand(handoffSequence.incrementAndGet(), startUs, endUs, equalPower)
        handoffStayMuted = false
        handoffActive = true
    }

    /**
     * V3.9.75: 按主/helper 实测对齐误差切换门控曲线（新 seq 让音频线程下一块就采纳）。
     * 误差大（两份副本互不相关）→ 等功率；误差极小（逐样本对齐）→ 线性互补。
     */
    fun setHandoffGateCurve(equalPower: Boolean) {
        val hg = handoffGate ?: return
        if (hg.equalPower == equalPower) return
        handoffGate = hg.copy(seq = handoffSequence.incrementAndGet(), equalPower = equalPower)
    }

    /**
     * V3.9.77: arm the helper-side fade-in window [startMs, endMs] on the helper's own media
     * timeline. The audio thread keeps the helper silent before [startMs], ramps 0 -> 1 inside
     * the window (sin curve, complementary to the main gate's cos) and stays at 1 afterwards —
     * entirely on the audio clock, so a stalled main thread can no longer leave a dip.
     */
    fun armHandoffFadeIn(startMs: Long, endMs: Long, equalPower: Boolean = true) {
        if (endMs <= startMs) return
        val startUs = (startMs * 1_000L).coerceAtLeast(0L)
        val endUs = (endMs * 1_000L).coerceAtLeast(startUs + 1L)
        handoffFadeIn = HandoffFadeInCommand(handoffSequence.incrementAndGet(), startUs, endUs, equalPower)
    }

    /** V3.9.77: keep the helper curve in sync with the main gate's curve decision. */
    fun setHandoffFadeInCurve(equalPower: Boolean) {
        val hfi = handoffFadeIn ?: return
        if (hfi.equalPower == equalPower) return
        handoffFadeIn = hfi.copy(seq = handoffSequence.incrementAndGet(), equalPower = equalPower)
    }

    /**
     * V3.9.78: 冻结后按实测对齐误差平移 helper 渐入窗口（毫秒）。
     *
     * 主路 gate 按主播放器媒体时间跑 cos 降，而 helper 的 sin 渐入按 helper 自己的媒体时间跑；
     * 冻结时如果 helper 落后 err ms（err = helperPos − desired < 0），helper 到达理论窗口起点时
     * 主路 gate 已经走了 |err| ms。把 helper 窗口整体平移 err（负值=提前开始）之后，两条互补
     * 曲线在「可听时间轴」上才真正对齐，等功率和 cos²+sin² 恒为 1，不再在中点塌 ~1 dB。
     */
    fun shiftHandoffFadeIn(deltaMs: Long) {
        val hfi = handoffFadeIn ?: return
        if (deltaMs == 0L) return
        val deltaUs = deltaMs * 1_000L
        val startUs = (hfi.startUs + deltaUs).coerceAtLeast(0L)
        val endUs = (hfi.endUs + deltaUs).coerceAtLeast(startUs + 1L)
        if (startUs == hfi.startUs && endUs == hfi.endUs) return
        handoffFadeIn = hfi.copy(seq = handoffSequence.incrementAndGet(), startUs = startUs, endUs = endUs)
    }

    /** V3.9.77: drop the helper fade-in (immediate full gain) — emergency fast hand-off paths only. */
    fun clearHandoffFadeIn() {
        if (handoffFadeIn == null) return
        handoffFadeIn = null
        handoffSequence.incrementAndGet()
    }

    /** Hold the hand-off gate closed immediately (used when the renderer advances early). */
    fun forceHandoffMuteNow() {
        handoffActive = true
        handoffStayMuted = true
    }

    /** Drop the hand-off gate entirely so the player's output returns to full gain at once. */
    fun clearHandoffGate() {
        if (!handoffActive && !handoffStayMuted && handoffGate == null) return
        handoffGate = null
        handoffActive = false
        handoffStayMuted = false
        handoffSequence.incrementAndGet()
    }

    /** Called from the audio thread on stream change: cut the old output at once and notify the planner. */
    internal fun notifyStreamChangedDuringHandoff() {
        if (!handoffActive) return
        if (!handoffStayMuted) handoffStayMuted = true
        streamChangeHook?.invoke()
    }

    internal fun consumeFadeOut(seq: Long) {
        if (fadeOut?.seq == seq) fadeOut = null
    }

    internal fun consumeFadeIn(seq: Long) {
        if (pendingFadeIn?.seq == seq) pendingFadeIn = null
    }

    companion object {
        const val REPLAN_BRIDGE_MS = 160
        const val MIN_GAIN_DB = -12.0
        const val MAX_GAIN_DB = 6.0
        const val TARGET_LUFS = -16.0
        private val GAIN_LINEAR_MIN = 10.0.pow(MIN_GAIN_DB / 20.0)
        private val GAIN_LINEAR_MAX = 10.0.pow(MAX_GAIN_DB / 20.0)
    }
}