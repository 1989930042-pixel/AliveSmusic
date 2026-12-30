// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.ArchiveArtistStat
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ArchivePlaylistStat
import btm.m.auraplayer.data.ArchiveSongStat
import btm.m.auraplayer.data.ListenTimeSlot
import btm.m.auraplayer.data.ListeningArchiveSnapshot
import btm.m.auraplayer.data.ListeningMbtiAnalyzer
import btm.m.auraplayer.data.ListeningMbtiResult
import btm.m.auraplayer.data.ListeningProfileAggregator
import btm.m.auraplayer.data.highResArtworkUrl
import btm.m.auraplayer.data.ListeningSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val statsPeriods = listOf(ArchivePeriod.WEEK, ArchivePeriod.MONTH, ArchivePeriod.YEAR)

internal fun statsPeriodLabel(period: ArchivePeriod): String = when (period) {
    ArchivePeriod.WEEK -> "本周"
    ArchivePeriod.MONTH -> "本月"
    ArchivePeriod.YEAR -> "年度"
    ArchivePeriod.DAY -> "今日"
    ArchivePeriod.ALL -> "全部"
}

internal fun statsPeriodLongLabel(period: ArchivePeriod): String = when (period) {
    ArchivePeriod.WEEK -> "本周"
    ArchivePeriod.MONTH -> "本月"
    ArchivePeriod.YEAR -> "年度"
    ArchivePeriod.DAY -> "今日"
    ArchivePeriod.ALL -> "全部"
}

internal fun formatStatsShortDuration(totalSeconds: Long): String {
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

internal fun statsTimeSlotLabel(slot: ListenTimeSlot): String = when (slot) {
    ListenTimeSlot.MORNING -> "清晨"
    ListenTimeSlot.AFTERNOON -> "午后"
    ListenTimeSlot.EVENING -> "夜晚"
    ListenTimeSlot.LATE_NIGHT -> "深夜"
    ListenTimeSlot.NONE -> "—"
}

/** 大数字与单位拆开，让首屏主指标有更强的版式层级。 */
internal fun durationFigure(totalSeconds: Long): Pair<String, String> {
    val totalMinutes = totalSeconds / 60L
    return when {
        totalMinutes >= 60L -> "${totalMinutes / 60L}".let { it to buildString { append("小时 "); append(totalMinutes % 60L); append(" 分") } }
        else -> totalMinutes.toString() to "分钟"
    }
}

/** 周期主题色：年度暖桃橙、月度冰蓝、本周紫靛；海报纸质背景也复用同一套周期语义。 */
internal data class StatsPagePalette(
    val accentA: Color,
    val accentB: Color,
    val cardStart: Color,
    val cardMid: Color,
    val cardEnd: Color,
)

internal fun statsPagePalette(period: ArchivePeriod): StatsPagePalette = when (period) {
    ArchivePeriod.YEAR -> StatsPagePalette(
        accentA = Color(0xFFFFD38A),
        accentB = Color(0xFFFFAF9B),
        cardStart = Color(0xFFFFB36B),
        cardMid = Color(0xFFF07162),
        cardEnd = Color(0xFFB93E6D),
    )
    ArchivePeriod.MONTH -> StatsPagePalette(
        accentA = Color(0xFFA9F0FF),
        accentB = Color(0xFF95B8FF),
        cardStart = Color(0xFF8FE1FF),
        cardMid = Color(0xFF4C9FE6),
        cardEnd = Color(0xFF3E5BC8),
    )
    ArchivePeriod.WEEK -> StatsPagePalette(
        accentA = Color(0xFFD7C7FF),
        accentB = Color(0xFFFFB3DD),
        cardStart = Color(0xFFB49AFF),
        cardMid = Color(0xFF7E66E8),
        cardEnd = Color(0xFF4746B5),
    )
    ArchivePeriod.DAY -> StatsPagePalette(
        accentA = Color(0xFFBCE7FF),
        accentB = Color(0xFFC9C4FF),
        cardStart = Color(0xFF7FC8F5),
        cardMid = Color(0xFF5A7FE0),
        cardEnd = Color(0xFF4A46B4),
    )
    ArchivePeriod.ALL -> StatsPagePalette(
        accentA = Color(0xFFD5CEFF),
        accentB = Color(0xFFFFC8D8),
        cardStart = Color(0xFF8C87E8),
        cardMid = Color(0xFF6A5BC4),
        cardEnd = Color(0xFF40357F),
    )
}

@Composable
internal fun ListeningStatsPage(
    model: AuraViewModel,
    padding: PaddingValues,
    posterRequest: Int = 0,
    onPosterRequestConsumed: () -> Unit = {},
    onOpenReport: ((ListeningArchiveSnapshot, ListeningMbtiResult?, ArchivePeriod) -> Unit)? = null,
) {
    val context = LocalContext.current
    val settings = model.settings.value
    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val backdrop = LocalToolbarBackdrop.current

    var selectedPeriod by remember { mutableStateOf(ArchivePeriod.WEEK) }
    var snapshot by remember { mutableStateOf<ListeningArchiveSnapshot?>(null) }
    var posterOpen by remember { mutableStateOf(false) }
    var reportOpen by remember { mutableStateOf(false) }
    var pendingPoster by remember { mutableStateOf(false) }

    val profileRev = model.app.listeningProfileStore.revision
    val neteaseRev = model.app.neteaseListenStore.revision
    val historyRev = model.history.revision
    val userId = model.account?.userId ?: 0L
    val localSongs = model.songs

    LaunchedEffect(selectedPeriod, profileRev, neteaseRev, historyRev, localSongs.size, userId) {
        // 切换周期时先清掉旧周期快照，避免页面配色/文案与旧数据短暂错配，也防止海报误导出上一周期。
        if (snapshot?.period != selectedPeriod) snapshot = null
        snapshot = withContext(Dispatchers.IO) {
            ListeningProfileAggregator.aggregate(
                profileRecords = model.app.listeningProfileStore.allRecords(),
                neteaseRecords = model.app.neteaseListenStore.allForUser(userId),
                localSongs = localSongs,
                history = model.history,
                period = selectedPeriod,
                sources = ListeningSource.ALL_SET,
                topSongsLimit = 3,
                topAlbumsLimit = 2,
                topArtistsLimit = 6,
                topPlaylistsLimit = 2,
                allTimeLabel = tr("sidebar_date_all_time", "全部记录"),
            )
        }
    }

    val mbti = remember(snapshot) {
        snapshot?.takeIf { !it.isEmpty }?.let { ListeningMbtiAnalyzer.analyze(it) }
    }

    LaunchedEffect(posterRequest) {
        if (posterRequest > 0) {
            pendingPoster = true
            onPosterRequestConsumed()
        }
    }
    LaunchedEffect(pendingPoster, snapshot, selectedPeriod) {
        if (!pendingPoster) return@LaunchedEffect
        val data = snapshot ?: return@LaunchedEffect
        if (data.period != selectedPeriod) return@LaunchedEffect
        pendingPoster = false
        if (data.isEmpty) {
            Toast.makeText(context, "当前周期还没有听歌记录，先去听几首歌吧", Toast.LENGTH_SHORT).show()
        } else {
            posterOpen = true
        }
    }

    val avatarUri = settings.localAvatarPath.ifBlank { model.account?.avatar.orEmpty() }
    val displayName = settings.localUserName.ifBlank { model.account?.nickname.orEmpty() }.ifBlank { "AliveSmusic 用户" }
    val palette = statsPagePalette(selectedPeriod)

    Box(Modifier.fillMaxSize()) {
        // 周期主题光晕铺底：年度暖橙、月度冰蓝、本周紫靛，整页只保留这一层淡色氛围。
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(340.dp)
                .background(
                    Brush.verticalGradient(
                        0f to palette.cardMid.copy(alpha = if (isDark) 0.20f else 0.12f),
                        0.55f to palette.cardEnd.copy(alpha = if (isDark) 0.10f else 0.05f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        WheelLazyColumn(
            modifier = pageContentModifier(),
            contentPadding = auraDetailContentPadding(padding, bottom = 32),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "period") {
                StatsPeriodBar(
                    selected = selectedPeriod,
                    onSelect = { selectedPeriod = it },
                )
            }

            val data = snapshot
            if (data == null) {
                item(key = "loading") {
                    StatsCard {
                        Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("正在整理听歌记录…", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
                        }
                    }
                }
                return@WheelLazyColumn
            }

            if (data.isEmpty) {
                item(key = "empty") {
                    StatsCard {
                        Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("这个周期还没有听歌记录", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text("播放几首歌后再回来看看", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                        }
                    }
                }
                return@WheelLazyColumn
            }

            item(key = "persona_hero") {
                StatsPersonaHeroCard(
                    snapshot = data,
                    mbti = mbti,
                    period = selectedPeriod,
                    palette = palette,
                    onPlaySong = { index ->
                        val songs = data.topSongs.map { it.song }
                        if (index in songs.indices) model.playFromListTap(songs, index)
                    },
                    onPlayArtist = { artist -> model.playFromListTap(listOf(artist.representativeSong), 0) },
                    onOpenReport = {
                        val openReport = onOpenReport
                        if (openReport != null) openReport(data, mbti, selectedPeriod) else reportOpen = true
                    },
                )
            }

            // 歌手、歌单/节律与 MBTI 等详细内容统一收进全屏引导页式报告，统计页只保留周期摘要与常听单曲。
            item(key = "songs") {
                StatsTopSongsCard(
                    snapshot = data,
                    period = selectedPeriod,
                    onPlay = { index ->
                        val songs = data.topSongs.take(3).map { it.song }
                        if (index in songs.indices) model.playFromListTap(songs, index)
                    },
                )
            }
        }
    }

    val reportData = snapshot
    if (reportData != null && reportOpen) {
        ListeningReportExperience(
            show = reportOpen,
            snapshot = reportData,
            mbti = mbti,
            onDismiss = { reportOpen = false },
        )
    }

    if (posterOpen) {
        val data = snapshot
        if (data != null) {
            ListeningPosterSheet(
                show = posterOpen,
                snapshot = data,
                config = settings.homeSidebar,
                cloudDisabled = settings.cloudDisabled,
                mbti = mbti,
                avatarUri = avatarUri,
                rawDisplayName = displayName,
                backdrop = backdrop,
                onDismiss = { posterOpen = false },
            )
        }
    }
}

/**
 * 与其他页面一致的玻璃卡片：统一走全局玻璃层级 token 与 22.5dp 圆角。
 * 直接使用标准 Box/Column 而非自定义 Layout 卡片，保证双栏等高布局的 IntrinsicSize 测量可用。
 */
@Composable
private fun StatsCard(
    modifier: Modifier = Modifier,
    fillHeight: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(AuraRadius.Card)
    Box(
        modifier
            .fillMaxWidth()
            .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
            .clip(shape)
            .background(auraGlassFill(AuraGlassLevel.Card), shape),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .then(if (fillHeight) Modifier.fillMaxHeight() else Modifier)
                .padding(horizontal = AuraSpacing.CardPaddingH, vertical = AuraSpacing.CardPaddingV),
            content = content,
        )
    }
}

@Composable
private fun StatsPeriodBar(
    selected: ArchivePeriod,
    onSelect: (ArchivePeriod) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    // 40dp 外胶囊 + 3dp 内边距 → 34dp/17dp 内胶囊，内外圆角同心，和我的页音源切换一致。
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(auraGlassFill(AuraGlassLevel.Subtle))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        statsPeriods.forEach { period ->
            val active = period == selected
            val activePalette = remember(period) { statsPagePalette(period) }
            val bg = if (active) Brush.horizontalGradient(listOf(activePalette.cardStart, activePalette.cardEnd)) else null
            val fg by animateColorAsState(
                if (active) Color.White else colors.onSurfaceVariantSummary,
                animationSpec = tween(220), label = "stats-period-fg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .then(if (bg != null) Modifier.background(bg) else Modifier)
                    .clickable { onSelect(period) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    statsPeriodLabel(period),
                    color = fg,
                    fontSize = 13.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun StatsPersonaHeroCard(
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
    period: ArchivePeriod,
    palette: StatsPagePalette,
    onPlaySong: (Int) -> Unit,
    onPlayArtist: (ArchiveArtistStat) -> Unit,
    onOpenReport: () -> Unit,
) {
    val copy = remember(snapshot) { statsPosterCopy(snapshot) }
    val white = Color.White
    val shape = RoundedCornerShape(AuraRadius.Sheet)
    val reportSeamlessTrigger = rememberSeamlessTrigger(cornerRadius = AuraRadius.Sheet)
    val (figure, unit) = remember(snapshot.totalDurationSec) { durationFigure(snapshot.totalDurationSec) }
    val topSong = snapshot.topSongs.firstOrNull()
    val topArtist = snapshot.topArtists.firstOrNull()
    val activeTime = remember(snapshot) { statsActiveTimeLabel(snapshot) }
    val activeEnglish = remember(snapshot) { statsActiveTimeEnglish(snapshot) }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(palette.cardStart, palette.cardMid, palette.cardEnd))),
    ) {
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(listOf(palette.accentA.copy(alpha = 0.34f), Color.Transparent), center = Offset(size.width * 0.12f, size.height * 0.08f), radius = size.width * 0.68f),
                radius = size.width * 0.68f,
                center = Offset(size.width * 0.12f, size.height * 0.08f),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.24f), Color.Transparent), center = Offset(size.width * 0.94f, size.height * 0.78f), radius = size.width * 0.62f),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.94f, size.height * 0.78f),
            )
            drawArc(
                color = white.copy(alpha = 0.13f),
                startAngle = 198f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(size.width * 0.52f, -size.height * 0.16f),
                size = Size(size.width * 0.92f, size.width * 0.92f),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${copy.badge}音乐人格",
                    color = white.copy(alpha = 0.88f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clip(CircleShape).background(white.copy(alpha = 0.16f)).padding(horizontal = 9.dp, vertical = 4.dp),
                )
                Spacer(Modifier.weight(1f))
                Text(
                    snapshot.dateLabel.ifBlank { statsPeriodLongLabel(period) },
                    color = white.copy(alpha = 0.62f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "MY MUSIC PERSONA",
                        color = white.copy(alpha = 0.68f),
                        fontSize = 9.sp,
                        letterSpacing = 1.8.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    if (mbti != null) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                mbti.type,
                                color = white,
                                fontSize = 43.sp,
                                lineHeight = 44.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 0.5.sp,
                            )
                            Text(
                                "· ${mbti.title}",
                                color = white,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 4.dp, bottom = 5.dp).weight(1f, fill = false),
                            )
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            mbti.tagline,
                            color = white.copy(alpha = 0.84f),
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${copy.badge}听歌",
                            color = white,
                            fontSize = 28.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "$activeTime · 全音源聚合",
                            color = white.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                StatsVinylDisc(
                    modifier = Modifier.size(96.dp),
                    discColor = Color(0xFF11111B),
                    grooveColor = white.copy(alpha = 0.15f),
                    rimColor = white.copy(alpha = 0.28f),
                ) {
                    val cover = topSong?.song?.artwork?.takeIf { it.isNotBlank() }
                        ?: topArtist?.artwork?.takeIf { it.isNotBlank() }
                    if (cover != null) {
                        Artwork(
                            highResArtworkUrl(cover, 768),
                            Modifier.fillMaxSize(),
                            circular = true,
                            deferInSeamlessLite = false,
                            fadeInOnLoad = true,
                            requestSizePx = 768,
                            placeholderColor = Color.White.copy(alpha = 0.08f),
                        )
                    } else {
                        Text(
                            (topSong?.song?.title ?: topArtist?.name ?: "♪").take(1),
                            color = white,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
            }

            if (mbti != null) {
                Spacer(Modifier.height(11.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    mbti.axes.take(3).forEach { axis ->
                        Text(
                            "${axis.dominantPercent}% ${axis.dominantLabel}",
                            color = white.copy(alpha = 0.94f),
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(white.copy(alpha = 0.15f))
                                .border(0.7.dp, white.copy(alpha = 0.16f), CircleShape)
                                .padding(horizontal = 5.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(white.copy(alpha = 0.12f))
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroMetric("听歌时长", "$figure $unit", Modifier.weight(1f))
                    HeroMetric("播放次数", "${snapshot.totalPlayCount} 次", Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HeroMetric("歌曲数量", "${snapshot.uniqueTrackCount} 首", Modifier.weight(1f))
                    HeroMetric(copy.activeLabel, activeTime, Modifier.weight(1f))
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HeroPick(
                    label = copy.topSongLabel,
                    title = topSong?.song?.title ?: "暂无记录",
                    subtitle = topSong?.song?.artist.orEmpty(),
                    artwork = topSong?.song?.artwork.orEmpty(),
                    onClick = { if (topSong != null) onPlaySong(0) },
                    modifier = Modifier.weight(1f),
                )
                HeroPick(
                    label = copy.topArtistLabel,
                    title = topArtist?.name ?: "暂无记录",
                    subtitle = topArtist?.let { "${it.playCount} 次播放" }.orEmpty(),
                    artwork = topArtist?.artwork.orEmpty(),
                    onClick = { if (topArtist != null) onPlayArtist(topArtist) },
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    copy.activeLabel,
                    color = white.copy(alpha = 0.62f),
                    fontSize = 9.5.sp,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    activeTime,
                    color = white,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                if (activeEnglish.isNotBlank()) {
                    Text(
                        activeEnglish,
                        color = white.copy(alpha = 0.60f),
                        fontSize = 8.5.sp,
                        letterSpacing = 0.8.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .then(reportSeamlessTrigger?.modifier ?: Modifier)
                    .background(white.copy(alpha = 0.18f))
                    .border(0.8.dp, white.copy(alpha = 0.24f), CircleShape)
                    .clickable { reportSeamlessTrigger.runClick(onOpenReport) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "查看${copy.title}",
                    color = white,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "进入报告 →",
                    color = white.copy(alpha = 0.74f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val white = Color.White
    Column(modifier) {
        Text(label, color = white.copy(alpha = 0.62f), fontSize = 9.sp, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(value, color = white, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HeroPick(
    label: String,
    title: String,
    subtitle: String,
    artwork: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val white = Color.White
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(white.copy(alpha = 0.11f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(label, color = white.copy(alpha = 0.64f), fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(5.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatsArtworkBox(artwork, 34.dp, 10.dp, fallbackText = title.take(1))
            Column(Modifier.padding(start = 7.dp).weight(1f)) {
                Text(title, color = white, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                // 即使副标题为空也保留一行占位，左右两张 HeroPick 卡片高度保持一致。
                Text(subtitle.ifBlank { " " }, color = white.copy(alpha = 0.62f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun StatsArtworkBox(
    artwork: String,
    size: androidx.compose.ui.unit.Dp,
    radius: androidx.compose.ui.unit.Dp,
    fallbackText: String,
    modifier: Modifier = Modifier,
) {
    val white = Color.White
    Box(
        modifier.size(size).clip(RoundedCornerShape(radius)).background(white.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center,
    ) {
        if (artwork.isNotBlank()) {
            Artwork(
                highResArtworkUrl(artwork, 512),
                Modifier.fillMaxSize(),
                circular = false,
                adaptIrregular = false,
                deferInSeamlessLite = false,
                fadeInOnLoad = true,
                requestSizePx = 512,
                placeholderColor = white.copy(alpha = 0.12f),
            )
        } else {
            Text(fallbackText.ifBlank { "♪" }, color = white, fontSize = (size.value * 0.4f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StatsArtistOrbitCard(
    snapshot: ListeningArchiveSnapshot,
    period: ArchivePeriod,
    onPlay: (ArchiveArtistStat) -> Unit,
) {
    val white = Color.White
    val copy = remember(snapshot) { statsPosterCopy(snapshot) }
    val artists = snapshot.topArtists.take(5)
    val deepTop = Color(0xFF06132D)
    val deepMid = Color(0xFF0B2148)
    val deepEnd = Color(0xFF123F79)
    val cyan = Color(0xFF8DE8FF)
    val shape = RoundedCornerShape(26.dp)

    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(deepTop, deepMid, deepEnd))),
    ) {
        Canvas(Modifier.matchParentSize()) {
            // 星河光晕与轨道线：不引入逐帧动画，绘制成本只发生在滚动重组时。
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF2C7DFF).copy(alpha = 0.34f), Color.Transparent), center = Offset(size.width * 0.16f, size.height * 0.58f), radius = size.width * 0.58f),
                radius = size.width * 0.58f,
                center = Offset(size.width * 0.16f, size.height * 0.58f),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(Color(0xFF8C5BFF).copy(alpha = 0.24f), Color.Transparent), center = Offset(size.width * 0.78f, size.height * 0.10f), radius = size.width * 0.52f),
                radius = size.width * 0.52f,
                center = Offset(size.width * 0.78f, size.height * 0.10f),
            )
            for (index in 0 until 46) {
                val fx = ((index * 37 + 11) % 101) / 101f
                val fy = ((index * 59 + 7) % 97) / 97f
                val alpha = 0.14f + (index % 5) * 0.055f
                drawCircle(
                    color = white.copy(alpha = alpha),
                    radius = (1f + (index % 3)) * 0.75.dp.toPx(),
                    center = Offset(size.width * fx, size.height * fy),
                )
            }
            val orbitCenter = Offset(size.width * 0.14f, size.height * 0.54f)
            listOf(0.52f, 0.74f, 0.96f, 1.18f).forEachIndexed { index, scale ->
                val radius = size.width * scale * 0.52f
                drawArc(
                    color = (if (index % 2 == 0) cyan else Color(0xFFB69CFF)).copy(alpha = 0.24f - index * 0.03f),
                    startAngle = 286f,
                    sweepAngle = 118f,
                    useCenter = false,
                    topLeft = Offset(orbitCenter.x - radius, orbitCenter.y - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = (1.dp + if (index == 1) 0.6.dp else 0.dp).toPx()),
                )
            }
            // 右侧轻微暗化，保证文字可读性。
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.42f to Color(0xFF06132D).copy(alpha = 0.34f),
                    1f to Color(0xFF06132D).copy(alpha = 0.62f),
                ),
            )
        }

        Column(Modifier.fillMaxWidth().padding(horizontal = 15.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        copy.rankTitle,
                        color = white,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (period == ArchivePeriod.YEAR) "来自全年听歌时长的轨道排行" else "${snapshot.dateLabel.ifBlank { statsPeriodLongLabel(period) }} · 全音源聚合",
                        color = white.copy(alpha = 0.55f),
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    "TOP ${artists.size}",
                    color = cyan,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.clip(CircleShape).background(cyan.copy(alpha = 0.13f)).border(0.6.dp, cyan.copy(alpha = 0.24f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().height(166.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(104.dp).height(166.dp)) {
                    // 左侧沿弧线排布的前三名头像节点，与右侧榜单共用同一组歌手数据。
                    OrbitAvatar(artists.getOrNull(0), 52.dp, 44.dp, 10.dp, cyan, onClick = onPlay)
                    OrbitAvatar(artists.getOrNull(1), 40.dp, 6.dp, 56.dp, Color(0xFFB69CFF), onClick = onPlay)
                    OrbitAvatar(artists.getOrNull(2), 34.dp, 48.dp, 114.dp, Color(0xFFFFB5D9), onClick = onPlay)
                }
                Column(Modifier.weight(1f).padding(start = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    artists.forEachIndexed { index, artist ->
                        val rankColor = when (index) {
                            0 -> Color(0xFFFFD27D)
                            1 -> cyan
                            2 -> Color(0xFFD7C7FF)
                            else -> white.copy(alpha = 0.42f)
                        }
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onPlay(artist) }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                (index + 1).toString().padStart(2, '0'),
                                color = rankColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.width(22.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    artist.name,
                                    color = white,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (index == 0 && artist.representativeSong.title.isNotBlank()) {
                                    Text(
                                        artist.representativeSong.title,
                                        color = white.copy(alpha = 0.50f),
                                        fontSize = 8.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    "${artist.playCount} 次",
                                    color = white.copy(alpha = 0.86f),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    formatStatsShortDuration(artist.durationSec),
                                    color = white.copy(alpha = 0.42f),
                                    fontSize = 8.5.sp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OrbitAvatar(
    artist: ArchiveArtistStat?,
    size: androidx.compose.ui.unit.Dp,
    x: androidx.compose.ui.unit.Dp,
    y: androidx.compose.ui.unit.Dp,
    ring: Color,
    onClick: (ArchiveArtistStat) -> Unit,
) {
    if (artist == null) return
    val white = Color.White
    Box(
        Modifier
            .offset(x = x, y = y)
            .size(size)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(ring.copy(alpha = 0.78f), Color(0xFF233A70))))
            .border(1.4.dp, white.copy(alpha = 0.50f), CircleShape)
            .clickable { onClick(artist) },
        contentAlignment = Alignment.Center,
    ) {
        if (artist.artwork.isNotBlank()) {
            Artwork(
                highResArtworkUrl(artist.artwork, 512),
                Modifier.fillMaxSize(),
                circular = true,
                adaptIrregular = false,
                deferInSeamlessLite = false,
                fadeInOnLoad = true,
                requestSizePx = 512,
                placeholderColor = white.copy(alpha = 0.12f),
            )
        } else {
            Text(artist.name.take(1), color = white, fontSize = (size.value * 0.36f).sp, fontWeight = FontWeight.Black)
        }
    }
}

@Composable
private fun StatsTopSongsCard(
    snapshot: ListeningArchiveSnapshot,
    period: ArchivePeriod,
    onPlay: (Int) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val copy = remember(snapshot) { statsPosterCopy(snapshot) }
    val topSongs = snapshot.topSongs.take(3)
    StatsCard {
        AuraSectionHeader("最常听单曲") {
            Text(
                copy.badge + " TOP 3",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                letterSpacing = 0.8.sp,
                modifier = Modifier.clip(CircleShape).background(colors.primary.copy(alpha = 0.10f)).padding(horizontal = 8.dp, vertical = 3.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        topSongs.forEachIndexed { index, stat ->
            StatsSongRow(stat = stat, rank = index + 1, onClick = { onPlay(index) })
        }
    }
}

@Composable
private fun StatsSongRow(stat: ArchiveSongStat, rank: Int, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)).background(colors.surfaceContainerHigh)) {
            if (stat.song.artwork.isNotBlank()) {
                Artwork(
                    highResArtworkUrl(stat.song.artwork, 512),
                    Modifier.fillMaxSize(),
                    circular = false,
                    adaptIrregular = false,
                    deferInSeamlessLite = false,
                    fadeInOnLoad = true,
                    requestSizePx = 512,
                    placeholderColor = Color.White.copy(alpha = 0.08f),
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .clip(RoundedCornerShape(topEnd = 8.dp))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 5.dp, vertical = 1.5.dp),
            ) {
                Text(
                    rank.toString().padStart(2, '0'),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Black,
                    color = if (rank == 1) Color(0xFFFFD27D) else Color.White,
                )
            }
        }
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(stat.song.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stat.song.artist, fontSize = 10.5.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(
            "${stat.playCount} 次",
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.primary,
            modifier = Modifier.clip(CircleShape).background(colors.primary.copy(alpha = 0.09f)).padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun StatsPlaylistCard(
    snapshot: ListeningArchiveSnapshot,
    period: ArchivePeriod,
    modifier: Modifier = Modifier,
    onPlay: (ArchivePlaylistStat) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val topPlaylist = snapshot.topPlaylists.firstOrNull()
    val topAlbum = snapshot.topAlbums.firstOrNull()
    val label = when {
        topPlaylist != null -> if (period == ArchivePeriod.YEAR) "年度歌单" else "最常听歌单"
        topAlbum != null -> "最常听专辑"
        else -> "最常听歌单"
    }
    StatsCard(modifier, fillHeight = true) {
        AuraSectionHeader(label)
        Spacer(Modifier.height(10.dp))
        when {
            topPlaylist != null -> {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.28f).clip(RoundedCornerShape(16.dp)).clickable { onPlay(topPlaylist) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (topPlaylist.artwork.isNotBlank()) {
                        Artwork(
                            highResArtworkUrl(topPlaylist.artwork, 768),
                            Modifier.fillMaxSize(),
                            circular = false,
                            adaptIrregular = false,
                            deferInSeamlessLite = false,
                            fadeInOnLoad = true,
                            requestSizePx = 768,
                            placeholderColor = colors.primary.copy(alpha = 0.12f),
                        )
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(topPlaylist.title.take(1), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(0.52f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f)),
                        ),
                    )
                    Text(
                        listeningSourceShortLabel(topPlaylist.source),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.BottomEnd).padding(7.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.42f)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(9.dp))
                Text(topPlaylist.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text("${topPlaylist.playCount} 次播放 · ${formatStatsShortDuration(topPlaylist.durationSec)}", fontSize = 10.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(topPlaylist.representativeSong.title, fontSize = 10.sp, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            topAlbum != null -> {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.28f).clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (topAlbum.artwork.isNotBlank()) {
                        Artwork(
                            highResArtworkUrl(topAlbum.artwork, 768),
                            Modifier.fillMaxSize(),
                            circular = false,
                            adaptIrregular = false,
                            deferInSeamlessLite = false,
                            fadeInOnLoad = true,
                            requestSizePx = 768,
                            placeholderColor = colors.primary.copy(alpha = 0.12f),
                        )
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(topAlbum.title.take(1), fontSize = 32.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text(topAlbum.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(topAlbum.artist, fontSize = 10.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            else -> Text("暂无记录", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
        }
        if (topPlaylist != null && topAlbum != null && topAlbum.title.isNotBlank()) {
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.height(6.dp))
            Text("常听专辑 · ${topAlbum.title}", fontSize = 9.5.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatsRhythmCard(snapshot: ListeningArchiveSnapshot, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val levels = snapshot.heatmapLevels
    val peakWeekday = snapshot.peakWeekday
    val activeTime = remember(snapshot) { statsActiveTimeLabel(snapshot) }
    StatsCard(modifier, fillHeight = true) {
        AuraSectionHeader("收听节律")
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            levels.chunked(10).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { level ->
                        val alpha = when (level.coerceIn(0, 4)) {
                            0 -> 0.08f
                            1 -> 0.28f
                            2 -> 0.50f
                            3 -> 0.72f
                            else -> 0.96f
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(14.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.primary.copy(alpha = alpha)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            for (day in 1..7) {
                val active = day == peakWeekday
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) colors.primary else colors.surfaceVariant.copy(alpha = 0.46f))
                        .padding(vertical = 3.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        statsWeekdayLabel(day).takeLast(1),
                        fontSize = 9.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) colors.onPrimary else colors.onSurfaceVariantSummary,
                    )
                }
            }
        }
        // 底部高峰时刻贴近卡片下缘，与左栏歌单卡的底部专辑行对齐。
        Spacer(Modifier.weight(1f))
        Spacer(Modifier.height(10.dp))
        Text("近 30 天 · 高峰在", fontSize = 9.5.sp, color = colors.onSurfaceVariantSummary)
        Spacer(Modifier.height(2.dp))
        Text(
            activeTime,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatsMbtiDetailCard(result: ListeningMbtiResult) {
    val colors = MiuixTheme.colorScheme
    StatsCard {
        AuraSectionHeader("人格解析") {
            if (result.keywords.isNotEmpty()) {
                Text(
                    result.keywords.take(3).joinToString(" · "),
                    fontSize = 11.sp,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        val axisRows = result.axes.chunked(2)
        axisRows.forEachIndexed { rowIndex, pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { axis ->
                    val progress by animateFloatAsState(axis.dominantPercent / 100f, animationSpec = tween(480), label = "mbti-${axis.key}")
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                axis.labelA,
                                fontSize = 11.sp,
                                fontWeight = if (axis.dominant == axis.poleA) FontWeight.Bold else FontWeight.Normal,
                                color = if (axis.dominant == axis.poleA) colors.primary else colors.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                axis.labelB,
                                fontSize = 11.sp,
                                fontWeight = if (axis.dominant == axis.poleB) FontWeight.Bold else FontWeight.Normal,
                                color = if (axis.dominant == axis.poleB) colors.primary else colors.onSurfaceVariantSummary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.surfaceVariant.copy(alpha = 0.6f))) {
                            Box(
                                Modifier
                                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(colors.primary, colors.secondary))),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "${axis.dominantLabel} ${axis.dominantPercent}%",
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurfaceVariantSummary,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (rowIndex < axisRows.lastIndex) Spacer(Modifier.height(11.dp))
        }
        if (result.analysis.isNotEmpty()) Spacer(Modifier.height(8.dp))
        result.analysis.take(2).forEach { line ->
            Row(Modifier.padding(bottom = 5.dp)) {
                Text("·", fontSize = 14.sp, color = colors.primary, modifier = Modifier.width(12.dp))
                Text(line, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurface.copy(alpha = 0.86f))
            }
        }
    }
}
