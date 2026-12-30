package btm.m.auraplayer.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs

internal enum class SongSwipeAction { Favorite, PlayNext }

/**
 * 歌曲行左右滑快捷操作：
 * - 右滑：收藏 / 取消收藏；
 * - 左滑：加入下一首播放；
 * - 只在越过阈值松手时触发一次，并带轻触感；纵向滚动由列表优先消费，长按多选时关闭。
 */
@Composable
internal fun SwipeableSongRow(
    enabled: Boolean,
    isFavorite: Boolean,
    onAction: (SongSwipeAction) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val view = LocalView.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val threshold = with(density) { 62.dp.toPx() }
    val maxReveal = with(density) { 96.dp.toPx() }
    var offset by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    var actionArmed by remember { mutableStateOf<SongSwipeAction?>(null) }
    var settleJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(enabled) {
        if (!enabled) {
            settleJob?.cancel()
            dragging = false
            actionArmed = null
            offset = 0f
        }
    }

    val accent = when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> Color(rememberActiveOneUiPalette().accentDeep)
        AppUiStyle.MATERIAL -> rememberActiveExpressiveScheme().primary
        AppUiStyle.HYPER -> MiuixTheme.colorScheme.primary
    }
    val gestureModifier = if (enabled) {
        Modifier.pointerInput(enabled, threshold, maxReveal) {
            detectHorizontalDragGestures(
                onDragStart = {
                    settleJob?.cancel()
                    dragging = true
                    actionArmed = null
                },
                onHorizontalDrag = { change, dragAmount ->
                    change.consume()
                    var next = offset + dragAmount
                    if (next > maxReveal) next = maxReveal + (next - maxReveal) * 0.22f
                    if (next < -maxReveal) next = -maxReveal + (next + maxReveal) * 0.22f
                    offset = next.coerceIn(-maxReveal * 1.3f, maxReveal * 1.3f)
                    val armed = when {
                        offset >= threshold -> SongSwipeAction.Favorite
                        offset <= -threshold -> SongSwipeAction.PlayNext
                        else -> null
                    }
                    if (armed != actionArmed) {
                        actionArmed = armed
                        if (armed != null) view.performAuraHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                },
                onDragEnd = {
                    dragging = false
                    val finalOffset = offset
                    val action = actionArmed
                    actionArmed = null
                    settleJob = scope.launch {
                        if (action != null) {
                            view.performAuraHapticFeedback(HapticFeedbackConstants.CONFIRM)
                            onAction(action)
                        }
                        animate(
                            initialValue = finalOffset,
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
                        ) { value, _ -> offset = value }
                    }
                },
                onDragCancel = {
                    dragging = false
                    actionArmed = null
                    settleJob = scope.launch {
                        animate(
                            initialValue = offset,
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.9f, stiffness = 560f),
                        ) { value, _ -> offset = value }
                    }
                },
            )
        }
    } else {
        Modifier
    }

    Box(modifier.fillMaxWidth().then(gestureModifier)) {
        // 左右两侧的操作提示贴在行背后，随滑动距离渐显；不额外分配图层。
        if (enabled && abs(offset) > 1f) {
            val showLeft = offset > 0f
            val progress = (abs(offset) / threshold).coerceIn(0f, 1f)
            val iconRes = when {
                showLeft && isFavorite -> R.drawable.ic_player_favorite_on
                showLeft -> R.drawable.ic_player_favorite
                else -> R.drawable.ic_player_next
            }
            val label = when {
                showLeft && isFavorite -> tr("swipe_unfavorite", "取消收藏")
                showLeft -> tr("swipe_favorite", "收藏")
                else -> tr("swipe_play_next", "下一首播放")
            }
            Row(
                modifier = Modifier
                    .align(if (showLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!showLeft) Spacer(Modifier.width(4.dp))
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = label,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            alpha = 0.45f + 0.55f * progress
                            val s = 0.88f + 0.12f * progress
                            scaleX = s; scaleY = s
                        },
                    colorFilter = ColorFilter.tint(accent),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = label,
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.graphicsLayer { alpha = 0.3f + 0.7f * progress },
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = offset
                    // 拖动时轻微压低，松手回弹时跟随 offset 平滑复原。
                    val press = if (dragging) (abs(offset) / maxReveal).coerceIn(0f, 1f) else 0f
                    val s = 1f - 0.018f * press
                    scaleX = s
                    scaleY = s
                },
        ) {
            content()
        }
    }
}