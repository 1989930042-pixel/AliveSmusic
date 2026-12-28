package btm.m.auraplayer.ui

import android.view.ViewConfiguration
import android.widget.OverScroller
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudHomeItem
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.Song
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

private val CoverflowCardShape = RoundedCornerShape(22.dp)

/**
 * 首页 3D CoverFlow 推荐带（单曲）：
 * - 中央卡片正对屏幕，两侧卡片以 46° Y 轴旋转 + 18% 缩放后退到两侧
 * - 指针跟随只写绘制/布局层，不触发逐帧重组；松手使用 0.82 / 300 的弹簧吸附
 * - 竖向手势不抢首页 LazyColumn 滚动；关闭开关 / 减少动效 / 单曲时退回带边缘渐隐的平面横滑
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
    enabled: Boolean = true,
    onPlay: (Int) -> Unit,
) {
    if (songs.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    if (!enabled || reduceMotion || songs.size == 1) {
        HomeCoverflowFlatFallback(
            items = songs,
            margin = margin,
            cardWidth = 156.dp,
            cardHeight = 156.dp * .86f,
            keyOf = { it.key },
            onItemClick = { index, _ -> onPlay(index) },
        ) { song ->
            CoverflowSongCard(song, model, accent, subtitle(song), isCenter = false, modifier = Modifier.fillMaxSize())
        }
        return
    }
    CoverflowDeck(
        items = songs,
        modifier = modifier,
        resetKey = resetKey,
        cardAspect = .86f,
        onItemClick = { index, _ -> onPlay(index) },
    ) { song, isCenter ->
        CoverflowSongCard(song, model, accent, subtitle(song), isCenter, Modifier.fillMaxSize())
    }
}

/** 首页「推荐歌单」3D CoverFlow：与推荐单曲共用同一套旋转、吸附、阴影与降级逻辑。 */
@Composable
internal fun HomeCoverflowPlaylistStrip(
    playlists: List<CloudPlaylist>,
    model: AuraViewModel,
    modifier: Modifier = Modifier,
    margin: Dp = 0.dp,
    accent: Color = MiuixTheme.colorScheme.primary,
    resetKey: Any? = null,
    enabled: Boolean = true,
    onOpen: (Int) -> Unit,
) {
    if (playlists.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    if (!enabled || reduceMotion || playlists.size == 1) {
        HomeCoverflowFlatFallback(
            items = playlists,
            margin = margin,
            cardWidth = 142.dp,
            cardHeight = 174.dp,
            keyOf = { it.id },
            onItemClick = { index, _ -> onOpen(index) },
        ) { playlist ->
            CoverflowPlaylistCard(playlist, model, accent, isCenter = false, modifier = Modifier.fillMaxSize())
        }
        return
    }
    CoverflowDeck(
        items = playlists,
        modifier = modifier,
        resetKey = resetKey,
        cardAspect = .88f,
        onItemClick = { index, _ -> onOpen(index) },
    ) { playlist, isCenter ->
        CoverflowPlaylistCard(playlist, model, accent, isCenter, Modifier.fillMaxSize())
    }
}

/** 网易云首页推荐歌单等通用 CloudHomeItem 的 3D CoverFlow。 */
@Composable
internal fun HomeCoverflowCloudItemStrip(
    items: List<CloudHomeItem>,
    modifier: Modifier = Modifier,
    margin: Dp = 0.dp,
    accent: Color = MiuixTheme.colorScheme.primary,
    resetKey: Any? = null,
    onOpen: (Int) -> Unit,
) {
    if (items.isEmpty()) return
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    if (reduceMotion || items.size == 1) {
        HomeCoverflowFlatFallback(
            items = items,
            margin = margin,
            cardWidth = 142.dp,
            cardHeight = 174.dp,
            keyOf = { "${it.kind}-${it.id}" },
            onItemClick = { index, _ -> onOpen(index) },
        ) { item ->
            CoverflowHomeItemCard(item, accent, isCenter = false, modifier = Modifier.fillMaxSize())
        }
        return
    }
    CoverflowDeck(
        items = items,
        modifier = modifier,
        resetKey = resetKey,
        cardAspect = .88f,
        onItemClick = { index, _ -> onOpen(index) },
    ) { item, isCenter ->
        CoverflowHomeItemCard(item, accent, isCenter, Modifier.fillMaxSize())
    }
}

@Composable
private fun CoverflowHomeItemCard(
    item: CloudHomeItem,
    accent: Color,
    isCenter: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(CoverflowCardShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .then(if (isCenter) Modifier.border(1.dp, accent.copy(alpha = .42f), CoverflowCardShape) else Modifier),
    ) {
        Artwork(
            item.artwork,
            Modifier.fillMaxSize(),
            cornerRadius = 22.dp,
            adaptIrregular = false,
            requestSizePx = PlaylistCoverRequestPx,
        )
        CoverflowBottomScrim()
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                item.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    item.subtitle,
                    color = Color.White.copy(alpha = .76f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun <T> CoverflowDeck(
    items: List<T>,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    cardAspect: Float = .86f,
    onItemClick: (Int, T) -> Unit,
    card: @Composable (T, Boolean) -> Unit,
) {
    val lastIndex = items.lastIndex
    val localDensity = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settled = remember { Animatable(0f) }
    var directProgress by remember { mutableStateOf<Float?>(null) }
    var focusedIndex by remember { mutableIntStateOf(0) }
    val reveal = remember { Animatable(1f) }
    val motionJob = remember { mutableStateOf<Job?>(null) }
    val minFlingVelocity = remember(context) {
        ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()
    }
    val overFlingPx = with(localDensity) { 56.dp.toPx() }

    fun launchSettle(index: Int) {
        val target = index.coerceIn(0, lastIndex)
        val released = directProgress ?: settled.value
        motionJob.value?.cancel()
        directProgress = null
        focusedIndex = target
        val job = scope.launch {
            settled.snapTo(released)
            settled.animateTo(
                targetValue = target.toFloat(),
                animationSpec = spring(dampingRatio = .82f, stiffness = 300f),
            )
        }
        motionJob.value = job
    }

    LaunchedEffect(resetKey, items.size) {
        motionJob.value?.cancel()
        directProgress = null
        focusedIndex = 0
        settled.snapTo(0f)
        reveal.snapTo(.55f)
        reveal.animateTo(1f, tween(220))
    }

    // 只组合当前焦点前后各 3 张；远侧卡片在屏幕外，拖动跨屏时随焦点重算窗口。
    val windowStart = (focusedIndex - 3).coerceIn(0, lastIndex)
    val windowEnd = (focusedIndex + 3).coerceAtMost(lastIndex)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            // 不在这里 clipToBounds：外层直接硬裁会把旋转卡片的投影在舞台上下与左右边界切成直线。
            // 卡片自身已有 22dp 圆角裁剪，投影只需足够大的舞台留白即可完整绘制。
            .graphicsLayer { alpha = reveal.value.coerceIn(0f, 1f) },
        contentAlignment = Alignment.TopCenter,
    ) {
        val cardWidth = minOf(maxWidth * .66f, 236.dp)
        val cardHeight = cardWidth * cardAspect
        val centerGapPx = with(localDensity) { (cardWidth * .58f).toPx() }
        val perspectivePx = with(localDensity) { 18.dp.toPx() }
        // 舞台只留很小的防裁边余量：不再用系统 elevation 投影，避免卡片上方出现一圈灰影并压缩上下留白。
        val verticalShadowRoom = 8.dp
        // 与歌词列表同一套越界橡皮筋：越界拖动按指数衰减，上限 56dp（换算成卡片进度单位）。
        val rubberBandCap = with(localDensity) { 56.dp.toPx() } / centerGapPx
        fun rubberBand(excess: Float): Float =
            if (excess <= 0f) 0f else rubberBandCap * (1f - exp(-excess * 0.55f / rubberBandCap))
        fun applyRubberBand(raw: Float): Float = when {
            raw < 0f -> -rubberBand(-raw)
            raw > lastIndex.toFloat() -> lastIndex + rubberBand(raw - lastIndex)
            else -> raw
        }

        fun launchFling(startProgress: Float, velocityPxPerSec: Float) {
            motionJob.value?.cancel()
            val maxPx = (lastIndex * centerGapPx).coerceAtLeast(1f)
            val startPx = (startProgress * centerGapPx).coerceIn(0f, maxPx)
            val scroller = OverScroller(context)
            scroller.fling(
                0,
                startPx.roundToInt(),
                0,
                velocityPxPerSec.roundToInt(),
                0,
                0,
                0,
                maxPx.roundToInt(),
                0,
                overFlingPx.roundToInt(),
            )
            directProgress = startProgress
            val job = scope.launch {
                while (isActive && scroller.computeScrollOffset()) {
                    val progress = scroller.currY / centerGapPx
                    directProgress = progress
                    val nearest = progress.roundToInt().coerceIn(0, lastIndex)
                    if (nearest != focusedIndex) focusedIndex = nearest
                    withFrameNanos { }
                }
                if (isActive) {
                    val target = (directProgress ?: startProgress).roundToInt().coerceIn(0, lastIndex)
                    motionJob.value = null
                    launchSettle(target)
                }
            }
            motionJob.value = job
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(cardHeight + verticalShadowRoom * 2)
                .pointerInput(items.size, centerGapPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val hadMotion = directProgress != null || motionJob.value?.isActive == true
                        motionJob.value?.cancel()
                        motionJob.value = null
                        val startProgress = directProgress ?: settled.value
                        if (directProgress != null) directProgress = startProgress
                        val startX = down.position.x
                        val startY = down.position.y
                        var dragging = false
                        var verticalScroll = false
                        val tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            tracker.addPosition(change.uptimeMillis, change.position)
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging && !verticalScroll) {
                                if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx) * 1.15f) {
                                    verticalScroll = true
                                } else if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy) * 1.15f) {
                                    dragging = true
                                }
                            }
                            if (dragging) {
                                change.consume()
                                val progress = applyRubberBand(startProgress - dx / centerGapPx)
                                directProgress = progress
                                val nearest = progress.roundToInt().coerceIn(0, lastIndex)
                                if (nearest != focusedIndex) focusedIndex = nearest
                            }
                            if (!change.pressed) break
                        }
                        if (dragging) {
                            val endProgress = directProgress ?: startProgress
                            val velocityX = tracker.calculateVelocity().x
                            val overscrolled = endProgress < 0f || endProgress > lastIndex.toFloat()
                            if (overscrolled || abs(velocityX) < minFlingVelocity) {
                                launchSettle(endProgress.roundToInt().coerceIn(0, lastIndex))
                            } else {
                                // 手指左滑 velocityX<0，对应进度增大，因此取反作为进度方向的甩动速度。
                                launchFling(endProgress, -velocityX)
                            }
                        } else if (hadMotion) {
                            launchSettle(startProgress.roundToInt().coerceIn(0, lastIndex))
                        } else {
                            directProgress = null
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            for (index in windowStart..windowEnd) {
                val item = items[index]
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
                        }
                        .zIndex(10f - abs(index - focusedIndex))
                        .auraClickScale()
                        .clickable(
                            interactionSource = null,
                            indication = null,
                        ) {
                            if (index == focusedIndex && directProgress == null) {
                                onItemClick(index, item)
                            } else {
                                launchSettle(index)
                            }
                        },
                ) {
                    card(item, index == focusedIndex)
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
    Box(
        modifier
            .clip(CoverflowCardShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .then(if (isCenter) Modifier.border(1.dp, accent.copy(alpha = .42f), CoverflowCardShape) else Modifier),
    ) {
        AsyncImage(
            model = song.artwork,
            contentDescription = song.title,
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop,
        )
        CoverflowBottomScrim()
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
private fun CoverflowPlaylistCard(
    playlist: CloudPlaylist,
    model: AuraViewModel,
    accent: Color,
    isCenter: Boolean,
    modifier: Modifier = Modifier,
) {
    val cover = rememberPlaylistCover(model, playlist)
    Box(
        modifier
            .clip(CoverflowCardShape)
            .background(MiuixTheme.colorScheme.surfaceContainer)
            .then(if (isCenter) Modifier.border(1.dp, accent.copy(alpha = .42f), CoverflowCardShape) else Modifier),
    ) {
        Artwork(
            cover,
            Modifier.fillMaxSize(),
            cornerRadius = 22.dp,
            adaptIrregular = false,
            requestSizePx = PlaylistCoverRequestPx,
        )
        CoverflowBottomScrim()
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Text(
                playlist.name,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.count > 0) {
                Text(
                    "${playlist.count} 首",
                    color = Color.White.copy(alpha = .76f),
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun CoverflowBottomScrim() {
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    .46f to Color.Transparent,
                    .76f to Color.Black.copy(alpha = .54f),
                    1f to Color.Black.copy(alpha = .84f),
                ),
            ),
    )
}

@Composable
private fun <T> HomeCoverflowFlatFallback(
    items: List<T>,
    margin: Dp,
    cardWidth: Dp,
    cardHeight: Dp,
    keyOf: (T) -> Any,
    onItemClick: (Int, T) -> Unit,
    card: @Composable (T) -> Unit,
) {
    HomeEdgeFadeLazyRow(
        contentPadding = PaddingValues(horizontal = margin),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(items, key = { index, item -> "coverflow-flat-${keyOf(item)}-$index" }) { index, item ->
            Box(
                Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .clickable { onItemClick(index, item) },
            ) {
                card(item)
            }
        }
    }
}
