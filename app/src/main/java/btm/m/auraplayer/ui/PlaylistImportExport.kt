// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.data.PROVIDER_QQ
import btm.m.auraplayer.data.PlaylistTransfer
import btm.m.auraplayer.data.Song
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 歌单导入 / 导出弹窗：
 * - 导入支持粘贴「歌名 - 歌手」文本、分享文案/外链与剪贴板；
 * - 导出把当前列表整理成可复制的纯文本，可复制、系统分享或保存为 .txt。
 */
@Composable
internal fun PlaylistImportExportDialog(
    model: AuraViewModel,
    show: Boolean,
    suggestedName: String,
    tracks: List<Song>,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
) {
    if (!show) return
    val context = LocalContext.current
    val ink = MiuixTheme.colorScheme.onSurface
    var tab by remember(show, initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var provider by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var resultMessage by remember { mutableStateOf("") }
    var resultOk by remember { mutableStateOf(false) }
    var pendingExportText by remember { mutableStateOf("") }
    val exportText = remember(tracks, suggestedName) { PlaylistTransfer.exportText(suggestedName, tracks) }
    val shakeX = remember { Animatable(0f) }
    val staticMotion = LocalReduceMotion.current || AuraMotion.reduced || LocalStaticAod.current
    LaunchedEffect(resultMessage, resultOk, importing) {
        if (!importing && resultMessage.isNotBlank() && !resultOk && !staticMotion) {
            shakeX.snapTo(0f)
            shakeX.animateTo(
                0f,
                keyframes {
                    durationMillis = 340
                    -6f at 40
                    5f at 100
                    -3.5f at 160
                    2f at 220
                    0f at 280
                },
            )
        }
    }

    val exportSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri: Uri? ->
        if (uri != null && pendingExportText.isNotEmpty()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out -> out.write(pendingExportText.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                resultOk = true
                resultMessage = tr("playlist_export_saved", "歌单文本已保存")
            }.onFailure { e ->
                resultOk = false
                resultMessage = tr("playlist_export_failed", "保存失败：%s").format(e.message.orEmpty().ifBlank { "无法写入文件" })
            }
        }
    }

    WindowDialog(
        show = show,
        title = tr("playlist_transfer_title", "歌单导入与导出"),
        summary = tr("playlist_transfer_summary", "从文本或链接导入歌单，或导出当前列表"),
        onDismissRequest = { if (!importing) onDismiss() },
    ) {
        Column(
            Modifier.fillMaxWidth().heightIn(max = 520.dp)
                .animateContentSize(AuraMotion.standard())
                .verticalScroll(rememberScrollState()),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TransferTab(tr("playlist_import_tab", "导入歌单"), tab == 0, ink, Modifier.weight(1f)) { tab = 0 }
                TransferTab(tr("playlist_export_tab", "导出当前歌单"), tab == 1, ink, Modifier.weight(1f)) { tab = 1 }
            }
            AnimatedContent(
                targetState = tab,
                transitionSpec = {
                    (fadeIn(AuraMotion.scaledTween(200)) + slideInVertically(AuraMotion.scaledTween(220)) { it / 14 }) togetherWith
                        (fadeOut(tween(130)) + slideOutVertically(tween(160)) { -it / 18 })
                },
                label = "playlistTransferTab",
            ) { currentTab ->
            if (currentTab == 0) {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("playlist_import_source", "匹配来源"),
                        color = ink.copy(alpha = .72f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(start = 2.dp),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TransferChip(tr("auto", "自动"), provider.isEmpty(), ink, Modifier.weight(1f)) { provider = "" }
                        TransferChip("网易云", provider.isEmpty().not() && provider != PROVIDER_QQ && provider != PROVIDER_KUGOU, ink, Modifier.weight(1f)) {
                            provider = "netease"
                        }
                        TransferChip("QQ", provider == PROVIDER_QQ, ink, Modifier.weight(1f)) { provider = PROVIDER_QQ }
                        TransferChip("酷狗", provider == PROVIDER_KUGOU, ink, Modifier.weight(1f)) { provider = PROVIDER_KUGOU }
                    }
                    AuraTextField(
                        value = name,
                        onValueChange = { name = it.take(60) },
                        modifier = Modifier.fillMaxWidth(),
                        label = tr("playlist_name_optional", "歌单名称（可选）"),
                        singleLine = true,
                        enabled = !importing,
                    )
                    AuraTextField(
                        value = input,
                        onValueChange = { input = it.take(20_000) },
                        modifier = Modifier.fillMaxWidth(),
                        label = tr("playlist_import_hint", "粘贴歌名列表（每行「歌名 - 歌手」）、分享文案或歌单链接"),
                        enabled = !importing,
                    )
                    GlassDialogButton({
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        val pasted = clipboard?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (pasted.isNotBlank()) {
                            input = pasted.take(20_000)
                            resultMessage = tr("playlist_clipboard_pasted", "已粘贴剪贴板内容")
                        } else {
                            resultMessage = tr("playlist_clipboard_empty", "剪贴板里没有文本")
                        }
                    }, Modifier.fillMaxWidth(), enabled = !importing) {
                        Text(tr("paste_clipboard", "粘贴剪贴板"), fontSize = 13.sp)
                    }
                    if (progress.isNotBlank() || resultMessage.isNotBlank()) {
                        TransferStatusRow(
                            progress = progress,
                            message = resultMessage,
                            ok = resultOk,
                            shakeX = shakeX.value,
                            showCoverStack = resultOk && progress.isBlank(),
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassDialogButton({ if (!importing) onDismiss() }, Modifier.weight(1f)) {
                            Text(tr("cancel", "取消"))
                        }
                        GlassDialogButton({
                            if (!importing && input.isNotBlank()) {
                                importing = true
                                resultMessage = ""
                                progress = tr("playlist_import_starting", "准备导入…")
                                model.importPlaylistFromText(
                                    rawText = input,
                                    name = name,
                                    preferredProvider = provider,
                                    onProgress = { progress = it },
                                    onDone = { ok, message ->
                                        importing = false
                                        progress = ""
                                        resultOk = ok
                                        resultMessage = message
                                        if (ok) {
                                            input = ""
                                            name = ""
                                        }
                                    },
                                )
                            }
                        }, Modifier.weight(1f), enabled = input.isNotBlank() && !importing, colors = ButtonDefaults.buttonColorsPrimary()) {
                            AnimatedContent(
                                targetState = importing,
                                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(110)) },
                                label = "playlistImportButtonLabel",
                            ) { busy ->
                                Text(if (busy) tr("importing", "导入中…") else tr("playlist_import_start", "开始导入"))
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        tr("playlist_export_count", "当前共 %d 首歌曲，导出为「歌名 - 歌手」文本").format(tracks.size),
                        color = ink.copy(alpha = .72f),
                        fontSize = 12.sp,
                    )
                    Box(
                        Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ink.copy(alpha = .06f))
                            .padding(12.dp)
                    ) {
                        Text(
                            exportText.ifBlank { tr("playlist_export_empty", "当前列表为空") },
                            color = ink.copy(alpha = .86f),
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassDialogButton({
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("playlist", exportText))
                            resultOk = true
                            resultMessage = tr("copied", "已复制")
                        }, Modifier.weight(1f), enabled = tracks.isNotEmpty()) { Text(tr("copy_text", "复制文本"), fontSize = 13.sp) }
                        GlassDialogButton({
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, suggestedName)
                                putExtra(Intent.EXTRA_TEXT, exportText)
                            }
                            runCatching { context.startActivity(Intent.createChooser(intent, tr("share", "分享"))) }
                        }, Modifier.weight(1f), enabled = tracks.isNotEmpty()) { Text(tr("share", "分享"), fontSize = 13.sp) }
                        GlassDialogButton({
                            pendingExportText = exportText
                            val safeName = suggestedName.trim().ifBlank { "playlist" }.replace(Regex("""[\\/:*?"<>|]"""), "_").take(40)
                            exportSaver.launch("$safeName.txt")
                        }, Modifier.weight(1f), enabled = tracks.isNotEmpty(), colors = ButtonDefaults.buttonColorsPrimary()) {
                            Text(tr("save_file", "保存文件"), fontSize = 13.sp)
                        }
                    }
                    if (resultMessage.isNotBlank()) {
                        TransferStatusRow(
                            progress = "",
                            message = resultMessage,
                            ok = resultOk,
                            shakeX = shakeX.value,
                            showCoverStack = false,
                            modifier = Modifier.padding(horizontal = 2.dp),
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun TransferStatusRow(
    progress: String,
    message: String,
    ok: Boolean,
    shakeX: Float,
    showCoverStack: Boolean,
    modifier: Modifier = Modifier,
) {
    val ink = MiuixTheme.colorScheme.onSurface
    val error = MiuixTheme.colorScheme.error
    val static = LocalReduceMotion.current || AuraMotion.reduced || LocalStaticAod.current
    val checkScale by animateFloatAsState(
        targetValue = if (ok) 1f else .72f,
        animationSpec = if (static) tween(0) else spring(dampingRatio = .58f, stiffness = 460f),
        label = "transferCheckScale",
    )
    Column(
        modifier.graphicsLayer { translationX = shakeX.dp.toPx() },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        AnimatedContent(
            targetState = Triple(progress.isNotBlank(), message.isNotBlank(), ok),
            transitionSpec = {
                (fadeIn(AuraMotion.scaledTween(180)) + slideInVertically(AuraMotion.scaledTween(200)) { it / 5 }) togetherWith
                    (fadeOut(tween(120)) + slideOutVertically(tween(150)) { -it / 6 })
            },
            label = "transferStatusText",
        ) { _ ->
            if (progress.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AuraRefreshIndicator(label = progress)
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showCoverStack && ok) {
                        TransferCoverStack()
                    } else {
                        Icon(
                            imageVector = if (ok) MiuixIcons.Symbol.Ok.toImageVector() else MiuixIcons.Symbol.Close1.toImageVector(),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp).graphicsLayer {
                                scaleX = if (ok) checkScale else 1f
                                scaleY = if (ok) checkScale else 1f
                                rotationZ = if (ok) (1f - checkScale) * -35f else 0f
                            },
                            tint = if (ok) MiuixTheme.colorScheme.primary else error,
                        )
                    }
                    Text(
                        text = message,
                        color = if (ok) ink.copy(alpha = .78f) else error,
                        fontSize = 12.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 导入成功时三张封面小卡叠放展开，作为轻量成功反馈。 */
@Composable
private fun TransferCoverStack() {
    val static = LocalReduceMotion.current || AuraMotion.reduced || LocalStaticAod.current
    val appear = remember { Animatable(if (static) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!static) appear.animateTo(1f, spring(dampingRatio = .72f, stiffness = 380f))
    }
    val colors = MiuixTheme.colorScheme
    Box(Modifier.size(width = 50.dp, height = 36.dp)) {
        for (i in 0..2) {
            val cardProgress = (appear.value * 3.2f - i * .7f).coerceIn(0f, 1f)
            val tint = when (i) {
                0 -> colors.primary.copy(alpha = .82f)
                1 -> colors.secondary.copy(alpha = .78f)
                else -> colors.onSurface.copy(alpha = .46f)
            }
            Box(
                Modifier.align(Alignment.Center).size(width = 24.dp, height = 32.dp).graphicsLayer {
                    translationX = ((i - 1) * 11.dp.toPx()) * cardProgress
                    translationY = (kotlin.math.abs(i - 1) * 1.5.dp.toPx()) * cardProgress
                    rotationZ = ((i - 1) * 7f) * cardProgress
                    alpha = cardProgress
                    scaleX = .72f + .28f * cardProgress
                    scaleY = .72f + .28f * cardProgress
                }.clip(RoundedCornerShape(6.dp)).background(tint),
            ) {
                Box(
                    Modifier.align(Alignment.Center).size(width = 9.dp, height = 9.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color.White.copy(alpha = .7f)),
                )
            }
        }
    }
}

@Composable
private fun TransferTab(label: String, selected: Boolean, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg = if (selected) ink.copy(alpha = .14f) else ink.copy(alpha = .05f)
    Box(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = ink.copy(alpha = if (selected) .96f else .66f),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

@Composable
private fun TransferChip(label: String, selected: Boolean, ink: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) ink.copy(alpha = .16f) else ink.copy(alpha = .05f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = ink.copy(alpha = if (selected) .96f else .68f),
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}
