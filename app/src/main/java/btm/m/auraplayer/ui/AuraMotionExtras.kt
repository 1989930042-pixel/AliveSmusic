// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.R
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.sin

/**
 * 收藏按钮统一弹跳：只在收藏状态真正变化时播放一次（首次挂载不弹），
 * 1 → 1.18 → 1 的回弹。AOD 下只返回静态 1。
 */
@Composable
internal fun rememberFavoriteBounce(active: Boolean): State<Float> {
    val scale = remember { Animatable(1f) }
    val scaleState = remember { mutableFloatStateOf(1f) }
    val staticAod = LocalStaticAod.current || LocalReduceMotion.current || AuraMotion.reduced
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(active) {
        if (!initialized) {
            initialized = true
            return@LaunchedEffect
        }
        if (staticAod) {
            scale.snapTo(1f)
            scaleState.floatValue = 1f
            return@LaunchedEffect
        }
        scale.stop()
        scale.snapTo(1f)
        scaleState.floatValue = 1f
        scale.animateTo(1.18f, tween(90, easing = FastOutSlowInEasing)) {
            scaleState.floatValue = value
        }
        scale.animateTo(1f, spring(dampingRatio = .42f, stiffness = 520f)) {
            scaleState.floatValue = value
        }
    }
    return scaleState
}

/**
 * 当前播放行音柱：3 根小圆角柱。
 * 只有 [playing] 且在非 AOD 状态下才起帧；相位只在绘制阶段读取，不驱动整行重组。
 * 暂停时柱体保持静止，不停止显示但也不耗帧。
 */
@Composable
internal fun PlayingEqualizerBars(
    playing: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val resumed by rememberLifecycleResumed()
    val powerSave = LocalAuraPowerState.current.powerSave
    val animate = playing && resumed && !powerSave && !LocalStaticAod.current && !LocalReduceMotion.current && !AuraMotion.reduced
    val phase = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(animate) {
        phase.floatValue = 0f
        if (!animate) return@LaunchedEffect
        var origin = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (origin == 0L) origin = now
                phase.floatValue = ((now - origin) / 1_000_000_000f) % 6f
            }
        }
    }
    Canvas(modifier.size(width = 11.dp, height = 13.dp)) {
        val t = phase.floatValue
        val w = 2.dp.toPx()
        val gap = 2.5.dp.toPx()
        val maxH = size.height
        for (i in 0 until 3) {
            val h = if (animate) {
                val wave = (sin(t * 7.4f + i * 1.9f) + 1f) * .5f
                maxH * (0.28f + 0.72f * wave)
            } else {
                maxH * (0.34f + i * 0.14f)
            }
            val left = i * (w + gap)
            val top = (maxH - h).coerceAtLeast(0f)
            drawRoundRect(
                color = tint,
                topLeft = Offset(left, top),
                size = Size(w, h),
                cornerRadius = CornerRadius(w / 2f),
            )
        }
    }
}

/** 页面是否处于前台 RESUMED；循环装饰动画只在 RESUMED 时驱动帧。 */
@Composable
internal fun rememberLifecycleResumed(): State<Boolean> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val resumed = remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> resumed.value = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> resumed.value = false
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return resumed
}

/** 统一骨架屏呼吸脉冲；同一页面复用一份即可，AOD/减少动效/后台时停帧并保持静态亮度。 */
@Composable
internal fun rememberSkeletonPulse(): State<Float> {
    val resumed by rememberLifecycleResumed()
    val static = LocalStaticAod.current || LocalReduceMotion.current || AuraMotion.reduced || !resumed
    if (static) {
        return remember { mutableFloatStateOf(.72f) }
    }
    val transition = rememberInfiniteTransition(label = "auraSkeleton")
    return transition.animateFloat(
        initialValue = .46f,
        targetValue = .88f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "auraSkeletonPulse",
    )
}

@Composable
internal fun AuraSkeletonBlock(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(999.dp),
    pulse: State<Float>? = null,
) {
    val localPulse = pulse ?: rememberSkeletonPulse()
    Box(
        modifier
            .clip(shape)
            .graphicsLayer { alpha = localPulse.value }
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = .085f)),
    )
}

/** 统一歌曲列表骨架：心动/收藏/云盘加载态复用，单份脉冲避免多动画并发。 */
@Composable
internal fun SongListSkeleton(
    modifier: Modifier = Modifier,
    rows: Int = 6,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
) {
    val pulse = rememberSkeletonPulse()
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        repeat(rows) { index ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AuraSkeletonBlock(
                    Modifier.size(44.dp),
                    shape = RoundedCornerShape(11.dp),
                    pulse = pulse,
                )
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AuraSkeletonBlock(
                        Modifier.fillMaxWidth(if (index % 2 == 0) .58f else .46f),
                        pulse = pulse,
                    )
                    AuraSkeletonBlock(Modifier.fillMaxWidth(.36f), pulse = pulse)
                }
                AuraSkeletonBlock(Modifier.width(34.dp).height(10.dp), pulse = pulse)
            }
        }
    }
}

/** AOD 分层曲线：把单条线性进度切成带平滑首尾的阶段窗口，用于黑底/封面/元数据错峰。 */
internal fun aodStage(progress: Float, start: Float, end: Float): Float {
    if (end <= start) return if (progress >= end) 1f else 0f
    val p = ((progress - start) / (end - start)).coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

/**
 * 收藏按钮统一使用星星图标：未收藏为空心星，已收藏为实心星；
 * 切换时轻微回弹，尺寸与原先的 22–24dp 图标位保持一致。
 */
@Composable
internal fun CollectStarIcon(
    checked: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val scale by animateFloatAsState(
        targetValue = if (checked) 1f else .94f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 720f),
        label = "collectStarIcon",
    )
    Image(
        painter = painterResource(if (checked) R.drawable.ic_player_favorite_on else R.drawable.ic_player_favorite),
        contentDescription = null,
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        colorFilter = ColorFilter.tint(tint),
    )
}
