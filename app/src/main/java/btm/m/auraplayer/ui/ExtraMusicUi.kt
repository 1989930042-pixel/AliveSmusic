package btm.m.auraplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.ExtraHomePlaylistSection
import btm.m.auraplayer.data.ExtraHomeSongSection
import btm.m.auraplayer.data.ExtraQr
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.extraProviderLabel
import btm.m.auraplayer.data.homeBannerTargetFor
import btm.m.auraplayer.data.isExtraMusicProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun extraDurationText(ms: Long): String {
    if (ms <= 0L) return ""
    val total = ms / 1000L
    return "%d:%02d".format(total / 60L, total % 60L)
}

private fun playlistSubtitle(playlist: CloudPlaylist): String = buildList {
    if (playlist.count > 0) add("${playlist.count} 首")
    if (playlist.specialType == 5) add("喜欢")
}.joinToString(" · ").ifBlank { "歌单" }

@Composable
private fun ExtraAccountCard(
    model: AuraViewModel,
    provider: String,
    onLogin: () -> Unit,
) {
    val account = model.extraCloudAccount(provider)
    val label = extraProviderLabel(provider)
    val seamless = rememberSeamlessCardSource(
        cornerRadius = 22.5.dp,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
    )
    Box(Modifier.fillMaxWidth().then(seamless?.modifier ?: Modifier)) {
    SeamlessCard(
        Modifier.fillMaxWidth(),
        cornerRadius = 22.5.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = { seamless.runClick { onLogin() } },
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
                    androidx.compose.foundation.Image(
                        MiuixIcons.Symbol.ContactsCircle.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                    )
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(
                    account?.nickname?.takeIf { it.isNotBlank() } ?: "未登录$label",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (account != null) "已同步账号歌单与收藏 · 点击管理账号"
                    else "点击扫码登录，同步我的收藏与歌单",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                if (account != null) "管理" else "登录",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
    }
}

@Composable
private fun ExtraSongCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.width(126.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(2.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (song.artwork.isNotBlank()) Artwork(song.artwork, Modifier.fillMaxSize())
            if (song.vip) {
                Text(
                    "VIP",
                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            val duration = extraDurationText(song.duration)
            if (duration.isNotBlank()) {
                Text(
                    duration,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.72f))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    fontSize = 10.sp,
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            song.title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            song.artist.takeIf { it.isNotBlank() && it != "null" } ?: "未知歌手",
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ExtraPlaylistCard(
    playlist: CloudPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(2.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (playlist.artwork.isNotBlank()) {
                Artwork(playlist.artwork, Modifier.fillMaxSize())
            } else {
                Text(
                    "♫",
                    fontSize = 30.sp,
                    color = MiuixTheme.colorScheme.primary.copy(alpha = 0.72f),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            playlist.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            playlistSubtitle(playlist),
            fontSize = 11.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
        )
    }
}

@Composable
private fun ExtraPlaylistGrid(section: ExtraHomePlaylistSection, model: AuraViewModel) {
    val rows = (section.items.size + 1) / 2
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (column in 0..1) {
                    val playlist = section.items.getOrNull(row * 2 + column)
                    if (playlist == null) Spacer(Modifier.weight(1f))
                    else ExtraPlaylistCard(playlist, { model.openCloudPlaylist(playlist) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExtraPlaylistShelf(
    title: String,
    subtitle: String,
    playlists: List<CloudPlaylist>,
    model: AuraViewModel,
) {
    if (playlists.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.padding(horizontal = 2.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (subtitle.isNotBlank()) {
                Text(subtitle, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
        val rows = (playlists.size + 1) / 2
        for (row in 0 until rows) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (column in 0..1) {
                    val playlist = playlists.getOrNull(row * 2 + column)
                    if (playlist == null) Spacer(Modifier.weight(1f))
                    else ExtraPlaylistCard(playlist, { model.openCloudPlaylist(playlist) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun ExtraSongShelf(
    section: ExtraHomeSongSection,
    model: AuraViewModel,
    showTitle: Boolean = true,
) {
    if (section.songs.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (showTitle) Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(section.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "${section.songs.size} 首 · 点击单曲直接播放",
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Text(
                "播放全部",
                fontSize = 13.sp,
                color = MiuixTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp))
                    .clickable { model.playFromListTap(section.songs, 0) }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        if (section.songs.size > 1) {
            val preview = section.songs.take(20)
            HomeCoverflowStrip(
                songs = preview,
                model = model,
                margin = 0.dp,
                accent = MiuixTheme.colorScheme.primary,
                subtitle = { it.artist },
                resetKey = section.id to preview.map { it.key },
            ) { index -> model.playFromListTap(section.songs, index) }
        } else {
            HomeEdgeFadeLazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                items(section.songs.size, key = { "${section.id}_${section.songs[it].key}" }, contentType = { "extra_song_card" }) { index ->
                    val song = section.songs[index]
                    ExtraSongCard(song, { model.playFromListTap(section.songs, index) })
                }
            }
        }
    }
}

@Composable
internal fun ExtraHomePage(
    model: AuraViewModel,
    provider: String,
    padding: PaddingValues,
    login: () -> Unit,
    immersiveTopPadding: Dp = 0.dp,
    onOverpull: (Float) -> Unit = {},
) {
    if (!isExtraMusicProvider(provider)) return
    val pageMargin = LocalAuraLayout.current.pageMargin
    val pullState = rememberPullToRefreshState()
    var isRefreshing by remember(provider) { mutableStateOf(false) }
    val home = model.extraHome[provider]
    val loading = model.extraHomeLoading[provider] == true
    val failed = model.extraHomeFailed[provider] == true
    val label = extraProviderLabel(provider)
    val hideHomeUserCard = model.settings.value.hidesHomeUserCard(homeBannerTargetFor(provider))

    LaunchedEffect(provider) {
        model.refreshExtraMusic(provider)
    }
    LaunchedEffect(isRefreshing, provider) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshExtraMusic(provider, force = true)
            snapshotFlow {
                model.extraHomeLoading[provider] == true || model.extraPlaylistsLoading[provider] == true
            }.first { !it }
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
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!hideHomeUserCard) item("${provider}_account_header") {
                ExtraAccountCard(model, provider, login)
            }
            if (home == null) {
                item("${provider}_home_loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 36.dp), contentAlignment = Alignment.Center) {
                        CloudPagingFooter(loading || !failed, failed) {
                            model.refreshExtraMusic(provider, force = true)
                        }
                    }
                }
            } else {
                if (home.songs.isEmpty() && home.playlists.isEmpty()) {
                    item("${provider}_home_empty") {
                        SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    if (loading) "正在加载$label 首页…" else "$label 暂未返回可用内容",
                                    fontSize = 14.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                if (failed && !loading) {
                                    Spacer(Modifier.height(10.dp))
                                    GlassDialogButton({ model.refreshExtraMusic(provider, force = true) }, Modifier.fillMaxWidth()) {
                                        Text("重新加载")
                                    }
                                }
                            }
                        }
                    }
                }
                home.songs.forEachIndexed { index, section ->
                    val showTitle = !hideHomeUserCard || index > 0
                    item("${provider}_song_${section.id}_$index", contentType = "extra_song_shelf") {
                        ExtraSongShelf(section, model, showTitle)
                    }
                }
                home.playlists.forEachIndexed { index, section ->
                    val showTitle = !hideHomeUserCard || home.songs.isNotEmpty() || index > 0
                    item("${provider}_playlist_${section.id}_$index", contentType = "extra_playlist_shelf") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (showTitle) Column(Modifier.padding(horizontal = 2.dp)) {
                                Text(section.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                val subtitle = when (provider) {
                                    "soda" -> "汽水精选歌单与官方榜单"
                                    "bodian" -> "波点榜单与编辑精选"
                                    else -> "酷我编辑精选与热门分类"
                                }
                                Text(subtitle, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            val rec = section.items.take(12)
                            if (rec.size > 1) {
                                HomeCoverflowPlaylistStrip(
                                    playlists = rec,
                                    model = model,
                                    accent = MiuixTheme.colorScheme.primary,
                                    resetKey = section.id to rec.map { it.id },
                                ) { index -> rec.getOrNull(index)?.let(model::openCloudPlaylist) }
                            } else {
                                ExtraPlaylistGrid(section, model)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExtraHubPage(
    model: AuraViewModel,
    provider: String,
    padding: PaddingValues,
    openPage: (String) -> Unit = {},
) {
    if (!isExtraMusicProvider(provider)) return
    val pageMargin = LocalAuraLayout.current.pageMargin
    val pullState = rememberPullToRefreshState()
    var isRefreshing by remember(provider) { mutableStateOf(false) }
    val account = model.extraAccounts[provider]
    val personal = model.extraPlaylists[provider].orEmpty()
    val catalog = model.extraCatalogs[provider].orEmpty()
    val loading = model.extraPlaylistsLoading[provider] == true
    val failed = model.extraPlaylistsFailed[provider] == true
    val label = extraProviderLabel(provider)
    val loginRoute = "${provider}_login"

    LaunchedEffect(provider) { model.refreshExtraPlaylists(provider) }
    LaunchedEffect(isRefreshing, provider) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshExtraPlaylists(provider, force = true)
            snapshotFlow { model.extraPlaylistsLoading[provider] == true }.first { !it }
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
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("${provider}_hub_account") { ExtraAccountCard(model, provider) { openPage(loginRoute) } }
            if (account == null) {
                item("${provider}_hub_login_hint") {
                    SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp), onClick = { openPage(loginRoute) }) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("登录同步我的$label 收藏", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "扫码登录后，这里会显示账号收藏的歌单与喜欢列表",
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Text("去登录", fontSize = 13.sp, color = MiuixTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            if (personal.isNotEmpty()) {
                item("${provider}_hub_personal") {
                    ExtraPlaylistShelf("我的收藏", "来自你的$label 账号", personal, model)
                }
            } else if (account != null && loading && catalog.isEmpty()) {
                item("${provider}_hub_personal_loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
                        CloudPagingFooter(true, false) {}
                    }
                }
            }
            if (catalog.isNotEmpty()) {
                item("${provider}_hub_catalog") {
                    ExtraPlaylistShelf("精选歌单与榜单", "$label 公共推荐，无需登录即可播放", catalog, model)
                }
            }
            if (catalog.isEmpty() && personal.isEmpty()) {
                item("${provider}_hub_empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                        CloudPagingFooter(loading || !failed, failed) {
                            model.refreshExtraPlaylists(provider, force = true)
                        }
                    }
                }
            }
            if (loading && (catalog.isNotEmpty() || personal.isNotEmpty())) {
                item("${provider}_hub_more_loading") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                        CloudPagingFooter(true, false) {}
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExtraLoginPage(
    model: AuraViewModel,
    provider: String,
    padding: PaddingValues,
    open: (String) -> Unit = {},
) {
    if (!isExtraMusicProvider(provider)) return
    val label = extraProviderLabel(provider)
    val qr: ExtraQr? = model.extraQr[provider]
    val message = model.extraLoginMessage[provider].orEmpty()
    val account = model.extraCloudAccount(provider)
    LaunchedEffect(provider) {
        if (account == null && model.extraQr[provider] == null && model.extraQrLoading[provider] != true) {
            model.startExtraLogin(provider)
        }
    }
    DisposableEffect(provider) {
        onDispose { model.cancelExtraLogin(provider) }
    }
    WheelLazyColumn(
        pageContentModifier(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("${provider}_login_entry") { ExtraAccountCard(model, provider) {} }
        item("${provider}_home_user_card_pref") {
            Group(tr("home_settings", "首页")) {
                HideHomeUserCardPreference(model, homeBannerTargetFor(provider))
            }
        }
        if (account != null) {
            item("${provider}_login_account") {
                Group("$label 账号") {
                    Preference("重新扫码登录") {
                        model.logoutExtra(provider)
                        model.startExtraLogin(provider)
                    }
                    Preference(tr("logout", "退出登录")) { model.logoutExtra(provider) }
                }
            }
        } else {
            item("${provider}_login_panel") {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (qr != null && (qr.imageBase64.isNotBlank() || qr.url.isNotBlank())) {
                            LoginQrImage(base64 = qr.imageBase64, url = qr.url)
                            Spacer(Modifier.height(12.dp))
                        } else {
                            AuraRefreshIndicator(
                                message.ifBlank { "正在获取二维码…" },
                                Modifier.padding(vertical = 28.dp),
                            )
                        }
                        if (message.isNotBlank()) {
                            Text(
                                message,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                            )
                        }
                        if (message.contains("过期") || message.contains("失败") || message.contains("无效")) {
                            GlassDialogButton(
                                { model.startExtraLogin(provider) },
                                Modifier.padding(top = 12.dp).fillMaxWidth(),
                            ) { Text("重新获取") }
                        } else if (qr != null) {
                            GlassDialogButton(
                                { model.startExtraLogin(provider) },
                                Modifier.padding(top = 12.dp).fillMaxWidth(),
                            ) { Text("刷新二维码") }
                        }
                    }
                }
            }
            item("${provider}_login_tips") {
                Group("登录$label 后可用") {
                    Preference("账号收藏与歌单", "在收藏页浏览你的$label 收藏歌单、喜欢列表与自建歌单") {}
                    Preference("更高音质与完整曲库", "登录后优先按账号权限解析可播放音质，个人推荐更准确") {}
                }
            }
        }
    }
}