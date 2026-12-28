// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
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
import btm.m.auraplayer.data.ListeningSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.CardDefaults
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

@Composable
internal fun ListeningStatsPage(
    model: AuraViewModel,
    padding: PaddingValues,
    posterRequest: Int = 0,
    onPosterRequestConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val settings = model.settings.value
    val pageMargin = LocalAuraLayout.current.pageMargin
    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val backdrop = LocalToolbarBackdrop.current

    var selectedPeriod by remember { mutableStateOf(ArchivePeriod.WEEK) }
    var snapshot by remember { mutableStateOf<ListeningArchiveSnapshot?>(null) }
    var posterOpen by remember { mutableStateOf(false) }
    var pendingPoster by remember { mutableStateOf(false) }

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
                topSongsLimit = 3,
                topAlbumsLimit = 2,
                topArtistsLimit = 2,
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
    LaunchedEffect(pendingPoster, snapshot) {
        if (!pendingPoster) return@LaunchedEffect
        val data = snapshot ?: return@LaunchedEffect
        pendingPoster = false
        if (data.isEmpty) {
            Toast.makeText(context, "当前周期还没有听歌记录，先去听几首歌吧", Toast.LENGTH_SHORT).show()
        } else {
            posterOpen = true
        }
    }

    val avatarUri = settings.localAvatarPath.ifBlank { model.account?.avatar.orEmpty() }
    val displayName = settings.localUserName.ifBlank { model.account?.nickname.orEmpty() }.ifBlank { "AliveSmusic 用户" }

    Box(Modifier.fillMaxSize()) {
        // 统一页面的轻背景：顶部一层很淡的主题色光晕，不再堆叠高饱和大色块。
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(280.dp)
                .background(
                    Brush.verticalGradient(
                        0f to colors.primary.copy(alpha = if (isDark) 0.16f else 0.09f),
                        0.55f to colors.secondary.copy(alpha = if (isDark) 0.07f else 0.04f),
                        1f to Color.Transparent,
                    ),
                ),
        )

        WheelLazyColumn(
            modifier = pageContentModifier(),
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "period") {
                StatsPeriodBar(selected = selectedPeriod, onSelect = { selectedPeriod = it })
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

            item(key = "hero") {
                StatsHeroCard(snapshot = data, period = selectedPeriod)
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

            item(key = "grid_artist_playlist") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    StatsArtistCard(
                        snapshot = data,
                        period = selectedPeriod,
                        modifier = Modifier.weight(1f),
                    ) { artist -> model.playFromListTap(listOf(artist.representativeSong), 0) }
                    StatsPlaylistCard(
                        snapshot = data,
                        modifier = Modifier.weight(1f),
                    ) { playlist -> model.playFromListTap(listOf(playlist.representativeSong), 0) }
                }
            }

            item(key = "songs") {
                StatsTopSongsCard(data) { index ->
                    val songs = data.topSongs.take(3).map { it.song }
                    if (index in songs.indices) model.playFromListTap(songs, index)
                }
            }

            item(key = "rhythm_mbti") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    StatsRhythmCard(data, modifier = Modifier.weight(1f))
                    StatsMbtiBadgeCard(mbti, modifier = Modifier.weight(1f))
                }
            }

            if (mbti != null) {
                item(key = "mbti_detail") {
                    StatsMbtiDetailCard(mbti)
                }
            }
        }
    }

    if (posterOpen) {
        val data = snapshot
        if (data != null) {
            ListeningStatsPosterSheet(
                show = posterOpen,
                snapshot = data,
                mbti = mbti,
                avatarUri = avatarUri,
                rawDisplayName = displayName,
                backdrop = backdrop,
                onDismiss = { posterOpen = false },
            )
        }
    }
}

/** 与其他页面一致的玻璃卡片：surfaceContainer 半透明材质 + 统一 22.5dp 圆角，不再用高对比渐变描边。 */
@Composable
private fun StatsCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val container = colors.surfaceContainer.copy(alpha = if (dark) 0.68f else 0.82f)
    SeamlessCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 22.5.dp,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(color = container),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) { content() }
    }
}

@Composable
private fun StatsPeriodBar(selected: ArchivePeriod, onSelect: (ArchivePeriod) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceContainer.copy(alpha = if (dark) 0.66f else 0.80f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        statsPeriods.forEach { period ->
            val active = period == selected
            val bg by animateColorAsState(
                if (active) colors.primary else Color.Transparent,
                animationSpec = tween(220), label = "stats-period-bg",
            )
            val fg by animateColorAsState(
                if (active) colors.onPrimary else colors.onSurfaceVariantSummary,
                animationSpec = tween(220), label = "stats-period-fg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(bg)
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
private fun StatsHeroCard(snapshot: ListeningArchiveSnapshot, period: ArchivePeriod) {
    val colors = MiuixTheme.colorScheme
    val (figure, unit) = remember(snapshot.totalDurationSec) { durationFigure(snapshot.totalDurationSec) }
    StatsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                snapshot.dateLabel.takeIf { it.isNotBlank() } ?: statsPeriodLongLabel(period),
                fontSize = 12.sp,
                color = colors.onSurfaceVariantSummary,
                modifier = Modifier.weight(1f),
            )
            Text(
                "全音源聚合",
                fontSize = 11.sp,
                color = colors.primary,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.primary.copy(alpha = 0.11f))
                    .padding(horizontal = 9.dp, vertical = 4.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        AnimatedContent(
            targetState = snapshot.totalDurationSec,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
            label = "stats-duration",
        ) { duration ->
            val parts = durationFigure(duration)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    parts.first,
                    fontSize = 52.sp,
                    lineHeight = 54.sp,
                    fontWeight = FontWeight.Black,
                    color = colors.onSurface,
                    letterSpacing = (-1.5).sp,
                )
                Text(
                    parts.second,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariantSummary,
                    modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text("听歌时长", fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatsMetricPill("播放", "${snapshot.totalPlayCount} 次", Modifier.weight(1f))
            StatsMetricPill("歌曲", "${snapshot.uniqueTrackCount} 首", Modifier.weight(1f))
            StatsMetricPill("高峰", statsTimeSlotLabel(snapshot.peakTimeSlot), Modifier.weight(1f))
        }
    }
}

@Composable
private fun StatsMetricPill(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface.copy(alpha = 0.34f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(Modifier.height(1.dp))
        Text(label, fontSize = 10.sp, color = colors.onSurfaceVariantSummary)
    }
}

@Composable
private fun StatsArtistCard(
    snapshot: ListeningArchiveSnapshot,
    period: ArchivePeriod,
    modifier: Modifier = Modifier,
    onPlay: (ArchiveArtistStat) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val top = snapshot.topArtists.firstOrNull()
    StatsCard(modifier) {
        Text(
            if (period == ArchivePeriod.YEAR) "年度歌手" else "最常听歌手",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        if (top == null) {
            Text("暂无记录", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
        } else {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(16.dp)).clickable { onPlay(top) },
                contentAlignment = Alignment.Center,
            ) {
                if (top.artwork.isNotBlank()) {
                    Artwork(top.artwork, Modifier.fillMaxSize(), circular = false)
                } else {
                    Box(
                        Modifier.fillMaxSize().background(colors.secondary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(top.name.take(1), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = colors.secondary)
                    }
                }
            }
            Spacer(Modifier.height(9.dp))
            Text(top.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(2.dp))
            Text("${top.playCount} 次播放", fontSize = 11.sp, color = colors.onSurfaceVariantSummary)
            Spacer(Modifier.height(2.dp))
            Text(
                top.representativeSong.title,
                fontSize = 11.sp,
                color = colors.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StatsPlaylistCard(
    snapshot: ListeningArchiveSnapshot,
    modifier: Modifier = Modifier,
    onPlay: (ArchivePlaylistStat) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    val topPlaylist = snapshot.topPlaylists.firstOrNull()
    val topAlbum = snapshot.topAlbums.firstOrNull()
    StatsCard(modifier) {
        Text(
            if (topPlaylist != null || topAlbum == null) "最常听歌单" else "最常听专辑",
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(10.dp))
        when {
            topPlaylist != null -> {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(16.dp)).clickable { onPlay(topPlaylist) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (topPlaylist.artwork.isNotBlank()) {
                        Artwork(topPlaylist.artwork, Modifier.fillMaxSize(), circular = false)
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(topPlaylist.title.take(1), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text(topPlaylist.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(
                    "${listeningSourceShortLabel(topPlaylist.source)} · ${topPlaylist.playCount} 次播放",
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariantSummary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    topPlaylist.representativeSong.title,
                    fontSize = 11.sp,
                    color = colors.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            topAlbum != null -> {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (topAlbum.artwork.isNotBlank()) {
                        Artwork(topAlbum.artwork, Modifier.fillMaxSize(), circular = false)
                    } else {
                        Box(
                            Modifier.fillMaxSize().background(colors.primary.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(topAlbum.title.take(1), fontSize = 34.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text(topAlbum.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(2.dp))
                Text(topAlbum.artist, fontSize = 11.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            else -> Text("暂无记录", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun StatsTopSongsCard(snapshot: ListeningArchiveSnapshot, onPlay: (Int) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val topSongs = snapshot.topSongs.take(3)
    StatsCard {
        Text("最常听单曲", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariantSummary)
        Spacer(Modifier.height(6.dp))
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
        Text(
            rank.toString().padStart(2, '0'),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (rank == 1) colors.primary else colors.onSurfaceVariantSummary.copy(alpha = 0.7f),
            modifier = Modifier.width(24.dp),
        )
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(colors.surfaceContainerHigh)) {
            if (stat.song.artwork.isNotBlank()) Artwork(stat.song.artwork, Modifier.fillMaxSize(), circular = false)
        }
        Column(Modifier.padding(start = 10.dp).weight(1f)) {
            Text(stat.song.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stat.song.artist, fontSize = 11.sp, color = colors.onSurfaceVariantSummary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("${stat.playCount} 次", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = colors.primary)
    }
}

@Composable
private fun StatsRhythmCard(snapshot: ListeningArchiveSnapshot, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    val levels = snapshot.heatmapLevels
    StatsCard(modifier) {
        Text("收听节律", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariantSummary)
        Spacer(Modifier.height(10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            levels.chunked(10).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                                .height(14.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(colors.primary.copy(alpha = alpha)),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text("近 30 天", fontSize = 10.sp, color = colors.onSurfaceVariantSummary)
        Spacer(Modifier.height(2.dp))
        Text(
            "高峰在${statsTimeSlotLabel(snapshot.peakTimeSlot)}",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.onSurface,
        )
    }
}

@Composable
private fun StatsMbtiBadgeCard(result: ListeningMbtiResult?, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    StatsCard(modifier) {
        Text("听歌人格", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariantSummary)
        Spacer(Modifier.height(10.dp))
        if (result == null) {
            Text("暂无记录", fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
        } else {
            Text(
                result.type,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
                color = colors.primary,
                letterSpacing = 0.5.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(result.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(result.tagline, fontSize = 11.sp, lineHeight = 15.sp, color = colors.onSurfaceVariantSummary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun StatsMbtiDetailCard(result: ListeningMbtiResult) {
    val colors = MiuixTheme.colorScheme
    StatsCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("人格解析", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariantSummary, modifier = Modifier.weight(1f))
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
        result.axes.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { axis ->
                    val progress by animateFloatAsState(axis.percentA / 100f, animationSpec = tween(480), label = "mbti-${axis.key}")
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
                        Spacer(Modifier.height(4.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.surfaceVariant.copy(alpha = 0.6f))) {
                            Box(
                                Modifier
                                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(Brush.horizontalGradient(listOf(colors.primary, colors.secondary))),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        result.analysis.take(2).forEach { line ->
            Row(Modifier.padding(bottom = 5.dp)) {
                Text("·", fontSize = 14.sp, color = colors.primary, modifier = Modifier.width(12.dp))
                Text(line, fontSize = 12.sp, lineHeight = 18.sp, color = colors.onSurface.copy(alpha = 0.86f))
            }
        }
    }
}
