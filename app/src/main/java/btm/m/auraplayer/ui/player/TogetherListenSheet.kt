// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.SystemClock
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.together.TOGETHER_MAX_P2P_GUESTS
import btm.m.auraplayer.together.TogetherArchive
import btm.m.auraplayer.together.TogetherListenManager
import btm.m.auraplayer.together.TogetherMember
import btm.m.auraplayer.together.TogetherP2PSignalCodec
import btm.m.auraplayer.together.TogetherRoom
import btm.m.auraplayer.together.TogetherWebRtcSession
import btm.m.auraplayer.together.decodeTogetherLanRoom
import btm.m.auraplayer.ui.performAuraConfirm
import btm.m.auraplayer.ui.tr
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import java.io.File

private val TogetherInk = Color(0xFF17161C)
private val TogetherSubInk = Color(0xFF66636F)
private val TogetherWarn = Color(0xFFB45309)
private val TogetherSuccess = Color(0xFF22C55E)
private val TogetherCard = Color.White.copy(alpha = 0.52f)
private val TogetherCardSoft = Color.White.copy(alpha = 0.38f)
private val TogetherCardBorder = TogetherInk.copy(alpha = 0.08f)

private enum class TogetherTab { LOCAL, P2P }
private enum class ScanTarget { INVITE, ANSWER, LAN }

/**
 * 一起听入口：支持「同一 Wi-Fi」局域网发现，也支持「跨网直连」无服务器方案。
 * 跨网模式通过 WebRTC DataChannel 直连：房主生成邀请码/二维码，成员生成应答码/二维码，
 * 双方手动交换后即可跨网络同步播放，不需要登录、房间服务器或信号服务器。
 *
 * 界面按任务拆成可横滑的分页：减少纵向堆叠，把二维码与操作并排，把房间信息收进单张卡片。
 */
@Composable
internal fun TogetherListenSheet(
    show: Boolean,
    manager: TogetherListenManager,
    backdrop: Backdrop?,
    anchorBounds: Rect? = null,
    seamlessEnabled: Boolean = true,
    seamlessSpeed: Float = 1f,
    seamlessDim: Float = 0.32f,
    seamlessTilt: Boolean = true,
    dismiss: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(TogetherTab.P2P) }
    var inviteInput by remember { mutableStateOf("") }
    var answerInput by remember { mutableStateOf("") }
    var pendingScanPath by remember { mutableStateOf<String?>(null) }
    var scanTarget by remember { mutableStateOf(ScanTarget.INVITE) }
    var lanJoinRequest by remember { mutableStateOf<TogetherRoom?>(null) }
    var archivePreview by remember { mutableStateOf<TogetherArchive?>(null) }
    val scrollState = rememberScrollState()

    // 打开一起听面板就在后台预热 WebRTC 工厂（原生初始化 + 音频子系统），
    // 这样用户点「创建跨网房间」或加入房间时不用再等初始化，出码明显更快。
    LaunchedEffect(show) {
        if (show) {
            withContext(Dispatchers.IO) { TogetherWebRtcSession.warmUp(context.applicationContext) }
        } else {
            // 关闭弹窗后清掉上一次的存档预览，下次打开回到正常入口。
            archivePreview = null
        }
    }

    fun finishHostSession() {
        val archive = manager.createArchive()
        inviteInput = ""
        answerInput = ""
        manager.stopSession()
        archivePreview = archive
    }

    fun applyDecodedSignal(decoded: String?, target: ScanTarget) {
        if (decoded.isNullOrBlank()) {
            Toast.makeText(
                context,
                when (target) {
                    ScanTarget.INVITE -> "未识别到邀请二维码，请换一张清晰图片，或改用复制文本"
                    ScanTarget.ANSWER -> "未识别到应答二维码，请换一张清晰图片，或改用复制文本"
                    ScanTarget.LAN -> "未识别到局域网房间二维码，请重试或输入 6 位房号"
                },
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        when (target) {
            ScanTarget.INVITE -> {
                inviteInput = decoded
                manager.joinP2PWithOffer(decoded)
            }
            ScanTarget.ANSWER -> {
                answerInput = decoded
                manager.acceptP2PAnswer(decoded)
            }
            ScanTarget.LAN -> {
                val room = decodeTogetherLanRoom(decoded)
                if (room == null) {
                    Toast.makeText(context, "未识别到局域网房间二维码，请确认扫描的是房主房间码", Toast.LENGTH_SHORT).show()
                } else {
                    lanJoinRequest = room
                }
            }
        }
    }

    fun decodeScanned(path: String, target: ScanTarget) {
        scope.launch {
            val decoded = withContext(Dispatchers.IO) { TogetherListenQr.decodeFile(path) }
            runCatching { File(path).delete() }
            withContext(Dispatchers.Main) { applyDecodedSignal(decoded, target) }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val target = scanTarget
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val decoded = withContext(Dispatchers.IO) { TogetherListenQr.decodeUri(context, uri) }
            withContext(Dispatchers.Main) { applyDecodedSignal(decoded, target) }
        }
    }

    fun launchGallery(target: ScanTarget) {
        scanTarget = target
        runCatching {
            galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            Toast.makeText(context, "无法打开系统相册，请改用复制文本发送", Toast.LENGTH_SHORT).show()
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val path = pendingScanPath
        pendingScanPath = null
        if (path.isNullOrBlank()) return@rememberLauncherForActivityResult
        val hasPhoto = runCatching { File(path).length() > 0L }.getOrDefault(false)
        if (result.resultCode == Activity.RESULT_OK || hasPhoto) {
            decodeScanned(path, scanTarget)
        } else {
            runCatching { File(path).delete() }
        }
    }

    fun launchScan(target: ScanTarget) {
        scanTarget = target
        val dir = File(context.cacheDir, "together-share").apply { mkdirs() }
        val file = File(dir, "qr_${System.currentTimeMillis()}.jpg")
        val uri = runCatching {
            FileProvider.getUriForFile(context, "${context.packageName}.preset-files", file)
        }.getOrNull()
        if (uri == null) {
            Toast.makeText(
                context,
                if (target == ScanTarget.LAN) "无法打开相机，请改用输入 6 位房号" else "无法打开相机，请改用复制文本发送",
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        pendingScanPath = file.absolutePath
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            clipData = ClipData.newRawUri("together_qr", uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            scanLauncher.launch(intent)
        }.onFailure {
            pendingScanPath = null
            Toast.makeText(
                context,
                if (target == ScanTarget.LAN) "未找到可用的相机应用，请改用输入 6 位房号" else "未找到可用的相机应用，请改用复制文本发送",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    val permissionList = remember {
        buildList {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
            if (android.os.Build.VERSION.SDK_INT >= 36) {
                runCatching {
                    val field = Manifest.permission::class.java.getField("ACCESS_LOCAL_NETWORK")
                    (field.get(null) as? String)?.takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
    }
    fun missingPermissions(): List<String> = permissionList.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val action = pendingAction
        pendingAction = null
        val granted = result.values.any { it } || missingPermissions().isEmpty()
        if (granted && action != null) {
            action()
        } else {
            Toast.makeText(context, tr("together_permission_denied", "需要附近设备/本地网络权限才能使用一起听"), Toast.LENGTH_SHORT).show()
        }
    }
    fun withPermission(action: () -> Unit) {
        val missing = missingPermissions()
        if (missing.isEmpty()) {
            action()
        } else {
            pendingAction = action
            permissionLauncher.launch(missing.toTypedArray())
        }
    }
    LaunchedEffect(lanJoinRequest) {
        val room = lanJoinRequest ?: return@LaunchedEffect
        lanJoinRequest = null
        withPermission { manager.join(room) }
    }

    AudioOutputMorphPopup(
        show = show,
        anchorBounds = anchorBounds,
        backdrop = backdrop,
        title = if (archivePreview != null) {
            tr("together_archive_title", "一起听存档")
        } else {
            tr("together_listen", "一起听")
        },
        foreground = TogetherInk,
        onDismiss = dismiss,
        seamlessEnabled = seamlessEnabled,
        seamlessSpeed = seamlessSpeed,
        seamlessDim = seamlessDim,
        seamlessTilt = seamlessTilt,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .animateContentSize()
                .verticalScroll(scrollState)
                .imePadding()
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val preview = archivePreview
            if (preview != null) {
                TogetherArchiveContent(
                    archive = preview,
                    onDone = {
                        archivePreview = null
                        dismiss()
                    },
                )
            } else when (manager.role) {
                TogetherListenManager.Role.HOST -> {
                    if (manager.mode == TogetherListenManager.Mode.P2P) {
                        P2PHostContent(
                            manager = manager,
                            answerInput = answerInput,
                            onAnswerInputChange = { answerInput = it },
                            onScanAnswer = { launchScan(ScanTarget.ANSWER) },
                            onPickAnswerImage = { launchGallery(ScanTarget.ANSWER) },
                            onInviteMore = {
                                haptics.performAuraConfirm()
                                answerInput = ""
                                manager.inviteMoreP2PGuests()
                            },
                            onConnect = {
                                if (answerInput.isBlank()) {
                                    Toast.makeText(context, "请先粘贴或扫描朋友发回的应答码", Toast.LENGTH_SHORT).show()
                                } else {
                                    haptics.performAuraConfirm()
                                    manager.acceptP2PAnswer(answerInput.trim())
                                }
                            },
                            onCopyInvite = {
                                copyTogetherSignal(context, manager.p2pLocalSignal, "已复制房主邀请码")
                            },
                            onShareInvite = {
                                shareTogetherSignal(
                                    context = context,
                                    scope = scope,
                                    text = manager.p2pLocalSignal,
                                    title = tr("together_p2p_share_invite_title", "AliveSmusic 跨网一起听邀请"),
                                    message = tr(
                                        "together_p2p_share_invite_message",
                                        "打开 AliveSmusic → 一起听 → 跨网直连 → 加入房间 → 相册，扫描这张二维码加入一起听。",
                                    ),
                                )
                            },
                            onRestart = {
                                haptics.performAuraConfirm()
                                answerInput = ""
                                manager.stopSession()
                                manager.startP2PHost()
                            },
                            onEnd = {
                                haptics.performAuraConfirm()
                                finishHostSession()
                            },
                        )
                    } else {
                        LanHostContent(manager = manager, onEnd = {
                            haptics.performAuraConfirm()
                            finishHostSession()
                        })
                    }
                }

                TogetherListenManager.Role.GUEST -> {
                    if (manager.mode == TogetherListenManager.Mode.P2P) {
                        P2PGuestContent(
                            manager = manager,
                            onCopyAnswer = {
                                copyTogetherSignal(context, manager.p2pLocalSignal, "已复制应答码")
                            },
                            onShareAnswer = {
                                shareTogetherSignal(
                                    context = context,
                                    scope = scope,
                                    text = manager.p2pLocalSignal,
                                    title = tr("together_p2p_share_answer_title", "AliveSmusic 跨网一起听应答码"),
                                    message = tr(
                                        "together_p2p_share_answer_message",
                                        "打开 AliveSmusic → 一起听 → 跨网直连 → 房主「收应答」→ 扫码或相册，识别这张二维码。",
                                    ),
                                )
                            },
                            onLeave = {
                                haptics.performAuraConfirm()
                                inviteInput = ""
                                answerInput = ""
                                manager.stopSession()
                            },
                        )
                    } else {
                        LanGuestContent(manager = manager, onLeave = {
                            haptics.performAuraConfirm()
                            inviteInput = ""
                            answerInput = ""
                            manager.stopSession()
                        })
                    }
                }

                TogetherListenManager.Role.NONE -> {
                    SegmentTabs(
                        labels = listOf(
                            tr("together_tab_p2p", "跨网直连"),
                            tr("together_tab_local", "同一 Wi-Fi"),
                        ),
                        selectedIndex = if (tab == TogetherTab.P2P) 0 else 1,
                        onSelect = { index -> tab = if (index == 0) TogetherTab.P2P else TogetherTab.LOCAL },
                    )
                    if (tab == TogetherTab.P2P) {
                        P2PHomePager(
                            manager = manager,
                            inviteInput = inviteInput,
                            onInviteInputChange = { inviteInput = it },
                            onScanInvite = { launchScan(ScanTarget.INVITE) },
                            onPickInvite = { launchGallery(ScanTarget.INVITE) },
                            onCreate = {
                                haptics.performAuraConfirm()
                                inviteInput = ""
                                answerInput = ""
                                manager.startP2PHost()
                            },
                            onJoin = { raw ->
                                haptics.performAuraConfirm()
                                manager.joinP2PWithOffer(raw)
                            },
                        )
                    } else {
                        LocalHomeContent(
                            manager = manager,
                            onCreate = {
                                haptics.performAuraConfirm()
                                withPermission { manager.startHost() }
                            },
                            onScan = {
                                haptics.performAuraConfirm()
                                withPermission { manager.startScan() }
                            },
                            onJoinRoom = { room ->
                                haptics.performAuraConfirm()
                                withPermission { manager.join(room) }
                            },
                            onJoinByCode = { code ->
                                haptics.performAuraConfirm()
                                withPermission { manager.joinLanByCode(code) }
                            },
                            onScanQr = {
                                haptics.performAuraConfirm()
                                launchScan(ScanTarget.LAN)
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

/* -------------------------------------- 首页（未加入房间） -------------------------------------- */

@Composable
private fun P2PHomePager(
    manager: TogetherListenManager,
    inviteInput: String,
    onInviteInputChange: (String) -> Unit,
    onScanInvite: () -> Unit,
    onPickInvite: () -> Unit,
    onCreate: () -> Unit,
    onJoin: (String) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val page by remember { derivedStateOf { pagerState.currentPage } }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PageTabs(
            labels = listOf(
                tr("together_home_page_join", "加入房间"),
                tr("together_home_page_create", "创建房间"),
            ),
            selectedIndex = page,
            onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
        )
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { index ->
            if (index == 0) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                tr("together_p2p_join_title_short", "我是朋友"),
                                color = TogetherInk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            Text(
                                tr("together_p2p_join_subtitle", "粘贴房主发来的邀请码，或直接扫码 / 从相册识别。"),
                                color = TogetherSubInk,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                            )
                            SignalField(
                                value = inviteInput,
                                onValueChange = onInviteInputChange,
                                placeholder = tr("together_p2p_invite_hint", "粘贴邀请码 aura-together:1:…"),
                                onPaste = {
                                    readTogetherSignalFromClipboard(context)?.let(onInviteInputChange)
                                },
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                PillButton(
                                    text = tr("together_p2p_scan_invite", "扫码"),
                                    primary = false,
                                    modifier = Modifier.weight(1f),
                                    onClick = onScanInvite,
                                )
                                PillButton(
                                    text = tr("together_p2p_pick_image", "相册"),
                                    primary = false,
                                    modifier = Modifier.weight(1f),
                                    onClick = onPickInvite,
                                )
                            }
                            PillButton(
                                text = tr("together_p2p_join", "加入房间"),
                                primary = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    val raw = inviteInput.trim()
                                    if (raw.isEmpty()) {
                                        Toast.makeText(context, "请先粘贴邀请码、扫码或从相册选图", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onJoin(raw)
                                    }
                                },
                            )
                        }
                    }
                    AnimatedMessage(manager.statusMessage, warn = true)
                }
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                tr("together_p2p_create_title_short", "我是房主"),
                                color = TogetherInk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                            Text(
                                tr("together_p2p_create_subtitle", "生成邀请码发给朋友；朋友回传应答码后，粘贴或扫码即可直连。"),
                                color = TogetherSubInk,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                MiniStep("1", tr("together_p2p_step_short_invite", "发邀请"), Modifier.weight(1f))
                                MiniStep("2", tr("together_p2p_step_short_answer", "收应答"), Modifier.weight(1f))
                                MiniStep("3", tr("together_p2p_step_short_connected", "直连"), Modifier.weight(1f))
                            }
                            PillButton(
                                text = tr("together_p2p_create_short", "创建跨网房间"),
                                primary = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onCreate,
                            )
                        }
                    }
                    AnimatedMessage(manager.statusMessage, warn = true)
                }
            }
        }
        ScopeNote(
            tr(
                "together_p2p_scope_note_short",
                "仅同步在线歌曲；点对点直连不经过服务器，部分企业/校园网可能无法直连。",
            ),
        )
    }
}

@Composable
private fun LocalHomeContent(
    manager: TogetherListenManager,
    onCreate: () -> Unit,
    onScan: () -> Unit,
    onJoinRoom: (TogetherRoom) -> Unit,
    onJoinByCode: (String) -> Unit,
    onScanQr: () -> Unit,
) {
    var roomCodeInput by remember { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SurfaceCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tr("together_local_title", "同一 Wi-Fi 一起听"),
                    color = TogetherInk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Text(
                    tr("together_local_subtitle", "房主创建房间，朋友输入 6 位房号、扫码或搜索附近房间加入。"),
                    color = TogetherSubInk,
                    fontSize = 11.5.sp,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        text = tr("together_create", "创建房间"),
                        primary = true,
                        modifier = Modifier.weight(1f),
                        onClick = onCreate,
                    )
                    PillButton(
                        text = if (manager.scanning) tr("together_scanning", "搜索中…") else tr("together_scan", "搜索附近房间"),
                        primary = false,
                        modifier = Modifier.weight(1f),
                        onClick = onScan,
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LanCodeField(
                        value = roomCodeInput,
                        onValueChange = { roomCodeInput = it.filter(Char::isDigit).take(6) },
                        modifier = Modifier.weight(1f),
                    )
                    PillButton(
                        text = tr("together_join_short", "加入"),
                        primary = false,
                        modifier = Modifier.width(68.dp),
                        onClick = { onJoinByCode(roomCodeInput) },
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextLinkButton(
                        text = tr("together_scan_room_qr", "扫描房间二维码加入"),
                        onClick = onScanQr,
                    )
                }
            }
        }
        AnimatedMessage(manager.statusMessage)
        if (manager.discovered.isNotEmpty()) {
            SurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        tr("together_nearby", "附近的房间"),
                        color = TogetherInk,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                    manager.discovered.forEach { room ->
                        RoomRow(room) { onJoinRoom(room) }
                    }
                }
            }
        }
        ScopeNote(
            tr(
                "together_scope_note_short",
                "仅同步在线歌曲；需要允许附近设备 / 本地网络权限。",
            ),
        )
    }
}

/* -------------------------------------- 跨网 · 房主 -------------------------------------- */

@Composable
private fun P2PHostContent(
    manager: TogetherListenManager,
    answerInput: String,
    onAnswerInputChange: (String) -> Unit,
    onScanAnswer: () -> Unit,
    onPickAnswerImage: () -> Unit,
    onInviteMore: () -> Unit,
    onConnect: () -> Unit,
    onCopyInvite: () -> Unit,
    onShareInvite: () -> Unit,
    onRestart: () -> Unit,
    onEnd: () -> Unit,
) {
    val guestCount = manager.p2pGuestCount
    val pendingStage = manager.p2pPendingStage
    P2PHeader(
        title = tr("together_p2p_host_title", "跨网一起听 · 房主"),
        subtitle = if (guestCount > 0) {
            tr("together_p2p_room_multi_short", "点对点直连 · %d 位朋友在线").format(guestCount)
        } else {
            tr("together_p2p_room_code_short", "点对点直连 · 不经过服务器")
        },
        roomCode = manager.roomCode,
    )
    if (guestCount > 0) {
        P2PHostConnected(
            manager = manager,
            answerInput = answerInput,
            onAnswerInputChange = onAnswerInputChange,
            onScanAnswer = onScanAnswer,
            onPickAnswerImage = onPickAnswerImage,
            onInviteMore = onInviteMore,
            onConnect = onConnect,
            onCopyInvite = onCopyInvite,
            onShareInvite = onShareInvite,
            onEnd = onEnd,
        )
        return
    }

    val stage = if (pendingStage != TogetherListenManager.P2PStage.IDLE) pendingStage else manager.p2pStage
    when (stage) {
        TogetherListenManager.P2PStage.HOST_CREATING -> {
            GeneratingCard(
                title = tr("together_p2p_generating_invite_short", "正在生成邀请码…"),
                subtitle = tr("together_p2p_generating_hint", "正在收集直连地址，通常 1 秒左右完成"),
            )
            TextLinkButton(tr("together_end", "结束一起听"), onEnd)
        }

        TogetherListenManager.P2PStage.FAILED -> {
            ErrorCard(
                title = tr("together_p2p_fail_title", "连接未建立"),
                message = manager.statusMessage.ifBlank { tr("together_p2p_fail_default", "跨网直连未能建立") },
                hint = tr("together_p2p_fail_hint", "可以重新生成邀请；如仍无法直连，请让朋友切换 Wi-Fi/移动网络后再试。"),
            )
            PillButton(
                text = tr("together_p2p_restart", "重新生成跨网邀请"),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = onRestart,
            )
            TextLinkButton(tr("together_end", "结束一起听"), onEnd)
        }

        TogetherListenManager.P2PStage.HOST_CONNECTING -> {
            GeneratingCard(
                title = tr("together_p2p_connecting_title", "正在连接朋友…"),
                subtitle = tr("together_p2p_connecting_hint", "应答码已收到，正在建立点对点直连，请稍候"),
            )
            TextLinkButton(tr("together_end", "结束一起听"), onEnd)
        }

        else -> {
            P2PHostInvitePager(
                manager = manager,
                answerInput = answerInput,
                onAnswerInputChange = onAnswerInputChange,
                onScanAnswer = onScanAnswer,
                onPickAnswerImage = onPickAnswerImage,
                onConnect = onConnect,
                onCopyInvite = onCopyInvite,
                onShareInvite = onShareInvite,
                onEnd = onEnd,
            )
        }
    }
}

@Composable
private fun P2PHostInvitePager(
    manager: TogetherListenManager,
    answerInput: String,
    onAnswerInputChange: (String) -> Unit,
    onScanAnswer: () -> Unit,
    onPickAnswerImage: () -> Unit,
    onConnect: () -> Unit,
    onCopyInvite: () -> Unit,
    onShareInvite: () -> Unit,
    onEnd: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val page by remember { derivedStateOf { pagerState.currentPage } }
    val connecting = manager.p2pPendingStage == TogetherListenManager.P2PStage.HOST_CONNECTING

    PageTabs(
        labels = listOf(
            tr("together_p2p_page_invite", "1 邀请码"),
            tr("together_p2p_page_answer", "2 收应答"),
        ),
        selectedIndex = page,
        onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
    )
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { index ->
        if (index == 0) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (manager.p2pLocalSignal.isNotBlank()) {
                    SignalCard(
                        title = tr("together_p2p_invite_ready", "邀请已生成"),
                        badge = inviteCountdownBadgeText(
                            manager.inviteExpiresAtUptime,
                            tr("together_p2p_invite_badge", "发给朋友"),
                        ),
                        signal = manager.p2pLocalSignal,
                        primaryText = tr("together_p2p_share_invite", "分享邀请"),
                        onPrimary = onShareInvite,
                        secondaryText = tr("together_p2p_copy_short", "复制"),
                        onSecondary = onCopyInvite,
                    )
                } else {
                    GeneratingCard(
                        title = tr("together_p2p_wait_signal", "正在生成邀请，请稍候…"),
                        subtitle = tr("together_p2p_generating_hint", "正在收集直连地址，通常 1 秒左右完成"),
                    )
                }
                ScopeNote(
                    tr(
                        "together_p2p_invite_pager_hint",
                        "朋友回传应答码后，切到「收应答」粘贴或扫码即可直连。",
                    ),
                )
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AnswerInputPanel(
                    answerInput = answerInput,
                    onAnswerInputChange = onAnswerInputChange,
                    onScanAnswer = onScanAnswer,
                    onPickAnswerImage = onPickAnswerImage,
                    onConnect = onConnect,
                    connecting = connecting,
                )
                AnimatedMessage(manager.statusMessage, warn = true)
            }
        }
    }
    TextLinkButton(tr("together_end", "结束一起听"), onEnd)
}

@Composable
private fun P2PHostConnected(
    manager: TogetherListenManager,
    answerInput: String,
    onAnswerInputChange: (String) -> Unit,
    onScanAnswer: () -> Unit,
    onPickAnswerImage: () -> Unit,
    onInviteMore: () -> Unit,
    onConnect: () -> Unit,
    onCopyInvite: () -> Unit,
    onShareInvite: () -> Unit,
    onEnd: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val page by remember { derivedStateOf { pagerState.currentPage } }
    val guestCount = manager.p2pGuestCount
    val pendingStage = manager.p2pPendingStage
    val previousPending = remember { mutableStateOf(pendingStage) }
    val haptics = LocalHapticFeedback.current
    var pendingKick by remember { mutableStateOf<TogetherMember?>(null) }

    LaunchedEffect(page) {
        if (page != 0) pendingKick = null
    }

    // 新朋友连上后待邀请阶段回到 IDLE：自动滑回「房间」，让房主立刻看到新成员。
    LaunchedEffect(pendingStage) {
        if (previousPending.value != TogetherListenManager.P2PStage.IDLE &&
            pendingStage == TogetherListenManager.P2PStage.IDLE
        ) {
            pagerState.animateScrollToPage(0)
        }
        previousPending.value = pendingStage
    }

    PageTabs(
        labels = listOf(
            tr("together_p2p_page_room", "房间"),
            tr("together_p2p_page_add_friend", "添加朋友") + " $guestCount/$TOGETHER_MAX_P2P_GUESTS",
        ),
        selectedIndex = page,
        onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
    )
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { index ->
        if (index == 0) {
            val invitationActive = pendingStage != TogetherListenManager.P2PStage.IDLE
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(TogetherSuccess))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                tr("together_p2p_host_multi_connected", "已跨网直连 · %d 人一起听").format(guestCount + 1),
                                color = TogetherInk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                            )
                        }
                        Text(
                            tr(
                                "together_p2p_host_multi_hint_short",
                                "你控制播放；朋友可以暂停/播放，点歌会加入你的下一首。",
                            ),
                            color = TogetherSubInk,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                        )
                        MemberGrid(
                            members = manager.members,
                            roomPaused = manager.roomPaused,
                            onRemoveMember = { member -> pendingKick = member },
                        )
                    }
                }
                pendingKick?.takeIf { target ->
                    manager.members.any { it.id == target.id && !it.isHost }
                }?.let { target ->
                    KickConfirmCard(
                        name = target.name.ifBlank { "朋友" },
                        onCancel = { pendingKick = null },
                        onConfirm = {
                            pendingKick = null
                            haptics.performAuraConfirm()
                            manager.kickP2PGuest(target.id)
                        },
                    )
                }
                AnimatedMessage(manager.statusMessage)
                if (guestCount >= TOGETHER_MAX_P2P_GUESTS) {
                    SurfaceCard(contentPadding = 12.dp) {
                        Text(
                            tr("together_p2p_room_full", "房间已满：最多 1 位房主 + %d 位朋友").format(TOGETHER_MAX_P2P_GUESTS),
                            color = TogetherSubInk,
                            fontSize = 12.sp,
                        )
                    }
                    PillButton(
                        text = tr("together_end", "结束一起听"),
                        primary = false,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = onEnd,
                    )
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton(
                            text = if (invitationActive) {
                                tr("together_p2p_view_invitation", "查看新朋友邀请")
                            } else {
                                tr("together_p2p_invite_more", "邀请新朋友")
                            },
                            primary = true,
                            modifier = Modifier.weight(1.2f),
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(1) }
                                if (!invitationActive) onInviteMore()
                            },
                        )
                        PillButton(
                            text = tr("together_end", "结束一起听"),
                            primary = false,
                            modifier = Modifier.weight(0.8f),
                            onClick = onEnd,
                        )
                    }
                }
            }
        } else {
            HostAddFriendPage(
                manager = manager,
                answerInput = answerInput,
                onAnswerInputChange = onAnswerInputChange,
                onScanAnswer = onScanAnswer,
                onPickAnswerImage = onPickAnswerImage,
                onInviteMore = onInviteMore,
                onConnect = onConnect,
                onCopyInvite = onCopyInvite,
                onShareInvite = onShareInvite,
            )
        }
    }
}

@Composable
private fun HostAddFriendPage(
    manager: TogetherListenManager,
    answerInput: String,
    onAnswerInputChange: (String) -> Unit,
    onScanAnswer: () -> Unit,
    onPickAnswerImage: () -> Unit,
    onInviteMore: () -> Unit,
    onConnect: () -> Unit,
    onCopyInvite: () -> Unit,
    onShareInvite: () -> Unit,
) {
    val guestCount = manager.p2pGuestCount
    val pendingStage = manager.p2pPendingStage
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (pendingStage) {
            TogetherListenManager.P2PStage.HOST_CREATING -> {
                GeneratingCard(
                    title = tr("together_p2p_generating_invite_short", "正在生成邀请码…"),
                    subtitle = tr("together_p2p_generating_new_friend_hint", "正在为下一位朋友收集直连地址，通常 1 秒左右完成"),
                )
            }

            TogetherListenManager.P2PStage.HOST_CONNECTING -> {
                GeneratingCard(
                    title = tr("together_p2p_connecting_new_friend_title", "正在连接新朋友…"),
                    subtitle = tr("together_p2p_connecting_new_friend_hint", "新朋友的应答码已收到，正在建立点对点直连，请稍候"),
                )
            }

            TogetherListenManager.P2PStage.HOST_WAITING_ANSWER -> {
                if (manager.p2pLocalSignal.isNotBlank()) {
                    SignalCard(
                        title = tr("together_p2p_invite_ready", "邀请已生成"),
                        badge = inviteCountdownBadgeText(
                            manager.inviteExpiresAtUptime,
                            tr("together_p2p_invite_badge", "发给朋友"),
                        ),
                        signal = manager.p2pLocalSignal,
                        primaryText = tr("together_p2p_share_invite", "分享邀请"),
                        onPrimary = onShareInvite,
                        secondaryText = tr("together_p2p_copy_short", "复制"),
                        onSecondary = onCopyInvite,
                    )
                } else {
                    GeneratingCard(
                        title = tr("together_p2p_wait_signal", "正在生成邀请，请稍候…"),
                        subtitle = tr("together_p2p_generating_hint", "正在收集直连地址，通常 1 秒左右完成"),
                    )
                }
                AnswerInputPanel(
                    answerInput = answerInput,
                    onAnswerInputChange = onAnswerInputChange,
                    onScanAnswer = onScanAnswer,
                    onPickAnswerImage = onPickAnswerImage,
                    onConnect = onConnect,
                    connecting = false,
                )
                AnimatedMessage(manager.statusMessage, warn = true)
            }

            TogetherListenManager.P2PStage.FAILED -> {
                ErrorCard(
                    title = tr("together_p2p_new_friend_fail_title", "新朋友邀请未建立"),
                    message = manager.statusMessage.ifBlank { tr("together_p2p_fail_default", "跨网直连未能建立") },
                    hint = tr("together_p2p_new_friend_fail_hint", "已在线的朋友不受影响；可以重新生成一份新邀请。"),
                )
                PillButton(
                    text = tr("together_p2p_retry_new_friend", "重试邀请新朋友"),
                    primary = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onInviteMore,
                )
            }

            else -> {
                if (guestCount >= TOGETHER_MAX_P2P_GUESTS) {
                    SurfaceCard(contentPadding = 12.dp) {
                        Text(
                            tr("together_p2p_room_full", "房间已满：最多 1 位房主 + %d 位朋友").format(TOGETHER_MAX_P2P_GUESTS),
                            color = TogetherSubInk,
                            fontSize = 12.sp,
                        )
                    }
                } else {
                    SurfaceCard {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                tr("together_p2p_invite_more", "邀请新朋友"),
                                color = TogetherInk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                            )
                            Text(
                                tr("together_p2p_invite_more_hint", "每位新朋友都需要一份新的邀请码；已有朋友会继续一起听。"),
                                color = TogetherSubInk,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                            )
                            PillButton(
                                text = tr("together_p2p_invite_more_action", "生成新朋友邀请"),
                                primary = true,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = onInviteMore,
                            )
                        }
                    }
                }
                AnimatedMessage(manager.statusMessage.ifBlank { "" })
            }
        }
    }
}

@Composable
private fun AnswerInputPanel(
    answerInput: String,
    onAnswerInputChange: (String) -> Unit,
    onScanAnswer: () -> Unit,
    onPickAnswerImage: () -> Unit,
    onConnect: () -> Unit,
    connecting: Boolean,
) {
    val context = LocalContext.current
    SurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tr("together_p2p_answer_title", "粘贴或扫描朋友的应答码"),
                color = TogetherInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
            )
            SignalField(
                value = answerInput,
                onValueChange = onAnswerInputChange,
                placeholder = tr("together_p2p_answer_hint", "粘贴朋友发回的应答码 aura-together:1:…"),
                onPaste = {
                    readTogetherSignalFromClipboard(context)?.let(onAnswerInputChange)
                },
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(
                    text = tr("together_p2p_scan_answer_short", "扫码"),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    enabled = !connecting,
                    onClick = onScanAnswer,
                )
                PillButton(
                    text = tr("together_p2p_pick_image", "相册"),
                    primary = false,
                    modifier = Modifier.weight(1f),
                    enabled = !connecting,
                    onClick = onPickAnswerImage,
                )
            }
            PillButton(
                text = if (connecting) tr("together_p2p_connecting", "连接中…") else tr("together_p2p_connect", "连接"),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !connecting,
                onClick = onConnect,
            )
        }
    }
}

/* -------------------------------------- 跨网 · 朋友 -------------------------------------- */

@Composable
private fun P2PGuestContent(
    manager: TogetherListenManager,
    onCopyAnswer: () -> Unit,
    onShareAnswer: () -> Unit,
    onLeave: () -> Unit,
) {
    val stage = manager.p2pStage
    P2PHeader(
        title = tr("together_p2p_guest_title", "跨网一起听 · 朋友"),
        subtitle = tr("together_p2p_guest_room_short", "房主：%s").format(manager.hostName.ifBlank { "房主" }),
        roomCode = manager.roomCode,
    )
    when (stage) {
        TogetherListenManager.P2PStage.GUEST_CREATING_ANSWER -> {
            GeneratingCard(
                title = tr("together_p2p_generating_answer_short", "正在生成应答码…"),
                subtitle = tr("together_p2p_generating_answer_hint", "已读取房主邀请，通常 1 秒左右完成"),
            )
            TextLinkButton(tr("together_back", "返回"), onLeave)
        }

        TogetherListenManager.P2PStage.GUEST_ANSWER_READY -> {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (manager.p2pLocalSignal.isNotBlank()) {
                    SignalCard(
                        title = tr("together_p2p_answer_ready", "应答码已生成"),
                        badge = tr("together_p2p_answer_badge", "发回房主"),
                        signal = manager.p2pLocalSignal,
                        primaryText = tr("together_p2p_share_answer", "分享应答"),
                        onPrimary = onShareAnswer,
                        secondaryText = tr("together_p2p_copy_short", "复制"),
                        onSecondary = onCopyAnswer,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingDot(TogetherSuccess)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tr("together_p2p_waiting_host", "等待房主粘贴应答码连接…"),
                            color = TogetherSubInk,
                            fontSize = 12.sp,
                        )
                    }
                    ScopeNote(tr("together_p2p_answer_help_short", "把应答码发给房主；房主连接前请保持本页面打开。"))
                } else {
                    GeneratingCard(
                        title = tr("together_p2p_wait_signal", "正在生成应答，请稍候…"),
                        subtitle = tr("together_p2p_generating_answer_hint", "已读取房主邀请，通常 1 秒左右完成"),
                    )
                }
                AnimatedMessage(manager.statusMessage, warn = true)
                TextLinkButton(tr("together_back", "返回"), onLeave)
            }
        }

        TogetherListenManager.P2PStage.CONNECTED -> {
            P2PGuestConnected(manager = manager, onLeave = onLeave)
        }

        else -> {
            val kicked = manager.statusMessage.startsWith("你已被房主移出")
            ErrorCard(
                title = if (kicked) tr("together_p2p_kicked_title", "已被房主移出") else tr("together_p2p_fail_title", "连接未建立"),
                message = manager.statusMessage.ifBlank { tr("together_p2p_fail_default_guest", "加入跨网房间失败") },
                hint = if (kicked) {
                    tr("together_p2p_kicked_hint", "如还想继续一起听，请让房主重新发送新的邀请。")
                } else {
                    tr("together_p2p_fail_hint", "可以返回重新粘贴房主邀请；如仍无法直连，请切换 Wi-Fi/移动网络后再试。")
                },
            )
            PillButton(
                text = if (kicked) tr("together_back", "返回") else tr("together_back_retry", "返回重试"),
                primary = true,
                modifier = Modifier.fillMaxWidth(),
                onClick = onLeave,
            )
        }
    }
}

@Composable
private fun P2PGuestConnected(
    manager: TogetherListenManager,
    onLeave: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { 2 })
    val scope = rememberCoroutineScope()
    val page by remember { derivedStateOf { pagerState.currentPage } }
    var pickerQuery by remember { mutableStateOf("") }

    PageTabs(
        labels = listOf(
            tr("together_p2p_page_room", "房间"),
            tr("together_p2p_page_pick", "点歌"),
        ),
        selectedIndex = page,
        onSelect = { index -> scope.launch { pagerState.animateScrollToPage(index) } },
    )
    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxWidth()) { index ->
        if (index == 0) {
            val nowText = when {
                manager.remoteLocalOnly -> tr("together_local_only", "房主正在播放本地歌曲，暂不支持一起听")
                manager.remoteSongTitle.isNotBlank() -> tr("together_now_playing", "正在播放 · %s").format(manager.remoteSongTitle)
                else -> tr("together_waiting_song", "等待房主播放歌曲…")
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SurfaceCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(TogetherSuccess))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                nowText,
                                color = if (manager.remoteLocalOnly) TogetherWarn else TogetherInk,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text(
                            tr("together_p2p_guest_connected_short", "已加入一起听 · 可暂停/播放，点歌加入下一首。"),
                            color = TogetherSubInk,
                            fontSize = 11.5.sp,
                        )
                        MemberGrid(manager.members, roomPaused = manager.roomPaused)
                    }
                }
                AnimatedMessage(manager.statusMessage)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillButton(
                        text = if (manager.remotePlaying) tr("together_p2p_guest_pause", "暂停") else tr("together_p2p_guest_play", "播放"),
                        primary = true,
                        modifier = Modifier.weight(1f),
                        onClick = { manager.requestGuestTogglePlayback() },
                    )
                    PillButton(
                        text = tr("together_leave", "退出房间"),
                        primary = false,
                        modifier = Modifier.weight(1f),
                        onClick = onLeave,
                    )
                }
            }
        } else {
            GuestPickPage(
                manager = manager,
                query = pickerQuery,
                onQueryChange = { pickerQuery = it },
                onPicked = {
                    pickerQuery = ""
                    scope.launch { pagerState.animateScrollToPage(0) }
                },
            )
        }
    }
}

@Composable
private fun GuestPickPage(
    manager: TogetherListenManager,
    query: String,
    onQueryChange: (String) -> Unit,
    onPicked: () -> Unit,
) {
    val trimmedQuery = query.trim()
    // 进入点歌页时如果保留了上次关键词，重新触发一次搜索；离开页面时取消并清理专用搜索状态。
    LaunchedEffect(Unit) {
        if (trimmedQuery.isNotEmpty()) manager.searchGuestPickSongs(trimmedQuery)
    }
    DisposableEffect(manager) {
        onDispose { manager.clearGuestPickSearch() }
    }
    SurfaceCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                tr("together_p2p_pick_title", "点歌 · 加入房主下一首"),
                color = TogetherInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.5.sp,
            )
            Text(
                tr("together_p2p_pick_song_hint_short", "仅支持在线歌曲，点歌会排在房主当前播放的下一首。"),
                color = TogetherSubInk,
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
            )
            SignalField(
                value = query,
                onValueChange = { value ->
                    onQueryChange(value)
                    manager.searchGuestPickSongs(value)
                },
                placeholder = tr("together_p2p_pick_song_search", "搜索歌名或歌手，在线搜索"),
            )
            when {
                trimmedQuery.isEmpty() -> {
                    val allLocal = manager.guestPickCandidates("")
                    val candidates = allLocal.take(5)
                    if (candidates.isEmpty()) {
                        Text(
                            tr("together_p2p_pick_local_empty", "本机暂无可点播的在线歌曲；输入歌名或歌手可搜索在线歌曲。"),
                            color = TogetherSubInk,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            candidates.forEach { song ->
                                SongPickRow(song) {
                                    manager.requestGuestQueueNext(song)
                                    onPicked()
                                }
                            }
                        }
                        if (allLocal.size > candidates.size) {
                            Text(
                                tr("together_p2p_pick_more_hint", "仅显示前 5 首，输入歌名或歌手可搜索更多。"),
                                color = TogetherSubInk.copy(alpha = 0.8f),
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                }

                manager.guestPickSearching -> {
                    Row(
                        Modifier.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PulsingDot(TogetherInk, 8.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            tr("together_p2p_pick_searching", "正在搜索在线歌曲…"),
                            color = TogetherSubInk,
                            fontSize = 12.sp,
                        )
                    }
                }

                !manager.guestPickSearchError.isNullOrBlank() -> {
                    Text(
                        manager.guestPickSearchError.orEmpty(),
                        color = TogetherWarn,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }

                else -> {
                    val allResults = manager.guestPickSearchResults
                    val candidates = allResults.take(5)
                    if (candidates.isEmpty()) {
                        Text(
                            tr("together_p2p_pick_search_empty", "没有找到「%s」相关在线歌曲，换个关键词试试。").format(trimmedQuery),
                            color = TogetherSubInk,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            candidates.forEach { song ->
                                SongPickRow(song) {
                                    manager.requestGuestQueueNext(song)
                                    onPicked()
                                }
                            }
                        }
                        if (allResults.size > candidates.size) {
                            Text(
                                tr("together_p2p_pick_search_more_hint", "仅显示前 5 条，输入更准确的关键词可缩小范围。"),
                                color = TogetherSubInk.copy(alpha = 0.8f),
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SongPickRow(song: Song, onClick: () -> Unit) {
    val subtitle = buildString {
        append(song.artist.ifBlank { "未知歌手" })
        if (song.provider.isNotBlank()) {
            append(" · ")
            append(togetherProviderLabel(song.provider))
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TogetherCardSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                color = TogetherInk,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                color = TogetherSubInk,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(TogetherInk.copy(alpha = 0.07f))
                .padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Text(
                tr("together_p2p_pick_song_action_next", "下一首"),
                color = TogetherInk,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

private fun togetherProviderLabel(provider: String): String = when (provider.trim().lowercase()) {
    "netease" -> "网易云"
    "qq" -> "QQ音乐"
    "kugou" -> "酷狗"
    "bilibili" -> "哔哩"
    "soda" -> "汽水"
    "bodian" -> "波点"
    "kuwo" -> "酷我"
    else -> provider.trim().ifBlank { "在线" }
}

/* -------------------------------------- 同一 Wi-Fi · 房主 / 朋友 -------------------------------------- */

@Composable
private fun LanHostContent(
    manager: TogetherListenManager,
    onEnd: () -> Unit,
) {
    var showRoomQr by remember { mutableStateOf(false) }
    Text(
        tr("together_hosting", "你正在主持一起听"),
        color = TogetherInk,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
    )
    RoomCodeBox(manager.roomCode)
    Text(
        if (manager.connected) tr("together_host_active", "朋友可以搜索到房间，或输入房号/扫码加入；你控制播放，成员自动同步。")
        else tr("together_connecting", "正在创建房间…"),
        color = TogetherSubInk,
        fontSize = 11.5.sp,
        lineHeight = 16.sp,
    )
    if (manager.connected && manager.lanRoomQrText.isNotBlank()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextLinkButton(
                text = if (showRoomQr) tr("together_hide_room_qr", "收起房间二维码") else tr("together_show_room_qr", "显示房间二维码"),
                onClick = { showRoomQr = !showRoomQr },
            )
        }
        AnimatedVisibility(visible = showRoomQr) {
            SurfaceCard(contentPadding = 10.dp) {
                SignalQr(manager.lanRoomQrText, maxSize = 152.dp)
                Text(
                    tr("together_room_qr_hint", "同一 Wi-Fi 下，朋友扫码即可直接加入房间"),
                    color = TogetherSubInk,
                    fontSize = 10.5.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
    }
    AnimatedMessage(manager.statusMessage, warn = true)
    if (manager.remoteSongTitle.isNotBlank()) {
        NowPlayingLine(tr("together_now_playing", "正在播放 · %s").format(manager.remoteSongTitle))
    }
    if (manager.members.isNotEmpty()) {
        SurfaceCard(contentPadding = 10.dp) {
            MemberGrid(manager.members, roomPaused = manager.roomPaused)
        }
    }
    PillButton(
        text = tr("together_end", "结束一起听"),
        primary = false,
        modifier = Modifier.fillMaxWidth(),
        onClick = onEnd,
    )
}

@Composable
private fun LanGuestContent(
    manager: TogetherListenManager,
    onLeave: () -> Unit,
) {
    Text(
        when {
            manager.connected -> tr("together_joined", "已加入一起听房间 %s").format(manager.roomCode)
            manager.statusMessage.startsWith("连接已断开") -> tr("together_closed", "房间已关闭")
            manager.statusMessage.startsWith("正在连接房间（重连") -> "正在重连房间…"
            else -> tr("together_connecting", "正在连接房间…")
        },
        color = TogetherInk,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
    )
    AnimatedMessage(manager.statusMessage, warn = !manager.connected)
    if (manager.connected) {
        val nowText = when {
            manager.remoteLocalOnly -> tr("together_local_only", "房主正在播放本地歌曲，暂不支持一起听")
            manager.remoteSongTitle.isNotBlank() -> tr("together_now_playing", "正在播放 · %s").format(manager.remoteSongTitle)
            else -> tr("together_waiting_song", "等待房主播放歌曲…")
        }
        NowPlayingLine(nowText, warn = manager.remoteLocalOnly)
        Text(
            tr("together_guest_hint", "播放由房主控制，本机保持同步。"),
            color = TogetherSubInk,
            fontSize = 11.5.sp,
        )
    }
    if (manager.members.isNotEmpty()) {
        SurfaceCard(contentPadding = 10.dp) {
            MemberGrid(manager.members, roomPaused = manager.roomPaused)
        }
    }
    PillButton(
        text = if (manager.connected) tr("together_leave", "退出房间") else tr("together_back", "返回"),
        primary = false,
        modifier = Modifier.fillMaxWidth(),
        onClick = onLeave,
    )
}

@Composable
private fun NowPlayingLine(text: String, warn: Boolean = false) {
    SurfaceCard(contentPadding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (warn) TogetherWarn else TogetherSuccess),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                color = if (warn) TogetherWarn else TogetherInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/* -------------------------------------- 通用组件 -------------------------------------- */

@Composable
private fun SegmentTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.42f))
            .border(1.dp, TogetherCardBorder, RoundedCornerShape(18.dp))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val bg by animateColorAsState(if (selected) TogetherInk else Color.Transparent, tween(180), label = "togetherSegBg")
            val fg by animateColorAsState(if (selected) Color.White else TogetherSubInk, tween(180), label = "togetherSegFg")
            Box(
                Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(bg)
                    .clickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(label, color = fg, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PageTabs(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    Row(Modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val fg by animateColorAsState(
                if (selected) TogetherInk else TogetherSubInk.copy(alpha = 0.78f),
                tween(160),
                label = "togetherPageTabFg",
            )
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onSelect(index) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    label,
                    color = fg,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Box(
                    Modifier
                        .width(20.dp)
                        .height(2.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (selected) TogetherInk else Color.Transparent),
                )
            }
        }
    }
}

@Composable
private fun SurfaceCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(TogetherCard)
            .border(1.dp, TogetherCardBorder, RoundedCornerShape(20.dp))
            .padding(contentPadding),
        content = content,
    )
}

@Composable
private fun MiniStep(index: String, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(TogetherCardSoft)
            .padding(horizontal = 6.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(TogetherInk),
            contentAlignment = Alignment.Center,
        ) {
            Text(index, color = Color.White, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(4.dp))
        Text(label, color = TogetherInk, fontSize = 10.5.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ScopeNote(text: String) {
    Text(
        text,
        color = TogetherSubInk.copy(alpha = 0.78f),
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp),
    )
}

@Composable
private fun P2PHeader(title: String, subtitle: String, roomCode: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                color = TogetherInk,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                color = TogetherSubInk,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (roomCode.isNotBlank()) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(Color.White.copy(alpha = 0.58f))
                    .border(1.dp, TogetherCardBorder, RoundedCornerShape(11.dp))
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    roomCode,
                    color = TogetherInk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.5.sp,
                    letterSpacing = 1.2.sp,
                )
            }
        }
    }
}

@Composable
private fun GeneratingCard(title: String, subtitle: String) {
    SurfaceCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PulsingDot(TogetherInk, 9.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = TogetherInk, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp)
                Text(subtitle, color = TogetherSubInk, fontSize = 11.5.sp, lineHeight = 16.sp)
            }
        }
    }
}

@Composable
private fun ErrorCard(title: String, message: String, hint: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFFFFF4E8))
            .border(1.dp, TogetherWarn.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(TogetherWarn))
            Spacer(Modifier.width(8.dp))
            Text(title, color = TogetherInk, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        }
        if (message.isNotBlank()) {
            Text(message, color = TogetherWarn, fontSize = 11.5.sp, lineHeight = 16.sp)
        }
        if (hint.isNotBlank()) {
            Text(hint, color = TogetherSubInk, fontSize = 11.sp, lineHeight = 15.sp)
        }
    }
}

/**
 * 信号卡：二维码单独居中放大，分享与复制并排放在下方，兼顾扫码成功率与操作可达性。
 */
@Composable
private fun SignalCard(
    title: String,
    badge: String,
    signal: String,
    primaryText: String,
    onPrimary: () -> Unit,
    secondaryText: String,
    onSecondary: () -> Unit,
) {
    SurfaceCard {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        var saving by remember(signal) { mutableStateOf(false) }
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(TogetherSuccess))
                Spacer(Modifier.width(6.dp))
                Text(
                    title,
                    color = TogetherInk,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(TogetherCardSoft)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(
                        badge,
                        color = TogetherSubInk,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            SignalQr(signal)
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PillButton(
                    text = primaryText,
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = onPrimary,
                )
                PillButton(
                    text = secondaryText,
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = onSecondary,
                )
            }
            Box(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !saving) {
                        if (saving) return@clickable
                        saving = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                TogetherListenQr.saveShareToGallery(context, signal)
                            }
                            saving = false
                            Toast.makeText(
                                context,
                                if (ok) "二维码已保存到相册" else "保存失败，请改用分享或复制",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (saving) {
                        tr("together_p2p_saving_qr", "正在保存…")
                    } else {
                        tr("together_p2p_save_qr", "保存二维码到相册")
                    },
                    color = TogetherSubInk,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun inviteCountdownBadgeText(expiresAtUptime: Long, base: String): String {
    var now by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    LaunchedEffect(expiresAtUptime) {
        now = SystemClock.uptimeMillis()
        while (expiresAtUptime > 0L && now < expiresAtUptime) {
            delay(1_000L)
            now = SystemClock.uptimeMillis()
        }
    }
    if (expiresAtUptime <= 0L || now >= expiresAtUptime) return base
    val remainSec = ((expiresAtUptime - now + 999L) / 1_000L).coerceAtLeast(1L)
    return "$base · %d:%02d".format(remainSec / 60L, remainSec % 60L)
}

@Composable
private fun AnimatedMessage(text: String, warn: Boolean = false) {
    AnimatedVisibility(
        visible = text.isNotBlank(),
        enter = fadeIn(tween(160)) + expandVertically(tween(180)),
        exit = fadeOut(tween(120)) + shrinkVertically(tween(140)),
    ) {
        if (text.isNotBlank()) {
            Text(
                text,
                color = if (warn) TogetherWarn else TogetherSubInk,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PulsingDot(color: Color, size: Dp = 8.dp) {
    val transition = rememberInfiniteTransition(label = "togetherPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(720), RepeatMode.Reverse),
        label = "togetherPulseAlpha",
    )
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                alpha = pulse
                val scale = 0.84f + 0.26f * pulse
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(color),
    )
}

@Composable
private fun SignalQr(signal: String, maxSize: Dp = 208.dp) {
    var loading by remember(signal) { mutableStateOf(true) }
    val bitmap by produceState<Bitmap?>(initialValue = null, signal) {
        val created = withContext(Dispatchers.Default) { TogetherListenQr.create(signal, 1024) }
        value = created
        loading = false
    }
    BoxWithConstraints(
        Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val qrSize = minOf(maxSize, maxWidth.coerceAtLeast(120.dp))
        Box(
            Modifier
                .size(qrSize)
                .clip(RoundedCornerShape(18.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            when {
                loading -> PulsingDot(TogetherInk.copy(alpha = 0.55f), 10.dp)
                bitmap != null -> Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = "一起听二维码",
                    modifier = Modifier.fillMaxSize().padding(10.dp),
                )
                else -> Text(
                    tr("together_p2p_qr_too_long", "二维码暂不可用，请直接复制文本发送。"),
                    color = TogetherWarn,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(10.dp),
                )
            }
        }
    }
}

@Composable
private fun LanCodeField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = 0.68f))
            .border(1.dp, TogetherInk.copy(alpha = 0.10f), RoundedCornerShape(13.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isBlank()) {
            Text(tr("together_room_code_hint", "输入 6 位房号"), color = TogetherSubInk.copy(alpha = 0.8f), fontSize = 12.sp)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = TextStyle(color = TogetherInk, fontSize = 13.sp, fontWeight = FontWeight.Medium),
            cursorBrush = SolidColor(TogetherInk),
        )
    }
}

@Composable
private fun SignalField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onPaste: (() -> Unit)? = null,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 46.dp, max = 66.dp)
            .clip(RoundedCornerShape(13.dp))
            .background(Color.White.copy(alpha = 0.68f))
            .border(1.dp, TogetherInk.copy(alpha = 0.10f), RoundedCornerShape(13.dp)),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(start = 12.dp, end = if (onPaste != null) 52.dp else 12.dp, top = 8.dp, bottom = 8.dp),
        ) {
            if (value.isBlank()) {
                Text(placeholder, color = TogetherSubInk.copy(alpha = 0.8f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = TogetherInk, fontSize = 11.5.sp, lineHeight = 15.sp),
                cursorBrush = SolidColor(TogetherInk),
            )
        }
        if (onPaste != null) {
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(TogetherInk.copy(alpha = 0.06f))
                    .clickable(onClick = onPaste)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tr("together_p2p_paste_short", "粘贴"),
                    color = TogetherInk,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
private fun RoomCodeBox(roomCode: String) {
    SurfaceCard {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Text(
                roomCode.ifBlank { "------" },
                color = TogetherInk,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                letterSpacing = 5.sp,
            )
        }
    }
}

/**
 * 成员宫格：两人一行，比逐行列表更省高度，也能一眼看到房间里有谁。
 */
@Composable
private fun MemberGrid(
    members: List<TogetherMember>,
    roomPaused: Boolean = false,
    onRemoveMember: ((TogetherMember) -> Unit)? = null,
) {
    if (members.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        members.chunked(2).forEach { rowMembers ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowMembers.forEach { member ->
                    val removeAction = if (!member.isHost && onRemoveMember != null) {
                        { onRemoveMember(member) }
                    } else null
                    MemberCell(member, Modifier.weight(1f), hostPaused = roomPaused, onRemove = removeAction)
                }
                if (rowMembers.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun MemberCell(
    member: TogetherMember,
    modifier: Modifier = Modifier,
    hostPaused: Boolean = false,
    onRemove: (() -> Unit)? = null,
) {
    val displayName = member.name.ifBlank { "朋友" }
    val baseModifier = modifier
        .height(36.dp)
        .clip(RoundedCornerShape(11.dp))
        .background(TogetherCardSoft)
    val cellModifier = if (onRemove != null) baseModifier.clickable(onClick = onRemove) else baseModifier
    Row(
        cellModifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (member.isHost) TogetherInk else Color.White.copy(alpha = 0.82f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    displayName.trim().take(1).uppercase().ifBlank { "友" },
                    color = if (member.isHost) Color.White else TogetherInk,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (member.buffering) TogetherWarn else TogetherSuccess)
                    .border(1.dp, Color.White, CircleShape),
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(
            displayName,
            color = TogetherInk,
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (member.buffering) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(TogetherWarn.copy(alpha = 0.12f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text("缓冲中", color = TogetherWarn, fontSize = 9.sp, fontWeight = FontWeight.Medium)
            }
            if (member.isHost || onRemove != null) Spacer(Modifier.width(4.dp))
        }
        if (member.isHost) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (hostPaused) TogetherWarn.copy(alpha = 0.12f) else TogetherInk.copy(alpha = 0.08f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    if (hostPaused) "房主 · 暂停" else tr("together_host_badge", "房主"),
                    color = if (hostPaused) TogetherWarn else TogetherSubInk,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                )
            }
        } else if (onRemove != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(TogetherWarn.copy(alpha = 0.12f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    tr("together_kick_action", "移除"),
                    color = TogetherWarn,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun KickConfirmCard(name: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFFFFF4E8))
            .border(1.dp, TogetherWarn.copy(alpha = 0.24f), RoundedCornerShape(18.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(TogetherWarn))
            Spacer(Modifier.width(8.dp))
            Text(
                tr("together_kick_confirm_title", "移除朋友「%s」？").format(name),
                color = TogetherInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            tr("together_kick_confirm_hint", "对方会立即退出一起听，其他朋友不受影响。"),
            color = TogetherSubInk,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(
                text = tr("together_cancel", "取消"),
                primary = false,
                modifier = Modifier.weight(1f),
                onClick = onCancel,
            )
            PillButton(
                text = tr("together_kick_confirm_action", "移除"),
                primary = true,
                danger = true,
                modifier = Modifier.weight(1f),
                onClick = onConfirm,
            )
        }
    }
}

@Composable
private fun RoomRow(room: TogetherRoom, onJoin: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onJoin)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                room.hostName.ifBlank { "房主" },
                color = TogetherInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(tr("together_room_code", "房间号 %s").format(room.code), color = TogetherSubInk, fontSize = 11.sp)
        }
        Box(
            Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(TogetherInk)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(tr("together_join", "加入"), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
        }
    }
}

@Composable
internal fun PillButton(
    text: String,
    primary: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(
        if (primary) {
            if (danger) TogetherWarn else TogetherInk
        } else {
            Color.White.copy(alpha = 0.62f)
        },
        tween(160),
        label = "togetherPillBg",
    )
    val alpha by animateFloatAsState(if (enabled) 1f else 0.5f, tween(120), label = "togetherPillAlpha")
    Box(
        modifier
            .alpha(alpha)
            .height(44.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, if (primary) Color.Transparent else TogetherInk.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (primary) Color.White else TogetherInk,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun TextLinkButton(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = TogetherSubInk, fontWeight = FontWeight.Medium, fontSize = 12.5.sp)
    }
}

private fun readTogetherSignalFromClipboard(context: Context): String? {
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val raw = manager.primaryClip?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(context)
        ?.toString()
        ?.takeIf { it.isNotBlank() }
        ?: return null
    val extracted = TogetherP2PSignalCodec.extractEncoded(raw)
    if (extracted != null) return extracted
    Toast.makeText(context, "剪贴板里没有可用的邀请码或应答码", Toast.LENGTH_SHORT).show()
    return null
}

private fun copyTogetherSignal(context: Context, text: String, toastText: String) {
    if (text.isBlank()) return
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    if (manager == null) {
        Toast.makeText(context, "复制失败，请长按文本手动复制", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        manager.setPrimaryClip(ClipData.newPlainText("AliveTogether", text))
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
    }.onFailure {
        Toast.makeText(context, "复制失败，请长按文本手动复制", Toast.LENGTH_SHORT).show()
    }
}

private fun shareTogetherSignal(
    context: Context,
    scope: CoroutineScope,
    text: String,
    title: String,
    message: String,
) {
    if (text.isBlank()) return
    scope.launch {
        val file = withContext(Dispatchers.IO) { TogetherListenQr.createShareFile(context, text) }
        if (file != null) {
            shareTogetherQrFile(context, file, title, message)
        } else {
            shareTogetherSignalText(context, text, title)
        }
    }
}

private fun shareTogetherQrFile(context: Context, file: File, title: String, message: String) {
    val uri = runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.preset-files", file)
    }.getOrNull()
    if (uri == null) {
        Toast.makeText(context, "无法分享二维码，请改用复制", Toast.LENGTH_SHORT).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, message)
        clipData = ClipData.newUri(context.contentResolver, "AliveTogetherQr", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, title).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching {
        context.startActivity(chooser)
    }.onFailure {
        Toast.makeText(context, "无法打开分享，请改用复制", Toast.LENGTH_SHORT).show()
    }
}

private fun shareTogetherSignalText(context: Context, text: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        // 二维码生成失败时保留原始信令文本，确保对方仍可粘贴加入。
        putExtra(Intent.EXTRA_TEXT, "$title\n$text")
    }
    val chooser = Intent.createChooser(send, title)
    if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching {
        context.startActivity(chooser)
    }.onFailure {
        Toast.makeText(context, "无法打开分享，请改用复制", Toast.LENGTH_SHORT).show()
    }
}