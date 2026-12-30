// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.layout.SubcomposeLayout
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ListeningArchiveSnapshot
import btm.m.auraplayer.data.ListeningMbtiAnalyzer
import btm.m.auraplayer.data.ListeningProfileAggregator
import btm.m.auraplayer.data.ListeningSource
import btm.m.auraplayer.data.ListeningMbtiResult
import btm.m.auraplayer.data.highResArtworkUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** 全屏引导页式听歌报告的页面类型；页面顺序由当前周期实际拥有的数据决定。 */
internal enum class ListeningReportPageKind {
    OPENING,
    DURATION,
    TOP_SONG,
    TOP_ARTIST,
    COLLECTION,
    RHYTHM,
    MBTI,
    CLOSING,
}

internal fun buildListeningReportPages(
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
): List<ListeningReportPageKind> = buildList {
    add(ListeningReportPageKind.OPENING)
    add(ListeningReportPageKind.DURATION)
    if (snapshot.topSongs.isNotEmpty()) add(ListeningReportPageKind.TOP_SONG)
    if (snapshot.topArtists.isNotEmpty()) add(ListeningReportPageKind.TOP_ARTIST)
    if (snapshot.topPlaylists.isNotEmpty() || snapshot.topAlbums.isNotEmpty()) add(ListeningReportPageKind.COLLECTION)
    add(ListeningReportPageKind.RHYTHM)
    if (mbti != null) add(ListeningReportPageKind.MBTI)
    add(ListeningReportPageKind.CLOSING)
}

internal fun formatReportNumber(value: Long): String =
    NumberFormat.getIntegerInstance(Locale.US).format(value.coerceAtLeast(0L))

internal fun reportHeaderTitle(snapshot: ListeningArchiveSnapshot): String {
    val year = Regex("\\d{4}").find(snapshot.dateLabel)?.value
    return when (snapshot.period) {
        ArchivePeriod.YEAR -> "AliveSmusic ${year ?: "2026"} 年度听歌报告"
        ArchivePeriod.MONTH -> "AliveSmusic ${year ?: "月度"} 月度听歌报告"
        ArchivePeriod.WEEK -> "AliveSmusic 本周听歌报告"
        ArchivePeriod.DAY -> "AliveSmusic 今日听歌报告"
        ArchivePeriod.ALL -> "AliveSmusic 全部听歌报告"
    }
}

internal fun reportHeaderSubtitle(snapshot: ListeningArchiveSnapshot): String {
    val year = Regex("\\d{4}").find(snapshot.dateLabel)?.value
    return when (snapshot.period) {
        ArchivePeriod.YEAR -> "AliveSmusic Annual Report ${year ?: "2026"}"
        ArchivePeriod.MONTH -> "AliveSmusic Monthly Report"
        ArchivePeriod.WEEK -> "AliveSmusic Weekly Report"
        ArchivePeriod.DAY -> "AliveSmusic Daily Report"
        ArchivePeriod.ALL -> "AliveSmusic All-Time Report"
    }
}

internal fun reportMinutes(snapshot: ListeningArchiveSnapshot): Long =
    (snapshot.totalDurationSec / 60L).coerceAtLeast(0L)

internal fun reportListeningDays(snapshot: ListeningArchiveSnapshot): Int =
    snapshot.heatmapLevels.count { it > 0 }

/** 最近 30 天的热力等级，固定 30 格让引导页版式保持 10 × 3 的稳定网格。 */
internal fun reportHeatmapCells(snapshot: ListeningArchiveSnapshot): List<Int> {
    val levels = snapshot.heatmapLevels
    return List(30) { index ->
        val sourceIndex = levels.size - 30 + index
        levels.getOrNull(sourceIndex)?.coerceIn(0, 4) ?: 0
    }
}

internal data class ReportSeed(
    val snapshot: ListeningArchiveSnapshot,
    val mbti: ListeningMbtiResult?,
    val period: ArchivePeriod,
)

internal enum class ReportPeriodTone { WEEKLY, MONTHLY, YEARLY }

internal data class ReportVisualStyle(
    val period: ArchivePeriod,
    val tone: ReportPeriodTone,
    val badge: String,
    val cardRadius: Dp,
    val panelBorderAlpha: Float,
    val coverScale: Float,
    val editorial: Boolean,
)

internal fun reportVisualStyle(period: ArchivePeriod): ReportVisualStyle = when (period) {
    ArchivePeriod.WEEK -> ReportVisualStyle(
        period = period, tone = ReportPeriodTone.WEEKLY, badge = "WEEKLY",
        cardRadius = 18.dp, panelBorderAlpha = 0.24f, coverScale = 0.92f, editorial = false,
    )
    ArchivePeriod.MONTH -> ReportVisualStyle(
        period = period, tone = ReportPeriodTone.MONTHLY, badge = "MONTHLY",
        cardRadius = 28.dp, panelBorderAlpha = 0.34f, coverScale = 1.0f, editorial = true,
    )
    ArchivePeriod.YEAR -> ReportVisualStyle(
        period = period, tone = ReportPeriodTone.YEARLY, badge = "ANNUAL",
        cardRadius = 22.dp, panelBorderAlpha = 0.42f, coverScale = 1.06f, editorial = false,
    )
    ArchivePeriod.DAY -> ReportVisualStyle(
        period = period, tone = ReportPeriodTone.WEEKLY, badge = "DAILY",
        cardRadius = 18.dp, panelBorderAlpha = 0.24f, coverScale = 0.90f, editorial = false,
    )
    ArchivePeriod.ALL -> ReportVisualStyle(
        period = period, tone = ReportPeriodTone.YEARLY, badge = "ALL TIME",
        cardRadius = 22.dp, panelBorderAlpha = 0.42f, coverScale = 1.04f, editorial = false,
    )
}

internal val LocalReportVisualStyle = staticCompositionLocalOf {
    reportVisualStyle(ArchivePeriod.WEEK)
}

private data class ReportPalette(
    val top: Color,
    val mid: Color,
    val bottom: Color,
    val accentA: Color,
    val accentB: Color,
    val accentC: Color,
)

private fun reportPalette(kind: ListeningReportPageKind, period: ArchivePeriod): ReportPalette {
    val base = when (kind) {
        ListeningReportPageKind.OPENING -> ReportPalette(
            top = Color(0xFF1C1B54), mid = Color(0xFF4B3A9E), bottom = Color(0xFF0C1130),
            accentA = Color(0xFF4F8CFF), accentB = Color(0xFF9B5CFF), accentC = Color(0xFFFF4F9A),
        )
        ListeningReportPageKind.DURATION -> ReportPalette(
            top = Color(0xFF101A4A), mid = Color(0xFF3A2C86), bottom = Color(0xFF12102E),
            accentA = Color(0xFF4587FF), accentB = Color(0xFF8C5CFF), accentC = Color(0xFFFF5D8F),
        )
        ListeningReportPageKind.TOP_SONG -> ReportPalette(
            top = Color(0xFF4A205E), mid = Color(0xFF8B3A88), bottom = Color(0xFF20112F),
            accentA = Color(0xFFFF7A59), accentB = Color(0xFFB04AE8), accentC = Color(0xFFFF4D88),
        )
        ListeningReportPageKind.TOP_ARTIST -> ReportPalette(
            top = Color(0xFF4A1D45), mid = Color(0xFF8B2E60), bottom = Color(0xFF190F27),
            accentA = Color(0xFFFF985C), accentB = Color(0xFFE84D91), accentC = Color(0xFF7A5CFF),
        )
        ListeningReportPageKind.COLLECTION -> ReportPalette(
            top = Color(0xFF10284F), mid = Color(0xFF2B4C8F), bottom = Color(0xFF0A1124),
            accentA = Color(0xFF39B7FF), accentB = Color(0xFF5D7BFF), accentC = Color(0xFFFF70A8),
        )
        ListeningReportPageKind.RHYTHM -> ReportPalette(
            top = Color(0xFF191A58), mid = Color(0xFF4336A0), bottom = Color(0xFF0B0C22),
            accentA = Color(0xFF45B7FF), accentB = Color(0xFF6F66FF), accentC = Color(0xFFFF5DA2),
        )
        ListeningReportPageKind.MBTI -> ReportPalette(
            top = Color(0xFF351A63), mid = Color(0xFF7A2C91), bottom = Color(0xFF150C2C),
            accentA = Color(0xFFAE6BFF), accentB = Color(0xFFFF65B0), accentC = Color(0xFF4EB7FF),
        )
        ListeningReportPageKind.CLOSING -> ReportPalette(
            top = Color(0xFF1B1645), mid = Color(0xFF5A2D73), bottom = Color(0xFF0A0920),
            accentA = Color(0xFF6B76FF), accentB = Color(0xFFB15CFF), accentC = Color(0xFFFF6E9B),
        )
    }
    return when (reportVisualStyle(period).tone) {
        ReportPeriodTone.WEEKLY -> ReportPalette(
            top = lerp(base.top, Color(0xFF0B3442), 0.62f),
            mid = lerp(base.mid, Color(0xFF1E6478), 0.66f),
            bottom = lerp(base.bottom, Color(0xFF06151F), 0.72f),
            accentA = lerp(base.accentA, Color(0xFF59E3E0), 0.62f),
            accentB = lerp(base.accentB, Color(0xFF79B8FF), 0.58f),
            accentC = lerp(base.accentC, Color(0xFFFF9AD9), 0.50f),
        )
        ReportPeriodTone.MONTHLY -> ReportPalette(
            top = lerp(base.top, Color(0xFF3F1527), 0.64f),
            mid = lerp(base.mid, Color(0xFF873955), 0.66f),
            bottom = lerp(base.bottom, Color(0xFF1A0A13), 0.72f),
            accentA = lerp(base.accentA, Color(0xFFFFC07A), 0.62f),
            accentB = lerp(base.accentB, Color(0xFFFF7F92), 0.60f),
            accentC = lerp(base.accentC, Color(0xFFFFE0A8), 0.46f),
        )
        ReportPeriodTone.YEARLY -> ReportPalette(
            top = lerp(base.top, Color(0xFF0A0E2E), 0.36f),
            mid = lerp(base.mid, Color(0xFF2F235F), 0.28f),
            bottom = lerp(base.bottom, Color(0xFF050617), 0.45f),
            accentA = lerp(base.accentA, Color(0xFFF3C56B), 0.58f),
            accentB = lerp(base.accentB, Color(0xFFFF9D6C), 0.42f),
            accentC = base.accentC,
        )
    }
}

@Composable
private fun ReportOneScreen(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SubcomposeLayout(modifier) { constraints ->
        val width = constraints.maxWidth.coerceAtLeast(1)
        val maxHeight = constraints.maxHeight.coerceAtLeast(1)
        val placeables = subcompose("report-page") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) { content() }
        }.map { measurable ->
            measurable.measure(
                Constraints(
                    minWidth = width,
                    maxWidth = width,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                ),
            )
        }
        val contentHeight = placeables.maxOfOrNull { it.height } ?: 0
        val scale = if (contentHeight > maxHeight && contentHeight > 0) {
            maxHeight.toFloat() / contentHeight.toFloat()
        } else 1f
        val scaledHeight = (contentHeight * scale).roundToInt().coerceAtMost(maxHeight)
        val x = ((width - (width * scale).roundToInt()) / 2).coerceAtLeast(0)
        val y = ((maxHeight - scaledHeight) / 2).coerceAtLeast(0)
        layout(width, maxHeight) {
            placeables.forEach { placeable ->
                placeable.placeWithLayer(x, y) {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                }
            }
        }
    }
}

@Composable
private fun ReportFlipCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(28.dp),
    front: @Composable BoxScope.() -> Unit,
    back: @Composable BoxScope.() -> Unit,
) {
    var flipped by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (flipped) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 250f),
        label = "report-flip-$shape",
    )
    Box(
        modifier
            .clip(shape)
            .clickable(role = Role.Button) { flipped = !flipped }
            .semantics { contentDescription = if (flipped) "点击翻回封面" else "点击翻转卡片" }
            .graphicsLayer {
                rotationY = rotation
                cameraDistance = 14f * density
            },
        contentAlignment = Alignment.Center,
    ) {
        if (rotation <= 90f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center, content = front)
        } else {
            Box(
                Modifier.fillMaxSize().graphicsLayer { rotationY = 180f },
                contentAlignment = Alignment.Center,
                content = back,
            )
        }
    }
}

private fun reportRevealFraction(progress: Float, from: Float): Float {
    val start = from.coerceIn(0f, 0.85f)
    return ((progress - start) / (1f - start)).coerceIn(0f, 1f)
}

/**
 * 全屏引导页式听歌报告：全屏渐变光斑背景、横向分页、每页独立入场动效、底部页点与下一页按钮。
 * 内容全部来自当前周期的 [snapshot] 与 [mbti]，不构造额外假数据；没有对应数据的页面会自动跳过。
 */
@Composable
internal fun ListeningReportExperience(
    show: Boolean,
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
    onDismiss: () -> Unit,
) {
    if (!show) return
    val visibleState = remember { mutableStateOf(false) }
    SideEffect { visibleState.value = true }
    DialogLayout(
        visible = visibleState,
        enableWindowDim = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableAutoLargeScreen = false,
        renderInRootScaffold = true,
    ) {
        ListeningReportContent(
            snapshot = snapshot,
            mbti = mbti,
            onDismiss = onDismiss,
        )
    }
}

/**
 * 报告独立路由页：由统计页入口按钮通过一镜展开打开，
 * 种子数据随点击帧传入，避免转场首帧还在聚合导致空白；进程状态重建时兜底重新聚合。
 */
@Composable
internal fun ListeningReportRoutePage(
    seed: ReportSeed?,
    period: ArchivePeriod,
    model: AuraViewModel,
    onDismiss: () -> Unit,
) {
    var localSeed by remember(period) {
        mutableStateOf(seed?.takeIf { it.period == period })
    }
    val profileRev = model.app.listeningProfileStore.revision
    val neteaseRev = model.app.neteaseListenStore.revision
    val historyRev = model.history.revision
    val userId = model.account?.userId ?: 0L
    val localSongs = model.songs
    LaunchedEffect(period, profileRev, neteaseRev, historyRev, localSongs.size, userId) {
        if (localSeed != null) return@LaunchedEffect
        val snapshot = withContext(Dispatchers.IO) {
            ListeningProfileAggregator.aggregate(
                profileRecords = model.app.listeningProfileStore.allRecords(),
                neteaseRecords = model.app.neteaseListenStore.allForUser(userId),
                localSongs = localSongs,
                history = model.history,
                period = period,
                sources = ListeningSource.ALL_SET,
                topSongsLimit = 3,
                topAlbumsLimit = 2,
                topArtistsLimit = 6,
                topPlaylistsLimit = 2,
                allTimeLabel = tr("sidebar_date_all_time", "全部记录"),
            )
        }
        localSeed = ReportSeed(
            snapshot = snapshot,
            mbti = snapshot.takeIf { !it.isEmpty }?.let(ListeningMbtiAnalyzer::analyze),
            period = period,
        )
    }
    val data = localSeed
    if (data == null) {
        Box(
            Modifier.fillMaxSize().background(Color(0xFF0B0A1C)),
            contentAlignment = Alignment.Center,
        ) {
            Text("正在整理听歌记录…", color = Color.White.copy(alpha = 0.72f), fontSize = 13.sp)
        }
    } else {
        ListeningReportContent(
            snapshot = data.snapshot,
            mbti = data.mbti,
            onDismiss = onDismiss,
            handleSystemBack = false,
            immediateClose = true,
            skipEntrance = true,
        )
    }
}

@Composable
private fun ListeningReportContent(
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
    onDismiss: () -> Unit,
    handleSystemBack: Boolean = true,
    immediateClose: Boolean = false,
    skipEntrance: Boolean = false,
) {
    val pages = remember(snapshot, mbti) { buildListeningReportPages(snapshot, mbti) }
    if (pages.isEmpty()) return
    val period = snapshot.period
    val style = remember(period) { reportVisualStyle(period) }
    val copy = remember(snapshot) { statsPosterCopy(snapshot) }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentImmediateClose by rememberUpdatedState(immediateClose)
    val entrance = remember { Animatable(if (skipEntrance) 1f else 0f) }
    var closing by remember { mutableStateOf(false) }

    fun finishReport() {
        if (closing) return
        closing = true
        if (currentImmediateClose) {
            currentOnDismiss()
            return
        }
        scope.launch {
            entrance.animateTo(0f, tween(230, easing = FastOutSlowInEasing))
            currentOnDismiss()
        }
    }

    LaunchedEffect(Unit) {
        if (skipEntrance) return@LaunchedEffect
        val spec = when (style.tone) {
            ReportPeriodTone.WEEKLY -> tween<Float>(420, easing = FastOutSlowInEasing)
            ReportPeriodTone.MONTHLY -> tween<Float>(520, easing = FastOutSlowInEasing)
            ReportPeriodTone.YEARLY -> tween<Float>(640, easing = FastOutSlowInEasing)
        }
        entrance.animateTo(1f, spec)
    }
    if (handleSystemBack) BackHandler(enabled = true) { finishReport() }

    val currentKind = pages[pagerState.currentPage.coerceIn(pages.indices)]
    val targetPalette = reportPalette(currentKind, period)
    val topColor by animateColorAsState(targetPalette.top, tween(620), label = "report-bg-top")
    val midColor by animateColorAsState(targetPalette.mid, tween(620), label = "report-bg-mid")
    val bottomColor by animateColorAsState(targetPalette.bottom, tween(620), label = "report-bg-bottom")
    val accentA by animateColorAsState(targetPalette.accentA, tween(620), label = "report-accent-a")
    val accentB by animateColorAsState(targetPalette.accentB, tween(620), label = "report-accent-b")
    val accentC by animateColorAsState(targetPalette.accentC, tween(620), label = "report-accent-c")

    CompositionLocalProvider(LocalReportVisualStyle provides style) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF080A18))
                .graphicsLayer {
                    val value = entrance.value
                    alpha = value
                    when (style.tone) {
                        ReportPeriodTone.WEEKLY -> {
                            scaleX = 0.96f + 0.04f * value
                            scaleY = 0.96f + 0.04f * value
                            translationY = (1f - value) * 18f * density
                        }
                        ReportPeriodTone.MONTHLY -> {
                            scaleX = 0.90f + 0.10f * value
                            scaleY = 0.90f + 0.10f * value
                            rotationZ = (1f - value) * -1.6f
                        }
                        ReportPeriodTone.YEARLY -> {
                            scaleX = 0.84f + 0.16f * value
                            scaleY = 0.84f + 0.16f * value
                        }
                    }
                },
        ) {
            ReportBackdrop(
                topColor = topColor,
                midColor = midColor,
                bottomColor = bottomColor,
                accentA = accentA,
                accentB = accentB,
                accentC = accentC,
                tone = style.tone,
            )

            Column(Modifier.fillMaxSize()) {
                ReportHeader(
                    title = reportHeaderTitle(snapshot),
                    subtitle = reportHeaderSubtitle(snapshot),
                    modifier = Modifier.statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                    onClose = { finishReport() },
                )

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    beyondViewportPageCount = 1,
                    pageSpacing = 0.dp,
                    key = { index -> pages[index] },
                ) { pageIndex ->
                    val kind = pages[pageIndex]
                    val active = pagerState.settledPage == pageIndex
                    val pageReveal = remember(pageIndex) { Animatable(0f) }
                    LaunchedEffect(active, pageIndex) {
                        if (active) {
                            pageReveal.snapTo(0f)
                            pageReveal.animateTo(1f, tween(780, easing = FastOutSlowInEasing))
                        } else {
                            pageReveal.snapTo(0f)
                        }
                    }
                    val palette = reportPalette(kind, period)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val offset = (pagerState.currentPage - pageIndex) + pagerState.currentPageOffsetFraction
                                val away = abs(offset).coerceIn(0f, 1f)
                                val reveal = pageReveal.value
                                val settle = (1f - away)
                                when (style.tone) {
                                    ReportPeriodTone.WEEKLY -> {
                                        val scale = 0.93f + 0.07f * settle
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = (1f - away * 0.45f) * (0.78f + 0.22f * reveal)
                                        translationX = -offset * 58f
                                        translationY = (1f - reveal) * 14f * density
                                    }
                                    ReportPeriodTone.MONTHLY -> {
                                        val scale = 0.94f + 0.06f * settle
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = (1f - away * 0.5f) * (0.72f + 0.28f * reveal)
                                        translationX = -offset * 26f
                                        translationY = away * 40f * density
                                        rotationZ = offset * 2.2f + (1f - reveal) * -1.2f
                                    }
                                    ReportPeriodTone.YEARLY -> {
                                        val scale = 0.86f + 0.14f * settle
                                        scaleX = scale
                                        scaleY = scale
                                        alpha = (1f - away * 0.58f) * (0.65f + 0.35f * reveal)
                                        translationX = -offset * 18f
                                    }
                                }
                            },
                    ) {
                        // 章节大号页码水印：放在内容下层，增强编辑感。
                        Text(
                            text = (pageIndex + 1).toString().padStart(2, '0'),
                            color = Color.White.copy(alpha = if (style.tone == ReportPeriodTone.YEARLY) 0.075f else 0.06f),
                            fontSize = 128.sp,
                            lineHeight = 128.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-4).sp,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 2.dp, end = 10.dp),
                        )
                        ReportOneScreen(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = 24.dp, vertical = 4.dp),
                        ) {
                            when (kind) {
                                ListeningReportPageKind.OPENING -> ReportOpeningPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.DURATION -> ReportDurationPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.TOP_SONG -> ReportTopSongPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.TOP_ARTIST -> ReportTopArtistPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.COLLECTION -> ReportCollectionPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.RHYTHM -> ReportRhythmPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.MBTI -> ReportMbtiPage(
                                    mbti = mbti,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                )
                                ListeningReportPageKind.CLOSING -> ReportClosingPage(
                                    snapshot = snapshot,
                                    copy = copy,
                                    palette = palette,
                                    progress = { pageReveal.value },
                                    active = active,
                                    onReplay = { scope.launch { pagerState.animateScrollToPage(0) } },
                                    onFinish = { finishReport() },
                                )
                            }
                        }
                    }
                }

                ReportBottomBar(
                    pageCount = pages.size,
                    currentPage = pagerState.currentPage,
                    modifier = Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 10.dp),
                    onSelectPage = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
                    onNext = {
                        val next = pagerState.currentPage + 1
                        if (next < pages.size) scope.launch { pagerState.animateScrollToPage(next) } else finishReport()
                    },
                    onFinish = { finishReport() },
                )
            }
        }
    }
}

@Composable
private fun ReportBackdrop(
    topColor: Color,
    midColor: Color,
    bottomColor: Color,
    accentA: Color,
    accentB: Color,
    accentC: Color,
    tone: ReportPeriodTone = ReportPeriodTone.YEARLY,
) {
    Canvas(Modifier.fillMaxSize()) {
        val width = size.width
        val height = size.height
        drawRect(Brush.verticalGradient(listOf(topColor, midColor, bottomColor)))
        // 大面积柔光色团，随页面切换平滑变色。
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accentA.copy(alpha = 0.52f), accentA.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(width * 0.12f, height * 0.17f),
                radius = width * 0.82f,
            ),
            radius = width * 0.82f,
            center = Offset(width * 0.12f, height * 0.17f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accentB.copy(alpha = 0.46f), accentB.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(width * 0.94f, height * 0.34f),
                radius = width * 0.72f,
            ),
            radius = width * 0.72f,
            center = Offset(width * 0.94f, height * 0.34f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                listOf(accentC.copy(alpha = 0.36f), accentC.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(width * 0.50f, height * 0.86f),
                radius = width * 0.86f,
            ),
            radius = width * 0.86f,
            center = Offset(width * 0.50f, height * 0.86f),
        )
        when (tone) {
            ReportPeriodTone.WEEKLY -> {
                // 周报：清爽的网格与柔光气泡，节奏轻盈。
                val grid = Color.White.copy(alpha = 0.045f)
                val step = width / 6f
                repeat(6) { i ->
                    val x = step * (i + 0.5f)
                    drawLine(grid, Offset(x, 0f), Offset(x, height), strokeWidth = 1.dp.toPx())
                }
                repeat(11) { i ->
                    val y = height / 11f * (i + 0.5f)
                    drawLine(grid, Offset(0f, y), Offset(width, y), strokeWidth = 1.dp.toPx())
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accentA.copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(width * 0.88f, height * 0.68f),
                        radius = width * 0.44f,
                    ),
                    radius = width * 0.44f,
                    center = Offset(width * 0.88f, height * 0.68f),
                    style = Stroke(width = 1.4.dp.toPx()),
                )
                repeat(5) { i ->
                    drawCircle(
                        color = Color.White.copy(alpha = 0.10f - i * 0.014f),
                        radius = width * (0.045f + i * 0.028f),
                        center = Offset(width * 0.15f, height * 0.80f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
            }
            ReportPeriodTone.MONTHLY -> {
                // 月报：杂志式大圆弧与斜向排版线，暖调编辑感。
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = width * 0.62f,
                    center = Offset(width * 0.98f, height * 0.16f),
                    style = Stroke(width = 18.dp.toPx()),
                )
                drawCircle(
                    color = accentA.copy(alpha = 0.20f),
                    radius = width * 0.34f,
                    center = Offset(width * 0.04f, height * 0.76f),
                    style = Stroke(width = 1.dp.toPx()),
                )
                repeat(7) { i ->
                    val y = height * (0.12f + i * 0.13f)
                    drawLine(
                        color = Color.White.copy(alpha = 0.035f),
                        start = Offset(0f, y),
                        end = Offset(width, y - width * 0.16f),
                        strokeWidth = 1.dp.toPx(),
                    )
                }
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(accentA.copy(alpha = 0.34f), Color.Transparent),
                        center = Offset(width * 0.86f, height * 0.72f),
                        radius = width * 0.42f,
                    ),
                    radius = width * 0.42f,
                    center = Offset(width * 0.86f, height * 0.72f),
                )
            }
            ReportPeriodTone.YEARLY -> {
                // 年报：星轨与纵向聚光，强化年度仪式感。
                drawCircle(
                    color = Color.White.copy(alpha = 0.075f),
                    radius = width * 0.58f,
                    center = Offset(width * 1.02f, height * 0.20f),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawCircle(
                    color = accentA.copy(alpha = 0.22f),
                    radius = width * 0.76f,
                    center = Offset(width * 1.02f, height * 0.20f),
                    style = Stroke(width = 1.2.dp.toPx()),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.05f),
                    radius = width * 0.50f,
                    center = Offset(width * 0.02f, height * 0.82f),
                    style = Stroke(width = 1.dp.toPx()),
                )
                drawRect(
                    Brush.verticalGradient(
                        0f to accentA.copy(alpha = 0.10f),
                        0.40f to Color.Transparent,
                        1f to Color.Transparent,
                    ),
                )
                val stars = listOf(
                    0.12f to 0.13f, 0.23f to 0.25f, 0.84f to 0.11f, 0.71f to 0.18f,
                    0.92f to 0.40f, 0.08f to 0.52f, 0.20f to 0.71f, 0.86f to 0.66f,
                    0.74f to 0.86f, 0.34f to 0.90f, 0.56f to 0.08f, 0.45f to 0.74f,
                )
                val starPx = 1.4.dp.toPx()
                stars.forEachIndexed { index, (fx, fy) ->
                    val radius = if (index % 3 == 0) starPx * 1.35f else starPx
                    drawCircle(
                        color = Color.White.copy(alpha = if (index % 2 == 0) 0.16f else 0.09f),
                        radius = radius,
                        center = Offset(width * fx, height * fy),
                    )
                }
            }
        }
        // 顶部与底部轻微压暗，保证白色标题、页点在光斑上依然清晰。
        drawRect(
            Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.22f),
                0.22f to Color.Transparent,
                0.78f to Color.Transparent,
                1f to Color.Black.copy(alpha = 0.30f),
            ),
        )
    }
}

@Composable
private fun ReportHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClose: () -> Unit,
) {
    val style = LocalReportVisualStyle.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.72f)))
                Spacer(Modifier.width(7.dp))
                Text(
                    text = subtitle.uppercase(),
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 9.5.sp,
                    letterSpacing = 1.3.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(7.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.13f))
                        .border(0.7.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        style.badge,
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 8.sp,
                        letterSpacing = 1.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = title,
                color = Color.White,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.13f))
                .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                .clickable(role = Role.Button, onClick = onClose)
                .semantics { contentDescription = "关闭听歌报告" },
            contentAlignment = Alignment.Center,
        ) {
            Text("✕", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ReportBottomBar(
    pageCount: Int,
    currentPage: Int,
    modifier: Modifier = Modifier,
    onSelectPage: (Int) -> Unit,
    onNext: () -> Unit,
    onFinish: () -> Unit,
) {
    Box(modifier.fillMaxWidth().height(46.dp), contentAlignment = Alignment.Center) {
        Text(
            "${currentPage + 1} / $pageCount",
            color = Color.White.copy(alpha = 0.54f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 0.6.sp,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.align(Alignment.Center),
        ) {
            repeat(pageCount) { index ->
                val active = index == currentPage
                val dotWidth by animateDpAsState(if (active) 22.dp else 6.dp, tween(260), label = "report-dot-width")
                val dotColor by animateColorAsState(
                    if (active) Color.White else Color.White.copy(alpha = 0.34f),
                    tween(220),
                    label = "report-dot-color",
                )
                Box(
                    Modifier
                        .height(24.dp)
                        .width(dotWidth + 8.dp)
                        .clickable(role = Role.Button) { onSelectPage(index) }
                        .semantics { contentDescription = "第 ${index + 1} 页" },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .height(6.dp)
                            .width(dotWidth)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .size(40.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.15f))
                .border(0.8.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                .clickable(role = Role.Button) {
                    if (currentPage >= pageCount - 1) onFinish() else onNext()
                }
                .semantics { contentDescription = if (currentPage >= pageCount - 1) "完成并关闭报告" else "下一页" },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (currentPage >= pageCount - 1) "✓" else "›",
                color = Color.White,
                fontSize = if (currentPage >= pageCount - 1) 16.sp else 25.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.offset(y = if (currentPage >= pageCount - 1) 0.dp else (-2).dp),
            )
        }
    }
}

/**
 * 单元素的延迟入场：透明度 + 上移 + 可选起始缩放，全部读取同一个页面进度并在绘制阶段生效。
 */
@Composable
private fun ReportReveal(
    progress: () -> Float,
    from: Float = 0f,
    modifier: Modifier = Modifier,
    scaleFrom: Float = 1f,
    contentAlignment: Alignment = Alignment.Center,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val offsetPx = with(density) { 22.dp.toPx() }
    Box(
        modifier.graphicsLayer {
            val fraction = reportRevealFraction(progress(), from)
            alpha = fraction
            translationY = (1f - fraction) * offsetPx
            val scale = scaleFrom + (1f - scaleFrom) * fraction
            scaleX = scale
            scaleY = scale
        },
        contentAlignment = contentAlignment,
        content = content,
    )
}

@Composable
private fun reportCountText(target: Int, active: Boolean, durationMillis: Int = 1050): String {
    val value = remember { Animatable(0f) }
    LaunchedEffect(active, target) {
        if (!active || target <= 0) {
            value.snapTo(0f)
            return@LaunchedEffect
        }
        value.snapTo(0f)
        value.animateTo(target.toFloat(), tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return formatReportNumber(value.value.toLong().coerceIn(0L, target.toLong().coerceAtLeast(0L)))
}

@Composable
private fun reportCountLong(target: Long, active: Boolean, durationMillis: Int = 1200): Long {
    val value = remember { Animatable(0f) }
    LaunchedEffect(active, target) {
        if (!active || target <= 0L) {
            value.snapTo(0f)
            return@LaunchedEffect
        }
        value.snapTo(0f)
        value.animateTo(target.toFloat(), tween(durationMillis, easing = FastOutSlowInEasing))
    }
    return value.value.toLong().coerceIn(0L, target.coerceAtLeast(0L))
}

@Composable
private fun ReportKicker(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.11f))
            .border(0.8.dp, Color.White.copy(alpha = 0.17f), CircleShape)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            color = Color.White.copy(alpha = 0.84f),
            fontSize = 10.sp,
            letterSpacing = 1.1.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Modifier.reportGlassPanel(
    shape: Shape = RoundedCornerShape(24.dp),
): Modifier {
    val style = LocalReportVisualStyle.current
    val topAlpha = style.panelBorderAlpha
    return this
        .clip(shape)
        .background(
            Brush.verticalGradient(
                0f to Color.White.copy(alpha = if (style.tone == ReportPeriodTone.YEARLY) 0.18f else 0.15f),
                0.55f to Color.White.copy(alpha = 0.095f),
                1f to Color.White.copy(alpha = 0.06f),
            ),
            shape,
        )
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = topAlpha),
                0.45f to Color.White.copy(alpha = topAlpha * 0.52f),
                1f to Color.White.copy(alpha = topAlpha * 0.28f),
            ),
            shape = shape,
        )
}

@Composable
private fun ReportDivider(alpha: Float = 0.12f) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(0.8.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.White.copy(alpha = alpha), Color.Transparent),
                ),
            ),
    )
}

@Composable
private fun ReportOpeningPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    val topSong = snapshot.topSongs.firstOrNull()
    val activeTime = remember(snapshot) { statsActiveTimeLabel(snapshot).takeIf { it != "—" } ?: "音乐日常" }
    val cover = topSong?.song?.artwork.orEmpty().ifBlank { snapshot.topArtists.firstOrNull()?.artwork.orEmpty() }
    val playCount = reportCountText(topSong?.playCount ?: snapshot.totalPlayCount, active, durationMillis = 1050)
    val subtitle = listOfNotNull(
        topSong?.song?.artist?.takeIf { it.isNotBlank() },
        topSong?.song?.album?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { "左右滑动，翻开你的${copy.badge}音乐故事" }
    val style = LocalReportVisualStyle.current
    val editorial = style.editorial
    val columnAlign = if (editorial) Alignment.Start else Alignment.CenterHorizontally
    val textAlign = if (editorial) TextAlign.Start else TextAlign.Center
    val titleSize = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 50.sp
        ReportPeriodTone.MONTHLY -> 54.sp
        ReportPeriodTone.YEARLY -> 58.sp
    }
    val coverSize = 196.dp * style.coverScale
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = columnAlign,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker(copy.kicker, palette.accentA)
        }
        Spacer(Modifier.height(16.dp))
        ReportReveal(progress, 0.08f, Modifier.fillMaxWidth(), scaleFrom = 0.90f) {
            Column(horizontalAlignment = columnAlign, modifier = Modifier.fillMaxWidth()) {
                Text(
                    activeTime,
                    color = Color.White,
                    fontSize = titleSize,
                    lineHeight = (titleSize.value * 1.1f).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1).sp,
                    textAlign = textAlign,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    copy.subline,
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    if (style.tone == ReportPeriodTone.WEEKLY) "这一周，把时间交给喜欢的旋律"
                    else if (style.tone == ReportPeriodTone.MONTHLY) "这一整个月，音乐陪你写完章节"
                    else "把最多的时间，交给喜欢的旋律",
                    color = Color.White.copy(alpha = 0.54f),
                    fontSize = 11.5.sp,
                    letterSpacing = 0.4.sp,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        ReportReveal(progress, 0.20f, Modifier.size(coverSize + 10.dp), scaleFrom = 0.78f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(palette.accentA.copy(alpha = 0.54f), palette.accentB.copy(alpha = 0.20f), Color.Transparent),
                            center = center,
                            radius = size.minDimension / 2f,
                        ),
                        radius = size.minDimension / 2f,
                        center = center,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.16f),
                        radius = size.minDimension * 0.47f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.07f),
                        radius = size.minDimension * 0.38f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawArc(
                        color = palette.accentB.copy(alpha = 0.78f),
                        startAngle = -55f,
                        sweepAngle = 118f,
                        useCenter = false,
                        topLeft = Offset(size.width * 0.025f, size.height * 0.025f),
                        size = Size(size.width * 0.95f, size.height * 0.95f),
                        style = Stroke(width = 2.2.dp.toPx()),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.88f),
                        radius = 3.2.dp.toPx(),
                        center = Offset(size.width * 0.865f, size.height * 0.235f),
                    )
                }
                Box(
                    Modifier
                        .size(coverSize * 0.75f)
                        .shadow(22.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.6.dp, Color.White.copy(alpha = 0.36f), CircleShape),
                ) {
                    ReportArtwork(
                        artwork = cover,
                        fallbackText = topSong?.song?.title ?: "♪",
                        modifier = Modifier.fillMaxSize(),
                        circular = true,
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        ReportReveal(progress, 0.36f, Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(RoundedCornerShape(22.dp))
                    .padding(horizontal = 15.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    if (topSong != null) copy.topSongLabel else "你的音乐故事",
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    topSong?.song?.title ?: "从第一首歌开始",
                    color = Color.White,
                    fontSize = 18.sp,
                    lineHeight = 23.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (topSong != null) {
                    Spacer(Modifier.height(10.dp))
                    ReportDivider(alpha = 0.14f)
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("$playCount 次播放", color = Color.White.copy(alpha = 0.80f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("  ·  ", color = Color.White.copy(alpha = 0.36f), fontSize = 11.sp)
                        Text(formatStatsShortDuration(snapshot.totalDurationSec), color = Color.White.copy(alpha = 0.68f), fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        ReportReveal(progress, 0.48f, Modifier.fillMaxWidth()) {
            Text(
                "左右滑动 · 继续翻阅",
                color = Color.White.copy(alpha = 0.48f),
                fontSize = 10.5.sp,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ReportWaveform(
    progress: () -> Float,
    palette: ReportPalette,
    from: Float,
) {
    val bars = remember {
        listOf(
            0.36f, 0.58f, 0.84f, 0.46f, 0.70f, 0.34f, 0.62f, 0.92f,
            0.52f, 0.78f, 0.40f, 0.66f, 0.96f, 0.56f, 0.80f, 0.44f,
            0.72f, 0.36f, 0.88f, 0.50f, 0.64f, 0.30f, 0.54f, 0.76f,
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(32.dp)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEachIndexed { index, fraction ->
            Box(
                Modifier
                    .padding(horizontal = 1.7.dp)
                    .width(3.6.dp)
                    .height(32.dp)
                    .graphicsLayer {
                        val local = reportRevealFraction(progress(), from + index * 0.016f)
                        scaleY = (fraction * local).coerceAtLeast(0.05f)
                        transformOrigin = TransformOrigin(0.5f, 1f)
                    }
                    .clip(CircleShape)
                    .background(
                        if (index % 6 == 3) palette.accentB.copy(alpha = 0.92f)
                        else Color.White.copy(alpha = 0.34f),
                    ),
            )
        }
    }
}

@Composable
private fun ReportDurationPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    val style = LocalReportVisualStyle.current
    val minutes = remember(snapshot) { reportMinutes(snapshot) }
    val animatedMinutes = reportCountLong(minutes, active, durationMillis = 1300)
    val minutesText = remember(animatedMinutes) { formatReportNumber(animatedMinutes) }
    val minuteFontSize = remember(minutesText.length, style.tone) {
        val base = when (style.tone) {
            ReportPeriodTone.WEEKLY -> 72
            ReportPeriodTone.MONTHLY -> 78
            ReportPeriodTone.YEARLY -> 88
        }
        when {
            minutesText.length <= 3 -> base.sp
            minutesText.length == 4 -> (base - 10).sp
            minutesText.length == 5 -> (base - 20).sp
            minutesText.length == 6 -> (base - 30).sp
            else -> (base - 38).sp
        }
    }
    val playCount = reportCountText(snapshot.totalPlayCount, active)
    val trackCount = reportCountText(snapshot.uniqueTrackCount, active, durationMillis = 950)
    val listeningDays = reportCountText(reportListeningDays(snapshot), active, durationMillis = 1150)

    Column(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("TIME WITH MUSIC · ${copy.badge}", palette.accentA)
        }
        Spacer(Modifier.height(14.dp))
        ReportReveal(progress, 0.10f, scaleFrom = 0.86f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.Center) {
                    Text(
                        minutesText,
                        color = Color.White,
                        fontSize = minuteFontSize,
                        lineHeight = (minuteFontSize.value * 1.04f).sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1.5).sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.padding(bottom = 10.dp)) {
                        Text("分钟", color = Color.White, fontSize = 20.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold)
                        Text("与音乐相伴", color = Color.White.copy(alpha = 0.74f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
                Spacer(Modifier.height(12.dp))
                ReportWaveform(progress, palette, from = 0.18f)
                Spacer(Modifier.height(10.dp))
                Text(
                    "${copy.badge}的旋律，一共陪伴你",
                    color = Color.White.copy(alpha = 0.66f),
                    fontSize = 12.5.sp,
                    letterSpacing = 0.4.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        ReportReveal(progress, 0.34f, Modifier.fillMaxWidth()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(RoundedCornerShape(style.cardRadius))
                    .padding(vertical = 18.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReportNumberStat(playCount, "播放次数", Modifier.weight(1f))
                ReportStatDivider()
                ReportNumberStat(trackCount, "歌曲数", Modifier.weight(1f))
                ReportStatDivider()
                ReportNumberStat(listeningDays, "听歌天数", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(18.dp))
        ReportReveal(progress, 0.48f) {
            Text(
                "每一次播放，都在${copy.badge}留下声音",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.sp,
                letterSpacing = 0.4.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun ReportNumberStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Black, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.64f), fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ReportStatDivider() {
    Box(Modifier.width(1.dp).height(32.dp).background(Color.White.copy(alpha = 0.16f)))
}

@Composable
private fun ReportTopSongPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    val topSong = snapshot.topSongs.firstOrNull()
    val second = snapshot.topSongs.getOrNull(1)
    val third = snapshot.topSongs.getOrNull(2)
    val playCount = reportCountText(topSong?.playCount ?: 0, active, durationMillis = 1150)
    val subtitle = listOfNotNull(
        topSong?.song?.artist?.takeIf { it.isNotBlank() },
        topSong?.song?.album?.takeIf { it.isNotBlank() },
    ).joinToString(" · ").ifBlank { " " }
    val style = LocalReportVisualStyle.current
    val cardShape = RoundedCornerShape(style.cardRadius)
    val spread = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 42.dp
        ReportPeriodTone.MONTHLY -> 60.dp
        ReportPeriodTone.YEARLY -> 48.dp
    }
    val tiltSize = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 180.dp
        ReportPeriodTone.MONTHLY -> 170.dp
        ReportPeriodTone.YEARLY -> 188.dp
    }
    val leftRotation = when (style.tone) {
        ReportPeriodTone.WEEKLY -> -6f
        ReportPeriodTone.MONTHLY -> -12f
        ReportPeriodTone.YEARLY -> -8f
    }
    val rightRotation = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 6f
        ReportPeriodTone.MONTHLY -> 10f
        ReportPeriodTone.YEARLY -> 8f
    }
    val heroSize = 204.dp * style.coverScale

    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("TOP SONG · ${copy.badge}", palette.accentA)
        }
        Spacer(Modifier.height(8.dp))
        ReportReveal(progress, 0.06f) {
            Text(
                "点击封面翻面 · 把偏爱留给这一首",
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 12.5.sp,
                letterSpacing = 0.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(264.dp), contentAlignment = Alignment.Center) {
            ReportTiltedCover(
                artwork = third?.song?.artwork.orEmpty(),
                fallbackText = third?.song?.title ?: "♪",
                rotation = leftRotation,
                offsetX = -spread,
                offsetY = 12.dp,
                coverSize = tiltSize,
                progress = progress,
                from = 0.10f,
                fallbackColor = palette.accentB,
            )
            ReportTiltedCover(
                artwork = second?.song?.artwork.orEmpty(),
                fallbackText = second?.song?.title ?: "♪",
                rotation = rightRotation,
                offsetX = spread,
                offsetY = 14.dp,
                coverSize = tiltSize,
                progress = progress,
                from = 0.16f,
                fallbackColor = palette.accentA,
            )
            ReportReveal(progress, 0.24f, Modifier.size(heroSize), scaleFrom = 0.80f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .shadow(20.dp, cardShape)
                        .background(Color.White.copy(alpha = 0.14f), cardShape)
                        .border(1.2.dp, Color.White.copy(alpha = 0.34f), cardShape),
                ) {
                    ReportFlipCard(
                        modifier = Modifier.fillMaxSize(),
                        shape = cardShape,
                        front = {
                            ReportArtwork(
                                artwork = topSong?.song?.artwork.orEmpty(),
                                fallbackText = topSong?.song?.title ?: "♪",
                                modifier = Modifier.fillMaxSize(),
                                circular = false,
                            )
                        },
                        back = {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(palette.accentA.copy(alpha = 0.82f), palette.accentB.copy(alpha = 0.76f), Color(0xFF1B1434)),
                                        ),
                                    )
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    "MY NO.1",
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 9.5.sp,
                                    letterSpacing = 1.8.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    topSong?.song?.title ?: "暂无记录",
                                    color = Color.White,
                                    fontSize = 19.sp,
                                    lineHeight = 25.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    topSong?.song?.artist.orEmpty().ifBlank { " " },
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.5.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "$playCount 次播放",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "点击翻回封面",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        ReportReveal(progress, 0.38f, Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(RoundedCornerShape(24.dp))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    copy.topSongLabel,
                    color = Color.White.copy(alpha = 0.56f),
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    topSong?.song?.title ?: "暂无记录",
                    color = Color.White,
                    fontSize = 22.sp,
                    lineHeight = 27.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    subtitle,
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 11.5.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                ReportDivider(alpha = 0.14f)
                Spacer(Modifier.height(9.dp))
                ReportReveal(progress, 0.52f, scaleFrom = 0.88f) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            playCount,
                            color = Color.White,
                            fontSize = 36.sp,
                            lineHeight = 39.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "次播放",
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(bottom = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportTiltedCover(
    artwork: String,
    fallbackText: String,
    rotation: Float,
    offsetX: androidx.compose.ui.unit.Dp,
    offsetY: androidx.compose.ui.unit.Dp,
    coverSize: androidx.compose.ui.unit.Dp,
    progress: () -> Float,
    from: Float,
    fallbackColor: Color,
) {
    val shape = RoundedCornerShape(26.dp)
    Box(
        Modifier
            .offset(x = offsetX, y = offsetY)
            .size(coverSize)
            .graphicsLayer {
                val fraction = reportRevealFraction(progress(), from)
                alpha = fraction * 0.92f
                rotationZ = rotation * fraction
                val scale = 0.78f + 0.22f * fraction
                scaleX = scale
                scaleY = scale
            }
            .shadow(12.dp, shape)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(fallbackColor.copy(alpha = 0.92f), Color(0xFF2A1A45).copy(alpha = 0.94f)),
                ),
            )
            .border(1.dp, Color.White.copy(alpha = 0.20f), shape),
    ) {
        if (artwork.isNotBlank()) {
            ReportArtwork(
                artwork = artwork,
                fallbackText = fallbackText,
                modifier = Modifier.fillMaxSize(),
                circular = false,
            )
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(Color.White.copy(alpha = 0.14f), radius = size.minDimension * 0.30f, center = center)
                drawCircle(
                    color = Color.White.copy(alpha = 0.16f),
                    radius = size.minDimension * 0.42f,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun ReportTopArtistPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    val artists = snapshot.topArtists
    val topArtist = artists.firstOrNull()
    val playCount = reportCountText(topArtist?.playCount ?: 0, active, durationMillis = 1100)
    val style = LocalReportVisualStyle.current
    val cardShape = RoundedCornerShape(style.cardRadius)
    val avatarSize = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 150.dp
        ReportPeriodTone.MONTHLY -> 168.dp
        ReportPeriodTone.YEARLY -> 160.dp
    }
    val haloSize = avatarSize + 56.dp
    var expanded by remember { mutableStateOf(false) }
    val allRest = artists.drop(1)
    val rest = allRest.take(if (expanded) 5 else 2)

    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("TOP ARTIST · ${copy.badge}", palette.accentA)
        }
        Spacer(Modifier.height(8.dp))
        ReportReveal(progress, 0.06f) {
            Text(
                "点击头像翻面 · 把最多的播放留给 TA",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 12.5.sp,
                letterSpacing = 0.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(8.dp))
        ReportReveal(progress, 0.12f, Modifier.size(haloSize), scaleFrom = 0.76f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(palette.accentA.copy(alpha = 0.50f), palette.accentB.copy(alpha = 0.18f), Color.Transparent),
                            center = center,
                            radius = size.minDimension / 2f,
                        ),
                        radius = size.minDimension / 2f,
                        center = center,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.15f),
                        radius = size.minDimension * 0.47f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawArc(
                        color = palette.accentA.copy(alpha = 0.85f),
                        startAngle = 200f,
                        sweepAngle = 122f,
                        useCenter = false,
                        topLeft = Offset(size.width * 0.03f, size.height * 0.03f),
                        size = Size(size.width * 0.94f, size.height * 0.94f),
                        style = Stroke(width = 2.2.dp.toPx()),
                    )
                    drawArc(
                        color = Color.White.copy(alpha = 0.46f),
                        startAngle = 15f,
                        sweepAngle = 48f,
                        useCenter = false,
                        topLeft = Offset(size.width * 0.03f, size.height * 0.03f),
                        size = Size(size.width * 0.94f, size.height * 0.94f),
                        style = Stroke(width = 2.2.dp.toPx()),
                    )
                }
                Box(
                    Modifier
                        .size(avatarSize + 4.dp)
                        .shadow(18.dp, CircleShape)
                        .background(Color.White.copy(alpha = 0.16f), CircleShape)
                        .border(1.6.dp, Color.White.copy(alpha = 0.36f), CircleShape),
                ) {
                    ReportFlipCard(
                        modifier = Modifier.fillMaxSize(),
                        shape = CircleShape,
                        front = {
                            ReportArtwork(
                                artwork = topArtist?.artwork.orEmpty(),
                                fallbackText = topArtist?.name ?: "♪",
                                modifier = Modifier.fillMaxSize(),
                                circular = true,
                            )
                        },
                        back = {
                            Column(
                                Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            listOf(palette.accentA.copy(alpha = 0.78f), palette.accentB.copy(alpha = 0.68f), Color(0xFF1B1434)),
                                        ),
                                    )
                                    .padding(16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Text(
                                    "NO.1 ARTIST",
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 8.sp,
                                    letterSpacing = 1.2.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    topArtist?.name ?: "暂无记录",
                                    color = Color.White,
                                    fontSize = 16.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "点击翻回头像",
                                    color = Color.White.copy(alpha = 0.56f),
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        ReportReveal(progress, 0.28f, Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(cardShape)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    copy.topArtistLabel,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    topArtist?.name ?: "暂无记录",
                    color = Color.White,
                    fontSize = 23.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        playCount,
                        color = Color.White,
                        fontSize = 28.sp,
                        lineHeight = 31.sp,
                        fontWeight = FontWeight.Black,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "次播放 · ${formatStatsShortDuration(topArtist?.durationSec ?: 0L)}",
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
            }
        }
        if (allRest.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            ReportReveal(progress, 0.44f, Modifier.fillMaxWidth()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .reportGlassPanel(cardShape)
                        .animateContentSize()
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                ) {
                    rest.forEachIndexed { index, artist ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.10f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${index + 2}",
                                    color = Color.White.copy(alpha = 0.70f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Spacer(Modifier.width(9.dp))
                            ReportArtwork(
                                artwork = artist.artwork,
                                fallbackText = artist.name,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.14f))
                                    .border(0.8.dp, Color.White.copy(alpha = 0.20f), CircleShape),
                                circular = true,
                                requestPx = 512,
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                artist.name,
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${formatReportNumber(artist.playCount.toLong())} 次",
                                color = Color.White.copy(alpha = 0.64f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        ReportDivider(alpha = 0.10f)
                    }
                    if (allRest.size > 2) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) { expanded = !expanded }
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (expanded) "收起歌手列表" else "展开更多歌手（${allRest.size - 2}）",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportCollectionPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    val playlist = snapshot.topPlaylists.firstOrNull()
    val album = snapshot.topAlbums.firstOrNull()
    val mainTitle = playlist?.title ?: album?.title ?: "暂无记录"
    val mainArtwork = playlist?.artwork?.takeIf { it.isNotBlank() } ?: album?.artwork.orEmpty()
    val mainSubtitle = playlist?.representativeSong?.let { "${it.title} · ${it.artist}" }
        ?: album?.let { "${it.artist} · ${it.title}" }
        ?: ""
    val mainPlayCount = playlist?.playCount ?: album?.playCount ?: 0
    val mainDuration = playlist?.durationSec ?: album?.durationSec ?: 0L
    val animatedCount = reportCountText(mainPlayCount, active, durationMillis = 1050)
    val mainLabel = if (playlist != null) copy.topCollectionLabel else "最常听专辑"
    val style = LocalReportVisualStyle.current
    val cardShape = RoundedCornerShape(style.cardRadius)
    val coverSize = 208.dp * style.coverScale
    val tilt = when (style.tone) {
        ReportPeriodTone.WEEKLY -> -2.5f
        ReportPeriodTone.MONTHLY -> -5f
        ReportPeriodTone.YEARLY -> 0f
    }

    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("TOP COLLECTION · ${copy.badge}", palette.accentA)
        }
        Spacer(Modifier.height(8.dp))
        ReportReveal(progress, 0.06f) {
            Text(
                "点击封面翻面 · 总有一份陪伴被你循环很久",
                color = Color.White.copy(alpha = 0.74f),
                fontSize = 12.5.sp,
                letterSpacing = 0.5.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Spacer(Modifier.height(12.dp))
        ReportReveal(progress, 0.12f, Modifier.size(coverSize), scaleFrom = 0.80f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val fraction = reportRevealFraction(progress(), 0.12f)
                        rotationZ = tilt * (1f - fraction)
                    }
                    .shadow(18.dp, cardShape)
                    .background(
                        Brush.linearGradient(
                            listOf(palette.accentA.copy(alpha = 0.68f), palette.accentB.copy(alpha = 0.62f), Color(0xFF1D1838)),
                        ),
                        cardShape,
                    )
                    .border(1.2.dp, Color.White.copy(alpha = 0.32f), cardShape),
            ) {
                ReportFlipCard(
                    modifier = Modifier.fillMaxSize(),
                    shape = cardShape,
                    front = {
                        ReportArtwork(
                            artwork = mainArtwork,
                            fallbackText = mainTitle,
                            modifier = Modifier.fillMaxSize(),
                            circular = false,
                        )
                    },
                    back = {
                        Column(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.linearGradient(
                                        listOf(palette.accentA.copy(alpha = 0.80f), palette.accentB.copy(alpha = 0.72f), Color(0xFF17122F)),
                                    ),
                                )
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                mainLabel,
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 9.sp,
                                letterSpacing = 1.4.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                mainTitle,
                                color = Color.White,
                                fontSize = 20.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (mainSubtitle.isNotBlank()) {
                                Spacer(Modifier.height(7.dp))
                                Text(
                                    mainSubtitle,
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "播放 $animatedCount 次 · ${formatStatsShortDuration(mainDuration)}",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "点击翻回封面",
                                color = Color.White.copy(alpha = 0.56f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        ReportReveal(progress, 0.30f, Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(cardShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    mainLabel,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.5.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    mainTitle,
                    color = Color.White,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mainSubtitle.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        mainSubtitle,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.5.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(10.dp))
                ReportDivider(alpha = 0.14f)
                Spacer(Modifier.height(9.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "播放 $animatedCount 次",
                        color = Color.White.copy(alpha = 0.86f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("  ·  ", color = Color.White.copy(alpha = 0.36f), fontSize = 12.sp)
                    Text(
                        formatStatsShortDuration(mainDuration),
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        val albumSecondary = if (playlist != null) album else null
        if (albumSecondary != null) {
            Spacer(Modifier.height(12.dp))
            ReportReveal(progress, 0.46f, Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .reportGlassPanel(cardShape)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ReportArtwork(
                        artwork = albumSecondary.artwork,
                        fallbackText = albumSecondary.title,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .border(0.8.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(12.dp)),
                        circular = false,
                        requestPx = 512,
                    )
                    Spacer(Modifier.width(11.dp))
                    Column(Modifier.weight(1f)) {
                        Text("最常听专辑", color = Color.White.copy(alpha = 0.54f), fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.6.sp)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            albumSecondary.title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        "${formatReportNumber(albumSecondary.playCount.toLong())} 次",
                        color = Color.White.copy(alpha = 0.66f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReportRhythmPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    val style = LocalReportVisualStyle.current
    val cardShape = RoundedCornerShape(style.cardRadius)
    val cellHeight = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 14.dp
        ReportPeriodTone.MONTHLY -> 16.dp
        ReportPeriodTone.YEARLY -> 17.dp
    }
    val cells = remember(snapshot) { reportHeatmapCells(snapshot) }
    val activeTime = remember(snapshot) { statsActiveTimeLabel(snapshot).takeIf { it != "—" } ?: "每一天" }
    val activeEnglish = remember(snapshot) { statsActiveTimeEnglish(snapshot).ifBlank { "YOUR LISTENING RHYTHM" } }
    val weekdays = listOf("一", "二", "三", "四", "五", "六", "日")
    val peakWeekday = snapshot.peakWeekday
    val days = reportListeningDays(snapshot)

    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("LISTENING RHYTHM · ${copy.badge}", palette.accentA)
        }
        Spacer(Modifier.height(14.dp))
        ReportReveal(progress, 0.10f, scaleFrom = 0.88f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    activeTime,
                    color = Color.White,
                    fontSize = 42.sp,
                    lineHeight = 48.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-0.8).sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    activeEnglish,
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.5.sp,
                    letterSpacing = 1.8.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "${copy.badge}的活跃时刻",
                    color = Color.White.copy(alpha = 0.68f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        Spacer(Modifier.height(20.dp))
        ReportReveal(progress, 0.24f, Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(cardShape)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "最近 30 天",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "有 $days 天与音乐相伴",
                        color = Color.White.copy(alpha = 0.64f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    cells.chunked(10).forEachIndexed { rowIndex, row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEachIndexed { columnIndex, level ->
                                val index = rowIndex * 10 + columnIndex
                                val color = when (level) {
                                    0 -> Color.White.copy(alpha = 0.12f)
                                    1 -> palette.accentA.copy(alpha = 0.46f)
                                    2 -> palette.accentA.copy(alpha = 0.68f)
                                    3 -> palette.accentB.copy(alpha = 0.86f)
                                    else -> Color.White.copy(alpha = 0.94f)
                                }
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .height(cellHeight)
                                        .graphicsLayer {
                                            val fraction = reportRevealFraction(progress(), 0.24f + index * 0.012f)
                                            alpha = fraction
                                            val scale = 0.55f + 0.45f * fraction
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(color),
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                ReportDivider(alpha = 0.10f)
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("少", color = Color.White.copy(alpha = 0.48f), fontSize = 9.5.sp)
                    Spacer(Modifier.width(6.dp))
                    listOf(
                        Color.White.copy(alpha = 0.12f),
                        palette.accentA.copy(alpha = 0.46f),
                        palette.accentA.copy(alpha = 0.68f),
                        palette.accentB.copy(alpha = 0.90f),
                        Color.White.copy(alpha = 0.94f),
                    ).forEach { swatch ->
                        Box(Modifier.padding(horizontal = 2.dp).size(9.dp).clip(RoundedCornerShape(2.5.dp)).background(swatch))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("多", color = Color.White.copy(alpha = 0.48f), fontSize = 9.5.sp)
                    Spacer(Modifier.weight(1f))
                    Text("每天听歌活跃度", color = Color.White.copy(alpha = 0.44f), fontSize = 9.5.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
        Spacer(Modifier.height(18.dp))
        ReportReveal(progress, 0.42f, Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                weekdays.forEachIndexed { index, day ->
                    val isPeak = peakWeekday == index + 1
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (isPeak) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.07f),
                            )
                            .border(
                                0.9.dp,
                                if (isPeak) Color.White.copy(alpha = 0.38f) else Color.White.copy(alpha = 0.10f),
                                RoundedCornerShape(14.dp),
                            )
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            day,
                            color = if (isPeak) Color.White else Color.White.copy(alpha = 0.58f),
                            fontSize = 14.sp,
                            fontWeight = if (isPeak) FontWeight.Black else FontWeight.Medium,
                        )
                        Spacer(Modifier.height(3.dp))
                        Box(
                            Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isPeak) palette.accentB else Color.White.copy(alpha = 0.18f),
                                ),
                        )
                    }
                }
            }
        }
        val peakDay = peakWeekday
        if (peakDay != null && peakDay in 1..7) {
            Spacer(Modifier.height(10.dp))
            ReportReveal(progress, 0.50f) {
                Text(
                    "最常在 周${weekdays[peakDay - 1]} 听歌",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun ReportMbtiPage(
    mbti: ListeningMbtiResult?,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
) {
    if (mbti == null) return
    val style = LocalReportVisualStyle.current
    val cardShape = RoundedCornerShape(style.cardRadius)
    var expanded by remember { mutableStateOf(false) }
    val typeSize = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 64.sp
        ReportPeriodTone.MONTHLY -> 74.sp
        ReportPeriodTone.YEARLY -> 70.sp
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("MUSIC PERSONA · ${style.badge}", palette.accentA)
        }
        Spacer(Modifier.height(12.dp))
        ReportReveal(progress, 0.08f, scaleFrom = 0.84f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    mbti.type,
                    color = Color.White,
                    fontSize = typeSize,
                    lineHeight = (typeSize.value * 1.06f).sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(palette.accentA.copy(alpha = 0.22f))
                        .border(0.9.dp, palette.accentA.copy(alpha = 0.46f), CircleShape)
                        .padding(horizontal = 15.dp, vertical = 6.dp),
                ) {
                    Text(
                        mbti.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    mbti.tagline,
                    color = Color.White.copy(alpha = 0.82f),
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        ReportReveal(progress, 0.24f, Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .reportGlassPanel(cardShape)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                mbti.axes.forEachIndexed { index, axis ->
                    val from = 0.28f + index * 0.045f
                    val fractionA = (axis.percentA / 100f).coerceIn(0.04f, 0.96f)
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                axis.labelA,
                                color = if (axis.percentA >= 50) Color.White else Color.White.copy(alpha = 0.54f),
                                fontSize = 11.sp,
                                fontWeight = if (axis.percentA >= 50) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                "${axis.percentA}%",
                                color = Color.White.copy(alpha = 0.76f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                axis.labelB,
                                color = if (axis.percentA < 50) Color.White else Color.White.copy(alpha = 0.54f),
                                fontSize = 11.sp,
                                fontWeight = if (axis.percentA < 50) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Spacer(Modifier.height(7.dp))
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(fractionA)
                                    .height(7.dp)
                                    .graphicsLayer {
                                        transformOrigin = TransformOrigin(0f, 0.5f)
                                        scaleX = reportRevealFraction(progress(), from)
                                    }
                                    .clip(CircleShape)
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(palette.accentA.copy(alpha = 0.96f), palette.accentB.copy(alpha = 0.96f)),
                                        ),
                                    ),
                            )
                        }
                    }
                }
            }
        }
        if (mbti.keywords.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            ReportReveal(progress, 0.48f, Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    mbti.keywords.take(3).forEach { keyword ->
                        Text(
                            keyword,
                            color = Color.White.copy(alpha = 0.94f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(palette.accentA.copy(alpha = 0.18f))
                                .border(0.8.dp, palette.accentA.copy(alpha = 0.34f), CircleShape)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
        val analysisLines = mbti.analysis.filter { it.isNotBlank() }
        if (analysisLines.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            ReportReveal(progress, 0.56f, Modifier.fillMaxWidth()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .reportGlassPanel(cardShape)
                        .animateContentSize()
                        .clickable(role = Role.Button) { expanded = !expanded }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Box(
                        Modifier
                            .width(2.5.dp)
                            .height(26.dp)
                            .clip(CircleShape)
                            .background(palette.accentA.copy(alpha = 0.86f)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (expanded) analysisLines.take(3).joinToString("\n") else analysisLines.first(),
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            maxLines = if (expanded) 6 else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (analysisLines.size > 1) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                if (expanded) "收起解析" else "点击展开完整解析",
                                color = palette.accentA.copy(alpha = 0.92f),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportClosingPage(
    snapshot: ListeningArchiveSnapshot,
    copy: StatsPosterCopy,
    palette: ReportPalette,
    progress: () -> Float,
    active: Boolean,
    onReplay: () -> Unit,
    onFinish: () -> Unit,
) {
    val topSong = snapshot.topSongs.firstOrNull()
    val durationText = remember(snapshot) { formatStatsShortDuration(snapshot.totalDurationSec) }
    val playCount = reportCountText(snapshot.totalPlayCount, active, durationMillis = 950)
    val style = LocalReportVisualStyle.current
    val cardShape = RoundedCornerShape(style.cardRadius)
    val headlineSize = when (style.tone) {
        ReportPeriodTone.WEEKLY -> 28.sp
        ReportPeriodTone.MONTHLY -> 33.sp
        ReportPeriodTone.YEARLY -> 31.sp
    }
    Column(
        Modifier.fillMaxWidth().padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ReportReveal(progress, 0f) {
            ReportKicker("TO BE CONTINUED · ${style.badge}", palette.accentA)
        }
        Spacer(Modifier.height(14.dp))
        ReportReveal(progress, 0.10f, scaleFrom = 0.86f) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (style.tone == ReportPeriodTone.MONTHLY) "这一章的音乐故事\n先写到这里"
                    else if (style.tone == ReportPeriodTone.WEEKLY) "本周的音乐故事\n先写到这里"
                    else "这一段音乐故事\n先写到这里",
                    color = Color.White,
                    fontSize = headlineSize,
                    lineHeight = (headlineSize.value * 1.26f).sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    copy.subline,
                    color = Color.White.copy(alpha = 0.72f),
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        ReportReveal(progress, 0.26f, Modifier.size(132.dp), scaleFrom = 0.78f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(palette.accentA.copy(alpha = 0.40f), palette.accentC.copy(alpha = 0.16f), Color.Transparent),
                            center = center,
                            radius = size.minDimension / 2f,
                        ),
                        radius = size.minDimension / 2f,
                        center = center,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.20f),
                        radius = size.minDimension * 0.45f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                ReportArtwork(
                    artwork = topSong?.song?.artwork.orEmpty(),
                    fallbackText = topSong?.song?.title ?: "♪",
                    modifier = Modifier.size(104.dp).clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.16f))
                        .border(1.2.dp, Color.White.copy(alpha = 0.32f), CircleShape),
                    circular = true,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
        ReportReveal(progress, 0.40f, Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth()
                    .reportGlassPanel(cardShape)
                    .padding(vertical = 15.dp, horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ReportSummaryStat(durationText, "听歌时长", Modifier.weight(1f))
                ReportStatDivider()
                ReportSummaryStat("$playCount 次", "播放次数", Modifier.weight(1f))
                ReportStatDivider()
                ReportSummaryStat("${snapshot.uniqueTrackCount} 首", "歌曲数量", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(24.dp))
        ReportReveal(progress, 0.54f, Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.26f), CircleShape)
                        .clickable(role = Role.Button, onClick = onReplay),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("再看一遍", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .clickable(role = Role.Button, onClick = onFinish),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("返回听歌统计", color = Color(0xFF241238), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ReportSummaryStat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            value,
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.Black,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White.copy(alpha = 0.62f), fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ReportArtwork(
    artwork: String,
    fallbackText: String,
    modifier: Modifier = Modifier,
    circular: Boolean,
    requestPx: Int = 1024,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        if (artwork.isNotBlank()) {
            val highRes = remember(artwork, requestPx) { highResArtworkUrl(artwork, requestPx) }
            Artwork(
                highRes,
                Modifier.fillMaxSize(),
                circular = circular,
                adaptIrregular = false,
                deferInSeamlessLite = false,
                fadeInOnLoad = true,
                requestSizePx = requestPx,
                placeholderColor = Color.White.copy(alpha = 0.08f),
            )
        } else {
            val letter = fallbackText.trim().take(1).ifBlank { "♪" }
            Canvas(Modifier.matchParentSize()) {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.08f)),
                    ),
                )
            }
            Text(
                letter,
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 28.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}
