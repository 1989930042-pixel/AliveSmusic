package btm.m.auraplayer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.isBilibili
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun formatBilibiliDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val total = ms / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun BilibiliAccountCard(
    model: AuraViewModel,
    onLogin: () -> Unit,
) {
    val account = model.bilibiliAccount
    val loggedIn = model.bilibiliLoggedIn
    SeamlessCard(
        Modifier.fillMaxWidth(),
        cornerRadius = 22.5.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = onLogin,
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(54.dp).clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val avatar = account?.avatar.orEmpty()
                if (avatar.isNotBlank()) {
                    Artwork(avatar, Modifier.fillMaxSize(), circular = true)
                } else {
                    Image(
                        MiuixIcons.Symbol.ContactsCircle.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                    )
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(
                    account?.nickname?.takeIf { it.isNotBlank() }
                        ?: tr("bilibili_login", "登录哔哩哔哩"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (loggedIn) {
                        buildString {
                            append(tr("bilibili_logged_in", "已登录 · 收藏夹与原带字幕可用"))
                            account?.userId?.takeIf { it > 0L }?.let { append(" · $it") }
                        }
                    } else {
                        tr("bilibili_guest_hint", "未登录 · 热门与搜索可播，登录解锁收藏夹和字幕")
                    },
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Image(
                MiuixIcons.Symbol.ChevronForward.toImageVector(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
            )
        }
    }
}

@Composable
private fun BilibiliFolderCard(folder: CloudPlaylist, onClick: () -> Unit) {
    SeamlessCard(
        Modifier.width(142.dp),
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = onClick,
    ) {
        Artwork(
            folder.artwork,
            Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            cornerRadius = 14.dp,
            adaptIrregular = false,
            requestSizePx = PlaylistCoverRequestPx,
        )
        Column(Modifier.padding(10.dp)) {
            Text(
                folder.name,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                tr("bilibili_folder_count", "%d 个视频").format(folder.count),
                fontSize = 11.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun BilibiliFavoritesSection(
    model: AuraViewModel,
    onLogin: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("bilibili_favorites", "我的收藏夹"),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            if (model.bilibiliLoggedIn) {
                Text(
                    tr("refresh", "刷新"),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .clickable { model.refreshBilibiliFavorites(force = true) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
        when {
            !model.bilibiliLoggedIn -> SeamlessCard(
                Modifier.fillMaxWidth(), cornerRadius = 20.dp, insideMargin = PaddingValues(0.dp), onClick = onLogin,
            ) {
                Preference(
                    tr("bilibili_login_for_favorites", "登录 B 站同步收藏夹"),
                    tr("bilibili_login_for_favorites_summary", "扫码登录后可在这里浏览你的 B 站收藏夹"),
                ) { onLogin() }
            }
            model.bilibiliPlaylists.isEmpty() && (model.bilibiliPlaylistsLoading || model.bilibiliPlaylistsFailed) -> Box(
                Modifier.fillMaxWidth().padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                CloudPagingFooter(model.bilibiliPlaylistsLoading, model.bilibiliPlaylistsFailed) {
                    model.refreshBilibiliFavorites(force = true)
                }
            }
            model.bilibiliPlaylists.isEmpty() -> SeamlessCard(
                Modifier.fillMaxWidth(), cornerRadius = 20.dp, insideMargin = PaddingValues(0.dp),
            ) {
                Preference(
                    tr("bilibili_no_favorites", "暂无收藏夹"),
                    tr("bilibili_no_favorites_summary", "在 B 站收藏视频后会同步显示"),
                ) { model.refreshBilibiliFavorites(force = true) }
            }
            else -> LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(model.bilibiliPlaylists, key = { "${it.provider}:${it.remoteId}:${it.id}" }) { folder ->
                    BilibiliFolderCard(folder) { model.openCloudPlaylist(folder) }
                }
            }
        }
    }
}

@Composable
private fun BilibiliVideoCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))) {
            Artwork(
                song.artwork,
                Modifier.fillMaxSize(),
                cornerRadius = 14.dp,
                adaptIrregular = false,
            )
            val duration = formatBilibiliDuration(song.duration)
            if (duration.isNotBlank()) {
                Text(
                    duration,
                    Modifier.align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            song.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            song.artist,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BilibiliPagesDialog(
    pages: List<Song>,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    WindowDialog(true, title = tr("bilibili_select_part", "选择分P"), onDismissRequest = onDismiss) {
        WheelLazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(pages.size, key = { pages[it].key.ifBlank { it.toString() } }) { index ->
                val page = pages[index]
                Preference(
                    title = page.title,
                    summary = formatBilibiliDuration(page.duration).takeIf { it.isNotBlank() },
                ) { onPick(index) }
            }
        }
        GlassDialogButton(onDismiss, Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(tr("cancel", "取消"))
        }
    }
}

@Composable
internal fun BilibiliHomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    login: () -> Unit,
    immersiveTopPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onOverpull: (Float) -> Unit = {},
) {
    val pageMargin = LocalAuraLayout.current.pageMargin
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    var pagesDialog by remember { mutableStateOf<List<Song>?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        if (model.bilibiliHomeSongs.isEmpty()) model.refreshBilibiliHome()
        if (model.bilibiliLoggedIn) model.refreshBilibiliFavorites()
    }
    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshBilibiliHome(force = true)
            model.refreshBilibiliFavorites(force = true)
            snapshotFlow { model.bilibiliHomeLoading || model.bilibiliPlaylistsLoading }.first { !it }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    AuraPullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true },
        modifier = Modifier.fillMaxSize(),
        pullToRefreshState = pullState,
        contentPadding = padding,
        topAppBarScrollBehavior = LocalPageScroll.current,
        color = MiuixTheme.colorScheme.primary,
        refreshTexts = listOf(
            tr("pull_to_refresh", "下拉刷新"),
            tr("release_to_refresh", "松开刷新"),
            tr("refreshing", "正在刷新…"),
            tr("refresh_completed", "刷新完成"),
        ),
    ) {
        WheelLazyColumn(
            modifier = pageContentModifier(),
            state = listState,
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item("bilibili_account") {
                BilibiliAccountCard(model, login)
            }
            if (model.bilibiliLoggedIn) {
                item("bilibili_favorites") {
                    BilibiliFavoritesSection(model, login)
                }
            }
            item("bilibili_hot_header") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("bilibili_hot", "B站热门推荐"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            tr("bilibili_hot_subtitle", "沉浸式封面自动静音播放视频，字幕取自视频原带/AI 字幕"),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Text(
                        tr("refresh", "刷新"),
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .clickable { model.refreshBilibiliHome(force = true) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (model.bilibiliHomeSongs.isEmpty()) {
                item("bilibili_home_empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        CloudPagingFooter(model.bilibiliHomeLoading, model.bilibiliHomeFailed) {
                            model.refreshBilibiliHome(force = true)
                        }
                    }
                }
            } else {
                val rows = (model.bilibiliHomeSongs.size + 1) / 2
                items(rows, key = { "bilibili_row_$it" }, contentType = { "bilibili_home_row" }) { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (column in 0..1) {
                            val index = row * 2 + column
                            val song = model.bilibiliHomeSongs.getOrNull(index)
                            if (song == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                BilibiliVideoCard(
                                    song = song,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            val pages = model.bilibiliPagesFor(song)
                                            if (pages.size > 1) {
                                                pagesDialog = pages
                                            } else {
                                                model.playFromListTap(model.bilibiliHomeSongs, index)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (model.bilibiliHomeHasMore) {
                    item("bilibili_home_more") {
                        CloudPagingFooter(
                            model.bilibiliHomeLoadingMore,
                            model.bilibiliHomeFailed && model.bilibiliHomeSongs.isEmpty(),
                        ) { model.loadMoreBilibiliHome() }
                    }
                }
            }
        }
    }

    pagesDialog?.let { pages ->
        BilibiliPagesDialog(
            pages = pages,
            onDismiss = { pagesDialog = null },
            onPick = { index ->
                pagesDialog = null
                model.play(pages, index)
            },
        )
    }
}

@Composable
internal fun BilibiliHubPage(
    model: AuraViewModel,
    padding: PaddingValues,
    openPage: (String) -> Unit,
) {
    val pageMargin = LocalAuraLayout.current.pageMargin
    val scope = rememberCoroutineScope()
    var pagesDialog by remember { mutableStateOf<List<Song>?>(null) }
    LaunchedEffect(Unit) {
        if (model.bilibiliLoggedIn) model.refreshBilibiliFavorites()
        if (model.bilibiliHomeSongs.isEmpty()) model.refreshBilibiliHome()
    }
    WheelLazyColumn(
        modifier = pageContentModifier(),
        contentPadding = PaddingValues(
            start = pageMargin,
            end = pageMargin,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("bilibili_hub_account") {
            BilibiliAccountCard(model) { openPage("bilibili_login") }
        }
        if (model.bilibiliLoggedIn) {
            item("bilibili_hub_favorites") {
                BilibiliFavoritesSection(model) { openPage("bilibili_login") }
            }
        } else {
            item("bilibili_hub_guest") {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    Preference(
                        tr("bilibili_login", "登录哔哩哔哩"),
                        tr("bilibili_login_summary", "App 内扫码登录，解锁收藏夹、原带字幕/AI 字幕与更高音质"),
                    ) { openPage("bilibili_login") }
                }
            }
        }
        item("bilibili_hub_hot_header") {
            Text(
                tr("bilibili_hot", "B站热门推荐"),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
        if (model.bilibiliHomeSongs.isEmpty()) {
            item("bilibili_hub_hot_empty") {
                Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    CloudPagingFooter(model.bilibiliHomeLoading, model.bilibiliHomeFailed) {
                        model.refreshBilibiliHome(force = true)
                    }
                }
            }
        } else {
            val rows = (model.bilibiliHomeSongs.size + 1) / 2
            items(rows, key = { "bilibili_hub_row_$it" }) { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (column in 0..1) {
                        val index = row * 2 + column
                        val song = model.bilibiliHomeSongs.getOrNull(index)
                        if (song == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            BilibiliVideoCard(
                                song = song,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    scope.launch {
                                        val pages = model.bilibiliPagesFor(song)
                                        if (pages.size > 1) pagesDialog = pages
                                        else model.playFromListTap(model.bilibiliHomeSongs, index)
                                    }
                                },
                            )
                        }
                    }
                }
            }
            if (model.bilibiliHomeHasMore) {
                item("bilibili_hub_hot_more") {
                    CloudPagingFooter(model.bilibiliHomeLoadingMore, false) { model.loadMoreBilibiliHome() }
                }
            }
        }
    }
    pagesDialog?.let { pages ->
        BilibiliPagesDialog(
            pages = pages,
            onDismiss = { pagesDialog = null },
            onPick = { index ->
                pagesDialog = null
                model.play(pages, index)
            },
        )
    }
}

@Composable
internal fun BilibiliLoginPage(
    model: AuraViewModel,
    padding: PaddingValues,
    open: (String) -> Unit = {},
) {
    LaunchedEffect(Unit) {
        if (!model.bilibiliLoggedIn) model.startBilibiliLogin()
    }
    DisposableEffect(Unit) {
        onDispose { model.cancelBilibiliLogin() }
    }
    WheelLazyColumn(
        pageContentModifier(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("bilibili_login_entry") {
            BilibiliAccountCard(model) {}
        }
        if (model.bilibiliLoggedIn) {
            item("bilibili_login_account") {
                Group(tr("bilibili_account", "Bilibili 账号")) {
                    Preference(tr("bilibili_relogin", "重新扫码登录")) {
                        model.logoutBilibili()
                        model.startBilibiliLogin()
                    }
                    Preference(tr("logout", "退出登录")) { model.logoutBilibili() }
                }
            }
        } else {
            item("bilibili_login_panel") {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (model.bilibiliQrUrl.isNotBlank()) {
                            LoginQrImage(base64 = "", url = model.bilibiliQrUrl)
                            Spacer(Modifier.height(12.dp))
                        } else {
                            AuraRefreshIndicator(
                                model.bilibiliLoginMessage.ifBlank { tr("bilibili_qr_loading", "正在获取二维码…") },
                                Modifier.padding(vertical = 28.dp),
                            )
                        }
                        if (model.bilibiliLoginMessage.isNotBlank()) {
                            Text(
                                model.bilibiliLoginMessage,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                            )
                        }
                        if (model.bilibiliLoginMessage.contains(tr("bilibili_qr_expired", "二维码已过期")) ||
                            model.bilibiliLoginMessage.contains("失败")) {
                            GlassDialogButton(
                                { model.startBilibiliLogin() },
                                Modifier.padding(top = 12.dp).fillMaxWidth(),
                            ) { Text(tr("retry", "重新获取")) }
                        } else if (model.bilibiliQrUrl.isNotBlank()) {
                            GlassDialogButton(
                                { model.startBilibiliLogin() },
                                Modifier.padding(top = 12.dp).fillMaxWidth(),
                            ) { Text(tr("refresh_qr", "刷新二维码")) }
                        }
                    }
                }
            }
            item("bilibili_login_tips") {
                Group(tr("bilibili_login_tips_title", "登录后可用")) {
                    Preference(
                        tr("bilibili_login_feature_fav", "收藏夹同步"),
                        tr("bilibili_login_feature_fav_summary", "在首页/收藏页浏览你的 B 站收藏夹"),
                    ) { model.startBilibiliLogin() }
                    Preference(
                        tr("bilibili_login_feature_lyrics", "原带字幕 / AI 字幕"),
                        tr("bilibili_login_feature_lyrics_summary", "优先使用视频原带中文字幕，AI 字幕兜底；无字幕保持纯音乐播放"),
                    ) { model.startBilibiliLogin() }
                    Preference(
                        tr("bilibili_login_feature_cover", "沉浸式视频封面"),
                        tr("bilibili_login_feature_cover_summary", "沉浸式封面静音循环播放视频，并跟随播放/暂停/拖动同步"),
                    ) { model.startBilibiliLogin() }
                }
            }
        }
    }
}
