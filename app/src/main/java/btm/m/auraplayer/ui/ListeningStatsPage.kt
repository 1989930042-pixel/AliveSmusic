// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import btm.m.auraplayer.data.ListeningMbtiResult
import btm.m.auraplayer.data.ListeningMbtiAnalyzer
import btm.m.auraplayer.data.ListeningProfileAggregator
import btm.m.auraplayer.data.ListeningSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.LocalDate

private val statsPeriods = listOf(ArchivePeriod.WEEK, ArchivePeriod.MONTH, ArchivePeriod.YEAR)

private fun statsPeriodLabel(period: ArchivePeriod): String = when (period) {
    ArchivePeriod.WEEK -> "本周"
    ArchivePeriod.MONTH -> "本月"
    ArchivePeriod.YEAR -> "年度"
    ArchivePeriod.DAY -> "今日"
    ArchivePeriod.ALL -> "全部"
}

private fun formatStatsDuration(totalSeconds: Long): String {
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0 -> "${hours} 小时 ${minutes} 分"
        else -> "${totalMinutes} 分钟"
    }
}

private fun formatStatsShortDuration(totalSeconds: Long): String {
    val totalMinutes = totalSeconds / 60L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun statsTimeSlotLabel(slot: ListenTimeSlot): String = when (slot) {
    ListenTimeSlot.MORNING -> "清晨"
    ListenTimeSlot.AFTERNOON -> "午后"
    ListenTimeSlot.EVENING -> "傍晚至夜晚"
    ListenTimeSlot.LATE_NIGHT -> "深夜"
    ListenTimeSlot.NONE -> "尚未形成固定时段"
}

private fun emptyStatsSnapshot(period: ArchivePeriod): ListeningArchiveSnapshot = ListeningArchiveSnapshot(
    period = period,
    sources = ListeningSource.ALL_SET,
    dateLabel = "",
    totalDurationSec = 0L,
    totalPlayCount = 0,
    uniqueTrackCount = 0,
    peakTimeSlot = ListenTimeSlot.NONE,
    heatmapLevels = List(30) { 0 },
    topSongs = emptyList(),
    topAlbums = emptyList(),
)

@Composable
internal fun ListeningStatsPage(
    model: AuraViewModel,
    padding: PaddingValues,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = model.settings.value
    val pageMargin = LocalAuraLayout.current.pageMargin
    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val backdrop = LocalToolbarBackdrop.current

    var selectedPeriod by remember { mutableStateOf(ArchivePeriod.WEEK) }
    var snapshot by remember { mutableStateOf<ListeningArchiveSnapshot?>(null) }
    var posterOpen by remember { mutableStateOf(false) }
    var exportJson by remember { mutableStateOf("") }
    var exportNotice by remember { mutableStateOf("") }

    val profileRev = model.app.listeningProfileStore.revision
    val neteaseRev = model.app.neteaseListenStore.revision
    val historyRev = model.history.revision
    val userId = model.account?.userId ?: 0L
    val localSongs = model.songs

    LaunchedEffect(selectedPeriod, profileRev, neteaseRev, historyRev, localSongs.size, userId) {
        snapshot = withContext(Dispatchers.IO) {
            ListeningProfileAggregator.aggregate(
                profileRecords = model.app.listeningProfileStore.allRecords(),
                neteaseRecords = model.app.neteaseListenStore.allForUser(userId),
                localSongs = localSongs,
                history = model.history,
                period = selectedPeriod,
                sources = ListeningSource.ALL_SET,
                topSongsLimit = 8,
                topAlbumsLimit = 5,
                topArtistsLimit = 6,
                topPlaylistsLimit = 5,
                allTimeLabel = tr("sidebar_date_all_time", "全部记录"),
            )
        }
    }

    val mbti = remember(snapshot) {
        snapshot?.takeIf { !it.isEmpty }?.let { ListeningMbtiAnalyzer.analyze(it) }
    }
    val avatarUri = settings.localAvatarPath.ifBlank { model.account?.avatar.orEmpty() }
    val displayName = settings.localUserName.ifBlank { model.account?.nickname.orEmpty() }.ifBlank { "AliveSmusic 用户" }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(exportJson.toByteArray(Charsets.UTF_8))
                    } ?: error("no output stream")
                }
            }.isSuccess
            exportNotice = if (ok) "听歌统计已导出" else "导出失败，请重试"
        }
    }

    fun launchExport() {
        val data = snapshot ?: return
        val json = buildStatsExportJson(data, mbti)
        exportJson = json.toString(2)
        exportLauncher.launch("AliveSmusic-听歌统计-${statsPeriodLabel(selectedPeriod)}-${LocalDate.now()}.json")
    }

    Box(Modifier.fillMaxSize()) {
        // 大面积柔和光晕 + 模糊，给玻璃卡片提供可穿透的色彩层。
        Box(
            Modifier
                .align(Alignment.TopStart)
                .offset(x = (-90).dp, y = (-60).dp)
                .size(300.dp)
                .blur(72.dp)
                .background(colors.primary.copy(alpha = if (isDark) 0.30f else 0.20f), CircleShape),
        )
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .offset(x = 70.dp, y = 40.dp)
                .size(250.dp)
                .blur(68.dp)
                .background(colors.secondary.copy(alpha = if (isDark) 0.24f else 0.15f), CircleShape),
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .offset(x = (-60).dp, y = 40.dp)
                .size(260.dp)
                .blur(76.dp)
                .background(colors.secondary.copy(alpha = if (isDark) 0.18f else 0.12f), CircleShape),
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 6.dp,
                bottom = padding.calculateBottomPadding() + 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "period") {
                StatsPeriodBar(selected = selectedPeriod, onSelect = { selectedPeriod = it })
            }

            item(key = "hero") {
                StatsHeroCard(snapshot = snapshot, period = selectedPeriod)
            }

            item(key = "artist") {
                StatsArtistCard(
                    snapshot = snapshot,
                    period = selectedPeriod,
                    onPlay = { artist -> model.playFromListTap(listOf(artist.representativeSong), 0) },
                )
            }

            item(key = "songs") {
                StatsTopSongsCard(
                    snapshot = snapshot,
                    onPlay = { index ->
                        snapshot?.topSongs?.map { it.song }?.let { songs ->
                            if (index in songs.indices) model.playFromListTap(songs, index)
                        }
                    },
                )
            }

            item(key = "playlists") {
                StatsPlaylistsCard(
                    snapshot = snapshot,
                    onPlay = { playlist -> model.playFromListTap(listOf(playlist.representativeSong), 0) },
                    onPlayAlbum = { album -> model.playFromListTap(listOf(album.representativeSong), 0) },
                )
            }

            item(key = "rhythm") {
                StatsRhythmCard(snapshot = snapshot, period = selectedPeriod)
            }

            item(key = "mbti") {
                StatsMbtiCard(result = mbti, hasData = snapshot?.isEmpty == false)
            }

            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        GlassDialogButton(
                            onClick = { if (snapshot?.isEmpty == false) posterOpen = true },
                            modifier = Modifier.weight(1f),
                            enabled = snapshot?.isEmpty == false,
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) { Text("生成海报") }
                        GlassDialogButton(
                            onClick = { if (snapshot?.isEmpty == false) launchExport() },
                            modifier = Modifier.weight(1f),
                            enabled = snapshot?.isEmpty == false,
                        ) { Text("导出数据") }
                    }
                    if (exportNotice.isNotBlank()) {
                        Text(
                            exportNotice,
                            fontSize = 12.sp,
                            color = colors.onSurfaceVariantSummary,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.Center,
                        )
                    }
                    Text(
                        "统计覆盖本机本地音乐与全部云端音源，仅保存在本机；从歌单详情页开始播放后会自动记录常听歌单。",
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = colors.onSurfaceVariantSummary.copy(alpha = 0.86f),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                    )
                }
            }
        }

        // 顶部模糊渐变：让列表从大标题下方柔和淡入，避免硬边。
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(96.dp)
                .background(
                    Brush.verticalGradient(
                        0f to colors.surface.copy(alpha = 0.96f),
                        0.36f to colors.surface.copy(alpha = 0.78f),
                        0.72f to colors.surface.copy(alpha = 0.34f),
                        1f to Color.Transparent,
                    ),
                ),
        )
    }

    if (posterOpen) {
        val data = snapshot
        if (data != null) {
            HomeSidebarPosterSheet(
                show = posterOpen,
                snapshot = data,
                config = settings.homeSidebar,
                cloudDisabled = settings.cloudDisabled,
                avatarUri = avatarUri,
                rawDisplayName = displayName,
                backdrop = backdrop,
                onDismiss = { posterOpen = false },
            )
        }
    }
}

@Composable
private fun StatsGlassCard(
    modifier: Modifier = Modifier,
    accent: Color? = null,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(28.dp)
    val top = colors.surfaceContainerHigh.copy(alpha = if (dark) 0.68f else 0.78f)
    val bottom = colors.surfaceContainer.copy(alpha = if (dark) 0.52f else 0.62f)
    val border = Brush.linearGradient(
        listOf(
            (accent ?: colors.primary).copy(alpha = if (dark) 0.42f else 0.30f),
            Color.White.copy(alpha = if (dark) 0.12f else 0.36f),
            Color.Transparent,
        ),
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(1.dp, border, shape)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        content = content,
    )
}

@Composable
private fun StatsPeriodBar(selected: ArchivePeriod, onSelect: (ArchivePeriod) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer.copy(alpha = if (dark) 0.62f else 0.74f))
            .border(1.dp, Color.White.copy(alpha = if (dark) 0.14f else 0.42f), shape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        statsPeriods.forEach { period ->
            val active = period == selected
            val bg by animateColorAsState(
                if (active) colors.primary.copy(alpha = 0.92f) else Color.Transparent,
                animationSpec = tween(240), label = "stats-period-bg",
            )
            val fg by animateColorAsState(
                if (active) colors.onPrimary else colors.onSurfaceVariantSummary,
                animationSpec = tween(240), label = "stats-period-fg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(bg)
                    .clickable { onSelect(period) },
                contentAlignment = Alignment.Center,
            ) {
                Text(statsPeriodLabel(period), color = fg, fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun StatsHeroCard(snapshot: ListeningArchiveSnapshot?, period: ArchivePeriod) {
    val colors = MiuixTheme.colorScheme
    StatsGlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("LISTENING REPORT", fontSize = 10.sp, letterSpacing = 1.6.sp, color = colors.primary, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    when (period) {
                        ArchivePeriod.WEEK -> "本周听歌概览"
                        ArchivePeriod.MONTH -> "本月听歌概览"
                        ArchivePeriod.YEAR -> "年度听歌概览"
                        else -> "听歌概览"
                    },
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                snapshot?.dateLabel?.takeIf { it.isNotBlank() } ?: statsPeriodLabel(period),
                fontSize = 12.sp,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        AnimatedContent(
            targetState = snapshot?.totalDurationSec ?: 0L,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
            label = "stats-duration",
        ) { duration ->
            Column {
                Text(
                    formatStatsDuration(duration),
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text("累计收听时长", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatsMetricCell("播放次数", (snapshot?.totalPlayCount ?: 0).toString(), Modifier.weight(1f))
            StatsMetricCell("听过歌曲", (snapshot?.uniqueTrackCount ?: 0).toString(), Modifier.weight(1f))
            StatsMetricCell(
                "覆盖音源",
                ListeningSource.entries.count { it in (snapshot?.sources ?: ListeningSource.ALL_SET) }.toString() + " 个",
                Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "全音源聚合 · " + formatListeningSourcesSummary(snapshot?.sources ?: ListeningSource.ALL_SET, false),
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = colors.onSurfaceVariantSummary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatsMetricCell(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(colors.surface.copy(alpha = 0.32f))
            .padding(horizontal = 10.dp, vertical = 10.dp),
    ) {
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 11.sp, color = colors.onSurfaceVariantSummary)
    }
}

@Composable
private fun StatsArtistCard(
    snapshot: ListeningArchiveSnapshot?,
    period: ArchivePeriod,
    onPlay: (ArchiveArtistStat) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val topArtists = snapshot?.topArtists.orEmpty()
    val top = topArtists.firstOrNull()
    StatsGlassCard(accent = colors.secondary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (period == ArchivePeriod.YEAR) "年度歌手" else "最常听歌手",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text("TOP ARTIST", fontSize = 10.sp, letterSpacing = 1.2.sp, color = colors.secondary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        if (top == null) {
            StatsEmptyHint("这个周期还没有足够的播放记录，去听几首歌吧。")
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable { onPlay(top) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(colors.secondary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (top.artwork.isNotBlank()) {
                        Artwork(top.artwork, Modifier.fillMaxSize(), circular = false)
                    } else {
                        Text(top.name.take(1), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = colors.secondary)
                    }
                }
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(top.name, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "播放 ${top.playCount} 次 · 累计 ${formatStatsShortDuration(top.durationSec)} · ${listeningSourceShortLabel(top.source)}",
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("代表单曲 · ${top.representativeSong.title}", fontSize = 12.sp, color = colors.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (topArtists.size > 1) {
                Spacer(Modifier.height(12.dp))
                topArtists.drop(1).take(4).forEachIndexed { index, artist ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onPlay(artist) }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            (index + 2).toString().padStart(2, '0'),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.onSurfaceVariantSummary.copy(alpha = 0.7f),
                            modifier = Modifier.width(28.dp),
                        )
                        Text(artist.name, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${artist.playCount} 次", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatsTopSongsCard(
    snapshot: ListeningArchiveSnapshot?,
    onPlay: (Int) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val topSongs = snapshot?.topSongs.orEmpty()
    StatsGlassCard(accent = colors.primary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("最常听单曲", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("ON REPEAT", fontSize = 10.sp, letterSpacing = 1.2.sp, color = colors.primary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        if (topSongs.isEmpty()) {
            StatsEmptyHint("还没有单曲循环记录。")
        } else {
            topSongs.take(6).forEachIndexed { index, stat ->
                StatsSongRow(stat = stat, rank = index + 1, onClick = { onPlay(index) })
                if (index != topSongs.take(6).lastIndex) Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun StatsSongRow(
    stat: ArchiveSongStat,
    rank: Int,
    onClick: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val top = rank == 1
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (top) colors.primary.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            rank.toString().padStart(2, '0'),
            fontSize = if (top) 17.sp else 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (top) colors.primary else colors.onSurfaceVariantSummary.copy(alpha = 0.72f),
            modifier = Modifier.width(28.dp),
        )
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh),
        ) {
            if (stat.song.artwork.isNotBlank()) Artwork(stat.song.artwork, Modifier.fillMaxSize(), circular = false)
        }
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(stat.song.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stat.song.artist, fontSize = 11.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("${stat.playCount} 次", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
            Text(formatStatsShortDuration(stat.durationSec), fontSize = 10.sp, color = colors.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun StatsPlaylistsCard(
    snapshot: ListeningArchiveSnapshot?,
    onPlay: (ArchivePlaylistStat) -> Unit,
    onPlayAlbum: (btm.m.auraplayer.data.ArchiveAlbumStat) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val playlists = snapshot?.topPlaylists.orEmpty()
    val albums = snapshot?.topAlbums.orEmpty()
    StatsGlassCard(accent = colors.secondary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("最常听歌单", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("PLAYLISTS", fontSize = 10.sp, letterSpacing = 1.2.sp, color = colors.secondary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        if (playlists.isNotEmpty()) {
            playlists.take(5).forEachIndexed { index, playlist ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPlay(playlist) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh)) {
                        if (playlist.artwork.isNotBlank()) Artwork(playlist.artwork, Modifier.fillMaxSize(), circular = false)
                    }
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(playlist.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${listeningSourceShortLabel(playlist.source)} · ${playlist.playCount} 次播放", fontSize = 11.sp, color = colors.onSurfaceVariantSummary)
                    }
                    Text(formatStatsShortDuration(playlist.durationSec), fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                }
                if (index != playlists.take(5).lastIndex) Spacer(Modifier.height(4.dp))
            }
        } else if (albums.isNotEmpty()) {
            Text("暂未记录到从歌单详情页播出的歌曲，先看看本周期最常听的专辑；从歌单页面点击播放后会自动记录常听歌单。", fontSize = 11.sp, lineHeight = 16.sp, color = colors.onSurfaceVariantSummary)
            Spacer(Modifier.height(8.dp))
            albums.take(3).forEach { album ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onPlayAlbum(album) }.padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh)) {
                        if (album.artwork.isNotBlank()) Artwork(album.artwork, Modifier.fillMaxSize(), circular = false)
                    }
                    Column(Modifier.padding(start = 10.dp).weight(1f)) {
                        Text(album.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(album.artist, fontSize = 11.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${album.playCount} 次", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
                }
            }
        } else {
            StatsEmptyHint("播放歌单里的歌曲后，这里会出现你最常回到的歌单。")
        }
    }
}

@Composable
private fun StatsRhythmCard(snapshot: ListeningArchiveSnapshot?, period: ArchivePeriod) {
    val colors = MiuixTheme.colorScheme
    val levels = snapshot?.heatmapLevels ?: List(30) { 0 }
    StatsGlassCard(accent = colors.primary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("收听节律", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("近 30 天", fontSize = 11.sp, color = colors.onSurfaceVariantSummary)
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            levels.chunked(10).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { level ->
                        val alpha = when (level.coerceIn(0, 4)) {
                            0 -> 0.08f
                            1 -> 0.28f
                            2 -> 0.48f
                            3 -> 0.70f
                            else -> 0.96f
                        }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(22.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(colors.primary.copy(alpha = alpha)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("听歌高峰时段", fontSize = 12.sp, color = colors.onSurfaceVariantSummary, modifier = Modifier.weight(1f))
            Text(statsTimeSlotLabel(snapshot?.peakTimeSlot ?: ListenTimeSlot.NONE), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "周期：${statsPeriodLabel(period)} · 颜色越深代表当天听歌越久（按全部已选音源合并统计）",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = colors.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun StatsMbtiCard(result: ListeningMbtiResult?, hasData: Boolean) {
    val colors = MiuixTheme.colorScheme
    StatsGlassCard(accent = colors.primary) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("听歌画像 MBTI", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text("基于本周期听歌行为生成，仅供娱乐与自我观察", fontSize = 11.sp, color = colors.onSurfaceVariantSummary)
            }
            Text("MUSIC PERSONA", fontSize = 10.sp, letterSpacing = 1.2.sp, color = colors.primary, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(14.dp))
        if (!hasData || result == null) {
            StatsEmptyHint("多听几首歌，系统会根据你的时长、曲风偏好与重复收听习惯生成专属 MBTI 听歌人格。")
        } else {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.primary.copy(alpha = 0.10f)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(result.type, fontSize = 40.sp, fontWeight = FontWeight.Black, color = colors.primary, letterSpacing = 1.sp)
                Column(Modifier.padding(start = 14.dp).weight(1f)) {
                    Text(result.title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(3.dp))
                    Text(result.tagline, fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurfaceVariantSummary)
                }
            }
            Spacer(Modifier.height(14.dp))
            result.axes.forEach { axis ->
                val progress by animateFloatAsState(axis.percentA / 100f, animationSpec = tween(520), label = "mbti-${axis.key}")
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${axis.poleA} ${axis.labelA} · ${axis.percentA}%",
                            fontSize = 12.sp,
                            fontWeight = if (axis.percentA >= 50) FontWeight.Bold else FontWeight.Normal,
                            color = if (axis.percentA >= 50) colors.primary else colors.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${100 - axis.percentA}% · ${axis.labelB} ${axis.poleB}",
                            fontSize = 12.sp,
                            fontWeight = if (axis.percentA < 50) FontWeight.Bold else FontWeight.Normal,
                            color = if (axis.percentA < 50) colors.primary else colors.onSurfaceVariantSummary,
                        )
                    }
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier.fillMaxWidth().height(9.dp).clip(CircleShape).background(colors.surfaceVariant.copy(alpha = 0.6f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.coerceIn(0f, 1f))
                                .height(9.dp)
                                .clip(CircleShape)
                                .background(Brush.horizontalGradient(listOf(colors.primary, colors.secondary))),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(axis.summary, fontSize = 11.sp, lineHeight = 16.sp, color = colors.onSurfaceVariantSummary)
                    Spacer(Modifier.height(10.dp))
                }
            }
            if (result.keywords.isNotEmpty()) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    result.keywords.forEach { keyword ->
                        Text(
                            "# $keyword",
                            fontSize = 11.sp,
                            color = colors.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.primary.copy(alpha = 0.10f))
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            Text("深度解析", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            result.analysis.forEach { line ->
                Row(Modifier.padding(bottom = 6.dp)) {
                    Text("·", fontSize = 14.sp, color = colors.primary, modifier = Modifier.width(14.dp))
                    Text(line, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurface.copy(alpha = 0.86f))
                }
            }
        }
    }
}

@Composable
private fun StatsEmptyHint(text: String) {
    Text(
        text,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
}

private fun buildStatsExportJson(snapshot: ListeningArchiveSnapshot, mbti: ListeningMbtiResult?): JSONObject {
    return JSONObject().apply {
        put("app", "AliveSmusic")
        put("exportedAt", LocalDate.now().toString())
        put("period", snapshot.period.key)
        put("dateLabel", snapshot.dateLabel)
        put("sources", JSONArray(snapshot.sources.map { it.key }))
        put("totalDurationSec", snapshot.totalDurationSec)
        put("totalPlayCount", snapshot.totalPlayCount)
        put("uniqueTrackCount", snapshot.uniqueTrackCount)
        put("peakTimeSlot", snapshot.peakTimeSlot.name)
        put("topSongs", JSONArray().apply {
            snapshot.topSongs.forEach { stat ->
                put(JSONObject().apply {
                    put("title", stat.song.title)
                    put("artist", stat.song.artist)
                    put("album", stat.song.album)
                    put("source", stat.source.key)
                    put("playCount", stat.playCount)
                    put("durationSec", stat.durationSec)
                })
            }
        })
        put("topArtists", JSONArray().apply {
            snapshot.topArtists.forEach { stat ->
                put(JSONObject().apply {
                    put("name", stat.name)
                    put("source", stat.source.key)
                    put("playCount", stat.playCount)
                    put("durationSec", stat.durationSec)
                    put("representativeSong", stat.representativeSong.title)
                })
            }
        })
        put("topPlaylists", JSONArray().apply {
            snapshot.topPlaylists.forEach { stat ->
                put(JSONObject().apply {
                    put("title", stat.title)
                    put("source", stat.source.key)
                    put("playCount", stat.playCount)
                    put("durationSec", stat.durationSec)
                })
            }
        })
        if (mbti != null) {
            put("mbti", JSONObject().apply {
                put("type", mbti.type)
                put("title", mbti.title)
                put("tagline", mbti.tagline)
                put("keywords", JSONArray(mbti.keywords))
                put("analysis", JSONArray(mbti.analysis))
                put("axes", JSONArray().apply {
                    mbti.axes.forEach { axis ->
                        put(JSONObject().apply {
                            put("key", axis.key)
                            put("dominant", axis.dominant.toString())
                            put("percentA", axis.percentA)
                            put("percentB", 100 - axis.percentA)
                            put("summary", axis.summary)
                        })
                    }
                })
            })
        }
    }
}
