// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import btm.m.auraplayer.data.highResArtworkUrl
import btm.m.auraplayer.together.TogetherArchive
import btm.m.auraplayer.together.formatTogetherArchiveDate
import btm.m.auraplayer.together.formatTogetherArchiveMeta
import btm.m.auraplayer.together.modeLabel
import btm.m.auraplayer.together.togetherArchiveMemberLine
import btm.m.auraplayer.ui.tr
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

private const val ARCHIVE_VIRTUAL_WIDTH_DP = 360f
private const val ARCHIVE_VIRTUAL_HEIGHT_DP = 540f
internal const val TOGETHER_ARCHIVE_EXPORT_WIDTH = 1080
internal const val TOGETHER_ARCHIVE_EXPORT_HEIGHT = 1620

private val ArchiveCardBgTop = Color(0xFF1A1722)
private val ArchiveCardBgMid = Color(0xFF121118)
private val ArchiveCardBgBottom = Color(0xFF1E1922)
private val ArchiveCardAccent = Color(0xFFF3B183)
private val ArchiveCardLilac = Color(0xFFB8B4FF)
private val ArchiveInk = Color(0xFF17161C)
private val ArchiveSubInk = Color(0xFF66636F)
private val ArchivePlateBorder = Color.White.copy(alpha = 0.10f)

/**
 * 一起听结束后的存档预览：一张 2:3 卡片，最多展示 4 位成员摘要与 4 首歌曲；
 * 保存/分享都导出同一张 1080×1620 图片，不包含房间码或任何连接凭据。
 */
@Composable
internal fun TogetherArchiveContent(
    archive: TogetherArchive,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()

    val artworkUrls = remember(archive) {
        archive.songs.map { it.artwork }.filter { it.isNotBlank() }.distinct().take(4)
    }
    var artworkMap by remember(archive) { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var coversLoading by remember(archive) { mutableStateOf(artworkUrls.isNotEmpty()) }
    var busy by remember(archive) { mutableStateOf(false) }
    var busyShare by remember(archive) { mutableStateOf(false) }

    LaunchedEffect(archive) {
        coversLoading = artworkUrls.isNotEmpty()
        if (artworkUrls.isEmpty()) {
            artworkMap = emptyMap()
            return@LaunchedEffect
        }
        val loader = SingletonImageLoader.get(context)
        val loaded = withContext(Dispatchers.IO) {
            coroutineScope {
                artworkUrls.map { url ->
                    async {
                        val image = runCatching {
                            val request = ImageRequest.Builder(context)
                                .data(highResArtworkUrl(url, 768))
                                .size(768)
                                .allowHardware(false)
                                .build()
                            (loader.execute(request) as? SuccessResult)?.image?.toBitmap()?.asImageBitmap()
                        }.getOrNull()
                        url to image
                    }
                }.awaitAll().mapNotNull { (url, image) -> image?.let { url to it } }.toMap()
            }
        }
        artworkMap = loaded
        coversLoading = false
    }

    suspend fun captureCard(): Bitmap? {
        if (layer.size.width <= 0 || layer.size.height <= 0) return null
        val raw = runCatching { layer.toImageBitmap().asAndroidBitmap() }.getOrNull() ?: return null
        return withContext(Dispatchers.Default) {
            runCatching {
                val software = if (raw.config == Bitmap.Config.HARDWARE) {
                    raw.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    raw
                }
                if (software.width == TOGETHER_ARCHIVE_EXPORT_WIDTH &&
                    software.height == TOGETHER_ARCHIVE_EXPORT_HEIGHT
                ) {
                    software
                } else {
                    Bitmap.createScaledBitmap(
                        software,
                        TOGETHER_ARCHIVE_EXPORT_WIDTH,
                        TOGETHER_ARCHIVE_EXPORT_HEIGHT,
                        true,
                    )
                }
            }.getOrNull()
        }
    }

    fun exportCard(share: Boolean) {
        if (busy || coversLoading) return
        busy = true
        busyShare = share
        scope.launch {
            try {
                val bitmap = captureCard()
                if (bitmap == null) {
                    Toast.makeText(context, "存档卡片生成失败，请重试", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                try {
                    if (share) {
                        val opened = shareTogetherArchiveBitmap(context, bitmap)
                        if (!opened) {
                            Toast.makeText(context, "无法打开分享面板，请重试", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        val saved = saveTogetherArchiveBitmap(context, bitmap)
                        Toast.makeText(
                            context,
                            if (saved) "存档卡片已保存到相册 Pictures/AliveSmusic"
                            else "保存失败，请检查存储空间后重试",
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                } finally {
                    bitmap.recycle()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Throwable) {
                Toast.makeText(context, "操作失败，请重试", Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
                busyShare = false
            }
        }
    }

    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        TogetherArchivePreviewHost(
            layer = layer,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(ARCHIVE_VIRTUAL_WIDTH_DP / ARCHIVE_VIRTUAL_HEIGHT_DP)
                .clip(RoundedCornerShape(24.dp)),
        ) {
            TogetherArchiveCard(
                archive = archive,
                artworkMap = artworkMap,
            )
        }
        if (coversLoading) {
            Text(
                tr("together_archive_loading_covers", "正在载入封面…"),
                color = ArchiveSubInk,
                fontSize = 11.sp,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PillButton(
                text = if (busy && !busyShare) tr("together_archive_saving", "保存中…") else tr("together_archive_save", "保存图片"),
                primary = false,
                modifier = Modifier.weight(1f),
                enabled = !busy && !coversLoading,
                onClick = { exportCard(share = false) },
            )
            PillButton(
                text = if (busy && busyShare) tr("together_archive_sharing", "分享中…") else tr("together_archive_share", "分享卡片"),
                primary = true,
                modifier = Modifier.weight(1f),
                enabled = !busy && !coversLoading,
                onClick = { exportCard(share = true) },
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(enabled = !busy && !coversLoading, onClick = onDone),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                tr("together_archive_done", "完成"),
                color = ArchiveSubInk,
                fontWeight = FontWeight.Medium,
                fontSize = 12.5.sp,
            )
        }
    }
}

/**
 * 固定 360×540dp 虚拟画布，按导出分辨率映射 density 并记录到 [layer]，
 * 这样预览是自适应的，导出的文字、圆角与封面则原生按 1080×1620 绘制。
 */
@Composable
private fun TogetherArchivePreviewHost(
    layer: GraphicsLayer,
    modifier: Modifier = Modifier,
    renderWidthPx: Int = TOGETHER_ARCHIVE_EXPORT_WIDTH,
    renderHeightPx: Int = TOGETHER_ARCHIVE_EXPORT_HEIGHT,
    content: @Composable () -> Unit,
) {
    val virtualWidthPx = renderWidthPx.coerceAtLeast(1)
    val virtualHeightPx = renderHeightPx.coerceAtLeast(1)
    val renderDensity = Density(
        density = virtualWidthPx.toFloat() / ARCHIVE_VIRTUAL_WIDTH_DP,
        fontScale = 1f,
    )
    Layout(
        modifier = modifier,
        content = {
            CompositionLocalProvider(LocalDensity provides renderDensity) {
                Box(
                    Modifier
                        .size(ARCHIVE_VIRTUAL_WIDTH_DP.dp, ARCHIVE_VIRTUAL_HEIGHT_DP.dp)
                        .drawWithContent {
                            layer.record {
                                this@drawWithContent.drawContent()
                            }
                            drawLayer(layer)
                        },
                ) {
                    content()
                }
            }
        },
    ) { measurables, constraints ->
        val placeable = measurables.first().measure(Constraints.fixed(virtualWidthPx, virtualHeightPx))
        val outW = if (constraints.hasBoundedWidth) constraints.maxWidth else virtualWidthPx
        val outH = if (constraints.hasBoundedHeight) constraints.maxHeight else virtualHeightPx
        val scale = min(outW.toFloat() / virtualWidthPx.toFloat(), outH.toFloat() / virtualHeightPx.toFloat())
        val offsetX = ((outW - virtualWidthPx * scale) / 2f).roundToInt()
        val offsetY = ((outH - virtualHeightPx * scale) / 2f).roundToInt()
        layout(outW, outH) {
            placeable.placeRelativeWithLayer(offsetX, offsetY) {
                scaleX = scale
                scaleY = scale
                transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }
}

@Composable
private fun TogetherArchiveCard(
    archive: TogetherArchive,
    artworkMap: Map<String, ImageBitmap>,
) {
    val dateLabel = remember(archive) { formatTogetherArchiveDate(archive.startedAtWallMs) }
    val metaLabel = remember(archive) {
        "${archive.modeLabel} · ${
            formatTogetherArchiveMeta(
                startedAtWallMs = archive.startedAtWallMs,
                endedAtWallMs = archive.endedAtWallMs,
                durationMs = archive.durationMs,
            )
        }"
    }
    val memberLabel = remember(archive) { togetherArchiveMemberLine(archive.members, limit = 3) }
    val visibleSongs = remember(archive) { archive.songs.take(4) }
    val totalCount = archive.totalSongCount.coerceAtLeast(archive.songs.size)

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(ArchiveCardBgTop, ArchiveCardBgMid, ArchiveCardBgBottom),
                    start = Offset.Zero,
                    end = Offset(1080f, 1620f),
                ),
            ),
    ) {
        // 两团低饱和柔光，给深色卡片一点纵深，不依赖模糊或额外图层。
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = ArchiveCardAccent.copy(alpha = 0.16f),
                radius = size.width * 0.56f,
                center = Offset(size.width * 1.02f, size.height * 0.06f),
            )
            drawCircle(
                color = ArchiveCardLilac.copy(alpha = 0.12f),
                radius = size.width * 0.50f,
                center = Offset(-size.width * 0.06f, size.height * 0.94f),
            )
        }
        Column(
            Modifier
                .fillMaxSize()
                .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "TOGETHER LISTEN · ARCHIVE",
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    dateLabel,
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                tr("together_archive_card_title", "一起听 · 存档"),
                color = Color.White,
                fontSize = 26.sp,
                lineHeight = 30.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                metaLabel,
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(13.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ArchiveCoverMosaic(
                    songs = visibleSongs,
                    artworkMap = artworkMap,
                    modifier = Modifier.size(140.dp),
                )
                Column(
                    Modifier.weight(1f).height(140.dp),
                ) {
                    Text(
                        tr("together_archive_members_label", "参与成员"),
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        memberLabel,
                        color = Color.White.copy(alpha = 0.90f),
                        fontSize = 11.5.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            totalCount.toString().padStart(2, '0'),
                            color = ArchiveCardAccent,
                            fontSize = 30.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            tr("together_archive_song_unit", "首歌"),
                            color = Color.White.copy(alpha = 0.52f),
                            fontSize = 10.sp,
                            lineHeight = 14.sp,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(13.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    tr("together_archive_playlist_title", "本次歌单"),
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    tr("together_archive_playlist_count", "共 %d 首").format(totalCount),
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 9.sp,
                )
            }
            Spacer(Modifier.height(7.dp))
            if (visibleSongs.isEmpty()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.055f))
                        .border(1.dp, ArchivePlateBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        tr("together_archive_no_songs", "这次还没来得及一起听歌"),
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        tr("together_archive_no_songs_hint", "见面的这一刻也值得存档"),
                        color = Color.White.copy(alpha = 0.42f),
                        fontSize = 9.5.sp,
                    )
                }
            } else {
                Column(
                    Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    visibleSongs.forEachIndexed { index, song ->
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                (index + 1).toString().padStart(2, '0'),
                                color = ArchiveCardAccent.copy(alpha = 0.82f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(20.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    song.title,
                                    color = Color.White.copy(alpha = 0.93f),
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    buildString {
                                        append(song.artist)
                                        if (song.addedBy.isNotBlank()) {
                                            append(" · ")
                                            append(song.addedBy)
                                            append(tr("together_archive_added_by_suffix", " 点播"))
                                        }
                                    },
                                    color = Color.White.copy(alpha = 0.48f),
                                    fontSize = 9.5.sp,
                                    lineHeight = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Color.White.copy(alpha = 0.10f)),
            )
            Spacer(Modifier.height(7.dp))
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "AliveSmusic",
                    color = Color.White.copy(alpha = 0.62f),
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    tr("together_archive_footer", "无服务器直连 · 仅保存在本机"),
                    color = Color.White.copy(alpha = 0.38f),
                    fontSize = 8.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ArchiveCoverMosaic(
    songs: List<btm.m.auraplayer.together.TogetherArchiveSong>,
    artworkMap: Map<String, ImageBitmap>,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
            .padding(3.dp),
    ) {
        Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            for (row in 0 until 2) {
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    for (column in 0 until 2) {
                        val index = row * 2 + column
                        val song = songs.getOrNull(index)
                        ArchiveCoverTile(
                            song = song,
                            artwork = song?.artwork?.let { artworkMap[it] },
                            modifier = Modifier.weight(1f).fillMaxSize(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchiveCoverTile(
    song: btm.m.auraplayer.together.TogetherArchiveSong?,
    artwork: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(RoundedCornerShape(7.dp))
            .background(
                Brush.linearGradient(
                    colors = if (song != null) {
                        listOf(ArchiveCardAccent.copy(alpha = 0.30f), ArchiveCardLilac.copy(alpha = 0.18f))
                    } else {
                        listOf(Color.White.copy(alpha = 0.075f), Color.White.copy(alpha = 0.035f))
                    },
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (artwork != null) {
            Image(
                bitmap = artwork,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Text(
                text = song?.title?.trim()?.take(1)?.uppercase().orEmpty().ifBlank { "♪" },
                color = Color.White.copy(alpha = if (song != null) 0.78f else 0.22f),
                fontSize = if (song != null) 22.sp else 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

private fun archiveExportFileName(nowMs: Long = System.currentTimeMillis()): String =
    "AliveSmusic_Together_Archive_$nowMs.png"

internal suspend fun saveTogetherArchiveBitmap(context: Context, bitmap: Bitmap): Boolean =
    withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, archiveExportFileName())
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AliveSmusic")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = runCatching { resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) }.getOrNull()
            ?: return@withContext false
        try {
            val ok = resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
            if (!ok) {
                runCatching { resolver.delete(uri, null, null) }
                return@withContext false
            }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (_: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            false
        }
    }

internal suspend fun shareTogetherArchiveBitmap(context: Context, bitmap: Bitmap): Boolean {
    val file = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "together-share").apply { mkdirs() }
            dir.listFiles()
                ?.filter {
                    it.name.startsWith("archive_") &&
                        System.currentTimeMillis() - it.lastModified() > 7L * 24L * 60L * 60L * 1000L
                }
                ?.forEach { runCatching { it.delete() } }
            File(dir, "archive_${System.currentTimeMillis()}.png").also { out ->
                out.outputStream().use { stream ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                }
            }
        }.getOrNull()
    } ?: return false
    return runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.preset-files", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("AliveSmusic Together Archive", uri)
        }
        context.startActivity(Intent.createChooser(intent, tr("together_archive_share_title", "分享一起听存档")))
        true
    }.getOrDefault(false)
}
