package btm.m.auraplayer.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import btm.m.auraplayer.auramix.AuraMixDiag
import btm.m.auraplayer.auramix.AuraMixGainController
import btm.m.auraplayer.auramix.EqFusionCurves
import btm.m.auraplayer.auramix.HandoffSpeedPolicy
import btm.m.auraplayer.auramix.LoudnessMeter
import btm.m.auraplayer.auramix.MixDynamics
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** Kept active even in bypass, so presets can change without re-preparing a track. */
@UnstableApi
class AuraAudioProcessor(
    private val config: () -> DspConfig,
    private val smartStyle: () -> SoundStyle? = { null },
    private val trackGeneration: () -> Long = { 0L },
    private val onSmartConfig: (DspConfig) -> Unit = {},
    private val antiClipping: () -> Boolean = { false },
    private val mix: AuraMixGainController? = null,
) : BaseAudioProcessor() {
    companion object {
        private const val HOLD_LIMIT_MS = 3_000L
        val encodings = setOf(C.ENCODING_PCM_8BIT, C.ENCODING_PCM_16BIT, C.ENCODING_PCM_24BIT, C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT,
            C.ENCODING_PCM_16BIT_BIG_ENDIAN, C.ENCODING_PCM_24BIT_BIG_ENDIAN, C.ENCODING_PCM_32BIT_BIG_ENDIAN)
    }
    private var engine: DspEngine? = null
    private var previous: DspEngine? = null
    private var applied: DspConfig? = null
    private var analyzer: SmartTuningAnalyzer? = null
    private var lastTrackGen = -1L
    private var wasSmart = false
    private var input = DoubleArray(0)
    private var output = DoubleArray(0)
    private var oldOutput = DoubleArray(0)
    private var tpPrev1 = DoubleArray(0)
    private var tpPrev2 = DoubleArray(0)
    private var tpGain = 1.0
    private var tpAttack = 0.0
    private var tpRelease = 0.0
    private var remaining = 0
    private var transitionFrames = 1

    // AuraMix PCM stage: equal-power fade envelope + per-track loudness compensation.
    private var sampleRate = 48_000
    private var channels = 2
    private var chunkTimeUs = 0L
    private var activeFadeOut: AuraMixGainController.FadeOutCommand? = null
    private var fadeOutChecked = false
    private var fadeOutHoldFrames = 0
    private var lastFadeOutSeq = -1L
    private var lastFadeInSeq = -1L
    private var lastCancelRevision = 0L
    private var fadeGain = 1.0
    private var fadeInActive = false
    private var fadeInPos = 0
    private var fadeInTotal = 1
    private var recoverRemaining = 0
    private var recoverFrom = 1.0
    private var normGain = 1.0
    private var normTarget = 1.0
    private var normAttackPole = 0.0
    private var normReleasePole = 0.0
    private var fixedReleasePole = 0.0
    private var lastOfflineGainDb = Double.NaN
    private var lastFixedGainDb = Double.NaN
    private var fixedTrimReleasing = false
    /** 新曲目首帧直接切到该曲的响度增益，避免沿用上一首旧值再滑 250/800ms 造成开头突然变小。 */
    private var snapNextGainChange = false
    /** 过渡期间每 500ms 汇总一次输出 RMS / normGain / limiter / energyComp，便于真机日志核对电平台阶。 */
    private var mixMetricSq = 0.0
    private var mixMetricFrames = 0
    private var lastEnergyComp = 1.0
    private var mixDynamics: MixDynamics? = null
    private var lastMixMakeup = 1.0
    private var loudnessMeter: LoudnessMeter? = null
    private var meterSampleRate = 0
    private var meterChannels = 0
    private var meterBlocks = 0
    private var meterLastEvalBlocks = 0
    private var meterBlockDone = false

    // AuraMix overlap stage: inside the fade-out window the next track's head PCM (captured by
    // AuraMixHeadSource into a silent buffer) is mixed under the fading current track.
    private var activeHeadMix: AuraMixGainController.HeadMixCommand? = null
    private var lastHeadMixSeq = -1L
    private var lastHeadRevision = 0L
    private var headMixActive = false
    private var headMixPos = 0.0
    // Consecutive frames where the overlap is audible but the head PCM cannot advance (buffer
    // exhausted/short/format mismatch). If this persists well before the window end, A would keep
    // fading toward silence with no B underneath → seconds of dead air. Recover A instead.
    private var headStarvedFrames = 0
    // The head runs through its own engine instance so its timbre matches the main stream (the
    // main engine's filter state belongs to the current track and must not be disturbed).
    private var headEngine: DspEngine? = null
    private var headIn = DoubleArray(0)
    private var headOut = DoubleArray(0)
    // v84: 3-band EQ-swap fusion. Main path (A) and head (B) are split by two 1-pole low-passes
    // into low / mid / high bands; during the overlap the lows swap late (A keeps the bass until
    // past the middle, then hands over), the highs blend early (B's air/attack enters first) and
    // the mids cross with the classic equal-power curve. Every band uses complementary cos/sin
    // gains, so the summed power stays constant while the two songs fuse instead of stacking.
    private var filtALow = DoubleArray(0)
    private var filtAMid = DoubleArray(0)
    private var filtBLow = DoubleArray(0)
    private var filtBMid = DoubleArray(0)
    private var lpLowCoeff = 0.0
    private var lpMidCoeff = 0.0
    // v93 envelope followers for rhythm-glue sidechain (keyed by the actual head PCM, so it
    // works even when no stable BPM/tempo match exists).
    private var bEnvFast = 0.0
    private var bEnvSlow = 0.0
    private var bEnvFastPole = 0.0
    private var bEnvSlowPole = 0.0
    // One-shot diagnostic flags for the exported AuraMix test report (never affect audio).
    private var headMixLogStart = false
    private var headMixLogEnd = false
    private var headMixLogShort = false
    private var headMixLogMismatch = false
    private var fadeOutLogChecked = false
    // v86 hand-off gate: media-time master ramp applied after all other gains; survives stream
    // changes/flushes so the old player can be muted while the helper carries the next track.
    private var activeHandoffGate: AuraMixGainController.HandoffGateCommand? = null
    private var lastHandoffGateSeq = -1L
    private var handoffGateActive = false
    // V3.9.77 helper 侧门控渐入：与主路 gate（cos）互补的 sin 曲线，跑在 helper 自己的音频线程
    // 和媒体时间上。主线程卡顿只会晚一点发起代理换主，不再造成「主路已淡出、helper 还没进场」。
    private var activeHandoffFadeIn: AuraMixGainController.HandoffFadeInCommand? = null
    private var lastHandoffFadeInSeq = -1L
    private var handoffFadeInActive = false
    private var handoffFadeInLogBegin = false
    private var handoffFadeInLogEnd = false
    // v88 smart-source replan bridge: while active, the old overlap envelope is released from
    // the exact point it had reached (old head fades out, A returns to full) instead of snapping.
    private var lastBridgeSeq = -1L
    private var bridgeActive = false
    private var bridgeRemainingFrames = 0
    private var bridgeTotalFrames = 1
    private var bridgeP = 0.0
    private var bridgeEq = false
    // v96 vocal-aware arranged bridge: during its window the processor replaces P1's output with
    // the pre-rendered A-outro + B-intro arrangement; the hand-off gate then closes at the end.
    private var activeVocalBridge: AuraMixGainController.VocalBridgeCommand? = null
    private var lastVocalBridgeSeq = -1L
    private var lastVocalBridgeRevision = 0L
    private var vocalBridgeActive = false
    private var vocalBridgePos = 0.0
    private var vocalBridgeLogStart = false
    private var vocalBridgeLogEnd = false
    private var vocalBridgeLogShort = false
    private var vocalBridgeLogMismatch = false

    private fun resetVocalBridgeLogs() {
        vocalBridgeLogStart = false
        vocalBridgeLogEnd = false
        vocalBridgeLogShort = false
        vocalBridgeLogMismatch = false
    }

    private fun resetFusionFilters() {
        if (filtALow.isNotEmpty()) filtALow.fill(0.0)
        if (filtAMid.isNotEmpty()) filtAMid.fill(0.0)
        if (filtBLow.isNotEmpty()) filtBLow.fill(0.0)
        if (filtBMid.isNotEmpty()) filtBMid.fill(0.0)
        bEnvFast = 0.0
        bEnvSlow = 0.0
    }

    private fun smooth01(x: Double): Double {
        val c = x.coerceIn(0.0, 1.0)
        return c * c * (3.0 - 2.0 * c)
    }

    private fun posMod(value: Long, mod: Long): Long {
        val r = value % mod
        return if (r < 0L) r + mod else r
    }

    private fun resetHeadMixLogFlags() {
        headMixLogStart = false
        headMixLogEnd = false
        headMixLogShort = false
        headMixLogMismatch = false
    }

    fun setChunkPresentationTimeUs(timeUs: Long) {
        chunkTimeUs = timeUs
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding !in encodings || inputAudioFormat.channelCount !in 1..32 || inputAudioFormat.sampleRate !in 8000..384000)
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        AuraMixDiag.log(
            "processor flush fmt=${inputAudioFormat.sampleRate}Hz/${inputAudioFormat.channelCount}ch " +
                "enc=${inputAudioFormat.encoding} prevFadeOut=${activeFadeOut != null} prevHeadMix=${activeHeadMix != null} " +
                "prevVocalBridge=${activeVocalBridge != null}",
        )
        resetHeadMixLogFlags()
        resetVocalBridgeLogs()
        // 同一首歌内的 flush（换主/切源后重选音轨、seek 等）不应把实时增益打回 1.0 再重新爬坡——
        // 那正是切歌后“音量先掉一下再回来”的来源。同曲 flush 保留当前 normGain 作起点，
        // 目标值交给 queueInput 的常规逻辑平滑接管；跨曲 flush 仍按新曲从 1.0 重新起步。
        val flushGen = runCatching { trackGeneration() }.getOrDefault(-1L)
        val sameTrackFlush = lastTrackGen >= 0L && flushGen == lastTrackGen
        val carriedNormGain = if (sameTrackFlush) normGain else 1.0
        val carriedNormTarget = if (sameTrackFlush) normTarget else 1.0
        fadeOutLogChecked = false
        applied = null; engine = null; previous = null; remaining = 0
        val chCount = inputAudioFormat.channelCount.coerceAtLeast(0)
        input = DoubleArray(chCount)
        output = DoubleArray(chCount); oldOutput = DoubleArray(chCount)
        tpPrev1 = DoubleArray(chCount); tpPrev2 = DoubleArray(chCount)
        tpGain = 1.0
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
        channels = chCount.coerceAtLeast(1)
        tpAttack = exp(-1.0 / (sampleRate * 0.0005))
        tpRelease = exp(-1.0 / (sampleRate * 0.15))
        transitionFrames = (sampleRate * .03).toInt().coerceAtLeast(1)
        val chN = input.size
        if (chN > 0) {
            if (filtALow.size != chN) {
                filtALow = DoubleArray(chN); filtAMid = DoubleArray(chN)
                filtBLow = DoubleArray(chN); filtBMid = DoubleArray(chN)
            }
            resetFusionFilters()
        }
        lpLowCoeff = 1.0 - exp(-2.0 * PI * 180.0 / sampleRate)
        lpMidCoeff = 1.0 - exp(-2.0 * PI * 2400.0 / sampleRate)
        bEnvFastPole = exp(-1.0 / (sampleRate * 0.012))
        bEnvSlowPole = exp(-1.0 / (sampleRate * 0.18))
        normAttackPole = exp(-1.0 / (sampleRate * 0.25))
        normReleasePole = exp(-1.0 / (sampleRate * 0.80))
        // v98/v99: bridge trim handed over to a promoted main player glides back to unity slowly so
        // the first sung phrase of the next track never gets a fast +-4 dB level shift.
        fixedReleasePole = exp(-1.0 / (sampleRate * 4.0))
        if (input.isNotEmpty() && inputAudioFormat.sampleRate in 8000..384000) {
            val gen = trackGeneration()
            if (analyzer == null || gen != lastTrackGen) {
                lastTrackGen = gen
                analyzer = SmartTuningAnalyzer(inputAudioFormat.sampleRate, input.size)
            }
        }
        if (loudnessMeter == null || meterSampleRate != sampleRate || meterChannels != channels) {
            loudnessMeter = LoudnessMeter(sampleRate, channels)
            meterSampleRate = sampleRate
            meterChannels = channels
        } else {
            loudnessMeter?.reset()
        }
        meterBlocks = 0
        meterLastEvalBlocks = 0
        activeFadeOut = null
        fadeOutChecked = false
        fadeOutHoldFrames = 0
        activeHeadMix = null
        headMixActive = false
        headMixPos = 0.0
        headStarvedFrames = 0
        headEngine = null
        lastHeadRevision = mix?.headRevision ?: lastHeadRevision
        activeVocalBridge = null
        vocalBridgeActive = false
        vocalBridgePos = 0.0
        lastVocalBridgeSeq = -1L
        lastVocalBridgeRevision = mix?.vocalBridgeRevision ?: lastVocalBridgeRevision
        recoverRemaining = 0
        fadeInActive = false
        fadeInPos = 0
        fadeGain = 1.0
        normGain = carriedNormGain
        normTarget = carriedNormTarget
        lastOfflineGainDb = Double.NaN
        lastFixedGainDb = Double.NaN
        fixedTrimReleasing = false
        val ctrl = mix
        if (ctrl != null) {
            ctrl.inputSampleRate = sampleRate
            ctrl.inputChannels = channels
            val pendingIn = ctrl.pendingFadeIn
            if (pendingIn != null && pendingIn.seq != lastFadeInSeq) {
                lastFadeInSeq = pendingIn.seq
                ctrl.consumeFadeIn(pendingIn.seq)
                fadeInTotal = (sampleRate.toLong() * pendingIn.durationMs / 1000L).toInt().coerceAtLeast(1)
                fadeInPos = 0
                fadeInActive = true
                fadeGain = 0.0
            }
            val pendingOut = ctrl.fadeOut
            if (pendingOut != null) {
                lastFadeOutSeq = pendingOut.seq
                ctrl.consumeFadeOut(pendingOut.seq)
            }
            lastCancelRevision = ctrl.cancelRevision
            bridgeActive = false
            bridgeRemainingFrames = 0
            if (!sameTrackFlush) {
                if (ctrl.loudnessEnabled) {
                    val db = ctrl.offlineGainDb
                    lastOfflineGainDb = db
                    if (db.isFinite()) {
                        normGain = 10.0.pow(db / 20.0)
                        normTarget = normGain
                    }
                } else {
                    // v98: bridge helper with a fixed trim (global loudness off) starts already at
                    // its target gain so the rendered bridge tail and the helper output match exactly.
                    val fixed = ctrl.fixedGainDb
                    if (fixed.isFinite()) {
                        normGain = 10.0.pow(fixed / 20.0)
                        normTarget = normGain
                    }
                }
            }
            ctrl.audioEnvelopeActive = fadeInActive
        }
    }

    /** 旁路直通分支的轻量输入 RMS 扫描：只在实时尾奏兜底开启时调用，不改变任何 PCM。 */
    private fun measurePcmInputRmsDb(src: ByteBuffer, encoding: Int, channels: Int): Float {
        if (!src.hasRemaining() || channels <= 0) return Float.NaN
        var sumSq = 0.0
        var count = 0
        try {
            when (encoding) {
                C.ENCODING_PCM_8BIT -> while (src.hasRemaining()) {
                    val v = ((src.get().toInt() and 255) - 128).toDouble() / 128.0
                    sumSq += v * v; count++
                }
                C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> {
                    val sampleBytes = 2 * channels
                    while (src.remaining() >= sampleBytes) {
                        for (ch in 0 until channels) {
                            val v = src.short.toDouble() / 32768.0
                            sumSq += v * v; count++
                        }
                    }
                }
                C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                    val sampleBytes = 3 * channels
                    val bigEndian = encoding == C.ENCODING_PCM_24BIT_BIG_ENDIAN
                    while (src.remaining() >= sampleBytes) {
                        for (ch in 0 until channels) {
                            val first = src.get().toInt()
                            val second = src.get().toInt()
                            val third = src.get().toInt()
                            val value = if (bigEndian) {
                                (third and 255) or ((second and 255) shl 8) or (first shl 16)
                            } else {
                                (first and 255) or ((second and 255) shl 8) or (third shl 16)
                            }
                            val v = value.toDouble() / 8388608.0
                            sumSq += v * v; count++
                        }
                    }
                }
                C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
                    val sampleBytes = 4 * channels
                    while (src.remaining() >= sampleBytes) {
                        for (ch in 0 until channels) {
                            val v = src.int.toDouble() / 2147483648.0
                            sumSq += v * v; count++
                        }
                    }
                }
                else -> {
                    val sampleBytes = 4 * channels
                    while (src.remaining() >= sampleBytes) {
                        for (ch in 0 until channels) {
                            val v = src.float.toDouble().let { if (it.isFinite()) it.coerceIn(-4.0, 4.0) else 0.0 }
                            sumSq += v * v; count++
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            return Float.NaN
        }
        if (count <= 0) return Float.NaN
        return (10.0 * log10(sumSq / count + 1e-12)).toFloat()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val activeStyle = smartStyle()
        val gen = trackGeneration()
        if (gen != lastTrackGen || (!wasSmart && activeStyle != null)) {
            lastTrackGen = gen
            analyzer?.reset()
        }
        wasSmart = activeStyle != null
        val desired = if (activeStyle != null) {
            val smartBase = analyzer?.currentConfig ?: SmartTuningAnalyzer.neutralConfig()
            BuiltInPresets.styled(smartBase, activeStyle)
        } else {
            config()
        }
        if (desired != applied) {
            previous = engine
            engine = DspEngine(desired, inputAudioFormat.sampleRate, input.size)
            applied = desired
            remaining = if (previous == null) 0 else transitionFrames
            if (activeStyle != null) onSmartConfig(desired)
        }
        val ctrl = mix
        val loudnessOn = ctrl?.loudnessEnabled == true
        if (ctrl != null) {
            val headRev = ctrl.headRevision
            if (headRev != lastHeadRevision) {
                lastHeadRevision = headRev
                if (activeHeadMix != null) {
                    AuraMixDiag.log(
                        "head mix dropped by revision (active=$headMixActive pos=${headMixPos.toInt()} " +
                            "frames=${activeHeadMix?.buffer?.frames})",
                    )
                }
                activeHeadMix = null
                headMixActive = false
                headEngine = null
                resetHeadMixLogFlags()
            }
            val vbRev = ctrl.vocalBridgeRevision
            if (vbRev != lastVocalBridgeRevision) {
                lastVocalBridgeRevision = vbRev
                if (activeVocalBridge != null || vocalBridgeActive) {
                    AuraMixDiag.log(
                        "vocal bridge dropped by revision (active=$vocalBridgeActive pos=${vocalBridgePos.toInt()} " +
                            "frames=${activeVocalBridge?.buffer?.frames})",
                    )
                }
                activeVocalBridge = null
                vocalBridgeActive = false
                vocalBridgePos = 0.0
                resetVocalBridgeLogs()
            }
            val cancel = ctrl.cancelRevision
            if (cancel != lastCancelRevision) {
                lastCancelRevision = cancel
                if (activeFadeOut != null || activeHeadMix != null || fadeInActive ||
                    activeVocalBridge != null || vocalBridgeActive
                ) {
                    AuraMixDiag.log(
                        "audio: cancel revision cleared fadeOut=${activeFadeOut != null} headMix=${activeHeadMix != null} " +
                            "vocalBridge=${activeVocalBridge != null} fadeIn=$fadeInActive " +
                            "fadeGain=${(fadeGain * 100).roundToInt() / 100.0}",
                    )
                }
                activeFadeOut = null
                activeHeadMix = null
                headMixActive = false
                headEngine = null
                resetHeadMixLogFlags()
                activeVocalBridge = null
                vocalBridgeActive = false
                vocalBridgePos = 0.0
                resetVocalBridgeLogs()
                fadeInActive = false
                bridgeActive = false
                bridgeRemainingFrames = 0
                recoverFrom = fadeGain
                recoverRemaining = transitionFrames.coerceAtLeast(1)
            }
            val fadeOut = ctrl.fadeOut
            if (fadeOut != null && fadeOut.seq != lastFadeOutSeq) {
                lastFadeOutSeq = fadeOut.seq
                activeFadeOut = fadeOut
                fadeOutChecked = false
                fadeOutLogChecked = false
                fadeOutHoldFrames = 0
                fadeInActive = false
                recoverRemaining = 0
                ctrl.consumeFadeOut(fadeOut.seq)
                AuraMixDiag.log(
                    "fade-out armed ${fadeOut.startUs / 1000}..${fadeOut.endUs / 1000} ms " +
                        "ctlIn=${ctrl.inputSampleRate}Hz/${ctrl.inputChannels}ch",
                )
            }
            val headCmd = ctrl.headMix
            if (headCmd != null && headCmd.seq != lastHeadMixSeq) {
                lastHeadMixSeq = headCmd.seq
                activeHeadMix = headCmd
                headMixActive = false
                headMixPos = 0.0
                headStarvedFrames = 0
                headEngine = null
                resetHeadMixLogFlags()
                AuraMixDiag.log(
                    "head mix armed ${headCmd.startUs / 1000}..${headCmd.endUs / 1000} ms bGain=" +
                        ((headCmd.bGain * 100).roundToInt() / 100.0) +
                        " frames=${headCmd.buffer.frames}/${headCmd.buffer.capacityFrames}@${headCmd.buffer.sampleRate}Hz/${headCmd.buffer.channels}ch " +
                        "proc=${sampleRate}Hz/${channels}ch",
                )
            }
            val vocalCmd = ctrl.vocalBridge
            if (vocalCmd != null && vocalCmd.seq != lastVocalBridgeSeq) {
                lastVocalBridgeSeq = vocalCmd.seq
                activeVocalBridge = vocalCmd
                vocalBridgeActive = false
                vocalBridgePos = 0.0
                resetVocalBridgeLogs()
                AuraMixDiag.log(
                    "vocal bridge armed ${vocalCmd.startUs / 1000}..${vocalCmd.endUs / 1000} ms " +
                        "frames=${vocalCmd.buffer.frames}/${vocalCmd.buffer.capacityFrames}@" +
                        "${vocalCmd.buffer.sampleRate}Hz/${vocalCmd.buffer.channels}ch " +
                        "proc=${sampleRate}Hz/${channels}ch gain=${(vocalCmd.gain * 100).roundToInt() / 100.0}",
                )
            }
            if (loudnessOn) {
                val offline = ctrl.offlineGainDb
                if (gainValueChanged(offline, lastOfflineGainDb)) {
                    lastOfflineGainDb = offline
                    if (offline.isFinite()) {
                        val target = 10.0.pow(offline / 20.0)
                        if (snapNextGainChange) {
                            // 跨曲/切源后的第一帧直接对准新曲目标增益；点击保护由 20~30ms 的 fadeIn
                            // 负责，不再让上一首的响度差（常见 4~7dB）拖慢到几百毫秒。
                            snapNextGainChange = false
                            fixedTrimReleasing = false
                            normGain = target
                            normTarget = target
                            AuraMixDiag.log(
                                "norm gain snapped for new stream: offlineDb=$offline gain=${(target * 100).roundToInt() / 100.0}",
                            )
                        } else {
                            normTarget = target
                        }
                    } else {
                        // 新曲切到实时响度时保持当前 normGain 连续，随后由实时表接管。
                        // v88: offline gain vanished (e.g. track replaced by a streaming source).
                        // Hand over to the live loudness meter from the current norm gain instead
                        // of jumping to 1.0 and re-earning the whole level on the ears.
                        normTarget = normGain
                        meterBlocks = 0
                        meterLastEvalBlocks = 0
                        loudnessMeter?.reset()
                    }
                }
            } else {
                val fixed = ctrl.fixedGainDb
                if (fixed.isFinite()) {
                    normTarget = 10.0.pow(fixed / 20.0)
                    lastFixedGainDb = fixed
                    fixedTrimReleasing = false
                } else {
                    if (lastFixedGainDb.isFinite()) fixedTrimReleasing = true
                    lastFixedGainDb = Double.NaN
                    normTarget = 1.0
                }
                lastOfflineGainDb = Double.NaN
            }
            val hg = ctrl.handoffGate
            if (hg != null && hg.seq != lastHandoffGateSeq) {
                lastHandoffGateSeq = hg.seq
                activeHandoffGate = hg
                AuraMixDiag.log("handoff gate armed ${hg.startUs / 1000}..${hg.endUs / 1000} ms curve=${if (hg.equalPower) "equal-power" else "linear"}")
            }
            if (ctrl.handoffGate == null && !ctrl.handoffActive && !ctrl.handoffStayMuted) {
                activeHandoffGate = null
            }
            val hfi = ctrl.handoffFadeIn
            if (hfi != null && hfi.seq != lastHandoffFadeInSeq) {
                lastHandoffFadeInSeq = hfi.seq
                activeHandoffFadeIn = hfi
                handoffFadeInLogBegin = false
                handoffFadeInLogEnd = false
                AuraMixDiag.log(
                    "handoff fade-in armed ${hfi.startUs / 1000}..${hfi.endUs / 1000} ms " +
                        "curve=${if (hfi.equalPower) "equal-power" else "linear"} (helper media time)",
                )
            }
            if (hfi == null && activeHandoffFadeIn != null) activeHandoffFadeIn = null
        }
        handoffGateActive = ctrl?.let { it.handoffActive || it.handoffStayMuted } == true
        handoffFadeInActive = activeHandoffFadeIn != null
        val offlineFinite = lastOfflineGainDb.isFinite()
        val feedMeter = loudnessOn && !offlineFinite
        val envWasActive = activeFadeOut != null || activeHeadMix != null || headMixActive || fadeInActive || recoverRemaining > 0 ||
            activeVocalBridge != null || vocalBridgeActive ||
            bridgeActive || abs(fadeGain - 1.0) > 1e-4 || handoffGateActive || handoffFadeInActive
        val mixMustProcess = envWasActive || loudnessOn || abs(normGain - 1.0) > 1e-4 || abs(normTarget - normGain) > 1e-4
        if (!mixMustProcess) ctrl?.outputEnvelope = 1f

        val bytes = inputBuffer.remaining()
        val encoding = inputAudioFormat.encoding
        val chCount = input.size
        val bigEndian = encoding == C.ENCODING_PCM_16BIT_BIG_ENDIAN || encoding == C.ENCODING_PCM_24BIT_BIG_ENDIAN || encoding == C.ENCODING_PCM_32BIT_BIG_ENDIAN
        val order = if (bigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        val sampleBytes = when (encoding) { C.ENCODING_PCM_8BIT -> 1; C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> 2; C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> 3; else -> 4 }
        require(bytes % (chCount * sampleBytes) == 0) { "PCM_FRAME_ALIGNMENT" }
        val buffer = replaceOutputBuffer(bytes).order(order)
        val dspBypass = desired.bypass && remaining == 0 && activeStyle == null
        val bridgeCmd = ctrl?.replanBridge
        if (bridgeCmd != null && bridgeCmd.seq != lastBridgeSeq) {
            lastBridgeSeq = bridgeCmd.seq
            val liveOut = activeFadeOut
            val hm = activeHeadMix
            val span = liveOut?.let { (it.endUs - it.startUs).coerceAtLeast(1L) } ?: 1L
            val pNow = liveOut?.let { ((chunkTimeUs - it.startUs).toDouble() / span).coerceIn(0.0, 1.0) } ?: 1.0
            if (liveOut == null || pNow <= 0.0 || pNow >= 1.0) {
                bridgeActive = false
                activeFadeOut = null
                activeHeadMix = null
                headMixActive = false
                headEngine = null
                fadeGain = 1.0
                fadeInActive = false
                recoverRemaining = 0
                ctrl.audioEnvelopeActive = false
                AuraMixDiag.log(
                    "replan bridge skip: no audible envelope p=${((pNow * 100).roundToInt() / 100.0)} " +
                        "hasOut=${liveOut != null} hasHead=${hm != null}",
                )
            } else {
                bridgeActive = true
                bridgeP = pNow
                bridgeEq = hm?.eqFusion == true
                bridgeTotalFrames = (sampleRate.toLong() * bridgeCmd.durationMs / 1000L).toInt().coerceAtLeast(1)
                bridgeRemainingFrames = bridgeTotalFrames
                recoverRemaining = 0
                if (hm != null && (bridgeEq || !headMixActive)) {
                    headMixActive = true
                    headMixPos = hm.startFrameOffset.toDouble() +
                        (chunkTimeUs - liveOut.startUs).toDouble() * hm.buffer.sampleRate / 1_000_000.0
                    prepareHeadEngine(desired, channels, dspBypass)
                }
                AuraMixDiag.log(
                    "replan bridge start p=${((pNow * 100).roundToInt() / 100.0)} dur=${bridgeCmd.durationMs}ms " +
                        "eq=${bridgeEq} hasHead=${hm != null} frames=${hm?.buffer?.frames}",
                )
            }
        }
        val protectBypass = dspBypass && (antiClipping() || mixMustProcess)
        var frameEnvelope = 1.0
        if (dspBypass && !protectBypass) {
            // Preserve every PCM byte, including -32768. No float conversion, gain or limiter.
            tpGain = 1.0
            tpPrev1.fill(0.0); tpPrev2.fill(0.0)
            ctrl?.audioEnvelopeActive = false
            if (ctrl != null) {
                val measureLevel = ctrl.realtimeInputEnergyEnabled || ctrl.liveOutputRmsEnabled
                val levelDb = if (measureLevel) {
                    measurePcmInputRmsDb(inputBuffer.duplicate().order(order), encoding, chCount)
                } else {
                    Float.NaN
                }
                ctrl.liveInputRmsDb = if (ctrl.realtimeInputEnergyEnabled) levelDb else Float.NaN
                if (ctrl.liveOutputRmsEnabled && levelDb.isFinite()) {
                    // Bypass outputs the input unchanged; keep the pre-window A reference fresh.
                    ctrl.liveOutputRmsDb = levelDb
                }
            }
            buffer.put(inputBuffer)
        } else {
            inputBuffer.order(order)
            val useFinalLimiter = protectBypass || mixMustProcess
            var frameIndex = 0
            var blockSumSq = 0.0
            var blockSamples = 0
            var renderedSnapshot = -1
            var bridgeRenderedSnapshot = -1
            while (inputBuffer.hasRemaining()) {
                var gateThisFrame = 1.0
                var handoffFadeInThisFrame = 1.0
                for (ch in 0 until chCount) input[ch] = when (encoding) {
                    C.ENCODING_PCM_8BIT -> ((inputBuffer.get().toInt() and 255) - 128).toDouble() / 128
                    C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> inputBuffer.short.toDouble() / 32768
                    C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                        val first = inputBuffer.get().toInt(); val second = inputBuffer.get().toInt(); val third = inputBuffer.get().toInt()
                        val value = if (bigEndian) (third and 255) or ((second and 255) shl 8) or (first shl 16)
                            else (first and 255) or ((second and 255) shl 8) or (third shl 16)
                        value.toDouble() / 8388608
                    }
                    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> inputBuffer.int.toDouble() / 2147483648.0
                    else -> inputBuffer.float.toDouble().let { if (it.isFinite()) it.coerceIn(-4.0, 4.0) else 0.0 }
                }
                for (ch in 0 until chCount) {
                    val v = input[ch]
                    blockSumSq += v * v
                }
                blockSamples += chCount
                val frameTimeUs = chunkTimeUs + frameIndex.toLong() * 1_000_000L / sampleRate.coerceAtLeast(1)

                // Advance the AuraMix envelope on this frame's media timestamp. This keeps the
                // fade sample-accurate even though the codec/renderer wrote ahead of AudioTrack.
                var headGain = 0.0
                var headAdvanced = false
                var eqFusion = false
                var fusionBreath = 1.0
                var gALow = 1.0
                var gAMid = 1.0
                var gAHigh = 1.0
                var gBLow = 0.0
                var gBMid = 0.0
                var gBHigh = 0.0
                if (bridgeActive) {
                    val k = (1.0 - bridgeRemainingFrames.toDouble() / bridgeTotalFrames.coerceAtLeast(1))
                        .coerceIn(0.0, 1.0)
                    val p = bridgeP
                    val hmB = activeHeadMix
                    if (bridgeEq && hmB != null && headMixActive) {
                        eqFusion = true
                        val bassMix = smooth01((p - 0.40) / 0.55)
                        val highMix = smooth01(p / 0.70)
                        val aLow0 = cos(bassMix * PI * 0.5); val bLow0 = sin(bassMix * PI * 0.5)
                        val aHigh0 = cos(highMix * PI * 0.5); val bHigh0 = sin(highMix * PI * 0.5)
                        val aMid0 = cos(p * PI * 0.5); val bMid0 = sin(p * PI * 0.5)
                        gALow = aLow0 + (1.0 - aLow0) * k
                        gAMid = aMid0 + (1.0 - aMid0) * k
                        gAHigh = aHigh0 + (1.0 - aHigh0) * k
                        gBLow = bLow0 * (1.0 - k)
                        gBMid = bMid0 * (1.0 - k)
                        gBHigh = bHigh0 * (1.0 - k)
                    } else {
                        val a0 = cos(p * PI * 0.5)
                        fadeGain = a0 + (1.0 - a0) * k
                        if (hmB != null && headMixActive) {
                            headGain = sin(p * PI * 0.5) * hmB.bGain * (1.0 - k)
                        }
                    }
                    bridgeRemainingFrames--
                    if (bridgeRemainingFrames <= 0) {
                        bridgeActive = false
                        eqFusion = false
                        fadeGain = 1.0
                        headGain = 0.0
                        activeFadeOut = null
                        activeHeadMix = null
                        headMixActive = false
                        headEngine = null
                        fadeOutHoldFrames = 0
                        resetHeadMixLogFlags()
                        ctrl?.audioEnvelopeActive = false
                        AuraMixDiag.log("replan bridge done: A restored to full, old head faded out")
                    }
                } else if (recoverRemaining > 0) {
                    fadeGain = recoverFrom + (1.0 - recoverFrom) * (1.0 - recoverRemaining.toDouble() / transitionFrames.coerceAtLeast(1))
                    recoverRemaining--
                    if (recoverRemaining == 0) fadeGain = 1.0
                } else {
                    val out = activeFadeOut
                    if (out != null) {
                        val tUs = chunkTimeUs + frameIndex * 1_000_000L / sampleRate
                        if (!fadeOutChecked) {
                            fadeOutChecked = true
                            if (!fadeOutLogChecked) {
                                fadeOutLogChecked = true
                                val hm = activeHeadMix
                                AuraMixDiag.log(
                                    "fade-out reached audio: t=${tUs / 1000}ms window=${out.startUs / 1000}..${out.endUs / 1000} ms " +
                                        "out=${sampleRate}Hz/${chCount}ch headCmd=" +
                                        (hm?.let { "${it.startUs / 1000}..${it.endUs / 1000}ms frames=${it.buffer.frames}/${it.buffer.capacityFrames} fmt=${it.buffer.sampleRate}Hz/${it.buffer.channels}ch" }
                                            ?: "-"),
                                )
                            }
                            // The command reached the audio thread after its window already
                            // passed (source swap, seek, long renderer look-ahead). Fading to
                            // zero here would silence the rest of the stream, so drop it.
                            if (tUs >= out.endUs) dropFadeOut("window already passed")
                        }
                        val live = activeFadeOut
                        if (live != null) {
                            when {
                                tUs <= live.startUs -> {
                                    fadeOutHoldFrames = 0
                                    fadeGain = 1.0
                                    headMixActive = false
                                }
                                tUs >= live.endUs -> {
                                    fadeGain = 0.0
                                    headMixActive = false
                                    val hmEnd = activeHeadMix
                                    if (hmEnd != null && !headMixLogEnd) {
                                        headMixLogEnd = true
                                        AuraMixDiag.log(
                                            "head mix WINDOW END t=${tUs / 1000}ms headPos=${headMixPos.toInt()}/${hmEnd.buffer.frames} " +
                                                "bGain=${((hmEnd.bGain * 100).roundToInt() / 100.0)}",
                                        )
                                    }
                                    fadeOutHoldFrames++
                                    // A committed transition seeks to the next item right at the
                                    // end of the window. Holding silence longer than this means
                                    // the seek never happened, so recover instead of staying mute.
                                    if (fadeOutHoldFrames > holdLimitFrames) dropFadeOut("hold timeout")
                                }
                                else -> {
                                    fadeOutHoldFrames = 0
                                    val p = (tUs - live.startUs).toDouble() / (live.endUs - live.startUs).toDouble()
                                    fadeGain = cos(p * PI * 0.5)
                                    // True overlap: equal-power B ramp (sin) on the same window.
                                    // A*cos(pπ/2) and B*sin(pπ/2) both sound at the same time.
                                    val hm = activeHeadMix
                                    if (hm != null && hm.startUs == live.startUs && hm.endUs == live.endUs) {
                                        if (!headMixActive) {
                                            headMixActive = true
                                            if (mixDynamics == null) mixDynamics = MixDynamics(sampleRate) else mixDynamics?.reset()
                                            // v84: start at the detected musical onset (skip leading silence) so
                                            // the overlap begins exactly on the next track's first audible note.
                                            headMixPos = hm.startFrameOffset +
                                                (tUs - live.startUs).toDouble() * hm.buffer.sampleRate / 1_000_000.0
                                            prepareHeadEngine(desired, chCount, dspBypass)
                                            if (!headMixLogStart) {
                                                headMixLogStart = true
                                                val fmtOk = hm.buffer.channels == chCount && hm.buffer.sampleRate == sampleRate
                                                val mode = when {
                                                    hm.eqFusion && hm.beatMash &&
                                                        hm.beatMs >= 250.0 && hm.nextBeatMs >= 250.0 -> "beat-mash"
                                                    hm.eqFusion -> "eq3-fusion"
                                                    else -> "equal-power"
                                                }
                                                val beatNote = if (mode == "beat-mash") {
                                                    " beatMs=${(hm.beatMs * 10).roundToInt() / 10.0}/${(hm.nextBeatMs * 10).roundToInt() / 10.0}" +
                                                        " beatAnchor=${hm.beatAnchorUs / 1000}ms bAnchor=${hm.nextBeatAnchorUs / 1000}ms" +
                                                        " bassSwap=${hm.bassSwapAtUs / 1000}ms/${hm.bassSwapLenUs / 1000}ms"
                                                } else ""
                                                AuraMixDiag.log(
                                                    "head mix ACTIVE t=${tUs / 1000}ms p=${(p * 100).roundToInt() / 100.0} " +
                                                        "window=${live.startUs / 1000}..${live.endUs / 1000} ms " +
                                                        "mode=$mode$beatNote engine=v94bar " +
                                                        "style=${(hm.styleDistance * 100).roundToInt() / 100.0} " +
                                                        "skip=${hm.startFrameOffset} headFrames=${hm.buffer.frames}/${hm.buffer.capacityFrames} " +
                                                        "headFmt=${hm.buffer.sampleRate}Hz/${hm.buffer.channels}ch " +
                                                        "out=${sampleRate}Hz/${chCount}ch fmtMatch=$fmtOk dspBypass=$dspBypass " +
                                                        "bGain=${(hm.bGain * 100).roundToInt() / 100.0} pos=${headMixPos.toInt()}",
                                                )
                                            }
                                        }
                                        if (hm.eqFusion) {
                                            eqFusion = true
                                            val style = hm.styleDistance.coerceIn(0.0, 1.0)
                                            // v106: equal-power complementary band crossfades.
                                            // high band enters first (air), then mid, then low;
                                            // every band uses A=cos(s·π/2), B=sin(s·π/2) on the same
                                            // progress so band power sums to 1 with no 0.60–0.90 dead zone.
                                            // All bands finish by p=0.86 (before the gate at p>=0.848).
                                            val bufB = hm.buffer
                                            val frameB = headMixPos.toInt()
                                            val bAbs = if (bufB.channels == chCount && frameB >= 0 && frameB < bufB.frames) {
                                                var sum = 0.0
                                                for (c in 0 until chCount) sum += abs(bufB.rawSample(frameB, c))
                                                sum / chCount
                                            } else {
                                                0.0
                                            }
                                            bEnvFast = bAbs + bEnvFastPole * (bEnvFast - bAbs)
                                            bEnvSlow = bAbs + bEnvSlowPole * (bEnvSlow - bAbs)
                                            val transient = ((bEnvFast - bEnvSlow) / (bEnvSlow + 0.03)).coerceIn(0.0, 1.3)
                                            val glueGate = smooth01((p - 0.16) / 0.14) *
                                                (1.0 - smooth01((p - 0.86) / 0.10))
                                            val glueDepth = (0.04 + 0.045 * style) * glueGate *
                                                (0.35 + 0.65 * (bEnvSlow / (bEnvSlow + 0.04)))
                                            val glue = 1.0 - glueDepth * (transient / 1.15).coerceIn(0.0, 1.0)

                                            val band = EqFusionCurves.gains(p)
                                            var aLow = band.aLow
                                            var aMid = band.aMid
                                            var aHigh = band.aHigh
                                            var bLow = band.bLow
                                            var bMid = band.bMid
                                            var bHigh = band.bHigh

                                            if (hm.beatMash && hm.beatMs >= 250.0 && hm.nextBeatMs >= 250.0) {
                                                val beatAUs = (hm.beatMs * 1000.0).toLong().coerceAtLeast(1L)
                                                val beatBUs = (hm.nextBeatMs * 1000.0).toLong().coerceAtLeast(1L)
                                                val phA = posMod(frameTimeUs - hm.beatAnchorUs, beatAUs).toDouble() / beatAUs
                                                val phB = posMod(frameTimeUs - hm.nextBeatAnchorUs, beatBUs).toDouble() / beatBUs
                                                val shapeA = (1.0 - phA) * (1.0 - phA)
                                                val shapeB = (1.0 - phB) * (1.0 - phB)
                                                // beat pump fades to zero before the handoff so B is
                                                // exactly unity on the downbeat that follows the window.
                                                val beatGate = smooth01((p - 0.14) / 0.12) *
                                                    (1.0 - smooth01((p - 0.80) / 0.16))
                                                val pumpHigh = 1.0 - 0.06 * shapeB * beatGate
                                                val pumpBody = 1.0 - 0.03 * shapeB * beatGate
                                                bHigh *= pumpHigh
                                                bMid *= pumpBody
                                                bLow *= pumpBody
                                                val duckA = 1.0 - 0.06 * shapeA *
                                                    smooth01((p - 0.10) / 0.12) *
                                                    (1.0 - smooth01((p - 0.55) / 0.15))
                                                aLow *= duckA
                                                aMid *= 1.0 - (1.0 - duckA) * 0.6
                                                aHigh *= 1.0 - (1.0 - duckA) * 0.4
                                            }
                                            gALow = aLow * (1.0 - (1.0 - glue) * 0.45)
                                            gAMid = aMid * glue
                                            gAHigh = aHigh * glue
                                            gBLow = bLow
                                            gBMid = bMid
                                            gBHigh = bHigh
                                            // 响度守恒补偿：按等功率假设把 A/B 三频段增益的能量归一到 ~1，
                                            // 抵消低/中频延后交接、粘合衰减与节拍抽吸造成的切歌瞬间音量下陷。
                                            // 响度守恒补偿：同时计入 A 的 normGain 与 B 的 bGain，并以等功率
                                            // 过渡的端点（A 端 = normGain²，B 端 = bGain²）作为参考，
                                            // 保证窗口起止两端 energyComp 都自然回到 1.0，不产生电平台阶。
                                            val aLevelSq = normGain * normGain
                                            val bLevelSq = hm.bGain * hm.bGain
                                            val gASq = gALow * gALow + gAMid * gAMid + gAHigh * gAHigh
                                            val gBSq = gBLow * gBLow + gBMid * gBMid + gBHigh * gBHigh
                                            val actualEnergy = (aLevelSq * gASq + bLevelSq * gBSq) / 3.0
                                            val bMix = sin(p * PI * 0.5)
                                            val expectedEnergy = aLevelSq + (bLevelSq - aLevelSq) * (bMix * bMix)
                                            val energyCompRaw = if (actualEnergy > 1e-6 && expectedEnergy > 0.0) {
                                                sqrt(expectedEnergy / actualEnergy).coerceIn(0.78, 1.30)
                                            } else 1.0
                                            // V3.9.78: 频段交接在 p≈0.86 完成后，主路输出的已经是纯 B 副本，
                                            // 此时响度守恒补偿只是主/helper 两份同曲副本之间的电平差：V3.9.77 日志
                                            // 里 gate 起点 energyComp 仍 1.09~1.13（+0.8~1.1 dB），换主后 helper 是
                                            // 原始 bGain 电平 → gate 末尾掉一下。像 MixDynamics 一样在 gate 前把
                                            // 补偿收到 1.0，让 gate 区间主/helper 严格同电平。
                                            val gateProgress = if (hm.endUs > hm.startUs) {
                                                (1.0 - HandoffSpeedPolicy.RAMP_START_LEAD_MS * 1_000.0 /
                                                    (hm.endUs - hm.startUs).toDouble()).coerceIn(0.70, 0.96)
                                            } else 0.90
                                            val compSettle = smooth01((p - (gateProgress - 0.06)) / 0.045)
                                            val energyComp = 1.0 + (energyCompRaw - 1.0) * (1.0 - compSettle)
                                            lastEnergyComp = energyComp
                                            gALow *= energyComp; gAMid *= energyComp; gAHigh *= energyComp
                                            gBLow *= energyComp; gBMid *= energyComp; gBHigh *= energyComp
                                            fusionBreath = 1.0 - 0.015 * sin(PI * smooth01((p - 0.44) / 0.44))
                                        } else {
                                            headGain = sin(p * PI * 0.5) * hm.bGain
                                        }
                                    }
                                }
                            }
                        }
                    } else if (fadeInActive) {
                        if (fadeInPos >= fadeInTotal) {
                            fadeInActive = false
                            fadeGain = 1.0
                        } else {
                            fadeInPos++
                            val p = fadeInPos.toDouble() / fadeInTotal.toDouble()
                            fadeGain = sin(p * PI * 0.5)
                            if (fadeInPos >= fadeInTotal) {
                                fadeInActive = false
                                fadeGain = 1.0
                            }
                        }
                    }
                }
                if (abs(normGain - normTarget) > 1e-6) {
                    val slowTrim = fixedTrimReleasing && !loudnessOn
                    val pole = when {
                        slowTrim -> fixedReleasePole
                        normTarget > normGain -> normAttackPole
                        else -> normReleasePole
                    }
                    normGain = normTarget + pole * (normGain - normTarget)
                    if (abs(normGain - normTarget) < 1e-6) {
                        normGain = normTarget
                        if (slowTrim) fixedTrimReleasing = false
                    }
                }

                if (feedMeter) {
                    meterBlockDone = loudnessMeter?.acceptFrame(input) == true
                }

                if (dspBypass) {
                    for (ch in 0 until chCount) output[ch] = input[ch]
                } else {
                    if (activeStyle != null && analyzer?.offerFrame(input) == true) {
                        val updated = BuiltInPresets.styled(analyzer!!.currentConfig, activeStyle)
                        if (updated != applied) {
                            previous = engine
                            engine = DspEngine(updated, inputAudioFormat.sampleRate, chCount)
                            applied = updated
                            remaining = if (previous == null) 0 else transitionFrames
                            onSmartConfig(updated)
                        }
                    }
                    engine!!.processFrame(input, output)
                    if (remaining > 0) {
                        previous!!.processFrame(input, oldOutput)
                        val mixFade = 1.0 - remaining.toDouble() / transitionFrames
                        for (ch in 0 until chCount) output[ch] = oldOutput[ch] * (1 - mixFade) + output[ch] * mixFade
                        remaining--
                        if (remaining == 0) previous = null
                    }
                }
                if (eqFusion) {
                    // v84: band-wise fusion. Split A and the head into low/mid/high with 1-pole
                    // crossovers and cross-fade each band with its own complementary curve.
                    val hmEq = activeHeadMix
                    val bufEq = hmEq?.buffer
                    val chOk = bufEq != null && hmEq != null && filtALow.size >= chCount && lpMidCoeff > 0.0 &&
                        bufEq.channels == chCount && bufEq.sampleRate == sampleRate
                    var frameEq = -1
                    var useHeadEq = false
                    val hdEq = headEngine
                    val dspHeadEq = hdEq != null && headIn.size == chCount && headOut.size == chCount
                    if (chOk) {
                        frameEq = headMixPos.toInt()
                        useHeadEq = frameEq >= 0 && frameEq < bufEq!!.frames
                        if (useHeadEq) {
                            if (dspHeadEq) {
                                for (ch in 0 until chCount) headIn[ch] = bufEq!!.rawSample(frameEq, ch)
                                hdEq!!.processFrame(headIn, headOut)
                            }
                        } else if (!headMixLogShort) {
                            headMixLogShort = true
                            AuraMixDiag.log(
                                "head mix EXHAUSTED/SHORT: frame=$frameEq bufferFrames=${bufEq!!.frames} " +
                                    "t=${chunkTimeUs / 1000}ms → head PCM silent for the rest of the window",
                            )
                        }
                    } else if (hmEq != null && !headMixLogMismatch) {
                        headMixLogMismatch = true
                        AuraMixDiag.log(
                            "head mix SKIPPED: buffer ${hmEq.buffer.sampleRate}Hz/${hmEq.buffer.channels}ch " +
                                "!= output ${sampleRate}Hz/${chCount}ch",
                        )
                    }
                    val cLow = lpLowCoeff
                    val cMid = lpMidCoeff
                    val bg = hmEq?.bGain ?: 1.0
                    var aFrameSq = 0.0
                    var bFrameSq = 0.0
                    var mixedFrameSq = 0.0
                    for (ch in 0 until chCount) {
                        val x = output[ch] * normGain
                        aFrameSq += x * x
                        val la = filtALow[ch] + cLow * (x - filtALow[ch])
                        filtALow[ch] = la
                        val ma = filtAMid[ch] + cMid * (x - filtAMid[ch])
                        filtAMid[ch] = ma
                        val aMid = ma - la
                        val aHigh = x - ma
                        var mixed = la * gALow + aMid * gAMid + aHigh * gAHigh
                        if (useHeadEq) {
                            val y = if (dspHeadEq) headOut[ch] else bufEq!!.rawSample(frameEq, ch)
                            bFrameSq += y * y * bg * bg
                            val lb = filtBLow[ch] + cLow * (y - filtBLow[ch])
                            filtBLow[ch] = lb
                            val mb = filtBMid[ch] + cMid * (y - filtBMid[ch])
                            filtBMid[ch] = mb
                            val bMid = mb - lb
                            val bHigh = y - mb
                            mixed += (lb * gBLow + bMid * gBMid + bHigh * gBHigh) * bg
                        }
                        output[ch] = mixed * fusionBreath
                        mixedFrameSq += output[ch] * output[ch]
                    }
                    if (chCount > 0) {
                        val dyn = mixDynamics ?: MixDynamics(sampleRate).also { mixDynamics = it }
                        val pDyn = if (hmEq != null && hmEq.endUs > hmEq.startUs) {
                            ((frameTimeUs - hmEq.startUs).toDouble() / (hmEq.endUs - hmEq.startUs).toDouble())
                                .coerceIn(0.0, 1.0)
                        } else 0.0
                        val gatePDyn = if (hmEq != null && hmEq.endUs > hmEq.startUs) {
                            val windowUs = (hmEq.endUs - hmEq.startUs).toDouble()
                            (1.0 - (HandoffSpeedPolicy.RAMP_START_LEAD_MS * 1_000.0) / windowUs)
                                .coerceIn(0.70, 0.96)
                        } else 0.90
                        val make = dyn.next(
                            aFrameSq / chCount, bFrameSq / chCount, mixedFrameSq / chCount,
                            pDyn, gatePDyn, hmEq?.aRefSq ?: Double.NaN,
                        )
                        lastMixMakeup = make
                        if (make != 1.0) {
                            val g = make.toFloat()
                            for (ch in 0 until chCount) output[ch] *= g
                        }
                    }
                    if (useHeadEq) headMixPos += 1.0
                    headAdvanced = useHeadEq
                    if (hmEq != null) renderedSnapshot = (headMixPos - hmEq.startFrameOffset).toInt()
                } else {
                    val mixGain = fadeGain * normGain
                    if (mixGain != 1.0) {
                        for (ch in 0 until chCount) output[ch] *= mixGain
                    }
                    if (headGain > 0.0) {
                        val hm = activeHeadMix
                        if (hm != null && hm.buffer.channels == chCount && hm.buffer.sampleRate == sampleRate) {
                            val buf = hm.buffer
                            val frame = headMixPos.toInt()
                            if (frame >= 0 && frame < buf.frames) {
                                val headDsp = headEngine
                                if (headDsp != null && headIn.size == chCount && headOut.size == chCount) {
                                    for (ch in 0 until chCount) headIn[ch] = buf.rawSample(frame, ch)
                                    headDsp.processFrame(headIn, headOut)
                                    for (ch in 0 until chCount) output[ch] += headOut[ch] * headGain
                                } else {
                                    for (ch in 0 until chCount) output[ch] += buf.rawSample(frame, ch) * headGain
                                }
                                headAdvanced = true
                            } else if (!headMixLogShort) {
                                headMixLogShort = true
                                AuraMixDiag.log(
                                    "head mix EXHAUSTED/SHORT: frame=$frame bufferFrames=${buf.frames} " +
                                        "t=${chunkTimeUs / 1000}ms → head PCM silent for the rest of the window",
                                )
                            }
                            headMixPos += 1.0
                            renderedSnapshot = (headMixPos - hm.startFrameOffset).toInt()
                        } else if (hm != null && !headMixLogMismatch) {
                            headMixLogMismatch = true
                            AuraMixDiag.log(
                                "head mix SKIPPED: buffer ${hm.buffer.sampleRate}Hz/${hm.buffer.channels}ch " +
                                    "!= output ${sampleRate}Hz/${chCount}ch",
                            )
                        }
                    }
                }
                // Overlap health: if the head cannot advance for a sustained stretch while the window
                // still has meaningful time left, A would fade into dead air. Restore A smoothly and
                // let the independent hand-off helper carry B (a clean crossfade instead of silence).
                if (!bridgeActive && headMixActive && activeHeadMix != null) {
                    if (headAdvanced) {
                        headStarvedFrames = 0
                    } else {
                        headStarvedFrames++
                        val liveStarve = activeFadeOut
                        if (liveStarve != null && headStarvedFrames > headStarveLimitFrames &&
                            frameTimeUs < liveStarve.endUs - 800_000L
                        ) {
                            dropFadeOut("head PCM starved mid-window")
                        }
                    }
                } else {
                    headStarvedFrames = 0
                }
                val vb = activeVocalBridge
                if (vb != null) {
                    val tVb = frameTimeUs
                    if (tVb >= vb.startUs && tVb < vb.endUs) {
                        if (!vocalBridgeActive) {
                            vocalBridgeActive = true
                            vocalBridgePos = (tVb - vb.startUs).toDouble() * vb.buffer.sampleRate / 1_000_000.0
                            if (!vocalBridgeLogStart) {
                                vocalBridgeLogStart = true
                                AuraMixDiag.log(
                                    "vocal bridge ACTIVE t=${tVb / 1000}ms window=${vb.startUs / 1000}..${vb.endUs / 1000} ms " +
                                        "frames=${vb.buffer.frames}/${vb.buffer.capacityFrames} " +
                                        "fmt=${vb.buffer.sampleRate}Hz/${vb.buffer.channels}ch " +
                                        "out=${sampleRate}Hz/${chCount}ch gain=${(vb.gain * 100).roundToInt() / 100.0} " +
                                        "norm=${(normGain * 100).roundToInt() / 100.0}",
                                )
                            }
                        }
                        val frameVb = vocalBridgePos.toInt()
                        val bufVb = vb.buffer
                        if (bufVb.channels == chCount && bufVb.sampleRate == sampleRate && frameVb in 0 until bufVb.frames) {
                            val sinceUs = tVb - vb.startUs
                            // 80 ms intro morph hides the seam at bridge start; at bridge end the
                            // last frames are the exact raw B timeline, then the hand-off gate +
                            // helper ramp crossfade onto the pre-aligned helper player.
                            // v98: the bridge buffer is rendered in the final audible level domain
                            // (A gain + B trim already applied by the composer), so the processor
                            // plays it at unity instead of multiplying by this track's normGain.
                            val w = smooth01(sinceUs / 80_000.0)
                            val bScale = vb.gain
                            for (ch in 0 until chCount) {
                                val aOut = output[ch]
                                val bOut = bufVb.rawSample(frameVb, ch) * bScale
                                output[ch] = aOut * (1.0 - w) + bOut * w
                            }
                        } else if (!vocalBridgeLogShort) {
                            vocalBridgeLogShort = true
                            AuraMixDiag.log(
                                "vocal bridge SHORT/MISMATCH: frame=$frameVb bufferFrames=${bufVb.frames} " +
                                    "bufFmt=${bufVb.sampleRate}Hz/${bufVb.channels}ch out=${sampleRate}Hz/${chCount}ch " +
                                    "t=${tVb / 1000}ms",
                            )
                        }
                        vocalBridgePos += 1.0
                        bridgeRenderedSnapshot = vocalBridgePos.toInt()
                    } else if (tVb >= vb.endUs) {
                        if (vocalBridgeActive) {
                            vocalBridgeActive = false
                            if (!vocalBridgeLogEnd) {
                                vocalBridgeLogEnd = true
                                AuraMixDiag.log(
                                    "vocal bridge WINDOW END t=${tVb / 1000}ms pos=${vocalBridgePos.toInt()}/${vb.buffer.frames}",
                                )
                            }
                        }
                        activeVocalBridge = null
                    }
                }
                if (handoffGateActive) {
                    val gateGain = when {
                        ctrl?.handoffStayMuted == true -> 0.0
                        else -> {
                            val hg = activeHandoffGate
                            if (hg == null) 1.0 else {
                                val tUs = chunkTimeUs + frameIndex * 1_000_000L / sampleRate
                                when {
                                    tUs <= hg.startUs -> 1.0
                                    tUs >= hg.endUs -> 0.0
                                    else -> {
                                        // V3.9.75: 默认等功率（cos）：主/helper 是两份独立解码的同曲副本，
                                        // 实测相差 ~41ms 互不相关，线性互补中点功率只剩 0.5（约 -3 dB），
                                        // 听感就是换主瞬间“音量骤减再恢复”。等功率互补 cos²+sin² 恒为 1。
                                        // 仅当两份副本逐样本对齐（|err| 极小）时才用线性互补，避免中点 +3 dB。
                                        val progress = ((tUs - hg.startUs).toDouble() /
                                            (hg.endUs - hg.startUs).coerceAtLeast(1L).toDouble())
                                            .coerceIn(0.0, 1.0)
                                        if (hg.equalPower) kotlin.math.cos(progress * Math.PI / 2.0)
                                        else 1.0 - progress
                                    }
                                }
                            }
                        }
                    }
                    gateThisFrame = gateGain
                    if (gateGain != 1.0) {
                        for (ch in 0 until chCount) output[ch] *= gateGain
                    }
                }
                // V3.9.77: helper 侧门控渐入（与主路 gate 互补的 sin），按 helper 自己的媒体时间推进，
                // 不依赖主线程 tick / ExoPlayer.setVolume 的下发时机。
                if (handoffFadeInActive) {
                    val hf = activeHandoffFadeIn
                    val tUs = chunkTimeUs + frameIndex * 1_000_000L / sampleRate.coerceAtLeast(1)
                    val fadeInGain = if (hf == null) 1.0 else when {
                        tUs <= hf.startUs -> 0.0
                        tUs >= hf.endUs -> 1.0
                        else -> {
                            val progress = ((tUs - hf.startUs).toDouble() /
                                (hf.endUs - hf.startUs).coerceAtLeast(1L).toDouble()).coerceIn(0.0, 1.0)
                            if (hf.equalPower) kotlin.math.sin(progress * Math.PI / 2.0) else progress
                        }
                    }
                    if (hf != null && !handoffFadeInLogBegin && tUs >= hf.startUs) {
                        handoffFadeInLogBegin = true
                        AuraMixDiag.log(
                            "handoff fade-in begin t=${tUs / 1000}ms window=${hf.startUs / 1000}..${hf.endUs / 1000} ms " +
                                "curve=${if (hf.equalPower) "equal-power" else "linear"}",
                        )
                    }
                    if (hf != null && !handoffFadeInLogEnd && tUs >= hf.endUs) {
                        handoffFadeInLogEnd = true
                        AuraMixDiag.log("handoff fade-in end t=${tUs / 1000}ms → helper 满量")
                    }
                    handoffFadeInThisFrame = fadeInGain
                    if (fadeInGain != 1.0) {
                        for (ch in 0 until chCount) output[ch] *= fadeInGain
                    }
                }
                if (useFinalLimiter) {
                    var estTruePeak = 0.0
                    for (ch in 0 until chCount) {
                        val x = output[ch]
                        val interp = -0.125 * tpPrev2[ch] + 0.75 * tpPrev1[ch] + 0.375 * x
                        tpPrev2[ch] = tpPrev1[ch]
                        tpPrev1[ch] = x
                        val p = max(abs(x), abs(interp))
                        if (p > estTruePeak) estTruePeak = p
                    }
                    val required = min(1.0, 0.90 / max(1e-12, estTruePeak))
                    val pole = if (required < tpGain) tpAttack else tpRelease
                    tpGain = required + pole * (tpGain - required)
                    for (ch in 0 until chCount) output[ch] = softLimitBypass(output[ch] * tpGain)
                }
                // 过渡期 500ms 电平台阶日志：只做读数和低频日志，不参与音频计算。
                // V3.9.77: helper 侧（渐入门控）也只在窗口附近才开始记，避免整段静音刷日志。
                val helperFadeInMetric = handoffFadeInActive && activeHandoffFadeIn?.let {
                    chunkTimeUs + frameIndex * 1_000_000L / sampleRate.coerceAtLeast(1) >= it.startUs - 700_000L
                } == true
                val metricActive = activeFadeOut != null || activeHeadMix != null || handoffGateActive || fadeInActive ||
                    helperFadeInMetric
                if (metricActive) {
                    var sq = 0.0
                    for (ch in 0 until chCount) sq += output[ch] * output[ch]
                    mixMetricSq += sq / chCount
                    mixMetricFrames++
                    if (mixMetricFrames >= sampleRate / 2) {
                        val rmsDb = 10.0 * log10(mixMetricSq / mixMetricFrames + 1e-12)
                        val tMs = (chunkTimeUs + frameIndex * 1_000_000L / sampleRate) / 1000L
                        AuraMixDiag.log(
                            "mix metric t=${tMs}ms rms=${(rmsDb * 10).roundToInt() / 10.0}dB " +
                                "normGain=${(normGain * 100).roundToInt() / 100.0} " +
                                "normTarget=${(normTarget * 100).roundToInt() / 100.0} " +
                                "limiter=${(tpGain * 100).roundToInt() / 100.0} " +
                                "energyComp=${(lastEnergyComp * 100).roundToInt() / 100.0} " +
                                "dyn=${(lastMixMakeup * 100).roundToInt() / 100.0} " +
                                "gate=${(gateThisFrame * 100).roundToInt() / 100.0} fade=${(fadeGain * 100).roundToInt() / 100.0}" +
                                if (handoffFadeInActive) " hf=${(handoffFadeInThisFrame * 100).roundToInt() / 100.0}" else "",
                        )
                        mixMetricSq = 0.0
                        mixMetricFrames = 0
                    }
                } else if (mixMetricFrames > 0) {
                    mixMetricSq = 0.0
                    mixMetricFrames = 0
                    lastEnergyComp = 1.0
                }
                // 仅供静音看门狗判断“输出包络是否被门控/淡出卡在 0”，不参与音频计算。
                frameEnvelope = gateThisFrame * handoffFadeInThisFrame * normGain * (if (bridgeActive) 1.0 else fadeGain)
                frameIndex++

                if (feedMeter && meterBlockDone) {
                    meterBlockDone = false
                    meterBlocks++
                    // Start correcting after the first 3 gated blocks (~0.7 s) and re-evaluate every
                    // 3 blocks (~0.3 s). The old 10/5 cadence let the first second and a half play
                    // uncorrected and reacted only twice a second.
                    if (meterBlocks >= 3 && meterBlocks - meterLastEvalBlocks >= 3) {
                        meterLastEvalBlocks = meterBlocks
                        val meter = loudnessMeter
                        val lufs = meter?.loudnessLufs() ?: Double.NaN
                        if (lufs.isFinite()) {
                            val peakDb = meter?.peakDb() ?: Double.NaN
                            val peakLimit = if (peakDb.isFinite() && peakDb > -70.0) {
                                -1.0 - peakDb
                            } else {
                                AuraMixGainController.MAX_GAIN_DB
                            }
                            val targetDb = min(
                                ctrl.targetLufs - lufs,
                                min(AuraMixGainController.MAX_GAIN_DB, peakLimit),
                            ).coerceIn(
                                AuraMixGainController.MIN_GAIN_DB,
                                AuraMixGainController.MAX_GAIN_DB,
                            )
                            normTarget = 10.0.pow(targetDb / 20.0)
                        }
                    }
                }

                for (ch in 0 until chCount) when (encoding) {
                    C.ENCODING_PCM_8BIT -> buffer.put(((output[ch] * 128).roundToInt() + 128).coerceIn(0, 255).toByte())
                    C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> buffer.putShort((output[ch] * 32768).roundToInt().coerceIn(-32768, 32767).toShort())
                    C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                        val value = (output[ch] * 8388608).roundToInt().coerceIn(-8388608, 8388607)
                        if (bigEndian) { buffer.put((value shr 16).toByte()); buffer.put((value shr 8).toByte()); buffer.put(value.toByte()) }
                        else { buffer.put(value.toByte()); buffer.put((value shr 8).toByte()); buffer.put((value shr 16).toByte()) }
                    }
                    C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> buffer.putInt(kotlin.math.round(output[ch] * 2147483648.0).toLong().coerceIn(-2147483648L, 2147483647L).toInt())
                    else -> buffer.putFloat(output[ch].toFloat())
                }
            }
            if (ctrl != null) {
                ctrl.outputEnvelope = frameEnvelope.toFloat().coerceIn(0f, 4f)
                ctrl.audioEnvelopeActive = activeFadeOut != null || activeHeadMix != null || headMixActive ||
                    fadeInActive || recoverRemaining > 0 || handoffGateActive ||
                    activeVocalBridge != null || vocalBridgeActive ||
                    abs(fadeGain - 1.0) > 1e-4 || abs(normGain - 1.0) > 1e-4 || abs(normGain - normTarget) > 1e-4
                // v84: publish how far the mixed-in head actually played (used if the player lands
                // on the next item on its own) and A's live output level (head loudness match).
                if (renderedSnapshot >= 0) ctrl.publishHeadMixRendered(renderedSnapshot)
                if (bridgeRenderedSnapshot >= 0) ctrl.publishVocalBridgeRendered(bridgeRenderedSnapshot)
                if (blockSamples > 0) {
                    val meanSq = blockSumSq / blockSamples
                    ctrl.liveOutputRmsDb =
                        (10.0 * log10(meanSq + 1e-12) + 20.0 * log10(max(1e-6, normGain))).toFloat()
                    ctrl.liveInputRmsDb = if (ctrl.realtimeInputEnergyEnabled) {
                        (10.0 * log10(meanSq + 1e-12)).toFloat()
                    } else {
                        Float.NaN
                    }
                }
            }
        }
        buffer.flip()
    }

    private val holdLimitFrames: Int
        get() = (sampleRate * HOLD_LIMIT_MS / 1000L).toInt().coerceAtLeast(1)

    private val headStarveLimitFrames: Int
        get() = (sampleRate * 150L / 1000L).toInt().coerceAtLeast(1)

    private fun dropFadeOut(reason: String) {
        val out = activeFadeOut ?: return
        if (activeHeadMix != null || headMixActive) {
            AuraMixDiag.log(
                "head mix dropped with fade-out ($reason) active=$headMixActive " +
                    "pos=${headMixPos.toInt()} frames=${activeHeadMix?.buffer?.frames}",
            )
        }
        activeFadeOut = null
        activeHeadMix = null
        headMixActive = false
        headEngine = null
        resetFusionFilters()
        resetHeadMixLogFlags()
        fadeOutChecked = false
        fadeOutLogChecked = false
        fadeOutHoldFrames = 0
        headStarvedFrames = 0
        recoverFrom = fadeGain
        recoverRemaining = transitionFrames.coerceAtLeast(1)
        AuraMixDiag.log(
            "fade-out dropped ($reason) ${out.startUs / 1000}..${out.endUs / 1000} ms " +
                "fadeGain=${(fadeGain * 100).roundToInt() / 100.0}",
        )
    }

    /**
     * Builds the engine used for the mixed-in head so it sounds like the main stream does under the
     * current effect settings. Allocated once per window (never per frame) and never on the
     * bypass path, where the main stream is also left untouched.
     */
    private fun prepareHeadEngine(desired: DspConfig, channels: Int, bypass: Boolean) {
        headEngine = null
        if (channels <= 0) return
        if (headIn.size != channels || headOut.size != channels) {
            headIn = DoubleArray(channels)
            headOut = DoubleArray(channels)
        }
        if (bypass || channels !in 1..8) return
        headEngine = DspEngine(desired, sampleRate, channels)
    }

    /**
     * Called on the playback thread when the renderer switches to another stream/period, i.e.
     * when a new track starts. A fade-out window belongs to the stream it was planned for, so
     * it must never keep attenuating the next one.
     */
    fun onStreamChanged() {
        // 新流首帧：标记下一次响度增益变化直接跳变到新曲目标值，不让上一首的 normGain 余音拖慢新曲开头。
        snapNextGainChange = true
        mixMetricSq = 0.0
        mixMetricFrames = 0
        lastEnergyComp = 1.0
        // v86: when the renderer advances to the next stream during a hand-off, cut our output
        // immediately (the helper player is carrying the track) and let the planner fast-ramp it.
        mix?.notifyStreamChangedDuringHandoff()
        val hadOut = activeFadeOut != null
        val hadHead = activeHeadMix != null
        val hadVocal = activeVocalBridge != null
        activeFadeOut = null
        activeHeadMix = null
        headMixActive = false
        headStarvedFrames = 0
        headEngine = null
        activeVocalBridge = null
        vocalBridgeActive = false
        vocalBridgePos = 0.0
        resetVocalBridgeLogs()
        bridgeActive = false
        bridgeRemainingFrames = 0
        resetFusionFilters()
        fadeOutChecked = false
        fadeOutLogChecked = false
        resetHeadMixLogFlags()
        fadeOutHoldFrames = 0
        val ctrl = mix
        if (ctrl != null) {
            val armed = ctrl.fadeOut
            if (armed != null) {
                lastFadeOutSeq = armed.seq
                ctrl.consumeFadeOut(armed.seq)
            }
            val pendingIn = ctrl.pendingFadeIn
            if (pendingIn != null && pendingIn.seq != lastFadeInSeq) {
                lastFadeInSeq = pendingIn.seq
                ctrl.consumeFadeIn(pendingIn.seq)
                fadeInTotal = (sampleRate.toLong() * pendingIn.durationMs / 1000L).toInt().coerceAtLeast(1)
                fadeInPos = 0
                fadeInActive = true
                fadeGain = 0.0
                recoverRemaining = 0
            }
        }
        if (!fadeInActive && fadeGain < 1.0) {
            recoverFrom = fadeGain
            recoverRemaining = transitionFrames.coerceAtLeast(1)
        }
        ctrl?.audioEnvelopeActive = fadeInActive || recoverRemaining > 0
        if (hadOut || hadHead || hadVocal || fadeInActive) {
            AuraMixDiag.log(
                "stream changed: stale fadeOut=$hadOut headMix=$hadHead vocalBridge=$hadVocal cleared; " +
                    "fadeInArmed=$fadeInActive recoverFrom=${(recoverFrom * 100).roundToInt() / 100.0}",
            )
        }
    }

    private fun gainValueChanged(a: Double, b: Double): Boolean =
        if (a.isFinite() && b.isFinite()) a != b else a.isFinite() != b.isFinite()

    private fun softLimitBypass(x: Double): Double {
        if (!x.isFinite()) return 0.0
        val ax = abs(x)
        if (ax <= 0.88) return x
        val shaped = (0.88 + 0.10 * tanh((ax - 0.88) / 0.10)).coerceAtMost(0.98)
        return if (x >= 0.0) shaped else -shaped
    }

    override fun onReset() {
        engine = null; previous = null; applied = null; analyzer = null; lastTrackGen = -1L; wasSmart = false
        tpGain = 1.0; input = DoubleArray(0); output = input; oldOutput = input; tpPrev1 = input; tpPrev2 = input
        activeFadeOut = null; fadeOutChecked = false; fadeOutHoldFrames = 0
        activeHeadMix = null; headMixActive = false; headMixPos = 0.0
        resetHeadMixLogFlags(); fadeOutLogChecked = false
        activeVocalBridge = null; vocalBridgeActive = false; vocalBridgePos = 0.0
        lastVocalBridgeSeq = -1L; resetVocalBridgeLogs()
        headEngine = null; headIn = DoubleArray(0); headOut = DoubleArray(0)
        filtALow = DoubleArray(0); filtAMid = DoubleArray(0); filtBLow = DoubleArray(0); filtBMid = DoubleArray(0)
        lpLowCoeff = 0.0; lpMidCoeff = 0.0
        fadeInActive = false; recoverRemaining = 0; fadeGain = 1.0
        normGain = 1.0; normTarget = 1.0; loudnessMeter = null; meterBlocks = 0
        snapNextGainChange = false; fixedTrimReleasing = false; lastOfflineGainDb = Double.NaN; lastFixedGainDb = Double.NaN
        mixMetricSq = 0.0; mixMetricFrames = 0; lastEnergyComp = 1.0
        mixDynamics = null; lastMixMakeup = 1.0
        mix?.audioEnvelopeActive = false
    }
}