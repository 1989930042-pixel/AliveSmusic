package btm.m.auraplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.Song
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 首页「为你推荐的单曲」3D CoverFlow 推荐带：
 * - 中央卡片正对屏幕，两侧卡片以 46° Y 轴旋转 + 18% 缩放后退到两侧
 * - 指针跟随只写绘制/布局层，不触发逐帧重组；松手使用 0.82 / 300 的弹簧吸附
 * - 竖向手势不抢首页 LazyColumn 滚动；减少动效 / 单曲时退回平面横滑
 * - resetKey 变化（如换一批刷新）强制定位回第一张并淡入
 */
@Composable
internal fun HomeCoverflowStrip(
    songs: List<Song>,
    model: AuraViewModel,
    modifier: Modifier = Modifier,
    margin: Dp = 0.dp,
    accent: Color = MiuixTheme.colorScheme.primary,
    subtitle: (Song) -> String = { it.artist },
    resetKey: Any? = null,
    onPlay: (Int) -> Unit,
) {
    if (songs.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    if (reduceMotion || songs.size == 1) {
        HomeCoverflowFlatFallback(songs, model, margin, accent, subtitle, onPlay)
        return
    }
    val lastIndex = songs.lastIndex
    val localDensity = LocalDensity.current
    val scope = rememberCoroutineScope()
    val settled = remember { Animatable(0f) }
    var directProgress by remember { mutableStateOf<Float?>(null) }
    var focusedIndex by remember { mutableIntStateOf(0) }
    val reveal = remember { Animatable(1f) }

    fun settleTo(index: Int) {
        val target = index.coerceIn(0, lastIndex)
        val released = directProgress ?: settled.value
        directProgress = null
        focusedIndex = target
        scope.launch {
            settled.snapTo(released)
            settled.animateTo(
                targetValue = target.toFloat(),
                animationSpec = spring(dampingRatio = .82f, stiffness = 300f),
            )
        }
    }

    LaunchedEffect(resetKey, songs.size) {
        directProgress = null
        focusedIndex = 0
        settled.snapTo(0f)
        if (reduceMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(.55f)
            reveal.animateTo(1f, tween(220))
        }
    }

    // 只组合当前焦点前后各 3 张；远侧卡片在屏幕外，拖动跨屏时随 settle 重算窗口。
    val windowStart = (focusedIndex - 3).coerceAtLeast(0)
    val windowEnd = (focusedIndex + 3).coerceAtMost(lastIndex)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .graphicsLayer { alpha = reveal.value.coerceIn(0f, 1f) },
    ) {
        val cardWidth = minOf(maxWidth * .66f, 236.dp)
        val cardHeight = cardWidth * .76f
        val centerGapPx = with(localDensity) { (cardWidth * .58f).toPx() }
        val perspectivePx = with(localDensity) { 18.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight + 26.dp)
                .pointerInput(songs.size, centerGapPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val startProgress = settled.value
                        val startX = down.position.x
                        val startY = down.position.y
                        var dragging = false
                        var verticalScroll = false
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging && !verticalScroll) {
                                if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx)) {
                                    verticalScroll = true
                                } else if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy)) {
                                    dragging = true
                                }
                            }
                            if (dragging) {
                                change.consume()
                                directProgress = (startProgress - dx / centerGapPx).coerceIn(0f, lastIndex.toFloat())
                            }
                            if (!change.pressed) break
                        }
                        if (dragging) {
                            val target = (directProgress ?: startProgress).roundToInt().coerceIn(0, lastIndex)
                            settleTo(target)
                        } else {
                            directProgress = null
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            for (index in windowStart..windowEnd) {
                val song = songs[index]
                Box(
                    modifier = Modifier
                        .width(cardWidth)
                        .height(cardHeight)
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            layout(placeable.width, placeable.height) {
                                val pos = directProgress ?: settled.value
                                placeable.place(
                                    x = 0,
                                    y = 0,
                                    zIndex = 10f - abs(index - pos),
                                )
                            }
                        }
                        .graphicsLayer {
                            val pos = directProgress ?: settled.value
                            val delta = index - pos
                            val distance = abs(delta)
                            val effect = distance.coerceAtMost(1f)
                            translationX = delta * centerGapPx
                            rotationY = -delta.coerceIn(-1f, 1f) * 46f
                            scaleX = 1f - effect * .18f
                            scaleY = 1f - effect * .18f
                            alpha = 1f - effect * .18f
                            cameraDistance = perspectivePx
                            transformOrigin = TransformOrigin.Center
                            shadowElevation = 18f * density * (1f - effect * .7f)
                        }
                        .zIndex(10f - abs(index - focusedIndex))
                        .clip(RoundedCornerShape(22.dp))
                        .clickable {
                            if (index == focusedIndex && directProgress == null) {
                                onPlay(index)
                            } else {
                                settleTo(index)
                            }
                        },
                ) {
                    CoverflowSongCard(song, model, accent, subtitle(song), isCenter = index == focusedIndex)
                }
            }
        }
    }
}

@Composable
private fun CoverflowSongCard(
    song: Song,
    model: AuraViewModel,
    accent: Color,
    subtitle: String,
    isCenter: Boolean,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxSize()
            .clip(shape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .then(if (isCenter) Modifier.border(1.dp, accent.copy(alpha = .42f), shape) else Modifier),
    ) {
        AsyncImage(
            model = song.artwork,
            contentDescription = song.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        .48f to Color.Transparent,
                        .78f to Color.Black.copy(alpha = .58f),
                        1f to Color.Black.copy(alpha = .86f),
                    ),
                ),
        )
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                song.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = .76f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
        if (song.shouldShowVipBadge(model.settings.value)) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = .42f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text("VIP", color = Color(0xFFFFE08A), fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HomeCoverflowFlatFallback(
    songs: List<Song>,
    model: AuraViewModel,
    margin: Dp,
    accent: Color,
    subtitle: (Song) -> String,
    onPlay: (Int) -> Unit,
) {
    val cardWidth = 156.dp
    LazyRow(
        Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = margin),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(songs, key = { index, _ -> index }) { index, song ->
            CoverflowSongCard(
                song = song,
                model = model,
                accent = accent,
                subtitle = subtitle(song),
                isCenter = false,
                modifier = Modifier
                    .width(cardWidth)
                    .height(cardWidth * .86f)
                    .clickable { onPlay(index) },
            )
        }
    }
}