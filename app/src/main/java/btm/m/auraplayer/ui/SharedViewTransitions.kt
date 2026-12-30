// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.os.Build
import android.view.RoundedCorner
import android.view.ViewTreeObserver
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.activity.compose.PredictiveBackHandler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.preference.ArrowPreference
import btm.m.auraplayer.ui.navigation.alive.AlivePerformanceGovernor
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Open/close curves follow HyperChanger's seamless container expansion (also used by YJappV6):
// 0.94/340 open, 0.96/390 close; parameters are centralized in AuraMotion.
private const val SEAMLESS_VISIBILITY_THRESHOLD = AuraMotion.SeamlessVisibilityThreshold
private const val SEAMLESS_TILT_MAX_X = 5.0f
private const val SEAMLESS_TILT_MAX_Y = 7.5f
private const val SEAMLESS_TILT_MAX_Z = 1.2f
private const val SEAMLESS_CAMERA_DISTANCE = 8.5f

/** 自定义速率：倍率越大弹簧刚度按平方放大，整体时长近似按 1/speed 缩放（统一走 AuraMotion token）。 */
private fun seamlessOpenSpec(speed: Float) = AuraMotion.seamlessOpen(speed)
private fun seamlessCloseSpec(speed: Float) = AuraMotion.seamlessClose(speed)
private fun seamlessRecoverSpec(speed: Float) = AuraMotion.seamlessRecover(speed)

/** One source and one animation owner per navigation entry, within the existing Activity. */
internal class SeamlessSource(
    private val boundsProvider: () -> Rect?,
    val layer: GraphicsLayer,
    val card: SeamlessCardGeometry?,
) {
    private var lastBounds: Rect? = null

    /**
     * 读取源卡片当前 bounds；源节点在退出期间被移除/重组导致暂时拿不到时，
     * 退回本次转场最近一次有效的矩形，避免返回动画目标突然丢失或跳到 (0,0)。
     */
    fun bounds(): Rect? {
        val fresh = try {
            boundsProvider()?.takeIf { it.width > 0f && it.height > 0f }
        } catch (_: Throwable) {
            null
        }
        if (fresh != null) {
            lastBounds = fresh
            return fresh
        }
        return lastBounds
    }
}

/** 转场退出动画期间保留最后一次非空数据，避免页面数据先被清空导致内容瞬间消失。 */
@Composable
internal fun <T : Any> rememberLastNonNull(value: T?): T? {
    val holder = remember { arrayOfNulls<Any>(1) }
    if (value != null) holder[0] = value
    @Suppress("UNCHECKED_CAST")
    return (holder[0] as? T) ?: value
}

private data class SeamlessCorners(val topLeft: Float, val topRight: Float, val bottomRight: Float, val bottomLeft: Float) {
    constructor(radius: Float) : this(radius, radius, radius, radius)
}

/** Insets are already adjusted for the current window; do not reuse one top corner for all four. */
@Composable
private fun rememberScreenCorners(): SeamlessCorners {
    val view = LocalView.current
    val fallback = with(LocalDensity.current) { 28.dp.toPx() }
    fun read(): SeamlessCorners {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return SeamlessCorners(fallback)
        val insets = view.rootWindowInsets ?: return SeamlessCorners(fallback)
        fun radius(position: Int) = insets.getRoundedCorner(position)?.radius?.toFloat() ?: 0f
        return SeamlessCorners(radius(RoundedCorner.POSITION_TOP_LEFT), radius(RoundedCorner.POSITION_TOP_RIGHT),
            radius(RoundedCorner.POSITION_BOTTOM_RIGHT), radius(RoundedCorner.POSITION_BOTTOM_LEFT))
    }
    var corners by remember(view, fallback) { mutableStateOf(read()) }
    DisposableEffect(view, fallback) {
        val listener = ViewTreeObserver.OnGlobalLayoutListener { corners = read() }
        val observer = view.viewTreeObserver
        observer.addOnGlobalLayoutListener(listener)
        corners = read()
        onDispose { if (observer.isAlive) observer.removeOnGlobalLayoutListener(listener) }
    }
    return corners
}

private fun mix(start: Float, end: Float, progress: Float) = start + (end - start) * progress

private fun mix(start: Rect, end: Rect, progress: Float) = Rect(mix(start.left, end.left, progress),
    mix(start.top, end.top, progress), mix(start.right, end.right, progress), mix(start.bottom, end.bottom, progress))

/** Match the card's continuous corners at the source and circular screen corners at the endpoint. */
private fun Path.seamlessMask(rect: Rect, corners: SeamlessCorners, squircle: Float) {
    seamlessMask(rect, corners.topLeft, corners.topRight, corners.bottomRight, corners.bottomLeft, squircle)
}

/** 逐帧路径复用：直接传四个圆角值，避免每帧分配 SeamlessCorners。 */
private fun Path.seamlessMask(
    rect: Rect,
    topLeft: Float,
    topRight: Float,
    bottomRight: Float,
    bottomLeft: Float,
    squircle: Float,
) {
    reset()
    val limit = min(rect.width, rect.height).coerceAtLeast(0f) / 2f
    val extension = mix(1f, 1.1f, squircle)
    val control = mix(.5522848f, .643f, squircle)
    val tl = (topLeft * extension).coerceIn(0f, limit)
    val tr = (topRight * extension).coerceIn(0f, limit)
    val br = (bottomRight * extension).coerceIn(0f, limit)
    val bl = (bottomLeft * extension).coerceIn(0f, limit)
    val l = rect.left; val t = rect.top; val r = rect.right; val b = rect.bottom
    moveTo(l + tl, t)
    lineTo(r - tr, t)
    cubicTo(r - tr * (1f - control), t, r, t + tr * (1f - control), r, t + tr)
    lineTo(r, b - br)
    cubicTo(r, b - br * (1f - control), r - br * (1f - control), b, r - br, b)
    lineTo(l + bl, b)
    cubicTo(l + bl * (1f - control), b, l, b - bl * (1f - control), l, b - bl)
    lineTo(l, t + tl)
    cubicTo(l, t + tl * (1f - control), l + tl * (1f - control), t, l + tl, t)
    close()
}

internal class SeamlessEntry(val source: SeamlessSource, val initialBounds: Rect) {
    val progress = Animatable(0f, visibilityThreshold = SEAMLESS_VISIBILITY_THRESHOLD)
    var gesturing by mutableStateOf(false)
    var closing by mutableStateOf(false)
    var returnBounds by mutableStateOf<Rect?>(null)
    var releaseVelocity = 0f
    var returnEffectOrigin by mutableStateOf<Float?>(null)
    /** 外观设置注入的动画速率 / 压暗 / 3D 倾斜（每次进入页面时刷新）。 */
    var speed: Float = 1f
    var dim: Float = .32f
    var tilt: Boolean = true
    /** 展开弹簧落地后才挂载全量内容/玻璃材质，避免动画中段因重组/重特效掉帧。 */
    var settled by mutableStateOf(false)
    /** 当前承载页面的 View，用于在转场结束时立即释放高刷请求。 */
    var hostView: android.view.View? = null
    /** 本 entry 是否持有高刷引用；并行转场期间按 entry 引用计数，旧页关闭不会提前释放新页的高刷。 */
    private var boostHeld: Boolean = false
    /** 一次转场只上报一次掉帧降级，避免多条并行 entry 重复触发全局材质降级。 */
    var jankReported: Boolean = false

    fun ensureBoost(view: android.view.View?, durationMs: Long) {
        val v = view ?: return
        if (!boostHeld) {
            boostHeld = true
            btm.m.auraplayer.data.SeamlessAnimationBooster.retain(v, durationMs)
        } else {
            btm.m.auraplayer.data.SeamlessAnimationBooster.extend(v, durationMs)
        }
    }

    fun releaseBoost(view: android.view.View? = hostView) {
        if (!boostHeld) return
        boostHeld = false
        view?.let { btm.m.auraplayer.data.SeamlessAnimationBooster.releaseRetained(it) }
    }

    suspend fun close(initialVelocity: Float = 0f, effectOrigin: Float? = null) {
        // Retain the gesture's target through commit; do not retarget the final approach.
        // bounds 兜底：source 节点已分离时沿用最近一次有效矩形（手势中已保存的 returnBounds 不覆盖）。
        if (effectOrigin == null || returnBounds == null) {
            source.bounds()?.let { returnBounds = it }
        }
        // Geometry already follows the finger. Start visual exit at fully clear/opaque
        // on release, rather than jumping to the opacity of the partially closed rect.
        returnEffectOrigin = effectOrigin?.coerceAtLeast(.001f)
        closing = true
        progress.stop()
        // A critically damped spring can still cross its target with excessive initial velocity.
        val stiffness = (AuraMotion.SeamlessCloseStiffness * speed * speed).coerceIn(100f, 1800f)
        val closingVelocity = initialVelocity.coerceIn(-sqrt(stiffness) * progress.value.coerceAtLeast(0f), 0f)
        try {
            progress.animateTo(0f, seamlessCloseSpec(speed), initialVelocity = closingVelocity)
        } finally {
            releaseBoost(hostView)
        }
    }
}

internal class SeamlessNavigationState {
    /** 以稳定 pageId 为 key：并行收尾时移除下方页面不会让上方页面的组合状态重建。 */
    val entries = mutableStateMapOf<Long, SeamlessEntry>()
    /** 任一页面正在展开/落地前或收起时视为动画进行中；供叶子组件暂停动效而不重组根节点。 */
    val animationActive: State<Boolean> = derivedStateOf {
        entries.values.any { it.gesturing || it.closing || !it.settled }
    }
    var pendingSource: SeamlessSource? = null
    var rootWasSeamless = false
    /** 一镜展开总开关关闭时，不录制快照、不创建 SeamlessEntry，走原来的经典转场。 */
    var enabled: Boolean = true
    /**
     * 还有多少个源卡片等待点击帧录制快照。转场期间首页/下层页会画冻结快照；
     * 只要存在待捕获请求就临时恢复实时绘制一帧，但保留已冻结的快照纹理，
     * 避免连续点击时反复解冻、重录整页导致闪屏。
     */
    val capturePending = mutableIntStateOf(0)
    val captureRequested: Boolean get() = capturePending.intValue > 0

    fun requestCapture() {
        capturePending.intValue += 1
    }

    fun consumeCapture() {
        if (capturePending.intValue > 0) capturePending.intValue -= 1
    }

    fun resetTransientCapture() {
        capturePending.intValue = 0
        pendingSource = null
    }
    /** 点击入口的当帧就提前拉起 120Hz 性能提示，覆盖首帧录制与首帧展开。 */
    var onBoost: (() -> Unit)? = null
    /** 按下卡片首帧就提前提频，让显示模式切换发生在点击之前，不压在点击帧上。 */
    var onPreBoost: (() -> Unit)? = null

    fun open(pageId: Long, enabled: Boolean, isRoot: Boolean = false) {
        val source = pendingSource
        pendingSource = null
        val bounds = if (enabled && this.enabled) source?.bounds() else null
        if (isRoot) rootWasSeamless = bounds != null
        if (source != null && bounds != null && bounds.width > 0f && bounds.height > 0f) {
            entries[pageId] = SeamlessEntry(source, bounds)
        } else entries.remove(pageId)
    }
}

internal val LocalSeamlessNavigation = compositionLocalOf<SeamlessNavigationState?> { null }

/** 一镜展开/收起期间目标页内的玻璃与 Alive 表面改用静态材质，落地后再错峰恢复完整材质。 */
internal val LocalSeamlessLiteChrome = compositionLocalOf { false }

/**
 * 一镜展开动画彻底落地后才放开网络补拉、封面解码/加载和主题取色；
 * 默认 true 保证普通页面或不在转场容器内的页面行为不变。
 */
internal val LocalSeamlessSettled = compositionLocalOf { true }

/** 一镜展开落地并错峰挂载完整材质后为 true；歌单页用它再启动主题取色与网络补拉。 */
internal val LocalSeamlessChromeReady = compositionLocalOf { true }

/**
 * 一镜展开落地后揭示详情页前景内容（标题、按钮、顶栏控件）的进度。
 * 展开过程中先让封面单独完成共享元素形变，落地后再柔和显出文字与操作，避免内容跟着卡片一起被拉伸。
 */
@Composable
internal fun rememberSeamlessHeroReveal(): State<Float> {
    val settled = LocalSeamlessSettled.current
    return animateFloatAsState(
        targetValue = if (settled) 1f else 0f,
        // 略放缓落地渐显，与歌单首屏歌曲的错峰上浮形成同一段连续节奏，而不是硬切后各自收尾。
        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
        label = "seamlessHeroReveal",
    )
}

/** 目标页内容异步更新（例如 hero 封面解码完成）时，通知一镜转场重录离屏纹理，避免落地硬切。 */
internal val LocalSeamlessContentInvalidator = compositionLocalOf<(() -> Unit)?> { null }

/** 歌单 hero 封面已就绪；用于让源卡片快照等到真实封面可用后再淡出。 */
internal val LocalSeamlessHeroReady = compositionLocalOf<(() -> Unit)?> { null }

/** 一镜转场进行中：源页面/媒体等非关键动效读取它暂停，把帧预算留给转场本身。 */
internal val LocalSeamlessAnimationActive = compositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/** 播放器正在展开/Coverflow 可见：暂停被覆盖的首页横幅与动态封面。 */
internal val LocalPlayerOverlayActive = compositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/** 首页被页面栈覆盖：暂停首页横幅视频/动态图解码，返回首页后恢复，降低后台解码/GPU 开销。 */
internal val LocalHomeCovered = compositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/** One clicked card surface captured synchronously and handed to the next page open. */
internal class SeamlessCardSource internal constructor(
    internal val source: SeamlessSource,
    val modifier: Modifier,
    private val navigation: SeamlessNavigationState,
    private val captureRequest: MutableIntState,
) {
    fun arm() {
        if (!navigation.enabled) return
        // Request a fresh capture in the draw pass that happens in this same event frame,
        // before the page overlay is drawn. All other frames draw the card directly.
        captureRequest.intValue++
        navigation.requestCapture()
        navigation.pendingSource = source
        navigation.onBoost?.invoke()
    }
    fun clearIfPending() {
        if (navigation.pendingSource === source) {
            navigation.pendingSource = null
        }
    }
}

/** Arm the card snapshot for this tap, and clear it if the action did not open a page. */
internal fun SeamlessCardSource?.runClick(block: () -> Unit) {
    if (this == null) { block(); return }
    arm()
    try { block() } finally { clearIfPending() }
}

@Composable
internal fun rememberSeamlessCardSource(
    cornerRadius: Dp,
    containerColor: Color,
    enabled: Boolean = true,
    onPress: (() -> Unit)? = null,
): SeamlessCardSource? {
    val navigation = LocalSeamlessNavigation.current
    if (!enabled || navigation == null) return null
    val layer = rememberGraphicsLayer()
    val geometry = remember { SeamlessCardGeometry() }
    val pressed = remember { mutableStateOf(false) }
    val onPressState = rememberUpdatedState(onPress)
    // Incremented by arm(); read in the draw pass so the source node re-records exactly once
    // on the navigation frame. Unlike a permanent snapshot layer, ordinary cards stay direct
    // draw and never keep an extra offscreen layer alive or pay periodic re-recording.
    val captureRequest = remember { mutableIntStateOf(0) }
    val capturedRequest = remember { intArrayOf(0) }
    val pressToken = remember { intArrayOf(0) }
    val capturedPress = remember { intArrayOf(-1) }
    val density = LocalDensity.current
    geometry.radius = with(density) { cornerRadius.toPx() }
    geometry.color = containerColor
    geometry.squircle = false
    val modifier = remember(layer, geometry, pressed, captureRequest, capturedRequest, pressToken, capturedPress) {
        Modifier
            .onGloballyPositioned { geometry.coordinates = it }
            .pointerInput(pressed) {
                // Observe in the Initial pass without consuming so scrolling and the card's own
                // clickable keep working. 只在按下首帧录一次：按下逐帧录会在长按/滑动时每帧
                // 多一张离屏录制，抢主线程帧预算。
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    pressToken[0]++
                    pressed.value = true
                    // 按下首帧就把高刷请求提起来：显示模式切换通常要一两帧，
                    // 放在点击帧会和目标页首帧抢时间。
                    navigation.onPreBoost?.invoke()
                    onPressState.value?.invoke()
                    try {
                        if (waitForUpOrCancellation(pass = PointerEventPass.Initial) != null) {
                            awaitPointerEvent(PointerEventPass.Final)
                        }
                    } finally {
                        pressed.value = false
                    }
                }
            }
            .drawWithContent {
                val self = this
                val navEnabled = navigation.enabled
                val down = pressed.value
                val token = pressToken[0]
                val needsPressCapture = navEnabled && down && capturedPress[0] != token
                val needsHandoffCapture = navEnabled && captureRequest.intValue != capturedRequest[0]
                val canRecord = navEnabled && !layer.isReleased
                val recordThisFrame = canRecord && (needsPressCapture || needsHandoffCapture)
                if (recordThisFrame) {
                    layer.record { self.drawContent() }
                }
                if (needsPressCapture) capturedPress[0] = token
                if (needsHandoffCapture) {
                    capturedRequest[0] = captureRequest.intValue
                    navigation.consumeCapture()
                }
                // 录制帧用 drawLayer 出图，避免同一帧里 drawContent() 重复绘制子节点。
                if (recordThisFrame && layer.size.width > 0 && layer.size.height > 0) drawLayer(layer)
                else drawContent()
            }
    }
    val source = remember(navigation, layer, geometry) {
        SeamlessSource({ geometry.bounds() }, layer, geometry)
    }
    return remember(source, modifier, navigation, captureRequest) {
        SeamlessCardSource(source, modifier, navigation, captureRequest)
    }
}

/** 冻结原页面的离屏快照层：转场期间只画一次快照，源页面不再每帧重绘整棵页面树。 */
internal class SeamlessFreezeHolder {
    var layer: GraphicsLayer? = null
    var recordedLayer: GraphicsLayer? = null
}

/**
 * 源页整页快照延后两帧再录：点击帧已经排满了源卡片交接录制和目标页的整页组合/布局/首帧绘制，
 * 把这张整屏离屏录制挪到后面两帧，点击帧才不会超预算。
 */
internal const val SEAMLESS_FREEZE_DELAY_FRAMES = 2

internal fun Modifier.seamlessFreezeDraw(
    frozen: State<Boolean>,
    armed: State<Boolean>,
    holder: SeamlessFreezeHolder,
    paused: State<Boolean>? = null,
): Modifier = drawWithContent {
    val layer = holder.layer
    if (!frozen.value) holder.recordedLayer = null
    // 新点击需要让源卡片重录自己的快照：临时恢复实时绘制一帧，但保留已经录好的整页快照，
    // 下一帧直接继续画旧快照，不再销毁/重建整页离屏层。
    if (frozen.value && paused?.value == true) {
        drawContent()
        return@drawWithContent
    }
    if (frozen.value && armed.value && layer != null && !layer.isReleased) {
        val self = this
        if (holder.recordedLayer !== layer) {
            val recorded = runCatching {
                layer.record { self.drawContent() }
            }.isSuccess
            if (recorded) holder.recordedLayer = layer
        }
        if (holder.recordedLayer === layer && layer.size.width > 0 && layer.size.height > 0) {
            drawLayer(layer)
        } else {
            drawContent()
        }
    } else {
        drawContent()
    }
}

@Composable
internal fun SeamlessFreezeLayerBinder(
    frozen: State<Boolean>,
    holder: SeamlessFreezeHolder,
) {
    if (frozen.value) {
        val layer = rememberGraphicsLayer()
        DisposableEffect(layer, holder) {
            holder.layer = layer
            onDispose {
                if (holder.layer === layer) holder.layer = null
                if (holder.recordedLayer === layer) holder.recordedLayer = null
            }
        }
    }
}

/**
 * 下层页面是否应冻结为整页纹理：仅限已落地、未关闭、未手势跟随的页面，
 * 且上方存在正在转场的一镜页（freezeWhenCovered）。动画中的上下层页面继续走各自 contentLayer。
 */
internal fun seamlessSettledPageFreezeable(
    covered: Boolean,
    settled: Boolean,
    closing: Boolean,
    gesturing: Boolean,
): Boolean = covered && settled && !closing && !gesturing

/**
 * 源页面冻结容器：结构在 covered 切换时保持不变，避免页面子树被销毁重建；
 * 仅当上方一镜页面正在转场时记录一次整页快照，之后每帧直接画快照。
 */
@Composable
internal fun SeamlessFrozenPage(
    animationActive: State<Boolean>,
    covered: Boolean,
    content: @Composable () -> Unit,
) {
    val holder = remember { SeamlessFreezeHolder() }
    val frozen = remember(animationActive, covered) {
        derivedStateOf { covered && animationActive.value }
    }
    // 延后两帧再开始录源页快照（见 SEAMLESS_FREEZE_DELAY_FRAMES）；这两帧继续实时绘制，
    // 源页的动效本来就已经被 LocalSeamlessAnimationActive 暂停，画面上看不出差别。
    val armed = remember { mutableStateOf(false) }
    LaunchedEffect(frozen.value) {
        if (frozen.value) {
            repeat(SEAMLESS_FREEZE_DELAY_FRAMES) { withFrameNanos { } }
            armed.value = true
        } else {
            armed.value = false
        }
    }
    Box(Modifier.fillMaxSize().seamlessFreezeDraw(frozen, armed, holder)) {
        content()
        SeamlessFreezeLayerBinder(frozen, holder)
    }
}

/** Container-transform expansion: the full destination page grows uniformly from the card rect. */
private const val SEAMLESS_DETAIL_ALPHA_START = AuraMotion.HeroContentFadeStart
private const val SEAMLESS_DETAIL_ALPHA_END = AuraMotion.HeroContentFadeEnd
private const val SEAMLESS_SOURCE_FADE_START = AuraMotion.SourceSnapshotFadeStart
private const val SEAMLESS_SOURCE_FADE_END = AuraMotion.SourceSnapshotFadeEnd

/** 落地后继续画已录制离屏纹理的帧数，之后才切回实时绘制。 */
private const val SEAMLESS_SETTLE_HOLD_FRAMES = 2
/** 切回实时绘制后再延迟的帧数，让完整 Alive/玻璃材质错峰挂载，避免和释放快照压在同一帧。 */
private const val SEAMLESS_CHROME_RESTORE_DELAY_FRAMES = 2

@Composable
internal fun SeamlessPageFrame(
    entry: SeamlessEntry?,
    heroTransition: Boolean = false,
    speed: Float = 1f,
    dim: Float = .32f,
    tilt: Boolean = true,
    freezeWhenCovered: Boolean = false,
    drawBackdrop: Boolean = true,
    backdropCoverage: (() -> Float)? = null,
    content: @Composable () -> Unit,
) {
    val landingHaptics = LocalHapticFeedback.current

    if (entry == null) {
        val animationActive = LocalSeamlessNavigation.current?.animationActive
        if (animationActive != null) {
            SeamlessFrozenPage(animationActive, covered = freezeWhenCovered) { content() }
        } else {
            content()
        }
        return
    }
    val density = LocalDensity.current
    val densityScale = density.density
    val view = LocalView.current
    entry.hostView = view
    entry.speed = speed
    entry.dim = dim
    entry.tilt = tilt
    val screenCorners = rememberScreenCorners()
    val clipPath = remember { Path() }
    val contentFadePaint = remember { Paint() }
    // Plain holder written in the layout pass; no composition state means the page can draw
    // its source rect on the very first frame without an empty frame while bounds are posted.
    val frameOrigin = remember { FloatArray(2) }
    // 整个展开过程保持轻量顶栏/材质，弹簧落地后再挂完整玻璃并在离屏纹理上多停留 2 帧。
    // 不再在 90% 尾段提前触发完整材质切换与整页离屏重录，避免收尾帧同时叠加
    // 「弹簧收尾 + 布局重组 + 整页重录」；玻璃材质恢复晚 2 帧（约 16ms）换取更稳的尾帧。
    val settledReady = remember(entry) { mutableStateOf(false) }
    // 自适应降级：连续两帧超过 22ms 时临时撤掉 3D 倾斜层，保留弹簧位移、圆角遮罩与压暗；
    // 同时通知 Alive 材质总闸进入短时降级窗口，避免「一镜展开 + Alive 材质」叠加拖垮主线程。
    // 下一轮转场会重新从完整 3D 动效开始，正常机型不触发。
    val tiltSuppressed = remember(entry) { mutableStateOf(false) }
    LaunchedEffect(entry) { tiltSuppressed.value = false }
    LaunchedEffect(entry, entry.closing) {
        if (entry.settled && !entry.closing) return@LaunchedEffect
        var lastFrame = 0L
        var jankFrames = 0
        var warmupFrames = 4
        while (true) {
            withFrameNanos { now ->
                if (lastFrame != 0L) {
                    val delta = now - lastFrame
                    if (warmupFrames > 0) {
                        warmupFrames--
                    } else if (delta > 22_000_000L) {
                        jankFrames++
                        if (jankFrames >= 2) {
                            if (tilt && !tiltSuppressed.value) tiltSuppressed.value = true
                            if (drawBackdrop && !entry.jankReported) {
                                entry.jankReported = true
                                AlivePerformanceGovernor.reportJank()
                            }
                            jankFrames = 0
                        }
                    } else if (delta < 15_000_000L) {
                        jankFrames = (jankFrames - 1).coerceAtLeast(0)
                    }
                }
                lastFrame = now
            }
            if (entry.settled && !entry.closing) break
        }
    }
    LaunchedEffect(entry.settled) {
        if (entry.settled) {
            repeat(SEAMLESS_SETTLE_HOLD_FRAMES) { withFrameNanos { } }
            settledReady.value = true
        } else {
            settledReady.value = false
        }
    }
    val contentFull by remember(entry) {
        derivedStateOf { settledReady.value }
    }
    // 相位错峰：离屏快照释放、页面切回实时绘制后，再等 2 帧才挂载完整 Alive/玻璃材质，
    // 避免「录制层移除 + 整页重绘 + 多个实时 backdrop/着色器首次挂载」压在同一帧。
    val fullChromeReady = remember(entry) { mutableStateOf(false) }
    LaunchedEffect(settledReady.value) {
        if (settledReady.value) {
            repeat(SEAMLESS_CHROME_RESTORE_DELAY_FRAMES) { withFrameNanos { } }
            fullChromeReady.value = true
        } else {
            fullChromeReady.value = false
        }
    }
    // 展开阶段与收起阶段都把目标页内容录进一张离屏纹理，后续帧只画纹理 + 遮罩变换，
    // 避免每个弹簧帧重绘整页列表/文字/玻璃；落地后和收起结束后 rememberGraphicsLayer
    // 离开组合自动释放纹理，避免常驻页面占用 GPU 内存。
    val closingNow = entry.closing
    val cacheActive by remember(entry) {
        derivedStateOf { !settledReady.value || entry.closing || entry.gesturing }
    }
    val contentLayer = if (cacheActive || closingNow) rememberGraphicsLayer() else null
    val recordedLayer = remember(entry) { arrayOfNulls<GraphicsLayer>(1) }
    val recordedKey = remember(entry) { intArrayOf(-1) }
    // 第一帧录制时 hero 封面往往还在异步解码，如果一直复用第一帧纹理，封面会直到落地
    // 才从占位图硬切成真图。封面/lib 材质变化时递增版本，让离屏层只补录一次。
    val contentRevision = remember(entry) { mutableIntStateOf(0) }
    val invalidationPending = remember(entry) { booleanArrayOf(false) }
    val heroCoverReady = remember(entry) { mutableStateOf(false) }
    val heroReadyProgress = remember(entry) { mutableFloatStateOf(SEAMLESS_SOURCE_FADE_START) }
    // 同帧多次失效（例如封面 onSuccess 同时触发 invalidate + markHeroReady）合并到下一帧
    // 只补录一次；收起或已经落地后不再触发无意义的整页离屏重录。
    val invalidateContent: () -> Unit = remember(entry) {
        {
            // 还没录过离屏纹理时不需要递增版本：首帧录制本来就会包含这次更新，
            // 提前递增只会让 hero 封面在展开首帧就绪时白白多录一次整页。
            if (!entry.closing && !entry.settled && !invalidationPending[0] && recordedLayer[0] != null) {
                invalidationPending[0] = true
                val commit = {
                    invalidationPending[0] = false
                    if (!entry.closing && !entry.settled && recordedLayer[0] != null) contentRevision.intValue++
                }
                val host = entry.hostView
                if (host != null && host.isAttachedToWindow) {
                    host.postOnAnimation(Runnable { commit() })
                } else {
                    commit()
                }
            }
        }
    }
    val markHeroCoverReady: () -> Unit = remember(entry) {
        {
            if (!heroCoverReady.value) {
                // 记录封面就绪时的进度：源快照从此刻开始淡出，避免早退后中途空窗。
                // 超过 34% 兜底点才就绪时不能把淡入起点重置到当前进度（会让已显示的内容和源快照
                // 突然闪回），保持原兜底淡入窗口，仅补录一次真实封面即可。
                val readyAt = entry.progress.value.coerceIn(0f, 1f)
                heroReadyProgress.floatValue = if (readyAt < .34f) {
                    readyAt.coerceAtLeast(SEAMLESS_DETAIL_ALPHA_START)
                } else .34f
                heroCoverReady.value = true
            }
            invalidateContent()
        }
    }
    LaunchedEffect(entry) {
        if (entry.closing) return@LaunchedEffect
        // The real page is composed up front (as in Miuix/Melody) so no full-page composition
        // lands mid-flight; wait for the first applied frame so the spring starts on a ready
        // layout instead of racing the initial composition frame.
        withFrameNanos { }
        if (entry.closing) return@LaunchedEffect
        entry.ensureBoost(
            view,
            durationMs = (1100f / entry.speed.coerceAtLeast(.5f)).toLong().coerceIn(350L, 1800L),
        )
        try {
            entry.progress.animateTo(1f, seamlessOpenSpec(entry.speed))
            if (!entry.closing) {
                // 动画结束立刻释放本 entry 的高刷引用；还有并行转场时其它 entry 仍保有引用。
                entry.releaseBoost(view)
                // 一镜展开落位给一次轻微确认触感；遵守全局触感强度/系统触感总开关。
                runCatching { landingHaptics.performAuraConfirm() }
                entry.settled = true
            }
        } finally {
            if (!entry.closing) entry.releaseBoost(view)
        }
    }
    LaunchedEffect(entry.closing) {
        if (entry.closing) {
            entry.ensureBoost(
                view,
                durationMs = (900f / entry.speed.coerceAtLeast(.5f)).toLong().coerceIn(320L, 1600L),
            )
        }
    }
    val card = entry.source.card
    val sourceRadius = card?.radius ?: with(density) { 18.dp.toPx() }
    val minCorner = with(density) { 16.dp.toPx() }
    val containerColor = MiuixTheme.colorScheme.surface
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val fullWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val fullHeight = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val localFull = Rect(0f, 0f, fullWidth, fullHeight)
        fun currentSourceRect(): Rect {
            val s = entry.returnBounds ?: entry.initialBounds
            return Rect(s.left - frameOrigin[0], s.top - frameOrigin[1], s.right - frameOrigin[0], s.bottom - frameOrigin[1])
        }
        // 背景压暗与迷你播放器展开/返回同款：不区分展开、返回或预测性返回手势，
        // 按 progress 在前 18% 内 smoothstep 淡入/淡出；压暗层保持在页面内容下层。
        // 多页并行时只让栈顶活动页压暗，避免多条 entry 的压暗层叠加导致屏幕忽明忽暗。
        if (drawBackdrop) {
            Box(Modifier.fillMaxSize().drawBehind {
                // 压暗由栈顶帧统一绘制，覆盖率跨所有仍在展开/收起的 entry 连续计算：
                // 新页接管时旧页的压暗不会瞬间消失，新页进度从 0 接上也不会闪亮一下。
                val coverage = backdropCoverage?.invoke() ?: entry.progress.value
                val alpha = seamlessBackdropDimAlpha(coverage, entry.dim)
                if (alpha > .002f) drawRect(color = Color.Black.copy(alpha = alpha))
            })
        }
        // 3D 透视倾斜单独一层，关闭开关时完全不挂 graphicsLayer（零额外层开销）。
        val tiltModifier = if (tilt && !tiltSuppressed.value && (!entry.settled || entry.closing)) {
            Modifier.graphicsLayer {
                val p = entry.progress.value.coerceIn(0f, 1f)
                if (p <= .001f || p >= .999f) {
                    rotationX = 0f; rotationY = 0f; rotationZ = 0f
                } else {
                    val source = currentSourceRect()
                    val rect = mix(source, localFull, p)
                    val halfWidth = fullWidth * .5f
                    val halfHeight = fullHeight * .5f
                    val normX = ((source.center.x - halfWidth) / halfWidth).coerceIn(-1f, 1f)
                    val normY = ((source.center.y - halfHeight) / halfHeight).coerceIn(-1f, 1f)
                    // 中段峰值包络；带基础俯仰角，即使入口在屏幕中心也有明显透视倾斜。
                    val envelope = sin(PI * p.toDouble().pow(.9)).toFloat().coerceIn(0f, 1f)
                    transformOrigin = TransformOrigin(
                        (rect.center.x / fullWidth).coerceIn(0f, 1f),
                        (rect.center.y / fullHeight).coerceIn(0f, 1f),
                    )
                    cameraDistance = SEAMLESS_CAMERA_DISTANCE * densityScale
                    rotationX = (5.0f + normY * 3.0f) * envelope
                    rotationY = (-normX * 7.5f) * envelope
                    rotationZ = (normX * 1.2f) * envelope
                }
            }
        } else Modifier
        // 触摸命中只覆盖当前动画矩形：展开/返回收缩阶段，矩形以外的触摸穿透到下层页面，
        // 可以直接点击其余一镜展开项触发并行；矩形以内由上方拦截层吞掉，避免误触目标页内容。
        // 注意：不能直接给页面加 offset/layout —— offset 只移动子节点，父节点上报的命中范围仍留在左上角。
        // 这里用全屏 Layout 作为命中协调器：动画阶段把页面节点测量为动画矩形尺寸、真实放到矩形左上角，
        // 页面内部仍以整屏原点绘制；矩形外没有任何 pointerInput 节点，触摸自然落到下层页面。
        val transitionHitActive = !entry.settled || entry.closing || entry.gesturing
        fun animatedRect(): Rect {
            val p = entry.progress.value.coerceIn(0f, 1f)
            return mix(currentSourceRect(), localFull, p)
        }
        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Box(
                    Modifier
                        // 必须先裁剪再进 layout：clipToBounds 的层大小取下方 layout 上报的动画矩形尺寸，
                        // 从而把触摸命中限制在矩形内；若放在 layout 内侧，层会是全屏尺寸，仍会吞掉矩形外点击。
                        .clipToBounds()
                        .layout { measurable, _ ->
                            if (!transitionHitActive) {
                                val placeable = measurable.measure(constraints)
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            } else {
                                val fullW = fullWidth.roundToInt().coerceAtLeast(1)
                                val fullH = fullHeight.roundToInt().coerceAtLeast(1)
                                val rect = animatedRect()
                                val placeable = measurable.measure(Constraints.fixed(fullW, fullH))
                                layout(
                                    rect.width.roundToInt().coerceIn(1, fullW),
                                    rect.height.roundToInt().coerceIn(1, fullH),
                                ) {
                                    placeable.place(-rect.left.roundToInt(), -rect.top.roundToInt())
                                }
                            }
                        }
                        .fillMaxSize()
                        .onGloballyPositioned {
                            val position = it.positionInWindow()
                            frameOrigin[0] = position.x
                            frameOrigin[1] = position.y
                        }
                        .then(tiltModifier)
                        .drawWithContent {
                            val p = entry.progress.value.coerceIn(0f, 1f)
                            if (entry.closing && p < .004f) return@drawWithContent
                            // 落地后的两帧保持画已录制纹理（见 settledReady），之后才回到实时绘制；
                            // 预测返回手势期间已落地页面也改画整页离屏快照，避免拖拽每帧重绘整页玻璃/模糊。
                            if (p >= .999f && settledReady.value && !entry.gesturing && !entry.closing) { drawContent(); return@drawWithContent }
                            val source = currentSourceRect()
                            val rect = mix(source, localFull, p)
                            val minRadius = minCorner * (1f - p)
                            clipPath.seamlessMask(
                                rect = rect,
                                topLeft = mix(sourceRadius, maxOf(screenCorners.topLeft, minRadius), p),
                                topRight = mix(sourceRadius, maxOf(screenCorners.topRight, minRadius), p),
                                bottomRight = mix(sourceRadius, maxOf(screenCorners.bottomRight, minRadius), p),
                                bottomLeft = mix(sourceRadius, maxOf(screenCorners.bottomLeft, minRadius), p),
                                squircle = if (card?.squircle == true) 1f - p else 0f,
                            )
                            drawContext.canvas.save()
                            drawContext.canvas.clipPath(clipPath)
                            drawRect(color = containerColor, topLeft = rect.topLeft, size = rect.size)
                            // 歌单展开时等 hero 封面解码完成再淡入页面内容：封面就绪前进度停在源卡片快照，
                            // 就绪后用一个短窗口交叉淡入；若封面迟迟未到，34% 处兜底继续，避免卡住转场。
                            val heroOpen = heroTransition && !entry.closing
                            val heroStart = if (heroOpen && heroCoverReady.value) {
                                heroReadyProgress.floatValue.coerceAtLeast(SEAMLESS_DETAIL_ALPHA_START)
                            } else .34f
                            val detailFadeStart = if (heroOpen) heroStart else SEAMLESS_DETAIL_ALPHA_START
                            val detailFadeEnd = if (heroOpen) heroStart + .14f else SEAMLESS_DETAIL_ALPHA_END
                            val contentAlpha = seamlessSmoothStep(detailFadeStart, detailFadeEnd, p)
                            val snapshotLimit = if (heroOpen) maxOf(SEAMLESS_SOURCE_FADE_END, detailFadeEnd + .02f) else SEAMLESS_SOURCE_FADE_END
                            // 源卡片快照只在前段淡出窗口绘制，随后由容器色覆盖。
                            if (p < snapshotLimit) {
                                val layer = entry.source.layer
                                if (!layer.isReleased && layer.size.width > 0 && layer.size.height > 0) {
                                    val s = maxOf(rect.width / layer.size.width, rect.height / layer.size.height)
                                    val drawnWidth = layer.size.width * s
                                    val drawnHeight = layer.size.height * s
                                    drawContext.canvas.save()
                                    drawContext.canvas.translate(
                                        rect.left + (rect.width - drawnWidth) * .5f,
                                        rect.top + (rect.height - drawnHeight) * .5f,
                                    )
                                    drawContext.canvas.scale(s, s)
                                    runCatching { drawLayer(layer) }
                                    drawContext.canvas.restore()
                                    val cover = if (heroOpen) {
                                        // 与页面内容的淡入同步淡出源卡片；正常路径在 hero 就绪后开始。
                                        seamlessSmoothStep(detailFadeStart, detailFadeEnd, p)
                                    } else {
                                        // 返回时沿用原曲线：随 p 降到 0，页面内容淡出、源卡片快照重新显现。
                                        seamlessSmoothStep(SEAMLESS_SOURCE_FADE_START, SEAMLESS_SOURCE_FADE_END, p)
                                    }
                                    if (cover > .002f) {
                                        drawRect(
                                            color = containerColor.copy(alpha = containerColor.alpha * cover),
                                            topLeft = rect.topLeft,
                                            size = rect.size,
                                        )
                                    }
                                }
                            }
                            // 内容铺满容器：用 Canvas 矩阵缩放/位移代替第二层 graphicsLayer，整页只保留一层 3D 层。
                            // 展开阶段使用一次录制的离屏纹理做遮罩过渡，避免每个弹簧帧重绘整页内容。
                            val contentScale = maxOf(rect.width / fullWidth, rect.height / fullHeight).coerceAtLeast(.01f)
                            val destLeft = rect.left - (fullWidth * contentScale - rect.width) * .5f
                            val cachedLayer = contentLayer
                            val clampedAlpha = contentAlpha.coerceIn(0f, 1f)
                            // 内容完全透明时不要先录一张占位纹理：hero 封面就绪后还要整页重录一次，
                            // 会和展开首帧抢 GPU/主线程。等内容真正开始显现时再录，通常只录一次。
                            if (entry.closing || clampedAlpha > .002f) {
                                // 落地并挂载完整材质后只补录一次，随后直接释放离屏纹理切回实时绘制。
                                val recordKey = contentRevision.intValue * 2 + if (contentFull) 1 else 0
                                if (cachedLayer != null && (recordedLayer[0] !== cachedLayer || recordedKey[0] != recordKey)) {
                                    // 首次录制 + 封面/主题/材质变化后的单次补录；普通帧继续直接画已录制纹理。
                                    cachedLayer.alpha = 1f
                                    runCatching {
                                        cachedLayer.record { this@drawWithContent.drawContent() }
                                        recordedLayer[0] = cachedLayer
                                        recordedKey[0] = recordKey
                                    }
                                }
                                val layerReady = cachedLayer != null && recordedLayer[0] === cachedLayer
                                if (clampedAlpha < .998f && !layerReady) {
                                    // 仅当离屏层录制失败时退回 saveLayer，正常路径直接画已录制的纹理并带 alpha。
                                    contentFadePaint.alpha = clampedAlpha
                                    drawContext.canvas.saveLayer(rect, contentFadePaint)
                                    withTransform({
                                        translate(destLeft, rect.top)
                                        scale(contentScale, contentScale, pivot = Offset.Zero)
                                    }) {
                                        this@drawWithContent.drawContent()
                                    }
                                    drawContext.canvas.restore()
                                } else {
                                    withTransform({
                                        translate(destLeft, rect.top)
                                        scale(contentScale, contentScale, pivot = Offset.Zero)
                                    }) {
                                        if (layerReady && cachedLayer != null) {
                                            // 不能在这里画完立刻恢复 alpha=1：RenderNode 是在帧提交时才按最终属性绘制，
                                            // 同帧复位会让淡入淡出失效，返回时页面内容会一直不透明直到最后一帧硬切。
                                            cachedLayer.alpha = clampedAlpha
                                            drawLayer(cachedLayer)
                                        } else {
                                            this@drawWithContent.drawContent()
                                        }
                                    }
                                }
                            }
                            drawContext.canvas.restore()
                        },
                ) {
                    val seamlessAnimationActive = LocalSeamlessAnimationActive.current
                    val freezeSettled = remember(freezeWhenCovered, entry) {
                        derivedStateOf {
                            seamlessSettledPageFreezeable(
                                covered = freezeWhenCovered,
                                settled = entry.settled,
                                closing = entry.closing,
                                gesturing = entry.gesturing,
                            )
                        }
                    }
                    CompositionLocalProvider(
                        LocalSeamlessLiteChrome provides !fullChromeReady.value,
                        LocalSeamlessSettled provides entry.settled,
                        LocalSeamlessChromeReady provides fullChromeReady.value,
                        LocalSeamlessContentInvalidator provides invalidateContent,
                        LocalSeamlessHeroReady provides markHeroCoverReady,
                    ) {
                        // 并行/嵌套转场时，下层已落地页面不再每帧实时重绘整页（包含玻璃与模糊），
                        // 复用 SeamlessFrozenPage 录成整页纹理；保留同一容器结构，避免冻结开关切换时
                        // 重建页面子树导致滚动位置/remember 状态丢失。上层动画结束立即恢复实时绘制。
                        SeamlessFrozenPage(seamlessAnimationActive, covered = freezeSettled.value) { content() }
                    }
                }
                if (transitionHitActive) {
                    Box(
                        Modifier.pointerInput(entry) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                }
                            }
                        },
                    )
                }
            },
        ) { measurables, constraints ->
            val fullW = constraints.maxWidth.coerceAtLeast(1)
            val fullH = constraints.maxHeight.coerceAtLeast(1)
            if (!transitionHitActive) {
                val placeable = measurables.first().measure(Constraints.fixed(fullW, fullH))
                layout(fullW, fullH) { placeable.place(0, 0) }
            } else {
                val rect = animatedRect()
                val width = rect.width.roundToInt().coerceIn(1, fullW)
                val height = rect.height.roundToInt().coerceIn(1, fullH)
                val left = rect.left.roundToInt().coerceIn(0, (fullW - width).coerceAtLeast(0))
                val top = rect.top.roundToInt().coerceIn(0, (fullH - height).coerceAtLeast(0))
                val pagePlaceable = measurables.first().measure(Constraints.fixed(width, height))
                val shield = measurables.getOrNull(1)?.measure(Constraints.fixed(width, height))
                layout(fullW, fullH) {
                    pagePlaceable.place(left, top)
                    shield?.place(left, top)
                }
            }
        }
    }
}

private fun seamlessSmoothStep(start: Float, end: Float, value: Float): Float {
    val t = ((value - start) / (end - start)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** 一镜展开与迷你播放器共用的背景压暗曲线：0%=关闭，前 18% 进度内 smoothstep 淡入/淡出。 */
internal fun seamlessBackdropDimAlpha(progress: Float, dim: Float): Float =
    dim.coerceIn(0f, .85f) * seamlessSmoothStep(0f, .18f, progress.coerceIn(0f, 1f))

/**
 * 任意数量并行转场的底栏/播放器收缩覆盖率：1 - Π(1 - p_i)。
 * 两条、三条或更多页面同时展开/收缩时都保持连续，不再依赖 lastIndex-1 的固定两层假设。
 */
internal fun seamlessParallelCoverage(progresses: List<Float>): Float {
    var uncovered = 1f
    for (raw in progresses) {
        uncovered *= (1f - raw.coerceIn(0f, 1f))
    }
    return (1f - uncovered).coerceIn(0f, 1f)
}

/**
 * 跨任意数量并行 entry 的统一压暗覆盖率。
 * 只合计仍在展开/收起/手势跟随的 entry；已落地且未关闭的页面不参与，
 * 否则下层已落地页会一直把覆盖率钉在 1，顶层收起时背景无法渐亮。
 * 没有任何活动 entry 时回退到栈顶进度（落地页为 1，压在它自身内容后方不可见）。
 */
internal inline fun seamlessBackdropCoverage(
    count: Int,
    progressAt: (Int) -> Float?,
    activeAt: (Int) -> Boolean,
    fallback: Float,
): Float {
    var uncovered = 1f
    var active = false
    for (i in 0 until count) {
        if (!activeAt(i)) continue
        val p = progressAt(i) ?: continue
        if (p.isNaN()) continue
        active = true
        uncovered *= (1f - p.coerceIn(0f, 1f))
    }
    if (!active) return fallback.coerceIn(0f, 1f)
    return (1f - uncovered).coerceIn(0f, 1f)
}

/** 该 entry 是否仍需由“最后点击优先”规则主动触发反向收起。 */
internal fun seamlessEntryShouldRetract(settled: Boolean, closing: Boolean, gesturing: Boolean): Boolean =
    !closing && (!settled || gesturing)

/** 该 entry 是否属于正在展开/收起/手势跟随，应计入统一压暗覆盖率。 */
internal fun seamlessEntryActiveForBackdrop(settled: Boolean, closing: Boolean, gesturing: Boolean): Boolean =
    !settled || closing || gesturing

/**
 * 一镜展开期间底栏 / 迷你播放器的 dock 进度（1=收起为二级页 dock，0=首页形态）。
 *
 * 必须在绘制 / 布局阶段实时读取同一份页面栈和 entry 表：之前 lambda 同时读取实时的
 * pages.size 与组合期捕获的 topEntry，关闭页从 pages 移除的那一帧会看到“pages=1 + 旧关闭页 entry(progress≈0)”，
 * 导致整组底部 chrome 瞬移回首页形态一帧。这里通过 id 进行同帧查找，杜绝状态撕裂。
 *
 * 逐帧读取使用原始值访问器（progressAt 缺页返回 NaN），避免每帧为每个 entry 分配 Pair。
 *
 * @param pageCount 当前 pages 数量（实时快照）
 * @param pageIdAt 按 index 读取 pageId（实时快照）
 * @param progressAt 按 pageId 读取 entry progress；entry 不存在返回 NaN
 * @param settledAt 按 pageId 读取 entry 的“已落地且未关闭”标记
 */
internal inline fun seamlessDockProgress(
    pageCount: Int,
    pageIdAt: (Int) -> Long?,
    progressAt: (Long) -> Float,
    settledAt: (Long) -> Boolean,
    fallback: Float,
): Float {
    if (pageCount > 1) {
        for (i in 0 until pageCount - 1) {
            val underId = pageIdAt(i) ?: continue
            val underProgress = progressAt(underId)
            if (underProgress.isNaN() || settledAt(underId)) return 1f
        }
        var uncovered = 1f
        for (i in 0 until pageCount) {
            val id = pageIdAt(i) ?: continue
            val progress = progressAt(id)
            if (progress.isNaN()) continue
            uncovered *= (1f - progress.coerceIn(0f, 1f))
        }
        return (1f - uncovered).coerceIn(0f, 1f)
    }
    if (pageCount == 1) {
        val id = pageIdAt(0) ?: return fallback.coerceIn(0f, 1f)
        val progress = progressAt(id)
        if (progress.isNaN()) return fallback.coerceIn(0f, 1f)
        return progress.coerceIn(0f, 1f)
    }
    return fallback.coerceIn(0f, 1f)
}

/** Commit removes the page only after close(); cancellation expands the same page again. */
@Composable
internal fun SeamlessPredictiveBack(entry: SeamlessEntry?, enabled: Boolean, maxProgress: Float, onBack: () -> Unit) {
    val currentBack by rememberUpdatedState(onBack)
    val view = LocalView.current
    PredictiveBackHandler(enabled = enabled && entry != null && !entry.closing) { events ->
        val active = entry ?: return@PredictiveBackHandler
        active.progress.stop()
        val startProgress = active.progress.value
        active.releaseVelocity = 0f
        var latestTarget = startProgress
        var appliedProgress = startProgress
        var lastFrameTime = 0L
        active.source.bounds()?.let { active.returnBounds = it }
        active.gesturing = true
        active.ensureBoost(view, durationMs = 600L)
        try {
            coroutineScope {
                // 预测返回进度按 VSync 帧合并：同一帧内收到多个指针事件时只 snapTo 最新值，
                // 避免 120/240Hz 触控采样把每一帧的布局/遮罩/模糊更新放大成多次。
                val frameTicker = launch {
                    while (true) {
                        val next = withFrameNanos { now ->
                            btm.m.auraplayer.data.SeamlessAnimationBooster.extend(view, durationMs = 450L)
                            val target = latestTarget
                            if (target != appliedProgress) {
                                if (lastFrameTime != 0L) {
                                    val seconds = (now - lastFrameTime) / 1_000_000_000f
                                    if (seconds > .001f) {
                                        val velocity = (target - appliedProgress) / seconds
                                        active.releaseVelocity =
                                            (active.releaseVelocity * .65f + velocity * .35f).coerceIn(-3f, 3f)
                                    }
                                }
                                lastFrameTime = now
                            }
                            target
                        }
                        if (next != appliedProgress) {
                            appliedProgress = next
                            active.progress.snapTo(next)
                        }
                    }
                }
                try {
                    events.collect { event ->
                        // Use the entire gesture range, reserving the final collapse for commit.
                        // Clamping raw gesture progress to maxProgress made motion stop early.
                        latestTarget = startProgress * (1f - .72f * maxProgress.coerceIn(.1f, 1f) * event.progress.coerceIn(0f, 1f))
                    }
                    frameTicker.cancel()
                    if (latestTarget != appliedProgress) {
                        active.progress.snapTo(latestTarget)
                    }
                } catch (e: CancellationException) {
                    frameTicker.cancel()
                    throw e
                }
            }
            currentBack()
        } catch (_: CancellationException) {
            // The gesture flow is cancelled on abort; recovery still needs animation frames.
            withContext(NonCancellable) {
                if (!active.closing) active.progress.animateTo(1f, seamlessRecoverSpec(active.speed),
                    initialVelocity = active.releaseVelocity)
            }
            if (!active.closing) active.releaseBoost(view)
        } finally {
            active.gesturing = false
        }
    }
}

/**
 * 通用按钮/图标型入口的一镜展开快照源：任意可点击控件挂上 [modifier]，点击时用 [runClick]
 * 包裹原 onClick 即可复用与卡片/行一致的一镜展开。只在触发导航的那一帧录一次快照。
 */
internal class SeamlessTriggerSource internal constructor(
    internal val source: SeamlessSource,
    val modifier: Modifier,
    private val navigation: SeamlessNavigationState,
    private val captureRequest: MutableIntState,
) {
    fun arm() {
        if (!navigation.enabled) return
        captureRequest.intValue++
        navigation.requestCapture()
        navigation.pendingSource = source
        navigation.onBoost?.invoke()
    }
    fun clearIfPending() {
        if (navigation.pendingSource === source) {
            navigation.pendingSource = null
        }
    }
}

internal fun SeamlessTriggerSource?.runClick(block: () -> Unit) {
    if (this == null) { block(); return }
    arm()
    try { block() } finally { clearIfPending() }
}

@Composable
internal fun rememberSeamlessTrigger(
    cornerRadius: Dp = 18.dp,
    enabled: Boolean = true,
): SeamlessTriggerSource? {
    val navigation = LocalSeamlessNavigation.current
    if (!enabled || navigation == null) return null
    val layer = rememberGraphicsLayer()
    val geometry = remember { SeamlessCardGeometry() }
    val captureRequest = remember { mutableIntStateOf(0) }
    val capturedRequest = remember { intArrayOf(0) }
    val density = LocalDensity.current
    geometry.radius = with(density) { cornerRadius.toPx() }
    geometry.color = MiuixTheme.colorScheme.surface
    geometry.squircle = false
    val modifier = remember(layer, geometry, captureRequest, capturedRequest, enabled) {
        Modifier
            .onGloballyPositioned { geometry.coordinates = it }
            .drawWithContent {
                val request = captureRequest.intValue
                val capture = navigation.enabled && enabled && request != capturedRequest[0] && !layer.isReleased
                var recorded = false
                if (capture) {
                    val w = size.width
                    val h = size.height
                    recorded = runCatching {
                        layer.record {
                            drawContext.canvas.save()
                            try {
                                if (w > 0f && h > 0f) {
                                    val mask = Path()
                                    mask.seamlessMask(Rect(0f, 0f, w, h), SeamlessCorners(geometry.radius), 0f)
                                    drawContext.canvas.clipPath(mask)
                                }
                                this@drawWithContent.drawContent()
                            } finally {
                                drawContext.canvas.restore()
                            }
                        }
                    }.isSuccess
                    // 无论成功与否都只尝试这一次，避免失败后每帧重复录制。
                    capturedRequest[0] = request
                    navigation.consumeCapture()
                }
                if (recorded && layer.size.width > 0 && layer.size.height > 0) {
                    if (runCatching { drawLayer(layer) }.isFailure) drawContent()
                } else {
                    drawContent()
                }
            }
    }
    val source = remember(navigation, layer, geometry) {
        SeamlessSource({ geometry.bounds() }, layer, geometry)
    }
    return remember(source, modifier, navigation, captureRequest) {
        SeamlessTriggerSource(source, modifier, navigation, captureRequest)
    }
}

/** Record a clicked row without an asynchronous screenshot or any ROM capability gate. */
@Composable
internal fun SharedViewArrowPreference(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val navigation = LocalSeamlessNavigation.current
    if (navigation == null) {
        ArrowPreference(
            title = title,
            summary = summary,
            enabled = enabled,
            startAction = startAction,
            onClick = onClick,
            insideMargin = CompactPreferencePadding,
        )
        return
    }
    val layer = rememberGraphicsLayer()
    val card = LocalSeamlessCard.current
    val cardColor = card?.color ?: CardDefaults.defaultColors().color
    val sourceClip = remember { Path() }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val captureRequest = remember { mutableIntStateOf(0) }
    val capturedRequest = remember { intArrayOf(0) }
    val source = remember(layer, card) {
        SeamlessSource({ coordinates?.takeIf { it.isAttached }?.boundsInWindow(clipBounds = false)?.takeIf { it.width > 0f && it.height > 0f } }, layer, card)
    }
    Box(Modifier.onGloballyPositioned { coordinates = it }.drawWithContent {
        val request = captureRequest.intValue
        val capture = request != capturedRequest[0] && !layer.isReleased
        if (capture) {
            layer.record {
                val rowBounds = source.bounds()
                val cardBounds = card?.bounds()
                drawContext.canvas.save()
                if (rowBounds != null && cardBounds != null) {
                    sourceClip.seamlessMask(cardBounds.translate(Offset(-rowBounds.left, -rowBounds.top)),
                        SeamlessCorners(card.radius), if (card.squircle) 1f else 0f)
                    drawContext.canvas.clipPath(sourceClip)
                }
                drawRect(cardColor)
                this@drawWithContent.drawContent()
                drawContext.canvas.restore()
            }
            capturedRequest[0] = request
        }
        // 录制帧必须用 drawLayer 出图，同一帧再 drawContent() 会把子节点画两遍；
        // 普通帧保持直接绘制，不保留常驻离屏层。
        if (capture && layer.size.width > 0 && layer.size.height > 0) drawLayer(layer) else drawContent()
    }) {
        ArrowPreference(
            title = title,
            summary = summary,
            enabled = enabled,
            startAction = startAction,
            insideMargin = CompactPreferencePadding,
            onClick = {
                if (enabled) {
                    captureRequest.intValue++
                    navigation.pendingSource = source
                    try { onClick() } finally { if (navigation.pendingSource === source) navigation.pendingSource = null }
                } else onClick()
            },
        )
    }
}
