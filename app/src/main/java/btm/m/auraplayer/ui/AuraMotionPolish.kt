// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.util.SparseArray
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.PullToRefreshState
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.squircle.addSquircleRect
import top.yukonga.miuix.kmp.squircle.isSquircleEnabled
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import java.util.concurrent.ConcurrentHashMap

/** A1：播放/暂停等图标切换：旧图标先缩退，新图标延迟淡入并轻微放大。 */
internal fun iconSwapTransition(): ContentTransform {
    val incoming = fadeIn(tween(180, delayMillis = 130, easing = LinearOutSlowInEasing)) +
        scaleIn(tween(180, delayMillis = 130, easing = LinearOutSlowInEasing), initialScale = .6f)
    val outgoing = fadeOut(tween(120, delayMillis = 20, easing = LinearEasing)) +
        scaleOut(tween(140, easing = FastOutSlowInEasing), targetScale = .5f)
    return incoming togetherWith outgoing
}

/** A2：内容从空态恢复时先 280ms 淡出旧内容，再替换；新内容到达直接 snap 到可见。 */
internal const val AURA_CONTENT_FADE_MILLIS = 280

@Stable
internal class AuraContentFadeState internal constructor() {
    internal val alpha = Animatable(1f)
    internal var initialized = false
    internal var empty = false
}

@Composable
internal fun rememberContentFade(targetKey: Any?, empty: Boolean = false): AuraContentFadeState {
    val state = remember { AuraContentFadeState() }
    LaunchedEffect(targetKey, empty) {
        if (!state.initialized) {
            state.initialized = true
            state.empty = empty
            state.alpha.snapTo(if (empty) 0f else 1f)
            return@LaunchedEffect
        }
        if (empty) {
            if (!state.empty) {
                state.alpha.animateTo(0f, tween(AURA_CONTENT_FADE_MILLIS, easing = FastOutSlowInEasing))
                state.empty = true
            }
        } else {
            if (state.empty) {
                state.alpha.snapTo(0f)
                state.empty = false
                state.alpha.animateTo(1f, tween(AURA_CONTENT_FADE_MILLIS, easing = FastOutSlowInEasing))
            } else if (state.alpha.value < 1f) {
                state.alpha.animateTo(1f, tween(AURA_CONTENT_FADE_MILLIS, easing = FastOutSlowInEasing))
            }
            state.empty = false
        }
    }
    return state
}

internal fun Modifier.contentFade(state: AuraContentFadeState): Modifier = graphicsLayer {
    alpha = state.alpha.value.coerceIn(0f, 1f)
}

/** A3：Dock 显隐：出现延迟 100ms，缩放 0.6→1 并带轻微模糊收放。 */
internal const val AURA_DOCK_HIDE_SCALE = .6f
internal const val AURA_DOCK_MAX_BLUR_PX = 50f
internal const val AURA_DOCK_SHOW_DELAY_MS = 100L
private const val AURA_DOCK_STIFFNESS = 438.65f

@Stable
internal class DockPresenceState internal constructor() {
    internal val progress = Animatable(0f)
    internal var hidden by mutableStateOf(true)
}

@Composable
internal fun rememberDockPresence(visible: Boolean): DockPresenceState {
    val state = remember { DockPresenceState() }
    LaunchedEffect(visible) {
        if (visible) {
            delay(AURA_DOCK_SHOW_DELAY_MS)
            state.hidden = false
            state.progress.animateTo(1f, spring(dampingRatio = 1f, stiffness = AURA_DOCK_STIFFNESS))
        } else {
            state.progress.animateTo(0f, spring(dampingRatio = 1f, stiffness = AURA_DOCK_STIFFNESS))
            state.hidden = true
        }
    }
    return state
}

internal fun Modifier.dockPresenceLayer(
    state: DockPresenceState,
    slideDp: Dp = 0.dp,
): Modifier = graphicsLayer {
    val p = state.progress.value.coerceIn(0f, 1f)
    alpha = p
    translationY = (1f - p) * slideDp.toPx()
    val s = AURA_DOCK_HIDE_SCALE + (1f - AURA_DOCK_HIDE_SCALE) * p
    scaleX = s
    scaleY = s
    val blur = (1f - p) * AURA_DOCK_MAX_BLUR_PX
    renderEffect = if (!state.hidden || blur > .5f) BlurEffect(blur, blur, TileMode.Clamp) else null
}

/**
 * 动态模糊 8 档量化：1 / 2 / 4 / 8 / 16 / 32 / 64 / 128 px（0.5px 以下视为无模糊）。
 * 模糊半径的观感本来就不对 0.5px 级变化敏感，量化后逐帧动画只需在 8 个 BlurEffect 之间切换。
 */
private val AURA_BLUR_QUANTIZED_RADII = floatArrayOf(0f, 1f, 2f, 4f, 8f, 16f, 32f, 64f, 128f)

internal fun quantizeAuraBlurRadius(radiusPx: Float): Float {
    if (!radiusPx.isFinite() || radiusPx < 0.5f) return 0f
    var best = AURA_BLUR_QUANTIZED_RADII[1]
    var bestDistance = Float.MAX_VALUE
    for (i in 1 until AURA_BLUR_QUANTIZED_RADII.size) {
        val level = AURA_BLUR_QUANTIZED_RADII[i]
        val distance = kotlin.math.abs(kotlin.math.ln(level / radiusPx.coerceAtLeast(0.5f)))
        if (distance < bestDistance) {
            bestDistance = distance
            best = level
        }
    }
    return best
}

/** 半径按 8 档量化后在局部 SparseArray 内复用 BlurEffect，避免逐帧新建 RenderEffect。 */
internal fun cachedBlurEffect(cache: SparseArray<BlurEffect>, radiusPx: Float): BlurEffect {
    val r = quantizeAuraBlurRadius(radiusPx)
    if (r <= 0f) return sharedBlurEffect(0f)
    val key = r.roundToInt().coerceAtLeast(1)
    cache.get(key)?.let { return it }
    return BlurEffect(r, r, TileMode.Clamp).also { cache.put(key, it) }
}

private val sharedBlurEffects = ConcurrentHashMap<Int, BlurEffect>(16)

/**
 * 播放器转场等跨多个图层/组合作用域的逐帧动态模糊共用缓存：
 * 使用同一套 8 档量化半径复用 BlurEffect，减少每帧底层 RenderEffect 创建与分配。
 */
internal fun sharedBlurEffect(radiusPx: Float): BlurEffect {
    val r = quantizeAuraBlurRadius(radiusPx)
    val key = r.roundToInt().coerceAtLeast(0)
    sharedBlurEffects[key]?.let { return it }
    val effect = BlurEffect(r, r, TileMode.Clamp)
    sharedBlurEffects.putIfAbsent(key, effect)
    return effect
}

/** 刷新按钮旋转：每次计数变化转一圈；AOD / 减少动效下保持静止。 */
@Composable
internal fun rememberRefreshSpinAngle(spin: Int): Float {
    val static = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val angle = remember { Animatable(0f) }
    var lastSpin by remember { mutableIntStateOf(spin) }
    LaunchedEffect(spin, static) {
        if (static) {
            lastSpin = spin
            angle.snapTo(0f)
            return@LaunchedEffect
        }
        if (spin != lastSpin) {
            lastSpin = spin
            val start = ((angle.value % 360f) + 360f) % 360f
            angle.snapTo(start)
            angle.animateTo(start + 360f, AuraMotion.scaledTween(420, easing = FastOutSlowInEasing))
        }
    }
    return angle.value
}

/** 全站统一确认/落位触感：只发一次轻快 ContextClick。 */
internal fun HapticFeedback.performAuraConfirm() {
    performHapticFeedback(HapticFeedbackType.ContextClick)
}

/** B1：按压缩放 0.94，spring(600, 0.8) 回弹；只作用于 graphicsLayer，不触发重组。 */
@Composable
internal fun rememberPressBounce(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
): State<Float> {
    val pressed by interactionSource.collectIsPressedAsState()
    val static = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    if (static) return remember { mutableFloatStateOf(1f) }
    return androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && enabled) AuraMotion.PressScale else 1f,
        animationSpec = AuraMotion.press(),
        label = "auraPressBounce",
    )
}

internal fun Modifier.pressBounce(scale: State<Float>): Modifier = graphicsLayer {
    scaleX = scale.value
    scaleY = scale.value
}

/**
 * 统一的点击缩放反馈：按下缩到 0.94，松手按 AuraMotion.press 回弹；拖动超过 touchSlop 立即取消。
 * 只观察 Initial pass、不消费事件，可套在 clickable / pager / 列表卡片外层，与原有点击手势并行工作。
 */
@Composable
internal fun Modifier.auraClickScale(
    enabled: Boolean = true,
    pressedScale: Float = AuraMotion.PressScale,
): Modifier {
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    if (!enabled || reduceMotion) return this
    val pressed = remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed.value) pressedScale else 1f,
        animationSpec = AuraMotion.press(),
        label = "auraClickScale",
    )
    return this
        .pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed.value = true
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop * 1.15f) break
                    }
                } finally {
                    pressed.value = false
                }
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/** D2：Miuix 连续曲率圆角（Squircle）卡片形状。 */
private class AuraSquircleShape(
    private val radiusPx: Float,
    private val enabled: Boolean,
) : Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        val r = radiusPx.coerceIn(0f, min(size.width, size.height) / 2f)
        if (size.width > 0f && size.height > 0f) {
            path.addSquircleRect(
                width = size.width,
                height = size.height,
                cornerRadius = r,
                squircleEnabled = enabled,
            )
        }
        return Outline.Generic(path)
    }
}

@Composable
internal fun rememberAuraSquircleShape(radius: Dp): Shape {
    val density = LocalDensity.current
    val enabled = isSquircleEnabled()
    return remember(radius, density, enabled) {
        AuraSquircleShape(with(density) { radius.toPx() }, enabled)
    }
}

/** 列表首次入场：按可见顺序轻错峰淡入上浮；减少动效/AOD 下直接到位。 */
@Composable
internal fun AuraStaggeredEntry(
    key: Any?,
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val static = LocalReduceMotion.current || AuraMotion.reduced || LocalStaticAod.current
    val alpha = remember(key) { Animatable(if (static) 1f else 0f) }
    val rise = remember(key) { Animatable(if (static) 0f else 10f) }
    LaunchedEffect(key) {
        if (static) {
            alpha.snapTo(1f)
            rise.snapTo(0f)
            return@LaunchedEffect
        }
        val startDelay = (index.coerceIn(0, 7) * AuraMotion.StaggerStepMs)
        if (startDelay > 0L) delay(startDelay)
        kotlinx.coroutines.coroutineScope {
            launch { alpha.animateTo(1f, tween(240, easing = FastOutSlowInEasing)) }
            launch { rise.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) }
        }
    }
    Box(
        modifier.graphicsLayer {
            this.alpha = alpha.value
            translationY = rise.value.dp.toPx()
        },
    ) { content() }
}

/** D3：13 段 smoothstep 边缘羽化遮罩停靠点。 */
internal fun smoothstepMaskStops(
    start: Float,
    end: Float,
    startAlpha: Float,
    endAlpha: Float,
    steps: Int = 13,
): Array<Pair<Float, Color>> {
    val s = start.coerceIn(0f, 1f)
    val e = end.coerceIn(s, 1f)
    val out = ArrayList<Pair<Float, Color>>(steps + 2)
    if (s > .0001f) out += 0f to Color.Black.copy(alpha = startAlpha.coerceIn(0f, 1f))
    val safeSteps = steps.coerceAtLeast(1)
    for (i in 0..safeSteps) {
        val t = i.toFloat() / safeSteps
        val position = if (e - s < .0001f) s else s + (e - s) * t
        val smooth = t * t * (3f - 2f * t)
        out += position to Color.Black.copy(
            alpha = (startAlpha + (endAlpha - startAlpha) * smooth).coerceIn(0f, 1f),
        )
    }
    return out.toTypedArray()
}

/** A4：轨道圆点进度指示 + 12sp 文案。 */
@Composable
internal fun AuraRefreshIndicator(
    label: String,
    modifier: Modifier = Modifier,
) {
    val resumed by rememberLifecycleResumed()
    val static = LocalStaticAod.current || LocalReduceMotion.current || AuraMotion.reduced || !resumed
    val angle: Float = if (static) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "auraOrbitIndicator")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart),
            label = "auraOrbitAngle",
        )
        animated
    }
    val ink = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val accent = MiuixTheme.colorScheme.primary
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.size(16.dp)) {
            val radius = size.minDimension * .36f
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(ink.copy(alpha = .18f), radius = radius * .42f, center = center)
            drawCircle(ink.copy(alpha = .30f), radius = radius, center = center, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.4.dp.toPx()))
            val rad = angle * PI.toFloat() / 180f
            drawCircle(
                color = accent,
                radius = radius * .42f,
                center = Offset(center.x + cos(rad) * radius, center.y + sin(rad) * radius),
            )
        }
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Normal,
            color = ink.copy(alpha = .72f),
        )
    }
}

/**
 * 统一下拉刷新容器：保留 Miuix 的下拉阻尼与滚动联动，隐藏默认文字/图标，
 * 改用 AuraRefreshIndicator 轨道圆点作为唯一刷新指示器。
 */
@Composable
internal fun AuraPullToRefresh(
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    pullToRefreshState: PullToRefreshState,
    contentPadding: PaddingValues = PaddingValues(),
    topAppBarScrollBehavior: ScrollBehavior? = null,
    color: Color = Color.Unspecified,
    refreshTexts: List<String> = emptyList(),
    content: @Composable () -> Unit,
) {
    val pulling by remember(pullToRefreshState) {
        derivedStateOf { pullToRefreshState.pullProgress > .04f }
    }
    val armed by remember(pullToRefreshState) {
        derivedStateOf { pullToRefreshState.pullProgress >= .95f }
    }
    val showIndicator = pulling || isRefreshing
    Box(modifier) {
        PullToRefresh(
            isRefreshing = isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.fillMaxSize(),
            pullToRefreshState = pullToRefreshState,
            contentPadding = contentPadding,
            topAppBarScrollBehavior = topAppBarScrollBehavior,
            color = Color.Transparent,
            refreshTexts = listOf("", "", "", ""),
        ) { content() }
        AnimatedVisibility(
            visible = showIndicator,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = contentPadding.calculateTopPadding() + 10.dp),
            enter = fadeIn(tween(160)) + slideInVertically(AuraMotion.scaledTween(200)) { -it / 3 },
            exit = fadeOut(tween(140)) + slideOutVertically(tween(160)) { -it / 3 },
        ) {
            AuraRefreshIndicator(
                label = when {
                    isRefreshing -> tr("refreshing", "正在刷新…")
                    armed -> tr("release_to_refresh", "松开刷新")
                    else -> tr("pull_to_refresh", "下拉刷新")
                },
                modifier = Modifier.graphicsLayer {
                    alpha = if (isRefreshing) 1f else pullToRefreshState.pullProgress.coerceIn(0f, 1f)
                },
            )
        }
    }
}
