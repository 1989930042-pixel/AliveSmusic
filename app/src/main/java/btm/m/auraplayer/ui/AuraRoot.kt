package btm.m.auraplayer.ui

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.SparseArray
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.BuildConfig
import btm.m.auraplayer.data.playlistDisplayTracks
import btm.m.auraplayer.data.BottomNavigationTab
import btm.m.auraplayer.data.LiquidGlassVersion
import btm.m.auraplayer.data.NETEASE_CLOUD_DRIVE_SOURCE
import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.data.PROVIDER_QQ
import btm.m.auraplayer.data.SearchMaterial
import btm.m.auraplayer.data.SEAMLESS_BACKDROP_BLUR_RANGE
import btm.m.auraplayer.data.SongSort
import btm.m.auraplayer.data.netease
import btm.m.auraplayer.update.AppUpdateManager
import btm.m.auraplayer.update.UpdateInfo
import btm.m.auraplayer.ui.navigation.*
import btm.m.auraplayer.ui.navigation.alive.AliveNavBar
import btm.m.auraplayer.ui.navigation.alive.AliveSearchOrb
import btm.m.auraplayer.ui.navigation.alive.aliveContainerTint
import btm.m.auraplayer.ui.navigation.alive.drawAliveBridge
import btm.m.auraplayer.ui.navigation.alive.aliveOptics
import btm.m.auraplayer.ui.navigation.alive.rememberAliveMaterial
import btm.m.auraplayer.ui.player.LocalSongActions
import btm.m.auraplayer.ui.player.LocalOpenTagEditor
import btm.m.auraplayer.ui.player.PlayerNavigationGeometry
import btm.m.auraplayer.ui.player.playerMiniBlurRadius
import btm.m.auraplayer.ui.player.playerTransitionBlurRadius
import btm.m.auraplayer.ui.player.SongActionRequest
import btm.m.auraplayer.ui.player.SongActionsSheet
import btm.m.auraplayer.ui.player.LyricShareRoute
import btm.m.auraplayer.ui.player.LyricShareTransitionState
import btm.m.auraplayer.ui.player.LocalLyricShareTransition
import com.itos.coui.search.CouiSearchBarDefaults
import com.itos.coui.search.SearchBar
import com.itos.coui.search.rememberCouiSearchBarState
import com.itos.coui.theme.CouiColorScheme
import kotlinx.coroutines.launch
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import com.itos.coui.backdrop.rememberCouiBackdrop
import com.itos.coui.backdrop.couiBackdrop
import com.itos.coui.theme.CouiTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Image as ImageSymbol
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.*

internal val colorPresets = listOf(
    Triple("blue", "澄空蓝", 0xFF6E92D8), Triple("cyan", "清泉青", 0xFF4B9BAA),
    Triple("teal", "薄荷绿", 0xFF4D9B86), Triple("moss", "苔庭绿", 0xFF71854C),
    Triple("amber", "暖琥珀", 0xFFB0833D), Triple("apricot", "杏霞", 0xFFC17C5B),
    Triple("rose", "玫瑰砂", 0xFFAD6E85), Triple("wisteria", "藤烟紫", 0xFF8973B0),
    Triple("indigo", "暮靛", 0xFF6376B5), Triple("slate", "岩雾", 0xFF73858A),
    Triple("mono", "黑白极简", 0xFF777777),
)
internal val paletteStyles = listOf(ThemePaletteStyle.TonalSpot, ThemePaletteStyle.Neutral, ThemePaletteStyle.Vibrant,
    ThemePaletteStyle.Expressive, ThemePaletteStyle.Rainbow, ThemePaletteStyle.FruitSalad, ThemePaletteStyle.Monochrome,
    ThemePaletteStyle.Fidelity, ThemePaletteStyle.Content)

/** 主标签切换动画窗口：一镜展开在这段时间内先不录首页冻结快照，避免把切页中间帧冻成底图。 */
private const val MAIN_TAB_TRANSITION_GUARD_MS = 320L

private class ClosingPageState(
    val token: Int,
    val pageId: Long,
    val route: String,
    val returnToPlayer: Boolean,
    /** 被第二条一镜展开接管的旧页面：并行淡出，不触发“返回播放器”。 */
    var superseded: Boolean = false,
)

@Composable
fun AuraRoot(model: AuraViewModel) {
    val settings = model.settings.value
    val reduceMotion = settings.reduceMotion || btm.m.auraplayer.ui.player.rememberPlayerReducedMotion()
    SideEffect { I18n.language = settings.language; AuraMotion.setReducedMotion(reduceMotion) }
    ProvideAuraAppTheme(
        settings = settings,
        previewColor = model.settings.previewColor,
        coverArtwork = model.current?.artwork.orEmpty(),
    ) {
      CompositionLocalProvider(LocalReduceMotion provides reduceMotion) {
        AuraAdaptiveLayout {
            val context = LocalContext.current
            val oobePreferences = remember(context) { context.getSharedPreferences("oobe", android.content.Context.MODE_PRIVATE) }
            var showOobe by rememberSaveable {
                mutableStateOf(!oobePreferences.getBoolean("completed", false))
            }
            val surface = MiuixTheme.colorScheme.surface
            val advancedMaterial = LocalAdvancedMaterialEnabled.current
            AnimatedContent(
                targetState = showOobe,
                transitionSpec = {
                    if (targetState) {
                        (slideInHorizontally(AuraMotion.scaledTween(520, easing = FastOutSlowInEasing)) { -it / 3 } + fadeIn(AuraMotion.scaledTween(380)) + scaleIn(AuraMotion.scaledTween(520), initialScale = .975f)) togetherWith
                            (slideOutHorizontally(AuraMotion.scaledTween(420, easing = FastOutSlowInEasing)) { it / 7 } + fadeOut(AuraMotion.scaledTween(320)) + scaleOut(AuraMotion.scaledTween(420), targetScale = .985f))
                    } else {
                        (slideInHorizontally(AuraMotion.scaledTween(560, easing = FastOutSlowInEasing)) { it / 7 } + fadeIn(AuraMotion.scaledTween(420)) + scaleIn(AuraMotion.scaledTween(560), initialScale = .985f)) togetherWith
                            (slideOutHorizontally(AuraMotion.scaledTween(460, easing = FastOutSlowInEasing)) { -it / 3 } + fadeOut(AuraMotion.scaledTween(360)) + scaleOut(AuraMotion.scaledTween(460), targetScale = .975f))
                    }
                },
                label = "oobeRootTransition",
                modifier = Modifier.fillMaxSize().background(surface),
            ) { oobeVisible ->
                val rootBlurRadius by transition.animateFloat(
                    transitionSpec = { AuraMotion.scaledTween(560, easing = FastOutSlowInEasing) },
                    label = "oobeRootBlur",
                ) { state ->
                    if (!advancedMaterial) 0f
                    else if (showOobe) {
                        if (state == EnterExitState.PostExit) 14f else 0f
                    } else {
                        if (state == EnterExitState.PreEnter) 14f else 0f
                    }
                }
                Box(Modifier.fillMaxSize().then(if (rootBlurRadius > 0.1f) Modifier.blur(rootBlurRadius.dp) else Modifier)) {
                    if (oobeVisible) {
                        OobeFlow(
                            model = model,
                            onFinished = {
                                oobePreferences.edit().putBoolean("completed", true).apply()
                                showOobe = false
                            },
                        )
                    } else {
                        AuraSourceSwitchHost(model) {
                            AuraShell(model, onEnterOobe = { showOobe = true })
                        }
                    }
                }
            }
        }
    }
      }
}

/**
 * 切换音乐源时盖住整个 AuraShell 的过场：底层先模糊、渐隐，
 * 中央用同材质卡片显示平台名和加载环，结束后再渐显回来。
 */
@Composable
private fun AuraSourceSwitchHost(model: AuraViewModel, content: @Composable () -> Unit) {
    val source = model.settings.value.cloudSource
    var lastSource by remember { mutableStateOf(source) }
    var switchingTo by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(source) {
        if (source != lastSource) {
            lastSource = source
            switchingTo = source
            delay(900)
            switchingTo = null
        }
    }

    val progressState = animateFloatAsState(
        targetValue = if (switchingTo != null) 1f else 0f,
        animationSpec = AuraMotion.scaledTween(300, easing = FastOutSlowInEasing),
        label = "sourceSwitchProgress",
    )
    // 只在「是否处于切换态」跨阈值时通知组合，进度本身留给 graphicsLayer/alpha 逐帧读取。
    val switchExpanded by remember {
        derivedStateOf { switchingTo != null || progressState.value > .01f }
    }

    val sourceSmooth = model.settings.value.navigation == NavigationStyle.SMOOTH.preferenceValue
    val switchSurface = MiuixTheme.colorScheme.surface
    val sourceBackdrop = rememberLayerBackdrop {
        drawRect(switchSurface)
        drawContent()
    }
    val sourceMiuixBackdrop = rememberMiuixBackdropFromKyant(sourceBackdrop)
    val sourceBlurCache = remember { SparseArray<BlurEffect>(16) }
    val switchShape = RoundedCornerShape(26.dp)
    val switchCornerPx = with(LocalDensity.current) { 26.dp.toPx() }
    val switchDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .then(if (switchExpanded) Modifier.layerBackdrop(sourceBackdrop) else Modifier)
                .graphicsLayer {
                    val progress = progressState.value
                    alpha = 1f - 0.46f * progress
                    val radius = 8f * progress * density
                    renderEffect = if (radius > 0.1f && !sourceSmooth) {
                        cachedBlurEffect(sourceBlurCache, radius)
                    } else null
                },
        ) {
            content()
        }

        if (switchExpanded) {
            val label = when (switchingTo) {
                "qq" -> tr("qq_music", "QQ音乐")
                "kugou" -> tr("kugou_music", "酷狗概念版")
                "bilibili" -> tr("bilibili", "哔哩哔哩")
                "soda" -> "汽水音乐"
                "bodian" -> "波点音乐"
                "kuwo" -> "酷我音乐"
                "netease" -> tr("netease", "网易云音乐")
                else -> tr("all_sources", "全部音源")
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(100f)
                    .graphicsLayer { alpha = progressState.value }
                    .background(MiuixTheme.colorScheme.surface.copy(alpha = 0.38f))
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                            }
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .widthIn(min = 220.dp)
                        .then(
                            statusCapsuleMaterial(
                                navigationStyle = model.settings.value.navigation,
                                shape = switchShape,
                                fallbackBackground = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                                dark = switchDark,
                                aliveMaterial = true,
                                backdrop = sourceBackdrop,
                                miuixBackdrop = sourceMiuixBackdrop,
                                aliveRadius = { switchCornerPx },
                            ),
                        )
                        .padding(horizontal = 30.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    SourceSwitchSpinner()
                    Text(
                        tr("switching_music_source", "正在切换音源"),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Text(
                        label,
                        style = MiuixTheme.textStyles.title3,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SourceSwitchSpinner() {
    val color = MiuixTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "sourceSwitchSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "sourceSwitchSpinnerAngle",
    )
    Canvas(Modifier.size(30.dp)) {
        rotate(angle) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 280f,
                useCenter = false,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
internal fun ProvideAuraCouiTheme(monet: Boolean, content: @Composable () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val couiColors = remember(scheme, dark) {
        CouiColorScheme(
            accent = scheme.primary,
            onAccent = scheme.onPrimary,
            surface = scheme.surface,
            container = scheme.surfaceContainer,
            onSurface = scheme.onSurface,
            onSurfaceVariant = scheme.onSurfaceVariantSummary,
            outlineVariant = scheme.outline,
            background = scheme.background,
            card = scheme.surfaceContainer,
        )
    }
    CouiTheme(
        darkTheme = dark,
        colorScheme = couiColors,
        materialTint = if (monet) scheme.surface else Color.Transparent,
        content = content,
    )
}

/** HyperChanger Shell ownership: retained page stack, delayed pop, per-page gesture owner. */
@Composable
private fun AuraShell(model: AuraViewModel, onEnterOobe: () -> Unit = {}) {
    val context = LocalContext.current
    val settings = model.settings.value
    val reduceMotion = LocalReduceMotion.current
    val smoothMaterial = settings.navigation == NavigationStyle.SMOOTH.preferenceValue
    // 与迷你播放器材质同源的模糊半径：展开/收起时由 playerTransitionBlurRadius 按进度渐入。
    val miniBlurRadius = if (smoothMaterial) 0.dp else playerMiniBlurRadius(
        settings.navigation,
        rememberModuleNavigationMaterial(settings.navigation).blur,
    )
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        model.refreshLibrary()
    }
    val requestPermission: () -> Unit = {
        if (permissionDenied) context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
        else permission.launch(Manifest.permission.READ_MEDIA_AUDIO)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { model.refreshLibrary() }
    // Restored sessions must also leave the local home; login can happen on another page.
    LaunchedEffect(model.kugouLoggedIn) {
        if (model.kugouLoggedIn && model.settings.value.homeContent == "local" &&
            !model.settings.value.cloudDisabled && model.settings.value.cloudSource == "kugou") {
            model.updateSettings { it.copy(homeContent = "kugou") }
        }
    }
    val selected = rememberSaveable { mutableIntStateOf(0) }
    val photoMorphState = rememberPhotoMorphOverlayState()
    val navigationTabs = settings.visibleBottomNavigationTabs()
    val tabIds = navigationTabs.map { it.ordinal }
    val activeTab = selected.intValue.takeIf { it in tabIds } ?: tabIds.first()
    // 底栏切页动画约 252ms；切页后马上点一镜展开时，首页冻结快照必须等切页动画结束再录，
    // 否则会把上一页/新页交叠的中间帧冻在底部，展开与返回时出现闪屏和残缺画面。
    var mainTabTransitioning by remember { mutableStateOf(false) }
    LaunchedEffect(activeTab) {
        mainTabTransitioning = true
        delay(MAIN_TAB_TRANSITION_GUARD_MS)
        mainTabTransitioning = false
    }
    val railLayout = LocalAuraLayout.current
    val railConfiguration = LocalConfiguration.current
    val navigationMode = railLayout.navigationMode(
        orientationLandscape = railConfiguration.orientation == Configuration.ORIENTATION_LANDSCAPE,
    )
    val railChrome = navigationMode != AuraNavigationMode.BOTTOM_BAR
    // 高度自适应：手机横屏 / 矮屏平板先压迷你胶囊，再整列等比缩小，仍不够就切成双栏。
    val railStatusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val railToolCount = if (settings.homeSidebar.enabled) 2 else 1
    val railFitPlan = remember(railLayout.height, railStatusTop, navigationTabs.size, railToolCount) {
        computeRailFitPlan(
            screenHeight = railLayout.height.dp,
            statusBarTop = railStatusTop,
            tabCount = navigationTabs.size,
            tools = railToolCount,
        )
    }
    val railWidth = if (railChrome) railFitPlan.totalWidth else RAIL_COLUMN_WIDTH
    val railSong = model.current ?: model.queue.getOrNull(model.queueIndex) ?: model.queue.firstOrNull()
    LaunchedEffect(tabIds) {
        if (selected.intValue !in tabIds) selected.intValue = tabIds.first()
    }
    val pages = remember { mutableStateListOf<String>() }
    var listeningReportSeed by remember { mutableStateOf<ReportSeed?>(null) }
    // 稳定页面 ID：与 pages 平行维护。并行收起时会移除下方页面，靠 pageId 保持上方页面的组合状态。
    val pageIds = remember { mutableStateListOf<Long>() }
    val nextPageId = remember { longArrayOf(1L) }
    val tagEditorExitGuard = remember { TagEditorExitGuard() }
    val seamless = remember { SeamlessNavigationState() }
    val seamlessBlurScale = settings.seamlessBackdropBlur.coerceIn(SEAMLESS_BACKDROP_BLUR_RANGE)
    // 底层页面背景模糊：一镜展开/收起期间按该页展开进度复用迷你播放器同款模糊半径，
    // 只作用于正在被覆盖的下层页面（目标页本身保持清晰）。读取 progress 仅发生在 graphicsLayer 绘制阶段。
    fun seamlessBackgroundBlurDp(abovePageId: Long?): Dp {
        if (smoothMaterial || seamlessBlurScale <= .001f) return 0.dp
        val entry = abovePageId?.let { seamless.entries[it] } ?: return 0.dp
        if (entry.settled && !entry.closing) return 0.dp
        val progress = entry.progress.value.coerceIn(0f, 1f)
        // 按 0.5dp 分档：整个展开/返回过程 RenderEffect 最多切换十几次，
        // 底层页面本身已被冻结快照，同一档内模糊纹理可直接复用，不再逐帧重建。
        val raw = (playerTransitionBlurRadius(miniBlurRadius, progress) * seamlessBlurScale).value
        return ((raw * 2f).roundToInt() / 2f).dp
    }
    val lyricShareTransition = remember { LyricShareTransitionState() }
    val scope = rememberCoroutineScope()
    val closingStates = remember { mutableStateListOf<ClosingPageState>() }
    val closingJobs = remember { mutableMapOf<Long, Job>() }
    var closingTokenSeq by remember { mutableIntStateOf(0) }
    val topPageId = pageIds.lastOrNull()
    val topClosingState = closingStates.firstOrNull { it.pageId == topPageId }
    val closing = topClosingState != null
    val closingIndex = topClosingState?.let { pageIds.indexOf(it.pageId) } ?: -1
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var playerReturnIndex by rememberSaveable { mutableIntStateOf(-1) }
    var restoreLyricsRequest by remember { mutableIntStateOf(0) }
    var playerExpansion by remember { mutableFloatStateOf(0f) }
    var railMiniRect by remember { mutableStateOf(Rect.Zero) }
    // 旋转进 Rail 布局（平板/横屏）时不要打断正在看的播放器：
    // 竖屏打开的全屏播放器要留在原地，并顺带切到歌词页。
    LaunchedEffect(railChrome) {
        if (railChrome && playerOpen) restoreLyricsRequest++
    }
    val mainActivity = context as btm.m.auraplayer.MainActivity
    val mediaPlayerRequest = mainActivity.mediaPlayerRequest
    var handledMediaPlayerRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(mediaPlayerRequest, model.current) {
        if (mediaPlayerRequest > handledMediaPlayerRequest && model.current != null) {
            handledMediaPlayerRequest = mediaPlayerRequest
            if (model.app.nowPlaying.state.value.openFromNotification) playerOpen = true
        }
    }
    val floatingLyricsSettingsRequest = mainActivity.floatingLyricsSettingsRequest
    var handledFloatingLyricsRequest by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(floatingLyricsSettingsRequest) {
        if (floatingLyricsSettingsRequest > handledFloatingLyricsRequest) {
            handledFloatingLyricsRequest = floatingLyricsSettingsRequest
            playerOpen = false
            if (pages.lastOrNull() != "floating_lyrics") {
                pages.add("floating_lyrics")
                pageIds.add(nextPageId[0]++)
            }
        }
    }
    var songActions by remember { mutableStateOf<SongActionRequest?>(null) }
    var songActionsOpen by remember { mutableStateOf(false) }
    var pendingUpdate by remember { mutableStateOf<UpdateInfo?>(AppUpdateManager.startupUpdatePending) }
    LaunchedEffect(Unit) {
        if (AppUpdateManager.startupUpdateChecked) {
            pendingUpdate = AppUpdateManager.startupUpdatePending
            return@LaunchedEffect
        }
        var resolved: UpdateInfo? = null
        val updateChannel = AppUpdateManager.getUpdateChannel(context)
        for (attempt in 0 until 3) {
            if (attempt > 0) delay(3_000L)
            val result = withContext(Dispatchers.IO) {
                runCatching { AppUpdateManager.fetchUpdateInfo(updateChannel) }
            }
            if (result.isSuccess) {
                resolved = result.getOrNull()
                break
            }
        }
        val info = resolved ?: return@LaunchedEffect
        AppUpdateManager.startupUpdateChecked = true
        if (info.versionCode > BuildConfig.VERSION_CODE.toLong()) {
            AppUpdateManager.startupUpdatePending = info
            pendingUpdate = info
        }
    }
    LaunchedEffect(model.current) { if (model.current == null) playerOpen = false }
    val playerDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val nowPlayingConfig by (context.applicationContext as btm.m.auraplayer.AuraApplication).nowPlaying.state.collectAsStateWithLifecycle()
    val playerHasLightSurface = !nowPlayingConfig.resolveDarkTheme(appDark = playerDark)
    val topRoute = pages.lastOrNull()
    val visibleCollection = topRoute?.takeIf {
        it.substringBefore(':') in setOf("collection", "albumInfo", "artistInfo")
    }?.substringAfter(':')?.toLongOrNull()?.let(model::collectionDestination)?.collection
    val catalogDark = topRoute?.substringBefore(':') in setOf("albumInfo", "artistInfo") ||
        visibleCollection?.key?.let { it.startsWith("artist:") || it.startsWith("cloud:artist:") } == true
    val playerCoveringBars = playerOpen && (!lyricShareTransition.active || lyricShareTransition.progress < .45f)
    val configuration = LocalConfiguration.current
    val isLandscapeMode = LocalAuraLayout.current.landscape || configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hideStatusBar = shouldHideStatusBar(
        mode = nowPlayingConfig.statusBarHideMode,
        playerCoveringBars = playerCoveringBars,
        isLandscape = isLandscapeMode,
    )
    val applySystemBars: () -> Unit = {
        val activity = context as btm.m.auraplayer.MainActivity
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = if (playerCoveringBars) playerHasLightSurface else !playerDark && !catalogDark
        controller.isAppearanceLightNavigationBars = if (playerCoveringBars) playerHasLightSurface else !playerDark
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideStatusBar) {
            controller.hide(WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(WindowInsetsCompat.Type.statusBars())
        }
    }
    SideEffect {
        val activity = context as btm.m.auraplayer.MainActivity
        WindowCompat.getInsetsController(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = if (playerCoveringBars) playerHasLightSurface else !playerDark && !catalogDark
            isAppearanceLightNavigationBars = if (playerCoveringBars) playerHasLightSurface else !playerDark
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        activity.window.statusBarColor = android.graphics.Color.TRANSPARENT
        activity.window.navigationBarColor = android.graphics.Color.TRANSPARENT
        activity.window.isStatusBarContrastEnforced = false
        activity.window.isNavigationBarContrastEnforced = false
    }
    LaunchedEffect(playerCoveringBars, playerDark, playerHasLightSurface, catalogDark, hideStatusBar) {
        applySystemBars()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (hideStatusBar) applySystemBars()
    }
    var searchOpen by remember { mutableStateOf(false) }
    var searchVisible by remember { mutableStateOf(false) }
    var searchProgress by remember { mutableFloatStateOf(0f) }
    var searchAnchor by remember { mutableStateOf(Rect.Zero) }
    var searchReturnDepth by remember { mutableStateOf<Int?>(null) }
    var searchRestored by remember { mutableStateOf(false) }
    val searchStateHolder = rememberSaveableStateHolder()
    val searchConfig = settings.search
    val searchOwnsBack = searchVisible && searchReturnDepth == null
    val searchBlurDp = 20f * searchConfig.fullScreenBlurScale
    var homeSidebarOpen by rememberSaveable { mutableStateOf(false) }
    var homeSidebarProgress by remember { mutableFloatStateOf(0f) }
    var homeSidebarDragProgress by remember { mutableStateOf<Float?>(null) }
    var bannerOverviewRequest by remember { mutableStateOf<BannerOverviewRequest?>(null) }
    var bannerOverviewProgress by remember { mutableFloatStateOf(0f) }
    var localSelectionMode by remember { mutableStateOf(false) }
    var localSelectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var localConfirmDelete by remember { mutableStateOf(false) }
    var localPlaylistSheetOpen by remember { mutableStateOf(false) }
    var localPlaylistSheetMounted by remember { mutableStateOf(false) }
    LaunchedEffect(selected) {
        snapshotFlow { selected.intValue }.collect { tab ->
            if (tab != BottomNavigationTab.HOME.ordinal && homeSidebarOpen) homeSidebarOpen = false
            if (tab != BottomNavigationTab.LOCAL.ordinal && localSelectionMode) {
                localSelectionMode = false
                localSelectedKeys = emptySet()
            }
        }
    }
    LaunchedEffect(settings.homeSidebar.enabled) {
        if (!settings.homeSidebar.enabled) homeSidebarOpen = false
    }
    val localSelectionActive by remember { derivedStateOf { localSelectionMode && selected.intValue == 2 } }
    val page = pages.lastOrNull()
    BackHandler(enabled = page == null && localSelectionActive && !searchOwnsBack && !playerOpen) {
        localSelectionMode = false
        localSelectedKeys = emptySet()
    }
    fun removePageAt(index: Int) {
        if (index !in pages.indices) return
        val id = pageIds.getOrNull(index)
        pages.removeAt(index)
        if (index in pageIds.indices) pageIds.removeAt(index)
        if (id != null) {
            seamless.entries.remove(id)
            closingStates.removeAll { it.pageId == id }
            closingJobs.remove(id)?.cancel()
        }
        if (index == playerReturnIndex) {
            playerReturnIndex = -1
        } else if (playerReturnIndex in 0 until index) {
            playerReturnIndex--
        }
        val searchDepth = searchReturnDepth
        if (searchDepth != null && index < searchDepth) searchReturnDepth = searchDepth - 1
    }

    fun cleanupClosedRoute(route: String, returnToPlayer: Boolean, allowPlayerReturn: Boolean) {
        if (returnToPlayer && allowPlayerReturn) {
            playerReturnIndex = -1
            if (route == "lyricShare") restoreLyricsRequest++
            if (model.current != null) playerOpen = true
        }
        if (route.startsWith("collection:")) {
            route.substringAfter(':').toLongOrNull()?.let(model::closeCollection)
        }
        if (route == "directory") model.closeDirectory()
    }

    fun finishClosingPage(info: ClosingPageState, token: Int) {
        val active = closingStates.firstOrNull { it.token == token && it.pageId == info.pageId } ?: return
        closingStates.remove(active)
        closingJobs.remove(info.pageId)
        val index = pageIds.indexOf(info.pageId)
        if (index < 0) return
        removePageAt(index)
        cleanupClosedRoute(info.route, info.returnToPlayer, allowPlayerReturn = !info.superseded)
    }

    fun finishClosingTopImmediately() {
        val info = closingStates.firstOrNull { it.pageId == pageIds.lastOrNull() } ?: return
        closingStates.remove(info)
        closingJobs.remove(info.pageId)?.cancel()
        val index = pageIds.indexOf(info.pageId)
        if (index < 0) return
        removePageAt(index)
        cleanupClosedRoute(info.route, info.returnToPlayer, allowPlayerReturn = true)
    }

    fun beginSupersededClose(index: Int, entry: SeamlessEntry, route: String) {
        val id = pageIds.getOrNull(index) ?: return
        if (closingStates.any { it.pageId == id }) return
        val token = ++closingTokenSeq
        val info = ClosingPageState(token, id, route, returnToPlayer = false, superseded = true)
        closingStates.add(info)
        val job = scope.launch {
            try {
                entry.close(0f, null)
                finishClosingPage(info, token)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                finishClosingPage(info, token)
            }
        }
        closingJobs[id] = job
    }
    val open: (String) -> Unit = { target ->
        if (pages.lastOrNull() != target || closing) {
            val parallel = settings.seamlessParallelTakeover
            // 并行关闭时：给旧的收起动画留出空间并行收尾；原逻辑仍在打开新页前立刻取消旧关闭。
            if (closing && !parallel) finishClosingTopImmediately()
            val reopeningTop = closing && pages.lastOrNull() == target
            if (pages.lastOrNull() != target || reopeningTop) {
                if (searchOpen) {
                    if (searchConfig.restoreSearchOnBack) searchReturnDepth = pages.size
                    searchOpen = false
                }
                // 最后点击优先：任意数量连续点击时，所有仍在展开/手势中的旧一镜页都从当前进度
                // 反向收回；已经在收起的旧页继续收尾，并标记为被接管，收尾时不得把播放器拉回前景。
                // 已落地且未关闭的父页面保持原位，正常嵌套返回仍由 dismissPage 负责。
                if (parallel) {
                    for (index in pages.indices.reversed()) {
                        val id = pageIds.getOrNull(index) ?: continue
                        val oldEntry = seamless.entries[id] ?: continue
                        val closingState = closingStates.firstOrNull { it.pageId == id }
                        if (oldEntry.closing || closingState != null) {
                            closingState?.superseded = true
                        } else if (seamlessEntryShouldRetract(oldEntry.settled, oldEntry.closing, oldEntry.gesturing)) {
                            beginSupersededClose(index, oldEntry, pages[index])
                        }
                    }
                }
                // 横屏下的设置页不启用一镜展开，走经典滑入/淡入转场。
                val allowSeamless = settings.seamlessAnimationEnabled && !reduceMotion &&
                    !(target == "settings" && (isLandscapeMode || railChrome))
                val wasRoot = pages.isEmpty()
                val newId = nextPageId[0]++
                seamless.open(newId, enabled = allowSeamless, isRoot = wasRoot)
                pages += target
                pageIds += newId
            }
        }
    }
    // Route every collection creation through the same click-frame open: no observer
    // effect, no timer, and no tap is lost while a previous page is still closing.
    SideEffect {
        model.onCollectionOpened = { id -> open("collection:$id") }
    }
    DisposableEffect(Unit) {
        onDispose { model.onCollectionOpened = null }
    }
    LaunchedEffect(pages.size, searchReturnDepth, searchConfig.restoreSearchOnBack) {
        val depth = searchReturnDepth ?: return@LaunchedEffect
        if (!searchConfig.restoreSearchOnBack) {
            searchReturnDepth = null
        } else if (pages.size <= depth) {
            // Resume this search without applying the defaults for a new search.
            searchReturnDepth = null
            searchRestored = true
            searchVisible = true
            searchOpen = true
        }
    }
    val openFromPlayer: (String) -> Unit = { target ->
        open(target)
        if (pages.lastOrNull() == target) {
            playerReturnIndex = pages.lastIndex
        }
    }
    val collectionIds = model.collectionDestinationIds
    LaunchedEffect(collectionIds) {
        for (index in pages.lastIndex downTo 0) {
            val route = pages[index]
            if (route.substringBefore(':') in setOf("collection", "albumInfo", "artistInfo", "artistSongs", "artistAlbums", "artistSingles") && route.substringAfter(':').toLongOrNull() !in collectionIds) {
                removePageAt(index)
            }
        }
    }
    LaunchedEffect(model.directory) {
        if (model.directory != null && "directory" !in pages) open("directory")
    }
    val dismissPage: () -> Unit = {
        if (!closing && pages.isNotEmpty() && !tagEditorExitGuard.intercept(pages.lastOrNull())) {
            val index = pages.lastIndex
            val leaving = pages.last()
            val pageId = pageIds.getOrNull(index)
            if (pageId != null) {
                val entry = seamless.entries[pageId]
                val returnToPlayer = index == playerReturnIndex
                val token = ++closingTokenSeq
                val info = ClosingPageState(token, pageId, leaving, returnToPlayer)
                closingStates.add(info)
                val job = scope.launch {
                    try {
                        if (entry != null) entry.close(if (entry.gesturing) entry.releaseVelocity else 0f,
                            if (entry.gesturing) entry.progress.value else null)
                        else delay(207)
                        finishClosingPage(info, token)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Throwable) {
                        finishClosingPage(info, token)
                    }
                }
                closingJobs[pageId] = job
            }
        }
    }
    // 平板/横屏左侧 Rail 始终可见：处于设置、歌单详情等二级页时点标签页，
    // 需要先关掉整层页面栈再切到对应标签页，而不是只改被盖住的 selected。
    val selectRailTab: (Int) -> Unit = { tab ->
        if (pages.isNotEmpty()) {
            // 切标签页时无条件收敛整层页面栈：即使栈顶正在关闭/展开，
            // 也不能让旧关闭任务在切页后继续持有条目或回收放播放器。
            val leavingRoutes = pages.toList()
            closingJobs.values.forEach { it.cancel() }
            closingJobs.clear()
            closingStates.clear()
            seamless.entries.clear()
            seamless.resetTransientCapture()
            pages.clear()
            pageIds.clear()
            playerReturnIndex = -1
            searchReturnDepth = null
            for (route in leavingRoutes) {
                if (route.startsWith("collection:")) route.substringAfter(':').toLongOrNull()?.let(model::closeCollection)
                if (route == "directory") model.closeDirectory()
            }
        }
        selected.intValue = tab
    }
    val topEntry = topPageId?.let { seamless.entries[it] }
    val backState = rememberMomentumPredictiveBack(
        enabled = page != null && settings.predictive && topEntry == null && !closing && !searchOwnsBack && !playerOpen,
        maxProgress = settings.maxBackProgress, onBack = dismissPage)
    val exitDirection = remember(closingIndex) { backState.exitDirection }
    val momentumOwner = remember(backState.isSwiping) { pages.lastIndex to page }
    LaunchedEffect(pages.size) { if (pages.isNotEmpty()) backState.reset() }
    BackHandler(enabled = page != null && (closing || !settings.predictive) && !searchOwnsBack && !playerOpen, onBack = dismissPage)
    SeamlessPredictiveBack(topEntry, page != null && settings.predictive && !closing && !searchOwnsBack && !playerOpen,
        settings.maxBackProgress, dismissPage)
    val surface = MiuixTheme.colorScheme.surface
    val backdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
    val collectionLocateController = remember { CollectionLocateController() }
    // 与页面共享同一张 layerBackdrop 录制，不再额外录制一份 Miuix 页面层：
    // 底栏/搜索/侧栏/播放器玻璃直接消费 Aura 的唯一页面纹理，省掉一整层全屏录制与内存带宽。
    val navigationBackdrop = if (
        !smoothMaterial &&
        (settings.navigation == NavigationStyle.HYPER_OS.preferenceValue || settings.homeSidebar.enabled)
    ) {
        rememberMiuixBackdropFromKyant(backdrop)
    } else null
    // ColorOS 底栏要自己采样正文；只有选中该样式且系统支持时才建录制层。
    val couiBackdrop = if (settings.navigation == NavigationStyle.COUI.preferenceValue &&
        android.os.Build.VERSION.SDK_INT >= 34
    ) {
        rememberCouiBackdrop { drawRect(surface); drawContent() }
    } else null
    val revealingBase = page == null || closingIndex == 0
    // A completed nested back gesture can outlive the page that owned it until the
    // stack-size effect resets backState. Never apply that gesture to the revealed page.
    val rootBackGesture = pages.size == 1 && backState.isSwiping && !closing &&
        momentumOwner == (pages.lastIndex to page)
    // Non-seamless pages keep the existing tween. Seamless pages expose the entry spring /
    // predictive-back progress directly so the dock, bottom bar and pointer stay frame-locked.
    val fallbackSecondaryProgress by animateFloatAsState(
        targetValue = when {
            // 栈深 > 1 时下面的页面本身就是二级页：底栏/迷你播放器已经收缩，嵌套跳转期间
            // 必须保持完全收缩，不能跟着新页面 entry.progress 从 1 掉回 0 再展开一次。
            pages.size > 1 -> 1f
            topEntry != null -> 0f
            revealingBase -> 0f
            rootBackGesture ->
                1f - (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
            else -> 1f
        },
        animationSpec = when {
            pages.size > 1 || topEntry != null || rootBackGesture -> snap()
            else -> AuraMotion.scaledTween(280, easing = FastOutSlowInEasing)
        },
        label = "secondaryPlayerDock",
    )
    // 所有输入都必须从同一帧快照按 id 实时读取：pages / pageIds / entries 都是快照状态，
    // 不能混用组合期捕获的 topEntry，否则页面移除收尾帧会读到“pages=1 + 旧关闭页 entry(progress≈0)”
    // 而使底栏与迷你播放器瞬移回首页形态一帧。
    val secondaryProgress: () -> Float = {
        seamlessDockProgress(
            pageCount = pages.size,
            pageIdAt = { index -> pageIds.getOrNull(index) },
            progressAt = { id -> seamless.entries[id]?.progress?.value ?: Float.NaN },
            settledAt = { id -> seamless.entries[id]?.let { it.settled && !it.closing } == true },
            fallback = fallbackSecondaryProgress,
        )
    }
    // 压暗层同帧读取当前页面栈与所有活动 entry：最后点击接管后旧页仍在收起、新页从 0 展开，
    // 乘性覆盖率保持连续，不会因为栈顶切换出现瞬间一亮一暗。
    val seamlessBackdropProgress: () -> Float = {
        seamlessBackdropCoverage(
            count = pages.size,
            progressAt = { index -> pageIds.getOrNull(index)?.let { seamless.entries[it]?.progress?.value } },
            activeAt = { index ->
                val entry = pageIds.getOrNull(index)?.let { seamless.entries[it] }
                entry != null && seamlessEntryActiveForBackdrop(entry.settled, entry.closing, entry.gesturing)
            },
            fallback = topPageId?.let { seamless.entries[it]?.progress?.value } ?: 0f,
        )
    }
    val chromeHidden = shouldHideBottomChrome(pages, closingIndex)
    val materialChromeExit = animateFloatAsState(
        if (chromeHidden) 1f else 0f,
        if (lyricShareTransition.active && chromeHidden) snap() else AuraMotion.scaledTween(280, easing = FastOutSlowInEasing),
        label = "materialPreviewChromeExit",
    )
    // Static part of the home blur. Seamless and root-back progress are read inside the
    // graphicsLayer below, so spring/gesture frames never recompose the whole shell.
    val baseBlur by animateFloatAsState(
        targetValue = when {
            smoothMaterial || revealingBase -> 0f
            topEntry != null && pages.size == 1 -> 0f
            rootBackGesture -> 0f
            else -> 12f
        },
        animationSpec = if (!revealingBase && (rootBackGesture || (topEntry != null && pages.size == 1))) {
            snap()
        } else {
            AuraMotion.scaledTween(252, easing = FastOutSlowInEasing)
        },
        label = "baseBlur",
    )
    val homeContent = if (settings.cloudDisabled) "local" else settings.homeContent
    // 冷启动遮罩状态放在根层：一次覆盖整个 AuraShell（含首页、卡片与底栏导航），首页就绪后整层晕开。
    val appColdStartGate = rememberAuraColdStartGateState("home")
    val homeLibrary = if (homeContent != "netease" && homeContent != "qq" && homeContent != "bilibili" && !btm.m.auraplayer.data.isExtraMusicProvider(homeContent)) rememberHomeLibrary(model) else null
    val settingsHighlight = remember { SettingsHighlightController() }
    // 总开关：关闭一镜展开时清除已有 entry，本次及后续页面切换走经典滑动+淡入转场。
    val seamlessEffectivelyEnabled = settings.seamlessAnimationEnabled && !reduceMotion
    seamless.enabled = seamlessEffectivelyEnabled
    LaunchedEffect(seamlessEffectivelyEnabled) {
        if (!seamlessEffectivelyEnabled) seamless.entries.clear()
    }
    LaunchedEffect(seamless.animationActive.value) {
        if (!seamless.animationActive.value) seamless.resetTransientCapture()
    }
    val boostView = LocalView.current
    DisposableEffect(seamless, boostView) {
        seamless.onBoost = {
            btm.m.auraplayer.data.SeamlessAnimationBooster.boost(boostView, critical = true, durationMs = 700L)
        }
        // 按下卡片时先提一档帧率（非 critical、窗口更短），把显示模式切换挪到点击之前。
        seamless.onPreBoost = {
            btm.m.auraplayer.data.SeamlessAnimationBooster.boost(boostView, critical = false, durationMs = 450L)
        }
        onDispose {
            seamless.onBoost = null
            seamless.onPreBoost = null
        }
    }
    val idleRefreshCapEnabled = settings.limitIdleRefresh60 && !settings.unlockAllFrameRateLimits
    LaunchedEffect(idleRefreshCapEnabled, boostView) {
        btm.m.auraplayer.data.SeamlessAnimationBooster.setIdleCap(boostView, idleRefreshCapEnabled)
    }
    DisposableEffect(boostView) {
        onDispose { btm.m.auraplayer.data.SeamlessAnimationBooster.release(boostView) }
    }
    // 转场过程中切后台立即释放高刷/ADPF 会话，避免后台残留提频窗口。
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        btm.m.auraplayer.data.SeamlessAnimationBooster.release(boostView)
    }
    val playerOverlayActive = remember { derivedStateOf { playerExpansion > .001f } }
    val homeCovered = remember {
        derivedStateOf {
            pages.isNotEmpty() || searchVisible || homeSidebarOpen || bannerOverviewRequest != null
        }
    }
    // 只在“是否远离 0”跨阈值时通知组合，避免搜索/侧栏/横幅预览/播放器拖动的每一帧重组整个壳层。
    val bypassShellBackdropLayerState = remember(chromeHidden) {
        derivedStateOf {
            chromeHidden && searchProgress <= .001f && bannerOverviewProgress <= .001f &&
                homeSidebarProgress <= .001f && !playerOverlayActive.value
        }
    }
    val railPlayerHostVisible = remember { derivedStateOf { playerExpansion < .995f } }
    val auraPowerState = rememberAuraPowerState()
    val auraBlurScaleProvider = remember(auraPowerState, seamless) {
        { auraBlurScale(auraPowerState.powerSave, auraPowerState.thermalStatus, seamless.animationActive.value) }
    }
    CompositionLocalProvider(LocalSeamlessNavigation provides seamless, LocalDialogBackdrop provides backdrop,
        LocalAuraPowerState provides auraPowerState,
        LocalAuraBlurScale provides auraBlurScaleProvider,
        LocalReduceMotion provides reduceMotion,
        LocalPhotoMorphOverlay provides photoMorphState,
        LocalSeamlessAnimationActive provides seamless.animationActive,
        LocalPlayerOverlayActive provides playerOverlayActive,
        LocalHomeCovered provides homeCovered,
        LocalCouiChromeBackdrop provides couiBackdrop,
        LocalRailContentInset provides if (railChrome) railWidth - 4.dp else 0.dp,
        LocalSettingsHighlight provides settingsHighlight,
        LocalLyricShareTransition provides lyricShareTransition,
        LocalTagEditorExitGuard provides tagEditorExitGuard,
        LocalBannerOverviewOpener provides { bannerOverviewRequest = it },
        LocalOpenTagEditor provides { song -> playerOpen = false; open(tagEditorRoute(song)) },
        LocalSongActions provides { request -> songActions = request; songActionsOpen = true },
        LocalCollectionLocateController provides collectionLocateController) {
        // 独立小组件只订阅首页 loading 标志；状态变化只重组它自己，不会把根壳整棵树拖进重组。
        AuraHomeColdStartGateBinder(model = model, homeContent = homeContent, state = appColdStartGate)
        AuraBlurRevealHost(
            state = appColdStartGate.veil,
            modifier = Modifier.fillMaxSize(),
            loadingLabel = tr("loading", "正在加载…"),
            style = AuraRevealStyle.Circular,
        ) {
        // MIUIX PopupLayout(renderInRootScaffold=true) must be hosted outside recorded pages.
        Scaffold(containerColor = Color.Transparent) {
            // 模糊半径按 0.5px 分档缓存 RenderEffect：动画/拖动每帧不再新建 BlurEffect、重复触发布局层更新。
            val blurEffectCache = remember { SparseArray<BlurEffect>(64) }
            val bypassShellBackdropLayer = bypassShellBackdropLayerState.value
            val searchPageBackdrop = if (searchVisible) rememberLayerBackdrop { drawRect(surface); drawContent() } else null
            val usbHudBackdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
            var usbHudMounted by remember { mutableStateOf(false) }
            Box(Modifier.fillMaxSize().background(surface)) {
                Box(Modifier.fillMaxSize().then(if (usbHudMounted) Modifier.layerBackdrop(usbHudBackdrop) else Modifier)) {
                // Record page content only; floating controls sample the currently visible page
                // without recording themselves back into their own glass backgrounds.
                // Pages that hide bottom chrome without active search/player blur bypass the extra
                // RenderNodeLayer so HWUI platform blur/blend views (e.g. About) sample behind directly.
                // Keep the transition BlurEffect on an outer graphicsLayer so per-frame blur updates
                // do not invalidate the inner layerBackdrop for floating glass controls.
                // 底栏仍从原 layerBackdrop 实时采样，不退化成静态截图。
                val baseBlurDp: () -> Float = {
                    when {
                        topEntry != null && pages.size == 1 -> 0f
                        rootBackGesture ->
                            12f - 8f * (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
                        else -> baseBlur
                    }
                }
                val pageBlurModifier = if (bypassShellBackdropLayer) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().graphicsLayer {
                        // Keep page state, but stop rendering its blur/captures while
                        // the fully opaque player covers the shell. Restore on drag.
                        val covered = playerExpansion >= 1f
                        alpha = if (covered) 0f else 1f
                        // Read progress in the draw layer, without recomposing the whole page stack
                        // for each spring/gesture frame. Clamp keeps the screen edges filled.
                        val fullScreenBlurDp = (12f + settings.homeSidebar.fullScreenBlurOffset * 0.18f).coerceIn(0f, 28f)
                        val sidebarBlur = if (settings.homeSidebar.backdropBlur) homeSidebarProgress * fullScreenBlurDp else 0f
                        // 迷你播放器展开/收起时按 playerExpansion 复用迷你播放器材质同源模糊半径，
                        // 模糊程度由「背景模糊」滑杆（0%=关闭）统一控制；完全覆盖后停下。
                        // 一镜展开/收起期间目标页已有离屏纹理与独立变换，底层页面由各自的
                        // seamlessBackgroundBlurDp 图层负责模糊，这里不叠加第二层全屏 RenderEffect。
                        val seamlessTransitioning = seamless.animationActive.value
                        val expansionBlur = if (!seamlessTransitioning && seamlessBlurScale > .001f) {
                            playerTransitionBlurRadius(miniBlurRadius * seamlessBlurScale, playerExpansion)
                        } else {
                            0.dp
                        }
                        val shellDp = (searchProgress * searchBlurDp + bannerOverviewProgress * 18f + sidebarBlur) + expansionBlur.value
                        // 只处理搜索/横幅/侧栏/一镜展开这些整页浮层模糊。
                        // baseBlur 必须留在下方主标签容器上：若合并到这里，会把栈顶的设置/用户等页面一起糊掉。
                        renderEffect = if (!covered && shellDp > .01f) cachedBlurEffect(blurEffectCache, shellDp.dp.toPx()) else null
                    }
                }
                val pageBackdropModifier = if (bypassShellBackdropLayer) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.fillMaxSize().layerBackdrop(backdrop)
                        .then(if (usesMochiGlass()) Modifier.graphicsLayer() else Modifier)
                        .then(if (couiBackdrop != null) Modifier.couiBackdrop(couiBackdrop) else Modifier)
                }
                // Search samples the page after the fullscreen blur. Shell controls keep their original source.
                // 播放器完全覆盖后直接短路页面栈绘制，不再遍历首页列表/横幅/背景层。
                val pageCoveredSkipModifier = Modifier.drawWithContent {
                    if (playerExpansion < 1f) drawContent()
                }
                Box((if (searchPageBackdrop != null) Modifier.layerBackdrop(searchPageBackdrop).then(pageBlurModifier) else pageBlurModifier).then(pageCoveredSkipModifier)) {
                Box(pageBackdropModifier) {
                val homeSwipeGesture = settings.homeSidebar.swipeGesture
                // 一镜页展开/收起期间把首页整页冻结成一张快照，避免底下的首页每帧继续重绘列表/横幅。
                val homeFreezeHolder = remember { SeamlessFreezeHolder() }
                // 整个转场会话期间保持同一张首页冻结快照；新点击只临时暂停绘制快照一帧，
                // 不再释放/重建离屏层或重复整页录制，避免切页后首次展开、三连点时闪屏。
                val homeFreezeSession = remember(seamless) {
                    derivedStateOf { pages.isNotEmpty() && seamless.animationActive.value && !mainTabTransitioning }
                }
                val homeFreezePaused = remember(seamless) {
                    derivedStateOf { seamless.captureRequested }
                }
                // 源页整页快照延后两帧再录：点击帧已经排满目标页的组合/布局/首帧绘制。
                val homeFreezeArmed = remember { mutableStateOf(false) }
                LaunchedEffect(homeFreezeSession.value) {
                    if (homeFreezeSession.value) {
                        repeat(SEAMLESS_FREEZE_DELAY_FRAMES) { withFrameNanos { } }
                        homeFreezeArmed.value = true
                    } else {
                        homeFreezeArmed.value = false
                    }
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .seamlessFreezeDraw(homeFreezeSession, homeFreezeArmed, homeFreezeHolder, paused = homeFreezePaused)
                        // 该层只包住主标签内容（AnimatedMainTabs），不包含上方栈页；baseBlur 用来模糊栈底首页，
                        // 绝不能作用到设置/用户等栈顶页面，避免整页出现无法消散的高斯遮罩。
                        .then(run {
                            val blurEntryId = pageIds.lastOrNull()
                            val mainTabsSeamlessBlurArmed = !smoothMaterial && seamlessBlurScale > .001f &&
                                blurEntryId?.let { seamless.entries[it] }?.let { it.closing || !it.settled } == true
                            if (smoothMaterial || ((topEntry != null && pages.size == 1) && !mainTabsSeamlessBlurArmed)) Modifier
                            else Modifier.graphicsLayer {
                                val radiusDp = maxOf(baseBlurDp(), seamlessBackgroundBlurDp(blurEntryId).value)
                                renderEffect = if (radiusDp > .01f) {
                                    sharedBlurEffect(radiusDp.dp.toPx())
                                } else null
                            }
                        })
                        .then(
                            if (settings.homeSidebar.enabled &&
                                homeSwipeGesture != btm.m.auraplayer.data.SidebarSwipeGesture.DISABLED &&
                                pages.isEmpty() && selected.intValue == 0 && !searchVisible && !playerOpen && !homeSidebarOpen
                            ) {
                                Modifier.pointerInput(settings.homeSidebar.enabled, homeSwipeGesture, settings.homeSidebar.widthPercent) {
                                    val slopPx = 12.dp.toPx()
                                    val drawerWidthPx = (size.width * (settings.homeSidebar.widthPercent / 100f))
                                        .coerceIn(272.dp.toPx(), 420.dp.toPx())
                                        .coerceAtLeast(1f)
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                        val startPos = down.position
                                        var horizontalConsumedByChild = false
                                        var activeDrag = false
                                        var dragSign = 0f
                                        var lastStepDx = 0f
                                        var lastProgress = 0f
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Final)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!change.pressed) break
                                                val totalDx = change.position.x - startPos.x
                                                val totalDy = change.position.y - startPos.y
                                                val stepDelta = change.position - change.previousPosition
                                                if (!activeDrag) {
                                                    if (change.isConsumed && kotlin.math.abs(stepDelta.x) > kotlin.math.abs(stepDelta.y) * 1.1f && kotlin.math.abs(stepDelta.x) > 1f) {
                                                        horizontalConsumedByChild = true
                                                    }
                                                    val matchesDirection = when (homeSwipeGesture) {
                                                        btm.m.auraplayer.data.SidebarSwipeGesture.LEFT -> totalDx <= -slopPx
                                                        btm.m.auraplayer.data.SidebarSwipeGesture.RIGHT -> totalDx >= slopPx
                                                        btm.m.auraplayer.data.SidebarSwipeGesture.BOTH -> kotlin.math.abs(totalDx) >= slopPx
                                                        btm.m.auraplayer.data.SidebarSwipeGesture.DISABLED -> false
                                                    }
                                                    if (!horizontalConsumedByChild &&
                                                        matchesDirection &&
                                                        kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.2f
                                                    ) {
                                                        activeDrag = true
                                                        dragSign = if (totalDx >= 0f) 1f else -1f
                                                    }
                                                }
                                                if (activeDrag) {
                                                    change.consume()
                                                    lastStepDx = stepDelta.x * dragSign
                                                    val effectiveDistance = (totalDx * dragSign - slopPx).coerceAtLeast(0f)
                                                    lastProgress = (effectiveDistance / drawerWidthPx).coerceIn(0f, 1f)
                                                    homeSidebarDragProgress = lastProgress
                                                }
                                            }
                                        } finally {
                                            if (activeDrag) {
                                                if (lastProgress >= 0.25f || lastStepDx >= 10f) {
                                                    homeSidebarOpen = true
                                                }
                                                homeSidebarDragProgress = null
                                            }
                                        }
                                    }
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    SeamlessFreezeLayerBinder(homeFreezeSession, homeFreezeHolder)
                    AnimatedMainTabs(activeTab, remember(navigationTabs) { navigationTabs.map { it.ordinal } },
                        verticalTransition = railChrome, transitionBlurEnabled = !smoothMaterial) { tab ->
                        val homeTab = BottomNavigationTab.HOME.ordinal
                        val cloudTab = BottomNavigationTab.CLOUD.ordinal
                        val aggregateTab = BottomNavigationTab.AGGREGATE.ordinal
                        val localTab = BottomNavigationTab.LOCAL.ordinal
                        val myTab = BottomNavigationTab.MY.ordinal
                        val guessTab = BottomNavigationTab.GUESS.ordinal
                        // 首页选定的横图风格对「收藏」「聚合」和「我的」同样生效：这些页与首页共用同一张
                        // 背景横图与模糊，视觉上才是同一套壳；本地页保持素面。
                        val sharesHomeBackdrop = tab == homeTab || tab == cloudTab || tab == aggregateTab || tab == myTab || tab == guessTab
                        val activeHomeTarget = if (!sharesHomeBackdrop) null else btm.m.auraplayer.data.homeBannerTargetFor(
                            if (settings.cloudDisabled) "local" else settings.homeContent,
                        )
                        // B 站没有独立横幅样式，继续复用「本地」页配置的横图背景；汽水/波点/酷我使用各自的首页横幅配置。
                        val activeBackdropTarget = when (activeHomeTarget) {
                            btm.m.auraplayer.data.HomeBannerTarget.BILIBILI -> btm.m.auraplayer.data.HomeBannerTarget.LOCAL
                            else -> activeHomeTarget
                        }
                        val activeBannerConfig = activeBackdropTarget?.let { settings.bannerConfig(it) }
                        val activeStyleConfig = activeBannerConfig?.let { it.styleConfig(it.style) }
                        val activeBannerStyle = activeBannerConfig?.style
                        val homeImmersiveBanner = activeBannerStyle == btm.m.auraplayer.data.LocalBannerStyle.IMMERSIVE ||
                            activeBannerStyle == btm.m.auraplayer.data.LocalBannerStyle.IMMERSIVE_GLASS
                        // 首页用户卡被彻底隐藏时，不再使用沉浸式无上边距布局与横幅背景，让排序分区顺位顶到正常标题栏下方。
                        val hidesHomeUserCard = activeHomeTarget != null && settings.hidesHomeUserCard(activeHomeTarget)
                        // 沉浸式布局（隐藏大标题、内容顶到状态栏）只在首页生效；
                        // 收藏页/我的页只共享背景层，标题与内边距保持常规。
                        val immersiveHomeBanner = tab == homeTab && homeImmersiveBanner && !hidesHomeUserCard
                        val coloredHomeBg = homeImmersiveBanner && !(tab == homeTab && hidesHomeUserCard) && activeStyleConfig != null &&
                            activeStyleConfig.backgroundStyle != btm.m.auraplayer.data.HomeBackgroundStyle.DEFAULT
                        val homeBannerTheme = if (coloredHomeBg && activeBannerConfig != null) {
                            rememberHomeBannerTheme(activeBannerConfig.imagePath)
                        } else {
                            null
                        }
                        // iOS 分组背景：浅色 #F2F2F7，深色 #1C1C1E。
                        val iosGroupedBackground = if (MiuixTheme.colorScheme.surface.luminance() < 0.5f) {
                            Color(0xFF1C1C1E)
                        } else {
                            Color(0xFFF2F2F7)
                        }
                        val localToolbarBottomPadding = settings.navigationOffsetDp.coerceAtLeast(0).dp +
                            PlayerNavigationGeometry.barHeight +
                            PlayerNavigationGeometry.bottomSpacing +
                            12.dp +
                            if (model.current != null) {
                                PlayerNavigationGeometry.miniHeight + PlayerNavigationGeometry.miniGap
                            } else {
                                0.dp
                            }
                        val settingsSeamlessTrigger = rememberSeamlessTrigger(
                            cornerRadius = 23.dp,
                            enabled = !railChrome && !isLandscapeMode,
                        )
                        // 首页、收藏、心动、我的都带设置入口；本地页保留自己的菜单。
                        val showTabSettings = !railChrome && (
                            tab == homeTab || tab == cloudTab || tab == aggregateTab || tab == myTab || tab == guessTab ||
                                BottomNavigationTab.HOME !in navigationTabs
                            )
                        val showSidebarButton = !railChrome && tab == homeTab &&
                            settings.homeSidebar.enabled && settings.homeSidebar.showHeaderButton
                        AppPage(
                            title = if (immersiveHomeBanner) "" else if (tab == homeTab) "AliveSmusic"
                                else BottomNavigationTab.entries.firstOrNull { it.ordinal == tab }?.let(::bottomNavigationTabLabel).orEmpty(),
                            navigationIcon = if (showSidebarButton) {
                                {
                                    GlassToolbarIconButton(SidebarMenuIcon, tr("listening_archive", "听歌档案")) {
                                        homeSidebarOpen = true
                                    }
                                }
                            } else null,
                            showLargeTitle = !immersiveHomeBanner,
                            titleMode = settings.navigationTitleMode,
                            // 标题隐藏时各导航页统一保留一行按钮高度，内容上方留空与首页一致。
                            topBarControls = showSidebarButton || showTabSettings || tab == localTab,
                            // 顶栏染色只服务于首页的沉浸式横幅，收藏/我的沿用常规配色。
                            topBarTint = if (tab == homeTab) homeBannerTheme?.topBarTint else null,
                            useLegacyTopBarBackdrop = false,
                            rasterizeBackdropContent = tab == BottomNavigationTab.HOME.ordinal && usesMochiGlass(),
                            bleedRailContent = railChrome && tab == BottomNavigationTab.HOME.ordinal,
                            pageBackground = if (coloredHomeBg && homeBannerTheme != null && activeBannerConfig != null && activeStyleConfig != null) {
                                {
                                    HomeBannerPageBackground(
                                        bannerUri = activeBannerConfig.imagePath,
                                        styleConfig = activeStyleConfig,
                                        theme = homeBannerTheme,
                                        modifier = Modifier.matchParentSize(),
                                    )
                                }
                            } else if (sharesHomeBackdrop || settings.pageBackgroundMode != btm.m.auraplayer.data.PageBackgroundMode.DEFAULT) {
                                // 没配横图时的默认底：iOS 分组列表灰；设置-主题与颜色里可改为自定义色或当前播放封面取色/模糊。
                                {
                                    PageBackgroundLayer(
                                        mode = settings.pageBackgroundMode,
                                        customColor = settings.pageBackgroundColor,
                                        coverArtwork = model.current?.artwork.orEmpty(),
                                        previewCustomColor = model.settings.previewPageBackgroundColor,
                                        modifier = Modifier.matchParentSize(),
                                    )
                                }
                            } else {
                                null
                            },
                            actions = {
                                if (showTabSettings) {
                                    GlassToolbarIconButton(
                                        icon = MiuixIcons.Symbol.Settings.toImageVector(),
                                        description = tr("settings", "设置"),
                                        modifier = settingsSeamlessTrigger?.modifier ?: Modifier,
                                        onClick = { settingsSeamlessTrigger.runClick { open("settings") } },
                                    )
                                }
                                if (tab == localTab) SongsToolbarMenu(model) {
                                    localSelectionMode = true
                                    localSelectedKeys = emptySet()
                                }
                            },
                            floatingToolbarPosition = ToolbarPosition.BottomCenter,
                            floatingToolbar = {
                                if (tab == localTab) {
                                    val localSongs = model.sortedSongs
                                    val selectedLocalSongs = remember(localSongs, localSelectedKeys) {
                                        if (localSelectedKeys.isEmpty()) emptyList()
                                        else localSongs.filter { it.key in localSelectedKeys }
                                    }
                                    SongMultiSelectFloatingToolbar(
                                        visible = localSelectionMode,
                                        hasTracks = localSongs.isNotEmpty(),
                                        selectedCount = selectedLocalSongs.size,
                                        showDownload = false,
                                        downloadEnabled = false,
                                        showDelete = true,
                                        deleteAsHide = true,
                                        busy = false,
                                        bottomPadding = localToolbarBottomPadding,
                                        onSelectAll = {
                                            val allKeys = localSongs.mapTo(linkedSetOf()) { it.key }
                                            val allSelected = allKeys.isNotEmpty() && allKeys.all { it in localSelectedKeys }
                                            localSelectedKeys = if (allSelected) emptySet() else allKeys
                                        },
                                        onDownload = {},
                                        onDelete = { localConfirmDelete = true },
                                        onAddToQueue = {
                                            if (model.enqueueAll(selectedLocalSongs)) {
                                                Toast.makeText(
                                                    context,
                                                    tr("added_to_queue_count", "已添加 %d 首歌曲到播放队列").format(selectedLocalSongs.size),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                                localSelectionMode = false
                                                localSelectedKeys = emptySet()
                                            }
                                        },
                                        onAddToPlaylist = {
                                            localPlaylistSheetMounted = true
                                            localPlaylistSheetOpen = true
                                        },
                                        onUpload = if (model.showLocalCloudUpload) ({
                                            if (model.uploadLocalSongsToNetease(selectedLocalSongs)) {
                                                localSelectionMode = false
                                                localSelectedKeys = emptySet()
                                            }
                                        }) else null,
                                        uploadEnabled = selectedLocalSongs.isNotEmpty() && model.neteaseCloudUploadProgress == null,
                                        onClose = {
                                            localSelectionMode = false
                                            localSelectedKeys = emptySet()
                                        },
                                    )
                                }
                            },
                        ) { padding, _ ->
                            val chromeSpace = when {
                                railChrome -> 0
                                model.current != null -> 184
                                else -> 112
                            }
                            val contentPadding = auraDetailContentPadding(padding, chromeSpace + settings.navigationOffsetDp.coerceAtLeast(0))
                            // 首页各横幅样式统一使用全宽列表容器，由各分区自己的 itemHorizontalPadding / rowContentPadding
                            // 控制左右内距，避免沉浸玻璃与玻璃海报及其他样式里外双重边距不一致；
                            // 非沉浸样式仍沿用原来的顶部内距，不能因为统一左右边界把首页整体上移。
                            val homeContentPadding = if (immersiveHomeBanner) {
                                PaddingValues(bottom = contentPadding.calculateBottomPadding())
                            } else {
                                PaddingValues(
                                    top = contentPadding.calculateTopPadding(),
                                    bottom = contentPadding.calculateBottomPadding(),
                                )
                            }
                            // 首页内容整体上提一点，搜索框与卡片不要压着状态栏。
                            val immersiveTop = if (immersiveHomeBanner) {
                                (padding.calculateTopPadding() - 20.dp).coerceAtLeast(0.dp)
                            } else {
                                0.dp
                            }
                            when (tab) {
                                homeTab -> when (homeContent) {
                                    "netease" -> CloudHomePage(
                                        model = model,
                                        padding = homeContentPadding,
                                        login = { open("login") },
                                        onRecommended = { open("cloud_recommended") },
                                        onCharts = { open("cloud_charts") },
                                        immersiveTopPadding = immersiveTop,
                                        onReport = { open("cloud_report") },
                                    )
                                    "qq" -> QqHomePage(model, homeContentPadding, { open("qq_login") }, immersiveTop) {
                                        open("qq_charts")
                                    }
                                    "kugou" -> KugouHomePage(
                                        model = model,
                                        padding = homeContentPadding,
                                        login = { open("kugou_login") },
                                        immersiveTopPadding = immersiveTop,
                                        onCharts = { open("kugou_charts") },
                                    )
                                    "bilibili" -> BilibiliHomePage(
                                        model = model,
                                        padding = homeContentPadding,
                                        login = { open("bilibili_login") },
                                        immersiveTopPadding = immersiveTop,
                                    )
                                    "soda", "bodian", "kuwo" -> ExtraHomePage(
                                        model = model,
                                        provider = homeContent,
                                        padding = homeContentPadding,
                                        login = { open("${homeContent}_login") },
                                        immersiveTopPadding = immersiveTop,
                                    )
                                    else -> HomePage(
                                        model = model,
                                        library = checkNotNull(homeLibrary).value,
                                        padding = homeContentPadding,
                                        requestPermission = requestPermission,
                                        immersiveTopPadding = immersiveTop,
                                    )
                                }
                                cloudTab -> CloudHubPage(
                                    model = model,
                                    padding = contentPadding,
                                    login = { open("login") },
                                    loginQq = { open("qq_login") },
                                    openFollows = { open("cloud_follows") },
                                    openReport = { open("cloud_report") },
                                    openPurchased = { open("cloud_purchased") },
                                    openQqPurchased = { open("qq_purchased") },
                                    openQqCharts = { open("qq_charts") },
                                    loginKugou = { open("kugou_login") },
                                    openKugouPurchased = { open("kugou_purchased") },
                                    openKugouCharts = { open("kugou_charts") },
                                    openLyricBookmarks = { open("lyric_bookmarks") },
                                    openPage = open,
                                    favoritesOnly = true,
                                )
                                aggregateTab -> AggregatePage(
                                    model = model,
                                    padding = contentPadding,
                                    openPage = open,
                                )
                                localTab -> SongsPage(
                                    model = model,
                                    padding = contentPadding,
                                    requestPermission = requestPermission,
                                    selectionMode = localSelectionMode,
                                    selectedKeys = localSelectedKeys,
                                    onEnterSelection = { song ->
                                        localSelectionMode = true
                                        localSelectedKeys = localSelectedKeys + song.key
                                    },
                                    onToggleSelect = { song ->
                                        localSelectedKeys = if (song.key in localSelectedKeys) {
                                            localSelectedKeys - song.key
                                        } else {
                                            localSelectedKeys + song.key
                                        }
                                    },
                                ) { secondary ->
                                    open(
                                        when (secondary) {
                                            0 -> "albums"
                                            1 -> "artists"
                                            2 -> "localPlaylists"
                                            else -> "lyric_bookmarks"
                                        },
                                    )
                                }
                                myTab -> MyPage(model, contentPadding, open)
                                else -> HeartbeatPage(model, contentPadding, open)
                            }
                        }
                    }
                }
                pages.forEachIndexed { index, stackPage ->
                    val pageId = pageIds.getOrNull(index)
                    if (pageId == null) return@forEachIndexed
                    key(pageId) {
                        // 不 remember：主题里关闭一镜展开时会清空 entries，当前已打开的页面
                        // 也要立刻按无 entry 处理，返回时才能走经典滑动+淡出退出动画。
                        val entry = seamless.entries[pageId]
                        val isTop = index == pages.lastIndex
                        val pageClosing = closingStates.any { it.pageId == pageId }
                        val revealing = isTop || closingIndex == index + 1
                        val abovePageId = pageIds.getOrNull(index + 1)
                        val aboveLayerEntry = abovePageId?.let { seamless.entries[it] }
                        val coveredByAbove = !revealing && index < pages.lastIndex
                        val coveredDynamic = coveredByAbove && (aboveLayerEntry != null || backState.isSwiping)
                        val nestedSwipe = coveredByAbove && aboveLayerEntry == null &&
                            topEntry == null && backState.isSwiping
                        val coveredBlur by animateFloatAsState(when {
                            smoothMaterial -> 0f
                            revealing -> 0f
                            coveredDynamic -> 0f
                            else -> 8f
                        }, animationSpec = if (coveredDynamic) snap() else AuraMotion.scaledTween(252, easing = FastOutSlowInEasing))
                        val visible = remember { MutableTransitionState(false).apply { targetState = true } }
                        // 一镜展开页的生命周期完全由 SeamlessPageFrame/entry 驱动：关闭时保持组合，
                        // 等 entry 收缩到 0 后再从 pages 移除。不能再把 AnimatedVisibility 置 false，
                        // 否则并行接管让旧页瞬间不再 isTop 时会提前卸载内容层，表现为闪屏/抽搐。
                        if (entry == null && isTop && pageClosing) visible.targetState = false
                        val seamlessLyricEntry = stackPage == "lyricShare" && lyricShareTransition.active
                        AnimatedVisibility(visibleState = visible,
                            enter = if (entry != null || seamlessLyricEntry) EnterTransition.None else slideInHorizontally(AuraMotion.scaledTween(252, easing = FastOutSlowInEasing)) { it / 7 } + fadeIn(AuraMotion.scaledTween(189)),
                            exit = if (entry != null) ExitTransition.None else slideOutHorizontally(AuraMotion.scaledTween(240, easing = FastOutSlowInEasing)) { exitDirection * it / 5 } + fadeOut(AuraMotion.scaledTween(180)),
                            modifier = Modifier.fillMaxSize()) {
                            val transitionBlur by transition.animateFloat(transitionSpec = { AuraMotion.scaledTween(207, easing = FastOutSlowInEasing) }) { state ->
                                if (smoothMaterial || entry != null || seamlessLyricEntry || state == EnterExitState.Visible) 0f else 8f
                            }
                            // 非一镜展开的普通压栈页：补一层卡片式连续圆角 + 背景 1.8% 缩放（0.97/247），
                            // 只叠加在原滑动淡入淡出之上；一镜展开页 / 无缝歌词分享页完全不受影响。
                            val sharedCardMotion = entry == null && !seamlessLyricEntry
                            val sharedCardProgress = transition.animateFloat(
                                transitionSpec = { spring(dampingRatio = .97f, stiffness = 247f) },
                            ) { state -> if (state == EnterExitState.Visible) 1f else 0f }
                            val pageTransitionBlur = coveredBlur + transitionBlur
                            Box(Modifier.fillMaxSize()
                                .then(if (sharedCardMotion) Modifier.graphicsLayer {
                                    val p = sharedCardProgress.value.coerceIn(0f, 1f)
                                    val cardScale = .982f + .018f * p
                                    scaleX = cardScale
                                    scaleY = cardScale
                                    shape = RoundedCornerShape((26f * (1f - p)).dp)
                                    clip = p < .995f
                                    shadowElevation = 22f * density * (1f - p)
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin.Center
                                } else Modifier)
                                .then(run {
                                    val bgBlurArmed = !smoothMaterial && seamlessBlurScale > .001f &&
                                        aboveLayerEntry != null && (aboveLayerEntry.closing || !aboveLayerEntry.settled)
                                    if (smoothMaterial || (entry != null && !bgBlurArmed)) Modifier
                                    else Modifier.graphicsLayer {
                                        val baseRadius = if (coveredByAbove && aboveLayerEntry != null) {
                                            // 任意深度的下层页面都由其正上方 entry 的 bgBlur（与迷你播放器同源、
                                            // 受滑杆控制）统一负责，不再假设只有 lastIndex-1 会被一镜页覆盖，
                                            // 也不再额外叠加固定 8dp 造成多层模糊不一致。
                                            0f
                                        } else if (nestedSwipe) {
                                            12f - 8f * (backState.gestureProgress / settings.maxBackProgress).coerceIn(0f, 1f)
                                        } else {
                                            pageTransitionBlur
                                        }
                                        // 一镜展开期间只保留一个模糊来源：下层页由 seamlessBackgroundBlurDp
                                        // 单独负责，不再叠 baseRadius，避免同一层出现两级模糊叠加。
                                        val radiusDp = if (bgBlurArmed) seamlessBackgroundBlurDp(abovePageId).value else baseRadius
                                        renderEffect = if (radiusDp > .01f) {
                                            sharedBlurEffect(radiusDp.dp.toPx())
                                        } else null
                                    }
                                })
                                .then(
                                if (isTop && entry == null && momentumOwner == (index to stackPage)) Modifier.momentumBackTransform(backState) else Modifier)) {
                                SeamlessPageFrame(
                                    entry,
                                    heroTransition = stackPage.substringBefore(':') == "collection",
                                    speed = settings.seamlessSpeed,
                                    dim = settings.seamlessDim,
                                    tilt = settings.seamlessTilt,
                                    freezeWhenCovered = index < pages.lastIndex && topEntry != null,
                                    drawBackdrop = isTop,
                                    backdropCoverage = seamlessBackdropProgress,
                                ) {
                                    DetailPage(
                                        stackPage, model, if (isTop) dismissPage else ({}), open,
                                        isActive = isTop && !pageClosing,
                                        onEnterOobe = onEnterOobe,
                                        reportSeed = listeningReportSeed,
                                        onReportSeed = { listeningReportSeed = it },
                                    )
                                }
                            }
                        }
                    }
                }
                }
                }
                if (!railChrome) CollectionLocateOverlay(
                    controller = collectionLocateController,
                    navigationStyle = settings.navigation,
                    navigationOffset = settings.navigationOffsetDp.dp,
                    backdrop = backdrop,
                    miuixBackdrop = navigationBackdrop,
                    modifier = Modifier.align(Alignment.BottomEnd),
                )
                if (!railChrome) AuraBottomBar(selected, model, backdrop, Modifier.align(Alignment.BottomCenter).graphicsLayer {
                    val playerHide = ((playerExpansion - 0.08f) / 0.42f).coerceIn(0f, 1f)
                    val covered = playerHide >= 1f && searchProgress <= .001f && bannerOverviewProgress <= .001f && homeSidebarProgress <= .001f
                    alpha = if (covered) 0f else (1f - playerHide) * (1f - bannerOverviewProgress * 0.45f) * (1f - homeSidebarProgress * 0.25f)
                    val fullScreenBlurDp = (12f + settings.homeSidebar.fullScreenBlurOffset * 0.18f).coerceIn(0f, 28f)
                    val sidebarBlur = if (settings.homeSidebar.backdropBlur) homeSidebarProgress * fullScreenBlurDp else 0f
                    val radius = if (smoothMaterial) 0f else (searchProgress * searchBlurDp + bannerOverviewProgress * 18f + sidebarBlur).dp.toPx()
                    renderEffect = if (!covered && radius > .01f) cachedBlurEffect(blurEffectCache, radius) else null
                }.drawWithContent {
                    if (playerExpansion < 0.50f || searchProgress > .001f || bannerOverviewProgress > .001f || homeSidebarProgress > .001f) drawContent()
                },
                    searchVisible, { searchProgress }, secondaryProgress,
                    {
                        if (searchAnchor.width > 0f && searchReturnDepth == null && !closing) {
                            searchStateHolder.removeState("homeSearch")
                            searchRestored = false
                            model.onSearchOpened()
                            searchVisible = true
                            searchOpen = true
                        }
                    },
                    { if (!searchVisible && materialChromeExit.value < .01f) searchAnchor = it },
                    searchExitProgress = { materialChromeExit.value }, miuixBackdrop = navigationBackdrop,
                    tabs = navigationTabs, onSelectTab = selectRailTab)
                // 迷你播放器展开/收起时按展开进度对底层页面与底栏压暗，与一镜展开共用
                // seamlessBackdropDimAlpha：0%=关闭，前 18% 进度内平滑淡入/淡出。
                val miniPlayerDim = settings.seamlessDim
                Box(
                    Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val alpha = seamlessBackdropDimAlpha(playerExpansion, miniPlayerDim)
                            if (alpha > .002f) drawRect(color = Color.Black.copy(alpha = alpha))
                        },
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val radius = if (smoothMaterial) 0f else (bannerOverviewProgress * 18f).dp.toPx()
                            renderEffect = if (radius > .01f) cachedBlurEffect(blurEffectCache, radius) else null
                            alpha = 1f - bannerOverviewProgress * 0.35f
                        },
                ) {
                    btm.m.auraplayer.ui.player.PlayerHost(model, backdrop, miniVisible = !searchVisible,
                        navigationBackdrop = navigationBackdrop,
                        secondaryProgress = secondaryProgress,
                        chromeExitProgress = { materialChromeExit.value },
                        restoreLyricsRequest = restoreLyricsRequest,
                        onExpansionProgress = { playerExpansion = it },
                        open = playerOpen, onOpenChange = { playerOpen = it }, openPage = openFromPlayer,
                        miniSurfaceVisible = !railChrome,
                        railStartRect = railMiniRect,
                        railMorph = railChrome,
                        // 播放器全屏铺满，不给左侧导航留位；导航在展开过程中淡出。
                        railInset = 0.dp)
                }

                // 展开时导航在前 20% 内淡到全透明，但仍留在组合树里，等动画结束再移除：
                // 否则会在展开中途触发布局重组，掉一帧看起来就像"跳一下才全屏"。
                if (railChrome && railPlayerHostVisible.value) {
                    // 挂载/从播放器回来时整列从左侧轻轻滑入：只动导航自己，列表保持原位，
                    // 避免为了"让位"去改内容内边距，那会让整页每帧重新布局、反而掉帧。
                    val railEnter = remember { Animatable(0f) }
                    LaunchedEffect(Unit) {
                        railEnter.animateTo(1f, spring(dampingRatio = .86f, stiffness = 380f, visibilityThreshold = .001f))
                    }
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .fillMaxHeight()
                            .zIndex(10f)
                            .graphicsLayer {
                                // 播放器从迷你胶囊长到全屏，导航在展开前 20% 内淡出，避免压在播放器上面。
                                val presence = railEnter.value
                                alpha = (1f - (playerExpansion / .2f).coerceIn(0f, 1f)) * presence
                                translationX = -14.dp.toPx() * (1f - presence)
                            }
                    ) {
                        LeftNavRail(
                            model = model,
                            song = railSong,
                            selected = selected.intValue,
                            tabs = navigationTabs,
                            onSelectTab = selectRailTab,
                            navigationStyle = settings.navigation,
                            backdrop = backdrop,
                            navigationBackdrop = navigationBackdrop,
                            playerExpansion = { playerExpansion },
                            onMiniAnchor = { railMiniRect = it },
                            onOpenPlayer = { playerOpen = true },
                            onSearch = {
                                if (searchAnchor.width > 0f && searchReturnDepth == null && !closing) {
                                    searchStateHolder.removeState("homeSearch")
                                    searchRestored = false
                                    model.onSearchOpened()
                                    searchVisible = true
                                    searchOpen = true
                                }
                            },
                            onSearchAnchor = { if (!searchVisible && materialChromeExit.value < .01f) searchAnchor = it },
                            sidebarEnabled = settings.homeSidebar.enabled,
                            onOpenSidebar = {
                                playerOpen = false
                                homeSidebarOpen = true
                            },
                            onOpenSettings = {
                                playerOpen = false
                                open("settings")
                            },
                            fit = railFitPlan,
                        )
                    }
                }
                HomeListeningSidebarOverlay(
                    model = model,
                    open = homeSidebarOpen && settings.homeSidebar.enabled,
                    dragProgress = if (settings.homeSidebar.enabled) ({ homeSidebarDragProgress }) else null,
                    miuixBackdrop = navigationBackdrop,
                    backdrop = backdrop,
                    onDismiss = { homeSidebarOpen = false },
                    onOpenSettings = { open("home_sidebar_settings") },
                    onProgress = { homeSidebarProgress = it },
                    rightAligned = railChrome,
                )
                if (searchPageBackdrop != null) {
                    val searchMaterial = searchConfig.material
                    val explicitLiquid = searchMaterial == SearchMaterial.LIQUID_GLASS
                    val searchNavigationStyle = if (explicitLiquid) NavigationStyle.LIQUID_GLASS.preferenceValue else settings.navigation
                    CompositionLocalProvider(
                        LocalToolbarBackdrop provides searchPageBackdrop,
                        LocalAdvancedMaterialEnabled provides (LocalAdvancedMaterialEnabled.current && searchMaterial != SearchMaterial.SOLID &&
                            (searchMaterial.glassMaterial ?: settings.appGlassMaterial) != btm.m.auraplayer.data.AppGlassMaterial.SOLID),
                        LocalAppGlassMaterial provides (searchMaterial.glassMaterial ?: settings.appGlassMaterial),
                        LocalLiquidGlassVersion provides LiquidGlassVersion.V26,
                        LocalAppUiStyle provides if (explicitLiquid) AppUiStyle.HYPER else LocalAppUiStyle.current,
                    ) {
                        val allowedScopes = searchConfig.effectiveSources(settings.cloudDisabled)
                        val showScopeTabs = model.cloudEnabled && allowedScopes.size > 1
                        val emptyHint = when {
                            !model.cloudEnabled || allowedScopes == setOf(btm.m.auraplayer.data.SearchContentScope.LOCAL) ->
                                tr("search_start_local_only", "搜索本地歌曲、艺术家或专辑")
                            allowedScopes == setOf(btm.m.auraplayer.data.SearchContentScope.CLOUD) ->
                                tr("search_start_cloud_only", "搜索云端歌曲、艺术家或专辑")
                            else -> tr("category_search_start", "搜索本地与酷狗歌曲、歌手或专辑")
                        }
                        val hits = model.searchHits
                        val hasMore = model.searchHasMore
                        val moreLabel = tr("load_more", "加载更多")
                        val results = remember(hits, hasMore, settings, backdrop, I18n.language) {
                            hits.map { hit ->
                                val songForMenu = hit.song?.takeIf {
                                    searchConfig.showResultMore &&
                                        hit.kind != btm.m.auraplayer.data.SearchCategory.ALBUM &&
                                        hit.kind != btm.m.auraplayer.data.SearchCategory.ARTIST
                                }
                                HomeSearchResult(
                                    key = hit.key,
                                    title = hit.title,
                                    description = hit.subtitle,
                                    scopes = searchCategoryLabel(hit.kind),
                                    artwork = hit.artwork,
                                    showVipBadge = hit.song?.shouldShowVipBadge(settings) == true,
                                    requiresService = false,
                                    onMore = songForMenu?.let { song ->
                                        {
                                            songActions = SongActionRequest(song, backdrop)
                                            songActionsOpen = true
                                        }
                                    },
                                    onClick = {
                                        model.openSearchHit(hit)
                                        val closeAfterPlayback = searchConfig.closeOnPlay && hit.kind in listOf(
                                            btm.m.auraplayer.data.SearchCategory.SONG,
                                            btm.m.auraplayer.data.SearchCategory.LYRICS,
                                            btm.m.auraplayer.data.SearchCategory.VOICE,
                                        )
                                        if (closeAfterPlayback) searchOpen = false
                                    },
                                )
                            }.let { items ->
                                if (hasMore) items + HomeSearchResult("more", moreLabel, "", "", requiresService = false, onClick = model::loadMoreSearch)
                                else items
                            }
                        }
                        searchStateHolder.SaveableStateProvider("homeSearch") {
                            HomeSearchOverlay(searchOpen, navigationStyle = searchNavigationStyle, anchorInWindow = searchAnchor,
                                config = searchConfig,
                                interactionEnabled = searchReturnDepth == null,
                                query = model.searchQuery, onQueryChange = { value ->
                                    model.search(value)
                                    if (settings.kugouOnly || settings.cloudSearchSource == "kugou") {
                                        model.updateKugouSuggestions(value)
                                    }
                                }, results = results, searching = model.searching,
                                listResetKey = listOf(model.searchQuery, model.searchCloud, model.searchCategory, settings.cloudSearchSource),
                                showScopeTabs = showScopeTabs,
                                showCategoryTabs = searchConfig.showCategoryTabs,
                                autoFocus = searchConfig.autoFocusKeyboard && !searchRestored,
                                emptyHint = emptyHint,
                                searchHistory = if (searchConfig.historyEnabled) model.searchHistory else emptyList(),
                                onSubmitQuery = { model.recordSearchHistory() },
                                onSelectHistory = { term -> model.search(term); model.recordSearchHistory(term) },
                                suggestions = if (settings.kugouOnly || settings.cloudSearchSource == "kugou") model.kugouSuggestions else emptyList(),
                                onSelectSuggestion = { term ->
                                    model.search(term)
                                    model.recordSearchHistory(term)
                                },
                                onRemoveHistory = model::removeSearchHistoryItem,
                                onClearHistory = model::clearSearchHistory,
                                filterContent = { SearchFilters(model, searchNavigationStyle, enabled = searchOpen, forceInline = railChrome) },
                                enabled = true,
                                onDismiss = { searchOpen = false },
                                onClosed = {
                                    if (!searchOpen) {
                                        searchVisible = false
                                        searchProgress = 0f
                                    }
                                },
                                onProgress = { searchProgress = it },
                                railInset = if (railChrome) railWidth + 12.dp else 0.dp,
                            )
                        }
                    }
                }
                bannerOverviewRequest?.let { request ->
                    BannerOverviewOverlay(
                        request = request,
                        onProgress = { bannerOverviewProgress = it },
                        onClosed = {
                            bannerOverviewRequest = null
                            bannerOverviewProgress = 0f
                        },
                    )
                }
                PresetChangeGuard(model.app.effects)
                UpdateAvailableDialog(
                    show = pendingUpdate != null,
                    currentVersion = BuildConfig.VERSION_NAME,
                    latestVersion = pendingUpdate?.versionName.orEmpty(),
                    onDismiss = {
                        pendingUpdate = null
                        AppUpdateManager.startupUpdatePending = null
                    },
                    onViewUpdate = {
                        pendingUpdate = null
                        AppUpdateManager.startupUpdatePending = null
                        open("software_update")
                    },
                )
                WindowDialog(model.error != null, title = tr("notice", "提示"), summary = model.error, onDismissRequest = model::dismissError) {
                    GlassDialogButton(model::dismissError, Modifier.fillMaxWidth()) { Text(tr("ok", "确定")) }
                }
                songActions?.let { request -> key(request.song.key) {
                    CompositionLocalProvider(LocalDialogBackdrop provides (request.backdrop ?: backdrop)) {
                        SongActionsSheet(model, request, songActionsOpen, dismiss = { songActionsOpen = false },
                            onDismissFinished = { if (!songActionsOpen) songActions = null },
                            openPage = open)
                    }
                } }
                val activeLocalSelectedSongs = remember(model.sortedSongs, localSelectedKeys) {
                    model.sortedSongs.filter { it.key in localSelectedKeys }
                }
                BatchDeleteConfirmDialog(
                    show = localConfirmDelete && activeLocalSelectedSongs.isNotEmpty(),
                    title = tr("batch_block_songs_title", "屏蔽选中的 %d 首歌曲？").format(activeLocalSelectedSongs.size),
                    summary = tr(
                        "batch_block_songs_summary",
                        "屏蔽后这些歌曲将不会在本地音乐库中显示，你可以在“设置 - 音频 - 扫描 - 已屏蔽的歌曲”中随时取消屏蔽。",
                    ),
                    confirmLabel = tr("block_song_confirm_action", "屏蔽"),
                    onDismiss = { localConfirmDelete = false },
                    onConfirm = {
                        model.blockSongs(activeLocalSelectedSongs)
                        localConfirmDelete = false
                        localSelectionMode = false
                        localSelectedKeys = emptySet()
                    },
                )
                if (localPlaylistSheetMounted) {
                    CompositionLocalProvider(LocalDialogBackdrop provides backdrop) {
                        BatchPlaylistPickerSheet(
                            model = model,
                            songs = activeLocalSelectedSongs,
                            show = localPlaylistSheetOpen,
                            backdrop = backdrop,
                            dismiss = { localPlaylistSheetOpen = false },
                            onDismissFinished = { if (!localPlaylistSheetOpen) localPlaylistSheetMounted = false },
                            onCompleted = {
                                localSelectionMode = false
                                localSelectedKeys = emptySet()
                            },
                        )
                    }
                }
                }
                IosUsbVolumeHud(
                    effects = model.app.effects,
                    backdrop = usbHudBackdrop,
                    navigationStylePreference = settings.navigation,
                    onMountedChange = { usbHudMounted = it },
                )
                val activeThemePrimaryArgb = MiuixTheme.colorScheme.primary.toArgb()
                LaunchedEffect(activeThemePrimaryArgb) {
                    model.app.cutoutRingController.updateThemePrimaryColor(activeThemePrimaryArgb)
                    model.app.floatingLyricsController.updateThemePrimaryColor(activeThemePrimaryArgb)
                    model.app.hyperIslandLyricsController.updateThemePrimaryColor(activeThemePrimaryArgb)
                }
                // 播放进度只在协程内用 snapshotFlow 观察，避免进度每秒变化时让整个 AuraRoot 重组；
                // 这是冷启动流畅、页面越用越多后逐渐卡顿的主要来源之一。
                LaunchedEffect(model) {
                    snapshotFlow {
                        val song = model.current
                        PlaybackFallbackSnapshot(
                            song = song,
                            positionMs = model.position,
                            durationMs = model.duration,
                            isPlaying = model.playing,
                            playbackSpeed = model.playbackSpeed,
                        )
                    }.collect { snapshot ->
                        val song = snapshot.song
                        val lyricsSnapshot = if (song == null) null else FloatingLyricsPlaybackSnapshot(
                            song = song,
                            positionMs = snapshot.positionMs,
                            durationMs = snapshot.durationMs,
                            isPlaying = snapshot.isPlaying,
                            playbackSpeed = snapshot.playbackSpeed,
                        )
                        model.app.cutoutRingController.updateUiPlaybackFallback(
                            if (song == null) null else CutoutRingPlaybackSnapshot(
                                positionMs = snapshot.positionMs,
                                durationMs = snapshot.durationMs,
                                isPlaying = snapshot.isPlaying,
                                playbackSpeed = snapshot.playbackSpeed,
                                artworkUri = song.artwork,
                            ),
                        )
                        model.app.floatingLyricsController.updateUiPlaybackFallback(lyricsSnapshot)
                        model.app.hyperIslandLyricsController.updateUiPlaybackFallback(lyricsSnapshot)
                    }
                }
                InAppCutoutRingOverlay()
                PhotoMorphOverlayHost(state = photoMorphState)
            }
        }
        }
    }
}

private data class PlaybackFallbackSnapshot(
    val song: btm.m.auraplayer.data.Song?,
    val positionMs: Long,
    val durationMs: Long,
    val isPlaying: Boolean,
    val playbackSpeed: Float,
)

@Composable
private fun AnimatedMainTabs(
    tab: Int,
    displayOrder: List<Int> = emptyList(),
    verticalTransition: Boolean = false,
    transitionBlurEnabled: Boolean = true,
    startInsetOverride: Dp? = null,
    content: @Composable (Int) -> Unit,
) {
    val saveableTabs = rememberSaveableStateHolder()
    val mochi = usesMochiGlass()
    val blurEffectCache = remember { SparseArray<BlurEffect>(16) }
    AnimatedContent(
        targetState = tab,
        transitionSpec = {
            // 方向要按底栏的视觉顺序算，否则排序后会出现「往反方向滑」。
            val from = displayOrder.indexOf(initialState).takeIf { it >= 0 } ?: initialState
            val to = displayOrder.indexOf(targetState).takeIf { it >= 0 } ?: targetState
            val direction = if (to >= from) 1 else -1
            // 出画距离从 1/3 收到 1/5、时长 240ms：原来出画太快，观感像掉帧。
            // 缩放会把页面缩到容器里，两侧露出底色，看起来就是白边；只保留位移+淡入淡出。
            // 回到「滑动 + 淡入淡出」的版本，并把过渡拉长、模糊加大：
            // 出画页先保持不透明，等滑走大半再淡出，配合逐帧 blur 把交叠期糊掉，残影就看不出来了。
            // 与设置页压栈完全同一套：入场 252ms 滑 1/7 + 189ms 淡入，出场 240ms 滑 1/5 + 180ms 淡出。
            val enter = if (verticalTransition) {
                slideInVertically(AuraMotion.scaledTween(252, easing = FastOutSlowInEasing)) { direction * it / 7 } +
                    fadeIn(AuraMotion.scaledTween(189, easing = FastOutSlowInEasing))
            } else {
                slideInHorizontally(AuraMotion.scaledTween(252, easing = FastOutSlowInEasing)) { direction * it / 7 } +
                    fadeIn(AuraMotion.scaledTween(189, easing = FastOutSlowInEasing))
            }
            val exit = if (verticalTransition) {
                slideOutVertically(AuraMotion.scaledTween(240, easing = FastOutSlowInEasing)) { -direction * it / 5 } +
                    fadeOut(AuraMotion.scaledTween(180, easing = FastOutSlowInEasing))
            } else {
                slideOutHorizontally(AuraMotion.scaledTween(240, easing = FastOutSlowInEasing)) { -direction * it / 5 } +
                    fadeOut(AuraMotion.scaledTween(180, easing = FastOutSlowInEasing))
            }
            (enter togetherWith exit).using(SizeTransform(clip = true))
        },
        modifier = Modifier.fillMaxSize(),
        label = "mainTabNavigation",
    ) { visibleTab ->
        val tabBlurState = transition.animateFloat(transitionSpec = { AuraMotion.scaledTween(207, easing = FastOutSlowInEasing) }) { state ->
            if (!transitionBlurEnabled || state == EnterExitState.Visible) 0f else 5f
        }
        val outgoingTab = visibleTab != tab
        saveableTabs.SaveableStateProvider(visibleTab) {
            val compositeHome = mochi && visibleTab == BottomNavigationTab.HOME.ordinal
            // Observe the animated radius in the layer so the page does not recompose each frame.
            Box(Modifier.fillMaxSize().then(if (outgoingTab) Modifier.clearAndSetSemantics {} else Modifier).graphicsLayer {
                val radius = tabBlurState.value.dp.toPx()
                // The shell and glass sample one rasterized home tab. Keep the same layer
                // while the outgoing tab is still visible during the slide and blur.
                compositingStrategy = if (compositeHome) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                clip = radius > 0f
                renderEffect = if (clip) cachedBlurEffect(blurEffectCache, radius) else null
            }) {
                AuraWideCenteredBox(Modifier.fillMaxSize(), startInsetOverride = startInsetOverride) { content(visibleTab) }
            }
        }
    }
}

@Composable
private fun DetailPage(
    route: String,
    model: AuraViewModel,
    back: () -> Unit,
    open: (String) -> Unit,
    isActive: Boolean,
    onEnterOobe: () -> Unit = {},
    reportSeed: ReportSeed? = null,
    onReportSeed: (ReportSeed) -> Unit = {},
) {
    var presetTab by rememberSaveable { mutableIntStateOf(0) }
    var floatingLyricsMaterialTab by rememberSaveable {
        mutableIntStateOf(model.app.floatingLyrics.state.value.backgroundMaterial.ordinal)
    }
    var widgetTierTab by rememberSaveable { mutableIntStateOf(3) }
    var reportTab by rememberSaveable { mutableIntStateOf(0) }
    var reportRefreshNonce by rememberSaveable { mutableIntStateOf(0) }
    var listeningStatsPosterRequest by rememberSaveable { mutableIntStateOf(0) }
    var chartsTab by rememberSaveable { mutableIntStateOf(0) }
    var qqChartsTab by rememberSaveable { mutableIntStateOf(0) }
    var purchasedTab by rememberSaveable { mutableIntStateOf(0) }
    var qqPurchasedTab by rememberSaveable { mutableIntStateOf(0) }
    var kugouChartsTab by rememberSaveable { mutableIntStateOf(0) }
    var kugouPurchasedTab by rememberSaveable { mutableIntStateOf(0) }
    val tagEditorExitGuard = LocalTagEditorExitGuard.current
    // 退出动画期间保留最后一次有效的合集数据，避免目的地在收起过程中被关闭而整页突然空白。
    val destination = rememberLastNonNull(
        route.takeIf { it.startsWith("collection:") }?.substringAfter(':')?.toLongOrNull()?.let(model::collectionDestination),
    )
    val albumInfoDestination = rememberLastNonNull(
        route.takeIf { it.substringBefore(':') in setOf("albumInfo", "artistInfo", "artistSongs", "artistAlbums", "artistSingles") }?.substringAfter(':')?.toLongOrNull()?.let(model::collectionDestination),
    )
    val page = when {
        route.startsWith("tagEditor:") -> "tagEditor"
        route.startsWith("listening_report") -> "listening_report"
        route.startsWith("llm_translation_edit:") -> "llm_translation_edit"
        route.startsWith("song_credits:") -> "song_credits"
        route.startsWith("collection:") -> "collection"
        route.startsWith("spatial_cover_preview:") -> "spatial_cover_preview"
        route.startsWith("home_order:") -> "home_order"
        route.substringBefore(':') in setOf("albumInfo", "artistInfo", "artistSongs", "artistAlbums", "artistSingles") -> route.substringBefore(':')
        else -> route
    }
    val collection = destination?.collection ?: albumInfoDestination?.collection
    val catalog = collection?.isCatalog() == true
    val app = LocalContext.current.applicationContext as AuraApplication
    val nowPlayingConfig by app.nowPlaying.state.collectAsStateWithLifecycle()
    val activeCatalogDestination = destination ?: albumInfoDestination
    val activeCatalogTracks = activeCatalogDestination?.cloud?.songs ?: collection?.songs.orEmpty()
    val catalogMotionPath = rememberCatalogMotionCoverPath(
        collection = if (page in setOf("collection", "albumInfo") && catalog && !collection.isArtist()) collection else null,
        tracks = activeCatalogTracks,
        enabled = nowPlayingConfig.albumAnimatedCover,
    )
    val catalogAlbumRecordLabel = rememberCatalogAlbumRecordLabel(
        collection = if (page in setOf("collection", "albumInfo") && catalog && !collection.isArtist()) collection else null,
        tracks = activeCatalogTracks,
        catalogArtist = activeCatalogDestination?.cloud?.catalog?.artist,
        cloudLoading = activeCatalogDestination?.cloud?.loading == true,
        enabled = nowPlayingConfig.appleMusicAlbumRecordLabel,
    )
    val artistCatalogMedia = rememberCatalogArtistMedia(
        collection = if (page in setOf("collection", "artistInfo") && catalog && collection.isArtist()) collection else null,
        needLogo = page == "collection" && nowPlayingConfig.artistWordmarkLogo,
        needArtwork = nowPlayingConfig.appleMusicArtistArtwork,
        needMotionVideo = page in setOf("collection", "artistInfo") && nowPlayingConfig.artistAnimatedCover,
    )
    val baseCollection = if (collection != null && page in setOf("collection", "artistInfo") && collection.isArtist() &&
        nowPlayingConfig.appleMusicArtistArtwork && !artistCatalogMedia.artworkUrl.isNullOrBlank()
    ) {
        collection.copy(artwork = artistCatalogMedia.artworkUrl)
    } else {
        collection
    }
    // 聚合页的歌单/专辑是本地快照：打开详情期间若从资料库移除歌曲，按 aggregate.revision 实时换回最新曲目。
    val effectiveCollection = if (page == "collection" && baseCollection != null &&
        model.isAggregateCollectionKey(baseCollection.key)
    ) {
        val aggregateRevision = model.aggregate.revision
        remember(baseCollection, aggregateRevision) { model.liveAggregateCollection(baseCollection) }
    } else {
        baseCollection
    }
    val immersiveAlbumCatalog = shouldShowImmersiveAlbumHero(
        isArtist = effectiveCollection?.isArtist() == true,
        albumAnimatedCoverEnabled = nowPlayingConfig.albumAnimatedCover,
        motionVideoPath = catalogMotionPath,
    )
    val catalogTopBarTint = if (effectiveCollection != null && (page in setOf("albumInfo", "artistInfo") || (page == "collection" && (effectiveCollection.isArtist() || immersiveAlbumCatalog)))) {
        btm.m.auraplayer.ui.player.rememberCatalogPlayerThemeTokens(
            artwork = effectiveCollection.artwork,
            config = nowPlayingConfig,
            fallbackDarkSurface = MiuixTheme.colorScheme.surface.luminance() < .5f,
            forceHeroSurface = effectiveCollection.isArtist() || immersiveAlbumCatalog,
        ).surface
    } else null
    val title = when (page) {
        "tagEditor" -> tr("tag_editor", "标签编辑器")
        "settings" -> tr("settings", "设置")
        "appearance_settings" -> tr("appearance", "外观")
        "cloud_settings" -> tr("cloud", "云端")
        "local_settings" -> tr("local", "本地")
        "aggregate_settings" -> tr("aggregate_page", "聚合页")
        "search_settings" -> tr("category_search_title", "搜索")
        "home_sidebar_settings" -> tr("home_sidebar", "首页侧边栏")
        "desktop_widget_settings" -> tr("desktop_widgets", "桌面小部件")
        "theme" -> tr("theme_color", "主题与颜色")
        "navigation_material" -> tr("nav_material_title", "材质参数调整")
        "alive_material" -> tr("alive_material_title", "Alive 材质")
        "login" -> tr("netease", "网易云音乐")
        "qq_login" -> tr("qq_music", "QQ音乐")
        "home_order" -> tr("home_section_order", "首页排序")
        "switch_user", "qq_switch_user" -> tr("switch_user", "切换账号")
        "cloud_recommended" -> tr("recommended_playlists", "推荐歌单")
        "cloud_charts", "qq_charts", "kugou_charts" -> tr("charts", "排行榜")
        "kugou_recommended" -> tr("recommended_playlists", "推荐歌单")
        "cloud_follows" -> tr("my_follows", "我的关注")
        "cloud_report" -> tr("listening_report", "听歌报告")
        "listening_stats" -> tr("listening_stats", "听歌统计")
        "listening_report" -> tr("listening_report", "听歌报告")
        "cloud_purchased", "qq_purchased", "kugou_purchased" -> tr("purchased_music", "已购")
        "kugou_login" -> tr("kugou_music", "酷狗概念版")
        "bilibili_login" -> tr("bilibili", "哔哩哔哩")
        "soda_login" -> "汽水音乐"
        "bodian_login" -> "波点音乐"
        "kuwo_login" -> "酷我音乐"
        "downloads" -> tr("downloaded_music", "已下载的音乐")
        "audio_effects" -> tr("audio_effects", "音效")
        "effect_library" -> tr("preset_library", "预设库与调音")
        "effect_custom" -> tr("custom", "自定义")
        "effect_online" -> tr("online_presets", "在线预设库")
        "audio_settings" -> tr("audio_settings", "音频")
        "blocked_songs" -> tr("blocked_songs", "已屏蔽的歌曲")
        "artist_album_settings" -> tr("artist_and_album", "艺术家与专辑")
        "llm_translation" -> tr("llm_translation", "大模型翻译")
        "llm_translation_cache" -> tr("llm_translation_cache", "翻译缓存")
        "llm_raw_output_history" -> tr("llm_raw_history_title", "历史输出")
        "llm_translation_edit" -> tr("llm_edit_lines", "编辑译文")
        "llm_auto_language_rules" -> tr("llm_auto_rules_title", "自动翻译语言规则")
        "song_credits" -> tr("production_team", "制作团队")
        "now_playing_settings" -> tr("now_playing_page", "正在播放界面")
        "lyrics_settings" -> tr("lyrics", "歌词")
        "lyric_library" -> tr("lyric_library", "歌词库")
        "floating_lyrics" -> tr("floating_lyrics_title", "悬浮歌词")
        "floating_lyrics_material" -> tr("floating_lyrics_material_title", "背景材质参数调整")
        "island_lyrics" -> tr("island_lyrics_title", "超级岛歌词")
        "spatial_cover_downloads" -> tr("spatial_model_downloads", "模型下载")
        "spatial_cover_cache" -> tr("spatial_cover_cache_title", "空间封面数据缓存")
        "cutout_ring" -> tr("cutout_ring", "挖孔光环")
        "rear_screen" -> tr("rear_screen", "背屏")
        "about" -> tr("about", "关于")
        "diagnostics" -> tr("diagnostics_center", "诊断与导出")
        "performance_monitor" -> tr("performance_monitor", "性能统计")
        "software_update" -> tr("software_update", "软件更新")
        "update_log" -> tr("update_log", "更新日志")
        "donate" -> tr("donate", "捐赠")
        "localPlaylists" -> tr("playback_lists", "播放列表")
        "lyric_bookmarks" -> tr("lyric_bookmarks", "歌词收藏夹")
        "albums" -> tr("albums", "专辑")
        "artists" -> tr("artists", "艺术家")
        "collection" -> collection?.title.orEmpty()
        "albumInfo", "artistInfo" -> collection?.title.orEmpty()
        "artistSongs" -> tr("top_songs", "热门歌曲")
        "artistAlbums" -> tr("albums", "专辑")
        "artistSingles" -> tr("singles_and_eps", "单曲与EP")
        "directory" -> model.directory?.title.orEmpty()
        else -> legalTitle(page)
    }
    if (page == "tagEditor") {
        val uri = Uri.decode(route.substringAfter(':'))
        TagEditorPage(model, model.localSong(uri), { if (!tagEditorExitGuard.intercept(route)) back() }, isActive)
        return
    }
    if (page == "lyricShare") {
        LyricShareRoute(model, back, isActive, onOpenBookmarks = { open("lyric_bookmarks") })
        return
    }
    if (page == "lyric_bookmarks") {
        LyricBookmarksPage(model = model, back = back, open = open)
        return
    }
    if (page == "lyric_library") {
        LyricLibraryPage(model = model, back = back)
        return
    }
    if (page == "spatial_cover_preview") {
        val key = route.substringAfter(':')
        SpatialCoverPreviewPage(key, back)
        return
    }
    if (page == "llm_translation_cache") {
        LlmTranslationCachePage(
            model = model,
            back = back,
            open = open,
            isActive = isActive,
        )
        return
    }
    if (page == "llm_raw_output_history") {
        LlmRawOutputHistoryPage(
            model = model,
            back = back,
            isActive = isActive,
        )
        return
    }
    if (page == "llm_translation_edit") {
        val cacheKey = Uri.decode(route.substringAfter(':'))
        LlmTranslationLineEditorRoute(
            cacheKey = cacheKey,
            model = model,
            back = back,
        )
        return
    }
    val detailContext = LocalContext.current
    val playlistPage = page == "collection" && !catalog && effectiveCollection != null
    val playlistSearchSupported = playlistPage
    val playlistRevision = model.history.revision
    val playlistSortRevision = model.playlistSort.revision
    val playlistCloud = destination?.cloud
    val isNeteaseCloudDrive = playlistPage && playlistCloud?.source == NETEASE_CLOUD_DRIVE_SOURCE
    val selectCloudUploadFiles = if (isNeteaseCloudDrive) {
        rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments(), model::uploadFilesToNeteaseCloud)
    } else null
    val playlistSortOrder = if (playlistPage && effectiveCollection != null) {
        remember(effectiveCollection.key, playlistSortRevision) {
            model.playlistSortOrder(effectiveCollection.key)
        }
    } else SongSort.DEFAULT
    val localPlaylist = if (playlistPage && effectiveCollection != null) {
        remember(effectiveCollection.key, playlistRevision) {
            model.history.playlists().find { "playlist:${it.id}" == effectiveCollection.key }
        }
    } else null
    val isLocalUserPlaylist = localPlaylist != null
    val isOwnedCloudPlaylist = playlistPage && model.isOwnedNeteasePlaylist(playlistCloud)
    val isOwnedKugouPlaylist = playlistPage && playlistCloud?.source == "playlist" &&
        playlistCloud?.playlist?.let { it.provider == PROVIDER_KUGOU && model.isKugouOwnPlaylist(it) } == true
    val isOwnedQqPlaylist = playlistPage && model.isOwnedQqPlaylist(playlistCloud)
    val isAggregateCollection = playlistPage && effectiveCollection?.let { model.isAggregateCollectionKey(it.key) } == true
    val isDailyCollection = effectiveCollection?.key == "cloud:daily"
    val playlistRawTracks = remember(
        playlistPage,
        localPlaylist,
        model.songs,
        playlistCloud?.songs,
        effectiveCollection?.songs,
    ) {
        when {
            !playlistPage || effectiveCollection == null -> emptyList()
            localPlaylist != null -> {
                // 只有本地用户歌单才需要全曲库索引；云端歌单已带 songs 时不再白建一遍 associateBy。
                val byKey = model.songs.associateBy { it.key }
                localPlaylist.songKeys.mapNotNull(byKey::get).distinctBy { it.key }
            }
            playlistCloud?.songs != null -> playlistCloud.songs.distinctBy { it.key }
            else -> {
                val source = effectiveCollection.songs
                if (source.all { it.cloud }) source.distinctBy { it.key }
                else {
                    val visible = model.songs.mapTo(HashSet(model.songs.size)) { it.key }
                    source.filter { it.cloud || it.key in visible }.distinctBy { it.key }
                }
            }
        }
    }
    val playlistReverseOrderPreference = if (playlistPage && effectiveCollection != null) {
        remember(effectiveCollection.key, playlistSortRevision) {
            model.playlistReverseOrder(effectiveCollection.key)
        }
    } else false
    // 极少数既无总数又分页的接口退回正序分页时，展示层也不能再整体反转，
    // 否则后续页仍会 prepend 到列表前部导致封面/顺序随加载改变。
    val playlistReverseOrder = playlistReverseOrderPreference &&
        playlistCloud?.forwardPagingFallback != true
    val playlistReversedPaging = playlistCloud?.reversedPaging == true
    val playlistSortedTracks = remember(playlistRawTracks, playlistSortOrder, playlistReverseOrder, playlistReversedPaging) {
        playlistDisplayTracks(playlistRawTracks, playlistSortOrder, playlistReverseOrder, playlistReversedPaging)
    }
    val playlistIsLiked = playlistCloud?.playlist?.specialType == 5
    var retainedPlaylistCover by remember(effectiveCollection?.key) { mutableStateOf("") }
    val playlistOfficialCover = effectiveCollection?.artwork.orEmpty()
        .ifBlank { playlistCloud?.playlist?.artwork.orEmpty() }
    val computedPlaylistCover = if (playlistPage && effectiveCollection != null) {
        // V3.9.78: 云歌单与卡片共用同一封面入口（当前排序第一首歌曲封面 → 记忆封面 → 官方封面兜底），
        // 卡片点进详情后不再出现封面改变；本地歌单走同一规则的曲目版实现。
        val cloudPlaylist = playlistCloud?.playlist
        if (cloudPlaylist != null) {
            rememberPlaylistCover(model, cloudPlaylist)
        } else {
            rememberPlaylistCoverForTracks(
                model = model,
                collectionKey = effectiveCollection.key,
                officialArtwork = playlistOfficialCover,
                rawTracks = playlistRawTracks,
                sort = playlistSortOrder,
                reverseOrder = playlistReverseOrder,
                reversedPaging = playlistReversedPaging,
            )
        }
    } else ""
    LaunchedEffect(computedPlaylistCover) {
        if (computedPlaylistCover.isNotBlank()) retainedPlaylistCover = computedPlaylistCover
    }
    // 刷新会先换成一个空的 CloudPlaylistContent：计算值为空时继续显示上一次有效封面，
    // 避免顶部大封面与主题取色闪回占位图。
    val playlistCoverUri = computedPlaylistCover.ifBlank { retainedPlaylistCover }
    // 兜底预取封面主色：没走卡片 onPress 的入口（榜单、目录页等）在页面组合时就开始取色，
    // 展开落地后直接命中缓存，不必落地后再解码 + 跑 9 路颜色动画。
    val coverPrefetchContext = LocalContext.current
    LaunchedEffect(playlistCoverUri) {
        if (playlistCoverUri.isNotBlank()) prefetchHomeBannerTheme(coverPrefetchContext, playlistCoverUri)
    }
    // 歌单一镜展开期间不启动封面取色/9 路颜色动画：等 entry.settled 落地、完整材质错峰挂载完成后再取色，
    // 且详情页直接用取色结果不做 9 路颜色补间，避免落地后 420ms 内整页持续重组。
    val seamlessChromeReady = LocalSeamlessChromeReady.current
    val playlistHeroTheme = if (playlistPage) {
        rememberHomeBannerTheme(playlistCoverUri, enabled = seamlessChromeReady, animate = false)
    } else null
    var playlistAddSongs by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistSearchQuery by rememberSaveable { mutableStateOf("") }
    var playlistSearchExpanded by rememberSaveable { mutableStateOf(false) }
    var playlistSearchFocusRequest by rememberSaveable { mutableIntStateOf(0) }
    // 歌单搜索按钮 → 顶栏搜索框的无缝位移/展开：记录按钮锚点、搜索框实际胶囊位置与一次性变形进度。
    // 用普通单元素数组保存按钮位置：滚动时 onGloballyPositioned 每帧都会刷新，不应写 snapshot state。
    val playlistSearchAnchor = remember { arrayOfNulls<Rect>(1) }
    var playlistSearchBarRect by remember { mutableStateOf(Rect.Zero) }
    var playlistSearchMorphFrom by remember { mutableStateOf(Rect.Zero) }
    var playlistSearchMorphTarget by remember { mutableStateOf(Rect.Zero) }
    var playlistSearchMorphVisible by remember { mutableStateOf(false) }
    var playlistSearchMorphShown by remember { mutableStateOf(false) }
    // 缩回阶段保持顶栏搜索栏参与布局，直到外层反转变形结束再卸载，避免搜索栏瞬间消失。
    var playlistSearchMorphClosing by remember { mutableStateOf(false) }
    var playlistSearchMorphRun by remember { mutableIntStateOf(0) }
    val playlistSearchMorphProgress = remember { Animatable(0f) }
    val playlistSearchMorphFade = remember { Animatable(1f) }
    LaunchedEffect(playlistSearchMorphRun) {
        if (playlistSearchMorphRun <= 0) return@LaunchedEffect
        if (playlistSearchMorphClosing) {
            // 搜索框 → 圆形搜索按钮：从当前进度反向插值到 0，真实圆形按钮已在下方重新入场。
            val reverseTarget = playlistSearchMorphTarget.takeIf { it.width > 0f && it.height > 0f }
                ?: playlistSearchBarRect.takeIf { it.width > 0f && it.height > 0f }
                ?: Rect.Zero
            if (reverseTarget.width <= 0f || playlistSearchMorphFrom.width <= 0f) {
                playlistSearchMorphClosing = false
                playlistSearchMorphVisible = false
                playlistSearchMorphShown = false
                playlistSearchMorphFade.snapTo(1f)
                playlistSearchBarRect = Rect.Zero
                playlistSearchMorphTarget = Rect.Zero
                return@LaunchedEffect
            }
            playlistSearchMorphTarget = reverseTarget
            playlistSearchMorphVisible = true
            playlistSearchMorphShown = true
            playlistSearchMorphFade.snapTo(1f)
            val startProgress = playlistSearchMorphProgress.value.coerceIn(0f, 1f)
            val reverseDuration = (320f * startProgress).roundToInt().coerceAtLeast(80)
            playlistSearchMorphProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = reverseDuration, easing = FastOutSlowInEasing),
            )
            playlistSearchMorphClosing = false
            playlistSearchMorphVisible = false
            playlistSearchMorphShown = false
            playlistSearchMorphFade.snapTo(1f)
            playlistSearchBarRect = Rect.Zero
            playlistSearchMorphTarget = Rect.Zero
            playlistSearchMorphFrom = Rect.Zero
            return@LaunchedEffect
        }
        var guard = 0
        while (playlistSearchBarRect.width <= 0f && guard < 24) {
            guard++
            withFrameNanos { }
        }
        val target = playlistSearchBarRect
        if (target.width <= 0f) {
            playlistSearchMorphVisible = false
            playlistSearchMorphShown = false
            playlistSearchMorphFade.snapTo(1f)
            playlistSearchMorphTarget = Rect.Zero
            return@LaunchedEffect
        }
        playlistSearchMorphTarget = target
        playlistSearchMorphVisible = true
        playlistSearchMorphShown = true
        // 每次展开都从完全可见开始；只在首次展开时依赖初始值 1f 会导致后续浮层全程 alpha=0。
        playlistSearchMorphFade.snapTo(1f)
        playlistSearchMorphProgress.snapTo(0f)
        playlistSearchMorphProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 380, easing = FastOutSlowInEasing),
        )
        // 先让真实搜索框在 overlay 下方淡入，再让 overlay 同步淡出，避免交接帧出现空白闪烁。
        playlistSearchMorphVisible = false
        playlistSearchMorphFade.snapTo(1f)
        playlistSearchMorphFade.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 140, easing = FastOutSlowInEasing),
        )
        playlistSearchMorphShown = false
        // 空闲态恢复透明度，下一次展开/缩回不会继承上一次淡出后的 0。
        playlistSearchMorphFade.snapTo(1f)
    }
    var settingsSearchQuery by rememberSaveable { mutableStateOf("") }
    var settingsSearchExpanded by rememberSaveable { mutableStateOf(false) }
    val playlistDisplayedTracks = remember(playlistSortedTracks, playlistSearchQuery) {
        filterPlaylistSongs(playlistSortedTracks, playlistSearchQuery)
    }
    var playlistSelectionMode by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistSelectedKeys by remember(effectiveCollection?.key) { mutableStateOf<Set<String>>(emptySet()) }
    var playlistConfirmDelete by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistDeleting by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistDownloadSheetOpen by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistDownloadSheetMounted by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistAddSheetOpen by remember(effectiveCollection?.key) { mutableStateOf(false) }
    var playlistAddSheetMounted by remember(effectiveCollection?.key) { mutableStateOf(false) }
    val selectedPlaylistSongs = remember(playlistDisplayedTracks, playlistSelectedKeys) {
        playlistDisplayedTracks.filter { it.key in playlistSelectedKeys }
    }
    val closePlaylistSelection = {
        playlistSelectionMode = false
        playlistSelectedKeys = emptySet()
        Unit
    }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val closePlaylistSearch = {
        if (!playlistSearchMorphClosing) {
            val hadSearch = playlistSearchExpanded || playlistSearchQuery.isNotEmpty()
            focusManager.clearFocus()
            keyboard?.hide()
            playlistSearchExpanded = false
            playlistSearchQuery = ""
            val anchor = playlistSearchAnchor[0]?.takeIf { it.width > 0f && it.height > 0f }
            val bar = playlistSearchBarRect.takeIf { it.width > 0f && it.height > 0f }
                ?: playlistSearchMorphTarget.takeIf { it.width > 0f && it.height > 0f }
            if (hadSearch && anchor != null && bar != null) {
                // 展开中途关闭时沿用当前进度反向收回，避免从终点突然跳一下。
                val continuingForward = playlistSearchMorphShown && playlistSearchMorphVisible
                if (!continuingForward) {
                    playlistSearchMorphFrom = anchor
                    playlistSearchMorphTarget = bar
                } else if (playlistSearchMorphTarget.width <= 0f) {
                    playlistSearchMorphTarget = bar
                }
                playlistSearchMorphClosing = true
                playlistSearchMorphVisible = true
                playlistSearchMorphShown = true
                playlistSearchMorphRun++
            } else if (playlistSearchMorphShown || playlistSearchMorphVisible) {
                // 让正在跑的 morph 协程进入清理分支，避免其关闭后继续改写状态。
                playlistSearchMorphClosing = true
                playlistSearchMorphRun++
            } else {
                playlistSearchMorphClosing = false
                playlistSearchMorphVisible = false
                playlistSearchMorphShown = false
                playlistSearchBarRect = Rect.Zero
                playlistSearchMorphTarget = Rect.Zero
                playlistSearchMorphFrom = Rect.Zero
            }
        }
        Unit
    }
    val closeSettingsSearch = {
        settingsSearchExpanded = false
        settingsSearchQuery = ""
        keyboard?.hide()
        Unit
    }
    BackHandler(
        enabled = playlistPage && playlistSelectionMode,
        onBack = closePlaylistSelection,
    )
    BackHandler(
        enabled = playlistSearchSupported && !playlistSelectionMode &&
            (playlistSearchExpanded || playlistSearchQuery.isNotEmpty() || playlistSearchMorphClosing),
        onBack = closePlaylistSearch,
    )
    BackHandler(
        enabled = page == "settings" && (settingsSearchExpanded || settingsSearchQuery.isNotEmpty()),
        onBack = closeSettingsSearch,
    )
    val playlistToolbarBottomPadding = model.settings.value.navigationOffsetDp.coerceAtLeast(0).dp +
        if (model.current != null) {
            PlayerNavigationGeometry.miniHeight + PlayerNavigationGeometry.bottomSpacing + 14.dp
        } else {
            0.dp
        }
    AppPage(title, back,
        compactTopBar = playlistPage,
        seamlessHeroChrome = page == "collection",
        forceGlassToolbarButtons = page == "collection",
        compactTitleScrollReveal = if (playlistPage) 180.dp else 0.dp,
        showLargeTitle = page != "about" && page != "collection" && (!catalog || page in setOf("artistSongs", "artistAlbums", "artistSingles")),
        actions = {
            if (page == "cloud_report") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { reportRefreshNonce++ }
            } else if (page == "cloud_charts") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { model.refreshCloudCharts(force = true) }
            } else if (page == "qq_charts") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { model.refreshQqCharts(force = true) }
            } else if (page == "kugou_charts") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { model.refreshKugouCharts(force = true) }
            } else if (page == "cloud_purchased") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { model.refreshCloudPurchased(force = true) }
            } else if (page == "qq_purchased") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { model.refreshQq() }
            } else if (page == "kugou_purchased") {
                GlassToolbarIconButton(MiuixIcons.Symbol.Refresh.toImageVector(), tr("refresh", "刷新")) { model.refreshKugou() }
            } else if (page == "listening_stats") {
                GlassToolbarIconButton(MiuixIcons.Symbol.ImageSymbol.toImageVector(), tr("stats_poster_action", "生成海报")) {
                    listeningStatsPosterRequest++
                }
            } else if (playlistPage && effectiveCollection != null) {
                if (selectCloudUploadFiles != null && model.cloudEnabled &&
                    model.account != null && model.neteaseCloudUploadProgress == null
                ) {
                    GlassToolbarIconButton(
                        MiuixIcons.Symbol.UploadCloud.toImageVector(),
                        tr("netease_cloud_upload", "上传到音乐云盘"),
                        collapsedFraction = { 1f },
                    ) { selectCloudUploadFiles.launch(arrayOf("audio/*")) }
                }
                PlaylistToolbarMenu(
                    model = model,
                    forceGlassButton = true,
                    isLocalUserPlaylist = isLocalUserPlaylist,
                    cloud = playlistCloud,
                    isDailyCollection = isDailyCollection,
                    tracks = playlistDisplayedTracks,
                    collectionName = effectiveCollection.title,
                    sortOrder = playlistSortOrder,
                    reverseOrder = playlistReverseOrder,
                    onToggleReverse = {
                        model.setPlaylistReverseOrder(effectiveCollection.key, !playlistReverseOrder)
                    },
                    onAddSongs = { playlistAddSongs = true },
                    onEnterMultiSelect = {
                        playlistSelectionMode = true
                        playlistSelectedKeys = emptySet()
                    },
                    onSelectSort = { sort ->
                        model.setPlaylistSortOrder(effectiveCollection.key, sort)
                    },
                )
            }
        },
        floatingToolbarPosition = ToolbarPosition.BottomCenter,
        floatingToolbar = {
            if (playlistPage && effectiveCollection != null) {
                val showDownload = playlistCloud?.playlist?.provider != PROVIDER_QQ &&
                    playlistCloud?.playlist?.provider != PROVIDER_KUGOU &&
                    (playlistCloud != null || playlistDisplayedTracks.any { it.netease })
                val downloadEnabled = selectedPlaylistSongs.any { it.netease }
                val showDelete = isLocalUserPlaylist || isAggregateCollection ||
                    isOwnedCloudPlaylist || isOwnedKugouPlaylist || isOwnedQqPlaylist
                SongMultiSelectFloatingToolbar(
                    visible = playlistSelectionMode,
                    hasTracks = playlistDisplayedTracks.isNotEmpty(),
                    selectedCount = selectedPlaylistSongs.size,
                    showDownload = showDownload,
                    downloadEnabled = downloadEnabled,
                    showDelete = showDelete,
                    busy = playlistDeleting || model.downloadBusy,
                    bottomPadding = playlistToolbarBottomPadding,
                    onSelectAll = {
                        val allKeys = playlistDisplayedTracks.mapTo(linkedSetOf()) { it.key }
                        val allSelected = allKeys.isNotEmpty() && allKeys.all { it in playlistSelectedKeys }
                        playlistSelectedKeys = if (allSelected) emptySet() else allKeys
                    },
                    onDownload = {
                        playlistDownloadSheetMounted = true
                        playlistDownloadSheetOpen = true
                    },
                    onDelete = { playlistConfirmDelete = true },
                    onAddToQueue = {
                        if (model.enqueueAll(selectedPlaylistSongs)) {
                            Toast.makeText(
                                detailContext,
                                tr("added_to_queue_count", "已添加 %d 首歌曲到播放队列").format(selectedPlaylistSongs.size),
                                Toast.LENGTH_SHORT,
                            ).show()
                            closePlaylistSelection()
                        }
                    },
                    onAddToPlaylist = {
                        playlistAddSheetMounted = true
                        playlistAddSheetOpen = true
                    },
                    onClose = closePlaylistSelection,
                    onUpload = if (model.showLocalCloudUpload && playlistDisplayedTracks.any { !it.cloud }) ({
                        if (model.uploadLocalSongsToNetease(selectedPlaylistSongs)) closePlaylistSelection()
                    }) else null,
                    uploadEnabled = selectedPlaylistSongs.any { !it.cloud } && model.neteaseCloudUploadProgress == null,
                )
            }
        },
        header = {
            when (page) {
                "settings" -> PlaylistHeaderSearchBar(
                    query = settingsSearchQuery,
                    expanded = settingsSearchExpanded,
                    onQueryChange = { settingsSearchQuery = it },
                    onExpandedChange = { expanded ->
                        settingsSearchExpanded = expanded
                        if (!expanded) settingsSearchQuery = ""
                    },
                    onSearch = { keyboard?.hide() },
                    placeholder = tr("settings_search_hint", "搜索设置项"),
                )
                "effect_library" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(listOf(tr("builtin_presets", "内置预设"), tr("user_presets", "用户预设")), presetTab) { presetTab = it }
                }
                "floating_lyrics_material" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        listOf(
                            tr("floating_lyrics_material_solid", "纯色"),
                            tr("floating_lyrics_material_blur", "模糊"),
                        ),
                        floatingLyricsMaterialTab.coerceIn(0, btm.m.auraplayer.data.FloatingLyricsBackgroundMaterial.entries.lastIndex),
                    ) { floatingLyricsMaterialTab = it }
                }
                "desktop_widget_settings" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        tabs = listOf("2 × 1", "2 × 2", "4 × 1", "4 × 2", "4 × 3", "4 × 4"),
                        selected = widgetTierTab,
                        widthScale = 1f,
                        scrollable = true,
                    ) { widgetTierTab = it }
                }
                "cloud_report" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        listOf(tr("report_day", "日"), tr("report_week", "周"), tr("report_month", "月"), tr("report_year", "年")),
                        reportTab,
                    ) { reportTab = it }
                }
                "cloud_purchased" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        listOf(tr("purchased_albums", "数字专辑"), tr("purchased_songs", "已购单曲")),
                        purchasedTab,
                    ) { purchasedTab = it }
                }
                "qq_purchased" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        listOf(tr("purchased_albums", "数字专辑"), tr("purchased_songs", "已购单曲")),
                        qqPurchasedTab,
                    ) { qqPurchasedTab = it }
                }
                "kugou_purchased" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        listOf(tr("purchased_albums", "数字专辑"), tr("purchased_songs", "已购单曲")),
                        kugouPurchasedTab,
                    ) { kugouPurchasedTab = it }
                }
                "cloud_charts" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        tabs = listOf(
                            tr("charts_tab_all", "全部"),
                            tr("charts_group_featured", "精选榜"),
                            tr("charts_group_genre", "曲风榜"),
                            tr("charts_group_global", "全球榜"),
                            tr("charts_group_language", "语种榜"),
                        ),
                        selected = chartsTab,
                        widthScale = 1f,
                        scrollable = true,
                    ) { chartsTab = it }
                }
                "qq_charts" -> CollapsibleTopBarTabs {
                    SoftGlassHeaderTabs(
                        tabs = listOf(tr("charts_tab_all", "全部")) + model.qqCharts.map { qqChartGroupTitle(it.title) },
                        selected = qqChartsTab.coerceAtMost(model.qqCharts.size),
                        widthScale = 1f,
                        scrollable = true,
                    ) { qqChartsTab = it }
                }
                // 排行榜只有一组数据，不显示只有「全部」一项的筛选条。
                "kugou_charts" -> Unit
                "collection" -> if (playlistSearchSupported) {
                    Column(Modifier.fillMaxWidth()) {
                        if (destination?.cloud?.source == "rank") {
                            CollapsibleTopBarTabs {
                                SoftGlassHeaderTabs(
                                    listOf(tr("rank_week", "最近一周"), tr("rank_all", "所有时间")),
                                    if (model.listeningRankWeek) 0 else 1,
                                    onSelected = { model.changeListeningRankPeriod(it == 0) },
                                )
                            }
                        }
                        // 顶部保持 Sonify 式干净封面：未搜索时不占一行大搜索框，由封面操作行的圆形搜索按钮唤出。
                        // 缩回变形期间通过 Closing 保持搜索栏参与布局，等外层反转变形结束后再卸载。
                        if (playlistSearchExpanded || playlistSearchQuery.isNotEmpty() || playlistSearchMorphClosing) {
                            // 无缝变形期间让真实搜索框先在原位完成布局（alpha=0）并上报胶囊位置；
                            // 变形结束再淡入接管，占位文字与取消按钮随之出现。
                            val searchBarReveal = animateFloatAsState(
                                targetValue = if (playlistSearchMorphVisible) 0f else 1f,
                                animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
                                label = "playlistSearchBarReveal",
                            )
                            Box(
                                Modifier
                                    .graphicsLayer { alpha = searchBarReveal.value }
                                    .then(
                                        if (playlistSearchMorphClosing) {
                                            // 缩回期间搜索栏已在淡出，拦截触摸避免误触重新唤起键盘。
                                            Modifier.pointerInput(Unit) {
                                                awaitPointerEventScope {
                                                    while (true) {
                                                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                                    }
                                                }
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                PlaylistHeaderSearchBar(
                                    query = playlistSearchQuery,
                                    expanded = playlistSearchExpanded || playlistSearchMorphClosing,
                                    onQueryChange = { playlistSearchQuery = it },
                                    onExpandedChange = { expanded ->
                                        if (expanded) {
                                            playlistSearchExpanded = true
                                        } else {
                                            closePlaylistSearch()
                                        }
                                    },
                                    onSearch = { keyboard?.hide() },
                                    overHero = true,
                                    focusRequestToken = playlistSearchFocusRequest,
                                    onBarBounds = { playlistSearchBarRect = it },
                                    animateCancel = !playlistSearchMorphVisible,
                                )
                            }
                        }
                    }
                }
            }
        },
        useLegacyTopBarBackdrop = page == "about",
        topBarTint = catalogTopBarTint ?: playlistHeroTheme?.topBarTint,
        overlay = {
            if (playlistPage && effectiveCollection != null) {
                if (playlistSearchMorphShown && playlistSearchMorphTarget.width > 0f) {
                    PlaylistSearchMorphOverlay(
                        from = playlistSearchMorphFrom,
                        target = playlistSearchMorphTarget,
                        progress = { playlistSearchMorphProgress.value },
                        overlayAlpha = { if (playlistSearchMorphClosing) 1f else playlistSearchMorphFade.value },
                        accentOverride = playlistHeroTheme?.takeIf { it.isCustom }?.accent,
                    )
                }
                val backdrop = LocalDialogBackdrop.current
                BatchDeleteConfirmDialog(
                    show = playlistConfirmDelete && selectedPlaylistSongs.isNotEmpty(),
                    title = tr("batch_remove_from_playlist_title", "从歌单移除选中的 %d 首歌曲？").format(selectedPlaylistSongs.size),
                    summary = if (isAggregateCollection) {
                        tr(
                            "batch_remove_aggregate_playlist_summary",
                            "只会从聚合页这个歌单移除，不会删除歌曲文件，也不会取消云端收藏。",
                        )
                    } else if (isLocalUserPlaylist) {
                        tr("batch_remove_local_playlist_summary", "只会从当前歌单移除，不会删除本地音频文件。")
                    } else {
                        tr("batch_remove_cloud_playlist_summary", "确认将选中的歌曲从该云端歌单中移除吗？")
                    },
                    confirmLabel = tr("delete", "删除"),
                    busy = playlistDeleting,
                    onDismiss = { playlistConfirmDelete = false },
                    onConfirm = {
                        if (localPlaylist != null) {
                            model.removeSongsFromLocalPlaylist(localPlaylist.id, selectedPlaylistSongs.mapTo(hashSetOf()) { it.key })
                            playlistConfirmDelete = false
                            closePlaylistSelection()
                        } else if (isAggregateCollection && effectiveCollection != null) {
                            val removed = model.removeSongsFromAggregateCollection(
                                effectiveCollection.key,
                                selectedPlaylistSongs.mapTo(hashSetOf()) { it.key },
                            )
                            if (removed) {
                                playlistConfirmDelete = false
                                closePlaylistSelection()
                                Toast.makeText(
                                    detailContext,
                                    tr("removed_from_playlist", "已从歌单移除"),
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        } else if (playlistCloud != null && (isOwnedCloudPlaylist || isOwnedKugouPlaylist || isOwnedQqPlaylist)) {
                            playlistDeleting = true
                            val done: (Boolean) -> Unit = { success ->
                                playlistDeleting = false
                                if (success) {
                                    playlistConfirmDelete = false
                                    closePlaylistSelection()
                                } else {
                                    Toast.makeText(
                                        detailContext,
                                        tr("playlist_remove_failed", "移除失败，请重试"),
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                            model.removeSongsFromCloudPlaylist(playlistCloud, selectedPlaylistSongs, done)
                        }
                    },
                )
                if (playlistDownloadSheetMounted) {
                    BatchDownloadQualitySheet(
                        model = model,
                        songs = selectedPlaylistSongs,
                        show = playlistDownloadSheetOpen,
                        backdrop = backdrop,
                        dismiss = { playlistDownloadSheetOpen = false },
                        onDismissFinished = { if (!playlistDownloadSheetOpen) playlistDownloadSheetMounted = false },
                        onComplete = { succeeded, failed ->
                            val message = when {
                                succeeded > 0 && failed == 0 -> tr("batch_download_started", "已开始下载 %d 首歌曲").format(succeeded)
                                succeeded > 0 && failed > 0 -> tr("batch_download_partial", "已开始下载 %d 首，%d 首失败").format(succeeded, failed)
                                else -> tr("download_unavailable", "下载失败，此音质可能需要会员或购买，请选择其他音质重试")
                            }
                            Toast.makeText(detailContext, message, Toast.LENGTH_SHORT).show()
                            if (succeeded > 0) closePlaylistSelection()
                        },
                    )
                }
                if (playlistAddSheetMounted) {
                    BatchPlaylistPickerSheet(
                        model = model,
                        songs = selectedPlaylistSongs,
                        show = playlistAddSheetOpen,
                        backdrop = backdrop,
                        dismiss = { playlistAddSheetOpen = false },
                        onDismissFinished = { if (!playlistAddSheetOpen) playlistAddSheetMounted = false },
                        onCompleted = closePlaylistSelection,
                    )
                }
            }
        },
        pageBackground = when {
            page == "settings" || page.endsWith("_settings") || page in setOf(
                "theme", "navigation_material", "alive_material", "kugou_login", "bilibili_login",
                "soda_login", "bodian_login", "kuwo_login",
                "floating_lyrics", "island_lyrics", "cutout_ring", "rear_screen", "llm_translation",
            ) -> ({
                PageBackgroundLayer(
                    mode = model.settings.value.pageBackgroundMode,
                    customColor = model.settings.value.pageBackgroundColor,
                    coverArtwork = model.current?.artwork.orEmpty(),
                    previewCustomColor = model.settings.previewPageBackgroundColor,
                    modifier = Modifier.matchParentSize(),
                )
            })
            page in setOf("albumInfo", "artistInfo") && effectiveCollection != null -> ({ AlbumInfoBackground(effectiveCollection, Modifier.matchParentSize()) })
            catalog && page !in setOf("artistSongs", "artistAlbums", "artistSingles") -> ({
                CatalogBackground(
                    collection = effectiveCollection,
                    modifier = Modifier.matchParentSize(),
                    nowPlayingConfig = nowPlayingConfig,
                    immersiveAlbum = immersiveAlbumCatalog,
                )
            })
            playlistHeroTheme != null -> ({
                Box(Modifier.matchParentSize().background(playlistHeroTheme.surfaceColor))
            })
            page == "about" -> ({ AboutMaterialBackground(Modifier.matchParentSize(), model.settings.value.dynamicColorEnabled) })
            else -> null
        }) { padding, _ ->
        val chromeSpace = if (model.current != null && page !in CHROME_HIDDEN_ROUTES) {
            104 + model.settings.value.navigationOffsetDp.coerceAtLeast(0)
        } else 28
        val contentPadding = auraDetailContentPadding(padding, chromeSpace)
        when (page) {
            "settings" -> SettingsPage(
                model = model,
                padding = contentPadding,
                open = open,
                searchQuery = settingsSearchQuery,
                searchExpanded = settingsSearchExpanded,
                onDismissSearch = closeSettingsSearch,
            )
            "appearance_settings" -> AppearanceSettingsPage(model, contentPadding, open)
            "kugou_login" -> {
                KugouLoginPage(model, contentPadding, open)
            }
            "cloud_settings" -> {
                CloudSettingsPage(model, contentPadding, open)
            }
            "local_settings" -> LocalSettingsPage(model, contentPadding)
            "aggregate_settings" -> AggregateSettingsPage(model, contentPadding)
            "search_settings" -> SearchSettingsPage(model, contentPadding)
            "home_sidebar_settings" -> HomeSidebarSettingsPage(model, contentPadding)
            "desktop_widget_settings" -> DesktopWidgetSettingsPage(model, contentPadding, widgetTierTab)
            "theme" -> ThemePage(model, contentPadding)
            "navigation_material" -> NavigationMaterialPage(model, contentPadding)
            "alive_material" -> AliveMaterialPage(model, contentPadding)
            "login" -> LoginPage(model, contentPadding, open)
            "qq_login" -> QqMusicPage(model, contentPadding, open)
            "bilibili_login" -> BilibiliLoginPage(model, contentPadding, open)
            "soda_login" -> ExtraLoginPage(model, "soda", contentPadding, open)
            "bodian_login" -> ExtraLoginPage(model, "bodian", contentPadding, open)
            "kuwo_login" -> ExtraLoginPage(model, "kuwo", contentPadding, open)
            "home_order" -> HomeOrderPage(
                model = model,
                target = when (route.substringAfter(':', "")) {
                    "qq" -> btm.m.auraplayer.data.HomeSectionTarget.QQ
                    "kugou" -> btm.m.auraplayer.data.HomeSectionTarget.KUGOU
                    "bilibili" -> btm.m.auraplayer.data.HomeSectionTarget.KUGOU
                    "soda" -> btm.m.auraplayer.data.HomeSectionTarget.SODA
                    "bodian" -> btm.m.auraplayer.data.HomeSectionTarget.BODIAN
                    "kuwo" -> btm.m.auraplayer.data.HomeSectionTarget.KUWO
                    else -> btm.m.auraplayer.data.HomeSectionTarget.NETEASE
                },
                padding = contentPadding,
            )
            "switch_user" -> SwitchUserPage(model, contentPadding)
            "qq_switch_user" -> SwitchUserPage(model, contentPadding, isQq = true)
            "cloud_recommended" -> CloudRecommendedPage(model, contentPadding)
            "kugou_recommended" -> {
                LaunchedEffect(Unit) { if (model.kugouRecommended.isEmpty()) model.refreshKugou(force = true) }
                KugouRecommendedPage(model, contentPadding)
            }
            "cloud_charts" -> CloudChartsPage(model, contentPadding, chartsTab)
            "qq_charts" -> CloudChartsPage(model, contentPadding, qqChartsTab, isQq = true)
            "kugou_charts" -> CloudChartsPage(model, contentPadding, kugouChartsTab, isKugou = true)
            "cloud_follows" -> CloudFollowsPage(model, contentPadding)
            "cloud_report" -> NeteaseListenReportPage(model, contentPadding, reportTab, reportRefreshNonce) { open("login") }
            "listening_stats" -> ListeningStatsPage(
                model = model,
                padding = contentPadding,
                posterRequest = listeningStatsPosterRequest,
                onPosterRequestConsumed = { listeningStatsPosterRequest = 0 },
                onOpenReport = { snapshot, mbti, period ->
                    onReportSeed(ReportSeed(snapshot, mbti, period))
                    open("listening_report:${period.key}")
                },
            )
            "listening_report" -> {
                val reportPeriod = route.substringAfter(':', "").let { key ->
                    btm.m.auraplayer.data.ArchivePeriod.entries.firstOrNull { it.key == key }
                } ?: btm.m.auraplayer.data.ArchivePeriod.WEEK
                ListeningReportRoutePage(
                    seed = reportSeed,
                    period = reportPeriod,
                    model = model,
                    onDismiss = back,
                )
            }
            "cloud_purchased" -> CloudPurchasedPage(model, contentPadding, purchasedTab, isQq = false)
            "qq_purchased" -> CloudPurchasedPage(model, contentPadding, qqPurchasedTab, isQq = true)
            "kugou_purchased" -> CloudPurchasedPage(model, contentPadding, kugouPurchasedTab, isKugou = true)
            "downloads" -> DownloadedMusicPage(model, contentPadding)
            "audio_effects" -> AudioEffectsPage(model, contentPadding, isActive, open)
            "effect_library" -> PresetLibraryPage(contentPadding, presetTab, open)
            "effect_custom" -> CustomEffectsPage(contentPadding)
            "audio_settings" -> AudioPreferencesPage(model, contentPadding, open)
            "blocked_songs" -> BlockedSongsPage(model, contentPadding)
            "effect_online" -> Box(Modifier.fillMaxSize().padding(contentPadding))
            "artist_album_settings" -> ArtistAlbumSettingsPage(contentPadding)
            "llm_translation" -> LlmTranslationSettingsPage(model, contentPadding, open)
            "llm_auto_language_rules" -> LlmAutoLanguageRulesPage(contentPadding)
            "song_credits" -> route.substringAfter(':').takeIf(String::isNotBlank)?.let { songKey ->
                SongCreditsPage(songKey, model, contentPadding)
            }
            "now_playing_settings" -> NowPlayingSettingsPage(contentPadding, open)
            "lyrics_settings" -> LyricsSettingsPage(contentPadding, open)
            "floating_lyrics" -> FloatingLyricsSettingsPage(contentPadding, open)
            "island_lyrics" -> HyperIslandLyricsSettingsPage(contentPadding)
            "floating_lyrics_material" -> FloatingLyricsMaterialPage(
                model = model,
                padding = contentPadding,
                material = btm.m.auraplayer.data.FloatingLyricsBackgroundMaterial.entries[
                    floatingLyricsMaterialTab.coerceIn(
                        0,
                        btm.m.auraplayer.data.FloatingLyricsBackgroundMaterial.entries.lastIndex,
                    ),
                ],
            )
            "spatial_cover_downloads" -> SpatialCoverDownloadsPage(contentPadding)
            "spatial_cover_cache" -> SpatialCoverCachePage(contentPadding, open)
            "cutout_ring" -> CutoutRingSettingsPage(contentPadding)
            "rear_screen" -> RearScreenSettingsPage(contentPadding)
            "about" -> AboutPage(model, contentPadding, open, onEnterOobe)
            "diagnostics" -> DiagnosticsPage(model, contentPadding, open)
            "performance_monitor" -> PerformanceMonitorPage(model, contentPadding)
            "crash_logs" -> CrashLogPage(contentPadding)
            "software_update" -> SoftwareUpdatePage(contentPadding, open)
            "update_log" -> UpdateLogPage(contentPadding)
            "donate" -> DonatePage(contentPadding)
            "localPlaylists" -> LocalPlaylistsPage(model, contentPadding)
            "albums" -> AlbumsArtistsPage(model, contentPadding, 0)
            "artists" -> AlbumsArtistsPage(model, contentPadding, 1)
            "collection" -> if (effectiveCollection != null && destination != null) {
                if (catalog) CatalogDetailPage(
                    model = model,
                    padding = contentPadding,
                    collection = effectiveCollection,
                    cloud = destination.cloud,
                    destinationId = destination.id,
                    open = open,
                    nowPlayingConfig = nowPlayingConfig,
                    motionVideoPath = catalogMotionPath,
                    artistLogoUrl = artistCatalogMedia.logoUrl,
                    artistMotionVideoPath = artistCatalogMedia.motionVideoPath,
                    appleMusicRecordLabel = catalogAlbumRecordLabel,
                    active = isActive,
                )
                else CollectionPage(
                    model = model,
                    padding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                    active = isActive,
                    collection = effectiveCollection,
                    cloud = destination.cloud,
                    searchQuery = playlistSearchQuery,
                    searchExpanded = playlistSearchExpanded,
                    onSearchOpen = if (playlistSearchSupported) {
                        {
                            val anchor = playlistSearchAnchor[0]
                            val keepBarBounds = playlistSearchMorphClosing &&
                                playlistSearchBarRect.width > 0f && playlistSearchBarRect.height > 0f
                            if (anchor != null && anchor.width > 0f && anchor.height > 0f) {
                                playlistSearchMorphClosing = false
                                playlistSearchMorphFrom = anchor
                                playlistSearchMorphTarget = Rect.Zero
                                if (!keepBarBounds) playlistSearchBarRect = Rect.Zero
                                playlistSearchMorphVisible = true
                                playlistSearchMorphShown = true
                                playlistSearchMorphRun++
                            } else {
                                playlistSearchMorphClosing = false
                                playlistSearchMorphVisible = false
                                playlistSearchMorphShown = false
                                playlistSearchBarRect = Rect.Zero
                                playlistSearchMorphTarget = Rect.Zero
                            }
                            playlistSearchExpanded = true
                            playlistSearchFocusRequest++
                        }
                    } else null,
                    onSearchAnchorChanged = { rect ->
                        if (!playlistSearchExpanded) {
                            playlistSearchAnchor[0] = rect
                            // 缩回期间歌单可能同步滚回顶部，让反转变形终点跟随真实搜索按钮位置。
                            if (playlistSearchMorphClosing && rect.width > 0f && rect.height > 0f) {
                                playlistSearchMorphFrom = rect
                            }
                        }
                    },
                    searchHeaderBottomProvider = { playlistSearchBarRect.bottom },
                    immersiveTopPadding = padding.calculateTopPadding(),
                    bannerTheme = playlistHeroTheme,
                    addToPlaylist = playlistAddSongs,
                    onDismissAddToPlaylist = { playlistAddSongs = false },
                    sortOrder = playlistSortOrder,
                    reverseOrder = playlistReverseOrder,
                    selectionMode = playlistSelectionMode,
                    selectedKeys = playlistSelectedKeys,
                    onEnterSelection = { song ->
                        playlistSelectionMode = true
                        playlistSelectedKeys = playlistSelectedKeys + song.key
                    },
                    onToggleSelect = { song ->
                        playlistSelectedKeys = if (song.key in playlistSelectedKeys) {
                            playlistSelectedKeys - song.key
                        } else {
                            playlistSelectedKeys + song.key
                        }
                    },
                    onResetSortToDefault = {
                        model.setPlaylistSortOrder(effectiveCollection.key, SongSort.DEFAULT)
                    },
                    providedRawTracks = playlistRawTracks,
                    providedTracks = playlistSortedTracks,
                    providedFilteredTracks = playlistDisplayedTracks,
                    providedCoverUri = playlistCoverUri,
                )
            }
            "artistSongs", "artistAlbums", "artistSingles" -> if (collection != null && albumInfoDestination != null) {
                ArtistContentsPage(
                    model = model,
                    padding = contentPadding,
                    collection = collection,
                    cloud = albumInfoDestination.cloud,
                    mode = when (page) {
                        "artistAlbums" -> ArtistContentMode.ALBUMS
                        "artistSingles" -> ArtistContentMode.SINGLES_EPS
                        else -> ArtistContentMode.SONGS
                    },
                )
            }
            "albumInfo" -> if (collection != null && albumInfoDestination != null) AlbumInfoPage(model, contentPadding, collection, albumInfoDestination.cloud, catalogAlbumRecordLabel, catalogMotionPath)
            "artistInfo" -> if (effectiveCollection != null && albumInfoDestination != null) ArtistInfoPage(contentPadding, effectiveCollection, albumInfoDestination.cloud, artistCatalogMedia.motionVideoPath)
            "directory" -> DirectoryPage(model, contentPadding)
            else -> LegalPage(page, contentPadding)
        }
    }
}

internal fun shouldHideStatusBar(
    mode: btm.m.auraplayer.playback.StatusBarHideMode,
    playerCoveringBars: Boolean,
    isLandscape: Boolean,
): Boolean = when (mode) {
    btm.m.auraplayer.playback.StatusBarHideMode.NEVER -> false
    btm.m.auraplayer.playback.StatusBarHideMode.ALWAYS -> true
    btm.m.auraplayer.playback.StatusBarHideMode.NOW_PLAYING_ONLY -> playerCoveringBars
    btm.m.auraplayer.playback.StatusBarHideMode.LANDSCAPE_ONLY -> isLandscape
}

private val CHROME_HIDDEN_ROUTES = setOf("navigation_material", "alive_material", "floating_lyrics_material", "lyricShare", "about", "spatial_cover_preview", "listening_report")

internal fun shouldHideBottomChrome(pages: List<String>, closingIndex: Int): Boolean {
    val topIndex = pages.lastIndex
    if (topIndex < 0) return false
    val routeKey = { r: String -> r.substringBefore(':') }
    val topHidesChrome = routeKey(pages[topIndex]) in CHROME_HIDDEN_ROUTES && closingIndex != topIndex
    val revealingHiddenUnderlay = topIndex >= 1 && closingIndex == topIndex && routeKey(pages[topIndex - 1]) in CHROME_HIDDEN_ROUTES
    return topHidesChrome || revealingHiddenUnderlay
}

/** Original HyperChanger BottomBar geometry and search-exit animation. */
internal fun bottomNavigationTabLabel(tab: BottomNavigationTab): String = when (tab) {
    BottomNavigationTab.HOME -> tr("home", "首页")
    BottomNavigationTab.CLOUD -> tr("favorites", "收藏")
    BottomNavigationTab.LOCAL -> tr("local", "本地")
    BottomNavigationTab.MY -> tr("my", "我的")
    BottomNavigationTab.GUESS -> tr("heartbeat", "心动")
    BottomNavigationTab.AGGREGATE -> tr("aggregate", "聚合")
}

@Composable
internal fun AuraBottomBar(selected: MutableIntState, model: AuraViewModel, backdrop: com.kyant.backdrop.Backdrop,
    modifier: Modifier, searchMounted: Boolean, searchProgress: () -> Float, secondaryProgress: () -> Float,
    onSearch: () -> Unit, onPositioned: (Rect) -> Unit,
    navigationStyle: String = model.settings.value.navigation, searchExitProgress: () -> Float = { 0f },
    miuixBackdrop: MiuixBackdrop? = null,
    tabs: List<BottomNavigationTab> = model.settings.value.visibleBottomNavigationTabs(),
    onSelectTab: ((Int) -> Unit)? = null) {
    val settings = model.settings.value
    // 底栏必须保持实时背景采样：一镜转场期间如果断开 backdrop，白色底栏会非常明显。
    val effectiveMiuixBackdrop = miuixBackdrop
    val liquid = navigationStyle == "liquid_glass"
    val smooth = navigationStyle == NavigationStyle.SMOOTH.preferenceValue
    val hyperGlass = navigationStyle == NavigationStyle.HYPER_OS.preferenceValue
    val alive = navigationStyle == NavigationStyle.ALIVE.preferenceValue
    val aliveMaterial = rememberAliveMaterial()
    val aliveDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val view = LocalView.current
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val barHeight = btm.m.auraplayer.ui.player.PlayerNavigationGeometry.barHeight
    val navExit = { maxOf(searchPhase(searchProgress(), 0f, .65f), secondaryProgress()) }
    val tabIds = tabs.map { it.ordinal }
    val labels = tabs.map {
        bottomNavigationTabLabel(it)
    }
    val onSelect: (Int) -> Unit = { index ->
        if (!searchMounted && secondaryProgress() < .01f) {
            val tab = tabIds[index]
            if (onSelectTab != null) onSelectTab(tab) else selected.intValue = tab
        }
    }
    val navSelected = remember { mutableIntStateOf(0) }
    navSelected.intValue = tabIds.indexOf(selected.intValue).coerceAtLeast(0)
    BoxWithConstraints(Modifier.offset(y = -settings.navigationOffsetDp.dp).then(modifier).fillMaxWidth().height(100.dp + navInset)) {
        val buttonSize = barHeight
        val gap = btm.m.auraplayer.ui.player.PlayerNavigationGeometry.searchGap
        // Reserve the same outer insets and gap as the original; measure the real pill width.
        val externalButtons = buttonSize + gap
        val barWidth = btm.m.auraplayer.ui.player.PlayerNavigationGeometry.bodyWidth(maxWidth)
        val shift = -externalButtons / 2
        val right = maxWidth / 2 + barWidth / 2 + shift
        val centerY = maxHeight - navInset - (8f * .82f).dp - barHeight / 2
        val widthFactor = if (liquid) barWidth.value / ((maxWidth.value - 28f) * .53f * .82f * 1.10f)
            else barWidth.value / (maxWidth.value * .53f * .82f)
        val heightFactor = if (liquid) barHeight.value / 64f else .95f
        val dimensions = NavigationScaleSettings.Settings(widthEnabled = true, widthHundredths = ((widthFactor - 1f) * 10000f).roundToInt(),
            heightEnabled = true, heightHundredths = ((heightFactor - 1f) * 10000f).roundToInt())
        val accent by animateColorAsState(MiuixTheme.colorScheme.primary, AuraMotion.scaledTween(420, easing = FastOutSlowInEasing))
        Box(Modifier.fillMaxSize().graphicsLayer {
            val exit = navExit()
            translationX = shift.toPx()
            translationY = exit * (barHeight + navInset + 24.dp).toPx() + if (liquid) .44.dp.toPx() else 0f
            alpha = 1f - exit
            clip = exit > 0f && exit < .999f
            // 退场只做位移/淡出：底栏玻璃继续实时采样背景，不再对整块已合成玻璃层
            // 叠一层逐帧 RenderEffect 模糊，省掉一个全底栏离屏 pass。
            renderEffect = null
        }.drawWithContent {
            if (navExit() < .999f) drawContent()
        }) {
        key(tabIds) {
                if (smooth) {
                    SmoothNavigationBar(
                        tabIds = tabIds,
                        labels = labels,
                        selectedIndex = navSelected.intValue,
                        labelMode = LabelMode.fromPreference(settings.labels),
                        width = barWidth,
                        height = barHeight,
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = navInset + PlayerNavigationGeometry.bottomSpacing),
                        onSelect = onSelect,
                    )
                } else if (alive || hyperGlass) {
                    HyperOsGlassNavigation(
                        tabIds = tabIds,
                        labels = labels,
                        selectedIndex = navSelected.intValue,
                        labelMode = LabelMode.fromPreference(settings.labels),
                        height = barHeight,
                        backdrop = effectiveMiuixBackdrop,
                        accent = accent,
                        aliveOpticsOverlay = alive,
                        modifier = Modifier.align(Alignment.BottomCenter)
                            .padding(bottom = navInset + PlayerNavigationGeometry.bottomSpacing)
                            .width(barWidth)
                            .then(
                                if (alive) {
                                    Modifier.aliveOptics(
                                        radius = barHeight / 2,
                                        material = aliveMaterial,
                                        dark = aliveDark,
                                        pressGrowth = 0f,
                                        rubberBand = true,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                        onSelect = onSelect,
                    )
                } else {
                    CustomNavigation(view, tabs = labels.mapIndexed { index, label ->
                        HostTab(label, "aura.${tabIds[index]}") { onSelect(index) }
                    }, selectedIndex = navSelected, blurRadius = if (liquid) 3 else 18, labelMode = settings.labels,
                        navigationStyle = navigationStyle, advancedMaterial = LocalAdvancedMaterialEnabled.current, colorMode = settings.theme,
                        accentColorOverride = accent, material = rememberModuleNavigationMaterial(navigationStyle),
                        dimensionScale = dimensions, liquidBottomSpacingDp = 7, onHostPreDraw = {}, backdropOverride = backdrop,
                        tabIconContent = { index, color -> AuraTabIcon(tabIds.getOrElse(index) { index }, color) })
                }
            }
        }
        if (!searchMounted) {
            // Opaque glass layers clip their own Modifier.shadow. Paint the lift
            // as a sibling at the bar level so the home search orb always reads
            // as floating, matching the initial navigation-bar design.
            val searchLeft = right + gap
            val searchTop = centerY - buttonSize / 2
            // Same 2dp tight elevation as the soft navigation bar; the old
            // full-screen radial canvas spread a grey cloud around the orb.
            // 流畅材质没有阴影/光晕，跳过搜索按钮的投影画布。
            if (!smooth) SearchOrbElevation(
                left = searchLeft,
                top = searchTop,
                size = buttonSize,
                dark = aliveDark,
                translationY = { searchExitProgress() * (barHeight + navInset + 24.dp) },
            )
            SearchRoundButton(
            backdrop, buttonSize, false, 0f,
            if (alive) NavigationStyle.HYPER_OS.preferenceValue else navigationStyle,
            icon = appleMusicTabIcon(4),
            miuixBackdrop = miuixBackdrop,
            forceSoftSurface = LocalAdvancedMaterialEnabled.current,
            drawShadow = false,
            // The button's padded motion layer leaves room for glass deformation and
            // shadows. A blur on this fixed-size anchor clips them even at radius zero.
            // 退场只做位移/淡出，不再对整块玻璃层做逐帧 RenderEffect 模糊；
            // 位移/透明度在绘制层读取，避免退场动画期间组合期重组。
            motionAlpha = 1f,
            motionBlur = 0.dp,
            modifier = Modifier.offset(right + gap, centerY - buttonSize / 2).graphicsLayer {
                val exit = searchExitProgress()
                translationY = exit * (barHeight + navInset + 24.dp).toPx()
                alpha = 1f - exit
            }.then(
                if (alive) {
                    Modifier.aliveOptics(
                        radius = buttonSize / 2,
                        material = aliveMaterial,
                        dark = aliveDark,
                        pressGrowth = aliveMaterial.pressGrowth,
                    )
                } else {
                    Modifier
                },
            ).onGloballyPositioned { onPositioned(it.boundsInWindow()) },
            enabled = true,
            onClick = { if (searchExitProgress() < .01f) onSearch() })
        }
    }
}

/**
 * 流畅材质底部导航：纯色半透明胶囊 + 纯色选中块，不采样背景、不做模糊、
 * 不使用阴影/内晕光/高光/跟手光，也不运行任何渲染 Effect 动画。
 */
@Composable
private fun SmoothNavigationBar(
    tabIds: List<Int>,
    labels: List<String>,
    selectedIndex: Int,
    labelMode: LabelMode,
    width: Dp,
    height: Dp,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val view = LocalView.current
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val container = if (dark) Color(0xFF1E1E1E).copy(alpha = .82f) else Color(0xFFF7F7F7).copy(alpha = .88f)
    val selectedPill = scheme.primary.copy(alpha = if (dark) .22f else .14f)
    val selectedInk = scheme.primary
    val idleInk = scheme.onSurface.copy(alpha = .66f)
    Box(
        modifier
            .width(width)
            .height(height)
            .clip(RoundedCornerShape(height / 2))
            .background(container)
            .padding(4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            tabIds.forEachIndexed { index, id ->
                val selected = index == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(50))
                        .background(if (selected) selectedPill else Color.Transparent)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            view.performAuraHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
                            onSelect(index)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val tint = if (selected) selectedInk else idleInk
                    if (labelMode == LabelMode.ICON_ONLY) {
                        AuraTabIcon(id, tint)
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            if (labelMode != LabelMode.TEXT_ONLY) AuraTabIcon(id, tint)
                            Text(
                                labels.getOrElse(index) { "" },
                                color = tint,
                                fontSize = if (labelMode == LabelMode.TEXT_ONLY) 13.sp else 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
