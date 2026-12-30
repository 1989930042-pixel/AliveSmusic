package btm.m.auraplayer.ui.player
import btm.m.auraplayer.ui.auraRoundedShape

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.ui.AppUiStyle
import btm.m.auraplayer.ui.Artwork
import btm.m.auraplayer.ui.ListArtworkCornerRadius
import btm.m.auraplayer.ui.LocalAuraExpressiveScheme
import btm.m.auraplayer.ui.LocalAppUiStyle
import btm.m.auraplayer.ui.LocalDialogBackdrop
import btm.m.auraplayer.ui.rememberActiveOneUiPalette
import btm.m.auraplayer.ui.tr
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.SelectAll
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.symbol.toImageVector

/**
 * 歌单详情页长按歌曲弹出的轻量操作面板。
 * 只放与当前歌单直接相关的动作：移出歌单 +（可选）进入多选；其余歌曲操作仍由行尾「更多」提供。
 */
@Composable
internal fun PlaylistSongMenuSheet(
    song: Song?,
    show: Boolean,
    isLocalPlaylist: Boolean,
    onRemove: () -> Unit,
    onMultiSelect: (() -> Unit)?,
    onDismissRequest: () -> Unit,
    onDismissFinished: () -> Unit,
) {
    if (song == null) return
    val foreground = sheetForeground()
    val expressive = if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        LocalAuraExpressiveScheme.current?.toPlayerExpressiveColors()
    } else null
    val sheetModifier = if (expressive != null) {
        val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Modifier.clip(sheetShape).background(expressive.surfaceContainerLow, sheetShape)
    } else {
        Modifier.neutralSheetMaterial(LocalDialogBackdrop.current)
    }
    val displayTitle = song.title.ifBlank { tr("unknown_title", "未命名歌曲") }
    val subtitle = listOf(song.artist, song.album).filter(String::isNotBlank).joinToString(" · ")
    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismissRequest,
        onDismissFinished = onDismissFinished,
        modifier = sheetModifier,
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        dragHandleColor = expressive?.dragHandleColor ?: foreground.copy(alpha = .45f),
        allowDismiss = true,
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            if (expressive != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(auraRoundedShape(24.dp))
                        .background(expressive.surfaceContainerHigh)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Artwork(song.artwork, Modifier.size(56.dp), cornerRadius = 16.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(displayTitle, color = expressive.onSurface, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, color = expressive.secondaryInk, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song.artwork, Modifier.size(58.dp), cornerRadius = ListArtworkCornerRadius)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(displayTitle, color = if (LocalAppUiStyle.current == AppUiStyle.ONE) Color(rememberActiveOneUiPalette().text) else foreground,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (subtitle.isNotBlank()) {
                            Text(subtitle, color = foreground.copy(alpha = .68f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            HorizontalDivider(
                Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                thickness = 0.75.dp,
                color = if (expressive != null) Color.Transparent else foreground.copy(alpha = .14f),
            )
            val groupModifier = if (expressive != null) Modifier.fillMaxWidth().padding(horizontal = 16.dp) else Modifier.fillMaxWidth()
            Column(groupModifier, verticalArrangement = Arrangement.spacedBy(if (expressive != null) 2.dp else 0.dp)) {
                SheetActionRow(
                    icon = MiuixIcons.Symbol.Delete.toImageVector(),
                    title = tr("remove_from_playlist", "从歌单移除"),
                    summary = if (isLocalPlaylist) {
                        tr("remove_from_playlist_local_summary", "只从歌单移除，不会删除本地音频文件")
                    } else {
                        tr("remove_from_playlist_cloud_summary", "同时从云端歌单中移除")
                    },
                    expressive = expressive,
                    position = if (onMultiSelect != null) SheetItemPosition.TOP else SheetItemPosition.SINGLE,
                    destructive = true,
                ) {
                    onRemove()
                    onDismissRequest()
                }
                if (onMultiSelect != null) {
                    SheetActionRow(
                        icon = MiuixIcons.Symbol.SelectAll.toImageVector(),
                        title = tr("multi_select", "多选管理"),
                        summary = tr("playlist_multi_select_summary", "进入多选，可批量移除或管理歌曲"),
                        expressive = expressive,
                        position = SheetItemPosition.BOTTOM,
                    ) {
                        onDismissRequest()
                        onMultiSelect()
                    }
                }
            }
            if (expressive != null) Spacer(Modifier.height(6.dp))
        }
    }
}