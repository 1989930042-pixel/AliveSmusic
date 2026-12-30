package btm.m.auraplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.ExtraHomePlaylistSection
import btm.m.auraplayer.data.ExtraHomeSectionRef
import btm.m.auraplayer.data.ExtraHomeSongSection
import btm.m.auraplayer.data.ExtraQr
import btm.m.auraplayer.data.PROVIDER_BODIAN
import btm.m.auraplayer.data.PROVIDER_KUWO
import btm.m.auraplayer.data.PROVIDER_SODA
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.applyLayout
import btm.m.auraplayer.data.extraProviderLabel
import btm.m.auraplayer.data.homeBannerTargetFor
import btm.m.auraplayer.data.homeSectionTargetForProvider
import btm.m.auraplayer.data.isExtraMusicProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.preference.SwitchPreference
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
    val account = model.extraAccounts[provider]
    val label = extraProviderLabel(provider)
    val vipLabel = account?.vipLabel.orEmpty().takeIf {
        it.isNotBlank() && (account?.vipExpireAt ?: 0L).let { ms -> ms <= 0L || ms > System.currentTimeMillis() }
    } ?: account?.vipExpireAt?.takeIf { it > System.currentTimeMillis() }?.let { "VIP" }.orEmpty()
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        account?.nickname?.takeIf { it.isNotBlank() } ?: "未登录$label",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (vipLabel.isNotBlank()) {
                        Text(
                            vipLabel,
                            modifier = Modifier.padding(start = 6.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(MiuixTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MiuixTheme.colorScheme.primary,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    when {
                        account == null -> "点击登录，同步我的收藏与歌单"
                        vipLabel.isNotBlank() -> "$vipLabel · 已同步账号歌单与收藏"
                        else -> "已同步账号歌单与收藏 · 点击管理账号"
                    },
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
    showVipBadge: Boolean = true,
) {
    Column(
        modifier.width(126.dp).clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(2.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(15.dp))
                .background(MiuixTheme.colorScheme.surfaceContainerHigh),
        ) {
            if (song.artwork.isNotBlank()) Artwork(song.artwork, Modifier.fillMaxSize())
            if (song.vip && showVipBadge) {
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
    coverflow: Boolean = true,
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
                enabled = coverflow,
            ) { index -> model.playFromListTap(section.songs, index) }
        } else {
            HomeEdgeFadeLazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) {
                items(section.songs.size, key = { "${section.id}_${section.songs[it].key}" }, contentType = { "extra_song_card" }) { index ->
                    val song = section.songs[index]
                    ExtraSongCard(
                        song,
                        { model.playFromListTap(section.songs, index) },
                        showVipBadge = song.shouldShowVipBadge(model.settings.value),
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraPlaylistShelfSection(
    ref: ExtraHomeSectionRef,
    section: ExtraHomePlaylistSection,
    provider: String,
    model: AuraViewModel,
    showTitle: Boolean,
    coverflow: Boolean,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (showTitle) Column(Modifier.padding(horizontal = 2.dp)) {
            Text(section.title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            val subtitle = when (provider) {
                PROVIDER_SODA -> "汽水精选歌单与官方榜单"
                PROVIDER_BODIAN -> "波点榜单与编辑精选"
                else -> "酷我编辑精选与热门分类"
            }
            Text(subtitle, fontSize = 12.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
        val rec = section.items.take(12)
        if (coverflow && rec.size > 1) {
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
    val settings = model.settings.value
    val bannerTarget = homeBannerTargetFor(provider)
    val sectionTarget = homeSectionTargetForProvider(provider)
    val bannerConfig = settings.bannerConfig(bannerTarget)
    val bannerStyleConfig = bannerConfig.styleConfig(bannerConfig.style)
    val hideHomeUserCard = settings.hidesHomeUserCard(bannerTarget)
    val orderedSections = remember(home, settings, sectionTarget) {
        home?.applyLayout(settings.homeLayout(sectionTarget), sectionTarget).orEmpty()
    }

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
                val account = model.extraAccounts[provider]
                val vipLabel = account?.vipLabel.orEmpty().takeIf {
                    it.isNotBlank() && (account?.vipExpireAt ?: 0L).let { ms -> ms <= 0L || ms > System.currentTimeMillis() }
                }.orEmpty()
                val signature = buildString {
                    if (account != null) {
                        if (account.uid.isNotBlank()) append("${label} ${account.uid}")
                        if (vipLabel.isNotBlank()) {
                            if (isNotEmpty()) append(" · ")
                            append(vipLabel)
                        }
                    }
                }.ifBlank { "点击登录，同步我的收藏与歌单" }
                HomeProfileHeader(
                    avatarUri = account?.avatar.orEmpty(),
                    displayName = account?.nickname?.takeIf { it.isNotBlank() } ?: "未登录$label",
                    signature = signature,
                    bannerStyle = bannerConfig.style,
                    bannerUri = bannerConfig.imagePath,
                    styleConfig = bannerStyleConfig,
                    immersiveTopPadding = immersiveTopPadding,
                    // 外层列表已统一加了 pageMargin，这里传 0 避免横幅卡左右被双重内缩。
                    pageMargin = 0.dp,
                    motionPlayMode = bannerConfig.motionPlayMode,
                    onClick = login,
                )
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
                orderedSections.forEachIndexed { index, ref ->
                    val showTitle = !hideHomeUserCard || index > 0
                    val coverflow = settings.isHomeCoverflowEnabled(sectionTarget, ref.layoutId)
                    ref.songSection?.let { section ->
                        item("${provider}_${ref.layoutId}_$index", contentType = "extra_song_shelf") {
                            ExtraSongShelf(section, model, showTitle, coverflow = coverflow)
                        }
                    }
                    ref.playlistSection?.let { section ->
                        item("${provider}_${ref.layoutId}_$index", contentType = "extra_playlist_shelf") {
                            ExtraPlaylistShelfSection(ref, section, provider, model, showTitle, coverflow)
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

private fun extraFormatExpire(ms: Long): String {
    if (ms <= 0L) return ""
    return runCatching {
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(java.util.Date(ms))
    }.getOrDefault("")
}

private fun extraShowVipBadge(model: AuraViewModel, provider: String): Boolean = when (provider) {
    PROVIDER_SODA -> model.settings.value.sodaShowVipBadge
    PROVIDER_BODIAN -> model.settings.value.bodianShowVipBadge
    PROVIDER_KUWO -> model.settings.value.kuwoShowVipBadge
    else -> false
}

private fun extraToggleVipBadge(model: AuraViewModel, provider: String, enabled: Boolean) {
    model.updateSettings { current ->
        when (provider) {
            PROVIDER_SODA -> current.copy(sodaShowVipBadge = enabled)
            PROVIDER_BODIAN -> current.copy(bodianShowVipBadge = enabled)
            PROVIDER_KUWO -> current.copy(kuwoShowVipBadge = enabled)
            else -> current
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
    val account = model.extraAccounts[provider]
    val busy = model.extraAccountBusy[provider] == true
    var loginMode by rememberSaveable(provider) { mutableStateOf("qr") }
    var cookieInput by rememberSaveable(provider) { mutableStateOf("") }
    var mobile by rememberSaveable(provider) { mutableStateOf("") }
    var smsCode by rememberSaveable(provider) { mutableStateOf("") }
    var username by rememberSaveable(provider) { mutableStateOf("") }
    var password by rememberSaveable(provider) { mutableStateOf("") }
    var captcha by rememberSaveable(provider) { mutableStateOf("") }

    LaunchedEffect(provider, loginMode, account?.uid) {
        val qrMode = loginMode == "qr" || loginMode == "web" || loginMode == "http"
        if (account == null && qrMode &&
            model.extraQr[provider] == null && model.extraQrLoading[provider] != true
        ) {
            model.startExtraLogin(
                provider,
                useWebSigner = provider == PROVIDER_SODA && loginMode != "http",
            )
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
        item("${provider}_login_entry") { ExtraAccountCard(model, provider) { loginMode = "qr" } }

        if (account == null) {
            item("${provider}_login_methods") {
                Group("登录$label") {
                    Preference(
                        "App 扫码登录",
                        when (provider) {
                            PROVIDER_SODA -> "使用抖音 APP 扫码验证（汽水音乐账号已合并至抖音，内置安全签名）"
                            PROVIDER_BODIAN -> "使用波点音乐 App 扫码登录"
                            else -> "使用酷我音乐 App 扫码登录"
                        },
                    ) {
                        loginMode = "qr"
                        model.restartExtraLogin(provider, useWebSigner = provider == PROVIDER_SODA)
                    }
                    if (provider == PROVIDER_SODA) {
                        Preference(
                            "纯 HTTP 兼容扫码登录",
                            "仅使用普通网络请求；内置安全签名通道异常时作为备用",
                        ) {
                            loginMode = "http"
                            model.restartExtraLogin(provider, useWebSigner = false)
                        }
                        Preference(
                            "导入 Cookie 登录",
                            "无法扫码或遇到安全验证时，粘贴 qishui.com 的 Cookie（需包含 sessionid）",
                        ) {
                            model.cancelExtraLogin(provider)
                            loginMode = "cookie"
                        }
                    }
                    if (provider == PROVIDER_KUWO) {
                        Preference("手机号验证码登录", "使用酷我绑定手机号 + 短信验证码登录") { loginMode = "sms" }
                        Preference("账号密码登录", "使用酷我账号与密码登录（可能需要图形验证码）") { loginMode = "password" }
                    }
                }
            }
            if (loginMode == "qr" || loginMode == "web" || loginMode == "http") {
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
                            if (provider == PROVIDER_SODA) {
                                Text(
                                    if (loginMode == "http") {
                                        "纯 HTTP 兼容模式：若仍提示频繁或需要安全验证，可切换回「App 扫码登录」或改用「导入 Cookie 登录」"
                                    } else {
                                        "提示：已通过内置官方安全组件在本地生成签名；若仍提示频繁或安全验证，可改用「导入 Cookie 登录」"
                                    },
                                    textAlign = TextAlign.Center,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            val retryable = message.contains("过期") || message.contains("失败") ||
                                message.contains("无效") || message.contains("安全验证") || message.contains("二次验证") ||
                                message.contains("频繁") || message.contains("需要") || message.contains("稍后")
                            if (retryable || qr != null) {
                                GlassDialogButton(
                                    { model.restartExtraLogin(
                                        provider,
                                        useWebSigner = if (provider == PROVIDER_SODA) loginMode != "http" else loginMode == "web",
                                    ) },
                                    Modifier.padding(top = 12.dp).fillMaxWidth(),
                                ) { Text(if (retryable) "重新获取" else "刷新二维码") }
                            }
                        }
                    }
                }
            }
            if (loginMode == "cookie" && provider == PROVIDER_SODA) {
                item("${provider}_cookie_panel") {
                    SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                        Column(Modifier.fillMaxWidth()) {
                            Text("导入 qishui.com Cookie", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "从已登录汽水音乐电脑版/浏览器会话复制 qishui.com 的整段 Cookie（至少包含 sessionid）。Cookie 仅保存在本机。",
                                fontSize = 12.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                            )
                            AuraTextField(
                                value = cookieInput,
                                onValueChange = { cookieInput = it },
                                label = "Cookie",
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (message.isNotBlank()) {
                                Text(
                                    message,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            GlassDialogButton(
                                onClick = { model.importExtraCookie(PROVIDER_SODA, cookieInput) },
                                enabled = cookieInput.isNotBlank() && !busy,
                                modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) { Text(if (busy) "正在校验…" else "导入并登录") }
                        }
                    }
                }
            }
            if (loginMode == "sms" && provider == PROVIDER_KUWO) {
                item("${provider}_sms_panel") {
                    SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                        Column(Modifier.fillMaxWidth()) {
                            Text("酷我手机号登录", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            AuraTextField(
                                value = mobile,
                                onValueChange = { value -> if (value.length <= 11 && value.all(Char::isDigit)) mobile = value },
                                singleLine = true,
                                label = "手机号",
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            )
                            Row(
                                Modifier.fillMaxWidth().padding(top = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AuraTextField(
                                    value = smsCode,
                                    onValueChange = { value -> if (value.length <= 6 && value.all(Char::isDigit)) smsCode = value },
                                    singleLine = true,
                                    label = "验证码",
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                )
                                GlassDialogButton(
                                    onClick = { model.sendKuwoSmsCode(mobile) },
                                    enabled = mobile.length == 11 && !busy,
                                    modifier = Modifier.padding(start = 10.dp),
                                ) { Text("获取验证码") }
                            }
                            if (message.isNotBlank()) {
                                Text(
                                    message,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            GlassDialogButton(
                                onClick = { model.loginKuwoWithSms(mobile, smsCode) },
                                enabled = mobile.length == 11 && smsCode.isNotBlank() && !busy,
                                modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) { Text(if (busy) "正在登录…" else "登录") }
                        }
                    }
                }
            }
            if (loginMode == "password" && provider == PROVIDER_KUWO) {
                item("${provider}_password_panel") {
                    SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                        Column(Modifier.fillMaxWidth()) {
                            Text("酷我账号密码登录", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            AuraTextField(
                                value = username,
                                onValueChange = { username = it },
                                singleLine = true,
                                label = "账号 / 手机号",
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            )
                            AuraTextField(
                                value = password,
                                onValueChange = { password = it },
                                singleLine = true,
                                label = "密码",
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            )
                            AuraTextField(
                                value = captcha,
                                onValueChange = { captcha = it },
                                singleLine = true,
                                label = "图形验证码（可选）",
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            )
                            if (message.isNotBlank()) {
                                Text(
                                    message,
                                    fontSize = 12.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            }
                            GlassDialogButton(
                                onClick = { model.loginKuwoWithPassword(username, password, captcha) },
                                enabled = username.isNotBlank() && password.isNotBlank() && !busy,
                                modifier = Modifier.padding(top = 12.dp).fillMaxWidth(),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) { Text(if (busy) "正在登录…" else "登录") }
                        }
                    }
                }
            }
        } else {
            item("${provider}_login_account") {
                Group("$label 账号") {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (account.avatar.isNotBlank()) {
                            Artwork(account.avatar, Modifier.size(60.dp), circular = true)
                        }
                        Column(Modifier.padding(start = 16.dp).weight(1f)) {
                            Text(account.nickname.ifBlank { "已登录" }, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            if (account.uid.isNotBlank()) {
                                Text(
                                    "ID ${account.uid}",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            val vipText = buildString {
                                if (account.vipLabel.isNotBlank()) append(account.vipLabel)
                                val expire = extraFormatExpire(account.vipExpireAt)
                                if (expire.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append("有效期至 $expire")
                                }
                            }
                            if (vipText.isNotBlank()) {
                                Text(
                                    vipText,
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    if (provider == PROVIDER_KUWO) {
                        Preference("自动续期酷我会话", "使用当前登录设备向酷我续期，失败时需重新登录") { model.renewKuwoLogin() }
                    }
                    if (message.isNotBlank()) {
                        Text(
                            message,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    Preference("重新登录") { model.logoutExtra(provider); loginMode = "qr" }
                    Preference(tr("logout", "退出登录")) { model.logoutExtra(provider) }
                }
            }
            if (provider == PROVIDER_SODA) {
                item("${provider}_welfare") { SodaWelfarePanel(model) }
            }
        }

        item("${provider}_home_user_card_pref") {
            Group(tr("home_settings", "首页")) {
                HideHomeUserCardPreference(model, homeBannerTargetFor(provider))
            }
        }
        item("${provider}_features") {
            SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                val options = btm.m.auraplayer.ui.player.extraQualityCatalog(provider)
                val labels = options.map { btm.m.auraplayer.ui.player.qualityName(it) }
                GlassDropdownPreference(
                    title = tr("default_playback_quality", "默认播放音质"),
                    items = labels,
                    selectedIndex = options.indexOf(model.extraQuality(provider)).coerceAtLeast(0),
                    backdrop = LocalToolbarBackdrop.current,
                ) { index -> model.changeExtraQuality(provider, options[index]) }
                SwitchPreference(
                    title = tr("show_vip_badge", "显示 VIP 歌曲标识"),
                    checked = extraShowVipBadge(model, provider),
                    onCheckedChange = { enabled -> extraToggleVipBadge(model, provider, enabled) },
                )
            }
        }
        item("${provider}_banner") {
            Group(tr("home_banner_settings", "首页横幅")) {
                HomeBannerSettings(model, homeBannerTargetFor(provider))
            }
        }
        item("${provider}_home_order") {
            SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                Preference(tr("home_section_order", "首页排序")) { open("home_order:$provider") }
            }
        }
        if (account == null) {
            item("${provider}_login_tips") {
                Group("登录$label 后可用") {
                    Preference("账号收藏与歌单", "在收藏页浏览你的$label 收藏歌单、喜欢列表与自建歌单") {}
                    Preference("更高音质与完整曲库", "登录后优先按账号权限解析可播放音质，个人推荐更准确") {}
                }
            }
        }
    }
}

@Composable
private fun SodaWelfarePanel(model: AuraViewModel) {
    val account = model.extraAccounts[PROVIDER_SODA] ?: return
    val info = model.extraWelfare[PROVIDER_SODA]
    val loading = model.extraWelfareLoading
    val claiming = model.extraWelfareClaiming
    LaunchedEffect(account.uid, account.session) { model.refreshSodaWelfare() }
    Group("汽水音乐 · VIP 天天送") {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("VIP 天天送", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "每日签到领取汽水音乐免费 VIP",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                if (loading) {
                    AuraRefreshIndicator("获取中…", Modifier.padding(start = 8.dp))
                }
            }
            if (info == null) {
                Text(
                    if (loading) "正在获取活动状态…" else "尚未获取活动状态",
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else if (!info.ok) {
                Text(
                    info.statusMsg.ifBlank { if (info.notLoggedIn) "登录已失效，请重新登录" else "获取活动状态失败（${info.statusCode}）" },
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            } else {
                val vipText = buildString {
                    if (info.vipActive) {
                        append("${info.vipLabel} 生效中")
                        val expire = extraFormatExpire(info.vipExpireAt)
                        if (expire.isNotBlank()) append("，有效期至 $expire")
                    } else {
                        append("当前未开通 VIP")
                    }
                }
                Text(vipText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                if (info.activityPeriod.isNotBlank()) {
                    Text(
                        "活动时间：${info.activityPeriod}",
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                val statusText = buildString {
                    when {
                        !info.activityActive -> append("当前活动未开启或已结束")
                        !info.entranceAuthorized -> append("账号暂未获得活动入口")
                        info.todayClaimed -> append("今日已领取")
                        info.pendingDays > 0 -> append("今日可领取，待领取 ${info.pendingDays} 天")
                        else -> append("今日可领取")
                    }
                    if (info.appliedCount > 0) append(" · 累计已领 ${info.appliedCount} 天")
                    if (info.activityActive && info.taskMinutes.isNotEmpty()) {
                        append(" · 听歌任务 ${info.tasksFinished}/${info.taskMinutes.size}")
                    }
                }
                Text(statusText, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                if (info.rules.isNotBlank()) {
                    Text(
                        info.rules,
                        fontSize = 11.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (model.extraWelfareMessage.isNotBlank()) {
                Text(
                    model.extraWelfareMessage,
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.primary,
                )
            }
            GlassDialogButton(
                onClick = { model.claimSodaWelfare() },
                enabled = info?.claimable == true && !claiming,
                modifier = Modifier.padding(top = 6.dp).fillMaxWidth(),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(
                    when {
                        claiming -> "正在领取…"
                        info?.todayClaimed == true -> "今日已领取"
                        info?.activityActive != true -> "当前无进行中的活动"
                        info?.entranceAuthorized == false -> "暂无活动入口"
                        else -> "领取今日免费 VIP"
                    }
                )
            }
            GlassDialogButton(
                onClick = { model.refreshSodaWelfare(force = true) },
                enabled = !loading && !claiming,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (loading) "刷新中…" else "刷新活动状态") }
        }
    }
}
