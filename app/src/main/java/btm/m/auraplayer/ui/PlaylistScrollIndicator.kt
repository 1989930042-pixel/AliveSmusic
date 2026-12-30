package btm.m.auraplayer.ui

import android.graphics.Paint
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.SongScrollIndex
import btm.m.auraplayer.data.SongSort
import btm.m.auraplayer.data.buildSongScrollIndex
import btm.m.auraplayer.data.songSectionLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private fun playlistScrollProgress(listState: LazyListState): Float {
    val layoutInfo = listState.layoutInfo
    val visible = layoutInfo.visibleItemsInfo
    val total = layoutInfo.totalItemsCount
    if (total <= 0 || visible.isEmpty()) return 0f
    if (!listState.canScrollBackward) return 0f
    if (!listState.canScrollForward) return 1f
    val first = visible.first()
    val avg = visible.sumOf { it.size }.toFloat() / visible.size.coerceAtLeast(1)
    val firstProgress = first.index + if (first.size > 0) {
        (listState.firstVisibleItemScrollOffset.toFloat() / first.size.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val viewport = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(1)
    val visibleSpan = (viewport / avg.coerceAtLeast(1f)).coerceAtLeast(1f)
    val maxFirst = (total - visibleSpan).coerceAtLeast(1f)
    return (firstProgress / maxFirst).coerceIn(0f, 1f)
}

/**
 * 歌单详情专用的轻量滚动指示条：
 * - 只在滚动 / 拖动时显现，停止后快速淡出，平时不占视觉；
 * - A–Z 排序：右侧显示字母索引，可点按或拖动字母快速跳转对应段落；
 * - 其他排序：右侧细胶囊滚动条，可拖动定位。
 */
@Composable
internal fun PlaylistScrollIndicator(
    listState: LazyListState,
    songs: List<Song>,
    sortOrder: SongSort,
    columns: Int,
    headerCount: Int,
    contentPadding: PaddingValues,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    if (songs.isEmpty() || !enabled) return
    val safeColumns = columns.coerceAtLeast(1)
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val palette = rememberFastScrollerPalettePublic()
    val scrollIndex by produceState(SongScrollIndex.Empty, songs, sortOrder) {
        value = withContext(Dispatchers.Default) { buildSongScrollIndex(songs, sortOrder) }
    }
    val alphabetSections = remember(scrollIndex, sortOrder) {
        // A-Z 与 Z-A 都显示字母索引；倒序时 sections 自然按 Z→A 排列。
        // 单一首字母分组也保留索引（只显示 1 个字母），避免小歌单/同首字母歌单完全看不到入口。
        if ((sortOrder == SongSort.TITLE_ASC || sortOrder == SongSort.TITLE_DESC) &&
            scrollIndex.sections.isNotEmpty()
        ) scrollIndex.sections else emptyList()
    }
    val alphabetMode = alphabetSections.isNotEmpty()
    val currentSongs by rememberUpdatedState(songs)
    val currentSort by rememberUpdatedState(sortOrder)
    val currentIndex by rememberUpdatedState(scrollIndex)
    val currentColumns by rememberUpdatedState(safeColumns)
    val currentHeaderCount by rememberUpdatedState(headerCount)
    val currentAlphabetSections by rememberUpdatedState(alphabetSections)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var activeSongIndex by remember { mutableIntStateOf(0) }
    var activeLetterIndex by remember { mutableIntStateOf(-1) }
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    var thumbHeightPx by remember { mutableFloatStateOf(1f) }
    val thumbHeight = with(density) { 36.dp.toPx() }
    thumbHeightPx = thumbHeight

    val isScrollable by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    var barVisible by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress, isDragging, isScrollable) {
        if (!isScrollable) {
            barVisible = false
            return@LaunchedEffect
        }
        if (listState.isScrollInProgress || isDragging) {
            barVisible = true
        } else {
            delay(800L)
            barVisible = false
        }
    }
    val barAlpha by animateFloatAsState(
        targetValue = if ((barVisible || isDragging) && isScrollable) 1f else 0f,
        animationSpec = tween(if (barVisible || isDragging) 120 else 240),
        label = "playlistScrollIndicatorAlpha",
    )

    val visibleSongIndex by remember(listState, scrollIndex, headerCount, safeColumns) {
        derivedStateOf {
            val info = listState.layoutInfo
            val firstItem = info.visibleItemsInfo.firstOrNull() ?: return@derivedStateOf 0
            val rel = (firstItem.index - headerCount).coerceAtLeast(0)
            (rel * safeColumns).coerceIn(0, (currentSongs.size - 1).coerceAtLeast(0))
        }
    }
    val currentSectionLetter by remember(scrollIndex, currentSongs, currentSort, visibleSongIndex) {
        derivedStateOf {
            if (scrollIndex.labels.size == currentSongs.size) scrollIndex.labelAt(visibleSongIndex)
            else currentSongs.getOrNull(visibleSongIndex)?.let { songSectionLabel(it, currentSort) } ?: "#"
        }
    }

    val scrollRequests = remember { Channel<Int>(Channel.CONFLATED) }
    LaunchedEffect(listState) {
        for (target in scrollRequests) {
            listState.scrollToItem(target)
            withFrameNanos { }
        }
    }

    if (!isScrollable) return
    // 指示条整体比此前更短一些并下移，避开顶栏/搜索框；字母索引仍保留足够点按高度。
    val topInset = contentPadding.calculateTopPadding() + 44.dp
    val bottomInset = contentPadding.calculateBottomPadding() + 26.dp

    // 字母索引在 A-Z / Z-A 排序下常驻显示，便于直接点按/拖动；普通滚动条仍只在滚动时出现。
    val interactive = (alphabetMode || barVisible || isDragging || barAlpha > 0.01f) && isScrollable
    val gestureModifier = if (interactive) Modifier.pointerInput(alphabetMode, songs.size, sortOrder) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var lastLetter = -1
                    var lastLabel: String? = null
                    fun jump(fraction: Float) {
                        dragFraction = fraction.coerceIn(0f, 1f)
                        val list = currentSongs
                        if (list.isEmpty()) return
                        if (alphabetMode && currentAlphabetSections.isNotEmpty()) {
                            val sections = currentAlphabetSections
                            val idx = (dragFraction * (sections.size - 1)).roundToInt()
                                .coerceIn(0, sections.lastIndex)
                            activeLetterIndex = idx
                            val section = sections[idx]
                            activeSongIndex = section.firstSongIndex.coerceIn(0, list.lastIndex)
                            if (idx != lastLetter) {
                                lastLetter = idx
                                view.performAuraHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            scrollRequests.trySend(currentHeaderCount + section.firstSongIndex / currentColumns)
                        } else {
                            val songIdx = (dragFraction * (list.size - 1)).roundToInt().coerceIn(0, list.lastIndex)
                            activeSongIndex = songIdx
                            val label = if (currentIndex.labels.size == list.size) currentIndex.labelAt(songIdx)
                            else songSectionLabel(list[songIdx], currentSort)
                            if (label != lastLabel) {
                                lastLabel = label
                                view.performAuraHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            scrollRequests.trySend(currentHeaderCount + songIdx / currentColumns)
                        }
                    }
                    isDragging = true
                    barVisible = true
                    down.consume()
                    if (alphabetMode) {
                        // 字母索引均匀排在有效高度内，直接按字母位置定位。
                        val usable = (trackHeightPx - 16f).coerceAtLeast(1f)
                        val raw = ((down.position.y - 8f) / usable).coerceIn(0f, 1f)
                        // 向下取整到最近字母，但首字母在任何位置点击都能命中。
                        jump(raw)
                    } else {
                        val usableTravel = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                        jump((down.position.y - thumbHeightPx / 2f) / usableTravel)
                    }
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        if (alphabetMode) {
                            val usable = (trackHeightPx - 16f).coerceAtLeast(1f)
                            jump(((change.position.y - 8f) / usable).coerceIn(0f, 1f))
                        } else {
                            val usableTravel = (trackHeightPx - thumbHeightPx).coerceAtLeast(1f)
                            jump((change.position.y - thumbHeightPx / 2f) / usableTravel)
                        }
                    }
                    isDragging = false
                }
            } else Modifier
    Canvas(
        modifier = modifier
            .fillMaxHeight()
            .width(24.dp)
            .padding(top = topInset, bottom = bottomInset)
            .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
            .semantics { contentDescription = tr("playlist_scroll_indicator", "歌单滚动指示") }
            .then(gestureModifier),
    ) {
        val alpha = if (alphabetMode) 1f else barAlpha
        if (alpha <= 0.01f && !isDragging) return@Canvas
        val tx = size.width
        val h = size.height
        val fraction = if (isDragging) dragFraction else playlistScrollProgress(listState)

        if (alphabetMode) {
            val sections = alphabetSections
            val usable = (h - 16f).coerceAtLeast(1f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = 10.5.sp.toPx()
                typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            }
            val activeLabel = if (isDragging && activeLetterIndex in sections.indices) sections[activeLetterIndex].label
            else currentSectionLetter
            val accent = palette.accent
            sections.forEachIndexed { idx, section ->
                val cy = 8f + if (sections.size == 1) usable / 2f else idx * usable / (sections.size - 1)
                val selected = section.label == activeLabel
                val base = if (selected) accent else palette.thumbIdle
                paint.color = android.graphics.Color.argb(
                    (255 * alpha * (if (selected) 1f else 0.62f)).roundToInt().coerceIn(0, 255),
                    (base.red * 255).roundToInt(),
                    (base.green * 255).roundToInt(),
                    (base.blue * 255).roundToInt(),
                )
                drawContext.canvas.nativeCanvas.drawText(
                    section.label.take(1),
                    tx - 9.5.dp.toPx(),
                    cy + 3.8.sp.toPx(),
                    paint,
                )
            }
            if (isDragging && activeLetterIndex in sections.indices) {
                val cy = 8f + if (sections.size == 1) usable / 2f else activeLetterIndex * usable / (sections.size - 1)
                val r = 13.dp.toPx()
                val cx = tx - r - 3.dp.toPx()
                drawCircle(color = palette.accent.copy(alpha = alpha), radius = r, center = Offset(cx, cy.coerceIn(r, h - r)))
                val bubble = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = Paint.Align.CENTER
                    textSize = 13.sp.toPx()
                    color = android.graphics.Color.WHITE
                    typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText(
                    sections[activeLetterIndex].label.take(1),
                    cx,
                    cy.coerceIn(r, h - r) + 4.6.sp.toPx(),
                    bubble,
                )
            }
        } else {
            val travel = (h - thumbHeightPx).coerceAtLeast(1f)
            if (isDragging) {
                val railW = 2.dp.toPx()
                drawRoundRect(
                    color = palette.trackRail.copy(alpha = palette.trackRail.alpha * alpha),
                    topLeft = Offset(tx - 6.dp.toPx() - railW / 2f, 0f),
                    size = Size(railW, h),
                    cornerRadius = CornerRadius(railW / 2f, railW / 2f),
                )
            }
            val thumbW = if (isDragging) 5.dp.toPx() else 3.dp.toPx()
            val thumbTop = (fraction * travel).coerceIn(0f, travel)
            val color = if (isDragging) palette.accent else palette.thumbIdle
            drawRoundRect(
                color = color.copy(alpha = color.alpha * (if (isDragging) 0.95f else 0.72f) * alpha),
                topLeft = Offset(tx - 3.dp.toPx() - thumbW, thumbTop),
                size = Size(thumbW, thumbHeightPx),
                cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f),
            )
        }
    }
}

@Composable
private fun rememberFastScrollerPalettePublic(): FastScrollerPaletteColors = when (LocalAppUiStyle.current) {
    AppUiStyle.ONE -> {
        val palette = rememberActiveOneUiPalette()
        FastScrollerPaletteColors(
            accent = Color(palette.accentDeep),
            onAccent = Color(palette.onAccent),
            thumbIdle = Color(palette.subText).copy(alpha = 0.42f),
            trackRail = Color(palette.subText).copy(alpha = 0.16f),
        )
    }
    AppUiStyle.MATERIAL -> {
        val scheme = rememberActiveExpressiveScheme()
        FastScrollerPaletteColors(
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            thumbIdle = scheme.onSurfaceVariant.copy(alpha = 0.40f),
            trackRail = scheme.outlineVariant.copy(alpha = 0.34f),
        )
    }
    AppUiStyle.HYPER -> {
        val colors = MiuixTheme.colorScheme
        FastScrollerPaletteColors(
            accent = colors.primary,
            onAccent = colors.onPrimary,
            thumbIdle = colors.onSurface.copy(alpha = 0.32f),
            trackRail = colors.onSurface.copy(alpha = 0.10f),
        )
    }
}

private data class FastScrollerPaletteColors(
    val accent: Color,
    val onAccent: Color,
    val thumbIdle: Color,
    val trackRail: Color,
)