package btm.m.auraplayer.ui

import android.view.ViewConfiguration
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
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
import btm.m.auraplayer.ui.player.prefetchPlayerArtwork
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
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
 * - 指针跟随只写绘制/布局层，不触发逐帧重组；松手按甩动速度预测目标并用单次带初速度的弹簧吸附
 * - 默认停在第二项（列表至少两张时），让初始画面左右都有卡片形成完整景深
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
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val prefetch = { song: Song -> prefetchPlayerArtwork(context, song.artwork) }
    if (!enabled || reduceMotion || songs.size == 1) {
        HomeCoverflowFlatFallback(
            items = songs,
            margin = margin,
            cardWidth = 156.dp,
            cardHeight = 156.dp * .86f,
            keyOf = { it.key },
            onItemClick = { index, _ -> onPlay(index) },
            onItemPress = prefetch,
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
        onItemPress = prefetch,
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
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val prefetch = { playlist: CloudPlaylist -> prefetchHomeBannerTheme(context, playlist.artwork) }
    if (!enabled || reduceMotion || playlists.size == 1) {
        HomeCoverflowFlatFallback(
            items = playlists,
            margin = margin,
            cardWidth = 142.dp,
            cardHeight = 174.dp,
            keyOf = { it.id },
            onItemClick = { index, _ -> onOpen(index) },
            onItemPress = prefetch,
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
        onItemPress = prefetch,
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
    val context = LocalContext.current
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val prefetch = { item: CloudHomeItem -> prefetchHomeBannerTheme(context, item.artwork) }
    if (reduceMotion || items.size == 1) {
        HomeCoverflowFlatFallback(
            items = items,
            margin = margin,
            cardWidth = 142.dp,
            cardHeight = 174.dp,
            keyOf = { "${it.kind}-${it.id}" },
            onItemClick = { index, _ -> onOpen(index) },
            onItemPress = prefetch,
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
        onItemPress = prefetch,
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
            .background(MiuixTheme.colorScheme.surfaceContainer),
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

internal data class HomeCoverflowCardVisual(
    val rotationY: Float,
    val scale: Float,
    val alpha: Float,
    val translationFactor: Float,
    val zIndex: Float,
)

/** 首页 CoverFlow 默认停在第二项（索引 1），让左右两侧都有卡片形成完整景深。 */
internal fun homeCoverflowInitialIndex(itemCount: Int): Int = if (itemCount > 1) 1 else 0

/** 首页卡片随进度偏移的连续 3D 视觉：近邻保持清晰层次，远侧卡片继续旋转、缩小并收敛间距。 */
internal fun homeCoverflowCardVisual(offset: Float): HomeCoverflowCardVisual {
    val distance = abs(offset)
    val sign = if (offset >= 0f) 1f else -1f
    val near = distance.coerceAtMost(1f)
    val far = (distance - 1f).coerceAtLeast(0f)
    val farCurve = 1f - exp(-far * 1.15f)
    val rotation = 43f * near + 21f * farCurve
    val scale = (1f - .17f * near - .11f * farCurve).coerceAtLeast(.62f)
    val alpha = (1f - .16f * near - .27f * farCurve).coerceAtLeast(.42f)
    val translationFactor = sign * (near + far * .82f)
    return HomeCoverflowCardVisual(
        rotationY = if (distance < .0001f) 0f else -sign * rotation,
        scale = scale,
        alpha = alpha,
        translationFactor = translationFactor,
        zIndex = 10f - distance,
    )
}

/** 把甩动速度换算为预测目标卡片（最多跨约 4 张），并夹在有效索引内。 */
internal fun homeCoverflowFlingTarget(startProgress: Float, velocityProgress: Float, lastIndex: Int): Int {
    if (lastIndex <= 0) return 0
    val projected = startProgress + (velocityProgress * .2f).coerceIn(-4f, 4f)
    return projected.roundToInt().coerceIn(0, lastIndex)
}

@Composable
private fun <T> CoverflowDeck(
    items: List<T>,
    modifier: Modifier = Modifier,
    resetKey: Any? = null,
    cardAspect: Float = .86f,
    onItemClick: (Int, T) -> Unit,
    onItemPress: (T) -> Unit = {},
    card: @Composable (T, Boolean) -> Unit,
) {
    val lastIndex = items.lastIndex
    val localDensity = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val initialIndex = homeCoverflowInitialIndex(items.size)
    val settled = remember { Animatable(initialIndex.toFloat()) }
    var directProgress by remember { mutableStateOf<Float?>(null) }
    var focusedIndex by remember { mutableIntStateOf(initialIndex) }
    val reveal = remember { Animatable(1f) }
    val motionJob = remember { mutableStateOf<Job?>(null) }
    val minFlingVelocity = remember(context) {
        ViewConfiguration.get(context).scaledMinimumFlingVelocity.toFloat()
    }

    fun launchSettle(
        index: Int,
        fromProgress: Float = directProgress ?: settled.value,
        initialVelocity: Float = 0f,
    ) {
        val target = index.coerceIn(0, lastIndex)
        motionJob.value?.cancel()
        val job = scope.launch {
            settled.snapTo(fromProgress)
            directProgress = null
            settled.animateTo(
                targetValue = target.toFloat(),
                animationSpec = AuraMotion.coverflowSettle(),
                initialVelocity = initialVelocity,
            )
        }
        motionJob.value = job
    }

    // 动画期间按当前屏幕中心同步焦点窗口，快速跨多张时两侧卡片不会突然缺位。
    LaunchedEffect(lastIndex) {
        snapshotFlow {
            (directProgress ?: settled.value).roundToInt().coerceIn(0, lastIndex)
        }.distinctUntilChanged().collect { nearest ->
            if (nearest != focusedIndex) focusedIndex = nearest
        }
    }

    LaunchedEffect(resetKey, items.size) {
        motionJob.value?.cancel()
        directProgress = null
        val start = homeCoverflowInitialIndex(items.size)
        focusedIndex = start
        settled.snapTo(start.toFloat())
        reveal.snapTo(.55f)
        reveal.animateTo(1f, tween(220))
    }

    val fadeStart by remember(lastIndex) {
        derivedStateOf { lastIndex > 0 && (directProgress ?: settled.value) > 0.01f }
    }
    val fadeEnd by remember(lastIndex) {
        derivedStateOf { lastIndex > 0 && (directProgress ?: settled.value) < lastIndex - 0.01f }
    }
    val edgeFade = homeConditionalEdgeFade(startVisible = fadeStart, endVisible = fadeEnd)

    // 只组合当前焦点前后各 3 张；远侧卡片在屏幕外，拖动跨屏时随焦点重算窗口。
    val windowStart = (focusedIndex - 3).coerceIn(0, lastIndex)
    val windowEnd = (focusedIndex + 3).coerceAtMost(lastIndex)

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .then(edgeFade)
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
            val velocityProgress = (velocityPxPerSec / centerGapPx).coerceIn(-28f, 28f)
            val target = homeCoverflowFlingTarget(startProgress, velocityProgress, lastIndex)
            // 目标已经吃进大部分甩动惯性；弹簧只保留一小段初速度做顺滑衔接，避免二次加速造成过冲。
            val baseVelocity = (velocityProgress * .42f).coerceIn(-3.5f, 3.5f)
            val clampedVelocity = when {
                target == 0 && velocityProgress < 0f -> baseVelocity * .32f
                target == lastIndex && velocityProgress > 0f -> baseVelocity * .32f
                else -> baseVelocity
            }
            // 甩动与吸附合并为一次带初速度的弹簧过渡，不再先减速到停再二次归位。
            launchSettle(target, fromProgress = startProgress, initialVelocity = clampedVelocity)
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
                        var dragOriginX = startX
                        var lastTickIndex = startProgress.roundToInt().coerceIn(0, lastIndex)
                        var tracker = VelocityTracker()
                        tracker.addPosition(down.uptimeMillis, down.position)
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            val dx = change.position.x - startX
                            val dy = change.position.y - startY
                            if (!dragging && !verticalScroll) {
                                if (abs(dy) > viewConfiguration.touchSlop && abs(dy) > abs(dx) * 1.15f) {
                                    verticalScroll = true
                                } else if (abs(dx) > viewConfiguration.touchSlop && abs(dx) > abs(dy) * 1.15f) {
                                    dragging = true
                                    // 从识别为横滑的位置起算位移并重置速度跟踪，避免卡片在越过 touchSlop 时向前跳一下、
                                    // 也避免把起手前的竖向抖动算进甩动速度。
                                    dragOriginX = change.position.x
                                    tracker = VelocityTracker()
                                    tracker.addPosition(change.uptimeMillis, change.position)
                                }
                            } else if (!dragging) {
                                tracker.addPosition(change.uptimeMillis, change.position)
                            }
                            if (dragging) {
                                change.consume()
                                val moveDx = change.position.x - dragOriginX
                                val progress = applyRubberBand(startProgress - moveDx / centerGapPx)
                                directProgress = progress
                                tracker.addPosition(change.uptimeMillis, change.position)
                                val tickIndex = progress.roundToInt().coerceIn(0, lastIndex)
                                if (tickIndex != lastTickIndex) {
                                    lastTickIndex = tickIndex
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                            if (!change.pressed) break
                        }
                        if (dragging) {
                            val endProgress = directProgress ?: startProgress
                            val velocityX = tracker.calculateVelocity().x
                            val velocityProgress = (-velocityX / centerGapPx).coerceIn(-28f, 28f)
                            val overscrolled = endProgress < 0f || endProgress > lastIndex.toFloat()
                            when {
                                overscrolled -> launchSettle(
                                    index = endProgress.roundToInt().coerceIn(0, lastIndex),
                                    fromProgress = endProgress,
                                    initialVelocity = (velocityProgress * .35f).coerceIn(-4f, 4f),
                                )
                                abs(velocityX) < minFlingVelocity -> launchSettle(
                                    index = endProgress.roundToInt().coerceIn(0, lastIndex),
                                    fromProgress = endProgress,
                                )
                                // 手指左滑 velocityX<0，对应进度增大，因此取反作为进度方向的甩动速度。
                                else -> launchFling(endProgress, -velocityX)
                            }
                        } else if (hadMotion) {
                            launchSettle(
                                index = startProgress.roundToInt().coerceIn(0, lastIndex),
                                fromProgress = startProgress,
                            )
                        } else {
                            directProgress = null
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            for (index in windowStart..windowEnd) {
                val item = items[index]
                key(index) {
                    // 与云端/首页横滑同一套共享元素来源：前景中心卡片点击进入详情时直接一镜展开，
                    // 两侧卡片仅吸附归位，不触发快照录制与页面跳转。
                    val seamlessSource = rememberSeamlessCardSource(
                        cornerRadius = 22.dp,
                        containerColor = MiuixTheme.colorScheme.surfaceContainer,
                        enabled = index == focusedIndex,
                        onPress = { onItemPress(item) },
                    )
                    Box(
                        modifier = Modifier
                            .width(cardWidth)
                            .height(cardHeight)
                            .graphicsLayer {
                                val pos = directProgress ?: settled.value
                                val visual = homeCoverflowCardVisual(index - pos)
                                translationX = visual.translationFactor * centerGapPx
                                rotationY = visual.rotationY
                                scaleX = visual.scale
                                scaleY = visual.scale
                                alpha = visual.alpha
                                cameraDistance = perspectivePx
                                transformOrigin = TransformOrigin.Center
                            }
                            .then(seamlessSource?.modifier ?: Modifier)
                            .zIndex(10f - abs(index - focusedIndex))
                            .auraClickScale()
                            .clickable(
                                interactionSource = null,
                                indication = null,
                            ) {
                                if (index == focusedIndex && directProgress == null) {
                                    seamlessSource.runClick { onItemClick(index, item) }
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
            .background(MiuixTheme.colorScheme.surfaceContainer),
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
            .background(MiuixTheme.colorScheme.surfaceContainer),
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
    onItemPress: (T) -> Unit = {},
    card: @Composable (T) -> Unit,
) {
    HomeEdgeFadeLazyRow(
        contentPadding = PaddingValues(horizontal = margin),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items,
            key = { index, item -> "coverflow-flat-${keyOf(item)}-$index" },
            contentType = { _, _ -> "coverflow_fallback_card" },
        ) { index, item ->
            val seamlessSource = rememberSeamlessCardSource(
                cornerRadius = 22.dp,
                containerColor = MiuixTheme.colorScheme.surfaceContainer,
                onPress = { onItemPress(item) },
            )
            Box(
                Modifier
                    .width(cardWidth)
                    .height(cardHeight)
                    .then(seamlessSource?.modifier ?: Modifier)
                    .clickable { seamlessSource.runClick { onItemClick(index, item) } },
            ) {
                card(item)
            }
        }
    }
}
