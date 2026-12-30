// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ListeningProfileAggregator
import btm.m.auraplayer.data.ListeningSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import btm.m.auraplayer.playback.GlowProgressStyle
import btm.m.auraplayer.ui.player.PLAYER_FRAME_30_FPS
import btm.m.auraplayer.ui.player.PlayerFrameEffect
import btm.m.auraplayer.ui.player.PlayerProgressBarPreview
import btm.m.auraplayer.ui.player.homePressBloom
import btm.m.auraplayer.ui.player.playerHyperPress
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.KUGOU_ROAMING_PROVIDER
import btm.m.auraplayer.R
import btm.m.auraplayer.data.CatalogAlbum
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.CloudHomeItem
import btm.m.auraplayer.data.HomeBackgroundStyle
import btm.m.auraplayer.data.HomeBannerTarget
import btm.m.auraplayer.data.HomeSectionTarget
import btm.m.auraplayer.data.homeCoverflowKey
import btm.m.auraplayer.data.LocalBannerStyle
import btm.m.auraplayer.data.MusicCollection
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.cloudSection
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRuntimeShaderSupported
import btm.m.auraplayer.ui.navigation.alive.AliveMaterial
import btm.m.auraplayer.ui.navigation.alive.aliveSurface
import btm.m.auraplayer.ui.navigation.alive.rememberAliveMaterialSettings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/** 首页今日精选卡片封面的固定解码尺寸：与预热请求共用同一尺寸，命中 Coil 内存缓存后首帧即可同步直出。 */
internal const val CloudHomeSpotlightArtworkPx = 560

/** 私人 FM 舞台唱片（132dp 封面）的实际解码尺寸：预热与舞台使用同一个 key，避免重复解码和揭罩后补图。 */
internal fun personalFmArtworkRequestPx(density: Float): Int =
    (132f * density).roundToInt().coerceIn(160, 720)

/** NetEase home arranged as lightweight, horizontally scrolling sections. */
@Composable
internal fun CloudHomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    login: () -> Unit,
    onRecommended: () -> Unit,
    onCharts: () -> Unit = {},
    immersiveTopPadding: Dp = 0.dp,
    onReport: () -> Unit = {},
) {
    val user = model.account
    val settings = model.settings.value
    val homeLayout = settings.homeLayout(HomeSectionTarget.NETEASE)
    val hideHomeUserCard = settings.hidesHomeUserCard(HomeBannerTarget.NETEASE)
    val bannerConfig = settings.bannerConfig(HomeBannerTarget.NETEASE)
    val styleConfig = bannerConfig.styleConfig(bannerConfig.style)
    val immersiveBanner = (bannerConfig.style == LocalBannerStyle.IMMERSIVE ||
        bannerConfig.style == LocalBannerStyle.IMMERSIVE_GLASS) && immersiveTopPadding > 0.dp
    val pageMargin = LocalAuraLayout.current.pageMargin
    val railBleed = LocalRailContentInset.current
    // 列表容器不再整体左避让（否则横滑行会被裁在 Rail 右缘），
    // 改由每一项自己的左侧内距承担，横滑行才有机会伸到 Rail 底下。
    val layoutDirection = LocalLayoutDirection.current
    val pagePadding = if (railBleed <= 0.dp) padding else PaddingValues(
        start = 0.dp,
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = padding.calculateBottomPadding(),
    )
    val itemHorizontalPadding = pageMargin + railBleed
    // 横滑行向左出血到悬浮导航栏下方：静止时第一项位置不变，只有往左滑才会滑到 Rail 底下。
    val rowContentPadding = PaddingValues(
        start = pageMargin + railBleed,
        end = pageMargin,
    )
    val coloredHomeBg = immersiveBanner && styleConfig.backgroundStyle != HomeBackgroundStyle.DEFAULT
    val isBlurBg = styleConfig.backgroundStyle == HomeBackgroundStyle.COLOR_BLUR
    val activeBannerTheme = if (coloredHomeBg) rememberHomeBannerTheme(bannerConfig.imagePath) else null
    var homeRefresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(user?.userId, homeRefresh) { model.refreshCloudHome(force = homeRefresh > 0) }
    LaunchedEffect(user?.userId, homeLayout) {
        if (user != null && "liked" !in homeLayout.hidden) model.ensureCloudLikedLoaded()
    }
    val recentSongs = model.cloudRecentSongs
    val playlists = model.cloudRecommendedPlaylists.filter { it.section == "recommended" }
    val feature = model.cloudRecommendedPlaylists.filter { it.section == "daily" || it.section == "feature" }
    val radar = model.cloudRecommendedPlaylists.filter { it.section == "radar" }
    val albums = model.cloudDiscoverAlbums.ifEmpty { model.cloudHomeItems.filter { it.kind == "album" } }
    val charts = model.cloudHomeCharts
    val singles = if ("singles" !in homeLayout.hidden) key(user?.userId) {
        rememberCloudSingles(shuffleOnRefresh = false) { refresh, previous ->
            model.loadCloudRecommendedSingles(refresh > 0, previous)
        }
    } else null
    LaunchedEffect(user?.userId) {
        if (user != null) model.refreshRoamingPreview()
    }
    val recommendedKeys = remember(singles?.tracks) {
        singles?.tracks.orEmpty().mapTo(hashSetOf()) { it.key }
    }
    val recentDisplaySongs = remember(recentSongs, recommendedKeys) {
        recentSongs.filterNot { it.key in recommendedKeys }.take(CloudRecentCount)
    }
    val spotlightCards = rememberSpotlightCards(model, user != null, feature, radar)
    // 私人FM：单独的提取色玻璃卡分区（排序页可隐藏/移动）；未登录时不显示。
    // 卡片本体抽到 PersonalFmHomeCardSection，心动页顶部复用同一份样式与播放状态。
    // 随手播放：从本地歌库随机抽 5 首，点击任意一张即把整组作为队列播放；换一批只换随机种子。
    var shuffleSeed by remember { mutableIntStateOf(kotlin.random.Random.nextInt()) }
    val shuffleSongs = remember(model.songs, shuffleSeed) { pickShuffleSongs(model.songs, 5, shuffleSeed) }
    // 冷启动遮罩统一由 AuraShell 根层负责，首页只渲染真实内容，不再各自持有一层遮罩。
    val renderedSections = homeLayout.order.filter { sectionId ->
        if (sectionId in homeLayout.hidden) return@filter false
        when (sectionId) {
            "daily_radar" -> spotlightCards.isNotEmpty()
            "liked" -> true
            // 登录后始终占位：有缓存/会话曲立即显示卡片，首次无缓存则先渲染同尺寸占位卡，
            // 等预览返回后原地淡入，避免其它分区加载完遮罩消失后私人 FM 才突然插入。
            "personal_fm" -> user != null
            "shuffle_pick" -> shuffleSongs.isNotEmpty()
            "singles" -> true
            "recent" -> recentDisplaySongs.isNotEmpty()
            "recommend" -> playlists.isNotEmpty()
            "charts" -> charts.isNotEmpty()
            "banners" -> model.cloudPublicBanners.isNotEmpty()
            "follow" -> model.cloudFollowedAlbums.isNotEmpty()
            "discover_albums" -> albums.isNotEmpty()
            else -> false
        }
    }
    // 平板宽屏：欢迎卡右侧展示本月听歌时长 + 热力图（与侧边栏同一聚合口径）。
    val homeListening = rememberHomeListeningSnapshot(model)
    val immersivePull = rememberImmersiveHomePullState(enabled = immersiveBanner)
    WheelLazyColumn(
        modifier = pageContentModifier(),
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        overscrollEffect = immersivePull?.overscrollEffect ?: rememberOverscrollEffect(),
    ) {
        if (!hideHomeUserCard) item("welcome", contentType = "home_profile") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeProfileHeader(
                    avatarUri = user?.avatar.orEmpty(),
                    displayName = user?.nickname ?: tr("netease", "网易云音乐"),
                    signature = if (user == null) tr("account_manage", "管理账号与连接") else "",
                    bannerStyle = bannerConfig.style,
                    bannerUri = bannerConfig.imagePath,
                    styleConfig = styleConfig,
                    immersiveTopPadding = immersiveTopPadding,
                    pageMargin = pageMargin,
                    contentStartInset = railBleed,
                    motionPlayMode = bannerConfig.motionPlayMode,
                    pullState = immersivePull,
                    listening = homeListening,
                    onClick = login,
                )
                if (user == null) {
                    Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                        Preference(tr("login_required", "请先登录网易云音乐"), tr("account_manage", "管理账号与连接"), onClick = login)
                    }
                }
            }
        }
        if (model.cloudHomeFailed && !model.cloudHomeLoading) item("load_error", contentType = "home_footer") {
            Box(Modifier.padding(horizontal = itemHorizontalPadding)) { CloudPagingFooter(false, true) { homeRefresh++ } }
        }
        renderedSections.forEachIndexed { visibleIndex, sectionId ->
            val showTitle = visibleIndex > 0
            when (sectionId) {
                "liked" -> item("home_liked_songs", contentType = "home_liked") {
                    val liked = user?.let { u -> model.cloudPlaylists.firstOrNull { it.specialType == 5 && it.creatorId == u.userId } }
                    HomeLikedSongsCard(
                        model = model,
                        artwork = rememberLikedPlaylistCover(model, liked),
                        subtitle = homeLikedSubtitle(user != null, liked?.count ?: 0, model.cloudPlaylistsLoading),
                        loggedIn = user != null,
                        isKugou = false,
                        modifier = Modifier.padding(horizontal = itemHorizontalPadding),
                        onClick = {
                            when {
                                user == null -> login()
                                liked != null -> model.openCloudPlaylist(liked)
                            }
                        },
                    )
                }
                "personal_fm" -> item("personal_fm", contentType = "home_personal_fm") {
                    PersonalFmHomeCardSection(
                        model = model,
                        horizontalPadding = itemHorizontalPadding,
                        endPadding = pageMargin,
                        showTitle = showTitle,
                    )
                }
                "shuffle_pick" -> item("shuffle_pick", contentType = "home_shuffle_pick") {
                    ShufflePickSection(
                        songs = shuffleSongs,
                        model = model,
                        horizontalPadding = itemHorizontalPadding,
                        rowContentPadding = rowContentPadding,
                        showTitle = true,
                        accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                        onShuffle = { shuffleSeed = kotlin.random.Random.nextInt() },
                    )
                }
                "daily_radar" -> item("daily_radar", contentType = "home_spotlight") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showTitle) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudHomeHeader(tr("today_for_you", "今日精选"))
                            }
                        }
                        HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            spotlightItems(model, spotlightCards, activeBannerTheme, isBlurBg)
                        }
                    }
                }
                "singles" -> item("singles", contentType = "home_singles") {
                    val singlesState = singles ?: return@item
                    CloudSinglesSection(
                        model = model,
                        state = singlesState,
                        horizontalPadding = itemHorizontalPadding,
                        accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                        showTitle = showTitle,
                        coverflowEnabled = homeCoverflowKey(HomeSectionTarget.NETEASE, "singles") in model.settings.value.homeCoverflowSections,
                    )
                }
                "recent" -> item("recent", contentType = "home_recent") {
                    val sectionAccent = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showTitle) {
                            Box(Modifier.fillMaxWidth().padding(horizontal = itemHorizontalPadding)) {
                                CloudHomeHeader(
                                    title = tr("recently_listened", "最近常听"),
                                    trailing = if (user != null) {
                                        {
                                            ListeningReportCapsuleButton(
                                                accent = sectionAccent,
                                                bannerTheme = activeBannerTheme,
                                                isBlurBg = isBlurBg,
                                                onClick = onReport,
                                            )
                                        }
                                    } else null,
                                )
                            }
                        }
                        PopularSongStrip(
                            songs = recentDisplaySongs,
                            model = model,
                            margin = itemHorizontalPadding,
                            accent = sectionAccent,
                            subtitle = { it.artist },
                            rowsPerColumn = 3,
                            columnMajor = true,
                        ) { index ->
                            model.playFromListTap(recentDisplaySongs, index)
                        }
                    }
                }
                "recommend" -> {
                    if (showTitle) item("recommend_title", contentType = "home_section_title") {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(tr("recommended_playlists", "推荐歌单"), arrow = true, accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent, onClick = onRecommended)
                        }
                    }
                    item("recommend", contentType = "home_item_row") {
                        val rec = playlists.take(6)
                        val coverflowEnabled = homeCoverflowKey(HomeSectionTarget.NETEASE, "recommend") in model.settings.value.homeCoverflowSections
                        if (coverflowEnabled && rec.size > 1) {
                            HomeCoverflowCloudItemStrip(
                                items = rec,
                                margin = itemHorizontalPadding,
                                accent = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary,
                                resetKey = rec.map { "${it.kind}-${it.id}" },
                            ) { index -> rec.getOrNull(index)?.let(model::openCloudHomeItem) }
                        } else {
                            CloudHomeItemRow(rec, model, contentPadding = rowContentPadding)
                        }
                    }
                }
                "charts" -> item("charts", contentType = "home_charts") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                title = tr("charts", "排行榜"),
                                arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                                onClick = onCharts,
                            )
                        }
                        CloudHomeChartsRow(
                            charts = charts.map { it.toChartCard(model) },
                            contentPadding = rowContentPadding,
                            bannerTheme = activeBannerTheme,
                            isBlurBg = isBlurBg,
                        )
                    }
                }
                "banners" -> item("banners", contentType = "home_banners") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showTitle) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudHomeHeader(tr("netease_banners", "网易云音乐推荐"))
                            }
                        }
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeBannerStack(model.cloudPublicBanners, model)
                        }
                    }
                }
                "follow" -> {
                    if (showTitle) item("follow_title", contentType = "home_section_title") {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(tr("followed_artist_updates", "你关注的艺人的新动向"))
                        }
                    }
                    item("follow", contentType = "home_item_row") { CloudHomeItemRow(model.cloudFollowedAlbums.take(8), model, contentPadding = rowContentPadding) }
                }
                "discover_albums" -> item("discover_albums", contentType = "home_discover_albums") {
                    val refreshTint = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary
                    val refreshing = model.cloudDiscoverAlbumsRefreshing
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showTitle) {
                            Row(Modifier.padding(horizontal = itemHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { CloudHomeHeader(tr("discover_albums", "发现专辑")) }
                                IconButton(onClick = { if (!refreshing) model.refreshCloudDiscoverAlbums() }, modifier = Modifier.size(44.dp)) {
                                    Image(
                                        MiuixIcons.Symbol.Refresh.toImageVector(),
                                        tr("refresh", "刷新"),
                                        Modifier.size(22.dp),
                                        colorFilter = ColorFilter.tint(refreshTint.copy(alpha = if (refreshing) .45f else 1f)),
                                    )
                                }
                            }
                        }
                        CloudHomeItemRow(albums.take(12), model, contentPadding = rowContentPadding)
                    }
                }
            }
        }
    }
}

private const val CloudSingleCount = 25
private const val CloudRecentCount = 9

/** 首屏交错淡入只作用于排名前几项：6 项 × 22ms 步进 + 180ms 动画 = 290ms，控制在 300ms 内。 */
internal const val HOME_STAGGER_MAX_INDEX = 5
private const val HOME_STAGGER_STEP_MS = 22L
private const val HOME_STAGGER_DURATION_MS = 180

/** 第 [index] 项的交错延迟；超出前几项返回 -1 表示不参与首屏交错动画。 */
internal fun homeStaggerDelayMs(index: Int): Long =
    if (index in 0..HOME_STAGGER_MAX_INDEX) index * HOME_STAGGER_STEP_MS else -1L

/** 首屏交错淡入整体时长：最后一项的延迟 + 单卡动画时长。 */
internal fun homeStaggerTotalDurationMs(): Long =
    HOME_STAGGER_MAX_INDEX * HOME_STAGGER_STEP_MS + HOME_STAGGER_DURATION_MS

/**
 * 首页排行榜/推荐卡片的首屏交错淡入：仅前 [HOME_STAGGER_MAX_INDEX] 项、每项只播一次。
 * [played] 由所在横滑行持有，列表复用滚回来不会重播；位移动画在 graphicsLayer 阶段读取，
 * 动画结束后立即移除图层，不产生常驻 RenderNode。
 */
@Composable
internal fun Modifier.homeStaggerReveal(played: MutableSet<String>, key: String, index: Int): Modifier {
    val shouldPlay = remember(key) { index <= HOME_STAGGER_MAX_INDEX && played.add(key) }
    if (!shouldPlay) return this
    val alpha = remember(key) { Animatable(0f) }
    var animating by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key) {
        val delayMs = homeStaggerDelayMs(index)
        if (delayMs > 0) delay(delayMs)
        alpha.animateTo(1f, tween(HOME_STAGGER_DURATION_MS, easing = FastOutSlowInEasing))
        animating = false
    }
    return if (animating) {
        graphicsLayer {
            val a = alpha.value.coerceIn(0f, 1f)
            this.alpha = a
            translationY = (1f - a) * 10.dp.toPx()
        }
    } else this
}

private class CloudSinglesState {
    var tracks by mutableStateOf<List<Song>>(emptyList())
    var loading by mutableStateOf(true)
    var refresh by mutableIntStateOf(0)
    val scrollState = androidx.compose.foundation.lazy.LazyListState()
}

@Composable
private fun rememberCloudSingles(
    shuffleOnRefresh: Boolean = true,
    load: suspend (refresh: Int, previous: Set<String>) -> List<Song>,
): CloudSinglesState {
    val state = remember { CloudSinglesState() }
    val currentLoad by rememberUpdatedState(load)
    LaunchedEffect(state.refresh) {
        val refresh = state.refresh
        state.loading = true
        try {
            val previous = state.tracks.mapTo(hashSetOf()) { it.key }
            val candidates = currentLoad(refresh, previous).distinctBy { it.key }
            if (candidates.isNotEmpty()) {
                state.tracks = when {
                    refresh == 0 -> candidates
                    shuffleOnRefresh -> candidates.shuffled().sortedBy { it.key in previous }
                    else -> candidates.sortedBy { it.key in previous }
                }.take(CloudSingleCount)
                state.scrollState.requestScrollToItem(0)
            }
        } finally { state.loading = false }
    }
    return state
}

@Composable
private fun CloudSinglesSection(
    model: AuraViewModel,
    state: CloudSinglesState,
    horizontalPadding: Dp = 0.dp,
    accentOverride: Color? = null,
    showTitle: Boolean = true,
    coverflowEnabled: Boolean = true,
) {
    val tracks = state.tracks
    val loading = state.loading
    val refreshTint = accentOverride ?: MiuixTheme.colorScheme.primary
    val haptics = LocalHapticFeedback.current
    val spinAngle = rememberRefreshSpinAngle(state.refresh)
    val noMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val reveal = remember { Animatable(1f) }
    var firstLoaded by remember { mutableStateOf(false) }
    LaunchedEffect(loading, tracks, noMotion) {
        if (noMotion) {
            reveal.snapTo(1f)
            firstLoaded = true
            return@LaunchedEffect
        }
        if (!firstLoaded) {
            if (!loading) firstLoaded = true
            return@LaunchedEffect
        }
        if (loading) {
            reveal.animateTo(.72f, tween(120, easing = FastOutSlowInEasing))
        } else if (tracks.isNotEmpty()) {
            reveal.snapTo(reveal.value.coerceAtMost(.72f))
            reveal.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle) {
            Row(Modifier.padding(horizontal = horizontalPadding), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { CloudHomeHeader(tr("recommended_singles", "为你推荐的单曲")) }
                Box(
                    Modifier
                        .size(44.dp)
                        .homePressBloom(
                            glowColor = refreshTint,
                            pressScale = 1.12f,
                            flashAlpha = .30f,
                            enabled = !loading,
                            onClick = {
                                if (!loading) {
                                    haptics.performAuraConfirm()
                                    state.refresh++
                                }
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新"), Modifier.size(22.dp)
                        .graphicsLayer { rotationZ = spinAngle },
                        colorFilter = ColorFilter.tint(refreshTint.copy(alpha = if (loading) .45f else 1f)))
                }
            }
        }
        if (tracks.isNotEmpty()) {
            Box(Modifier.graphicsLayer { alpha = reveal.value.coerceIn(0f, 1f) }) {
                HomeCoverflowStrip(
                    songs = tracks,
                    model = model,
                    margin = horizontalPadding,
                    accent = refreshTint,
                    subtitle = { it.artist },
                    resetKey = state.refresh,
                    enabled = coverflowEnabled,
                ) { model.playFromListTap(tracks, it) }
            }
        }
        else Text(if (loading) tr("loading", "加载中…") else tr("no_songs", "暂无歌曲"), Modifier.padding(horizontal = horizontalPadding), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
internal fun QqHomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    login: () -> Unit,
    immersiveTopPadding: Dp,
    onCharts: () -> Unit,
) {
    val user = model.qqAccount
    val settings = model.settings.value
    val bannerConfig = settings.bannerConfig(HomeBannerTarget.QQ)
    val styleConfig = bannerConfig.styleConfig(bannerConfig.style)
    val immersiveBanner = (bannerConfig.style == LocalBannerStyle.IMMERSIVE ||
        bannerConfig.style == LocalBannerStyle.IMMERSIVE_GLASS) && immersiveTopPadding > 0.dp
    val pageMargin = LocalAuraLayout.current.pageMargin
    val railBleed = LocalRailContentInset.current
    // 列表容器不再整体左避让（否则横滑行会被裁在 Rail 右缘），
    // 改由每一项自己的左侧内距承担，横滑行才有机会伸到 Rail 底下。
    val layoutDirection = LocalLayoutDirection.current
    val pagePadding = if (railBleed <= 0.dp) padding else PaddingValues(
        start = 0.dp,
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = padding.calculateBottomPadding(),
    )
    val itemHorizontalPadding = pageMargin + railBleed
    // 横滑行向左出血到悬浮导航栏下方：静止时第一项位置不变，只有往左滑才会滑到 Rail 底下。
    val rowContentPadding = PaddingValues(
        start = pageMargin + railBleed,
        end = pageMargin,
    )
    val coloredQqBg = immersiveBanner && styleConfig.backgroundStyle != HomeBackgroundStyle.DEFAULT
    val isBlurBg = styleConfig.backgroundStyle == HomeBackgroundStyle.COLOR_BLUR
    val activeBannerTheme = if (coloredQqBg) rememberHomeBannerTheme(bannerConfig.imagePath) else null
    val recommended = model.qqRecommended
    val qqHomeLayout = settings.homeLayout(HomeSectionTarget.QQ)
    val hideHomeUserCard = settings.hidesHomeUserCard(HomeBannerTarget.QQ)
    val visibleSections = qqHomeLayout.order.filter { it !in qqHomeLayout.hidden }
    val spotlightCards = qqSpotlightCards(model, login)
    var qqShuffleSeed by remember { mutableIntStateOf(kotlin.random.Random.nextInt()) }
    val qqShuffleSongs = remember(model.songs, qqShuffleSeed) { pickShuffleSongs(model.songs, 5, qqShuffleSeed) }
    val needQqFeed = "singles" in visibleSections || "playlists" in visibleSections || "liked" in visibleSections
    val singles = if ("singles" in visibleSections) key(model.app.qqEndpoint, user?.userId) {
        rememberCloudSingles(shuffleOnRefresh = false, load = model::loadQqRecommendedSingles)
    } else null
    val qqHomeLoading = model.qqLoading || model.qqSpotlightLoading ||
        model.qqChartsLoading || model.qqDiscoverAlbumsLoading
    LaunchedEffect(model.app.qqEndpoint, user?.userId, needQqFeed) {
        if (needQqFeed && recommended.isEmpty()) model.refreshQq()
    }
    LaunchedEffect(model.app.qqEndpoint, user?.userId, visibleSections) {
        if ("daily_radar" in visibleSections) model.refreshQqSpotlight()
        if ("charts" in visibleSections) model.refreshQqCharts()
        if ("discover_albums" in visibleSections) model.refreshQqDiscoverAlbums()
    }
    val immersivePull = rememberImmersiveHomePullState(enabled = immersiveBanner)
    WheelLazyColumn(
        modifier = pageContentModifier(),
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        overscrollEffect = immersivePull?.overscrollEffect ?: rememberOverscrollEffect(),
    ) {
        if (!hideHomeUserCard) item("qq_welcome", contentType = "home_profile") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeProfileHeader(
                    avatarUri = qqAccountAvatar(user),
                    displayName = user?.nickname ?: tr("qq_music", "QQ音乐"),
                    signature = if (user != null && user.userId > 0L) "QQ ${user.userId}" else tr("account_manage", "管理账号与连接"),
                    bannerStyle = bannerConfig.style,
                    bannerUri = bannerConfig.imagePath,
                    styleConfig = styleConfig,
                    immersiveTopPadding = immersiveTopPadding,
                    pageMargin = pageMargin,
                    contentStartInset = railBleed,
                    motionPlayMode = bannerConfig.motionPlayMode,
                    pullState = immersivePull,
                    listening = rememberHomeListeningSnapshot(model),
                    onClick = login,
                )
                if (user == null) {
                    Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                        Preference(tr("qq_login_required", "请先登录 QQ音乐"), tr("account_manage", "管理账号与连接"), onClick = login)
                    }
                }
            }
        }
        visibleSections.forEachIndexed { visibleIndex, sectionId ->
            val showTitle = visibleIndex > 0
            when (sectionId) {
                "liked" -> item("qq_liked_songs", contentType = "home_liked") {
                    val qqHasUser = user != null || model.app.qqUin.isNotBlank() || model.app.qqCookie.isNotBlank()
                    val liked = model.qqPlaylists.firstOrNull { it.specialType == 5 }
                    HomeLikedSongsCard(
                        model = model,
                        artwork = rememberLikedPlaylistCover(model, liked),
                        subtitle = homeLikedSubtitle(qqHasUser, liked?.count ?: 0, model.qqLoading),
                        loggedIn = qqHasUser,
                        isKugou = false,
                        modifier = Modifier.padding(horizontal = itemHorizontalPadding),
                        onClick = {
                            when {
                                !qqHasUser -> login()
                                liked != null -> model.openCloudPlaylist(liked)
                            }
                        },
                    )
                }
                "shuffle_pick" -> if (qqShuffleSongs.isNotEmpty()) item("qq_shuffle_pick", contentType = "home_shuffle_pick") {
                    ShufflePickSection(
                        songs = qqShuffleSongs,
                        model = model,
                        horizontalPadding = itemHorizontalPadding,
                        rowContentPadding = rowContentPadding,
                        showTitle = true,
                        accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                        onShuffle = { qqShuffleSeed = kotlin.random.Random.nextInt() },
                    )
                }
                "daily_radar" -> if (spotlightCards.isNotEmpty()) item("qq_daily_radar", contentType = "home_spotlight") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (showTitle) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudHomeHeader(tr("today_for_you", "今日精选"))
                            }
                        }
                        HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            spotlightItems(model, spotlightCards, activeBannerTheme, isBlurBg)
                        }
                    }
                }
                "singles" -> if (singles != null) item("qq_singles", contentType = "home_singles") {
                    CloudSinglesSection(
                        model = model,
                        state = singles,
                        horizontalPadding = itemHorizontalPadding,
                        accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                        showTitle = showTitle,
                        coverflowEnabled = homeCoverflowKey(HomeSectionTarget.QQ, "singles") in model.settings.value.homeCoverflowSections,
                    )
                }
                "playlists" -> if (recommended.isNotEmpty()) item("qq_playlists", contentType = "home_qq_playlists") {
                    val staggerPlayed = remember { mutableSetOf<String>() }
                    val coverflowEnabled = homeCoverflowKey(HomeSectionTarget.QQ, "playlists") in model.settings.value.homeCoverflowSections
                    val rec = recommended.take(12)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showTitle) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudHomeHeader(tr("recommended_playlists", "推荐歌单"))
                            }
                        }
                        if (coverflowEnabled && rec.size > 1) {
                            HomeCoverflowPlaylistStrip(
                                playlists = rec,
                                model = model,
                                margin = itemHorizontalPadding,
                                accent = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary,
                                resetKey = rec.map { it.id },
                            ) { index -> rec.getOrNull(index)?.let(model::openCloudPlaylist) }
                        } else {
                            HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(rec, key = { _, it -> it.id }, contentType = { _, _ -> "cloud_feature_card" }) { index, playlist ->
                                    CloudFeatureCard(
                                        playlist.name,
                                        rememberPlaylistCover(model, playlist),
                                        Modifier.width(142.dp).homeStaggerReveal(staggerPlayed, "qq-${playlist.id}", index),
                                    ) { model.openCloudPlaylist(playlist) }
                                }
                            }
                        }
                    }
                }
                "charts" -> if (model.qqCharts.any { it.charts.isNotEmpty() }) item("qq_charts", contentType = "home_charts") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("charts", "排行榜"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent, onClick = onCharts,
                            )
                        }
                        val charts = model.qqCharts.firstOrNull()?.charts.orEmpty().take(4)
                        CloudHomeChartsRow(
                            charts = charts.map { it.toChartCard(model) },
                            contentPadding = rowContentPadding,
                            bannerTheme = activeBannerTheme,
                            isBlurBg = isBlurBg,
                        )
                    }
                }
                "discover_albums" -> if (model.qqDiscoverAlbums.isNotEmpty() || model.qqDiscoverAlbumsFailed) item("qq_discover_albums", contentType = "home_discover_albums") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(Modifier.padding(horizontal = itemHorizontalPadding), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { CloudHomeHeader(tr("discover_albums", "发现专辑")) }
                            IconButton(onClick = { model.refreshQqDiscoverAlbums(force = true) }, modifier = Modifier.size(44.dp)) {
                                Image(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新"), Modifier.size(22.dp),
                                    colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary))
                            }
                        }
                        if (model.qqDiscoverAlbums.isNotEmpty()) {
                            CloudAlbumRow(model.qqDiscoverAlbums, model, rowContentPadding)
                        }
                        if (model.qqDiscoverAlbumsLoading || model.qqDiscoverAlbumsFailed) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudPagingFooter(model.qqDiscoverAlbumsLoading, model.qqDiscoverAlbumsFailed) {
                                    model.refreshQqDiscoverAlbums(force = true)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (needQqFeed && recommended.isEmpty() && !qqHomeLoading && (model.qqLoading || model.qqFailed)) item("qq_loading", contentType = "home_footer") {
            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                CloudPagingFooter(model.qqLoading, model.qqFailed, model::refreshQq)
            }
        }
    }
}

@Composable
private fun ListeningReportCapsuleButton(
    accent: Color,
    bannerTheme: HomeBannerTheme?,
    isBlurBg: Boolean,
    onClick: () -> Unit,
) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val customTheme = bannerTheme?.takeIf { it.isCustom }
    val pillBg = when {
        customTheme != null -> if (isBlurBg) {
            customTheme.cardContainer.copy(alpha = if (dark) 0.78f else 0.84f)
        } else {
            customTheme.cardContainer
        }
        LocalAppUiStyle.current == AppUiStyle.MATERIAL -> rememberActiveExpressiveScheme().secondaryContainer
        LocalAppUiStyle.current == AppUiStyle.ONE -> Color(rememberActiveOneUiPalette().chip)
        else -> accent.copy(alpha = if (dark) 0.18f else 0.12f)
    }
    val pillFg = when {
        customTheme != null -> customTheme.accent
        LocalAppUiStyle.current == AppUiStyle.MATERIAL -> rememberActiveExpressiveScheme().onSecondaryContainer
        LocalAppUiStyle.current == AppUiStyle.ONE -> Color(rememberActiveOneUiPalette().onChip)
        else -> accent
    }
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(pillBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Image(
            imageVector = MiuixIcons.Symbol.Notes.toImageVector(),
            contentDescription = null,
            modifier = Modifier.size(15.dp),
            colorFilter = ColorFilter.tint(pillFg),
        )
        Text(
            text = tr("report_short", "报告"),
            color = pillFg,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun CloudHomeHeader(
    title: String,
    arrow: Boolean = false,
    accentOverride: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    if (LocalAppUiStyle.current == AppUiStyle.ONE) {
        val palette = rememberActiveOneUiPalette()
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp).clip(RoundedCornerShape(14.dp)).clickable(enabled = arrow, onClick = onClick).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.weight(1f), color = Color(palette.text), fontSize = 19.sp, fontWeight = FontWeight.Bold)
            trailing?.invoke()
            if (arrow) Image(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(20.dp), colorFilter = ColorFilter.tint(accentOverride ?: Color(palette.accentDeep)))
        }
        return
    }
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp).clip(RoundedCornerShape(14.dp)).clickable(enabled = arrow, onClick = onClick).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.weight(1f), color = scheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            trailing?.invoke()
            if (arrow) Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(accentOverride ?: scheme.onSecondaryContainer))
            }
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable(enabled = arrow, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold)
        trailing?.invoke()
        if (arrow) Image(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(accentOverride ?: MiuixTheme.colorScheme.primary))
    }
}

@Composable
internal fun CloudRecommendedPage(model: AuraViewModel, padding: PaddingValues) {
    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(contentType = "recommended_header") { Text(tr("recommended_playlists", "推荐歌单"), style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold) }
        items(
            model.cloudRecommendedPlaylists.filter { it.section == "recommended" },
            key = { "recommended-${it.id}" },
            contentType = { "recommended_row" },
        ) { item ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(MiuixTheme.colorScheme.surfaceContainer).clickable { model.openCloudHomeItem(item) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Artwork(item.artwork, Modifier.size(64.dp), cornerRadius = 12.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    if (item.subtitle.isNotBlank()) Text(item.subtitle, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp)
                }
                Image(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary))
            }
        }
    }
}

/** 酷狗推荐歌单列表页（首页 / 我的 → 推荐歌单）。 */
@Composable
internal fun KugouRecommendedPage(model: AuraViewModel, padding: PaddingValues) {
    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(model.kugouRecommended, key = { "kugou-rec-${it.id}" }, contentType = { "kugou_recommended_row" }) { item ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .clickable { model.openCloudPlaylist(item) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(item.artwork, Modifier.size(64.dp), cornerRadius = 12.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    if (item.count > 0) {
                        Text(
                            "${item.count} ${tr("song_count", "首歌曲")}",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                        )
                    }
                }
                Image(
                    MiuixIcons.Symbol.ChevronForward.toImageVector(),
                    null,
                    Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary),
                )
            }
        }
        if (model.kugouRecommended.isEmpty()) item {
            Text(
                tr("no_kugou_playlists", "暂无推荐歌单"),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(20.dp),
            )
        }
    }
}

private data class CloudSpotlightCard(
    val key: String,
    val eyebrow: String,
    val title: String,
    val artwork: String,
    val onOpen: () -> Unit,
    val onPlay: () -> Unit,
)

private fun androidx.compose.foundation.lazy.LazyListScope.spotlightItems(
    model: AuraViewModel,
    cards: List<CloudSpotlightCard>,
    bannerTheme: HomeBannerTheme?,
    isBlurBg: Boolean,
) {
    // 模型在 item lambda 内传入：只有正在播放的卡片会读取 playing，避免整行随播放状态重组。
    items(cards, key = { it.key }, contentType = { "home_spotlight_tile" }) { card -> CloudSpotlightTile(card, model, bannerTheme, isBlurBg) }
}

@Composable
private fun qqSpotlightCards(model: AuraViewModel, login: () -> Unit): List<CloudSpotlightCard> {
    val provider = tr("qq_music", "QQ音乐")
    val loading = tr("loading", "加载中…")
    val retry = tr("qq_spotlight_unavailable", "暂未获取到内容，点击重试")
    val retryLoad: () -> Unit = { model.refreshQqSpotlight(force = true) }
    val loggedIn = model.qqAccount != null || model.app.qqCookie.isNotBlank()

    fun trackCard(key: String, title: String, songs: List<Song>, requiresLogin: Boolean = false): CloudSpotlightCard {
        val artwork = songs.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
        val unavailableAction = if (requiresLogin && !loggedIn) login else retryLoad
        val subtitle = when {
            requiresLogin && !loggedIn -> tr("qq_login_required", "请先登录 QQ音乐")
            songs.isNotEmpty() -> provider
            model.qqSpotlightLoading -> loading
            else -> retry
        }
        return CloudSpotlightCard(key, subtitle, title, artwork,
            onOpen = { if (songs.isEmpty()) unavailableAction() else model.openQqSpotlightSongs(key, title, songs, artwork) },
            onPlay = { if (songs.isEmpty()) unavailableAction() else model.play(songs, 0) },
        )
    }

    val collected = model.qqCollectedPlaylist
    val collectedPlaylist = collected?.playlist
    val millionTitle = tr("qq_million_collections", "百万收藏")
    val collectedTitle = if (collected != null && collected.favorites < 1_000_000) {
        tr("qq_popular_collections", "热门收藏")
    } else millionTitle
    return listOf(
        trackCard("daily", tr("qq_daily_30", "每日推荐 30 首"), model.qqDailySongs, requiresLogin = true),
        CloudSpotlightCard(
            "collected", collectedPlaylist?.name ?: if (model.qqSpotlightLoading) loading else retry,
            collectedTitle, collectedPlaylist?.let { rememberPlaylistCover(model, it) }.orEmpty(),
            onOpen = { if (collectedPlaylist == null) retryLoad() else model.openCloudPlaylist(collectedPlaylist) },
            onPlay = { if (collectedPlaylist == null) retryLoad() else model.playQqHomePlaylist(collectedPlaylist) },
        ),
        trackCard("new_songs", tr("qq_new_releases", "新歌推荐"), model.qqNewSongs),
    )
}

/** 酷狗概念版「今日精选」横滑卡：每日推荐、猜你喜欢、新歌速递、榜单与推荐歌单，样式与网易云一致。 */
@Composable
private fun kugouSpotlightCards(model: AuraViewModel, login: () -> Unit): List<CloudSpotlightCard> {
    val today = tr("today_for_you", "今日精选")
    val dailyTitle = tr("daily_recommend", "每日推荐")
    val guessTitle = tr("kugou_guess_for_you", "猜你喜欢")
    val newTitle = tr("new_songs", "新歌速递")
    val chartsTitle = tr("charts", "排行榜")
    val playlistTitle = tr("recommended_playlists", "推荐歌单")
    val loggedIn = model.kugouLoggedIn
    val daily = model.kugouDailySongs
    val guess = model.kugouGuessSongs
    val fresh = model.kugouNewSongs
    val chart = model.kugouCharts.firstOrNull()
    val playlist = model.kugouRecommended.firstOrNull()
    return buildList {
        // 每日推荐（需登录）：未登录时点击去登录，已登录但列表为空时点击重试。
        val dailyArtwork = daily.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
        val dailyAction: () -> Unit = {
            when {
                daily.isNotEmpty() -> Unit
                !loggedIn -> login()
                else -> model.refreshKugouHome(force = true)
            }
        }
        add(
            CloudSpotlightCard(
                key = "kugou-daily",
                eyebrow = today,
                title = dailyTitle,
                artwork = dailyArtwork,
                onOpen = { if (daily.isEmpty()) dailyAction() else model.openKugouDaily() },
                onPlay = { if (daily.isEmpty()) dailyAction() else model.playKugouDaily() },
            )
        )
        // 猜你喜欢：复用酷狗「心动」个性化推荐，本地集合页打开。
        val guessArtwork = guess.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
        add(
            CloudSpotlightCard(
                key = "kugou-guess",
                eyebrow = today,
                title = guessTitle,
                artwork = guessArtwork,
                onOpen = {
                    if (guess.isEmpty()) model.refreshKugouGuess(force = true)
                    else model.openCollection(MusicCollection("kugou:guess", guessTitle, "", guess, guessArtwork))
                },
                onPlay = {
                    if (guess.isEmpty()) model.refreshKugouGuess(force = true) else model.play(guess, 0)
                },
            )
        )
        if (fresh.isNotEmpty()) {
            add(
                CloudSpotlightCard(
                    key = "kugou-new",
                    eyebrow = today,
                    title = newTitle,
                    artwork = fresh.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty(),
                    onOpen = { model.openKugouNew() },
                    onPlay = { model.playKugouNew() },
                )
            )
        }
        if (chart != null) {
            add(
                CloudSpotlightCard(
                    key = "kugou-chart-${chart.id}",
                    eyebrow = today,
                    title = chart.name.ifBlank { chartsTitle },
                    artwork = chart.artwork,
                    onOpen = { model.openKugouChart(chart) },
                    onPlay = { model.playKugouChart(chart) },
                )
            )
        }
        if (playlist != null) {
            add(
                CloudSpotlightCard(
                    key = "kugou-playlist-${playlist.id}",
                    eyebrow = today,
                    title = playlist.name.ifBlank { playlistTitle },
                    artwork = rememberPlaylistCover(model, playlist),
                    onOpen = { model.openCloudPlaylist(playlist) },
                    onPlay = { model.playKugouHomePlaylist(playlist) },
                )
            )
        }
    }
}

@Composable
private fun rememberSpotlightCards(
    model: AuraViewModel,
    loggedIn: Boolean,
    feature: List<CloudHomeItem>,
    radar: List<CloudHomeItem>,
): List<CloudSpotlightCard> {
    val dailyLabel = tr("daily_recommendation", "每日推荐")
    val radarLabel = tr("radar_playlist", "雷达歌单")
    val featuredLabel = tr("featured_playlist", "精选歌单")
    val todayLabel = tr("today_for_you", "今日精选")
    val neteaseLabel = tr("netease", "网易云音乐")
    val dailySongs = model.cloudDailySongs
    val hasDailyFeature = feature.any { it.section == "daily" }

    return buildList {
        if (!hasDailyFeature && loggedIn && dailySongs.isNotEmpty()) {
            val artwork = dailySongs.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
            add(
                CloudSpotlightCard(
                    key = "daily-songs",
                    eyebrow = todayLabel,
                    title = dailyLabel,
                    artwork = artwork,
                    onOpen = { model.openCollection(MusicCollection("cloud:daily", dailyLabel, "", dailySongs, artwork)) },
                    onPlay = { model.play(dailySongs, 0) },
                )
            )
        }
        feature.filter { it.section == "daily" }.take(2).forEach { card ->
            val normalizedTitle = if (card.title.contains("每日推荐") || card.title.equals("Daily 30", ignoreCase = true)) {
                dailyLabel
            } else {
                card.title
            }
            add(
                CloudSpotlightCard(
                    key = "daily-${card.id}",
                    eyebrow = todayLabel,
                    title = normalizedTitle,
                    artwork = card.artwork,
                    onOpen = { model.openCloudHomeItem(card) },
                    onPlay = { model.playCloudHomeItem(card) },
                )
            )
        }
        // 漫游模式（私人FM）已独立为提取色玻璃卡分区，不再混在今日精选里。
        radar.take(6).forEach { card ->
            add(
                CloudSpotlightCard(
                    key = "radar-${card.id}",
                    eyebrow = if (card.title == radarLabel) neteaseLabel else radarLabel,
                    title = card.title,
                    artwork = card.artwork,
                    onOpen = { model.openCloudHomeItem(card) },
                    onPlay = { model.playCloudHomeItem(card) },
                )
            )
        }
        feature.filter { it.section != "daily" }.take(2).forEach { card ->
            add(
                CloudSpotlightCard(
                    key = "feature-${card.id}",
                    eyebrow = if (card.title == featuredLabel) neteaseLabel else featuredLabel,
                    title = card.title,
                    artwork = card.artwork,
                    onOpen = { model.openCloudHomeItem(card) },
                    onPlay = { model.playCloudHomeItem(card) },
                )
            )
        }
    }
}

@Composable
private fun CloudSpotlightTile(
    card: CloudSpotlightCard,
    model: AuraViewModel,
    bannerTheme: HomeBannerTheme? = null,
    isBlurBg: Boolean = false,
) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val resolvedTheme = when {
        bannerTheme == null -> null
        bannerTheme.isCustom -> bannerTheme
        else -> rememberHomeBannerTheme(card.artwork).takeIf { it.isCustom }
    }
    val cardColors = if (resolvedTheme != null) {
        val fill = if (isBlurBg) {
            resolvedTheme.cardContainer.copy(alpha = if (dark) 0.72f else 0.78f)
        } else {
            resolvedTheme.cardContainer
        }
        top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(color = fill)
    } else {
        top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors()
    }
    val eyebrowColor = resolvedTheme?.mutedInk ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
    val playBgColor = resolvedTheme?.accent ?: MiuixTheme.colorScheme.primary
    val playFgColor = resolvedTheme?.onAccent ?: MiuixTheme.colorScheme.onPrimary

    val seamlessSource = rememberSeamlessCardSource(
        cornerRadius = 20.dp,
        containerColor = cardColors.color,
    )
    // 卡片本身不再整体可点：封面/文字区与播放按钮各自独立可点，避免嵌套点击导致播放按钮无响应。
    SeamlessCard(
        modifier = Modifier.width(178.dp).then(seamlessSource?.modifier ?: Modifier),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(10.dp),
        colors = cardColors,
        showIndication = false,
    ) {
        Artwork(
            uri = card.artwork,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(13.dp))
                .clickable { seamlessSource.runClick(card.onOpen) },
            cornerRadius = 13.dp,
            requestSizePx = CloudHomeSpotlightArtworkPx,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { seamlessSource.runClick(card.onOpen) },
            ) {
                Text(
                    text = card.eyebrow,
                    color = eyebrowColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = card.title,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val active = model.spotlightPlayingKey == card.key
            val isPaused = active && model.playing
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(32.dp)
                    .homePressBloom(
                        glowColor = playFgColor,
                        pressScale = 1.18f,
                        flashAlpha = 0.45f,
                        onClick = {
                            if (model.spotlightPlayingKey == card.key) model.togglePlayback()
                            else model.playFromSpotlight(card.key) { card.onPlay() }
                        },
                    )
                    .clip(RoundedCornerShape(999.dp))
                    .background(playBgColor),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(if (isPaused) R.drawable.ic_player_pause else R.drawable.ic_player_play),
                    contentDescription = if (isPaused) tr("pause", "暂停") else tr("play", "播放"),
                    modifier = Modifier.size(13.dp),
                    colorFilter = ColorFilter.tint(playFgColor),
                )
            }
        }
    }
}

/** 三音源首页共用的「我喜欢的音乐」卡片：直接复用收藏页同款大卡与一镜展开转场。 */
@Composable
private fun HomeLikedSongsCard(
    model: AuraViewModel,
    artwork: String,
    subtitle: String,
    loggedIn: Boolean,
    isKugou: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    LikedMusicHeroCard(
        model = model,
        artwork = artwork,
        subtitle = subtitle,
        loggedIn = loggedIn,
        isKugou = isKugou,
        onClick = onClick,
        modifier = modifier,
    )
}

@Composable
private fun homeLikedSubtitle(loggedIn: Boolean, count: Int, loading: Boolean): String = when {
    !loggedIn -> tr("login_to_sync_favorites", "登录后同步收藏")
    count > 0 -> "$count ${tr("song_count", "首歌曲")}"
    loading -> tr("syncing", "正在同步…")
    else -> tr("no_songs_yet", "暂无歌曲")
}

@Composable
private fun CloudFeatureCard(title: String, artwork: String, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    val seamlessSource = rememberSeamlessCardSource(
        cornerRadius = 18.dp,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
        onPress = { prefetchHomeBannerTheme(context, artwork) },
    )
    Box(
        modifier.height(174.dp)
            .then(seamlessSource?.modifier ?: Modifier)
            .clip(RoundedCornerShape(18.dp))
            .clickable { seamlessSource.runClick(onClick) },
    ) {
        Artwork(artwork, Modifier.fillMaxSize(), cornerRadius = 18.dp, adaptIrregular = false, requestSizePx = PlaylistCoverRequestPx)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .78f)))))
        Text(title, Modifier.align(Alignment.BottomStart).padding(13.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun CloudHomeItemRow(
    items: List<CloudHomeItem>,
    model: AuraViewModel,
    contentPadding: PaddingValues = PaddingValues(0.dp),
) {
    val staggerPlayed = remember { mutableSetOf<String>() }
    HomeEdgeFadeLazyRow(contentPadding = contentPadding, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        itemsIndexed(
            items,
            key = { _, it -> "home-${it.kind}-${it.id}" },
            contentType = { _, _ -> "home_item_card" },
        ) { index, item ->
            val itemKey = "home-${item.kind}-${item.id}"
            val context = LocalContext.current
            val seamlessSource = rememberSeamlessCardSource(
                cornerRadius = 16.dp,
                containerColor = MiuixTheme.colorScheme.surfaceContainer,
                onPress = { prefetchHomeBannerTheme(context, item.artwork) },
            )
            Column(Modifier.width(124.dp).homeStaggerReveal(staggerPlayed, itemKey, index).clickable {
                seamlessSource.runClick { model.openCloudHomeItem(item) }
            }) {
                Artwork(item.artwork, Modifier.fillMaxWidth().aspectRatio(1f).then(seamlessSource?.modifier ?: Modifier))
                Text(item.title, Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MiuixTheme.textStyles.body2)
                if (item.subtitle.isNotBlank()) Text(item.subtitle, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun CloudHomeBannerStack(items: List<CloudHomeItem>, model: AuraViewModel) {
    if (items.isEmpty()) return
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val density = LocalDensity.current
    val overviewOpener = LocalBannerOverviewOpener.current
    val screenWidthPx = LocalWindowInfo.current.containerSize.width.toFloat()
    val overviewThresholdPx = screenWidthPx * 0.35f
    val bannerSource = rememberSeamlessCardSource(
        cornerRadius = 18.dp,
        containerColor = MiuixTheme.colorScheme.surfaceContainerHigh,
    )

    val drag = remember(items) { Animatable(0f) }
    val promote = remember(items) { Animatable(0f) }
    val settle = remember(items) { Animatable(1f) }
    var index by remember(items) { mutableIntStateOf(0) }
    var isDragging by remember(items) { mutableStateOf(false) }
    var overviewTriggered by remember(items) { mutableStateOf(false) }
    var recentlySwitched by remember(items) { mutableStateOf(false) }
    var interactionTick by remember(items) { mutableIntStateOf(0) }
    var cardBoundsInWindow by remember { mutableStateOf(Rect.Zero) }

    fun openBannerItem(item: CloudHomeItem) {
        if (item.actionType == "url" &&
            (item.subtitle.startsWith("https://") || item.subtitle.startsWith("http://"))
        ) {
            openUrl(context, item.subtitle)
        } else {
            model.openCloudHomeItem(item)
        }
    }

    // 落位弹性：新卡从轻微放大 1.035 回落到 1.0，只由切页动作触发。
    fun playBannerSettle() {
        scope.launch {
            settle.stop()
            settle.snapTo(1.035f)
            settle.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
    }

    LaunchedEffect(recentlySwitched, isDragging, interactionTick) {
        if (recentlySwitched && !isDragging) {
            delay(5_000L)
            recentlySwitched = false
        }
    }

    val peekState = animateFloatAsState(
        targetValue = if (items.size > 1 && (recentlySwitched || isDragging)) 1f else 0f,
        animationSpec = tween(durationMillis = if (recentlySwitched || isDragging) 240 else 420, easing = FastOutSlowInEasing),
        label = "banner_peek",
    )
    val dragFanState = animateFloatAsState(
        targetValue = if (items.size > 1 && isDragging) 1f else 0f,
        animationSpec = tween(durationMillis = if (isDragging) 160 else 280, easing = FastOutSlowInEasing),
        label = "banner_drag_fan",
    )
    // 只把阈值布尔值放到组合期：连续变化的 peek/dragFan 都在 layout/graphicsLayer 阶段读取。
    val showPeek by remember(items) { derivedStateOf { peekState.value > 0.01f } }
    val deepStack by remember(items) { derivedStateOf { isDragging || promote.value > 0.01f } }

    val safeIndex = index % items.size
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .bannerPeekBuffer(peekState, dragFanState),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxWidth(),
        ) {
            val cardWidthPx = with(density) { maxWidth.coerceAtLeast(120.dp).toPx() }
            val swipeThresholdPx = with(density) { 56.dp.toPx() }
            val exitDistancePx = cardWidthPx * 1.15f
            // 参考 Melody 的自适应卡片：横向保持接近 2.2:1，极端短屏再按屏高压缩。
            val cardHeight = (maxWidth / 2.2f).coerceIn(128.dp, 172.dp)
                .coerceAtMost((screenHeightDp * 0.24f).coerceAtLeast(112.dp))

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(cardHeight)
                    .pointerInput(items, cardWidthPx, overviewThresholdPx) {
                        if (items.size <= 1) return@pointerInput
                        detectHorizontalDragGestures(
                            onDragStart = {
                                overviewTriggered = false
                                isDragging = true
                                recentlySwitched = true
                                interactionTick++
                            },
                            onHorizontalDrag = { _, delta ->
                                if (overviewTriggered) return@detectHorizontalDragGestures
                                val nextDrag = (drag.value + delta).coerceIn(-exitDistancePx, exitDistancePx)
                                if (overviewOpener != null && nextDrag > overviewThresholdPx && delta > 0f) {
                                    overviewTriggered = true
                                    isDragging = false
                                    recentlySwitched = true
                                    interactionTick++
                                    val liveBounds = if (cardBoundsInWindow.width > 0f) {
                                        cardBoundsInWindow.translate(nextDrag, -with(density) { 7.dp.toPx() })
                                    } else {
                                        Rect.Zero
                                    }
                                    overviewOpener(
                                        BannerOverviewRequest(
                                            items = items,
                                            initialIndex = safeIndex,
                                            sourceBounds = liveBounds,
                                            onSelectIndex = { selectedIdx ->
                                                index = selectedIdx.coerceIn(0, items.lastIndex)
                                                recentlySwitched = true
                                                interactionTick++
                                                playBannerSettle()
                                            },
                                            onOpenItem = ::openBannerItem,
                                        ),
                                    )
                                    scope.launch {
                                        drag.snapTo(0f)
                                        promote.snapTo(0f)
                                    }
                                    return@detectHorizontalDragGestures
                                }
                                scope.launch { drag.snapTo(nextDrag) }
                            },
                            onDragCancel = {
                                isDragging = false
                                interactionTick++
                                if (overviewTriggered) {
                                    overviewTriggered = false
                                    return@detectHorizontalDragGestures
                                }
                                scope.launch {
                                    coroutineScope {
                                        launch { drag.animateTo(0f, AuraMotion.snappy()) }
                                        launch { promote.animateTo(0f, AuraMotion.scaledTween(200)) }
                                    }
                                }
                            },
                            onDragEnd = {
                                isDragging = false
                                interactionTick++
                                if (overviewTriggered) {
                                    overviewTriggered = false
                                    return@detectHorizontalDragGestures
                                }
                                scope.launch {
                                    val deltaX = drag.value
                                    if (kotlin.math.abs(deltaX) > swipeThresholdPx) {
                                        val exitSign = if (deltaX < 0f) -1f else 1f
                                        coroutineScope {
                                            launch {
                                                drag.animateTo(
                                                    exitSign * exitDistancePx,
                                                    tween(210, easing = FastOutSlowInEasing),
                                                )
                                            }
                                            launch {
                                                promote.animateTo(
                                                    1f,
                                                    tween(210, easing = FastOutSlowInEasing),
                                                )
                                            }
                                        }
                                        // WYSIWYG: always promote the exact card revealed directly beneath.
                                        index = (index + 1) % items.size
                                        drag.snapTo(0f)
                                        promote.snapTo(0f)
                                        playBannerSettle()
                                    } else {
                                        coroutineScope {
                                            launch { drag.animateTo(0f, AuraMotion.snappy()) }
                                            launch { promote.animateTo(0f, AuraMotion.scaledTween(200)) }
                                        }
                                    }
                                }
                            },
                        )
                    },
            ) {
                val current = items[safeIndex]
                val cardSlotModifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth()
                    .height(cardHeight)

                // 4th card fades in at 3rd-card pose during seamless promotion. 背卡使用小尺寸
                // 预模糊封面，既不做全尺寸解码，也不叠加实时 RenderEffect blur。
                if (items.size >= 4 && deepStack) {
                    val back3 = items[(safeIndex + 3) % items.size]
                    CloudBannerBackCard(
                        item = back3,
                        modifier = cardSlotModifier
                            .zIndex(0f)
                            .graphicsLayer {
                                val effectivePromote = bannerEffectivePromote(
                                    drag.value, cardWidthPx, isDragging, overviewTriggered, promote.value,
                                )
                                val pose = bannerBackPose(3, peekState.value, dragFanState.value, effectivePromote)
                                translationX = with(density) { pose.txDp.dp.toPx() }
                                translationY = with(density) { pose.tyDp.dp.toPx() }
                                rotationZ = pose.rotation
                                scaleX = pose.scale
                                scaleY = pose.scale
                                alpha = pose.alpha
                                shadowElevation = with(density) { pose.shadowDp.dp.toPx() }
                                shape = RoundedCornerShape(18.dp)
                                clip = true
                            },
                    )
                }

                // 3rd card: lightweight pre-blurred layer, only composed while dragging/promoting.
                if (items.size >= 3 && deepStack) {
                    val back2 = items[(safeIndex + 2) % items.size]
                    CloudBannerBackCard(
                        item = back2,
                        modifier = cardSlotModifier
                            .zIndex(1f)
                            .graphicsLayer {
                                val effectivePromote = bannerEffectivePromote(
                                    drag.value, cardWidthPx, isDragging, overviewTriggered, promote.value,
                                )
                                val pose = bannerBackPose(2, peekState.value, dragFanState.value, effectivePromote)
                                translationX = with(density) { pose.txDp.dp.toPx() }
                                translationY = with(density) { pose.tyDp.dp.toPx() }
                                rotationZ = pose.rotation
                                scaleX = pose.scale
                                scaleY = pose.scale
                                alpha = pose.alpha
                                shadowElevation = with(density) { pose.shadowDp.dp.toPx() }
                                shape = RoundedCornerShape(18.dp)
                                clip = true
                            },
                    )
                }

                // 2nd / peek card：平态最多只保留前卡 + 这一张，拖拽时再组合第 3/4 张。
                if (items.size >= 2 && (showPeek || deepStack)) {
                    val back1 = items[(safeIndex + 1) % items.size]
                    CloudHomeBannerCard(
                        item = back1,
                        enableGlassBackdrop = false,
                        modifier = cardSlotModifier
                            .zIndex(2f)
                            .graphicsLayer {
                                val effectivePromote = bannerEffectivePromote(
                                    drag.value, cardWidthPx, isDragging, overviewTriggered, promote.value,
                                )
                                val pose = bannerBackPose(1, peekState.value, dragFanState.value, effectivePromote)
                                translationX = with(density) { pose.txDp.dp.toPx() }
                                translationY = with(density) { pose.tyDp.dp.toPx() }
                                rotationZ = pose.rotation
                                scaleX = pose.scale
                                scaleY = pose.scale
                                alpha = pose.alpha
                                shadowElevation = with(density) { pose.shadowDp.dp.toPx() }
                                shape = RoundedCornerShape(18.dp)
                                clip = true
                            },
                    )
                }

                // Front card (#1)：只把高频拖拽/peek 状态放到 graphicsLayer 内读取。
                CloudHomeBannerCard(
                    item = current,
                    imageParallax = { (drag.value / cardWidthPx).coerceIn(-1f, 1f) },
                    modifier = cardSlotModifier
                        .zIndex(3f)
                        .then(bannerSource?.modifier ?: Modifier)
                        .onGloballyPositioned { coords ->
                            val pos = coords.positionInWindow()
                            cardBoundsInWindow = Rect(pos.x, pos.y, pos.x + coords.size.width, pos.y + coords.size.height)
                        }
                        .graphicsLayer {
                            val dragValue = drag.value
                            val dragRatio = (dragValue / cardWidthPx).coerceIn(-1f, 1f)
                            val fan = dragFanState.value
                            val peek = peekState.value
                            translationX = dragValue
                            translationY = with(density) { (-7.dp * fan).toPx() }
                            rotationZ = dragRatio * 5.5f
                            val activeScale = (1f + 0.012f * fan) * settle.value
                            scaleX = activeScale
                            scaleY = activeScale
                            alpha = 1f - kotlin.math.abs(dragRatio) * 0.14f
                            shadowElevation = with(density) { (2.dp + 4.dp * peek + 6.dp * fan).toPx() }
                            shape = RoundedCornerShape(18.dp)
                            clip = true
                        }
                        .clickable {
                            if (!isDragging && !overviewTriggered) {
                                bannerSource.runClick { openBannerItem(current) }
                            }
                        },
                )
            }
        }

        if (items.size > 1) {
            val compact = items.size > 8
            val dotSpacing = if (compact) 5.dp else 6.dp
            val activeDotColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.85f)
            val inactiveDotColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.22f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val height = (20.dp * peekState.value).roundToPx()
                        val placeable = measurable.measure(constraints.copy(minHeight = 0))
                        layout(placeable.width, height) {
                            placeable.place(0, (height - placeable.height) / 2)
                        }
                    }
                    .graphicsLayer { alpha = peekState.value },
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(dotSpacing),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.indices.forEach { dotIndex ->
                        val active = dotIndex == safeIndex
                        val dotSize = when {
                            active && compact -> 6.dp
                            active -> 7.dp
                            compact -> 4.5.dp
                            else -> 5.dp
                        }
                        Box(
                            Modifier
                                .size(dotSize)
                                .clip(CircleShape)
                                .background(if (active) activeDotColor else inactiveDotColor)
                                .clickable {
                                    if (peekState.value > 0.35f) {
                                        if (dotIndex != safeIndex) {
                                            index = dotIndex
                                            playBannerSettle()
                                        }
                                        recentlySwitched = true
                                        interactionTick++
                                    }
                                },
                        )
                    }
                }
            }
        }
    }
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float = start + (end - start) * fraction

private data class BannerCardPose(
    val rotation: Float,
    val txDp: Float,
    val tyDp: Float,
    val scale: Float,
    val alpha: Float,
    val shadowDp: Float,
)

private fun bannerEffectivePromote(
    drag: Float,
    cardWidthPx: Float,
    dragging: Boolean,
    overviewTriggered: Boolean,
    promote: Float,
): Float {
    val dragPromote = if (dragging && !overviewTriggered) {
        (kotlin.math.abs(drag) / (cardWidthPx * 0.85f)).coerceIn(0f, 0.85f)
    } else {
        0f
    }
    return maxOf(promote, dragPromote).coerceIn(0f, 1f)
}

private fun bannerBackPose(back: Int, peek: Float, fan: Float, effectivePromote: Float): BannerCardPose {
    val rot1Base = lerpFloat(2.6f, 4.5f, fan) * peek
    val tx1Base = lerpFloat(5f, 10f, fan) * peek
    val ty1Base = lerpFloat(-2f, 13f, fan) * peek
    val scale1Base = lerpFloat(0.97f, 0.965f, fan)
    val alpha1Base = lerpFloat(0.90f, 0.94f, fan) * peek
    val rot2Base = lerpFloat(-3.2f, -5.5f, fan) * peek
    val tx2Base = lerpFloat(-6f, -10f, fan) * peek
    val ty2Base = lerpFloat(-3f, 17f, fan) * peek
    val scale2Base = lerpFloat(0.94f, 0.935f, fan)
    val alpha2Base = lerpFloat(0.76f, 0.84f, fan) * peek
    return when (back) {
        1 -> BannerCardPose(
            rotation = lerpFloat(rot1Base, 0f, effectivePromote),
            txDp = lerpFloat(tx1Base, 0f, effectivePromote),
            tyDp = lerpFloat(ty1Base, 0f, effectivePromote),
            scale = lerpFloat(scale1Base, 1f, effectivePromote),
            alpha = lerpFloat(alpha1Base, 1f, effectivePromote),
            shadowDp = lerpFloat(6f, 8f, effectivePromote),
        )
        2 -> BannerCardPose(
            rotation = lerpFloat(rot2Base, rot1Base, effectivePromote),
            txDp = lerpFloat(tx2Base, tx1Base, effectivePromote),
            tyDp = lerpFloat(ty2Base, ty1Base, effectivePromote),
            scale = lerpFloat(scale2Base, scale1Base, effectivePromote),
            alpha = lerpFloat(alpha2Base, alpha1Base, effectivePromote),
            shadowDp = lerpFloat(4f, 6f, effectivePromote),
        )
        else -> BannerCardPose(
            rotation = rot2Base,
            txDp = tx2Base,
            tyDp = ty2Base,
            scale = scale2Base,
            alpha = alpha2Base * effectivePromote,
            shadowDp = 3f,
        )
    }
}

/** 仅把 peek/dragFan 的少量上下缓冲放到 layout 阶段，避免动画期间整组横幅重组。 */
private fun Modifier.bannerPeekBuffer(peek: State<Float>, dragFan: State<Float>): Modifier = layout { measurable, constraints ->
    val top = (4.dp * peek.value + 8.dp * dragFan.value).roundToPx()
    val bottom = (6.dp * peek.value + 18.dp * dragFan.value).roundToPx()
    val placeable = measurable.measure(constraints.copy(minHeight = 0))
    layout(placeable.width, placeable.height + top + bottom) {
        placeable.place(0, top)
    }
}

/** 堆叠横幅第 3/4 张背卡：小尺寸预模糊纹理 + 主色占位，避免全尺寸解码与实时模糊。 */
@Composable
private fun CloudBannerBackCard(item: CloudHomeItem, modifier: Modifier = Modifier) {
    val surfaceColor = MiuixTheme.colorScheme.surfaceContainerHigh
    val blurred = rememberBlurredBannerBackCard(item.artwork)
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(surfaceColor)) {
        if (blurred != null) {
            Image(
                bitmap = blurred,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
internal fun CloudHomeBannerCard(
    item: CloudHomeItem,
    modifier: Modifier = Modifier,
    enableGlassBackdrop: Boolean = true,
    imageParallax: (() -> Float)? = null,
) {
    val surfaceColor = MiuixTheme.colorScheme.surfaceContainerHigh
    val useGlassBackdrop = enableGlassBackdrop && LocalAdvancedMaterialEnabled.current
    val tagBackdrop = if (useGlassBackdrop) {
        rememberLayerBackdrop {
            drawRect(surfaceColor)
            drawContent()
        }
    } else {
        null
    }
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceColor),
    ) {
        val badge = item.section.takeIf { it.isNotBlank() }
        val showTitleLine = item.title.isNotBlank() && item.title != badge && item.title.length > 8
        Box(
            Modifier
                .fillMaxSize()
                .then(if (tagBackdrop != null) Modifier.layerBackdrop(tagBackdrop) else Modifier),
        ) {
            Artwork(
                item.artwork,
                if (imageParallax != null) {
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = imageParallax()
                            translationX = -p * 14.dp.toPx()
                            scaleX = 1.05f
                            scaleY = 1.05f
                        }
                } else {
                    Modifier.fillMaxSize()
                },
                cornerRadius = 18.dp,
            )
            if (showTitleLine) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
                )
            }
        }
        if (showTitleLine) {
            Text(
                text = item.title,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, end = if (badge != null) 76.dp else 14.dp, bottom = 12.dp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold,
            )
        }
        val tag = badge ?: item.title.takeIf { it.isNotBlank() && !showTitleLine }
        if (tag != null) {
            val tagShape = RoundedCornerShape(999.dp)
            val tagBgModifier = if (tagBackdrop != null) {
                Modifier.drawAppGlassPlainBackdrop(
                    backdrop = tagBackdrop,
                    shape = { tagShape },
                    effects = {
                        vibrancy()
                        backdropBlur(14.dp.toPx())
                    },
                    onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.22f)) },
                )
            } else {
                Modifier.background(Color.Black.copy(alpha = 0.50f), tagShape)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(tagShape)
                    .then(tagBgModifier)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = tag,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun CloudPlaylistRow(playlists: List<CloudPlaylist>, model: AuraViewModel) {
    val context = LocalContext.current
    HomeEdgeFadeLazyRow(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        items(playlists, key = { it.id }, contentType = { "cloud_playlist_card" }) { playlist ->
            val cover = rememberPlaylistCover(model, playlist)
            val seamlessSource = rememberSeamlessCardSource(
                cornerRadius = 16.dp,
                containerColor = MiuixTheme.colorScheme.surfaceContainer,
                // 按下就预取封面主色，展开落地时直接命中缓存。
                onPress = { prefetchHomeBannerTheme(context, cover) },
            )
            Column(Modifier.width(124.dp).clickable { seamlessSource.runClick { model.openCloudPlaylist(playlist) } }) {
                Artwork(
                    cover,
                    Modifier.fillMaxWidth().aspectRatio(1f).then(seamlessSource?.modifier ?: Modifier),
                    requestSizePx = PlaylistCoverRequestPx,
                )
                Text(playlist.name, Modifier.padding(top = 8.dp), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MiuixTheme.textStyles.body2)
            }
        }
    }
}

@Composable
private fun CloudAlbumRow(albums: List<CatalogAlbum>, model: AuraViewModel, padding: PaddingValues = PaddingValues(0.dp)) {
    val context = LocalContext.current
    HomeEdgeFadeLazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
        items(albums, key = { it.id }, contentType = { "catalog_album_card" }) { album ->
            val seamlessSource = rememberSeamlessCardSource(
                cornerRadius = 16.dp,
                containerColor = MiuixTheme.colorScheme.surfaceContainer,
                onPress = { prefetchHomeBannerTheme(context, album.artwork) },
            )
            Column(Modifier.width(124.dp).clickable { seamlessSource.runClick { model.openCatalogAlbum(album) } }) {
                Artwork(album.artwork, Modifier.fillMaxWidth().aspectRatio(1f).then(seamlessSource?.modifier ?: Modifier))
                Text(album.title, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MiuixTheme.textStyles.body2)
                Text(album.artist, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** 酷狗概念版首页：头像横幅、每日推荐、新歌速递、推荐歌单、排行榜。 */
@Composable
internal fun KugouHomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    login: () -> Unit,
    immersiveTopPadding: Dp,
    onCharts: () -> Unit,
    onOverpull: (Float) -> Unit = {},
) {
    val user = model.kugouAccount
    val settings = model.settings.value
    val bannerConfig = settings.bannerConfig(HomeBannerTarget.KUGOU)
    val styleConfig = bannerConfig.styleConfig(bannerConfig.style)
    val immersiveBanner = (bannerConfig.style == LocalBannerStyle.IMMERSIVE ||
        bannerConfig.style == LocalBannerStyle.IMMERSIVE_GLASS) && immersiveTopPadding > 0.dp
    val pageMargin = LocalAuraLayout.current.pageMargin
    val railBleed = LocalRailContentInset.current
    // 列表容器不再整体左避让（否则横滑行会被裁在 Rail 右缘），
    // 改由每一项自己的左侧内距承担，横滑行才有机会伸到 Rail 底下。
    val layoutDirection = LocalLayoutDirection.current
    val pagePadding = if (railBleed <= 0.dp) padding else PaddingValues(
        start = 0.dp,
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = padding.calculateBottomPadding(),
    )
    val itemHorizontalPadding = pageMargin + railBleed
    // 横滑行向左出血到悬浮导航栏下方：静止时第一项位置不变，只有往左滑才会滑到 Rail 底下。
    val rowContentPadding = PaddingValues(
        start = pageMargin + railBleed,
        end = pageMargin,
    )
    val coloredBg = immersiveBanner && styleConfig.backgroundStyle != HomeBackgroundStyle.DEFAULT
    val isBlurBg = styleConfig.backgroundStyle == HomeBackgroundStyle.COLOR_BLUR
    val activeBannerTheme = if (coloredBg) rememberHomeBannerTheme(bannerConfig.imagePath) else null
    val recommended = model.kugouRecommended
    val daily = model.kugouDailySongs
    val fresh = model.kugouNewSongs
    // 排序页（HomeOrderPage）写进设置的分区顺序与隐藏项，首页必须按它渲染。
    val kugouHomeLayout = settings.homeLayout(HomeSectionTarget.KUGOU)
    val hideHomeUserCard = settings.hidesHomeUserCard(HomeBannerTarget.KUGOU)
    val visibleSections = kugouHomeLayout.order.filter { it !in kugouHomeLayout.hidden }
    var kugouShuffleSeed by remember { mutableIntStateOf(kotlin.random.Random.nextInt()) }
    val kugouShuffleSongs = remember(model.songs, kugouShuffleSeed) { pickShuffleSongs(model.songs, 5, kugouShuffleSeed) }
    val needKugouHome = "daily_radar" in visibleSections || "singles" in visibleSections || "today_pick" in visibleSections
    // 与根级冷启动遮罩保持同一口径：首页主分区就绪即释放遮罩，不再等待私人 FM 预览。
    val kugouHomeLoading = model.kugouLoading || model.kugouHomeLoading ||
        model.kugouChartsLoading || model.kugouGuessLoading
    val needKugouPlaylists = "playlists" in visibleSections || "today_pick" in visibleSections || "liked" in visibleSections
    val needKugouCharts = "charts" in visibleSections || "today_pick" in visibleSections
    val needKugouGuess = "today_pick" in visibleSections
    val needKugouFm = "personal_fm" in visibleSections
    LaunchedEffect(model.kugouLoggedIn, visibleSections) {
        if (needKugouPlaylists && recommended.isEmpty()) model.refreshKugou()
        if (needKugouHome) model.refreshKugouHome()
        if (needKugouCharts) model.refreshKugouCharts()
        if (needKugouGuess) model.refreshKugouGuess()
        if (needKugouFm) model.refreshKugouFmPreview()
    }
    val kugouSpotlightCards = kugouSpotlightCards(model, login)
    val listState = rememberLazyListState()
    val immersivePull = rememberImmersiveHomePullState(
        enabled = immersiveBanner,
        atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
    )
    val pullReportDensity = LocalDensity.current
    LaunchedEffect(immersivePull) {
        if (immersivePull == null) {
            onOverpull(0f)
            return@LaunchedEffect
        }
        val refPx = with(pullReportDensity) { 150.dp.toPx() }
        snapshotFlow { (immersivePull.pullOffsetPx / refPx).coerceIn(0f, 1f) }.collect(onOverpull)
    }
    DisposableEffect(Unit) { onDispose { onOverpull(0f) } }
    val density = LocalDensity.current
    val profileCollapse = remember(listState, immersiveBanner) {
        derivedStateOf {
            when {
                !immersiveBanner -> 0f
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / with(density) { 190.dp.toPx() }).coerceIn(0f, 1f)
            }
        }
    }
    WheelLazyColumn(
        modifier = pageContentModifier().immersivePullGestureGate(immersivePull) {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        },
        state = listState,
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(18.dp),
        overscrollEffect = immersivePull?.overscrollEffect ?: rememberOverscrollEffect(),
    ) {
        if (!hideHomeUserCard) item("kugou_home_welcome", contentType = "home_profile") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeProfileHeader(
                    avatarUri = user?.avatar.orEmpty(),
                    displayName = user?.nickname?.takeIf { it.isNotBlank() }
                        ?: model.kugouNickname.takeIf { it.isNotBlank() }
                        ?: tr("kugou_music", "酷狗概念版"),
                    signature = if (user != null && user.userId > 0L) "KG ${user.userId}" else tr("account_manage", "管理账号与连接"),
                    bannerStyle = bannerConfig.style,
                    bannerUri = bannerConfig.imagePath,
                    styleConfig = styleConfig,
                    immersiveTopPadding = immersiveTopPadding,
                    pageMargin = pageMargin,
                    contentStartInset = railBleed,
                    motionPlayMode = bannerConfig.motionPlayMode,
                    pullState = immersivePull,
                    listening = rememberHomeListeningSnapshot(model),
                    onClick = login,
                )
                if (!model.kugouLoggedIn) {
                    Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                        Preference(tr("kugou_login_required", "请先登录酷狗概念版"), tr("account_manage", "管理账号与连接"), onClick = login)
                    }
                }
            }
        }
        visibleSections.forEachIndexed { visibleIndex, sectionId ->
            // 彻底隐藏用户卡后，顺位第一张卡片不再显示标题；未隐藏时保持酷狗首页原有全部标题。
            val showTitle = !hideHomeUserCard || visibleIndex > 0
            when (sectionId) {
                "liked" -> item("kugou_liked_songs", contentType = "home_liked") {
                    val hasUser = model.kugouLoggedIn
                    val liked = model.kugouPlaylists.firstOrNull { it.specialType == 5 }
                    HomeLikedSongsCard(
                        model = model,
                        artwork = rememberLikedPlaylistCover(model, liked),
                        subtitle = homeLikedSubtitle(hasUser, liked?.count ?: 0, model.kugouLoading),
                        loggedIn = hasUser,
                        isKugou = true,
                        modifier = Modifier.padding(horizontal = itemHorizontalPadding),
                        onClick = {
                            when {
                                !hasUser -> login()
                                liked != null -> model.openCloudPlaylist(liked)
                            }
                        },
                    )
                }
                "shuffle_pick" -> if (kugouShuffleSongs.isNotEmpty()) item("kugou_shuffle_pick", contentType = "home_shuffle_pick") {
                    ShufflePickSection(
                        songs = kugouShuffleSongs,
                        model = model,
                        horizontalPadding = itemHorizontalPadding,
                        rowContentPadding = rowContentPadding,
                        showTitle = showTitle,
                        accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                        onShuffle = { kugouShuffleSeed = kotlin.random.Random.nextInt() },
                    )
                }
                "personal_fm" -> item("kugou_personal_fm", contentType = "home_personal_fm") {
                    PersonalFmHomeCardSection(
                        model = model,
                        horizontalPadding = itemHorizontalPadding,
                        endPadding = pageMargin,
                        showTitle = showTitle,
                        provider = KUGOU_ROAMING_PROVIDER,
                    )
                }
                "today_pick" -> if (kugouSpotlightCards.isNotEmpty()) item("kugou_home_today_pick", contentType = "home_spotlight") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showTitle) Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("today_for_you", "今日精选"),
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                            )
                        }
                        HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            spotlightItems(model, kugouSpotlightCards, activeBannerTheme, isBlurBg)
                        }
                    }
                }
                "daily_radar" -> if (daily.isNotEmpty() || (model.kugouLoggedIn && (model.kugouHomeLoading || model.kugouHomeFailed))) item("kugou_home_daily", contentType = "home_kugou_daily") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showTitle) Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("daily_recommend", "每日推荐"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                                onClick = {
                                    if (daily.isEmpty()) model.refreshKugouHome(force = true) else model.openKugouDaily()
                                },
                            )
                        }
                        if (daily.isNotEmpty()) {
                            val preview = daily.take(20)
                            if (homeCoverflowKey(HomeSectionTarget.KUGOU, "daily_radar") in model.settings.value.homeCoverflowSections && preview.size > 1) {
                                HomeCoverflowStrip(
                                    songs = preview,
                                    model = model,
                                    margin = itemHorizontalPadding,
                                    accent = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary,
                                    resetKey = preview.map { it.key },
                                ) { index -> model.playFromListTap(daily, index) }
                            } else {
                                HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(preview, key = { it.key }, contentType = { "kugou_home_song_card" }) { song ->
                                        KugouHomeSongCard(song) { model.playFromListTap(daily, daily.indexOf(song)) }
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudPagingFooter(model.kugouHomeLoading, model.kugouHomeFailed) {
                                    model.refreshKugouHome(force = true)
                                }
                            }
                        }
                    }
                }

                "singles" -> if (fresh.isNotEmpty() || model.kugouHomeLoading || model.kugouHomeFailed) item("kugou_home_new", contentType = "home_kugou_new") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showTitle) Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("new_songs", "新歌速递"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                                onClick = {
                                    if (fresh.isEmpty()) model.refreshKugouHome(force = true) else model.openKugouNew()
                                },
                            )
                        }
                        if (fresh.isNotEmpty()) {
                            val preview = fresh.take(20)
                            if (homeCoverflowKey(HomeSectionTarget.KUGOU, "singles") in model.settings.value.homeCoverflowSections && preview.size > 1) {
                                HomeCoverflowStrip(
                                    songs = preview,
                                    model = model,
                                    margin = itemHorizontalPadding,
                                    accent = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary,
                                    resetKey = preview.map { it.key },
                                ) { index -> model.playFromListTap(fresh, index) }
                            } else {
                                HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                    items(preview, key = { it.key }, contentType = { "kugou_home_song_card" }) { song ->
                                        KugouHomeSongCard(song) { model.playFromListTap(fresh, fresh.indexOf(song)) }
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudPagingFooter(model.kugouHomeLoading, model.kugouHomeFailed) {
                                    model.refreshKugouHome(force = true)
                                }
                            }
                        }
                    }
                }

                "playlists" -> if (recommended.isNotEmpty() || model.kugouLoading || model.kugouFailed) item("kugou_home_playlists", contentType = "home_kugou_playlists") {
                    val staggerPlayed = remember { mutableSetOf<String>() }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showTitle) Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("recommended_playlists", "推荐歌单"),
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                            )
                        }
                        if (recommended.isNotEmpty()) {
                            val rec = recommended.take(12)
                            if (homeCoverflowKey(HomeSectionTarget.KUGOU, "playlists") in model.settings.value.homeCoverflowSections && rec.size > 1) {
                                HomeCoverflowPlaylistStrip(
                                    playlists = rec,
                                    model = model,
                                    margin = itemHorizontalPadding,
                                    accent = activeBannerTheme?.takeIf { it.isCustom }?.accent ?: MiuixTheme.colorScheme.primary,
                                    resetKey = rec.map { it.id },
                                ) { index -> rec.getOrNull(index)?.let(model::openCloudPlaylist) }
                            } else {
                                HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    itemsIndexed(rec, key = { _, it -> it.id }, contentType = { _, _ -> "cloud_feature_card" }) { index, playlist ->
                                        CloudFeatureCard(
                                            playlist.name,
                                            rememberPlaylistCover(model, playlist),
                                            Modifier.width(142.dp).homeStaggerReveal(staggerPlayed, "kugou-${playlist.id}", index),
                                        ) { model.openCloudPlaylist(playlist) }
                                    }
                                }
                            }
                        } else {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudPagingFooter(model.kugouLoading, model.kugouFailed) {
                                    model.refreshKugou(force = true)
                                }
                            }
                        }
                    }
                }

                "charts" -> if (model.kugouCharts.isNotEmpty() || model.kugouChartsFailed) item("kugou_home_charts", contentType = "home_charts") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (showTitle) Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("charts", "排行榜"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent, onClick = onCharts,
                            )
                        }
                        val charts = model.kugouCharts.take(4)
                        if (charts.isNotEmpty()) {
                            CloudHomeChartsRow(
                                charts = charts.map { it.toChartCard(model) },
                                contentPadding = rowContentPadding,
                                bannerTheme = activeBannerTheme,
                                isBlurBg = isBlurBg,
                            )
                        } else if (model.kugouChartsLoading || model.kugouChartsFailed) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudPagingFooter(model.kugouChartsLoading, model.kugouChartsFailed) { model.refreshKugouCharts(force = true) }
                            }
                        }
                    }
                }
            }
        }
        if (recommended.isEmpty() && daily.isEmpty() && fresh.isEmpty() && !kugouHomeLoading &&
            !model.kugouHomeFailed && !model.kugouHomeLoading && (model.kugouLoading || model.kugouFailed)
        ) {
            item("kugou_home_loading", contentType = "home_footer") {
                Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                    CloudPagingFooter(model.kugouLoading, model.kugouFailed, model::refreshKugou)
                }
            }
        }
    }
}

/**
 * 首页歌曲卡的无涟漪点击：深色主题下系统涟漪是白色，点卡片会闪出一块白底。
 * 这里关掉指示层（indication = null）消除白闪，但不像纯 indication = null 那样点下去毫无反馈——
 * 复用全局的 pressScaleInDraw 做按压缩放弹簧（走 draw 阶段，不建离屏图层、不触发整行重组），
 * 点击、长按与无障碍语义仍与普通 clickable 一致。
 */
@Composable
private fun Modifier.cardPressClickable(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .pressScaleInDraw(interaction)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

@Composable
private fun KugouHomeSongCard(song: Song, onClick: () -> Unit) {
    Column(Modifier.width(124.dp).cardPressClickable(onClick = onClick)) {
        Artwork(song.artwork, Modifier.fillMaxWidth().aspectRatio(1f))
        Text(song.title, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MiuixTheme.textStyles.body2)
        Text(song.artist, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ── 首页新分区：私人FM 提取色玻璃卡 / 随手播放推荐卡 / 骨架屏 ─────────────────────

/** 从本地歌库按随机种子抽 [count] 首（只做 O(count) 的索引抽样，不复制整张列表）。 */
private fun pickShuffleSongs(songs: List<Song>, count: Int, seed: Int): List<Song> {
    if (songs.size <= count) return songs
    val random = kotlin.random.Random(seed)
    val picked = LinkedHashSet<Int>(count)
    while (picked.size < count) picked.add(random.nextInt(songs.size))
    return picked.map { songs[it] }
}

/** 随手播放推荐卡：横向 5 首随机本地歌，标题栏带「换一批」。 */
@Composable
private fun ShufflePickSection(
    songs: List<Song>,
    model: AuraViewModel,
    horizontalPadding: Dp,
    rowContentPadding: PaddingValues,
    showTitle: Boolean,
    accentOverride: Color?,
    onShuffle: () -> Unit,
) {
    if (songs.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val tint = accentOverride ?: MiuixTheme.colorScheme.primary
    var shuffleVersion by remember { mutableIntStateOf(0) }
    var shuffleSpin by remember { mutableIntStateOf(0) }
    val spinAngle = rememberRefreshSpinAngle(shuffleSpin)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    CloudHomeHeader(tr("shuffle_pick", "随手播放"), accentOverride = accentOverride)
                }
                Box(
                    Modifier
                        .size(40.dp)
                        .homePressBloom(
                            glowColor = tint,
                            pressScale = 1.14f,
                            flashAlpha = .30f,
                            onClick = {
                                haptics.performAuraConfirm()
                                shuffleVersion++
                                shuffleSpin++
                                onShuffle()
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        MiuixIcons.Symbol.Refresh.toImageVector(),
                        tr("shuffle_pick_refresh", "换一批"),
                        Modifier.size(20.dp).graphicsLayer { rotationZ = spinAngle },
                        colorFilter = ColorFilter.tint(tint),
                    )
                }
            }
        }
        HomeEdgeFadeLazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(songs, key = { _, song -> "shuffle-pick-${song.key}" }, contentType = { _, _ -> "shuffle_pick_card" }) { index, song ->
                AuraStaggeredEntry(
                    key = shuffleVersion to song.key,
                    index = index,
                    modifier = Modifier.width(136.dp),
                ) {
                    ShufflePickCard(song, Modifier.fillMaxWidth()) { model.playFromListTap(songs, index) }
                }
            }
        }
    }
}

@Composable
private fun ShufflePickCard(song: Song, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.cardPressClickable(onClick = onClick)) {
        Artwork(song.artwork, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 16.dp)
        Text(
            song.title,
            Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            song.artist,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 私人FM 提取色玻璃卡：主色直接复用首页横幅的封面色提取（IO 解码 + 缓存），
 * 卡片只用渐变 + 高光描边模拟玻璃质感，不引入实时模糊/重采样。
 */
/** 首次启动无预览缓存时的同尺寸占位卡：保持分区存在与高度稳定，数据回来后在原地淡入真实卡片。 */
@Composable
private fun PersonalFmGlassCardPlaceholder(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
) {
    val shape = RoundedCornerShape(26.dp)
    val container = MiuixTheme.colorScheme.surfaceContainer
    val surface = MiuixTheme.colorScheme.surface
    val ink = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val brush = Brush.linearGradient(listOf(container, lerpColorAmount(container, surface, 0.45f)))
    val block = ink.copy(alpha = 0.12f)
    Box(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
            .heroHighlightSurface(shape, 26.dp, brush),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(96.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(block),
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Image(
                        painter = painterResource(R.drawable.ic_player_roaming),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        colorFilter = ColorFilter.tint(ink),
                    )
                    Text(
                        text = tr("personal_fm", "私人FM"),
                        color = ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
                Text(
                    text = tr("loading", "正在加载…"),
                    color = ink.copy(alpha = 0.72f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = tr("personal_fm_subtitle", "为你私人定制的电台"),
                    color = ink.copy(alpha = 0.55f),
                    fontSize = 12.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(block))
                    Box(Modifier.size(36.dp).clip(CircleShape).background(block))
                    Box(Modifier.size(34.dp).clip(CircleShape).background(block))
                }
            }
        }
    }
}

@Composable
private fun PersonalFmGlassCard(
    model: AuraViewModel,
    song: Song,
    fmActive: Boolean,
    artworkUriOverride: String? = null,
    modifier: Modifier = Modifier,
    onStart: () -> Unit,
) {
    val context = LocalContext.current
    // 与 warmRoamingPreviewVisuals 的预热请求保持同一尺寸，命中内存缓存后同步直出封面。
    val fmArtworkPx = personalFmArtworkRequestPx(LocalDensity.current.density)
    val theme = rememberHomeBannerTheme(song.artwork)
    val shape = RoundedCornerShape(26.dp)
    val radius = 26.dp
    // 切歌时底色、强调色跟着取色平滑过渡，避免背景瞬间跳变。
    val colorSpec = tween<Color>(520, easing = FastOutSlowInEasing)
    val accent by animateColorAsState(theme.accent, colorSpec, label = "fmAccent")
    val onAccent by animateColorAsState(theme.onAccent, colorSpec, label = "fmOnAccent")
    val mutedInk by animateColorAsState(theme.mutedInk, colorSpec, label = "fmMutedInk")
    val topTint by animateColorAsState(theme.cardContainer, colorSpec, label = "fmTopTint")
    val bottomTint by animateColorAsState(
        lerpColorAmount(theme.cardContainer, theme.surfaceColor, 0.45f),
        colorSpec,
        label = "fmBottomTint",
    )
    val brush = Brush.linearGradient(listOf(topTint, bottomTint))
    val playing = model.playing
    // 漫游进行中：点歌名/封面展开播放器；否则点击开启漫游。
    val openOrStart: () -> Unit = {
        if (fmActive) {
            runCatching { (context as? btm.m.auraplayer.MainActivity)?.requestOpenPlayer() }
        } else {
            onStart()
        }
    }
    val toggle: () -> Unit = { if (fmActive) model.togglePlayback() else onStart() }
    val skipPrevious: () -> Unit = {
        if (fmActive) model.previous() else onStart()
    }
    val skipNext: () -> Unit = {
        if (fmActive) model.next() else onStart()
    }
    Box(
        modifier
            .fillMaxWidth()
            .heroHighlightSurface(shape, radius, brush),
    ) {
        Crossfade(
            targetState = song,
            animationSpec = tween(460, easing = FastOutSlowInEasing),
            label = "fmSongCrossfade",
            modifier = Modifier.padding(16.dp),
        ) { shown ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    if (shown.key == song.key && artworkUriOverride != null) artworkUriOverride else shown.artwork,
                    Modifier
                        .size(96.dp)
                        .shadow(9.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = openOrStart),
                    cornerRadius = 22.dp,
                    requestSizePx = fmArtworkPx,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Image(
                            painter = painterResource(R.drawable.ic_player_roaming),
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            colorFilter = ColorFilter.tint(accent),
                        )
                        Text(
                            text = tr("personal_fm", "私人FM"),
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = shown.title,
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = openOrStart),
                    )
                    Text(
                        text = shown.artist.ifBlank { tr("personal_fm_subtitle", "为你私人定制的电台") },
                        color = mutedInk,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 上一首
                        Box(
                            Modifier
                                .size(34.dp)
                                .homePressBloom(
                                    glowColor = accent,
                                    pressScale = 1.16f,
                                    flashAlpha = 0.36f,
                                    onClick = skipPrevious,
                                )
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_player_previous),
                                contentDescription = tr("previous_track", "上一首"),
                                modifier = Modifier.size(14.dp),
                                colorFilter = ColorFilter.tint(accent),
                            )
                        }
                        // 播放/暂停：按下即触发的弹簧放大 + 高光闪光反馈。
                        Box(
                            Modifier
                                .size(36.dp)
                                .homePressBloom(
                                    glowColor = Color.White,
                                    pressScale = 1.16f,
                                    flashAlpha = 0.42f,
                                    onClick = toggle,
                                )
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(
                                    if (fmActive && playing) R.drawable.ic_player_pause else R.drawable.ic_player_play,
                                ),
                                contentDescription = if (fmActive && playing) tr("pause", "暂停") else tr("play", "播放"),
                                modifier = Modifier.size(14.dp),
                                colorFilter = ColorFilter.tint(onAccent),
                            )
                        }
                        // 下一首：漫游中切到队列下一首，未开启时直接开启漫游。
                        Box(
                            Modifier
                                .size(34.dp)
                                .homePressBloom(
                                    glowColor = accent,
                                    pressScale = 1.16f,
                                    flashAlpha = 0.36f,
                                    onClick = skipNext,
                                )
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_player_next),
                                contentDescription = tr("next_track", "下一首"),
                                modifier = Modifier.size(14.dp),
                                colorFilter = ColorFilter.tint(accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 私人 FM 玻璃舞台几何：圆心 X 恒等于玻璃右缘，封面左半在玻璃内被模糊、右半在玻璃外保持清晰。 */
private val FmStageInsetY = 12.dp
private val FmGlassHeight = 174.dp
private val FmStageHeight = FmGlassHeight + FmStageInsetY * 2
private val FmGlassCorner = 36.dp
private val FmCoverDiameter = 132.dp
private val FmCoverGap = 10.dp
private val FmPageSize = FmCoverDiameter + FmCoverGap
private val FmGlassMinWidth = 204.dp
private val FmGlassMaxWidth = 252.dp

/** 卡片宽度随屏幕宽度伸缩：手机约 62% 屏宽（360dp 屏约 223dp），上限 252dp。 */
private fun fmGlassWidth(stageWidth: Dp): Dp {
    val preferred = (stageWidth * .62f).coerceIn(FmGlassMinWidth, FmGlassMaxWidth)
    return preferred.coerceAtMost((stageWidth - 8.dp).coerceAtLeast(120.dp))
}

/** 私人 FM 舞台的统一 Alive 单表面：直接采样板块局部 backdrop，与底层封面共用同一套光学参数。 */
@Composable
private fun Modifier.fmStageAliveSurface(
    backdrop: Backdrop,
    shape: androidx.compose.ui.graphics.Shape,
): Modifier {
    val fallback = MiuixTheme.colorScheme.surfaceContainer
    val advanced = LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported()
    val material = rememberAliveMaterialSettings().material().copy(shadowAlpha = 0f)
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    if (!advanced || LocalSeamlessLiteChrome.current) {
        return this.fmFallbackGlowSurface(shape, dark, material, fallback)
    }
    val density = LocalDensity.current
    val accent = MiuixTheme.colorScheme.primary
    // 去掉 AliveShader 的投影，避免玻璃卡四角外侧出现一圈阴影；透光层次交给材质本身的模糊、内晕和边缘高光。
    return this.aliveSurface(
        backdrop = backdrop,
        shape = shape,
        radius = { size -> shape.aliveCornerRadiusPx(size, density) },
        dark = dark,
        accent = accent,
        material = material,
        fallback = fallback,
    )
}

/** 不支持 RuntimeShader 时的统一回退：静态玻璃底 + 与 AliveMaterial 同源的边缘高光、内晕描边。 */
@Composable
private fun Modifier.fmFallbackGlowSurface(
    shape: androidx.compose.ui.graphics.Shape,
    dark: Boolean,
    material: AliveMaterial,
    fallback: Color,
): Modifier {
    val density = LocalDensity.current
    val cornerPx = with(density) { FmGlassCorner.toPx() }
    val rimPx = with(density) { material.rimWidth.toPx() }.coerceAtLeast(1f)
    val glowPx = with(density) { material.glowWidth.toPx() }
    val glowAlpha = (material.glowAlpha * if (dark) 1.2f else 1.6f).coerceIn(0f, .55f)
    val rimAlpha = (material.rimAlpha * if (dark) .48f else .72f).coerceIn(0f, .85f)
    return this
        .clip(shape)
        .background(fallback, shape)
        .drawWithContent {
            drawContent()
            val steps = 4
            for (i in 0 until steps) {
                val frac = (i + 1f) / steps
                val w = glowPx * frac * 2f
                if (w <= 0f || size.width <= w || size.height <= w) continue
                drawRoundRect(
                    color = Color.White.copy(alpha = glowAlpha * (1f - frac) * .55f),
                    topLeft = Offset(w / 2f, w / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
                    cornerRadius = CornerRadius((cornerPx - w / 2f).coerceAtLeast(0f), (cornerPx - w / 2f).coerceAtLeast(0f)),
                    style = Stroke(w),
                )
            }
            if (size.width > rimPx && size.height > rimPx) {
                drawRoundRect(
                    color = Color.White.copy(alpha = rimAlpha),
                    topLeft = Offset(rimPx / 2f, rimPx / 2f),
                    size = androidx.compose.ui.geometry.Size(size.width - rimPx, size.height - rimPx),
                    cornerRadius = CornerRadius((cornerPx - rimPx / 2f).coerceAtLeast(0f), (cornerPx - rimPx / 2f).coerceAtLeast(0f)),
                    style = Stroke(rimPx),
                )
            }
        }
}

/** 顶部模糊入场 + 轻微缩放的局部内容交叉替换；只作用于 FM 标题区，不做整页模糊。 */
@Composable
private fun <T> FmBlurCrossfade(
    targetState: T,
    label: String,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val blur = remember { Animatable(0f) }
    val density = LocalDensity.current
    val maxBlurPx = with(density) { 7.dp.toPx() }
    LaunchedEffect(targetState) {
        blur.snapTo(1f)
        blur.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
    }
    Box(modifier.graphicsLayer {
        val b = blur.value
        renderEffect = if (b > .03f) sharedBlurEffect(maxBlurPx * b) else null
    }) {
        Crossfade(
            targetState = targetState,
            animationSpec = tween(240, easing = FastOutSlowInEasing),
            label = label,
        ) { shown -> content(shown) }
    }
}

@Composable
private fun PersonalFmGlassStagePlaceholder(
    horizontalPadding: Dp,
    endPadding: Dp,
    onClick: () -> Unit,
) {
    val container = MiuixTheme.colorScheme.surfaceContainer
    val ink = MiuixTheme.colorScheme.onSurfaceVariantSummary
    BoxWithConstraints(Modifier.fillMaxWidth().height(FmStageHeight)) {
        val glassWidth = fmGlassWidth(maxWidth)
        val shape = RoundedCornerShape(FmGlassCorner)
        Box(
            Modifier
                .padding(start = horizontalPadding, top = FmStageInsetY)
                .size(glassWidth, FmGlassHeight)
                .clip(shape)
                .background(container.copy(alpha = .72f))
                .clickable(onClick = onClick),
        ) {
            Column(
                Modifier.fillMaxSize().padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(Modifier.width(72.dp).height(11.dp).clip(RoundedCornerShape(5.dp)).background(ink.copy(alpha = .14f)))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth(.84f).height(19.dp).clip(RoundedCornerShape(6.dp)).background(ink.copy(alpha = .16f)))
                    Box(Modifier.fillMaxWidth(.55f).height(12.dp).clip(RoundedCornerShape(5.dp)).background(ink.copy(alpha = .10f)))
                }
                Row(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(ink.copy(alpha = .08f)))
                    Spacer(Modifier.width(3.dp))
                    Box(Modifier.size(46.dp).clip(CircleShape).background(ink.copy(alpha = .14f)))
                    Spacer(Modifier.width(3.dp))
                    Box(Modifier.size(40.dp).clip(CircleShape).background(ink.copy(alpha = .08f)))
                }
            }
        }
        Box(
            Modifier
                .padding(
                    start = horizontalPadding + glassWidth - FmCoverDiameter / 2,
                    top = FmStageInsetY + (FmGlassHeight - FmCoverDiameter) / 2,
                )
                .size(FmCoverDiameter)
                .clip(CircleShape)
                .background(container)
                .clickable(onClick = onClick),
        )
    }
}

/**
 * 私人 FM 玻璃舞台：
 * - 直接走统一 Alive 单表面（仅局部采样板块自身的页面底色与封面，不触碰整页 navBackdrop，不再叠灰色覆盖层）；
 * - 无限虚拟 Pager 横向换台，圆封面圆心恒等于玻璃右缘；玻璃内左半被模糊、右半清晰；
 * - 未播放时也展示多张预览唱片，滑动/点邻封/上一首/下一首都会真实起播或切歌；
 * - 只有正在播放的当前台以 30fps 节流旋转，其它台保留各自停下的角度。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonalFmGlassStagePager(
    model: AuraViewModel,
    currentSong: Song,
    fmActive: Boolean,
    deckSongs: List<Song>,
    localArtworkSongKey: String?,
    localArtworkUri: String?,
    horizontalPadding: Dp,
    endPadding: Dp,
    edgeFadeEnabled: Boolean,
    onStationSelected: (Song) -> Unit,
    onStep: (Int) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coverPx = personalFmArtworkRequestPx(density.density)
    val deck = remember(deckSongs, currentSong.key) {
        val base = deckSongs.ifEmpty { listOf(currentSong) }
        if (base.any { it.key == currentSong.key }) base else listOf(currentSong) + base
    }
    val deckKeys = remember(deck) { deck.map { it.key } }
    val deckCount = deck.size.coerceAtLeast(1)
    val initialPage = remember(deckKeys) {
        val mid = Int.MAX_VALUE / 2
        val index = deck.indexOfFirst { it.key == currentSong.key }.coerceAtLeast(0)
        mid - Math.floorMod(mid, deckCount) + index
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { Int.MAX_VALUE })
    val pagerPosition by remember(pagerState) {
        derivedStateOf { pagerState.currentPage + pagerState.currentPageOffsetFraction }
    }
    val focusedSong = deck[Math.floorMod(pagerState.currentPage, deckCount)]

    // 外部切歌（按钮、通知栏、播放器下一首）时把 Pager 对齐到当前台；用户自己滑到位时不重复滚动。
    val previousDeckKeys = remember { mutableStateOf<List<String>?>(null) }
    val autoScrolling = remember { mutableStateOf(false) }
    LaunchedEffect(deckKeys, currentSong.key) {
        val count = deckCount
        val targetIndex = deck.indexOfFirst { it.key == currentSong.key }.coerceAtLeast(0)
        val current = pagerState.currentPage
        val remainder = Math.floorMod(current, count)
        val base = current - remainder + targetIndex
        val target = when {
            targetIndex == remainder && pagerState.currentPageOffsetFraction == 0f -> current
            base < current - count / 2 -> base + count
            base > current + count / 2 -> base - count
            else -> base
        }.coerceIn(0, Int.MAX_VALUE - 1)
        if (target != current || pagerState.currentPageOffsetFraction != 0f) {
            autoScrolling.value = true
            try {
                if (previousDeckKeys.value == deckKeys && kotlin.math.abs(target - current) <= 2) {
                    pagerState.animateScrollToPage(target, animationSpec = tween(260, easing = FastOutSlowInEasing))
                } else {
                    pagerState.scrollToPage(target)
                }
            } finally {
                autoScrolling.value = false
            }
        }
        previousDeckKeys.value = deckKeys
    }

    var userBrowsing by remember { mutableStateOf(false) }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (scrolling && !autoScrolling.value) userBrowsing = true
            }
    }
    // 用最新值比较当前台：外部切歌只改 currentSong 而 deckKeys 不变时，
    // 不能拿首次组合捕获的旧歌做“滑回原台不重复起播”判断。
    val latestCurrentKey by rememberUpdatedState(currentSong.key)
    val latestStationSelected by rememberUpdatedState(onStationSelected)
    LaunchedEffect(pagerState, deckKeys) {
        snapshotFlow {
            if (pagerState.isScrollInProgress || pagerState.currentPageOffsetFraction != 0f) null
            else pagerState.currentPage
        }.collect { page ->
            if (page == null || !userBrowsing) return@collect
            userBrowsing = false
            val target = deck[Math.floorMod(page, deckCount)]
            if (target.key == latestCurrentKey) return@collect
            latestStationSelected(target)
        }
    }

    val theme = rememberHomeBannerTheme(focusedSong.artwork)
    val accent by animateColorAsState(theme.accent, tween(520, easing = FastOutSlowInEasing), label = "fmStageAccent")
    val surface = MiuixTheme.colorScheme.surface
    val onGlass = MiuixTheme.colorScheme.onSurface
    val playing = model.playing
    val playingNow = fmActive && playing
    val covered = LocalHomeCovered.current.value || LocalPlayerOverlayActive.current.value
    // 未播放时点当前唱片/播放键必须从当前展示的这张唱片起播，而不是重建队列后从随机首曲开始。
    val openOrStart: () -> Unit = {
        if (fmActive) runCatching { (context as? btm.m.auraplayer.MainActivity)?.requestOpenPlayer() }
        else onStationSelected(focusedSong)
    }
    val toggle: () -> Unit = {
        if (fmActive) model.togglePlayback() else onStationSelected(focusedSong)
    }

    // 每首歌各自持有旋转相位，停下的台保持原角度，切过去时不会跳一下。
    val rotationStates = remember { mutableMapOf<String, MutableFloatState>() }
    val spinningKey = if (playingNow) focusedSong.key else null
    var lastFrameMs by remember { mutableLongStateOf(0L) }
    PlayerFrameEffect(enabled = spinEnabled(spinningKey, covered), fps = PLAYER_FRAME_30_FPS) { nowMs ->
        val last = lastFrameMs
        lastFrameMs = nowMs
        if (last != 0L) {
            val dt = (nowMs - last).coerceIn(0L, 100L).toFloat()
            val activeKey = spinningKey ?: return@PlayerFrameEffect
            val state = rotationStates.getOrPut(activeKey) { mutableFloatStateOf(0f) }
            state.floatValue += dt * 0.02f
        }
    }

    // 板块局部采样源：仅页面底色 + 同 Pager 封面，交给统一 Alive 材质折射；不再手工画色渍/灰色覆盖层。
    val surfaceState = rememberUpdatedState(surface)
    val stageBackdrop = rememberLayerBackdrop {
        drawRect(surfaceState.value)
        drawContent()
    }

    BoxWithConstraints(Modifier.fillMaxWidth().height(FmStageHeight)) {
        val glassWidth = fmGlassWidth(maxWidth)
        val railStart = horizontalPadding
        val pageSizePx = with(density) { FmPageSize.toPx() }
        val fadeStartPx = with(density) { (railStart + glassWidth).toPx() }
        val fadeEndPx = with(density) { (railStart + (glassWidth - FmCoverDiameter).coerceAtLeast(0.dp)).toPx() }

        // 采样源：页面底色 + 同 Pager 圆封面（仅录制进 backdrop，不上屏），玻璃卡覆盖在其上。
        // Pager 与首页普通横滑行一样套上左右 32dp 条件羽化，收边与首页统一。
        Box(Modifier.matchParentSize().layerBackdrop(stageBackdrop)) {
            Box(
                Modifier.matchParentSize().then(
                    if (edgeFadeEnabled) {
                        homeConditionalEdgeFade(startVisible = true, endVisible = true)
                    } else Modifier,
                ),
            ) {
                HorizontalPager(
                    state = pagerState,
                    pageSize = PageSize.Fixed(FmPageSize),
                    contentPadding = PaddingValues(
                        start = railStart + (glassWidth - FmPageSize / 2),
                        end = endPadding.coerceAtLeast(0.dp),
                    ),
                    pageSpacing = 0.dp,
                    beyondViewportPageCount = 2,
                    key = { page -> page },
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val song = deck[Math.floorMod(page, deckCount)]
                    val angleState = rotationStates.getOrPut(song.key) { mutableFloatStateOf(0f) }
                    val fadeAlpha = {
                        val centerX = fadeStartPx + (page - pagerPosition) * pageSizePx
                        if (fadeStartPx <= fadeEndPx) 1f
                        else ((centerX - fadeEndPx) / (fadeStartPx - fadeEndPx)).coerceIn(0f, 1f)
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier
                                .size(FmCoverDiameter)
                                .graphicsLayer {
                                    rotationZ = angleState.floatValue
                                    alpha = fadeAlpha()
                                }
                                .clip(CircleShape)
                                .clickable(role = Role.Button) {
                                    if (page == pagerState.currentPage) openOrStart() else onStationSelected(song)
                                },
                        ) {
                            Artwork(
                                if (song.key == currentSong.key && localArtworkUri != null && song.key == localArtworkSongKey) {
                                    localArtworkUri
                                } else song.artwork,
                                Modifier.fillMaxSize(),
                                circular = true,
                                requestSizePx = coverPx,
                            )
                        }
                    }
                }
            }
        }

        // 统一 Alive 单表面：直接采样 stageBackdrop，底层封面折射与表层玻璃罩共用同一坐标系与同一材质参数。
        val glassShape = RoundedCornerShape(FmGlassCorner)
        Box(
            Modifier
                .align(Alignment.TopStart)
                .padding(start = railStart, top = FmStageInsetY)
                .size(glassWidth, FmGlassHeight)
                .fmStageAliveSurface(backdrop = stageBackdrop, shape = glassShape),
        ) {
            PersonalFmGlassContent(
                model = model,
                song = focusedSong,
                active = fmActive,
                playing = playingNow,
                onGlass = onGlass,
                accent = accent,
                onOpen = openOrStart,
                onToggle = toggle,
                onPrevious = { onStep(-1) },
                onNext = { onStep(1) },
            )
        }
    }
}

private fun spinEnabled(spinningKey: String?, covered: Boolean): Boolean =
    spinningKey != null && !covered

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonalFmGlassContent(
    model: AuraViewModel,
    song: Song,
    active: Boolean,
    playing: Boolean,
    onGlass: Color,
    accent: Color,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
) {
    val appearance by model.app.nowPlaying.state.collectAsStateWithLifecycle()
    val barHeight = if (appearance.glowProgress == GlowProgressStyle.ONE) 28.dp else 24.dp
    Column(
        Modifier
            .fillMaxSize()
            .padding(start = 18.dp, end = 14.dp, top = 14.dp, bottom = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.ic_player_roaming),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                colorFilter = ColorFilter.tint(accent),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = tr("personal_fm", "私人FM"),
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Bold,
                color = onGlass.copy(alpha = .64f),
                maxLines = 1,
            )
        }
        Spacer(Modifier.weight(1f))
        FmBlurCrossfade(targetState = song, label = "fmStageMeta", modifier = Modifier.fillMaxWidth()) { shown ->
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = shown.title,
                    fontSize = 17.5.sp,
                    lineHeight = 21.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.2).sp,
                    color = onGlass,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                    softWrap = false,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 21.dp)
                        .basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 1200, initialDelayMillis = 900)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onOpen),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = shown.artist.ifBlank { tr("personal_fm_subtitle", "为你私人定制的电台") },
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = onGlass.copy(alpha = .66f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                PlayerProgressBarPreview(
                    model = model,
                    songKey = "${if (active) "active" else "preview"}:${shown.key}",
                    artwork = shown.artwork,
                    appearance = appearance,
                    active = active,
                    durationHintMs = shown.duration,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp)
                        .height(barHeight)
                        .then(if (!active) Modifier.clickable(role = Role.Button, onClick = onOpen) else Modifier),
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Row(
            Modifier.fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            FmControlButton(
                accent = accent,
                iconRes = R.drawable.ic_player_previous,
                label = tr("previous_track", "上一首"),
                iconSize = 20.dp,
                boxSize = 44.dp,
                tint = onGlass.copy(alpha = .90f),
                onClick = onPrevious,
            )
            Spacer(Modifier.width(12.dp))
            FmControlButton(
                accent = accent,
                iconRes = if (playing) R.drawable.ic_player_pause else R.drawable.ic_player_play,
                label = if (playing) tr("pause", "暂停") else tr("play", "播放"),
                iconSize = 25.dp,
                boxSize = 48.dp,
                tint = onGlass,
                onClick = onToggle,
            )
            Spacer(Modifier.width(12.dp))
            FmControlButton(
                accent = accent,
                iconRes = R.drawable.ic_player_next,
                label = tr("next_track", "下一首"),
                iconSize = 20.dp,
                boxSize = 44.dp,
                tint = onGlass.copy(alpha = .90f),
                onClick = onNext,
            )
        }
    }
}

@Composable
private fun FmControlButton(
    accent: Color,
    iconRes: Int,
    label: String,
    iconSize: Dp,
    boxSize: Dp,
    tint: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(boxSize)
            // 与迷你播放器同一套按压动画：弹簧缩放 + 径向光晕 + 白色核心高光，按下即触发触感。
            .playerHyperPress(interactionSource, accent)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = iconRes,
            transitionSpec = { iconSwapTransition() },
            label = "fmControlIconSwap",
        ) { shownIcon ->
            Image(
                painter = painterResource(shownIcon),
                contentDescription = label,
                modifier = Modifier.size(iconSize),
                colorFilter = ColorFilter.tint(tint),
            )
        }
    }
}

/** 首页私人 FM 提取色玻璃卡分区；心动页/猜你喜欢页直接复用同一份实现，保持样式与播放状态一致。 */
@Composable
internal fun PersonalFmHomeCardSection(
    model: AuraViewModel,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    showTitle: Boolean = false,
    onLoginNeeded: (() -> Unit)? = null,
    provider: String = "",
    endPadding: Dp = horizontalPadding,
    edgeFadeEnabled: Boolean = true,
) {
    val isKugou = provider == KUGOU_ROAMING_PROVIDER
    val fmActive = model.roamingActiveProvider == provider
    val previewSong: Song? = if (isKugou) {
        model.kugouFmPreviewSong ?: model.current?.takeIf { fmActive }
    } else if (model.account != null && model.roamingPreviewVisualReady) {
        model.roamingPreviewSong
    } else null
    val fmSong: Song? = if (fmActive) model.current ?: previewSong else previewSong
    val needLogin = !isKugou && !fmActive && model.account == null && onLoginNeeded != null
    val deck = if (isKugou) model.kugouPersonalFmDeck else model.personalFmDeck
    val localArtworkSongKey = if (!isKugou) model.roamingPreviewSong?.key else null
    val localArtworkUri = if (!isKugou) model.roamingPreviewArtworkLocalUri else null
    val start: () -> Unit = {
        if (needLogin) onLoginNeeded?.invoke()
        else if (isKugou) model.startKugouRoamingMode()
        else model.startRoamingMode()
    }
    val selectStation: (Song) -> Unit = { song ->
        if (needLogin) onLoginNeeded?.invoke()
        else if (isKugou) model.playKugouFmStation(song.key)
        else model.playPersonalFmStation(song.key)
    }
    val stepStation: (Int) -> Unit = { delta ->
        if (needLogin) onLoginNeeded?.invoke()
        else if (isKugou) model.kugouPersonalFmStep(delta)
        else model.personalFmStep(delta)
    }
    val glassStageStyle = model.settings.value.personalFmGlassStage
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle) {
            Box(Modifier.padding(horizontal = horizontalPadding)) {
                CloudHomeHeader(tr("personal_fm", "私人FM"))
            }
        }
        if (glassStageStyle) {
            if (fmSong != null) {
                PersonalFmGlassStagePager(
                    model = model,
                    currentSong = fmSong,
                    fmActive = fmActive,
                    deckSongs = deck,
                    localArtworkSongKey = localArtworkSongKey,
                    localArtworkUri = localArtworkUri,
                    horizontalPadding = horizontalPadding,
                    endPadding = endPadding,
                    edgeFadeEnabled = edgeFadeEnabled,
                    onStationSelected = selectStation,
                    onStep = stepStation,
                )
            } else {
                PersonalFmGlassStagePlaceholder(
                    horizontalPadding = horizontalPadding,
                    endPadding = endPadding,
                    onClick = start,
                )
            }
            return@Column
        }
        Crossfade(
            targetState = fmSong != null,
            animationSpec = tween(100, easing = FastOutSlowInEasing),
            label = "fmCardReady",
            modifier = Modifier.padding(horizontal = horizontalPadding),
        ) { ready ->
            val song = fmSong
            if (ready && song != null) {
                PersonalFmGlassCard(
                    model = model,
                    song = song,
                    fmActive = fmActive,
                    artworkUriOverride = localArtworkUri?.takeIf { song.key == localArtworkSongKey },
                    onStart = start,
                )
            } else {
                PersonalFmGlassCardPlaceholder(onClick = start)
            }
        }
    }
}

private fun lerpColorAmount(from: Color, to: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = from.alpha + (to.alpha - from.alpha) * t,
    )
}

/**
 * 首页骨架屏：首次加载且尚无数据时占位。
 * 只对容器做一次 graphicsLayer 透明度呼吸（动画值在绘制阶段读取），不触发逐帧重组。
 */
@Composable
private fun HomeSkeletonPlaceholder(horizontalPadding: Dp) {
    // 骨架呼吸走共享 30fps 帧驱动；首页被详情页/搜索/播放器盖住时直接停表，不再空转 120Hz 无限动画。
    val covered = LocalHomeCovered.current.value || LocalPlayerOverlayActive.current.value
    val pulse = remember { mutableFloatStateOf(0f) }
    val phase = remember { mutableFloatStateOf(0f) }
    val lastFrameMs = remember { mutableLongStateOf(0L) }
    PlayerFrameEffect(enabled = !covered, fps = PLAYER_FRAME_30_FPS) { nowMs ->
        if (lastFrameMs.longValue == 0L) lastFrameMs.longValue = nowMs
        val dt = ((nowMs - lastFrameMs.longValue) / 1000f).coerceIn(0f, .1f)
        lastFrameMs.longValue = nowMs
        // 900ms 往返一次，对应原 infiniteRepeatable(Reverse)。
        val next = (phase.floatValue + dt / 1.8f) % 1f
        phase.floatValue = next
        pulse.floatValue = if (next < .5f) next * 2f else (1f - next) * 2f
    }
    LaunchedEffect(covered) { if (covered) lastFrameMs.longValue = 0L }
    val block = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val corner = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .graphicsLayer { alpha = 0.55f + 0.35f * pulse.floatValue },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.width(118.dp).height(20.dp).clip(corner).background(block))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = ((maxWidth - 24.dp) / 3f).coerceAtLeast(96.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Column(Modifier.width(cardWidth)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(block),
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(0.82f).height(13.dp).clip(corner).background(block))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth(0.50f).height(11.dp).clip(corner).background(block))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(block))
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.62f).height(13.dp).clip(corner).background(block))
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.fillMaxWidth(0.36f).height(11.dp).clip(corner).background(block))
                    }
                }
            }
        }
    }
}
