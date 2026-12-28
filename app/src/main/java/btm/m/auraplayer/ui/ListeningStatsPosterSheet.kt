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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.data.ArchivePeriod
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

/** 周期海报配色与主标题字级：年度暖橙 Replay、月度冰蓝大月份数字、本周紫靛 WEEKLY。 */
internal data class StatsPosterTheme(
    val bgTop: Color,
    val bgMid: Color,
    val bgBottom: Color,
    val accentA: Color,
    val accentB: Color,
    val headlineSize: Int,
    val headlineTracking: Float,
)

internal fun statsPosterTheme(period: ArchivePeriod): StatsPosterTheme = when (period) {
    ArchivePeriod.YEAR -> StatsPosterTheme(
        bgTop = Color(0xFFF28A58),
        bgMid = Color(0xFFC5494D),
        bgBottom = Color(0xFF190B12),
        accentA = Color(0xFFFFD592),
        accentB = Color(0xFFFFBCAB),
        headlineSize = 50,
        headlineTracking = -1.4f,
    )
    ArchivePeriod.MONTH -> StatsPosterTheme(
        bgTop = Color(0xFF7FD7F5),
        bgMid = Color(0xFF2B6FC0),
        bgBottom = Color(0xFF07172C),
        accentA = Color(0xFFA9F1FF),
        accentB = Color(0xFFB9C8FF),
        headlineSize = 82,
        headlineTracking = -3.5f,
    )
    ArchivePeriod.WEEK -> StatsPosterTheme(
        bgTop = Color(0xFFA88CFF),
        bgMid = Color(0xFF5A39BF),
        bgBottom = Color(0xFF0E0A24),
        accentA = Color(0xFFFFB6E3),
        accentB = Color(0xFFD4C4FF),
        headlineSize = 40,
        headlineTracking = -0.8f,
    )
    ArchivePeriod.DAY -> StatsPosterTheme(
        bgTop = Color(0xFF6E7DE8),
        bgMid = Color(0xFF4746A6),
        bgBottom = Color(0xFF0A0B18),
        accentA = Color(0xFFBCE7FF),
        accentB = Color(0xFFC9C4FF),
        headlineSize = 42,
        headlineTracking = -0.8f,
    )
    ArchivePeriod.ALL -> StatsPosterTheme(
        bgTop = Color(0xFF6E7DE8),
        bgMid = Color(0xFF3D3F91),
        bgBottom = Color(0xFF0A0B18),
        accentA = Color(0xFFD5CEFF),
        accentB = Color(0xFFFFC8D8),
        headlineSize = 40,
        headlineTracking = -0.8f,
    )
}

/** 听歌统计专属 9:16 海报导出面板：导出内容与文案跟随当前选中的年度/月度/周周期。 */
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
    val copy = remember(snapshot) { statsPosterCopy(snapshot) }

    val artworkUrls = remember(avatarUri, snapshot.topSongs, snapshot.topArtists, snapshot.topPlaylists, snapshot.topAlbums) {
        buildList {
            if (avatarUri.isNotBlank()) add(avatarUri)
            snapshot.topSongs.take(3).forEach { if (it.song.artwork.isNotBlank()) add(it.song.artwork) }
            snapshot.topArtists.take(3).forEach { if (it.artwork.isNotBlank()) add(it.artwork) }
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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "当前导出 · ${copy.title}",
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    snapshot.dateLabel.ifBlank { statsPeriodLongLabel(snapshot.period) },
                    fontSize = 11.sp,
                    color = foreground.copy(alpha = 0.58f),
                    maxLines = 1,
                )
            }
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
                    // 海报是固定 360×640dp 虚拟画布，导出时隔离系统字体缩放，避免大字号下版式溢出。
                    val density = LocalDensity.current
                    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                        ListeningStatsPosterCanvas(
                            snapshot = snapshot,
                            mbti = mbti,
                            avatarBitmap = loadedImages[avatarUri],
                            displayName = displayName,
                            artworkMap = loadedImages,
                        )
                    }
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

/** 周期感知 9:16 海报：年度 Replay 暖橙、月度大月份冰蓝、本周 WEEKLY 紫靛，版式与文案随当前周期切换。 */
@Composable
private fun ListeningStatsPosterCanvas(
    snapshot: ListeningArchiveSnapshot,
    mbti: ListeningMbtiResult?,
    avatarBitmap: ImageBitmap?,
    displayName: String,
    artworkMap: Map<String, ImageBitmap>,
) {
    val period = snapshot.period
    val theme = remember(period) { statsPosterTheme(period) }
    val copy = remember(snapshot) { statsPosterCopy(snapshot) }
    val white = Color.White
    val (figure, unit) = remember(snapshot.totalDurationSec) { durationFigure(snapshot.totalDurationSec) }
    val activeTime = remember(snapshot) { statsActiveTimeLabel(snapshot) }
    val activeEnglish = remember(snapshot) { statsActiveTimeEnglish(snapshot) }
    val topSong = snapshot.topSongs.firstOrNull()
    val topArtist = snapshot.topArtists.firstOrNull()
    val topPlaylist = snapshot.topPlaylists.firstOrNull()
    val topAlbum = snapshot.topAlbums.firstOrNull()
    val headlineStyle = TextStyle(
        brush = Brush.linearGradient(listOf(white, white.copy(alpha = 0.86f), theme.accentA.copy(alpha = 0.92f))),
        fontSize = theme.headlineSize.sp,
        lineHeight = (theme.headlineSize + 2).sp,
        fontWeight = FontWeight.Black,
        letterSpacing = theme.headlineTracking.sp,
    )
    val sideLabel = when (period) {
        ArchivePeriod.YEAR -> snapshot.dateLabel.ifBlank { "YEARLY" }
        ArchivePeriod.MONTH -> "MONTHLY"
        ArchivePeriod.WEEK -> "WEEKLY"
        ArchivePeriod.DAY -> "DAILY"
        ArchivePeriod.ALL -> "ALL TIME"
    }

    Box(Modifier.fillMaxSize().clipToBounds().background(Brush.verticalGradient(listOf(theme.bgTop, theme.bgMid, theme.bgBottom)))) {
        // 周期专属背景：年度暖橙光晕、月度冰蓝光束、本周紫靛轨道与星点。
        Canvas(Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            when (period) {
                ArchivePeriod.YEAR -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(theme.accentA.copy(alpha = 0.48f), Color.Transparent), center = Offset(w * 0.14f, h * 0.14f), radius = w * 0.84f),
                        radius = w * 0.84f,
                        center = Offset(w * 0.14f, h * 0.14f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(listOf(theme.accentB.copy(alpha = 0.34f), Color.Transparent), center = Offset(w * 0.96f, h * 0.42f), radius = w * 0.62f),
                        radius = w * 0.62f,
                        center = Offset(w * 0.96f, h * 0.42f),
                    )
                    drawArc(
                        color = white.copy(alpha = 0.13f),
                        startAngle = 168f,
                        sweepAngle = 126f,
                        useCenter = false,
                        topLeft = Offset(w * 0.18f, h * 0.02f),
                        size = Size(w * 1.08f, w * 1.08f),
                        style = Stroke(width = 1.4.dp.toPx()),
                    )
                    drawArc(
                        color = white.copy(alpha = 0.09f),
                        startAngle = 182f,
                        sweepAngle = 102f,
                        useCenter = false,
                        topLeft = Offset(w * 0.34f, h * 0.06f),
                        size = Size(w * 0.84f, w * 0.84f),
                        style = Stroke(width = 1.dp.toPx()),
                    )
                }
                ArchivePeriod.MONTH -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(theme.accentA.copy(alpha = 0.44f), Color.Transparent), center = Offset(w * 0.86f, h * 0.10f), radius = w * 0.72f),
                        radius = w * 0.72f,
                        center = Offset(w * 0.86f, h * 0.10f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFF4E8CFF).copy(alpha = 0.40f), Color.Transparent), center = Offset(w * 0.04f, h * 0.56f), radius = w * 0.66f),
                        radius = w * 0.66f,
                        center = Offset(w * 0.04f, h * 0.56f),
                    )
                    for (index in 0 until 7) {
                        val top = h * (0.10f + index * 0.052f)
                        drawLine(
                            color = white.copy(alpha = 0.075f),
                            start = Offset(0f, top),
                            end = Offset(w, top - w * 0.10f),
                            strokeWidth = (0.8f + (index % 3) * 0.4f).dp.toPx(),
                        )
                    }
                    for (index in 0 until 24) {
                        val fx = ((index * 41 + 9) % 101) / 101f
                        val fy = ((index * 67 + 13) % 97) / 97f
                        drawCircle(
                            color = white.copy(alpha = 0.16f + (index % 4) * 0.06f),
                            radius = (0.9f + (index % 2)) * 0.8.dp.toPx(),
                            center = Offset(w * fx, h * fy),
                        )
                    }
                }
                ArchivePeriod.WEEK -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(theme.accentA.copy(alpha = 0.40f), Color.Transparent), center = Offset(w * 0.86f, h * 0.16f), radius = w * 0.74f),
                        radius = w * 0.74f,
                        center = Offset(w * 0.86f, h * 0.16f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(listOf(Color(0xFF6C7BFF).copy(alpha = 0.34f), Color.Transparent), center = Offset(w * 0.06f, h * 0.60f), radius = w * 0.62f),
                        radius = w * 0.62f,
                        center = Offset(w * 0.06f, h * 0.60f),
                    )
                    val orbit = Offset(w * 0.92f, h * 0.16f)
                    listOf(0.22f, 0.34f, 0.46f, 0.58f).forEachIndexed { index, scale ->
                        val radius = w * scale
                        drawCircle(
                            color = white.copy(alpha = 0.14f - index * 0.022f),
                            radius = radius,
                            center = orbit,
                            style = Stroke(width = (1f - index * 0.1f).dp.coerceAtLeast(0.5.dp).toPx()),
                        )
                    }
                    for (index in 0 until 32) {
                        val fx = ((index * 43 + 17) % 101) / 101f
                        val fy = ((index * 61 + 5) % 97) / 97f
                        drawCircle(
                            color = white.copy(alpha = 0.14f + (index % 5) * 0.05f),
                            radius = (0.8f + (index % 2)) * 0.75.dp.toPx(),
                            center = Offset(w * fx, h * fy),
                        )
                    }
                }
                else -> {
                    drawCircle(
                        brush = Brush.radialGradient(listOf(theme.accentA.copy(alpha = 0.36f), Color.Transparent), center = Offset(w * 0.5f, h * 0.10f), radius = w * 0.78f),
                        radius = w * 0.78f,
                        center = Offset(w * 0.5f, h * 0.10f),
                    )
                }
            }
        }
        // 巨幅周期水印压在背景层：年度四位年份、月度双位月份、周/日短英文周期词，右侧裁切形成版式张力。
        Text(
            text = statsPosterWatermark(period, copy, snapshot.dateLabel),
            color = Color.White.copy(alpha = 0.085f),
            fontSize = when (period) {
                ArchivePeriod.MONTH -> 150.sp
                ArchivePeriod.YEAR -> 110.sp
                ArchivePeriod.WEEK -> 96.sp
                else -> 88.sp
            },
            lineHeight = when (period) {
                ArchivePeriod.MONTH -> 158.sp
                ArchivePeriod.YEAR -> 118.sp
                else -> 100.sp
            },
            fontWeight = FontWeight.Black,
            letterSpacing = (-5).sp,
            textAlign = TextAlign.End,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .width(332.dp)
                .padding(top = 30.dp, end = 8.dp),
        )
        // 底部压暗场，保证信息区在暖色/亮色上仍有足够对比度。
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.18f to Color.Transparent,
                    0.62f to theme.bgBottom.copy(alpha = 0.28f),
                    1f to theme.bgBottom.copy(alpha = 0.68f),
                ),
            ),
        )

        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
            // 顶部身份行
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(white.copy(alpha = 0.16f)).border(1.dp, white.copy(alpha = 0.32f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (avatarBitmap != null) {
                        Image(avatarBitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Text(displayName.take(1), color = white, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Column(Modifier.padding(start = 8.dp).weight(1f)) {
                    Text(displayName, color = white, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("AliveSmusic · 听歌报告", color = white.copy(alpha = 0.58f), fontSize = 8.sp)
                }
                Text(
                    copy.badge,
                    color = white,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(CircleShape).background(white.copy(alpha = 0.16f)).border(0.7.dp, white.copy(alpha = 0.22f), CircleShape).padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Spacer(Modifier.height(8.dp))
            // 周期主标题区：年度 Replay'26 / 月度 12 / 本周 WEEKLY；右侧期号与标题底对齐。
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        copy.kicker,
                        color = theme.accentA,
                        fontSize = 8.5.sp,
                        letterSpacing = 1.7.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        copy.headline,
                        style = headlineStyle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(Modifier.padding(start = 8.dp, bottom = 5.dp), horizontalAlignment = Alignment.End) {
                    Text(
                        sideLabel,
                        color = white.copy(alpha = 0.86f),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "NO. 01",
                        color = theme.accentA,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                copy.subline,
                color = white.copy(alpha = 0.86f),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(8.dp))
            // 音乐人格大卡（参考图 3/4）：TYPE 称号 + 三特质胶囊 + 黑胶 + 2×2 指标
            PosterGlassPanel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(12.dp).height(1.8.dp).clip(CircleShape).background(theme.accentA))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "MUSIC PERSONA · ${copy.badge}",
                                color = theme.accentA,
                                fontSize = 7.5.sp,
                                letterSpacing = 1.3.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                        if (mbti != null) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    mbti.type,
                                    color = white,
                                    fontSize = 32.sp,
                                    lineHeight = 34.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.4.sp,
                                )
                                Text(
                                    "· ${mbti.title}",
                                    color = white,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 3.dp, bottom = 4.dp).weight(1f, fill = false),
                                )
                            }
                            Text(
                                mbti.tagline,
                                color = white.copy(alpha = 0.76f),
                                fontSize = 8.2.sp,
                                lineHeight = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            Spacer(Modifier.height(5.dp))
                            Text("${copy.badge}听歌", color = white, fontSize = 23.sp, fontWeight = FontWeight.Black)
                            Text("$activeTime · 全音源聚合", color = white.copy(alpha = 0.7f), fontSize = 8.5.sp)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    StatsVinylDisc(
                        modifier = Modifier.size(68.dp),
                        discColor = Color(0xFF101018),
                        grooveColor = white.copy(alpha = 0.16f),
                        rimColor = white.copy(alpha = 0.28f),
                    ) {
                        val cover = topSong?.song?.artwork?.takeIf { it.isNotBlank() } ?: topArtist?.artwork?.takeIf { it.isNotBlank() }
                        val bmp = cover?.let { artworkMap[it] }
                        if (bmp != null) {
                            Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Text((topSong?.song?.title ?: topArtist?.name ?: "♪").take(1), color = white, fontSize = 15.sp, fontWeight = FontWeight.Black)
                        }
                    }
                }

                if (mbti != null) {
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        mbti.axes.take(3).forEach { axis ->
                            Text(
                                "${axis.dominantPercent}% ${axis.dominantLabel}",
                                color = white.copy(alpha = 0.92f),
                                fontSize = 7.1.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(white.copy(alpha = 0.14f))
                                    .border(0.6.dp, white.copy(alpha = 0.16f), CircleShape)
                                    .padding(horizontal = 3.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(white.copy(alpha = 0.08f)).padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        PosterMetric("听歌时长", "$figure $unit", Modifier.weight(1f))
                        PosterMetricDivider()
                        PosterMetric("播放次数", "${snapshot.totalPlayCount} 次", Modifier.weight(1f).padding(start = 10.dp))
                    }
                    Box(Modifier.fillMaxWidth().height(0.6.dp).background(white.copy(alpha = 0.12f)))
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        PosterMetric("歌曲数量", "${snapshot.uniqueTrackCount} 首", Modifier.weight(1f))
                        PosterMetricDivider()
                        PosterMetric(copy.activeLabel, activeTime, Modifier.weight(1f).padding(start = 10.dp))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            // 常听单曲 + 最常听歌手
            Row(Modifier.fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PosterPickCard(
                    label = copy.topSongLabel,
                    title = topSong?.song?.title ?: "暂无记录",
                    subtitle = topSong?.song?.artist ?: "${copy.badge}还没有记录",
                    artwork = topSong?.song?.artwork,
                    accent = theme.accentA,
                    artworkMap = artworkMap,
                    modifier = Modifier.weight(1f),
                )
                PosterPickCard(
                    label = copy.topArtistLabel,
                    title = topArtist?.name ?: "暂无记录",
                    subtitle = topArtist?.let { "${it.playCount} 次播放 · ${formatStatsShortDuration(it.durationSec)}" } ?: "",
                    artwork = topArtist?.artwork,
                    accent = theme.accentB,
                    artworkMap = artworkMap,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(Modifier.height(8.dp))
            // 最爱歌手轨道榜（参考图 1）与活跃时刻
            PosterGlassPanel(modifier = Modifier.fillMaxWidth().weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        copy.rankTitle,
                        color = theme.accentA,
                        fontSize = 8.sp,
                        letterSpacing = 1.1.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "TOP ${snapshot.topArtists.take(3).size}",
                        color = theme.accentA.copy(alpha = 0.82f),
                        fontSize = 7.2.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.clip(CircleShape).background(white.copy(alpha = 0.10f)).padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                Spacer(Modifier.height(6.dp))
                val artists = snapshot.topArtists.take(3)
                if (artists.isEmpty()) {
                    val fallbackTitle = topPlaylist?.title ?: topAlbum?.title
                    Text(
                        fallbackTitle ?: "${copy.badge}暂无歌手记录",
                        color = white.copy(alpha = 0.72f),
                        fontSize = 9.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    artists.forEachIndexed { index, artist ->
                        Row(Modifier.fillMaxWidth().padding(bottom = if (index == artists.lastIndex) 0.dp else 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                (index + 1).toString().padStart(2, '0'),
                                color = if (index == 0) theme.accentA else white.copy(alpha = 0.48f),
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.width(17.dp),
                            )
                            PosterArtwork(artworkMap[artist.artwork], 20.dp, 7.dp)
                            Text(
                                artist.name,
                                color = white,
                                fontSize = 9.3.sp,
                                fontWeight = if (index == 0) FontWeight.Bold else FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(start = 5.dp).weight(1f),
                            )
                            Text(
                                "${artist.playCount} 次 · ${formatStatsShortDuration(artist.durationSec)}",
                                color = white.copy(alpha = 0.56f),
                                fontSize = 7.2.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(Modifier.fillMaxWidth().height(0.7.dp).background(white.copy(alpha = 0.14f)))
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(5.dp).height(5.dp).clip(CircleShape).background(theme.accentA))
                    Spacer(Modifier.width(5.dp))
                    Text(copy.activeLabel, color = white.copy(alpha = 0.62f), fontSize = 7.5.sp)
                    Spacer(Modifier.width(5.dp))
                    Text(activeTime, color = white, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (activeEnglish.isNotBlank()) {
                        Text(activeEnglish, color = theme.accentA, fontSize = 6.8.sp, letterSpacing = 0.6.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().height(0.6.dp).background(white.copy(alpha = 0.12f)))
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("AliveSmusic", color = white.copy(alpha = 0.86f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(5.dp))
                Text("· ${copy.footerTag}", color = white.copy(alpha = 0.46f), fontSize = 7.5.sp)
                Spacer(Modifier.weight(1f))
                Text("本机听歌记录 · 全音源聚合", color = white.copy(alpha = 0.40f), fontSize = 7.5.sp)
            }
        }
    }
}

@Composable
private fun PosterMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val white = Color.White
    Column(modifier) {
        Text(label, color = white.copy(alpha = 0.58f), fontSize = 7.2.sp, maxLines = 1)
        Spacer(Modifier.height(1.5.dp))
        Text(value, color = white, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PosterMetricDivider() {
    Box(Modifier.width(0.7.dp).height(24.dp).background(Color.White.copy(alpha = 0.14f)))
}

@Composable
private fun PosterPickCard(
    label: String,
    title: String,
    subtitle: String,
    artwork: String?,
    accent: Color,
    artworkMap: Map<String, ImageBitmap>,
    modifier: Modifier = Modifier,
) {
    val white = Color.White
    Column(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(15.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(0.7.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(15.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
    ) {
        Text(label, color = accent, fontSize = 7.2.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.7.sp, maxLines = 1)
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            PosterArtwork(artwork?.let { artworkMap[it] }, 34.dp, 10.dp)
            Column(Modifier.padding(start = 6.dp).weight(1f)) {
                Text(title, color = white, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, color = white.copy(alpha = 0.58f), fontSize = 7.3.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PosterGlassPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(AuraRadius.Poster))
            .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.125f), Color.White.copy(alpha = 0.055f))))
            .border(0.8.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(AuraRadius.Poster))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        content = content,
    )
}

@Composable
private fun PosterArtwork(bitmap: ImageBitmap?, size: androidx.compose.ui.unit.Dp, radius: androidx.compose.ui.unit.Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(radius)).background(Color.White.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) Image(bitmap, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}
