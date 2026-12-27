package btm.m.auraplayer.vocalsep

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import java.lang.ref.WeakReference
import kotlin.math.abs

/** 双极性分离强度（0..1）到 AI 处理器参数的纯映射，便于单元测试。 */
internal data class VocalSepStrengthMapping(
    val mode: VocalSeparationMode,
    /** 原声含量：1 = 完全原声，0 = 完全分轨。 */
    val dryRatio: Float,
    val active: Boolean,
)

/**
 * 0.5 为原声直通；>0.5 保留伴奏、去人声；<0.5 保留人声、去伴奏。
 * 与 PEACE-MUSIC AppSettings.applyVocalSepFromStrength 的映射保持同源。
 */
internal fun mapVocalSepStrength(strength: Float, available: Boolean = true): VocalSepStrengthMapping {
    val c = strength.coerceIn(0f, 1f)
    val deviation = abs(c - 0.5f) * 2f
    return VocalSepStrengthMapping(
        mode = if (c > 0.5f) VocalSeparationMode.ACCOMPANIMENT else VocalSeparationMode.VOCALS,
        dryRatio = (1f - deviation).coerceIn(0f, 1f),
        active = available && deviation > 0.02f,
    )
}

private const val VOCAL_SEP_CENTER_SNAP_ENTER = 0.05f
private const val VOCAL_SEP_CENTER_SNAP_EXIT = 0.075f

/**
 * 播放页垂直胶囊的中点磁吸：进入中心附近时锁定到 0.5 原声直通，
 * 已经吸附后需要离开更远才释放，避免手抖在中心边界来回跳变。
 */
internal fun snapVocalSepStrength(raw: Float, wasSnapped: Boolean): Float {
    val c = raw.coerceIn(0f, 1f)
    val threshold = if (wasSnapped) VOCAL_SEP_CENTER_SNAP_EXIT else VOCAL_SEP_CENTER_SNAP_ENTER
    return if (abs(c - 0.5f) <= threshold) 0.5f else c
}

/**
 * 实时人声/伴奏分离全局管理器（移植自 PEACE-MUSIC VocalSepManager）。
 *
 * 每台播放器各自持有一份 VocalSeparationProcessor + 独立 MssEngine/TFLite Interpreter，
 * 绝不跨线程共享解释器。全局强度、模式、占比广播给所有已注册处理器，保证主/副播放器一致。
 *
 * 用户强度持久化在独立偏好文件中：
 *  - 0.50 = 原声直通（设置页开关关闭）；
 *  - <0.50 = 保留人声、去伴奏；
 *  - >0.50 = 保留伴奏、去人声（设置页开关打开时默认恢复上一次非中点方向）。
 */
object VocalSepManager {
    private const val PREFS = "aura.vocalsep.v1"
    private const val KEY_STRENGTH = "vocal_mix_strength"
    private const val KEY_LAST_ACTIVE = "last_active_strength"
    const val CENTER_STRENGTH = 0.5f
    private const val CENTER_EPS = 0.02f

    /** 模型是否随包携带。启动时同步探测，避免设置页首帧闪烁。 */
    val availableState = mutableStateOf(false)
    val available: Boolean get() = availableState.value

    /** 处理器是否开启 AI 分离（0.5 附近原声直通时关闭）；设置页开关绑定此状态。 */
    val enabledState = mutableStateOf(false)
    val enabled: Boolean get() = enabledState.value

    /** UI 双极性强度：0 = 纯人声，0.5 = 原声（关闭），1 = 纯伴奏。 */
    val strengthState = mutableStateOf(CENTER_STRENGTH)
    val strength: Float get() = strengthState.value

    /** 原声含量 0..1：0=纯分轨，1=原声（等同关闭）。 */
    val ratioState = mutableStateOf(1f)
    val ratio: Float get() = ratioState.value

    /** 当前模式。 */
    val modeState = mutableStateOf(VocalSeparationMode.ACCOMPANIMENT)
    val mode: VocalSeparationMode get() = modeState.value

    /** 开关打开时恢复的默认方向（始终避开 0.5 原声直通死区）。 */
    var lastActiveStrength: Float = 1f
        private set

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null

    /** 所有已注册的处理器（主 + AuraMix 副播放器）。用弱引用避免播放器重建后泄漏旧引擎。 */
    private val processors = ArrayList<WeakReference<VocalSeparationProcessor>>()

    /** Application 启动时调用：探测随包模型并恢复上次强度。幂等。 */
    @Synchronized
    fun init(context: Context) {
        val app = context.applicationContext
        if (appContext != null) return
        appContext = app
        val sp = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs = sp
        val present = runCatching { VocalSepModels.isModelPresent(app) }.getOrDefault(false)
        availableState.value = present

        val saved = sp.getFloat(KEY_STRENGTH, CENTER_STRENGTH).coerceIn(0f, 1f)
        val storedLast = sp.getFloat(KEY_LAST_ACTIVE, saved).coerceIn(0f, 1f)
        lastActiveStrength = sanitizeActiveStrength(storedLast, fallback = saved)
        strengthState.value = saved
        if (present) {
            applyStrength(saved)
            if (abs(saved - CENTER_STRENGTH) > CENTER_EPS) {
                lastActiveStrength = saved
                sp.edit().putFloat(KEY_LAST_ACTIVE, saved).apply()
            }
        } else {
            setEnabled(false)
        }
        VocalSepDiag.log("INIT", "model" to present, "strength" to saved, "on" to enabled)
    }

    /** 修复/持久化不变量：非中点方向才允许作为开关打开时的恢复值。 */
    private fun sanitizeActiveStrength(value: Float, fallback: Float): Float {
        val f = fallback.coerceIn(0f, 1f).takeIf { abs(it - CENTER_STRENGTH) > CENTER_EPS }
        val v = value.coerceIn(0f, 1f).takeIf { abs(it - CENTER_STRENGTH) > CENTER_EPS }
        return v ?: f ?: 1f
    }

    /**
     * 设置页总开关。
     *  - 开：恢复到上次非中点方向；首次打开默认纯伴奏（去人声 100%）。
     *  - 关：回到 0.5 原声直通。
     */
    fun setSwitchEnabled(on: Boolean) {
        if (on) {
            setStrength(lastActiveStrength)
        } else {
            setStrength(CENTER_STRENGTH)
        }
    }

    /** UI 拖动/点击时调用：更新持久化强度并广播模式、干湿比与开关。 */
    fun setStrength(value: Float, persist: Boolean = true) {
        val c = value.coerceIn(0f, 1f)
        strengthState.value = c
        if (abs(c - CENTER_STRENGTH) > CENTER_EPS) {
            lastActiveStrength = c
            if (persist) prefs?.edit()?.putFloat(KEY_LAST_ACTIVE, c)?.apply()
        }
        if (persist) prefs?.edit()?.putFloat(KEY_STRENGTH, c)?.apply()
        applyStrength(c)
    }

    fun resetToOriginal() = setStrength(CENTER_STRENGTH)

    private fun applyStrength(value: Float) {
        val mapped = mapVocalSepStrength(value, available)
        setMode(mapped.mode)
        setRatio(mapped.dryRatio)
        setEnabled(mapped.active)
    }

    /** 只读测试/调试用：当前有效映射。 */
    internal fun currentMapping(): VocalSepStrengthMapping = mapVocalSepStrength(strengthState.value, available)

    /** 由 RenderersFactory 创建 sink 时注册处理器。新处理器立即套用当前全局状态。 */
    @Synchronized
    fun attach(p: VocalSeparationProcessor) {
        pruneLocked()
        processors.removeAll { it.get() === p }
        p.setMode(mode)
        p.setRatio(ratio)
        p.setEnabled(enabled && p.isUsable())
        processors.add(WeakReference(p))
        VocalSepDiag.log("ATTACH", "count" to processors.size, "on" to enabled)
    }

    @Synchronized
    fun detach(p: VocalSeparationProcessor) {
        processors.removeAll { it.get() == null || it.get() === p }
    }

    private fun pruneLocked() {
        processors.removeAll { it.get() == null }
    }

    private fun snapshotProcessors(): List<VocalSeparationProcessor> = synchronized(this) {
        pruneLocked()
        processors.mapNotNull { it.get() }
    }

    /** 每次调用返回【独立】引擎：主/副播放器各持一份，绝不共享 Interpreter。 */
    fun engineProvider(): () -> MssEngine? = {
        val ctx = appContext
        if (ctx == null) null else runCatching {
            val model = VocalSepModels.loadModel(ctx, forceCpu = false)
            model?.let { MssEngine(it) }
        }.onFailure {
            VocalSepDiag.log("ENGINE", "result" to "load_failed", "msg" to runCatching { it.message }.getOrNull())
        }.getOrNull()
    }

    /** CPU 兜底 provider（硬件后端失败时由 processor 使用）。 */
    fun cpuFallbackProvider(): () -> MssEngine? = {
        val ctx = appContext
        if (ctx == null) null else runCatching {
            val model = VocalSepModels.loadModel(ctx, forceCpu = true)
            model?.let { MssEngine(it) }
        }.getOrNull()
    }

    fun onHardwareFallback(backend: VocalSepBackend, reason: String) {
        val ctx = appContext ?: return
        runCatching { VocalSepModels.markBackendFailed(ctx, backend, reason) }
        VocalSepDiag.log("FALLBACK", "backend" to backend.name, "reason" to reason)
    }

    private fun broadcastEnabled() {
        val on = enabled
        snapshotProcessors().forEach { p -> p.setEnabled(on && p.isUsable()) }
    }

    fun setEnabled(v: Boolean) {
        enabledState.value = v && availableState.value
        broadcastEnabled()
    }

    fun setRatio(v: Float) {
        val c = v.coerceIn(0f, 1f)
        ratioState.value = c
        snapshotProcessors().forEach { it.setRatio(c) }
    }

    fun setMode(m: VocalSeparationMode) {
        modeState.value = m
        snapshotProcessors().forEach { it.setMode(m) }
    }

    /** 换曲/seek 时重置所有处理器的引擎状态（不动开关）。 */
    fun resetEngine() {
        snapshotProcessors().forEach { it.resetEngineState() }
    }

    fun release() {
        snapshotProcessors().forEach { runCatching { it.setEnabled(false) } }
        synchronized(this) { processors.clear() }
        enabledState.value = false
        ratioState.value = 1f
        modeState.value = VocalSeparationMode.ACCOMPANIMENT
    }

    /** 测试隔离：重置内存状态但不触碰已安装的处理器。 */
    internal fun resetForTest(context: Context? = null) {
        synchronized(this) { processors.clear() }
        appContext = null
        prefs = null
        availableState.value = false
        enabledState.value = false
        strengthState.value = CENTER_STRENGTH
        ratioState.value = 1f
        modeState.value = VocalSeparationMode.ACCOMPANIMENT
        lastActiveStrength = 1f
        if (context != null) init(context)
    }
}