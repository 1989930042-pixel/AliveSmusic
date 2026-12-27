// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.auramix

import android.content.Context
import android.os.SystemClock
import btm.m.auraplayer.vocalsep.MssEngine
import btm.m.auraplayer.vocalsep.VocalSepBackend
import btm.m.auraplayer.vocalsep.VocalSepModels
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * V3.9.64: 离线段伴奏提取，供 SMART / vocal bridge 使用。
 *
 * 只用于背景合成（Dispatchers.Default），绝不进入音频回调。与实时分离共用随包 TFLite 模型，
 * 但每次使用独立实例并在结束后立即关闭；仅接受硬件后端（GPU / NNAPI）——CPU 回退在 8s 桥接
 * 素材上要 1–2 秒且抢核，会拖慢桥接就绪，直接放弃并由原桥接路径兜底。
 *
 * 对齐方式严格按 [MssEngine] 的流式契约：44100 Hz 立体声、块长 4096 帧、第 k 次推理返回的是
 * 第 k-1 块（首块为静音）。这里在素材前补 4096 帧静音、尾部补两块零输出把内部延迟与末尾
 * 未完成块全部刷出，最终只截取与原 B 头部逐帧对齐的 [frames] 帧伴奏。
 */
internal object OfflineStemSeparator {
    private const val SR = 44100
    private const val CH = 2
    private const val CHUNK = MssEngine.CHUNK
    private const val PAD_FRAMES = 4096
    private const val MAX_FRAMES = SR * 16
    private const val MAX_COMPUTE_MS = 3_500L
    private const val FAIL_COOLDOWN_MS = 60_000L

    @Volatile private var lastFailAt = 0L
    @Volatile private var hardwareUnavailableLogged = false

    fun separateAccompaniment(context: Context, buffer: AuraMixHeadBuffer, frames: Int): AuraMixHeadBuffer? {
        if (frames <= 0 || frames > MAX_FRAMES) return null
        if (buffer.sampleRate != SR || buffer.channels != CH || buffer.frames < frames) return null
        val now = SystemClock.elapsedRealtime()
        if (lastFailAt != 0L && now - lastFailAt < FAIL_COOLDOWN_MS) return null
        val app = context.applicationContext
        val start = SystemClock.elapsedRealtime()
        var model: btm.m.auraplayer.vocalsep.TfliteMssModel? = null
        var engine: MssEngine? = null
        return try {
            model = VocalSepModels.loadModel(app) ?: run {
                lastFailAt = SystemClock.elapsedRealtime()
                AuraMixDiag.log("tflite stem skipped load=failed")
                return null
            }
            val backend = model.backend
            if (backend == VocalSepBackend.CPU_XNNPACK) {
                lastFailAt = SystemClock.elapsedRealtime()
                if (!hardwareUnavailableLogged) {
                    hardwareUnavailableLogged = true
                    AuraMixDiag.log("tflite stem skipped reason=cpu_fallback")
                }
                return null
            }
            val loadMs = SystemClock.elapsedRealtime() - start
            if (loadMs > MAX_COMPUTE_MS) {
                lastFailAt = SystemClock.elapsedRealtime()
                AuraMixDiag.log("tflite stem skipped load=${loadMs}ms budget=${MAX_COMPUTE_MS}ms backend=$backend")
                return null
            }
            engine = MssEngine(model)
            val out = extractAligned(buffer, frames) { chunk, n -> engine.process(chunk, n)[1] }
            if (out == null) {
                lastFailAt = SystemClock.elapsedRealtime()
                AuraMixDiag.log("tflite stem failed extract backend=$backend")
                null
            } else {
                val total = SystemClock.elapsedRealtime() - start
                // Valid result can still be used, but if it ran over budget back off future
                // attempts so repeated tracks don't keep paying a multi-second GPU load.
                lastFailAt = if (total > MAX_COMPUTE_MS) SystemClock.elapsedRealtime() else 0L
                AuraMixDiag.log("tflite stem ok backend=$backend frames=$frames load=${loadMs}ms total=${total}ms")
                out
            }
        } catch (t: Throwable) {
            lastFailAt = SystemClock.elapsedRealtime()
            AuraMixDiag.log("tflite stem error ${t.javaClass.simpleName}: ${t.message?.take(80)}")
            null
        } finally {
            runCatching { engine?.close() }
            runCatching { model?.close() }
        }
    }

    /**
     * Pure streaming alignment (no TFLite types), unit-testable.
     * [process] implements the MssEngine contract: returns the previous block's output (first
     * call returns zeros) and may be called CHUNK frames at a time.
     */
    internal fun extractAligned(
        buffer: AuraMixHeadBuffer,
        frames: Int,
        deadlineMs: Long = MAX_COMPUTE_MS,
        process: (FloatArray, Int) -> FloatArray,
    ): AuraMixHeadBuffer? {
        if (frames <= 0 || frames > MAX_FRAMES) return null
        if (buffer.sampleRate != SR || buffer.channels != CH || buffer.frames < frames) return null
        val started = SystemClock.elapsedRealtime()
        val chunk = FloatArray(CHUNK * CH)
        val out = FloatArray(frames * CH)
        var blockCount = 0
        val numBlocks = ceil((frames + PAD_FRAMES).toDouble() / CHUNK.toDouble()).toInt()
        val calls = numBlocks + 1
        for (k in 0 until calls) {
            if (SystemClock.elapsedRealtime() - started > deadlineMs) return null
            java.util.Arrays.fill(chunk, 0f)
            val baseRel = k * CHUNK - PAD_FRAMES
            val from = max(0, -baseRel)
            val to = min(CHUNK, min(buffer.frames, frames) - baseRel)
            for (i in from until to) {
                val src = baseRel + i
                chunk[i * CH] = buffer.rawSample(src, 0).toFloat()
                chunk[i * CH + 1] = buffer.rawSample(src, 1).toFloat()
            }
            val result = process(chunk, CHUNK)
            if (result.size < CHUNK * CH) return null
            if (k >= 1) {
                val block = k - 1
                val blockStart = block * CHUNK - PAD_FRAMES
                val dFrom = max(0, -blockStart)
                val dTo = min(CHUNK, frames - blockStart)
                for (i in dFrom until dTo) {
                    val dst = blockStart + i
                    out[dst * CH] = result[i * CH]
                    out[dst * CH + 1] = result[i * CH + 1]
                }
                blockCount++
            }
        }
        if (blockCount < numBlocks) return null
        val dst = AuraMixHeadBuffer(SR, CH, frames)
        val bytes = ByteBuffer.allocateDirect(frames * CH * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (v in out) {
            val s = (v.coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            bytes.putShort(s)
        }
        bytes.flip()
        if (!dst.append(bytes)) return null
        dst.markClosed()
        return dst
    }
}
