package btm.m.auraplayer.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import btm.m.auraplayer.auramix.AuraMixGainController
import btm.m.auraplayer.auramix.AuraMixHeadBuffer
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.random.Random
import kotlin.math.pow

@UnstableApi
class AuraAudioProcessorTest {
    private fun processor(encoding: Int, channels: Int = 2, rate: Int = 48000, config: () -> DspConfig): AuraAudioProcessor = AuraAudioProcessor(config).apply {
        configure(AudioProcessor.AudioFormat(rate, channels, encoding)); flush(AudioProcessor.StreamMetadata.DEFAULT)
    }
    private fun process(p: AuraAudioProcessor, bytes: ByteArray): ByteArray {
        val b = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.LITTLE_ENDIAN).apply { put(bytes); flip() }
        p.queueInput(b); assertFalse(b.hasRemaining())
        return p.output.let { out -> ByteArray(out.remaining()).also(out::get) }
    }
    @Test fun bypassPreservesEveryBitAcrossAllPcmPrecisions() {
        val random = Random(8)
        for ((encoding, size) in listOf(C.ENCODING_PCM_8BIT to 1, C.ENCODING_PCM_16BIT to 2, C.ENCODING_PCM_24BIT to 3, C.ENCODING_PCM_32BIT to 4, C.ENCODING_PCM_FLOAT to 4,
            C.ENCODING_PCM_16BIT_BIG_ENDIAN to 2, C.ENCODING_PCM_24BIT_BIG_ENDIAN to 3, C.ENCODING_PCM_32BIT_BIG_ENDIAN to 4)) {
            val p = processor(encoding) { BuiltInPresets.all.first().config }
            val bytes = random.nextBytes(2000 * size * 2)
            assertArrayEquals(bytes, process(p, bytes))
            assertArrayEquals(bytes, process(p, bytes))
        }
    }
    @Test fun splitBuffersProduceSameSamplesAsWholeBuffer() {
        for ((encoding, size) in listOf(C.ENCODING_PCM_16BIT to 2, C.ENCODING_PCM_24BIT to 3, C.ENCODING_PCM_32BIT to 4)) {
            val config = BuiltInPresets.all[3].config
            val a = processor(encoding) { config }; val b = processor(encoding) { config }
            val bytes = Random(3).nextBytes(4000 * size * 2)
            val whole = process(a, bytes)
            val split = process(b, bytes.copyOfRange(0, 1400 * size * 2)) + process(b, bytes.copyOfRange(1400 * size * 2, bytes.size))
            assertArrayEquals(whole, split)
        }
    }
    @Test fun presetChangeReturnsToExactBypassAfterTransition() {
        var config = BuiltInPresets.all[1].config
        val p = processor(C.ENCODING_PCM_16BIT) { config }
        val bytes = Random(2).nextBytes(19200)
        process(p, bytes)
        config = BuiltInPresets.all.first().config
        process(p, bytes)
        assertArrayEquals(bytes, process(p, bytes))
    }
    @Test fun flushReconfiguresChannelsAndRateWithoutStaleState() {
        val p = processor(C.ENCODING_PCM_24BIT) { BuiltInPresets.all[4].config }
        process(p, Random(1).nextBytes(600))
        p.configure(AudioProcessor.AudioFormat(96000, 1, C.ENCODING_PCM_FLOAT))
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val output = process(p, ByteArray(4096))
        assertArrayEquals(ByteArray(4096), output)
    }
    @Test fun activePcmConversionHasCorrectSignedScaleAndEndianOrder() {
        val samples = listOf(-.5, 0.0, .5, -.5)
        for ((encoding, size, big) in listOf(
            Triple(C.ENCODING_PCM_8BIT, 1, false), Triple(C.ENCODING_PCM_16BIT, 2, false), Triple(C.ENCODING_PCM_24BIT, 3, false),
            Triple(C.ENCODING_PCM_32BIT, 4, false), Triple(C.ENCODING_PCM_FLOAT, 4, false), Triple(C.ENCODING_PCM_16BIT_BIG_ENDIAN, 2, true),
            Triple(C.ENCODING_PCM_24BIT_BIG_ENDIAN, 3, true), Triple(C.ENCODING_PCM_32BIT_BIG_ENDIAN, 4, true))) {
            val input = ByteBuffer.allocate(samples.size * size).order(if (big) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN)
            for (x in samples) when (encoding) {
                C.ENCODING_PCM_8BIT -> input.put((x * 128 + 128).toInt().toByte())
                C.ENCODING_PCM_FLOAT -> input.putFloat(x.toFloat())
                else -> when (size) {
                    2 -> input.putShort((x * 32768).toInt().toShort())
                    3 -> {
                        val v = (x * 8388608).toInt()
                        if (big) { input.put((v shr 16).toByte()); input.put((v shr 8).toByte()); input.put(v.toByte()) }
                        else { input.put(v.toByte()); input.put((v shr 8).toByte()); input.put((v shr 16).toByte()) }
                    }
                    else -> input.putInt((x * 2147483648.0).toInt())
                }
            }
            val config = DspConfig()
            val p = processor(encoding) { config }
            val output = ByteBuffer.wrap(process(p, input.array())).order(input.order())
            for (x in samples) {
                val actual = when (encoding) {
                    C.ENCODING_PCM_8BIT -> ((output.get().toInt() and 255) - 128) / 128.0
                    C.ENCODING_PCM_FLOAT -> output.float.toDouble()
                    else -> when (size) {
                        2 -> output.short / 32768.0
                        3 -> {
                            val a = output.get().toInt(); val b = output.get().toInt(); val c = output.get().toInt()
                            (if (big) (a shl 16) or ((b and 255) shl 8) or (c and 255) else (c shl 16) or ((b and 255) shl 8) or (a and 255)) / 8388608.0
                        }
                        else -> output.int / 2147483648.0
                    }
                }
                assertEquals("encoding $encoding", x * 10.0.pow(-3.0 / 20), actual, if (size == 1) .004 else .00002)
            }
        }
    }
    @Test fun eqFusionHeadMixWorksWhenDspIsBypassed() {
        // Regression: bypass used to return before allocating headIn/headOut, then eqFusion
        // wrote headIn[0] on the first overlap frame and crashed the audio thread.
        val ctrl = AuraMixGainController()
        val head = AuraMixHeadBuffer(44100, 2, 44100)
        val pcm = ByteBuffer.allocate(22050 * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(22050) { pcm.putShort(8192); pcm.putShort(8192) }
        pcm.flip()
        assertTrue(head.append(pcm))
        ctrl.armOverlapTransition(1000, 1100, head, 1.0)
        val p = AuraAudioProcessor({ DspConfig(bypass = true) }, mix = ctrl).apply {
            configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
            setChunkPresentationTimeUs(1_000_000L)
        }
        val input = ByteBuffer.allocateDirect(1024 * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(1024) { input.putShort(16384); input.putShort(16384) }
        input.flip()
        val out = process(p, ByteArray(1024 * 2 * 2).also { input.get(it) })
        assertEquals(1024 * 2 * 2, out.size)
        assertTrue(out.any { it.toInt() != 0 })
    }
    @Test fun headStarvationRecoversCurrentTrackInsteadOfFadingToSilence() {
        // Regression: a truncated head buffer used to leave A fading toward 0 with no B underneath,
        // producing seconds of dead air mid-window. The processor must restore A when the head starves.
        val ctrl = AuraMixGainController()
        val head = AuraMixHeadBuffer(44100, 2, 2000)
        val pcm = ByteBuffer.allocate(2000 * 2 * 2).order(ByteOrder.LITTLE_ENDIAN)
        repeat(2000) { pcm.putShort(8192); pcm.putShort(8192) }
        pcm.flip()
        assertTrue(head.append(pcm))
        ctrl.armOverlapTransition(1000, 3000, head, 1.0)
        val p = AuraAudioProcessor({ DspConfig(bypass = true) }, mix = ctrl).apply {
            configure(AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
            setChunkPresentationTimeUs(1_000_000L)
        }
        val frames = 44100 / 2
        val bytes = ByteArray(frames * 2 * 2)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        repeat(frames) { bb.putShort(16384); bb.putShort(16384) }
        val out = process(p, bytes)
        val tail = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        tail.position(out.size - 4)
        val lastL = tail.short.toInt()
        val lastR = tail.short.toInt()
        assertTrue("expected A recovered near 16384, got $lastL/$lastR", kotlin.math.abs(lastL - 16384) < 400 && kotlin.math.abs(lastR - 16384) < 400)
    }
    @Test fun antiClippingTamesInterSampleOversInBypassWhileLeavingNormalSignalsUntouched() {
        val p = AuraAudioProcessor({ BuiltInPresets.all.first().config }, antiClipping = { true }).apply {
            configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
        }
        val quiet = ByteBuffer.allocateDirect(480 * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(480) {
            val s = (0.35 * kotlin.math.sin(2 * kotlin.math.PI * 1000 * it / 48000)).toFloat()
            quiet.putFloat(s); quiet.putFloat(s)
        }
        quiet.flip()
        val quietRaw = ByteArray(quiet.remaining()).also { quiet.duplicate().get(it) }
        p.queueInput(quiet)
        val quietBuffer = p.output
        val quietOut = ByteArray(quietBuffer.remaining()).also { quietBuffer.get(it) }
        assertArrayEquals(quietRaw, quietOut)

        val hot = ByteBuffer.allocateDirect(2400 * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(2400) {
            val s = (1.20 * kotlin.math.sin(2 * kotlin.math.PI * 6000 * it / 48000)).toFloat()
            hot.putFloat(s); hot.putFloat(-s)
        }
        hot.flip()
        p.queueInput(hot)
        val outBuf = p.output.order(ByteOrder.LITTLE_ENDIAN)
        var maxSample = 0f
        while (outBuf.remaining() >= 4) {
            val v = kotlin.math.abs(outBuf.float)
            if (v > maxSample) maxSample = v
        }
        assertTrue("Expected anti-clipping peak <= 0.98, was $maxSample", maxSample <= 0.98f)
    }

    @Test fun crossStreamOfflineGainSnapsOnFirstFrameWithoutSlowRamp() {
        // 回归：上一首离线增益偏低（AAC -2.3dB）时，新曲（+4.3dB）首帧必须直接到位，
        // 不能沿用旧 normGain 再走 250ms attack，导致切歌开头明显变小。
        val ctrl = AuraMixGainController().apply {
            setLoudness(true, -16.0)
            setOfflineGain(-2.3)
        }
        val p = AuraAudioProcessor({ DspConfig(bypass = true) }, mix = ctrl).apply {
            configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
        }
        val oldGain = 10.0.pow(-2.3 / 20.0)
        val oldIn = ByteBuffer.allocateDirect(480 * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(480) { oldIn.putFloat(0.25f); oldIn.putFloat(0.25f) }
        oldIn.flip()
        val oldBytes = ByteArray(oldIn.remaining()).also { oldIn.get(it) }
        val oldOut = ByteBuffer.wrap(process(p, oldBytes)).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0.25 * oldGain, oldOut.float.toDouble(), 0.002)

        p.onStreamChanged()
        ctrl.setOfflineGain(4.3)
        val newGain = 10.0.pow(4.3 / 20.0)
        val newIn = ByteBuffer.allocateDirect(480 * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        repeat(480) { newIn.putFloat(0.10f); newIn.putFloat(0.10f) }
        newIn.flip()
        val newBytes = ByteArray(newIn.remaining()).also { newIn.get(it) }
        val newOut = ByteBuffer.wrap(process(p, newBytes)).order(ByteOrder.LITTLE_ENDIAN)
        val first = newOut.float.toDouble()
        assertEquals("first frame must already use next track gain", 0.10 * newGain, first, 0.002)
        assertEquals("within ±0.5dB of target", 0.10 * newGain, first, 0.10 * newGain * 0.06)
    }

    private fun handoffGateMidpointOutput(ctrl: AuraMixGainController, inputAmp: Float = 0.2f): Double {
        val p = AuraAudioProcessor({ DspConfig(bypass = true) }, mix = ctrl).apply {
            configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
            setChunkPresentationTimeUs(100_000L) // 50% through the 0..200ms gate
        }
        val input = ByteBuffer.allocateDirect(2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        input.putFloat(inputAmp); input.putFloat(inputAmp)
        input.flip()
        val raw = ByteArray(input.remaining()).also { input.get(it) }
        val out = ByteBuffer.wrap(process(p, raw)).order(ByteOrder.LITTLE_ENDIAN)
        return out.float.toDouble()
    }

    @Test fun handoffGateDefaultsToEqualPowerCurveForMisalignedCopies() {
        // V3.9.75 回归：主/helper 是两份独立解码的同曲副本，真机实测错位 ~41ms（互不相关）。
        // 线性互补在此时中点功率只剩 0.5（约 -3 dB 下陷，“音量骤减再恢复”）。
        // 默认门控必须是等功率：中点 cos(π/4)=0.707，与 helper 的 sin(π/4) 合成 cos²+sin²=1。
        val ctrl = AuraMixGainController()
        ctrl.armHandoffGateWindow(0L, 200L)
        assertEquals("equal-power gate midpoint must be cos(π/4)=0.707", 0.2 * 0.7071, handoffGateMidpointOutput(ctrl), 0.01)
    }

    @Test fun handoffGateLinearComplementOnlyWhenExplicitlySelectedForCoherentCopies() {
        // 只有实测 |err| ≤ 5 ms（逐样本对齐）才显式选线性互补：中点 0.5，主+helper 总和恒为 1 不抬升。
        val ctrl = AuraMixGainController()
        ctrl.armHandoffGateWindow(0L, 200L, equalPower = false)
        assertEquals("linear gate midpoint must be 0.5, not 0.707", 0.2 * 0.5, handoffGateMidpointOutput(ctrl), 0.01)
    }

    @Test fun setHandoffGateCurveReissuesCommandOnlyWhenCurveChanges() {
        // 冻结时按实测对齐误差切换曲线：同值不重发（seq 不变），不同值重发（seq 递增让音频线程下一块采纳）。
        val ctrl = AuraMixGainController()
        ctrl.armHandoffGateWindow(0L, 200L)
        val first = ctrl.handoffGate!!
        assertTrue("默认等功率", first.equalPower)
        ctrl.setHandoffGateCurve(true)
        assertEquals("同值不应重发命令", first.seq, ctrl.handoffGate!!.seq)
        ctrl.setHandoffGateCurve(false)
        assertFalse(ctrl.handoffGate!!.equalPower)
        assertTrue("换曲线要新 seq 让音频线程重新采纳", ctrl.handoffGate!!.seq > first.seq)
        assertEquals("窗口边界保持不变", first.startUs to first.endUs, ctrl.handoffGate!!.startUs to ctrl.handoffGate!!.endUs)
    }

    private fun helperFadeInOutputAt(ctrl: AuraMixGainController, timeUs: Long, amp: Float = 0.2f): Double {
        val p = AuraAudioProcessor({ DspConfig(bypass = true) }, mix = ctrl).apply {
            configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
            setChunkPresentationTimeUs(timeUs)
        }
        val input = ByteBuffer.allocateDirect(2 * 4).order(ByteOrder.LITTLE_ENDIAN)
        input.putFloat(amp); input.putFloat(amp)
        input.flip()
        val raw = ByteArray(input.remaining()).also { input.get(it) }
        val out = ByteBuffer.wrap(process(p, raw)).order(ByteOrder.LITTLE_ENDIAN)
        return out.float.toDouble()
    }

    @Test fun helperFadeInGateIsSilentBeforeWindowRampsSinAndStaysFullAfter() {
        // V3.9.77 回归：helper 侧门控渐入下沉到 helper 自己的音频线程/媒体时间（不再靠主线程
        // tick 写 ExoPlayer volume）。窗口前（ExoPlayer 音量已在目标值）必须绝对静音，窗口中点
        // sin(π/4)=0.707 与主路 gate 的 cos 互补，窗口后满量。
        val ctrl = AuraMixGainController()
        ctrl.armHandoffFadeIn(1_000L, 1_200L)
        assertEquals("before window must be silent", 0.0, helperFadeInOutputAt(ctrl, 900_000L), 1e-6)
        assertEquals("midpoint must be sin(π/4)=0.707", 0.2 * 0.7071, helperFadeInOutputAt(ctrl, 1_100_000L), 0.01)
        assertEquals("after window must be unity", 0.2, helperFadeInOutputAt(ctrl, 1_250_000L), 0.005)
    }

    @Test fun helperFadeInGateLinearCurveOnlyWhenSelected() {
        // 与主门控同一套规则：|err|≤5ms 逐样本对齐时才用线性互补（中点 0.5）。
        val ctrl = AuraMixGainController()
        ctrl.armHandoffFadeIn(0L, 200L, equalPower = false)
        assertEquals("linear midpoint must be 0.5", 0.2 * 0.5, helperFadeInOutputAt(ctrl, 100_000L), 0.01)
    }

    @Test fun clearHelperFadeInOpensGainImmediatelyForStreamCutHandoff() {
        // 主路已被 stream-change 强制静音（handoffStayMuted）时必须立刻满量，不能等渐入窗口走完。
        val ctrl = AuraMixGainController()
        ctrl.armHandoffFadeIn(1_000L, 1_200L)
        assertEquals(0.0, helperFadeInOutputAt(ctrl, 500_000L), 1e-6)
        ctrl.clearHandoffFadeIn()
        assertEquals("cleared fade-in must restore full gain at once", 0.2, helperFadeInOutputAt(ctrl, 500_000L), 0.005)
    }

    @Test fun sameTrackFlushKeepsLiveLoudnessGainInsteadOfFallingBackToUnity() {
        // 回归：同一首歌内的 flush（换主/切源后重选音轨、seek 等）会把实时响度 normGain 打回 1.0，
        // 听感就是切歌瞬间“音量先掉一下再爬回来”。同曲 flush 必须接续当前增益，跨曲才重新起步。
        val ctrl = AuraMixGainController().apply { setLoudness(true, -16.0) }
        val p = AuraAudioProcessor({ DspConfig(bypass = true) }, mix = ctrl).apply {
            configure(AudioProcessor.AudioFormat(48000, 2, C.ENCODING_PCM_FLOAT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
        }
        fun tone(frames: Int, amp: Float = 0.03f): ByteArray {
            val bb = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.LITTLE_ENDIAN)
            for (i in 0 until frames) {
                val v = (amp * kotlin.math.sin(2.0 * Math.PI * 440.0 * i / 48000.0)).toFloat()
                bb.putFloat(v); bb.putFloat(v)
            }
            bb.flip()
            return ByteArray(bb.remaining()).also { bb.get(it) }
        }
        fun peakFloats(bytes: ByteArray): Float {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            var m = 0f
            while (bb.remaining() >= 4) { val v = kotlin.math.abs(bb.float); if (v > m) m = v }
            return m
        }
        // 3 秒很轻的正弦让实时响度表（400ms 一块、3 块后开始校正）把 normGain 明显抬过 1.0
        process(p, tone(48000 * 3))
        val before = peakFloats(process(p, tone(4800)))
        assertTrue("live loudness gain should have raised the level (before=$before)", before > 0.045f)
        // 同曲 flush（不调 onStreamChanged）：增益接续，而不是回落成 1.0 倍（输入峰值 0.03）
        p.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val after = peakFloats(process(p, tone(4800)))
        assertTrue("same-track flush must keep live gain (before=$before after=$after)", after > before * 0.7f)
        assertTrue("same-track flush must not fall back to unity (after=$after)", after > 0.045f)
    }
}
