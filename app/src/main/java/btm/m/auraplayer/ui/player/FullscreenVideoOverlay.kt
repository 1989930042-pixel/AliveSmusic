// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.Song
import coil3.compose.AsyncImage
import top.yukonga.miuix.kmp.basic.Text
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * B 站 16:9 封面的内联共享元素全屏层。
 *
 * 不再用 Dialog + 新建窗口 + 强制横屏：小封面矩形就是转场起点，progress 0→1 时
 * 画面直接旋转（竖屏下 90°，横屏下 0°）并放大到覆盖整个窗口；底部先显示封面图，
 * 共享元素播放器首帧出来后再淡入视频，消除"先黑屏很久再出画面"。
 */
@Composable
internal fun BilibiliFullscreenVideoLayer(
    model: AuraViewModel,
    song: Song,
    videoUrl: String?,
    loading: Boolean,
    sourceWindowRect: Rect,
    hostWindowRect: Rect,
    progress: Float,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val t = progress.coerceIn(0f, 1f)
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            // 全屏层自身吃掉触摸，避免转场/全屏期间点穿到底层封面和播放控件。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val portraitWindow = hPx > wPx
        val endW = max(wPx, hPx)
        val endH = min(wPx, hPx)
        val endRotation = if (portraitWindow) 90f else 0f

        // 转场起点：封面在窗口中的真实矩形，转成相对 PlayerHost 原点的坐标。
        val relLeft = sourceWindowRect.left - hostWindowRect.left
        val relTop = sourceWindowRect.top - hostWindowRect.top
        val hasSource = sourceWindowRect.width > 1f && sourceWindowRect.height > 1f
        val startW = if (hasSource) sourceWindowRect.width else wPx * .86f
        val startH = if (hasSource) sourceWindowRect.height else startW * 9f / 16f
        val startCx = if (hasSource) relLeft + startW / 2f else wPx / 2f
        val startCy = if (hasSource) relTop + startH / 2f else hPx * .43f

        val curW = startW + (endW - startW) * t
        val curH = startH + (endH - startH) * t
        val curCx = startCx + (wPx / 2f - startCx) * t
        val curCy = startCy + (hPx / 2f - startCy) * t
        val cornerRadius = (22f * (1f - t)).dp
        var videoReady by remember(videoUrl) { mutableStateOf(false) }

        // 黑底随进度渐入，起始帧完全透明，让底层封面与共享元素画面严丝合缝。
        Box(
            Modifier
                .matchParentSize()
                .background(Color.Black.copy(alpha = t)),
        )
        Box(
            Modifier
                // 用 requiredSize 而不是 size：竖屏时旋转后的长边远超屏幕宽度，size 会被父约束压回屏幕宽导致旋转后错位。
                .requiredSize(
                    width = with(density) { curW.toDp() },
                    height = with(density) { curH.toDp() },
                )
                .offset {
                    IntOffset(
                        (curCx - curW / 2f).roundToInt(),
                        (curCy - curH / 2f).roundToInt(),
                    )
                }
                .graphicsLayer {
                    rotationZ = endRotation * t
                    shape = RoundedCornerShape(cornerRadius)
                    clip = true
                }
                .background(Color.Black),
            contentAlignment = Alignment.Center,
        ) {
            if (!videoReady) {
                AsyncImage(
                    model = song.artwork,
                    contentDescription = null,
                    modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (!videoUrl.isNullOrBlank()) {
                AnimatedMotionCoverVideo(
                    videoPath = "",
                    remoteUrl = videoUrl,
                    playing = model.audiblePlaying,
                    visibleAlpha = 1f,
                    positionProvider = { model.position },
                    fitCenter = true,
                    onFirstFrameRendered = { videoReady = true },
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
        if (videoUrl.isNullOrBlank()) {
            Text(
                if (loading) "正在加载视频…" else "视频加载失败",
                color = Color.White.copy(alpha = .82f * t),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 72.dp),
            )
        }
        val closeAlpha = ((t - .35f) / .35f).coerceIn(0f, 1f)
        if (closeAlpha > 0.01f) {
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 26.dp, end = 16.dp)
                    .size(42.dp)
                    .graphicsLayer { alpha = closeAlpha }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = .48f))
                    .border(0.8.dp, Color.White.copy(alpha = .26f), CircleShape)
                    .clickable(
                        interactionSource = closeInteraction,
                        indication = null,
                        onClickLabel = "退出全屏",
                        onClick = onClose,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val stroke = size.minDimension * .105f
                    val a = size.minDimension * .22f
                    val b = size.minDimension * .78f
                    drawLine(Color.White, Offset(a, a), Offset(b, b), stroke, StrokeCap.Round)
                    drawLine(Color.White, Offset(b, a), Offset(a, b), stroke, StrokeCap.Round)
                }
            }
        }
    }
}
