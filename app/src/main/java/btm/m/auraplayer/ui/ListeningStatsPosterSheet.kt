// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.data.ListeningArchiveSnapshot
import btm.m.auraplayer.data.ListeningMbtiResult
import btm.m.auraplayer.ui.player.neutralSheetMaterial
import btm.m.auraplayer.ui.player.sheetForeground
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val posterQualities = listOf(
    SidebarPosterQuality.STANDARD,
    SidebarPosterQuality.HIGH,
    SidebarPosterQuality.ULTRA,
)

/** 听歌统计专属 9:16 海报导出面板：顶部右上角入口唤起，仅提供分享与保存。 */
@Composable
internal fun ListeningStatsPosterSheet(
    show: Boolean,
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
    avatarUri: String,
    rawDisplayName: String,
    backdrop: Backdrop?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val posterLayer = rememberGraphicsLayer()
    var selectedQuality by remember { mutableStateOf(SidebarPosterQuality.HIGH) }
    var busy by remember { mutableStateOf(false) }

    val expressive = if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) rememberActiveExpressiveScheme() else null
    val foreground = sheetForeground()
    val isDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val displayName = remember(rawDisplayName) { sanitizePosterUserName(rawDisplayName).ifBlank { "AliveSmusic 用户" } }

    val artworkUrls = remember(avatarUri, snapshot.topSongs, snapshot.topArtists, snapshot.topPlaylists, snapshot.topAlbums) {
        buildList {
            if (avatarUri.isNotBlank()) add(avatarUri)
            snapshot.topSongs.take(3).forEach { if (it.song.artwork.isNotBlank()) add(it.song.artwork) }
            snapshot.topArtists.take(1).forEach { if (it.artwork.isNotBlank()) add(it.artwork) }
            snapshot.topPlaylists.take(1).forEach { if (it.artwork.isNotBlank()) add(it.artwork) }
            snapshot.topAlbums.take(1).forEach { if (it.artwork.isNotBlank()) add(it.artwork) }
        }.distinct()
    }
    var loadedImages by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(show, artworkUrls) {
        if (!show || artworkUrls.isEmpty()) return@LaunchedEffect
        val loader = SingletonImageLoader.get(context)
        loadedImages = withContext(Dispatchers.IO) {
            val result = LinkedHashMap<String, ImageBitmap>(artworkUrls.size)
            for (url in artworkUrls) {
                val bmp = runCatching {
                    val req = ImageRequest.Builder(context)
                        .data(url)
                        .size(360)
                        .allowHardware(false)
                        .build()
                    (loader.execute(req) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
                }.getOrNull()
                if (bmp != null) result[url] = bmp
            }
            result
        }
    }

    suspend fun captureScaled(quality: SidebarPosterQuality): Bitmap {
        val raw = posterLayer.toImageBitmap().asAndroidBitmap()
        return withContext(Dispatchers.Default) {
            val software = if (raw.config == Bitmap.Config.HARDWARE) raw.copy(Bitmap.Config.ARGB_8888, false) else raw
            if (software.width == quality.width && software.height == quality.height) software
            else Bitmap.createScaledBitmap(software, quality.width, quality.height, true)
        }
    }

    fun perform(share: Boolean) {
        if (busy || posterLayer.size.width <= 0 || posterLayer.size.height <= 0) return
        scope.launch {
            busy = true
            try {
                val bitmap = captureScaled(selectedQuality)
                if (share) {
                    val result = runCatching { shareSidebarPosterBitmap(context, bitmap) }
                    if (result.isFailure) {
                        Toast.makeText(context, tr("sidebar_poster_share_failed", "无法打开分享面板，请重试"), Toast.LENGTH_LONG).show()
                    } else onDismiss()
                } else {
                    val saved = saveSidebarPosterToGallery(context, bitmap)
                    Toast.makeText(
                        context,
                        if (saved) tr("sidebar_poster_saved", "海报已保存到相册") else tr("sidebar_poster_save_failed", "保存海报失败，请重试"),
                        Toast.LENGTH_LONG,
                    ).show()
                    if (saved) onDismiss()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    if (share) tr("sidebar_poster_share_failed", "无法打开分享面板，请重试") else tr("sidebar_poster_save_failed", "保存海报失败，请重试"),
                    Toast.LENGTH_LONG,
                ).show()
            } finally {
                busy = false
            }
        }
    }

    val sheetModifier = if (expressive != null) {
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Modifier.clip(sheetShape).background(expressive.surfaceContainerLow, sheetShape)
    } else {
        Modifier.neutralSheetMaterial(backdrop)
    }

    OverlayBottomSheet(
        show = show,
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = sheetModifier,
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        dragHandleColor = expressive?.onSurfaceVariant?.copy(alpha = 0.42f) ?: foreground.copy(alpha = 0.45f),
        allowDismiss = !busy,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 6.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val frameBorder = expressive?.outlineVariant
                ?: MiuixTheme.colorScheme.outline.copy(alpha = if (isDark) 0.30f else 0.16f)
            Box(
                modifier = Modifier
                    .height(382.dp)
                    .aspectRatio(9f / 16f)
                    .clip(RoundedCornerShape(22.dp))
                    .border(1.dp, frameBorder, RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center,
            ) {
                PosterVirtualPreviewHost(posterLayer = posterLayer, modifier = Modifier.fillMaxSize()) {
                    ListeningStatsPosterCanvas(
                        snapshot = snapshot,
                        mbti = mbti,
                        avatarBitmap = loadedImages[avatarUri],
                        displayName = displayName,
                        artworkMap = loadedImages,
                    )
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                posterQualities.forEach { quality ->
                    val active = quality == selectedQuality
                    val bg = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.surfaceContainer
                    val fg = if (active) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurfaceVariantSummary
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(bg)
                            .clickable(enabled = !busy) { selectedQuality = quality },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(sidebarPosterQualityLabel(quality), fontSize = 12.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, color = fg)
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassDialogButton(onClick = { perform(share = true) }, modifier = Modifier.weight(1f), enabled = !busy) {
                    Text(tr("share", "分享"))
                }
                GlassDialogButton(
                    onClick = { perform(share = false) },
                    modifier = Modifier.weight(1f),
                    enabled = !busy,
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(tr("save", "保存到相册"))
                }
            }
        }
    }
}

/** 9:16 专属版式海报：超大标题与巨幅背景字、强对比数字版式、玻璃信息卡，脱离侧栏通用海报模板。 */
@Composable
private fun ListeningStatsPosterCanvas(
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
    avatarBitmap: ImageBitmap?,
    displayName: String,
    artworkMap: Map<String, ImageBitmap>,
) {
    val theme = MiuixTheme.colorScheme
    val accentA = remember(theme.primary) { ensurePosterBright(lerp(theme.primary, Color(0xFF9D8CFF), 0.42f)) }
    val accentB = remember(theme.secondary) { ensurePosterBright(lerp(theme.secondary, Color(0xFFFF7AA8), 0.42f)) }
    val bgTop = Color(0xFF070B18)
    val bgMid = Color(0xFF171228)
    val bgBottom = Color(0xFF070912)
    val white = Color.White
    val periodText = statsPeriodLongLabel(snapshot.period)
    val year = remember(snapshot.dateLabel) {
        snapshot.dateLabel.take(4).filter { it.isDigit() }.takeIf { it.length == 4 } ?: "2026"
    }
    val (figure, unit) = remember(snapshot.totalDurationSec) { durationFigure(snapshot.totalDurationSec) }
    val topSong = snapshot.topSongs.firstOrNull()
    val topArtist = snapshot.topArtists.firstOrNull()
    val topPlaylist = snapshot.topPlaylists.firstOrNull()
    val topAlbum = snapshot.topAlbums.firstOrNull()

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(bgTop, bgMid, bgBottom)))) {
        // 背景光晕与巨幅字：用大字号排版本身做视觉主角，而不是堆小卡片。
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(listOf(accentA.copy(alpha = 0.44f), Color.Transparent), center = Offset(size.width * 0.12f, size.height * 0.16f), radius = size.width * 0.72f),
                radius = size.width * 0.72f,
                center = Offset(size.width * 0.12f, size.height * 0.16f),
            )
            drawCircle(
                brush = Brush.radialGradient(listOf(accentB.copy(alpha = 0.34f), Color.Transparent), center = Offset(size.width * 1.02f, size.height * 0.56f), radius = size.width * 0.68f),
                radius = size.width * 0.68f,
                center = Offset(size.width * 1.02f, size.height * 0.56f),
            )
        }
        Text(
            "WRAPPED",
            fontSize = 92.sp,
            lineHeight = 92.sp,
            fontWeight = FontWeight.Black,
            color = white.copy(alpha = 0.05f),
            letterSpacing = (-4).sp,
            maxLines = 1,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 36.dp, y = 56.dp),
        )
        Text(
            year,
            fontSize = 162.sp,
            lineHeight = 162.sp,
            fontWeight = FontWeight.Black,
            color = white.copy(alpha = 0.055f),
            letterSpacing = (-8).sp,
            maxLines = 1,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 18.dp),
        )

        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp)) {
            // 顶部身份行
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(white.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarBitmap != null) {
                        Image(avatarBitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Text(displayName.take(1), color = white, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.padding(start = 9.dp).weight(1f)) {
                    Text(displayName, color = white, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("AliveSmusic · 听歌报告", color = white.copy(alpha = 0.56f), fontSize = 8.5.sp)
                }
                Text(
                    "$year · $periodText",
                    color = white.copy(alpha = 0.86f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(CircleShape).background(white.copy(alpha = 0.11f)).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Spacer(Modifier.height(14.dp))
            Text(
                "MY MUSIC",
                color = accentB,
                fontSize = 10.sp,
                letterSpacing = 2.6.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "我的\n听歌报告",
                style = TextStyle(
                    brush = Brush.linearGradient(listOf(white, white.copy(alpha = 0.72f))),
                    fontSize = 46.sp,
                    lineHeight = 46.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.4).sp,
                ),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                snapshot.dateLabel.ifBlank { statsPeriodLongLabel(snapshot.period) } + " · 全音源聚合",
                color = white.copy(alpha = 0.54f),
                fontSize = 9.5.sp,
            )

            Spacer(Modifier.height(12.dp))
            // 主时长卡：超大数字
            PosterGlassPanel {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("LISTENING TIME", color = accentA, fontSize = 8.5.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(figure, color = white, fontSize = 58.sp, lineHeight = 60.sp, fontWeight = FontWeight.Black, letterSpacing = (-2).sp)
                            Text(unit, color = white.copy(alpha = 0.72f), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, bottom = 10.dp))
                        }
                    }
                    Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 8.dp)) {
                        Text("${snapshot.totalPlayCount}", color = white, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text("次播放", color = white.copy(alpha = 0.56f), fontSize = 8.5.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("${snapshot.uniqueTrackCount}", color = white, fontSize = 20.sp, fontWeight = FontWeight.Black)
                        Text("首歌", color = white.copy(alpha = 0.56f), fontSize = 8.5.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            // 中部双栏：常听单曲 + 听歌人格
            Row(Modifier.fillMaxWidth().height(154.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PosterGlassPanel(modifier = Modifier.weight(1.18f).height(154.dp)) {
                    Text("MOST PLAYED", color = accentA, fontSize = 8.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(7.dp))
                    if (topSong != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PosterArtwork(artworkMap[topSong.song.artwork], 54.dp, 14.dp)
                            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                                Text(topSong.song.title, color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(2.dp))
                                Text(topSong.song.artist, color = white.copy(alpha = 0.6f), fontSize = 8.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(3.dp))
                                Text("${topSong.playCount} 次", color = accentB, fontSize = 8.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        snapshot.topSongs.drop(1).take(2).forEachIndexed { index, stat ->
                            Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("0${index + 2}", color = white.copy(alpha = 0.42f), fontSize = 8.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                                Text(stat.song.title, color = white.copy(alpha = 0.84f), fontSize = 9.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${stat.playCount}×", color = white.copy(alpha = 0.42f), fontSize = 8.sp)
                            }
                        }
                    } else {
                        Text("暂无记录", color = white.copy(alpha = 0.5f), fontSize = 9.sp)
                    }
                }
                PosterGlassPanel(modifier = Modifier.weight(0.82f).height(154.dp)) {
                    Text("MUSIC MBTI", color = accentB, fontSize = 8.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    if (mbti != null) {
                        Text(
                            mbti.type,
                            style = TextStyle(
                                brush = Brush.linearGradient(listOf(accentA, accentB)),
                                fontSize = 35.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = (-0.5).sp,
                            ),
                            maxLines = 1,
                        )
                        Text(mbti.title, color = white, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(5.dp))
                        mbti.axes.take(4).forEach { axis ->
                            Row(Modifier.fillMaxWidth().padding(bottom = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(axis.dominant.toString(), color = accentB, fontSize = 8.sp, fontWeight = FontWeight.Black, modifier = Modifier.width(12.dp))
                                Box(Modifier.weight(1f).height(3.5.dp).clip(CircleShape).background(white.copy(alpha = 0.14f))) {
                                    Box(Modifier.fillMaxWidth(axis.dominantPercent / 100f).height(3.5.dp).clip(CircleShape).background(accentA))
                                }
                                Text("${axis.dominantPercent}%", color = white.copy(alpha = 0.55f), fontSize = 7.sp, modifier = Modifier.padding(start = 4.dp).width(22.dp), textAlign = TextAlign.End)
                            }
                        }
                    } else {
                        Text("—", color = white.copy(alpha = 0.5f), fontSize = 24.sp, fontWeight = FontWeight.Black)
                    }
                }
            }

            Spacer(Modifier.height(9.dp))
            // 底部双栏：年度/常听歌手 + 常听歌单/专辑
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                PosterGlassPanel(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Text(
                        if (snapshot.period == btm.m.auraplayer.data.ArchivePeriod.YEAR) "ARTIST OF THE YEAR" else "TOP ARTIST",
                        color = accentA, fontSize = 7.5.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (topArtist != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PosterArtwork(artworkMap[topArtist.artwork], 42.dp, 12.dp)
                            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                                Text(topArtist.name, color = white, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${topArtist.playCount} 次播放", color = white.copy(alpha = 0.56f), fontSize = 8.sp)
                            }
                        }
                    } else Text("暂无记录", color = white.copy(alpha = 0.5f), fontSize = 9.sp)
                }
                PosterGlassPanel(modifier = Modifier.weight(1f).fillMaxSize()) {
                    Text(
                        if (topPlaylist != null || topAlbum == null) "TOP PLAYLIST" else "TOP ALBUM",
                        color = accentB, fontSize = 7.5.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    if (topPlaylist != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PosterArtwork(artworkMap[topPlaylist.artwork], 42.dp, 12.dp)
                            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                                Text(topPlaylist.title, color = white, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${topPlaylist.playCount} 次播放", color = white.copy(alpha = 0.56f), fontSize = 8.sp)
                            }
                        }
                    } else if (topAlbum != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PosterArtwork(artworkMap[topAlbum.artwork], 42.dp, 12.dp)
                            Column(Modifier.padding(start = 8.dp).weight(1f)) {
                                Text(topAlbum.title, color = white, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(topAlbum.artist, color = white.copy(alpha = 0.56f), fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else Text("暂无记录", color = white.copy(alpha = 0.5f), fontSize = 9.sp)
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AliveSmusic", color = white.copy(alpha = 0.82f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("本机听歌记录 · 全音源聚合", color = white.copy(alpha = 0.38f), fontSize = 8.sp)
            }
        }
    }
}

private fun ensurePosterBright(color: Color): Color {
    val lum = 0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue
    return if (lum < 0.48f) lerp(color, Color.White, ((0.48f - lum) / 0.48f).coerceIn(0f, 0.62f)) else color
}

@Composable
private fun PosterGlassPanel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.115f), Color.White.copy(alpha = 0.055f))))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
            .padding(horizontal = 11.dp, vertical = 10.dp),
    ) { content() }
}

@Composable
private fun PosterArtwork(bitmap: ImageBitmap?, size: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(Color.White.copy(alpha = 0.10f)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
