// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import btm.m.auraplayer.ui.performAuraHapticFeedback

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import btm.m.auraplayer.ui.AuraMotion
import btm.m.auraplayer.ui.statusCapsuleMaterial

import btm.m.auraplayer.ui.WheelLazyColumn

import btm.m.auraplayer.ui.AuraMoreHorizontalIcon
import android.media.AudioManager
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.text.BasicText
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.MainActivity
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.R
import btm.m.auraplayer.audio.usb.UsbExclusiveStatus
import btm.m.auraplayer.data.AppleMusicMotionCoverManager
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.isBilibili
import btm.m.auraplayer.data.isKugou
import btm.m.auraplayer.data.isQq
import btm.m.auraplayer.data.kugouArtworkAt
import btm.m.auraplayer.lyrics.LyricLine
import btm.m.auraplayer.lyrics.PlayerLyricView
import btm.m.auraplayer.lyrics.rememberSpatialGyroTilt
import btm.m.auraplayer.lyrics.scaleSpatialParallaxTilt
import btm.m.auraplayer.playback.lyricScaleMultiplier
import btm.m.auraplayer.spatialcover.SpatialCoverAssets
import btm.m.auraplayer.spatialcover.SpatialCoverManager
import btm.m.auraplayer.spatialcover.SpatialCoverRenderer
import btm.m.auraplayer.spatialcover.SpatialCoverResolveState
import btm.m.auraplayer.spatialcover.SpatialDepthModel
import btm.m.auraplayer.spatialcover.SpatialMattingModel
import btm.m.auraplayer.playback.StreamQuality
import btm.m.auraplayer.playback.SleepTimerEnd
import btm.m.auraplayer.playback.NowPlayingConfig
import btm.m.auraplayer.together.TogetherListenManager
import btm.m.auraplayer.playback.PlayerTheme
import btm.m.auraplayer.playback.GlowProgressStyle
import btm.m.auraplayer.playback.PlayerWeather
import btm.m.auraplayer.playback.CoverAnimation
import btm.m.auraplayer.playback.CoverTheme
import btm.m.auraplayer.ui.*
import btm.m.auraplayer.ui.GlassIconDropdownMenu
import btm.m.auraplayer.ui.navigation.NavigationStyle
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.*
import btm.m.auraplayer.ui.drawAppGlassBackdrop
import btm.m.auraplayer.ui.drawAppGlassPlainBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.materialkolor.palettes.CorePalettes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import androidx.lifecycle.compose.LifecycleResumeEffect
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop as rememberMiuixBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop as miuixLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import kotlin.math.*

private const val PlayerPaddingScale = 1.15f
// 全屏控件从 24% 才开始显现，错开封面/几何形变与控件淡入的峰值；表面玻璃本身仍贯穿全程。
private const val PlayerChromeRevealStart = .24f
internal const val PlayerIconScale = .85f

@Immutable
internal data class PlayerSurfaceStyle(
    val isDark: Boolean = true,
    val activeInk: Color = Color.White,
    val secondaryInk: Color = Color.White.copy(alpha = .85f),
    val glowAccent: Color? = null,
)

internal val LocalPlayerSurfaceStyle = staticCompositionLocalOf { PlayerSurfaceStyle() }

private fun GraphicsLayerScope.setCachedBlur(radiusPx: Float, shape: Shape? = null) {
    if (radiusPx > 0.01f) {
        clip = true
        if (shape != null) this.shape = shape
        renderEffect = if (AuraMotion.reduced) null else sharedBlurEffect(radiusPx)
    } else {
        renderEffect = null
    }
}

private fun GraphicsLayerScope.setPlayerLayerBlur(radius: Dp) {
    val pixels = radius.toPx()
    clip = pixels > 0f
    renderEffect = if (pixels > 0.5f && !AuraMotion.reduced) sharedBlurEffect(pixels) else null
}

/** 无边界模糊：不改变上层 clip/shape，仅在需要时挂上缓存好的 RenderEffect。 */
private fun GraphicsLayerScope.setCachedBlurUnbounded(radius: Dp) {
    val pixels = radius.toPx()
    renderEffect = if (pixels > 0.5f && !AuraMotion.reduced) sharedBlurEffect(pixels) else null
}

/** 在图层阶段解析动态形状并读取状态，避免共享封面圆角在展开时停留在初始轮廓。 */
private fun Modifier.playerDynamicClip(shape: () -> Shape): Modifier = graphicsLayer {
    this.shape = shape()
    clip = true
}

/** Shared geometry for the floating navigation + search envelope and its mini player. */
internal object PlayerNavigationGeometry {
    val outerInset = 14.dp
    val barHeight = (72f * .82f * .95f).dp
    val bottomSpacing = (8f * .82f).dp
    val miniGap = 12.dp
    val miniHeight = 60.dp
    val searchGap = 8.dp
    fun bodyWidth(width: Dp) = width - outerInset * 2 - barHeight - searchGap
}

/**
 * Dock-driven mini player geometry. Kept as a stable provider so PlayerHost's per-frame dock
 * progress is read only by the two small layers that actually need it instead of recomposing
 * the whole FullPlayer tree (metrics, chrome, lyrics, queue overlays) every spring frame.
 */
@Stable
private class PlayerMiniMetrics(
    private val rootWidth: Dp,
    private val dockWidth: Dp,
    private val rootHeight: Dp,
    private val dockHeight: Dp,
    private val fixedWidth: Dp?,
    private val fixedHeight: Dp?,
    private val dockProgress: () -> Float,
) {
    private val dock: Float get() = dockProgress().coerceIn(0f, 1f)
    val width: Dp get() = fixedWidth ?: rootWidth + (dockWidth - rootWidth) * dock
    val height: Dp get() = fixedHeight ?: rootHeight + (dockHeight - rootHeight) * dock
    val controlClearance: Dp get() = 110.dp - 50.dp * dock
    val scale: Float get() = height / PlayerNavigationGeometry.miniHeight
    val coverSize: Dp get() = 44.dp * scale
    val coverX: Dp get() = 12.dp * scale
    val coverY: Dp get() = (height - coverSize) / 2
    /**
     * 迷你态歌名/歌词列起点：始终由封面几何推出（封面右缘 + 10dp 间距），
     * 不再写死 66dp —— 任何宽度/停靠进度下文字都不会压到封面上。
     */
    val textX: Dp get() = coverX + coverSize + 10.dp * scale
    /** 迷你态歌名/歌词列可用宽度：迷你条实际宽度 − 文字起点 − 右侧按钮区。 */
    val textWidth: Dp get() = (width - textX - controlClearance).coerceAtLeast(24.dp)
}

/** 迷你播放器上滑展开的提交阈值：跟手滑过 22% 高度才算展开。 */
private const val MINI_EXPAND_COMMIT = 0.22f

/**
 * 玻璃表面贯穿一镜展开全程，只有完全展开（>=0.999）后才交给不透明播放器底色：
 * 前段 [MORPH_LIVE_GLASS_END]（24%）内使用实时 AGSL/模糊玻璃，随后到 [MORPH_GLASS_MAX_PROGRESS]
 * 由轻量采样玻璃接续（保留真实背景采样、色洗、高光与边缘光），不会切回纯色表面。
 */
private const val MORPH_GLASS_MAX_PROGRESS = 0.999f

/** 横屏普通播放页无操作后降低窗口刷新率的等待时间。 */
private const val PLAYER_IDLE_REFRESH_DELAY_MS = 10_000L

/** 歌词页无触摸后等待片刻再降到 60Hz，避免甩动尾声被切帧。 */
private const val PLAYER_LYRICS_IDLE_DELAY_MS = 1_400L


private data class PlayerMorphSurfaceGeometry(
    val width: Dp,
    val height: Dp,
    val left: Dp,
    val top: Dp,
)

@Composable
private fun PlayerMorphLiquidGlassBackdrop(
    progress: State<Float>,
    backdrop: Backdrop,
    style: String,
    geometryFor: (Float) -> PlayerMorphSurfaceGeometry,
    onBackdrop: (Backdrop) -> Unit,
) {
    val e = progress.value
    val geometry = geometryFor(e)
    val resolved = NavigationBlurredBackdrop(
        backdrop,
        rememberModuleNavigationMaterial(style).blur,
        geometry.width,
        geometry.height,
        Modifier.offset(geometry.left, geometry.top),
    )
    SideEffect { onBackdrop(resolved) }
}

/** 只在该节点内部读取连续 morph 进度，避免整页壳层随逐帧动画重组。 */
@Composable
private fun PlayerMorphGlassBackdropSource(
    progress: State<Float>,
    backdrop: Backdrop,
    style: String,
    geometryFor: (Float) -> PlayerMorphSurfaceGeometry,
    onBackdrop: (Backdrop) -> Unit,
) {
    val mochiAvailable = usesMochiGlass(followAppGlassMaterial = false)
    val liquidActive by remember(progress, style, mochiAvailable) {
        derivedStateOf {
            progress.value < MORPH_LIVE_GLASS_END &&
                style == NavigationStyle.LIQUID_GLASS.preferenceValue &&
                mochiAvailable
        }
    }
    if (liquidActive) {
        PlayerMorphLiquidGlassBackdrop(progress, backdrop, style, geometryFor, onBackdrop)
    } else {
        SideEffect { onBackdrop(backdrop) }
    }
}

/**
 * 前段实时玻璃：只在前 24% 的紧凑尺寸内运行 AGSL 折射/模糊，最后 7% 与轻量玻璃交叉淡出。
 * 与 V3 一样，非交叉窗口不挂 graphicsLayer 透明度层，避免把重型玻璃表面额外做一次离屏合成。
 */
@Composable
private fun PlayerMorphGlassSurface(
    progress: State<Float>,
    backdrop: State<Backdrop>,
    style: String,
    shapeProvider: () -> Shape,
    settledBaseColor: Color,
    navigationBackdrop: MiuixBackdrop?,
    modifier: Modifier = Modifier,
) {
    val e = progress.value.coerceIn(0f, 1f)
    val fading by remember(progress) {
        derivedStateOf { progress.value > MORPH_LITE_GLASS_START }
    }
    val fadeModifier = if (fading) {
        Modifier.graphicsLayer {
            val p = progress.value.coerceIn(0f, 1f)
            alpha = (1f - ((p - MORPH_LITE_GLASS_START) / (MORPH_LIVE_GLASS_END - MORPH_LITE_GLASS_START))
                .coerceIn(0f, 1f))
        }
    } else Modifier
    Box(
        modifier.then(fadeModifier).then(
            Modifier.miniPlayerMaterial(
                backdrop = backdrop.value,
                style = style,
                shape = shapeProvider(),
                expansion = e,
                settledBaseColor = settledBaseColor,
                navigationBackdrop = navigationBackdrop,
            ),
        ),
    )
}

/** 尺寸在 layout 阶段读取，迷你控制层高度随 dock 连续变化时不重组父级。 */
private fun Modifier.playerMiniHeight(height: Density.() -> Dp): Modifier = layout { measurable, constraints ->
    val target = height().roundToPx().coerceIn(constraints.minHeight, constraints.maxHeight)
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.minWidth,
            maxWidth = constraints.maxWidth,
            minHeight = target,
            maxHeight = target,
        ),
    )
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** 将当前屏幕刷新率注入共享帧驱动，避免 60Hz 屏上按 120fps 调度；离开播放器后恢复不限制。 */
@Composable
private fun PlayerFrameRateCapEffect() {
    val view = LocalView.current
    DisposableEffect(view) {
        val displayManager = view.context.getSystemService(android.hardware.display.DisplayManager::class.java)
        fun applyDisplayRate() {
            val hz = runCatching { view.display?.refreshRate ?: 0f }.getOrDefault(0f)
            PlayerFrameDriver.updateDisplayRefreshRate(hz)
        }
        val listener = object : android.hardware.display.DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = applyDisplayRate()
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (view.display?.displayId == displayId) applyDisplayRate()
            }
        }
        val attachListener = object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) = applyDisplayRate()
            override fun onViewDetachedFromWindow(v: android.view.View) = Unit
        }
        view.addOnAttachStateChangeListener(attachListener)
        if (view.isAttachedToWindow) applyDisplayRate()
        runCatching {
            displayManager?.registerDisplayListener(
                listener,
                android.os.Handler(android.os.Looper.getMainLooper()),
            )
        }
        onDispose {
            runCatching { view.removeOnAttachStateChangeListener(attachListener) }
            runCatching { displayManager?.unregisterDisplayListener(listener) }
            PlayerFrameDriver.updateDisplayRefreshRate(0f)
        }
    }
}

@Composable
internal fun PlayerHost(model: AuraViewModel, backdrop: Backdrop, miniVisible: Boolean,
                        navigationBackdrop: MiuixBackdrop?,
                        secondaryProgress: () -> Float = { 0f },
                        chromeExitProgress: () -> Float = { 0f },
                        restoreLyricsRequest: Int = 0,
                        onExpansionProgress: (Float) -> Unit,
                        open: Boolean, onOpenChange: (Boolean) -> Unit, openPage: (String) -> Unit,
                        miniSurfaceVisible: Boolean = true,
                        railStartRect: Rect = Rect.Zero,
                        railMorph: Boolean = false,
                        railInset: Dp = 0.dp) {
    PlayerFrameRateCapEffect()
    val liveSong = model.current
    var retainedSong by remember { mutableStateOf(liveSong) }
    var hostWindowRect by remember { mutableStateOf(Rect.Zero) }
    if (liveSong != null) retainedSong = liveSong
    val song = liveSong ?: retainedSong ?: return
    val rawAppearance by model.app.nowPlaying.state.collectAsStateWithLifecycle()
    // 全局「解除所有帧率限制」由外观设置持有；这里直接读取 Compose 状态以保证即时重组生效。
    val unlockFrameRateLimits = model.app.settings.value.unlockAllFrameRateLimits
    // 全局动效预算：流畅材质下统一关闭高成本连续动效（切歌翻面/转场、视差、天气粒子），
    // 保留静态色彩与布局，避免逐个页面重复判断。
    val smoothMotionBudget = !btm.m.auraplayer.ui.LocalAdvancedMaterialEnabled.current
    val appearance = remember(rawAppearance, smoothMotionBudget) {
        if (!smoothMotionBudget) rawAppearance else rawAppearance.copy(
            coverAnimation = CoverAnimation.DEFAULT,
            coverflowParallax = false,
            tiledParallax = false,
            weather = PlayerWeather.NONE,
        )
    }
    val context = LocalContext.current
    val togetherListenManager = remember(model, context) {
        btm.m.auraplayer.together.TogetherListenManager(context.applicationContext, model)
    }
    DisposableEffect(togetherListenManager, model) {
        val toggleHandler = { togetherListenManager.requestGuestTogglePlayback() }
        val queueNextHandler = { song: btm.m.auraplayer.data.Song ->
            togetherListenManager.requestGuestQueueNext(song)
        }
        val hostSnapshotNotifier = { togetherListenManager.notifyHostStateChanged() }
        val guestBufferingHandler = { buffering: Boolean -> togetherListenManager.notifyGuestBuffering(buffering) }
        model.togetherGuestToggleHandler = toggleHandler
        model.togetherGuestQueueNextHandler = queueNextHandler
        model.togetherHostSnapshotNotifier = hostSnapshotNotifier
        model.togetherGuestBufferingHandler = guestBufferingHandler
        onDispose {
            if (model.togetherGuestToggleHandler === toggleHandler) model.togetherGuestToggleHandler = null
            if (model.togetherGuestQueueNextHandler === queueNextHandler) model.togetherGuestQueueNextHandler = null
            if (model.togetherHostSnapshotNotifier === hostSnapshotNotifier) model.togetherHostSnapshotNotifier = null
            if (model.togetherGuestBufferingHandler === guestBufferingHandler) model.togetherGuestBufferingHandler = null
            togetherListenManager.close()
        }
    }
    val togetherSeamless = model.settings.value
    val mainActivity = remember(context) { context.findMainActivityOrNull() }
    val videoFullscreen = mainActivity?.videoFullscreenActive == true
    val setVideoFullscreen: (Boolean) -> Unit = remember(mainActivity) {
        { enabled -> mainActivity?.setVideoFullscreen(enabled) }
    }
    // 16:9 全屏共享元素转场：记录小封面在窗口里的真实矩形作为起点，全屏层内联覆盖并用进度驱动旋转放大。
    val latestCoverWindowRect = remember { object { var value: Rect = Rect.Zero } }
    var fullscreenSourceWindowRect by remember { mutableStateOf(Rect.Zero) }
    var fullscreenHostWindowRect by remember { mutableStateOf(Rect.Zero) }
    val fullscreenProgress = remember { Animatable(0f) }
    var fullscreenClosing by remember { mutableStateOf(false) }
    DisposableEffect(mainActivity) {
        onDispose { mainActivity?.setVideoFullscreen(false) }
    }
    LaunchedEffect(open, videoFullscreen) {
        if (!open && videoFullscreen) {
            fullscreenProgress.snapTo(0f)
            fullscreenClosing = false
            setVideoFullscreen(false)
        }
    }
    LaunchedEffect(videoFullscreen, song.isBilibili) {
        if (videoFullscreen && !song.isBilibili) {
            fullscreenProgress.snapTo(0f)
            fullscreenClosing = false
            setVideoFullscreen(false)
        }
    }
    val mixVisual by model.app.auraMix.visual.collectAsStateWithLifecycle()
    val nowPlayingConfig by model.app.nowPlaying.state.collectAsStateWithLifecycle()
    LaunchedEffect(nowPlayingConfig.aiWordLyrics) {
        model.syncAiWordLyricsFromSettings(nowPlayingConfig.aiWordLyrics)
    }
    var foreground by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        foreground = true
        onPauseOrDispose { foreground = false }
    }
    val scope = rememberCoroutineScope()
    val openVideoFullscreen: () -> Unit = {
        if (!videoFullscreen) {
            fullscreenSourceWindowRect = latestCoverWindowRect.value
            fullscreenHostWindowRect = hostWindowRect
            fullscreenClosing = false
            setVideoFullscreen(true)
        }
    }
    val closeVideoFullscreen: () -> Unit = {
        if (videoFullscreen && !fullscreenClosing) {
            // 退出前同步一遍当前封面矩形：全屏期间若设备方向变化，返回也能准确缩回当前封面。
            if (latestCoverWindowRect.value.width > 1f) {
                fullscreenSourceWindowRect = latestCoverWindowRect.value
                fullscreenHostWindowRect = hostWindowRect
            }
            fullscreenClosing = true
        }
    }
    LaunchedEffect(videoFullscreen, fullscreenClosing) {
        if (!videoFullscreen) {
            fullscreenClosing = false
            fullscreenProgress.snapTo(0f)
            return@LaunchedEffect
        }
        if (fullscreenClosing) {
            fullscreenProgress.animateTo(0f, AuraMotion.scaledTween(270, easing = FastOutSlowInEasing))
            setVideoFullscreen(false)
            fullscreenClosing = false
        } else {
            fullscreenProgress.snapTo(0f)
            fullscreenProgress.animateTo(1f, AuraMotion.scaledTween(420, easing = FastOutSlowInEasing))
        }
    }
    BackHandler(enabled = videoFullscreen) { closeVideoFullscreen() }
    val expansion = remember { Animatable(if (open) 1f else 0f) }
    // 默认不展开歌词；平板/横屏由下面的 railMorph 分支在每次展开时置 true，手机保持原状。
    var lyricsOpen by rememberSaveable { mutableStateOf(false) }
    // 长按封面强制切到 Coverflow，长按再退出；不影响设置里的封面主题。
    var coverflowForced by rememberSaveable { mutableStateOf(false) }
    var queueOpen by rememberSaveable { mutableStateOf(false) }
    val compactOpen = lyricsOpen || queueOpen
    val lyricProgress = remember { Animatable(if (compactOpen) 1f else 0f) }
    val queueBlend = remember { Animatable(if (queueOpen) 1f else 0f) }
    var gesturing by remember { mutableStateOf(false) }
    var playerSwipeGesturing by remember { mutableStateOf(false) }
    var backExiting by remember { mutableStateOf(false) }
    var playerImmersiveState by remember { mutableStateOf(false) }
    var playerSimulatedAodState by remember { mutableStateOf(false) }
    DisposableEffect(open, foreground, playerSimulatedAodState) {
        model.playerPageVisible = open && foreground
        model.playerAodPolling = playerSimulatedAodState
        onDispose {
            model.playerPageVisible = false
            model.playerAodPolling = false
        }
    }
    var swipeDistance by remember { mutableFloatStateOf(0f) }
    var settlingSwipe by remember { mutableStateOf(false) }
    var lyricMenuOpen by remember { mutableStateOf(false) }
    var actionsOpen by remember { mutableStateOf(false) }
    // 打开「更多」面板时就在后台预热 WebRTC 工厂：通常用户接着点「一起听」时已经初始化完成，
    // 生成邀请/应答不再等待原生加载；不打开该面板则完全不初始化，不增加常驻开销。
    LaunchedEffect(actionsOpen) {
        if (actionsOpen) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                btm.m.auraplayer.together.TogetherWebRtcSession.warmUp(context.applicationContext)
            }
        }
    }
    var biliPagesDialog by remember { mutableStateOf<List<Song>?>(null) }
    var playlistPickerOpen by remember { mutableStateOf(false) }
    var audioOutputOpen by remember { mutableStateOf(false) }
    var audioOutputAnchor by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var togetherListenOpen by remember { mutableStateOf(false) }
    var togetherListenAnchor by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var actionsBusy by remember { mutableStateOf(false) }
    var shareOpening by remember { mutableStateOf(false) }
    // 倍速/定时等临时提示由播放页顶层持有：面板内滚动不会带走它；面板打开时只在面板顶部显示，
    // 关闭面板后胶囊才在歌名歌手右侧出现，并从那之后开始计时，避免面板停留把提示耗尽。
    var playerHintVisible by remember { mutableStateOf(false) }
    var playerHintText by remember { mutableStateOf("") }
    var playerHintSeq by remember { mutableIntStateOf(0) }
    val showPlayerHint: (String) -> Unit = remember {
        { text ->
            playerHintText = text
            playerHintVisible = true
            playerHintSeq++
        }
    }
    LaunchedEffect(playerHintSeq, playerHintVisible, actionsOpen, lyricsOpen, queueOpen, open) {
        if (!playerHintVisible || actionsOpen || lyricsOpen || queueOpen || !open) return@LaunchedEffect
        delay(2200)
        playerHintVisible = false
    }
    LaunchedEffect(lyricsOpen, queueOpen, open) {
        if (!open || lyricsOpen || queueOpen) playerHintVisible = false
    }
    val lyricShareTransition = LocalLyricShareTransition.current
    val miniSwipeOffset = remember { Animatable(0f) }
    val miniDrag = remember { MiniPlayerDragState() }
    val onLyricsToggle = remember { { lyricsOpen = !lyricsOpen; queueOpen = false } }
    val onQueueToggle = remember { { queueOpen = !queueOpen; lyricsOpen = false } }
    val onMoreActions = remember { { actionsOpen = true } }
    // 长按封面：切到 Coverflow（并把歌词收起来给它留出整块舞台），长按再退出。
    // 平板上同时挂着两层封面（沉浸层 + 共享层），一次长按会被两层手势各收一次，
    // 直接取反就会出现「按下去先开 Coverflow 又立刻关掉」的空转，所以加一道时间窗去重。
    var coverLongPressAt by remember { mutableLongStateOf(0L) }
    val railMorphNow by rememberUpdatedState(railMorph)
    // 退出 Coverflow：平板横屏回到歌词页；手机/竖屏回到普通封面，不默认开歌词或队列。
    val exitCoverflow: () -> Unit = remember {
        {
            coverflowForced = false
            if (railMorphNow) {
                lyricsOpen = true
                queueOpen = false
            } else {
                lyricsOpen = false
                queueOpen = false
            }
        }
    }
    val onCoverLongPress: () -> Unit = remember {
        {
            val now = android.os.SystemClock.uptimeMillis()
            if (now - coverLongPressAt <= 400L) return@remember
            coverLongPressAt = now
            if (coverflowForced) {
                exitCoverflow()
            } else {
                coverflowForced = true
                lyricsOpen = false
                queueOpen = false
            }
            context.takeIf { it is android.app.Activity }?.let { activity ->
                (activity as android.app.Activity).window.decorView.performAuraHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS,
                )
            }
        }
    }
    LaunchedEffect(open, gesturing, shareOpening) {
        // 展开/收起速率与手机端统一在 240，避免平板上「一按就弹到底」的突兀感。
        if (!gesturing && !shareOpening) expansion.animateTo(if (open) 1f else 0f, spring(dampingRatio = .86f, stiffness = 240f, visibilityThreshold = .0002f))
    }
    // 平板/横屏：每次展开全屏播放器都从歌词页开始（用户手动收起后不会再被弹回来）。
    LaunchedEffect(open) {
        if (railMorph && !open) {
            // 收回迷你播放器时清掉长按进入的 Coverflow 强制态，
            // 否则下次点开迷你播放器仍停在 Coverflow 舞台。
            coverflowForced = false
            lyricsOpen = false
            queueOpen = false
        } else if (open && railMorph && !coverflowForced) {
            lyricsOpen = true
            queueOpen = false
        }
    }
    LaunchedEffect(compactOpen, shareOpening) {
        if (!gesturing && !shareOpening) lyricProgress.animateTo(if (compactOpen) 1f else 0f, spring(.86f, 280f, visibilityThreshold = .0005f))
    }
    LaunchedEffect(queueOpen, lyricsOpen) {
        queueBlend.animateTo(if (queueOpen) 1f else 0f, AuraMotion.scaledTween(280, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(restoreLyricsRequest) {
        if (restoreLyricsRequest > 0) {
            lyricsOpen = true
            queueOpen = false
        }
    }
    fun back() {
        // 平板：全屏就一直带着歌词/列表，返回直接收回成迷你播放器，
        // 不再落到「没歌词也没列表」那个裸控制层形态。
        if (railMorph) { lyricsOpen = false; queueOpen = false; onOpenChange(false) }
        else if (compactOpen) { lyricsOpen = false; queueOpen = false }
        else onOpenChange(false)
    }
    BackHandler(open && !videoFullscreen && !model.settings.value.predictive && !lyricMenuOpen && !actionsBusy && !shareOpening) { back() }
    PredictiveBackHandler(enabled = open && !videoFullscreen && model.settings.value.predictive && !lyricMenuOpen && !actionsBusy && !shareOpening && swipeDistance == 0f && !settlingSwipe) { events ->
        val secondary = compactOpen && !railMorph
        val target = if (secondary) lyricProgress else expansion
        val start = target.value
        gesturing = true
        if (!secondary) backExiting = true
        try {
            events.collect { event -> target.snapTo(start * (1f - event.progress.coerceIn(0f, model.settings.value.maxBackProgress))) }
            target.animateTo(0f, AuraMotion.scaledTween(220, easing = FastOutSlowInEasing))
            if (secondary) { lyricsOpen = false; queueOpen = false } else onOpenChange(false)
        } catch (cancel: CancellationException) {
            scope.launch { target.animateTo(1f, spring(.88f, 320f)) }
        } finally { gesturing = false; backExiting = false }
    }
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val miniColor = if (dark) Color.White else Color.Black
    val style = model.settings.value.navigation
    val colorStyle = LocalAuraColorStyle.current
    val playerBackdrop = rememberLayerBackdrop()
    val miuixBackdrop = rememberMiuixBackdropSource(playerBackdrop)
    val isMaterialTheme = appearance.theme == PlayerTheme.MATERIAL
    val isOneTheme = appearance.theme == PlayerTheme.ONE
    val lyricThemeActiveOnScreen = appearance.lyricTheme != btm.m.auraplayer.playback.LyricTheme.BLUR && lyricsOpen && !queueOpen
    val effectivePlayerDark = appearance.resolveDarkTheme(dark) || lyricThemeActiveOnScreen
    val coverSeed = rememberPlayerArtworkColorSeed(song.artwork, useOklab = colorStyle.isOklab)
    val coverPalette = remember(coverSeed) { monetCorePalettes(coverSeed) }
    val oklabAmbient = remember(colorStyle, coverSeed, effectivePlayerDark) {
        if (colorStyle.isOklab) {
            OklabThemeEngine.generatePlayerAmbient(coverSeed, effectivePlayerDark, colorStyle.palette)
        } else null
    }
    val expressive = rememberPlayerExpressiveColors(
        seed = coverSeed,
        isDark = effectivePlayerDark,
        useOklab = colorStyle.isOklab,
        paletteIndex = colorStyle.palette,
    )
    val activeExpressive = if (isMaterialTheme) expressive else null
    val oneUiColors = rememberPlayerOneUiColors(
        seed = coverSeed,
        isDark = effectivePlayerDark,
        useOklab = colorStyle.isOklab,
        paletteIndex = colorStyle.palette,
    )
    val activeOneUi = if (isOneTheme) oneUiColors else null
    val resolvedMenuTint = oklabAmbient?.menuTint ?: Color(coverPalette.secondary.tone(if (effectivePlayerDark) 20 else 95))
    val baseActiveInk = oklabAmbient?.activeInk ?: if (effectivePlayerDark) Color.White else Color(coverPalette.neutral.tone(10))
    val baseSecondaryInk = oklabAmbient?.secondaryInk ?: if (effectivePlayerDark) Color.White.copy(alpha = .85f) else Color(coverPalette.neutral.tone(32)).copy(alpha = .88f)
    val surfaceStyle = PlayerSurfaceStyle(
        isDark = effectivePlayerDark,
        activeInk = activeExpressive?.activeInk ?: activeOneUi?.text ?: baseActiveInk,
        secondaryInk = activeExpressive?.secondaryInk ?: activeOneUi?.subText ?: baseSecondaryInk,
        glowAccent = oklabAmbient?.glowAccent,
    )
    val shareActive = lyricShareTransition?.active == true
    val shareProgress = if (shareActive) lyricShareTransition.progress.coerceIn(0f, 1f) else 0f
    val shareBgAlpha = if (shareActive) 1f - lyricShareSmoothStep(0f, .86f, shareProgress) else 1f
    val shareBgBlur = if (shareActive) (shareProgress * 28f).dp else 0.dp
    var amMotionFile by remember(song.key, appearance.appleMusicAnimatedCover) {
        mutableStateOf(
            if (appearance.appleMusicAnimatedCover) {
                AppleMusicMotionCoverManager.peekCachedFile(context, song)
            } else {
                null
            },
        )
    }
    LaunchedEffect(
        song.key,
        song.title,
        song.artist,
        song.album,
        song.albumArtist,
        song.duration,
        appearance.appleMusicAnimatedCover,
    ) {
        if (!appearance.appleMusicAnimatedCover || song.title.isBlank()) {
            amMotionFile = null
            return@LaunchedEffect
        }
        val cached = AppleMusicMotionCoverManager.peekCachedFile(context, song)
        if (cached != null) {
            amMotionFile = cached
            return@LaunchedEffect
        }
        if (btm.m.auraplayer.playback.PlaybackPreferences(context).wifiOnlyMotionCover &&
            btm.m.auraplayer.data.NetworkTrafficPolicy.isMetered(context)
        ) {
            amMotionFile = null
            return@LaunchedEffect
        }
        amMotionFile = null
        kotlinx.coroutines.delay(350L)
        amMotionFile = AppleMusicMotionCoverManager.resolve(
            context = context,
            song = song,
            activePlayingPath = amMotionFile?.absolutePath,
        )
    }
    val amMotionPath = if (appearance.appleMusicAnimatedCover && mixVisual == null) {
        amMotionFile?.takeIf { it.isFile && it.length() > 0L }?.absolutePath
    } else {
        null
    }
    // Bilibili 视频封面静音循环播放，并跟随 audio 进度/暂停同步；
    // 沉浸式/动态封面或 16:9 B 站封面样式（手动选择或自动切换开启）时解析视频流。
    val wantBilibiliMotion = song.isBilibili && (
        appearance.immersiveCover ||
            appearance.appleMusicAnimatedCover ||
            appearance.coverTheme == CoverTheme.BILIBILI ||
            appearance.bilibiliAutoCover16x9
        )
    var bilibiliMotionUrl by remember(song.key) { mutableStateOf<String?>(null) }
    var bilibiliMotionResolving by remember(song.key) { mutableStateOf(false) }
    LaunchedEffect(song.key, wantBilibiliMotion) {
        if (!wantBilibiliMotion) {
            bilibiliMotionUrl = null
            bilibiliMotionResolving = false
            return@LaunchedEffect
        }
        bilibiliMotionUrl = null
        bilibiliMotionResolving = true
        try {
            bilibiliMotionUrl = model.bilibiliCoverVideoUrl(song)
        } finally {
            bilibiliMotionResolving = false
        }
    }
    val spatialCoverEligible = shouldShowSpatialCoverButton(
        spatialCoverEnabled = appearance.spatialCover,
        appleMusicAnimatedCoverEnabled = appearance.appleMusicAnimatedCover,
        motionVideoPath = amMotionPath,
    )
    val selectedDepthModel = SpatialDepthModel.byId(appearance.spatialCoverDepthModel)
    val selectedMattingModel = SpatialMattingModel.byId(appearance.spatialCoverMattingModel)
    var spatialCoverRequested by remember(song.key, spatialCoverEligible, selectedDepthModel, selectedMattingModel) {
        mutableStateOf(false)
    }
    var spatialCoverState by remember(song.key, spatialCoverEligible, selectedDepthModel, selectedMattingModel) {
        mutableStateOf<SpatialCoverResolveState>(SpatialCoverResolveState.Idle)
    }
    LaunchedEffect(song.artwork, spatialCoverEligible, selectedDepthModel, selectedMattingModel, spatialCoverRequested) {
        if (!spatialCoverEligible || !spatialCoverRequested || song.artwork.isBlank()) {
            spatialCoverState = SpatialCoverResolveState.Idle
            return@LaunchedEffect
        }
        SpatialCoverManager.resolve(
            context = context,
            artworkUri = song.artwork,
            depthModel = selectedDepthModel,
            mattingModel = selectedMattingModel,
            songTitle = song.title,
            songArtist = song.artist,
            songAlbum = song.album,
            songAlbumArtist = song.albumArtist,
            onState = { state ->
                spatialCoverState = state
                when (state) {
                    is SpatialCoverResolveState.MissingModels -> {
                        spatialCoverRequested = false
                        Toast.makeText(
                            context,
                            tr("spatial_models_missing_toast", "请先下载 ONNX Runtime 运行库与空间模型"),
                            Toast.LENGTH_SHORT,
                        ).show()
                        onOpenChange(false)
                        openPage("spatial_cover_downloads")
                    }
                    is SpatialCoverResolveState.Failed -> {
                        spatialCoverRequested = false
                        Toast.makeText(context, state.message, Toast.LENGTH_SHORT).show()
                    }
                    else -> Unit
                }
            },
        )
    }
    val layout = LocalAuraLayout.current
    val hostEffectiveCoverTheme = btm.m.auraplayer.playback.resolveConfiguredCoverTheme(
        appearance.coverTheme,
        song.isBilibili,
        appearance.bilibiliAutoCover16x9,
    )
    val hostActiveCoverTheme = if (coverflowForced) {
        CoverTheme.COVERFLOW
    } else {
        resolveActiveCoverTheme(
            hostEffectiveCoverTheme,
            isLandscapePlayerLayout(layout.width.dp, layout.height.dp),
            appearance.landscapeAutoCoverflow && !(videoFullscreen && song.isBilibili),
        )
    }
    val stageGyroParallaxActive = open && foreground && !compactOpen && !shareActive && !playerSimulatedAodState && (
        (hostActiveCoverTheme == CoverTheme.COVERFLOW && appearance.coverflowParallax) ||
            (hostActiveCoverTheme == CoverTheme.TILED && appearance.tiledParallax)
        )
    val spatialLyricsActive = appearance.spatialLyrics && open && foreground && lyricsOpen && !queueOpen && !shareActive && !playerSimulatedAodState
    val spatialCoverActive = spatialCoverEligible && spatialCoverRequested &&
        spatialCoverState is SpatialCoverResolveState.Ready && open && foreground && !compactOpen && !shareActive && !playerSimulatedAodState
    val spatialActive = spatialLyricsActive || spatialCoverActive || stageGyroParallaxActive
    // 歌词页期间舞台暂时隐藏，但传感器保持注册：切回封面时可直接恢复 60/120Hz 视差，
    // 避免反复注销/重注册导致部分机型锁定或丢帧。
    val spatialSensorEnabled = open && foreground && !shareActive && !playerSimulatedAodState && (
        stageGyroParallaxActive ||
            (hostActiveCoverTheme == CoverTheme.COVERFLOW && appearance.coverflowParallax) ||
            (hostActiveCoverTheme == CoverTheme.TILED && appearance.tiledParallax) ||
            appearance.spatialLyrics || spatialCoverEligible
        )
    val spatialTilt = rememberSpatialGyroTilt(
        enabled = spatialActive,
        keepSensorRegistered = spatialSensorEnabled,
    )
    val canPrepareBackground = foreground && miniVisible && !open
    var prepareBackground by remember { mutableStateOf(false) }
    LaunchedEffect(canPrepareBackground) {
        if (canPrepareBackground && !prepareBackground) {
            delay(300)
            prepareBackground = true
        }
    }
    val hostAlpha by animateFloatAsState(if (miniVisible || open) 1f else 0f, AuraMotion.scaledTween(280, easing = FastOutSlowInEasing), label = "playerHostVisibility")
    val chromeExitDistance = PlayerNavigationGeometry.barHeight +
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { hostWindowRect = it.boundsInWindow() }.graphicsLayer {
        val exit = chromeExitProgress() * (1f - expansion.value)
        alpha = hostAlpha * (1f - exit)
        translationY = (1f - hostAlpha) * 18.dp.toPx() + exit * chromeExitDistance.toPx()
        // 退场只做位移/淡出，不再对迷你播放器玻璃层逐帧生成 RenderEffect 模糊。
        renderEffect = null
    }) {
        val screenWidth = maxWidth; val screenHeight = maxHeight
        val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val metrics = PlayerNavigationGeometry
        val screenCorner = rememberBottomScreenCornerRadius(0.dp)
        val density = LocalDensity.current
        val densityScale = density.density
        val screenWidthPx = with(density) { screenWidth.toPx() }
        val miniThresholdPx = with(density) { 42.dp.toPx() }
        val dockNow: () -> Float = { secondaryProgress().coerceIn(0f, 1f) }
        fun miniHeightAt(dock: Float) = lerp(metrics.miniHeight, metrics.barHeight, dock)
        fun miniWidthAt(dock: Float) = lerp(screenWidth - metrics.outerInset * 2, metrics.bodyWidth(screenWidth), dock)
        val railSource = railMorph && railStartRect.width > 0f && hostWindowRect.width > 0f
        val sourceLeft = if (railSource) with(density) { (railStartRect.left - hostWindowRect.left).toDp() } else 0.dp
        val sourceTop = if (railSource) with(density) { (railStartRect.top - hostWindowRect.top).toDp() } else 0.dp
        fun morphMiniWidthAt(dock: Float) = if (railSource) with(density) { railStartRect.width.toDp() } else miniWidthAt(dock)
        fun morphMiniHeightAt(dock: Float) = if (railSource) with(density) { railStartRect.height.toDp() } else miniHeightAt(dock)
        val miniMetrics = remember(screenWidth, railSource, railStartRect, secondaryProgress) {
            PlayerMiniMetrics(
                rootWidth = screenWidth - metrics.outerInset * 2,
                dockWidth = metrics.bodyWidth(screenWidth),
                rootHeight = metrics.miniHeight,
                dockHeight = metrics.barHeight,
                fixedWidth = if (railSource) with(density) { railStartRect.width.toDp() } else null,
                fixedHeight = if (railSource) with(density) { railStartRect.height.toDp() } else null,
                dockProgress = secondaryProgress,
            )
        }
        val settledOpen = open && !gesturing && !settlingSwipe && !playerSwipeGesturing && !backExiting &&
            !expansion.isRunning && miniDrag.axis != MiniPlayerDragAxis.EXPAND
        val rootMiniY = screenHeight - nav - metrics.bottomSpacing - metrics.barHeight - metrics.miniGap - metrics.miniHeight
        val dockMiniY = screenHeight - nav - metrics.bottomSpacing - metrics.barHeight
        val navigationOffset = model.settings.value.navigationOffsetDp.dp
        fun miniYAt(dock: Float) = lerp(rootMiniY, dockMiniY, dock) - navigationOffset
        fun swipeRangeFor(dock: Float) = with(density) {
            (miniYAt(dock) - miniHeightAt(dock) / 2).toPx().coerceAtLeast(1f)
        }
        fun surfaceGeometryAt(e: Float): PlayerMorphSurfaceGeometry {
            val dock = dockNow()
            val miniWidth = miniWidthAt(dock)
            val miniHeight = miniHeightAt(dock)
            val miniY = miniYAt(dock)
            val morphMiniWidth = morphMiniWidthAt(dock)
            val morphMiniHeight = morphMiniHeightAt(dock)
            val left = when {
                // 起点在左栏胶囊，终点铺满屏幕。左右/上下都要跟着 e 一起插值：
                // 只插值宽高会让整块始终贴着胶囊左上角，长到全屏时再猛地归零，看起来就是“顿一下才全屏”。
                railSource -> lerp(sourceLeft, 0.dp, e)
                !railSource -> metrics.outerInset * (1f - e)
                else -> 0.dp
            }
            val top = when {
                railSource -> lerp(sourceTop, 0.dp, e)
                !railSource -> miniY * (1f - e)
                else -> 0.dp
            }
            val width = when {
                railSource -> lerp(morphMiniWidth, screenWidth, e)
                !railSource -> lerp(miniWidth, screenWidth, e)
                else -> screenWidth
            }
            val height = when {
                railSource -> lerp(morphMiniHeight, screenHeight, e)
                !railSource -> lerp(miniHeight, screenHeight, e)
                else -> screenHeight
            }
            return PlayerMorphSurfaceGeometry(width, height, left, top)
        }
        val swipeRangeNow: () -> Float = { swipeRangeFor(dockNow()) }
        val morphProgress = remember(railSource, railStartRect, screenWidth, screenHeight, navigationOffset, densityScale, secondaryProgress) {
            derivedStateOf {
                val range = swipeRangeFor(dockNow())
                val dragProgress = if (miniDrag.axis == MiniPlayerDragAxis.EXPAND) miniDrag.progress else null
                // 迷你播放器、跟手拖拽与返回下滑共用同一条展开时间轴。
                playerExpansionProgress(expansion.value, dragProgress, swipeDistance, range)
            }
        }
        // 只把跨阈值布尔值读进组合期；连续 progress 交给 layout/graphicsLayer/composed 修饰符节点读取。
        val backgroundVisible by remember(morphProgress) { derivedStateOf { morphProgress.value > 0f } }
        val miniControlLayerVisible by remember(morphProgress, miniSurfaceVisible) {
            derivedStateOf { miniSurfaceVisible && morphProgress.value < .34f }
        }
        val hideWhenCollapsed by remember(expansion, miniSurfaceVisible) {
            derivedStateOf { !miniSurfaceVisible && expansion.value <= .05f }
        }
        val shareBgAlphaState = rememberUpdatedState(shareBgAlpha)
        val shareBgBlurState = rememberUpdatedState(shareBgBlur)
        val backgroundModifier = remember(playerBackdrop, miuixBackdrop) {
            Modifier.fillMaxSize().graphicsLayer {
                alpha = morphProgress.value * shareBgAlphaState.value
                val blurPx = shareBgBlurState.value.toPx()
                if (blurPx > 0.01f) {
                    clip = true
                    renderEffect = if (AuraMotion.reduced) null else sharedBlurEffect(blurPx)
                } else {
                    renderEffect = null
                }
            }.layerBackdrop(playerBackdrop)
        }
        // Publish the actual morph, including drag/predictive back and cancelled gestures.
        // The shell blurs its own page layers so shared artwork/metadata stay sharp.
        val latestExpansionProgress by rememberUpdatedState(onExpansionProgress)
        LaunchedEffect(morphProgress, shareProgress) {
            snapshotFlow { morphProgress.value }.collect { value ->
                latestExpansionProgress(value * (1f - shareProgress))
            }
        }
        fun settleSwipe(velocity: Float, cancelled: Boolean) {
            val releaseRange = swipeRangeNow()
            val releaseExpansion = playerExpansionProgress(expansion.value, null, swipeDistance, releaseRange)
            val dismiss = !cancelled && PlayerDismissGesture.shouldDismiss(swipeDistance / densityScale,
                velocity / densityScale, screenHeight.value)
            settlingSwipe = true
            scope.launch {
                try {
                    expansion.snapTo(releaseExpansion)
                    swipeDistance = 0f
                    expansion.animateTo(if (dismiss) 0f else 1f, spring(.88f, 320f, visibilityThreshold = .0005f))
                    if (dismiss) onOpenChange(false)
                } finally { settlingSwipe = false; gesturing = false; playerSwipeGesturing = false }
            }
        }
        val targetPlayerBaseColor = resolvePlayerBaseColor(
            appearance.theme, appearance.materialBackground, coverPalette, effectivePlayerDark,
            activeExpressive, activeOneUi, oklabAmbient?.surface,
        )
        // 切歌时基底色与封面、主题背景同走 TrackChangeMs，避免表面颜色先跳变。
        val playerBaseColor by animateColorAsState(
            targetValue = targetPlayerBaseColor,
            animationSpec = AuraMotion.scaledTween(AuraMotion.TrackChangeMs),
            label = "playerBaseColor",
        )
        val settledFullScreenState = remember(morphProgress, open, playerSwipeGesturing, backExiting, settlingSwipe, expansion, miniDrag) {
            derivedStateOf {
                open && !playerSwipeGesturing && !backExiting && !settlingSwipe &&
                    !expansion.isRunning && miniDrag.axis != MiniPlayerDragAxis.EXPAND && morphProgress.value >= .999f
            }
        }
        val settledFullScreen by settledFullScreenState
        val restingCornerState = animateDpAsState(if (settledFullScreen) 0.dp else screenCorner,
            animationSpec = if (settledFullScreen) AuraMotion.scaledTween(180, easing = FastOutSlowInEasing) else snap(),
            label = "playerRestingCorner")
        val morphGlassBackdrop = remember { mutableStateOf(backdrop) }
        PlayerMorphGlassBackdropSource(
            progress = morphProgress,
            backdrop = backdrop,
            style = style,
            geometryFor = { e -> surfaceGeometryAt(e) },
            onBackdrop = { morphGlassBackdrop.value = it },
        )
        val materialContainer = MiuixTheme.colorScheme.surfaceContainer
        val advancedMaterial = LocalAdvancedMaterialEnabled.current
        val shaderSupported = remember { isRuntimeShaderSupported() }
        val morphSurfaceOptimized = style == NavigationStyle.SMOOTH.preferenceValue ||
            style == NavigationStyle.SOFT_GLASS.preferenceValue ||
            style == NavigationStyle.HYPER_OS.preferenceValue ||
            style == NavigationStyle.LIQUID_GLASS.preferenceValue
        val morphGlassTier = glassRenderTier(style, advancedMaterial, shaderSupported)
        val morphGlassEnabled = when (style) {
            NavigationStyle.SOFT_GLASS.preferenceValue -> morphGlassTier == GlassRenderTier.REALTIME
            NavigationStyle.HYPER_OS.preferenceValue -> morphGlassTier == GlassRenderTier.REALTIME && navigationBackdrop != null
            NavigationStyle.LIQUID_GLASS.preferenceValue -> morphGlassTier == GlassRenderTier.REALTIME
            else -> false
        }
        val morphLiteGlassAvailable = morphSurfaceOptimized && morphGlassTier != GlassRenderTier.NONE &&
            style != NavigationStyle.SMOOTH.preferenceValue
        val morphLiteGlassStart = if (morphGlassEnabled) MORPH_LITE_GLASS_START else MORPH_LITE_GLASS_FALLBACK_START
        val morphLiveGlassPhase by remember(
            morphProgress, morphGlassEnabled, shareActive, miniSurfaceVisible, railSource,
        ) {
            derivedStateOf {
                if (!morphGlassEnabled) return@derivedStateOf false
                val e = morphProgress.value
                val railMorphing = railSource && e > .001f
                val transparentPhase = !miniSurfaceVisible && !railMorphing && e < .34f
                e < MORPH_LIVE_GLASS_END && !transparentPhase && !(shareActive && e > .995f)
            }
        }
        val morphLiteGlassPhase by remember(
            morphProgress, morphLiteGlassAvailable, morphLiteGlassStart, shareActive, miniSurfaceVisible, railSource,
        ) {
            derivedStateOf {
                if (!morphLiteGlassAvailable) return@derivedStateOf false
                val e = morphProgress.value
                val railMorphing = railSource && e > .001f
                val transparentPhase = !miniSurfaceVisible && !railMorphing && e < .34f
                e >= morphLiteGlassStart && e < MORPH_GLASS_MAX_PROGRESS &&
                    !transparentPhase && !(shareActive && e > .995f)
            }
        }
        fun surfaceCornerRadius(e: Float): Dp = if (settledFullScreenState.value) {
            restingCornerState.value
        } else {
            val dock = dockNow()
            playerMorphCornerRadius(
                e,
                if (railSource) morphMiniWidthAt(dock) / 2 else miniHeightAt(dock) / 2,
                screenCorner,
            )
        }
        val morphShapeProvider: () -> Shape = {
            val radius = surfaceCornerRadius(morphProgress.value)
            if (radius <= 0.dp) RectangleShape else RoundedCornerShape(radius)
        }
        val surfaceModifier = if (morphSurfaceOptimized) {
            Modifier
                .offset {
                    val geometry = surfaceGeometryAt(morphProgress.value)
                    IntOffset(geometry.left.roundToPx(), geometry.top.roundToPx())
                }
                .layout { measurable, constraints ->
                    val geometry = surfaceGeometryAt(morphProgress.value)
                    val targetWidth = geometry.width.roundToPx().coerceAtLeast(1)
                    val targetHeight = geometry.height.roundToPx().coerceAtLeast(1)
                    val placeable = measurable.measure(Constraints.fixed(targetWidth, targetHeight))
                    layout(targetWidth, targetHeight) { placeable.place(0, 0) }
                }
                .graphicsLayer {
                    // 外层图层不裁切：玻璃表面自带的投影需要画到胶囊边界之外。
                    // 内容裁切下沉到内层 Box，避免把迷你播放器的阴影一起裁掉。
                    shape = morphShapeProvider()
                    clip = false
                }
                .drawBehind {
                    val e = morphProgress.value.coerceIn(0f, 1f)
                    val skipSurface = shareActive && e > .995f
                    val railMorphing = railSource && e > .001f
                    val transparentPhase = !miniSurfaceVisible && !railMorphing && e < .34f
                    if (!skipSurface && !transparentPhase) {
                        val liteGlassActive = morphLiteGlassAvailable && e >= morphLiteGlassStart &&
                            e < MORPH_GLASS_MAX_PROGRESS && !transparentPhase && !skipSurface
                        val color = when {
                            settledFullScreenState.value -> playerBaseColor
                            liteGlassActive -> Color.Transparent
                            !morphGlassEnabled || e >= MORPH_GLASS_MAX_PROGRESS -> {
                                val base = lerp(materialContainer, playerBaseColor, e)
                                if (style == NavigationStyle.SMOOTH.preferenceValue) base.copy(alpha = .88f) else base
                            }
                            else -> Color.Transparent
                        }
                        if (color.alpha > 0f) {
                            val radius = surfaceCornerRadius(e)
                            if (radius <= 0.dp) {
                                drawRect(color)
                            } else {
                                drawRoundRect(color = color, cornerRadius = CornerRadius(radius.toPx()))
                            }
                        }
                    }
                }
        } else {
            Modifier.composed {
                val currentE = morphProgress.value
                val dock = dockNow()
                val miniHeight = miniHeightAt(dock)
                val morphMiniWidth = morphMiniWidthAt(dock)
                val geometry = surfaceGeometryAt(currentE)
                val radius = if (settledFullScreen) restingCornerState.value else playerMorphCornerRadius(
                    currentE,
                    // Rail 模式下起点是左栏那颗竖胶囊，起点圆角取胶囊宽度的一半才能无缝接上。
                    if (railSource) morphMiniWidth / 2 else miniHeight / 2,
                    screenCorner,
                )
                val shape = if (radius <= 0.dp) RectangleShape else RoundedCornerShape(radius)
                val surfaceGlass = morphGlassBackdrop.value
                // Rail 模式收起时不画自己的迷你面（那一份由左栏胶囊承担）；一旦开始展开就立刻接管玻璃，
                // 否则左栏胶囊淡出后下面是一块没有材质的透明矩形。
                val railMorphing = railSource && currentE > .001f
                Modifier
                    .offset(geometry.left, geometry.top)
                    .size(geometry.width, geometry.height)
                    .then(when {
                        shareActive && currentE > .995f -> Modifier
                        settledFullScreen -> Modifier.background(playerBaseColor, shape)
                        !miniSurfaceVisible && !railMorphing && currentE < .34f -> Modifier.background(Color.Transparent)
                        else -> Modifier.miniPlayerMaterial(
                            surfaceGlass, style, shape, currentE, playerBaseColor, navigationBackdrop = navigationBackdrop,
                        )
                    })
                    .clip(shape)
            }
        }
        Box(
            surfaceModifier
            .playerMiniDragGesture(enabled = miniSurfaceVisible && !open && !settlingSwipe && !shareOpening,
                allowTrackSwipe = appearance.swipeTracks && !model.togetherGuestReadOnly,
                onStart = { axis ->
                    miniDrag.begin(axis, expansion.value)
                    if (axis == MiniPlayerDragAxis.EXPAND) gesturing = true
                },
                onDelta = { delta ->
                    if (!settlingSwipe) {
                        // 直接跟手拖到全屏：不设 55% 中途吸附，也不会在 34% 高度被截断回弹。
                        miniDrag.update(delta, swipeRangeNow(), screenWidthPx)
                    }
                },
                onEnd = { released ->
                    if (settlingSwipe) return@playerMiniDragGesture
                    if (miniDrag.axis == MiniPlayerDragAxis.EXPAND) {
                        val releaseProgress = miniDrag.progress
                        settlingSwipe = true
                        scope.launch {
                            try {
                                // Transfer the exact visual progress before clearing the gesture.
                                expansion.snapTo(releaseProgress)
                                miniDrag.reset()
                                // 跟手拖动要过阈值才展开：滑过约 1/5 高度就吸附到播放器，
                                // 不到阈值松手回弹成迷你条，避免轻轻一蹭就全屏。
                                // 默认松手后过 22% 就展开；如果手势被外部中断但已经拖过一半，
                                // 也按展开处理，避免用户明明拖到一半却突然缩回去。
                                val commit = releaseProgress >= MINI_EXPAND_COMMIT &&
                                    (released || releaseProgress >= 0.5f)
                                if (commit) onOpenChange(true)
                                // 没过阈值就回弹为迷你条；过了才吸附到全屏，形成"有阻尼的吸附"手感。
                                expansion.animateTo(if (commit || open) 1f else 0f, spring(.86f, 440f))
                            } finally {
                                miniDrag.reset()
                                settlingSwipe = false
                                gesturing = false
                            }
                        }
                    } else if (miniDrag.axis == MiniPlayerDragAxis.TRACK) {
                        val offset = miniSwipeOffset.value + miniDrag.horizontalOffset
                        val changeTrack = released && abs(offset) > miniThresholdPx && !model.togetherGuestReadOnly
                        val direction = if (offset < 0f) 1 else -1
                        scope.launch {
                            try {
                                miniSwipeOffset.snapTo(offset)
                                miniDrag.reset()
                                if (changeTrack) {
                                    // 只滑出 26% 宽度：整屏横飞一来幅度过大，二来 180ms 太快，观感很生硬。
                                    miniSwipeOffset.animateTo(
                                        direction * screenWidthPx * .26f,
                                        AuraMotion.scaledTween(240, easing = FastOutSlowInEasing),
                                    )
                                    if (direction > 0) model.next() else model.previous()
                                    miniSwipeOffset.snapTo(direction * screenWidthPx * .18f)
                                    miniSwipeOffset.animateTo(0f, AuraMotion.scaledTween(260, easing = FastOutSlowInEasing))
                                } else {
                                    miniSwipeOffset.animateTo(0f, spring(dampingRatio = .9f, stiffness = 300f))
                                }
                            } finally {
                                miniDrag.reset()
                                miniSwipeOffset.snapTo(0f)
                            }
                        }
                    }
                })) {
            if (morphSurfaceOptimized && morphLiveGlassPhase) {
                PlayerMorphGlassSurface(
                    progress = morphProgress,
                    backdrop = morphGlassBackdrop,
                    style = style,
                    shapeProvider = morphShapeProvider,
                    settledBaseColor = playerBaseColor,
                    navigationBackdrop = navigationBackdrop,
                    modifier = Modifier.matchParentSize(),
                )
            }
            if (morphSurfaceOptimized && morphLiteGlassPhase) {
                Box(
                    Modifier.matchParentSize().morphLiteGlassSurface(
                        progress = morphProgress,
                        backdrop = backdrop,
                        shapeProvider = morphShapeProvider,
                        settledBaseColor = playerBaseColor,
                        style = style,
                        startProgress = morphLiteGlassStart,
                    ),
                )
            }
            // Full content keeps its final measurement during the morph; only the container changes.
            // 裁切放在内层：外层留给玻璃表面投影，避免迷你播放器阴影被全屏播放器内容层裁掉。
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        shape = morphShapeProvider()
                        clip = true
                    }
            ) {
                Box(
                    Modifier
                        .wrapContentSize(Alignment.TopStart, unbounded = true)
                        .requiredSize(screenWidth, screenHeight)
                        .padding(start = if (railSource) railInset else 0.dp)
                ) {
                    Box(Modifier.fillMaxSize()) {
                    PlayerThemeBackground(song.artwork, coverPalette, appearance,
                        compactProgress = { lyricProgress.value.coerceIn(0f, 1f) },
                        animate = open && foreground && !gesturing && !shareActive &&
                            !(playerImmersiveState && appearance.immersiveLowPower) && !playerSimulatedAodState,
                        playing = model.playing,
                        queueBlend = { queueBlend.value.coerceIn(0f, 1f) },
                        spatialTilt = { spatialTilt.value },
                        expressive = activeExpressive,
                        oneUi = activeOneUi,
                        modifier = backgroundModifier,
                        visible = backgroundVisible,
                        prepare = prepareBackground && foreground && miniVisible,
                        isDark = effectivePlayerDark,
                        useOklab = colorStyle.isOklab,
                        oklabPaletteIndex = colorStyle.palette,
                        seed = coverSeed,
                        lowPower = (playerImmersiveState && appearance.immersiveLowPower) || playerSimulatedAodState,
                        blackout = playerSimulatedAodState)
                    Box(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalPlayerSurfaceStyle provides surfaceStyle) {
                    FullPlayer(model, lyricProgress.value, expansion = morphProgress, miniColor = miniColor, miniSwipe = miniSwipeOffset.value + miniDrag.horizontalOffset,
                        coverflowForced = coverflowForced, onCoverLongPress = onCoverLongPress,
                        onCoverflowExit = exitCoverflow, headerBackVisible = railSource,
                        onImmersiveStateChanged = { immersed, aod ->
                            playerImmersiveState = immersed
                            playerSimulatedAodState = aod
                        },
                        unlockFrameRateLimits = unlockFrameRateLimits,
                        miniMetrics = miniMetrics,
                        appearance = appearance, active = open && foreground && !shareActive, controlsUnobscured = !actionsBusy && !lyricMenuOpen && !shareActive,
                        spatialTilt = spatialTilt,
                        mixVisual = mixVisual,
                        shareTransition = lyricShareTransition,
                        onExpand = { onOpenChange(true) }, onClose = { onOpenChange(false) },
                        swipeEnabled = open && !settlingSwipe && !lyricMenuOpen && !actionsBusy && !shareOpening,
                        onSwipeStart = { gesturing = true; playerSwipeGesturing = true; scope.launch { expansion.stop() } },
                        onSwipeDelta = { swipeDistance = (swipeDistance + it).coerceIn(0f, swipeRangeNow()) },
                        onSwipeRelease = { settleSwipe(it, false) }, onSwipeCancel = { settleSwipe(0f, true) },
                        onLyrics = onLyricsToggle, queueOpen = queueOpen,
                        lyricsOpen = lyricsOpen, queueBlend = queueBlend.value, backdrop = playerBackdrop, menuTint = resolvedMenuTint,
                        coverPalette = coverPalette,
                        expressive = activeExpressive,
                        oneUi = activeOneUi,
                        onLyricMenuExpanded = { lyricMenuOpen = it },
                        miuixBackdrop = miuixBackdrop, onMore = onMoreActions,
                        togetherCapsuleState = { togetherListenManager.capsuleState },
                        onTogetherCapsuleClick = { bounds ->
                            togetherListenAnchor = bounds
                            togetherListenOpen = true
                        },
                        spatialCoverRequested = spatialCoverRequested,
                        spatialCoverState = spatialCoverState,
                        onToggleSpatialCover = { spatialCoverRequested = !spatialCoverRequested },
                        motionVideoPath = amMotionPath,
                        bilibiliCoverVideoUrl = bilibiliMotionUrl,
                        videoFullscreen = videoFullscreen,
                        onToggleFullscreen = openVideoFullscreen,
                        onCoverRectChanged = { latestCoverWindowRect.value = it },
                        motionVideoAllowed = foreground && !shareActive,
                        prepareStage = prepareBackground && foreground && miniVisible,
                        hideWhenCollapsed = hideWhenCollapsed,
                        onQueue = onQueueToggle,
                        openSharePage = { index, rowBounds, viewportBounds ->
                            if (!shareOpening) {
                                shareOpening = true
                                model.prepareLyricShare(index)
                                val transition = lyricShareTransition
                                transition?.sourceRowBounds = rowBounds
                                transition?.sourceViewportBounds = viewportBounds
                                transition?.targetCardBounds = null
                                transition?.targetRowBounds = null
                                transition?.targetReady = false
                                transition?.progress = 0f
                                transition?.active = true
                                openPage("lyricShare")
                                scope.launch {
                                    try {
                                        if (transition != null) {
                                            withTimeoutOrNull(180L) {
                                                snapshotFlow { transition.targetReady }.first { it }
                                            }
                                            val anim = Animatable(0f)
                                            anim.animateTo(
                                                targetValue = 1f,
                                                animationSpec = AuraMotion.scaledTween(420, easing = FastOutSlowInEasing),
                                            ) {
                                                transition.progress = value
                                            }
                                            transition.progress = 1f
                                        } else {
                                            lyricProgress.animateTo(0f, AuraMotion.scaledTween(190, easing = FastOutSlowInEasing))
                                            withFrameNanos { }
                                        }
                                        expansion.snapTo(0f)
                                        lyricProgress.snapTo(0f)
                                        lyricsOpen = false
                                        queueOpen = false
                                        onOpenChange(false)
                                    } finally {
                                        transition?.active = false
                                        transition?.sourceRowBounds = null
                                        transition?.sourceViewportBounds = null
                                        transition?.targetCardBounds = null
                                        transition?.targetRowBounds = null
                                        shareOpening = false
                                    }
                                }
                            }
                        })
                    }
                    }
                }
            }
            }
            if (miniControlLayerVisible) {
                val openHaptics = LocalHapticFeedback.current
                Box(Modifier.matchParentSize()
                    .clickable(enabled = !open && !shareOpening, interactionSource = remember { MutableInteractionSource() }, indication = null,
                        onClick = {
                            openHaptics.performAuraConfirm()
                            onOpenChange(true)
                        }))
            }
            if (miniControlLayerVisible) Box(Modifier.fillMaxWidth().playerMiniHeight { miniHeightAt(dockNow()) }
                .graphicsLayer {
                    val progress = morphProgress.value
                    // Fade the compact controls out without creating a per-frame BlurEffect on
                    // the control layer; the mini-player glass surface itself is untouched.
                    alpha = (1f - progress / .34f).coerceIn(0f, 1f)
                }
                .padding(end = 10.dp)) {
                // Share the page morph's progress so interrupted/predictive back reverses both
                // the play button's movement and the next button's disappearance in place.
                Box(Modifier.align(Alignment.CenterEnd).graphicsLayer {
                    translationX = if (model.togetherGuestReadOnly) 0f else (-50.dp * (1f - dockNow())).toPx()
                }) {
                    PlayerButton(if (model.playbackRequested) R.drawable.ic_player_pause else R.drawable.ic_player_play,
                        if (model.playbackRequested) tr("pause", "暂停") else tr("play", "播放"), miniColor,
                        38.dp * .8f * .92f, 40.dp, model::togglePlayback)
                }
                if (!model.togetherGuestReadOnly) {
                    Box(Modifier.align(Alignment.CenterEnd).graphicsLayer {
                        val dock = dockNow()
                        alpha = 1f - dock
                        scaleX = 1f - dock
                        scaleY = 1f - dock
                        // dock 为 0 时也套 blur 会生成一个独立图层，按压光晕被裁成方块；
                        // 只在真正需要模糊时才加。
                        val blurPx = (dock * 8f).dp.toPx()
                        clip = blurPx > .01f
                        renderEffect = if (clip && !AuraMotion.reduced) sharedBlurEffect(blurPx) else null
                    }) {
                        PlayerButton(R.drawable.ic_player_next, tr("next_track", "下一首"), miniColor,
                            38.dp * .8f * .92f, 40.dp, model::next)
                    }
                }
            }
            // 平板/横屏：展开后左栏导航已隐藏，播放器铺满全屏，左上角补一颗返回键。
            // 歌词沉浸模式（含模拟 AOD）时一起淡出，触摸唤醒后恢复。
            if (railSource) {
                val railBackPresent by remember(morphProgress, railSource) {
                    derivedStateOf { morphProgress.value > .62f }
                }
                val immersiveBackFade by animateFloatAsState(
                    if (playerImmersiveState || playerSimulatedAodState) 0f else 1f,
                    AuraMotion.scaledTween(260, easing = FastOutSlowInEasing),
                    label = "immersiveBackFade",
                )
                if (railBackPresent && immersiveBackFade > 0.001f) {
                    val backInteraction = remember { MutableInteractionSource() }
                    val backPress = rememberPressBounce(backInteraction, immersiveBackFade > .5f)
                    rememberPressHaptic(backInteraction, immersiveBackFade > .5f)
                    Box(
                        Modifier
                            .align(Alignment.TopStart)
                            .statusBarsPadding()
                            .padding(start = 10.dp, top = 6.dp)
                            .size(42.dp)
                            .graphicsLayer {
                                alpha = ((morphProgress.value - .62f) / .22f).coerceIn(0f, 1f) * immersiveBackFade
                            }
                            .pressBounce(backPress)
                            .clip(CircleShape)
                            .background(surfaceStyle.activeInk.copy(alpha = .12f))
                            .clickable(
                                enabled = immersiveBackFade > .5f,
                                interactionSource = backInteraction,
                                indication = null,
                            ) { back() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            MiuixIcons.Symbol.ChevronBackward.toImageVector(),
                            tr("back", "返回"),
                            Modifier.size(24.dp),
                            tint = surfaceStyle.activeInk,
                        )
                    }
                }
            }
        }
    }
    if (videoFullscreen && song.isBilibili) {
        BilibiliFullscreenVideoLayer(
            model = model,
            song = song,
            videoUrl = bilibiliMotionUrl,
            loading = bilibiliMotionResolving,
            sourceWindowRect = fullscreenSourceWindowRect,
            hostWindowRect = fullscreenHostWindowRect,
            progress = fullscreenProgress.value,
            onClose = closeVideoFullscreen,
            modifier = Modifier.zIndex(80f),
        )
    }
    if (activeOneUi != null) {
        val oneSheetPalette = if (colorStyle.isOklab) {
            val tones = remember(coverSeed, activeOneUi.dark, colorStyle.palette) {
                OklabThemeEngine.generateScheme(coverSeed, activeOneUi.dark, colorStyle.palette).toOneUiMonetTones()
            }
            remember(context, activeOneUi.dark, tones) {
                dev.pascal.oneuikit.OneUiPalette(context = context, forceDark = activeOneUi.dark, useMonet = true, overrideTones = tones)
            }
        } else {
            rememberOneUiPalette(isDark = activeOneUi.dark, useMonet = true, customSeed = coverSeed)
        }
        CompositionLocalProvider(
            LocalDialogBackdrop provides playerBackdrop,
            LocalAppUiStyle provides AppUiStyle.ONE,
            LocalAuraOneUiPalette provides oneSheetPalette,
        ) {
            PlayerActionsSheet(model, actionsOpen, playerBackdrop, lyricSizeInMoreSheet = appearance.lyricSizeInMoreSheet,
                singAndTranslationInMoreSheet = appearance.singAndTranslationInMoreSheet,
                vocalSepInMoreSheet = appearance.vocalSepInMoreSheet,
                onAddToPlaylist = { actionsOpen = false; playlistPickerOpen = true },
                onAudioOutput = { bounds -> actionsOpen = false; audioOutputAnchor = bounds; audioOutputOpen = true },
                onTogetherListen = { bounds -> actionsOpen = false; togetherListenAnchor = bounds; togetherListenOpen = true },
                togetherSummary = togetherListenManager.menuSummary,
                onPickPart = {
                    scope.launch {
                        val cur = model.current
                        val pages = cur?.let { model.bilibiliPagesFor(it) }.orEmpty()
                        if (pages.size > 1) biliPagesDialog = pages else if (pages.size == 1) model.play(pages, 0)
                    }
                },
                dismiss = { actionsOpen = false }, openPage = openPage, closePlayer = { onOpenChange(false) },
                onBusy = { actionsBusy = it }, expressive = activeExpressive,
                statusHintVisible = playerHintVisible && actionsOpen, statusHintText = playerHintText, onStatusHint = showPlayerHint)
            if (playlistPickerOpen) model.current?.let { song ->
                SongPlaylistPicker(model, song, show = true, backdrop = playerBackdrop,
                    dismiss = { playlistPickerOpen = false }, onDismissFinished = { playlistPickerOpen = false })
            }
            biliPagesDialog?.let { pages ->
                BilibiliPagesDialog(
                    pages = pages,
                    onDismiss = { biliPagesDialog = null },
                    onPick = { index ->
                        biliPagesDialog = null
                        model.play(pages, index)
                    },
                )
            }
            AudioOutputSheet(show = audioOutputOpen, backdrop = playerBackdrop, anchorBounds = audioOutputAnchor, dismiss = { audioOutputOpen = false })
            TogetherListenSheet(
                show = togetherListenOpen,
                manager = togetherListenManager,
                backdrop = playerBackdrop,
                anchorBounds = togetherListenAnchor,
                seamlessEnabled = togetherSeamless.seamlessAnimationEnabled,
                seamlessSpeed = togetherSeamless.seamlessSpeed,
                seamlessDim = togetherSeamless.seamlessDim,
                seamlessTilt = togetherSeamless.seamlessTilt,
                dismiss = { togetherListenOpen = false },
            )
        }
    } else {
        CompositionLocalProvider(LocalDialogBackdrop provides playerBackdrop) {
            PlayerActionsSheet(model, actionsOpen, playerBackdrop, lyricSizeInMoreSheet = appearance.lyricSizeInMoreSheet,
                singAndTranslationInMoreSheet = appearance.singAndTranslationInMoreSheet,
                vocalSepInMoreSheet = appearance.vocalSepInMoreSheet,
                onAddToPlaylist = { actionsOpen = false; playlistPickerOpen = true },
                onAudioOutput = { bounds -> actionsOpen = false; audioOutputAnchor = bounds; audioOutputOpen = true },
                onTogetherListen = { bounds -> actionsOpen = false; togetherListenAnchor = bounds; togetherListenOpen = true },
                togetherSummary = togetherListenManager.menuSummary,
                onPickPart = {
                    scope.launch {
                        val cur = model.current
                        val pages = cur?.let { model.bilibiliPagesFor(it) }.orEmpty()
                        if (pages.size > 1) biliPagesDialog = pages else if (pages.size == 1) model.play(pages, 0)
                    }
                },
                dismiss = { actionsOpen = false }, openPage = openPage, closePlayer = { onOpenChange(false) },
                onBusy = { actionsBusy = it }, expressive = activeExpressive,
                statusHintVisible = playerHintVisible && actionsOpen, statusHintText = playerHintText, onStatusHint = showPlayerHint)
            if (playlistPickerOpen) model.current?.let { song ->
                SongPlaylistPicker(model, song, show = true, backdrop = playerBackdrop,
                    dismiss = { playlistPickerOpen = false }, onDismissFinished = { playlistPickerOpen = false })
            }
            biliPagesDialog?.let { pages ->
                BilibiliPagesDialog(
                    pages = pages,
                    onDismiss = { biliPagesDialog = null },
                    onPick = { index ->
                        biliPagesDialog = null
                        model.play(pages, index)
                    },
                )
            }
            AudioOutputSheet(show = audioOutputOpen, backdrop = playerBackdrop, anchorBounds = audioOutputAnchor, dismiss = { audioOutputOpen = false })
            TogetherListenSheet(
                show = togetherListenOpen,
                manager = togetherListenManager,
                backdrop = playerBackdrop,
                anchorBounds = togetherListenAnchor,
                seamlessEnabled = togetherSeamless.seamlessAnimationEnabled,
                seamlessSpeed = togetherSeamless.seamlessSpeed,
                seamlessDim = togetherSeamless.seamlessDim,
                seamlessTilt = togetherSeamless.seamlessTilt,
                dismiss = { togetherListenOpen = false },
            )
        }
    }
}

private const val PLAYER_AOD_BURN_IN_INTERVAL_MS = 60_000L
/** AOD 防烧屏像素位移序列（8 个方位循环，单位 dp，最大 6dp）。 */
private val PLAYER_AOD_BURN_IN_SHIFTS = arrayOf(
    DpOffset(0.dp, 0.dp),
    DpOffset(5.dp, -3.dp),
    DpOffset(-4.dp, 4.dp),
    DpOffset(3.dp, 6.dp),
    DpOffset(-6.dp, -3.dp),
    DpOffset(2.dp, -6.dp),
    DpOffset(-4.dp, 3.dp),
    DpOffset(6.dp, 2.dp),
)

@Composable
private fun FullPlayer(model: AuraViewModel, progress: Float, expansion: State<Float>,
                       appearance: NowPlayingConfig, active: Boolean, controlsUnobscured: Boolean,
                       spatialTilt: State<Offset>,
                       mixVisual: btm.m.auraplayer.auramix.AuraMixVisualTransition?,
                       shareTransition: LyricShareTransitionState? = null,
                       miniColor: Color, miniSwipe: Float, miniMetrics: PlayerMiniMetrics,
                       onExpand: () -> Unit,
                       swipeEnabled: Boolean, onSwipeStart: () -> Unit, onSwipeDelta: (Float) -> Unit,
                       onSwipeRelease: (Float) -> Unit, onSwipeCancel: () -> Unit,
                       onClose: () -> Unit, onLyrics: () -> Unit, queueOpen: Boolean,
                       lyricsOpen: Boolean, queueBlend: Float, backdrop: Backdrop, menuTint: Color,
                       coverPalette: CorePalettes,
                       onLyricMenuExpanded: (Boolean) -> Unit,
                       miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop, onMore: () -> Unit,
                       spatialCoverRequested: Boolean,
                       spatialCoverState: SpatialCoverResolveState,
                       onToggleSpatialCover: () -> Unit,
                       motionVideoPath: String? = null,
                       bilibiliCoverVideoUrl: String? = null,
                       videoFullscreen: Boolean = false,
                       onToggleFullscreen: () -> Unit = {},
                       onCoverRectChanged: (Rect) -> Unit = {},
                       motionVideoAllowed: Boolean = false,
                       prepareStage: Boolean = false,
                       onQueue: () -> Unit, openSharePage: (Int, Rect?, Rect?) -> Unit,
                       expressive: PlayerExpressiveColors? = null,
                       oneUi: PlayerOneUiColors? = null,
                       coverflowForced: Boolean = false,
                       onCoverLongPress: () -> Unit = {},
                       onCoverflowExit: () -> Unit = {},
                       headerBackVisible: Boolean = false,
                       hideWhenCollapsed: Boolean = false,
                       onImmersiveStateChanged: (Boolean, Boolean) -> Unit = { _, _ -> },
                       unlockFrameRateLimits: Boolean = false,
                       togetherCapsuleState: () -> TogetherListenManager.CapsuleState = { TogetherListenManager.CapsuleState.HIDDEN },
                       onTogetherCapsuleClick: (Rect?) -> Unit = {}) {
    // 收起/退场期间即使 current 被清空，也用最后一次歌曲信息把退出动画画完，避免内容瞬间消失。
    val song = rememberLastNonNull(model.current) ?: return
    val hideCollapsed by remember(hideWhenCollapsed, expansion) {
        derivedStateOf { hideWhenCollapsed && expansion.value <= .05f }
    }
    if (hideCollapsed) {
        Box(Modifier.fillMaxSize())
        return
    }
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val isMultiWindow = activity?.isInMultiWindowMode == true
    val surfaceStyle = LocalPlayerSurfaceStyle.current
    val activeInk = expressive?.activeInk ?: oneUi?.text ?: surfaceStyle.activeInk
    val secondaryInk = expressive?.secondaryInk ?: oneUi?.subText ?: surfaceStyle.secondaryInk
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val p = progress.coerceIn(0f, 1f)
    val collapsed by remember(expansion) { derivedStateOf { expansion.value == 0f } }
    val chromeVisible by remember(expansion) { derivedStateOf { expansion.value > PlayerChromeRevealStart } }
    val stageVisible by remember(expansion) { derivedStateOf { expansion.value > .05f } }
    val expansionSettled by remember(expansion) { derivedStateOf { expansion.value >= .999f } }
    val safeDrawing = WindowInsets.safeDrawing.asPaddingValues()
    val rawStatus = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val rawNav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val rawStatusEffective = maxOf(rawStatus, safeDrawing.calculateTopPadding(), if (isMultiWindow) 24.dp else 0.dp)
    val rawLeftInset = safeDrawing.calculateLeftPadding(layoutDirection)
    val rawRightInset = safeDrawing.calculateRightPadding(layoutDirection)
    val rawBottomInset = maxOf(rawNav, safeDrawing.calculateBottomPadding())
    // 16:9 全屏隐藏系统栏后 WindowInsets 会归零；若布局跟着重排，共享元素的起点/终点就会在转场中途跳位。
    // 全屏期间沿用进入前的内边距快照，退出等系统栏恢复后再解冻，保证封面矩形全程稳定。
    val insetsCarry = remember { FullscreenInsetsCarry() }
    val currentOrientation = LocalConfiguration.current.orientation
    val carryActive = videoFullscreen || (
        insetsCarry.initialized && rawStatusEffective < insetsCarry.status - 0.5.dp
        )
    val useCarry = carryActive && insetsCarry.initialized
    val effectiveStatus = if (useCarry) insetsCarry.status else rawStatusEffective
    val effectiveLeftInset = if (useCarry) insetsCarry.left else rawLeftInset
    val effectiveRightInset = if (useCarry) insetsCarry.right else rawRightInset
    val effectiveBottomInset = if (useCarry) insetsCarry.bottom else rawBottomInset
    if (!carryActive) {
        insetsCarry.status = rawStatusEffective
        insetsCarry.left = rawLeftInset
        insetsCarry.right = rawRightInset
        insetsCarry.bottom = rawBottomInset
        insetsCarry.orientation = currentOrientation
        insetsCarry.initialized = true
    }
    val headerBottom = with(density) { (effectiveStatus + 48.dp * PlayerPaddingScale + 84.dp).toPx() }
    var lastInteraction by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    var lastTouchEventAt by remember { mutableLongStateOf(android.os.SystemClock.uptimeMillis()) }
    var touching by remember { mutableStateOf(false) }
    var touchPoint by remember { mutableStateOf(Offset.Zero) }
    var immersive by remember { mutableStateOf(false) }
    var qualityMenuOpen by remember { mutableStateOf(false) }
    val immersionEligible = active && lyricsOpen && !queueOpen && appearance.immersiveLyrics && controlsUnobscured && !qualityMenuOpen && p > .999f
    LaunchedEffect(touching) {
        // 系统音量条/悬浮窗拦截抬手事件时，pressed 可能永远停在 true；超过 1.2s 没有任何指针事件则自动释放。
        while (touching) {
            delay(1000L)
            if (android.os.SystemClock.uptimeMillis() - lastTouchEventAt > 1200L) {
                touching = false
            }
        }
    }
    LaunchedEffect(immersionEligible, appearance.immersiveSeconds, lastInteraction, touching) {
        immersive = false
        if (immersionEligible && !touching) {
            // A 0 s timeout hides immediately on entry, while a wake touch remains usable.
            val waitMs = if (lastInteraction == 0L) appearance.immersiveSeconds * 1000L else maxOf(appearance.immersiveSeconds * 1000L, 700L)
            delay(waitMs)
            immersive = true
        }
    }
    // 展开/收起播放器、切到封面/列表时重置静置计时；歌词页保留“进入后等待沉浸”的语义。
    LaunchedEffect(active, collapsed, expansionSettled, lyricsOpen, queueOpen) {
        val now = android.os.SystemClock.uptimeMillis()
        lastInteraction = if (lyricsOpen && !queueOpen && active) 0L else now
    }
    // 模拟 AOD 覆盖歌词、封面、列表三种页面：歌词页沿用沉浸后 15s，封面/列表页静置 15s；
    // 任何有效触摸都会更新 lastInteraction/touching 并立即退出。
    var simulatedAod by remember { mutableStateOf(false) }
    val lyricsMode = lyricsOpen && !queueOpen
    // 封面模式（既不在歌词页也不在列表页）：AOD 下保留操作按钮与顶部操作栏，只压暗画面。
    val coverMode = !lyricsOpen && !queueOpen
    val controlsVisibility by animateFloatAsState(
        if (immersive || (simulatedAod && !coverMode)) 0f else 1f,
        AuraMotion.scaledTween(280, easing = FastOutSlowInEasing),
        label = "immersiveControls",
    )
    LaunchedEffect(
        active,
        expansionSettled,
        lyricsOpen,
        queueOpen,
        appearance.simulatedAod,
        appearance.immersiveLyrics,
        immersive,
        lastInteraction,
        touching,
        controlsUnobscured,
        qualityMenuOpen,
        p >= .999f,
    ) {
        simulatedAod = false
        if (!active || !appearance.simulatedAod || !expansionSettled || touching ||
            !controlsUnobscured || qualityMenuOpen
        ) return@LaunchedEffect
        val now = android.os.SystemClock.uptimeMillis()
        val waitMs = if (lyricsMode) {
            if (p < .999f) return@LaunchedEffect
            if (appearance.immersiveLyrics) {
                if (!immersive) return@LaunchedEffect
                15_000L
            } else {
                val idle = if (lastInteraction == 0L) 0L else (now - lastInteraction).coerceAtLeast(0L)
                (15_000L - idle).coerceAtLeast(0L)
            }
        } else {
            val idle = if (lastInteraction == 0L) 0L else (now - lastInteraction).coerceAtLeast(0L)
            (15_000L - idle).coerceAtLeast(0L)
        }
        if (waitMs > 0L) delay(waitMs)
        if (appearance.simulatedAod && active && !touching && controlsUnobscured && !qualityMenuOpen &&
            (!lyricsMode || !appearance.immersiveLyrics || immersive)
        ) {
            simulatedAod = true
        }
    }
    LaunchedEffect(immersive, simulatedAod) {
        onImmersiveStateChanged(immersive, simulatedAod)
    }
    DisposableEffect(Unit) {
        onDispose { onImmersiveStateChanged(false, false) }
    }
    val aodProgress by animateFloatAsState(
        if (simulatedAod) 1f else 0f,
        AuraMotion.scaledTween(450, easing = FastOutSlowInEasing),
        label = "simulatedAodProgress",
    )
    // AOD 分层唤醒：
    // 进入：控件/元数据先压暗 → 黑底快速合上 → 封面随后压暗；
    // 唤醒：黑底先褪去 → 封面先亮起 → 元数据/控件最后恢复，避免整屏硬切换。
    val aodBlackAlpha by animateFloatAsState(
        targetValue = if (simulatedAod) 1f else 0f,
        animationSpec = if (simulatedAod) {
            AuraMotion.scaledTween(320, easing = FastOutSlowInEasing)
        } else {
            AuraMotion.scaledTween(280, easing = FastOutSlowInEasing)
        },
        label = "simulatedAodBlack",
    )
    val aodCoverDim by animateFloatAsState(
        targetValue = if (simulatedAod) 1f else 0f,
        animationSpec = if (simulatedAod) {
            AuraMotion.scaledTween(340, delayMillis = 160, easing = FastOutSlowInEasing)
        } else {
            AuraMotion.scaledTween(420, delayMillis = 100, easing = FastOutSlowInEasing)
        },
        label = "simulatedAodCoverDim",
    )
    val aodChromeDim by animateFloatAsState(
        targetValue = if (simulatedAod) 1f else 0f,
        animationSpec = if (simulatedAod) {
            AuraMotion.scaledTween(300, easing = FastOutSlowInEasing)
        } else {
            AuraMotion.scaledTween(420, delayMillis = 240, easing = FastOutSlowInEasing)
        },
        label = "simulatedAodChromeDim",
    )
    // AOD 防烧屏：进入模拟 AOD 后每 60 秒按 8 个方位循环平移 AOD 前景（最大 6dp），
    // 黑底保持不动，避免封面、歌词与按钮长时间停在同一像素上。退出 AOD 立即归零。
    val aodBurnInShift by produceState(DpOffset.Zero, simulatedAod) {
        if (!simulatedAod) {
            value = DpOffset.Zero
            return@produceState
        }
        val startMs = android.os.SystemClock.elapsedRealtime()
        while (true) {
            val elapsed = android.os.SystemClock.elapsedRealtime() - startMs
            val index = ((elapsed / PLAYER_AOD_BURN_IN_INTERVAL_MS).toInt()) % PLAYER_AOD_BURN_IN_SHIFTS.size
            value = PLAYER_AOD_BURN_IN_SHIFTS[index]
            delay(PLAYER_AOD_BURN_IN_INTERVAL_MS - elapsed % PLAYER_AOD_BURN_IN_INTERVAL_MS)
        }
    }
    val lowPowerLyrics = !unlockFrameRateLimits && ((immersive && appearance.immersiveLowPower) || simulatedAod)
    // 沉浸低功耗与模拟 AOD 在进入前的当前亮度基础上调暗 50%，并钳制不超过当前亮度，
    // 避免系统处于低亮度时反而被提亮；只改窗口亮度，不改系统设置。
    PlayerImmersiveDimEffect(
        dimFactor = when {
            simulatedAod -> PlayerImmersiveDimController.DIM_FACTOR
            immersive && appearance.immersiveLowPower -> PlayerImmersiveDimController.DIM_FACTOR
            else -> null
        },
    )
    val shareActive = shareTransition?.active == true
    val shareP = if (shareActive) shareTransition.progress.coerceIn(0f, 1f) else 0f
    val shareChromeAlpha = if (shareActive) 1f - lyricShareSmoothStep(0f, .82f, shareP) else 1f
    val shareChromeBlur = if (shareActive) (shareP * 24f).dp else 0.dp
    BoxWithConstraints(Modifier.fillMaxSize()
        .pointerInput(simulatedAod, coverMode) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pressed = event.changes.any { it.pressed }
                    val now = android.os.SystemClock.uptimeMillis()
                    // 仅按下/拖动/抬起/滚轮算有效交互；平板手写笔、触控板的悬停 Move
                    // 会持续产生事件，若也算交互会让歌词沉浸永远等不到计时结束。
                    val scrolled = event.changes.any { it.scrollDelta != Offset.Zero }
                    val meaningful = pressed ||
                        event.type == PointerEventType.Press ||
                        event.type == PointerEventType.Release ||
                        scrolled
                    if (meaningful) {
                        event.changes.firstOrNull { it.pressed }?.let { touchPoint = it.position }
                        lastInteraction = now
                        lastTouchEventAt = now
                    }
                    // 歌词/列表 AOD 下控件全部隐藏：第一次触摸只负责唤醒，避免误触隐藏按钮。
                    // 封面 AOD 保留了操作按钮，不拦截触摸，按钮可直接点击并同时唤醒。
                    if (simulatedAod && meaningful && !coverMode) {
                        event.changes.forEach { it.consume() }
                    }
                    touching = pressed
                }
            }
        }
        .playerDismissGesture(swipeEnabled, p > .5f, headerBottom, onSwipeStart, onSwipeDelta, onSwipeRelease, onSwipeCancel)
        .clickable(indication = null, interactionSource = remember { MutableInteractionSource() },
            enabled = collapsed, onClick = onExpand)) {
        var landscapeIdle by remember { mutableStateOf(false) }
        LaunchedEffect(
            active,
            expansionSettled,
            lyricsOpen,
            queueOpen,
            shareActive,
            controlsUnobscured,
            qualityMenuOpen,
            lastInteraction,
            touching,
            maxWidth,
            maxHeight,
        ) {
            landscapeIdle = false
            val landscape = maxWidth > maxHeight
            if (!landscape || !active || !expansionSettled || touching ||
                shareActive || !controlsUnobscured || qualityMenuOpen
            ) {
                return@LaunchedEffect
            }
            // 横屏普通播放页不立即锁帧；连续 10s 无触摸/拖动后再进入低刷新率。
            delay(PLAYER_IDLE_REFRESH_DELAY_MS)
            landscapeIdle = true
        }
        var lyricsIdle by remember { mutableStateOf(false) }
        LaunchedEffect(
            active, lyricsOpen, queueOpen, p >= .999f, expansionSettled, touching,
            controlsUnobscured, qualityMenuOpen, shareActive,
        ) {
            lyricsIdle = false
            if (active && lyricsOpen && !queueOpen && p >= .999f && expansionSettled &&
                !touching && controlsUnobscured && !qualityMenuOpen && !shareActive
            ) {
                // 歌词页静置一小段时间后再降到 60Hz，给翻页/甩动留出完整高刷尾段。
                delay(PLAYER_LYRICS_IDLE_DELAY_MS)
                lyricsIdle = true
            }
        }
        val lyricsLowRefresh = lyricsIdle && lyricsOpen && !queueOpen && p >= .999f &&
            expansionSettled && !touching && controlsUnobscured && !qualityMenuOpen
        val lowRefreshRate = active && expansionSettled && !shareActive && !touching &&
            controlsUnobscured && !qualityMenuOpen &&
            (immersive || lyricsLowRefresh || landscapeIdle)
        val simulatedAodActive = simulatedAod && active && expansionSettled && !shareActive
        val refreshScene = when {
            unlockFrameRateLimits -> PlayerRefreshScene.ACTIVE
            simulatedAodActive -> PlayerRefreshScene.SIMULATED_AOD
            // 沉浸歌词低功耗档：30Hz；关闭低功耗开关后恢复完整动效，并按设置的 120/90/60/40Hz 档位限制。
            lowRefreshRate && immersive && appearance.immersiveLowPower -> PlayerRefreshScene.IMMERSIVE_LOW_POWER
            lowRefreshRate && immersive -> PlayerRefreshScene.IMMERSIVE
            lowRefreshRate && lyricsLowRefresh -> PlayerRefreshScene.LYRICS_IDLE
            lowRefreshRate -> PlayerRefreshScene.LANDSCAPE_IDLE
            else -> PlayerRefreshScene.ACTIVE
        }
        PlayerRefreshRateEffect(
            targetFps = playerRefreshTargetForScene(
                refreshScene,
                appearance.immersiveRefreshRateHz.toFloat(),
                unlockAllFrameRateLimits = unlockFrameRateLimits,
            ),
        )

        val m = rememberFullPlayerMetrics(
            w = maxWidth,
            h = maxHeight,
            density = density,
            isMultiWindow = isMultiWindow,
            appearance = appearance,
            p = p,
            expansion = expansion,
            controlsVisibility = controlsVisibility,
            effectiveLeftInset = effectiveLeftInset,
            effectiveStatus = effectiveStatus,
            effectiveRightInset = effectiveRightInset,
            effectiveBottomInset = effectiveBottomInset,
            miniSwipe = miniSwipe,
            queueCount = if (model.togetherGuestReadOnly && model.togetherRemoteQueue.isNotEmpty()) model.togetherRemoteQueue.size else model.queue.size,
            queueBlend = queueBlend,
            motionVideoPath = motionVideoPath,
            bilibiliVideoAvailable = !bilibiliCoverVideoUrl.isNullOrBlank(),
            spatialTilt = { spatialTilt.value },
            spatialCoverRequested = spatialCoverRequested && !(simulatedAod && coverMode),
            spatialCoverState = spatialCoverState,
            mixVisual = mixVisual,
            shareTransition = shareTransition,
            isBilibiliSong = song.isBilibili,
            activeInk = activeInk,
            secondaryInk = secondaryInk,
            expressive = expressive,
            oneUi = oneUi,
            coverPalette = coverPalette,
            forcedCoverflow = coverflowForced,
            forceBilibiliTheme = videoFullscreen && song.isBilibili,
            sharedClick = { if (expansion.value < .5f) onExpand() else if (queueOpen) onQueue() else onLyrics() },
        )
        var textHeight by remember { mutableIntStateOf(0) }
        var tiledWallDragging by remember { mutableStateOf(false) }
        val onQualityMenuExpandedCb = remember { { expanded: Boolean -> qualityMenuOpen = expanded } }
        val onDragActiveChangeCb = remember { { dragging: Boolean -> tiledWallDragging = dragging } }
        val tiledChromeVis = remember { Animatable(1f) }
        LaunchedEffect(m.activeCoverTheme, active, tiledWallDragging, p < 0.05f) {
            if (m.activeCoverTheme != CoverTheme.TILED || !active) tiledWallDragging = false
            val target = if (m.activeCoverTheme == CoverTheme.TILED && active && tiledWallDragging && p < 0.05f) 0f else 1f
            tiledChromeVis.animateTo(target, AuraMotion.scaledTween(180))
        }

        // 模拟 AOD 纯黑底：盖住外层的主题/模糊背景，位于封面与歌词之下。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = aodBlackAlpha }
                .background(Color.Black),
        )

        // AOD 防烧屏位移容器：只移动前景（封面、歌词、控件、元数据），纯黑底保持满屏不动。
        // 只在模拟 AOD 下挂 graphicsLayer，普通播放页不额外生成图层。
        Box(Modifier.fillMaxSize().then(if (simulatedAod) Modifier.graphicsLayer {
            translationX = aodBurnInShift.x.toPx()
            translationY = aodBurnInShift.y.toPx()
        } else Modifier)) {
        CompositionLocalProvider(LocalStaticAod provides (simulatedAod && coverMode)) {
        if (m.glassCardRect != null && chromeVisible) {
            FullPlayerGlassCardLayer(
                m = m,
                glassCardRect = m.glassCardRect,
                touchPoint = touchPoint,
                touching = touching,
                appearance = appearance,
                backdrop = backdrop,
                miuixBackdrop = miuixBackdrop,
                menuTint = menuTint,
                active = active,
                model = model,
            )
        }

        Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - 0.24f * aodCoverDim }) {
            FullPlayerArtworkLayer(
                m = m,
                miniMetrics = miniMetrics,
                song = song,
                onCoverLongPress = onCoverLongPress,
                appearance = appearance,
                coverPalette = coverPalette,
                expressive = expressive,
                oneUi = oneUi,
                active = active,
                mixVisual = mixVisual,
                spatialCoverState = spatialCoverState,
                motionVideoPath = motionVideoPath,
                motionVideoUrl = bilibiliCoverVideoUrl,
                videoFullscreen = videoFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                onCoverRectChanged = onCoverRectChanged,
                motionVideoAllowed = motionVideoAllowed && !lowPowerLyrics,
                model = model,
                lowPower = lowPowerLyrics,
            )
        }

        if (m.coverflowActive && (stageVisible || prepareStage)) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = 1f - 0.24f * aodCoverDim }) {
            FullPlayerCoverThemeStageLayer(
                m = m,
                model = model,
                song = song,
                appearance = appearance,
                coverPalette = coverPalette,
                expressive = expressive,
                oneUi = oneUi,
                backdrop = backdrop,
                miuixBackdrop = miuixBackdrop,
                menuTint = menuTint,
                mixVisual = mixVisual,
                spatialCoverState = spatialCoverState,
                spatialTilt = spatialTilt,
                motionVideoPath = motionVideoPath,
                motionVideoAllowed = motionVideoAllowed && !lowPowerLyrics,
                active = active && !simulatedAod,
                stageVisible = stageVisible,
                lyricsOpen = lyricsOpen,
                queueOpen = queueOpen,
                onLyrics = onLyrics,
                onQueue = onQueue,
                onQualityMenuExpanded = onQualityMenuExpandedCb,
                onDragActiveChange = onDragActiveChangeCb,
                onCoverLongPress = onCoverLongPress,
                onCoverflowExit = onCoverflowExit,
                headerBackVisible = headerBackVisible,
            )
            }
        }

        if (chromeVisible) {
            FullPlayerChromeAndLyricsLayer(
                m = m,
                model = model,
                song = song,
                appearance = appearance,
                coverPalette = coverPalette,
                expressive = expressive,
                oneUi = oneUi,
                backdrop = backdrop,
                active = active,
                lyricsOpen = lyricsOpen,
                queueOpen = queueOpen,
                queueBlend = queueBlend,
                immersive = immersive,
                simulatedAod = simulatedAod,
                aodProgress = aodChromeDim,
                lowPowerLyrics = lowPowerLyrics,
                unlockFrameRateLimits = unlockFrameRateLimits,
                isMultiWindow = isMultiWindow,
                tiledChromeAlpha = tiledChromeVis.value,
                textHeight = textHeight,
                spatialTilt = { if (appearance.spatialLyrics) spatialTilt.value else Offset.Zero },
                shareTransition = shareTransition,
                onClose = onClose,
                onLyrics = onLyrics,
                onQueue = onQueue,
                onQualityMenuExpanded = { qualityMenuOpen = it },
                openSharePage = openSharePage,
            )
        }

        // 封面模式 AOD 保留顶部返回/更多与标题操作栏（压暗到与封面一致的 76% 亮度）；
        // 歌词/列表模式 AOD 仍隐藏元数据层。
        Box(Modifier.fillMaxSize().graphicsLayer {
            alpha = if (simulatedAod && coverMode) 1f - 0.24f * aodChromeDim else 1f - aodChromeDim
        }) {
            FullPlayerMetadataAndActionsLayer(
                m = m,
                miniMetrics = miniMetrics,
                model = model,
                song = song,
                appearance = appearance,
                expressive = expressive,
                oneUi = oneUi,
                miuixBackdrop = miuixBackdrop,
                menuTint = menuTint,
                miniColor = miniColor,
                mixVisual = mixVisual,
                spatialCoverRequested = spatialCoverRequested,
                spatialCoverState = spatialCoverState,
                tiledChromeAlpha = tiledChromeVis.value,
                tiledWallDragging = tiledWallDragging,
                textHeight = textHeight,
                onTextHeightChange = { textHeight = it },
                queueBlend = queueBlend,
                onToggleSpatialCover = onToggleSpatialCover,
                onMore = onMore,
                onLyricMenuExpanded = onLyricMenuExpanded,
                statusCapsulesVisible = coverMode && !simulatedAod && active && !videoFullscreen,
                videoFullscreen = videoFullscreen,
                onToggleFullscreen = onToggleFullscreen,
                togetherCapsuleState = togetherCapsuleState,
                onTogetherCapsuleClick = onTogetherCapsuleClick,
                backdrop = backdrop,
            )
        }
        }
        }
    }
}

private class FullscreenInsetsCarry {
    var initialized = false
    var status: Dp = 0.dp
    var left: Dp = 0.dp
    var right: Dp = 0.dp
    var bottom: Dp = 0.dp
    var orientation = 0
}

private class FullPlayerMetrics(
    val w: Dp,
    val h: Dp,
    val density: Density,
    val fullscreen: Boolean,
    val bilibiliCoverTheme: Boolean,
    val landscape: Boolean,
    val activeCoverTheme: CoverTheme,
    val coverflowActive: Boolean,
    val squareCardFullscreen: Boolean,
    val usesStageDock: Boolean,
    val compactWindow: Boolean,
    val compactScale: Float,
    val portraitColX: Dp,
    val portraitColW: Dp,
    val landscapeGeom: LandscapePlayerGeometry?,
    val portraitNav: Dp,
    val fullCard: FullscreenPlayerCard,
    val normalMargin: Dp,
    val margin: Dp,
    val coverY: Dp,
    val baseControlsHeight: Dp,
    val seekCeiling: Dp,
    val coverSize: Dp,
    val coverWidth: Dp,
    val coverX: Dp,
    val immGeom: ImmersiveCoverGeometry?,
    val normalTitleY: Dp,
    val small: Dp,
    val smallY: Dp,
    val smallX: Dp,
    val p: Float,
    private val expansion: State<Float>,
    val controlsVisibility: Float,
    val effectiveLeftInset: Dp,
    val effectiveStatus: Dp,
    val effectiveRightInset: Dp,
    val effectiveBottomInset: Dp,
    val normalSeekY: Dp,
    val seekY: Dp,
    val titleY: Dp,
    val portraitControlsScale: Float,
    val fullWidthPx: Float,
    val glassCardRect: FullscreenPlayerCard?,
    val showSmallLandscapeCover: Float,
    val coverflowMetrics: CoverflowMetrics?,
    val tiledWallMetrics: TiledWallMetrics?,
    val fullCoverSize: Dp,
    val fullCoverWidth: Dp,
    val targetCoverX: Dp,
    val targetCoverY: Dp,
    val miniShift: Float,
    val miniAlpha: Float,
    val baseCoverRadius: Dp,
    val spatialCoverAllowed: Boolean,
    val hasCubeOnTitleRow: Boolean,
    val buttonSize: Dp,
    val cubeGap: Dp,
    val coverThemeHeaderTopPad: Dp,
    val coverThemeHeaderTop: Dp,
    private val spatialCoverRequested: Boolean,
    private val requestedSpatialTilt: () -> Offset,
    private val spatialCoverSensitivity: Float,
    private val spatialCoverReady: Boolean,
    val effLyricsProgress: Float,
    private val mixActive: Boolean,
    val shareActive: Boolean,
    val shareP: Float,
    val shareChromeAlpha: Float,
    val shareChromeBlur: Dp,
    val activeInk: Color,
    val secondaryInk: Color,
    val lyricInk: Color,
    val lyricSubInk: Color,
    val lyricChromeBlend: Float,
    val sharedClick: () -> Unit,
) {
    val e: Float get() = expansion.value
    val alpha: Float get() = ((e - PlayerChromeRevealStart) / (1f - PlayerChromeRevealStart)).coerceIn(0f, 1f)
    val coverflowReveal: Float get() = if (coverflowActive) alpha * (1f - p) else 0f
    val stageRevealAlpha: Float get() = if (coverflowActive) smoothstep01(.16f, .90f, coverflowReveal) else 0f
    val stageHeroContentAlpha: Float get() = if (coverflowActive) smoothstep01(.68f, .90f, coverflowReveal) else 1f
    val coverflowSharedVis: Float get() = if (coverflowActive) 1f - smoothstep01(.76f, .97f, coverflowReveal) else 1f
    val spatialCoverRendering: Boolean get() = spatialCoverAllowed && spatialCoverRequested && p < .99f && e > .25f
    val spatialCoverTilt: Offset get() = if (spatialCoverRendering) {
        scaleSpatialParallaxTilt(requestedSpatialTilt(), spatialCoverSensitivity)
    } else {
        Offset.Zero
    }
    val motionOverlayAlpha: Float get() = computeMotionCoverOverlayAlpha(
        expansion = e,
        lyricsProgress = effLyricsProgress,
        mixActive = mixActive,
        spatialActive = spatialCoverRendering && spatialCoverReady,
    )

    fun controlSize(cardSize: Dp, normalSize: Dp): Dp =
        if (squareCardFullscreen) cardSize + (normalSize - cardSize) * p else normalSize
}

@Composable
private fun rememberFullPlayerMetrics(
    w: Dp,
    h: Dp,
    density: Density,
    isMultiWindow: Boolean,
    appearance: NowPlayingConfig,
    p: Float,
    expansion: State<Float>,
    controlsVisibility: Float,
    effectiveLeftInset: Dp,
    effectiveStatus: Dp,
    effectiveRightInset: Dp,
    effectiveBottomInset: Dp,
    miniSwipe: Float,
    queueCount: Int,
    queueBlend: Float,
    motionVideoPath: String?,
    bilibiliVideoAvailable: Boolean = false,
    spatialTilt: () -> Offset,
    spatialCoverRequested: Boolean,
    spatialCoverState: SpatialCoverResolveState,
    mixVisual: btm.m.auraplayer.auramix.AuraMixVisualTransition?,
    shareTransition: LyricShareTransitionState?,
    isBilibiliSong: Boolean = false,
    activeInk: Color,
    secondaryInk: Color,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    coverPalette: CorePalettes,
    forcedCoverflow: Boolean = false,
    forceBilibiliTheme: Boolean = false,
    sharedClick: () -> Unit,
): FullPlayerMetrics {
    val fullscreen = appearance.theme == PlayerTheme.FULLSCREEN
    val tablet = LocalAuraLayout.current.tablet
    // 只有横屏才走双栏；平板竖屏（宽高都 >= 600dp）沿用手机竖屏界面，
    // 否则在竖屏里会出现左右两栏横向排布、封面被压扁的问题。
    val landscape = isLandscapePlayerLayout(w, h)
    // B 站自动 16:9 只作用于当前 B 站曲目：不改写用户保存的 coverTheme，切回其他音源即自动恢复原样式。
    val configuredCoverTheme = btm.m.auraplayer.playback.resolveConfiguredCoverTheme(
        appearance.coverTheme,
        isBilibiliSong,
        appearance.bilibiliAutoCover16x9,
    )
    val activeCoverTheme = if (forcedCoverflow) {
        CoverTheme.COVERFLOW
    } else {
        resolveActiveCoverTheme(configuredCoverTheme, landscape, appearance.landscapeAutoCoverflow && !forceBilibiliTheme)
    }
    val coverflowActive = activeCoverTheme == CoverTheme.COVERFLOW || activeCoverTheme == CoverTheme.TILED
    val squareCardFullscreen = fullscreen && !coverflowActive
    val usesStageDock = coverflowActive && landscape
    val compactWindow = isCompactPlayerWindow(w, h, isMultiWindow)
    val compactScale = if (compactWindow) (h.value / 640f).coerceIn(0.78f, 1.0f) else 1f
    val (portraitColX, portraitColW) = portraitControlColumnRange(w, w * (if (compactWindow) .055f else .058f * PlayerPaddingScale))
    val tabletMetadataHeight = with(density) { maxOf(48.dp, 56.sp.toDp() * .86f) }
    val tabletProgressFooterHeight = with(density) { maxOf(24.dp, 16.sp.toDp() + 4.dp) }
    val landscapeGeom = remember(
        w, h, effectiveLeftInset, effectiveStatus, effectiveRightInset, effectiveBottomInset,
        appearance.showVolume, tablet, tabletMetadataHeight, tabletProgressFooterHeight,
    ) {
        if (landscape) {
            computeLandscapePlayerGeometry(
                width = w,
                height = h,
                leftInset = effectiveLeftInset,
                topInset = effectiveStatus,
                rightInset = effectiveRightInset,
                bottomInset = effectiveBottomInset,
                showVolume = appearance.showVolume,
                tablet = tablet,
                tabletMetadataHeight = tabletMetadataHeight,
                tabletProgressFooterHeight = tabletProgressFooterHeight,
            )
        } else null
    }
    val portraitNav = effectiveBottomInset
    val fullCard = fullscreenPlayerCard(w, h, effectiveStatus, portraitNav)
    val normalMargin = w * (if (compactWindow) .055f else .058f * PlayerPaddingScale)
    fun controlSize(cardSize: Dp, normalSize: Dp): Dp = if (squareCardFullscreen) cardSize + (normalSize - cardSize) * p else normalSize
    val margin = controlSize(fullCard.left + 16.dp, normalMargin)
    val baseCoverY = if (compactWindow) {
        effectiveStatus + 34.dp
    } else {
        maxOf(h * .142f, effectiveStatus + 44.dp * PlayerPaddingScale)
    }
    val baseControlsHeight = (if (appearance.showVolume) 244.dp else 200.dp) * compactScale
    val seekCeiling = h - portraitNav - baseControlsHeight - 10.dp
    val baseTitleGap = if (compactWindow) 12.dp else 20.dp * PlayerPaddingScale
    val baseTitleToSeek = if (compactWindow) 48.dp else 63.dp * PlayerPaddingScale
    // 16:9 竖屏封面与歌名之间留出全屏胶囊位（按钮放在歌名上方、水平居中）。
    val bilibiliCapsuleSlot = 42.dp
    val biliPortraitCapsule = isBilibiliSong && activeCoverTheme == CoverTheme.BILIBILI && !fullscreen && landscapeGeom == null
    val titleGap = baseTitleGap * 0.92f + if (biliPortraitCapsule) bilibiliCapsuleSlot else 0.dp
    val titleToSeek = baseTitleToSeek * 0.92f
    val squareCoverSize = if (landscapeGeom != null) {
        landscapeGeom.heroCoverSize
    } else {
        minOf(
            w - normalMargin * 2,
            (h - effectiveStatus - portraitNav) * (if (compactWindow) .40f else .46f),
            (seekCeiling - baseCoverY - titleGap - titleToSeek).coerceAtLeast(1.dp),
        ).coerceAtLeast(1.dp)
    }
    val bilibiliCoverTheme = activeCoverTheme == CoverTheme.BILIBILI && !fullscreen
    val biliPortraitAvailable = (seekCeiling - baseCoverY - titleGap - titleToSeek).coerceAtLeast(1.dp)
    val biliPortraitWidth = minOf(
        (w - normalMargin * 2).coerceAtLeast(1.dp),
        biliPortraitAvailable * 16f / 9f,
    ).coerceAtLeast(1.dp)
    val biliPortraitHeight = (biliPortraitWidth * 9f / 16f).coerceAtLeast(1.dp)
    val coverWidth: Dp
    val coverSize: Dp
    val coverX: Dp
    val coverY: Dp
    if (bilibiliCoverTheme && landscapeGeom != null) {
        coverWidth = (landscapeGeom.leftPaneWidth * 0.94f).coerceAtLeast(1.dp)
        coverSize = (coverWidth * 9f / 16f).coerceAtLeast(1.dp)
        coverX = landscapeGeom.leftPaneX + (landscapeGeom.leftPaneWidth - coverWidth) / 2
        coverY = landscapeGeom.usableTop + ((landscapeGeom.usableHeight - coverSize) / 2).coerceAtLeast(0.dp)
    } else if (bilibiliCoverTheme) {
        coverWidth = biliPortraitWidth
        coverSize = biliPortraitHeight
        coverX = (w - coverWidth) / 2
        // 16:9 比方形矮一截，整体（封面 + 歌名 + 进度条区域）在可用高度里居中，避免歌名与进度条之间空一大段。
        coverY = baseCoverY + ((biliPortraitAvailable - coverSize) * 0.5f).coerceAtLeast(0.dp)
    } else {
        coverWidth = squareCoverSize
        coverSize = squareCoverSize
        coverX = normalMargin + playerCoverInset(w, coverSize, normalMargin)
        coverY = baseCoverY
    }
    val immersiveCover = activeCoverTheme == CoverTheme.SQUARE && shouldUseImmersiveCover(
        immersiveCoverSetting = appearance.immersiveCover,
        appleMusicAnimatedCoverEnabled = appearance.appleMusicAnimatedCover,
        appleMusicAnimatedCoverAvailable = !motionVideoPath.isNullOrBlank() || bilibiliVideoAvailable,
        fullscreen = fullscreen,
        hasLandscapeGeometry = landscapeGeom != null,
    )
    val immGeom = if (immersiveCover && !coverflowActive) {
        if (landscapeGeom != null) {
            computeLandscapeImmersiveCoverGeometry(
                width = w,
                height = h,
                rightPaneX = landscapeGeom.rightPaneX,
                leftPaneWidth = landscapeGeom.leftPaneWidth,
            )
        } else {
            computeImmersiveCoverGeometry(
                width = w,
                height = h,
                statusTop = effectiveStatus,
                seekCeiling = seekCeiling,
                titleToSeek = titleToSeek,
                compactWindow = compactWindow,
            )
        }
    } else {
        null
    }
    val baseTitleY = coverY + coverSize + baseTitleGap
    val baseSeekY = maxOf(baseTitleY + baseTitleToSeek, h * .637f).coerceAtMost(seekCeiling)
    val normalTitleY = immGeom?.titleY ?: (coverY + coverSize + titleGap)
    val small = if (landscapeGeom != null) {
        landscapeGeom.lyricsCompactCoverSize
    } else {
        minOf(if (compactWindow) 48.dp else 64.dp, coverSize * .44f) * .86f
    }
    val smallY = effectiveStatus + (if (compactWindow) 14.dp else 48.dp * PlayerPaddingScale)
    val smallX = if (compactWindow) normalMargin else 26.dp * PlayerPaddingScale
    val normalSeekY = immGeom?.seekY ?: (normalTitleY + (baseSeekY - baseTitleY) * 0.92f).coerceAtMost(seekCeiling)
    val seekY = controlSize(fullCard.top + 64.dp, normalSeekY)
    val titleY = if (squareCardFullscreen && !landscape) fullCard.top + 14.dp else normalTitleY
    val portraitControlsScale = if (squareCardFullscreen) {
        ((fullCard.height - 76.dp) / 180.dp).coerceIn(.5f, 1.12f)
    } else {
        compactScale
    }
    val fullWidthPx = with(density) { w.toPx() }
    val glassCardRect = when {
        !fullscreen || coverflowActive -> null
        landscapeGeom != null -> FullscreenPlayerCard(
            left = (landscapeGeom.rightPaneX - 16.dp).coerceAtLeast(landscapeGeom.leftPaneX + landscapeGeom.leftPaneWidth + 6.dp),
            top = (landscapeGeom.controlStackTop - 16.dp).coerceAtLeast(landscapeGeom.usableTop),
            width = (landscapeGeom.rightPaneWidth + 32.dp).coerceAtMost(w - landscapeGeom.rightPaneX + 12.dp),
            height = (landscapeGeom.controlStackHeight + 32.dp).coerceAtMost(landscapeGeom.usableHeight + 16.dp),
        )
        else -> fullCard
    }
    val showSmallLandscapeCover = p * controlsVisibility
    val coverflowMetrics = if (activeCoverTheme == CoverTheme.COVERFLOW) {
        remember(w, h, effectiveLeftInset, effectiveStatus, effectiveRightInset, effectiveBottomInset, appearance.showVolume) {
            computeCoverflowMetrics(w, h, effectiveLeftInset, effectiveStatus, effectiveRightInset, effectiveBottomInset, appearance.showVolume)
        }
    } else null
    val tiledWallMetrics = if (activeCoverTheme == CoverTheme.TILED) {
        remember(w, h, effectiveLeftInset, effectiveStatus, effectiveRightInset, effectiveBottomInset, queueCount, appearance.showVolume) {
            computeTiledWallMetrics(w, h, effectiveLeftInset, effectiveStatus, effectiveRightInset, effectiveBottomInset, queueCount.coerceAtLeast(1), appearance.showVolume)
        }
    } else null
    val stageCoverHeroSize = when {
        coverflowMetrics != null -> coverflowMetrics.cardSize
        tiledWallMetrics != null -> tiledWallMetrics.tileSize * 1.825f
        landscapeGeom != null -> landscapeGeom.heroCoverSize
        else -> coverSize
    }
    val stageCoverHeroX = when {
        coverflowMetrics != null -> (w - coverflowMetrics.cardSize) / 2f
        tiledWallMetrics != null -> (w - stageCoverHeroSize) / 2f
        landscapeGeom != null -> landscapeGeom.heroCoverX
        else -> coverX
    }
    val stageCoverHeroY = when {
        coverflowMetrics != null -> effectiveStatus + coverflowMetrics.carouselTopPadding
        tiledWallMetrics != null -> h * tiledWallMetrics.focusYFraction - stageCoverHeroSize / 2f
        landscapeGeom != null -> landscapeGeom.heroCoverY
        else -> coverY
    }
    val stageHeroWidth = if (bilibiliCoverTheme) coverWidth else stageCoverHeroSize
    val stageHeroHeight = if (bilibiliCoverTheme) coverSize else stageCoverHeroSize
    val stageHeroX = if (bilibiliCoverTheme) coverX else stageCoverHeroX
    val stageHeroY = if (bilibiliCoverTheme) coverY else stageCoverHeroY
    val fullCoverWidth: Dp
    val fullCoverSize: Dp
    val targetCoverX: Dp
    val targetCoverY: Dp
    if (bilibiliCoverTheme) {
        // 展开到歌词页时 16:9 封面平滑收成小方形，跟其他封面主题的歌词页布局一致。
        val collapse = if (landscapeGeom != null) controlsVisibility else p
        val smallTarget = if (landscapeGeom != null) landscapeGeom.lyricsCompactCoverSize else small
        val smallTargetX = if (landscapeGeom != null) landscapeGeom.lyricsCompactCoverX else smallX
        val smallTargetY = if (landscapeGeom != null) landscapeGeom.lyricsCompactCoverY else smallY
        fullCoverWidth = lerp(stageHeroWidth, smallTarget, collapse)
        fullCoverSize = lerp(stageHeroHeight, smallTarget, collapse)
        targetCoverX = lerp(stageHeroX, smallTargetX, collapse)
        targetCoverY = lerp(stageHeroY, smallTargetY, collapse)
    } else {
        fullCoverWidth = if (landscapeGeom != null) {
            val lyricsSize = lerp(landscapeGeom.heroCoverSize, landscapeGeom.lyricsCompactCoverSize, controlsVisibility)
            lerp(stageCoverHeroSize, lyricsSize, p)
        } else {
            stageCoverHeroSize + (small - stageCoverHeroSize) * p
        }
        fullCoverSize = fullCoverWidth
        targetCoverX = if (landscapeGeom != null) {
            val lyricsX = lerp(landscapeGeom.heroCoverX, landscapeGeom.lyricsCompactCoverX, controlsVisibility)
            lerp(stageCoverHeroX, lyricsX, p)
        } else {
            stageCoverHeroX + (smallX - stageCoverHeroX) * p
        }
        targetCoverY = if (landscapeGeom != null) {
            val lyricsY = lerp(landscapeGeom.heroCoverY, landscapeGeom.lyricsCompactCoverY, controlsVisibility)
            lerp(stageCoverHeroY, lyricsY, p)
        } else {
            stageCoverHeroY + (smallY - stageCoverHeroY) * p
        }
    }
    val miniShift = miniSwipe / density.density
    val miniAlpha = (1f - abs(miniSwipe) / fullWidthPx.coerceAtLeast(1f) * .35f).coerceIn(.55f, 1f)
    val baseCoverRadius = when {
        expressive != null -> 28.dp
        oneUi != null -> OneUiCardRadius
        else -> 24.dp
    }
    val spatialCoverAllowed = shouldShowSpatialCoverButton(
        spatialCoverEnabled = appearance.spatialCover,
        appleMusicAnimatedCoverEnabled = appearance.appleMusicAnimatedCover,
        motionVideoPath = motionVideoPath ?: if (bilibiliVideoAvailable) "bilibili-video" else null,
    )
    val buttonSize = CoverThemeHeaderTouchHeight
    val cubeGap = CoverThemeSpatialCubeGap
    val coverThemeHeaderTopPad = coverThemeHeaderTopPadding(landscape || compactWindow)
    val coverThemeHeaderTop = effectiveStatus + coverThemeHeaderTopPad
    val requestedSpatialTilt: () -> Offset = if (spatialCoverAllowed && spatialCoverRequested && p < .99f) {
        spatialTilt
    } else {
        { Offset.Zero }
    }
    val effLyricsProgress = if (landscapeGeom != null) showSmallLandscapeCover else p
    val shareActive = shareTransition?.active == true
    val shareP = if (shareActive) shareTransition.progress.coerceIn(0f, 1f) else 0f
    val shareChromeAlpha = if (shareActive) 1f - lyricShareSmoothStep(0f, .82f, shareP) else 1f
    val shareChromeBlur = if (shareActive) (shareP * 24f).dp else 0.dp
    val lyricVisual = remember(appearance.lyricTheme) { lyricThemeSpec(appearance.lyricTheme) }
    val lyricChromeBlend = if (appearance.lyricTheme == btm.m.auraplayer.playback.LyricTheme.BLUR) {
        0f
    } else {
        (p * (1f - queueBlend)).coerceIn(0f, 1f)
    }
    val lyricInk = if (lyricChromeBlend > 0f) lerp(activeInk, lyricVisual.inkColor, lyricChromeBlend) else activeInk
    val lyricSubInk = if (lyricChromeBlend > 0f) lerp(secondaryInk, lyricVisual.secondaryInkColor, lyricChromeBlend) else secondaryInk
    return FullPlayerMetrics(
        w = w,
        h = h,
        density = density,
        fullscreen = fullscreen,
        bilibiliCoverTheme = bilibiliCoverTheme,
        landscape = landscape,
        activeCoverTheme = activeCoverTheme,
        coverflowActive = coverflowActive,
        squareCardFullscreen = squareCardFullscreen,
        usesStageDock = usesStageDock,
        compactWindow = compactWindow,
        compactScale = compactScale,
        portraitColX = portraitColX,
        portraitColW = portraitColW,
        landscapeGeom = landscapeGeom,
        portraitNav = portraitNav,
        fullCard = fullCard,
        normalMargin = normalMargin,
        margin = margin,
        coverY = coverY,
        baseControlsHeight = baseControlsHeight,
        seekCeiling = seekCeiling,
        coverSize = coverSize,
        coverWidth = coverWidth,
        coverX = coverX,
        immGeom = immGeom,
        normalTitleY = normalTitleY,
        small = small,
        smallY = smallY,
        smallX = smallX,
        p = p,
        expansion = expansion,
        controlsVisibility = controlsVisibility,
        effectiveLeftInset = effectiveLeftInset,
        effectiveStatus = effectiveStatus,
        effectiveRightInset = effectiveRightInset,
        effectiveBottomInset = effectiveBottomInset,
        normalSeekY = normalSeekY,
        seekY = seekY,
        titleY = titleY,
        portraitControlsScale = portraitControlsScale,
        fullWidthPx = fullWidthPx,
        glassCardRect = glassCardRect,
        showSmallLandscapeCover = showSmallLandscapeCover,
        coverflowMetrics = coverflowMetrics,
        tiledWallMetrics = tiledWallMetrics,
        fullCoverSize = fullCoverSize,
        fullCoverWidth = fullCoverWidth,
        targetCoverX = targetCoverX,
        targetCoverY = targetCoverY,
        miniShift = miniShift,
        miniAlpha = miniAlpha,
        baseCoverRadius = baseCoverRadius,
        spatialCoverAllowed = spatialCoverAllowed,
        hasCubeOnTitleRow = spatialCoverAllowed,
        buttonSize = buttonSize,
        cubeGap = cubeGap,
        coverThemeHeaderTopPad = coverThemeHeaderTopPad,
        coverThemeHeaderTop = coverThemeHeaderTop,
        spatialCoverRequested = spatialCoverRequested,
        requestedSpatialTilt = requestedSpatialTilt,
        spatialCoverSensitivity = appearance.spatialCoverSensitivity,
        spatialCoverReady = spatialCoverState is SpatialCoverResolveState.Ready,
        effLyricsProgress = effLyricsProgress,
        mixActive = mixVisual != null,
        shareActive = shareActive,
        shareP = shareP,
        shareChromeAlpha = shareChromeAlpha,
        shareChromeBlur = shareChromeBlur,
        activeInk = activeInk,
        secondaryInk = secondaryInk,
        lyricInk = lyricInk,
        lyricSubInk = lyricSubInk,
        lyricChromeBlend = lyricChromeBlend,
        sharedClick = sharedClick,
    )
}

@Composable
private fun FullPlayerGlassCardLayer(
    m: FullPlayerMetrics,
    glassCardRect: FullscreenPlayerCard,
    touchPoint: Offset,
    touching: Boolean,
    appearance: NowPlayingConfig,
    backdrop: Backdrop,
    miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    menuTint: Color,
    active: Boolean,
    model: AuraViewModel,
) {
    val glassTop = glassCardRect.top
    val cardLeftPx = with(m.density) { glassCardRect.left.toPx() }
    val cardTopPx = with(m.density) { glassTop.toPx() }
    val cardWidthPx = with(m.density) { glassCardRect.width.toPx() }
    val cardHeightPx = with(m.density) { glassCardRect.height.toPx() }
    val localTouch = touchPoint - Offset(cardLeftPx, cardTopPx)
    val touchInside = touching && localTouch.x in 0f..cardWidthPx && localTouch.y in 0f..cardHeightPx
    val useFullscreenGlass = appearance.fullscreenGlass && btm.m.auraplayer.ui.LocalAdvancedMaterialEnabled.current
    val isLightGlass = !LocalPlayerSurfaceStyle.current.isDark
    val touchLight by animateFloatAsState(
        if (useFullscreenGlass && touchInside) .19f else 0f,
        tween(if (touchInside) 100 else 320),
        label = "playerCardTouchLight",
    )
    val cardMaterial = if (useFullscreenGlass) {
        Modifier.drawAppGlassBackdrop(
            backdrop = backdrop,
            shape = { RoundedCornerShape(30.dp) },
            effects = {
                vibrancy()
                backdropBlur(5.dp.toPx())
                lens(28.dp.toPx(), 42.dp.toPx(), chromaticAberration = true)
            },
            highlight = { Highlight.Default.copy(alpha = if (isLightGlass) .75f else .60f) },
            onDrawSurface = { drawRect(menuTint.copy(alpha = if (isLightGlass) .46f else .18f)) },
        )
    } else {
        Modifier.playerMenuMaterial(miuixBackdrop, menuTint, 30.dp)
    }
    Box(
        Modifier
            .offset(glassCardRect.left, glassTop)
            .size(glassCardRect.width, glassCardRect.height)
            .graphicsLayer { this.alpha = if (m.coverflowActive) 0f else m.alpha * (1f - m.p) * m.shareChromeAlpha }
            .graphicsLayer { setPlayerLayerBlur(m.shareChromeBlur) }
            .then(cardMaterial)
            .clip(RoundedCornerShape(30.dp))
            .drawWithContent {
                drawContent()
                if (useFullscreenGlass && touchLight > .001f) {
                    val radius = size.width * .65f
                    drawRect(
                        Brush.radialGradient(
                            listOf(Color.White.copy(alpha = touchLight), Color.White.copy(alpha = touchLight * .32f), Color.Transparent),
                            center = localTouch,
                            radius = radius.coerceAtLeast(1f),
                        ),
                    )
                }
            },
    )
    if (m.p < .01f && !m.landscape) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(glassTop.coerceAtLeast(0.dp))
                .playerTrackSwipe(appearance.swipeTracks && active && !model.togetherGuestReadOnly, model::next, model::previous),
        )
    }
}

@Composable
private fun FullPlayerArtworkLayer(
    m: FullPlayerMetrics,
    miniMetrics: PlayerMiniMetrics,
    song: btm.m.auraplayer.data.Song,
    onCoverLongPress: () -> Unit = {},
    appearance: NowPlayingConfig,
    coverPalette: CorePalettes,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    active: Boolean,
    mixVisual: btm.m.auraplayer.auramix.AuraMixVisualTransition?,
    spatialCoverState: SpatialCoverResolveState,
    motionVideoPath: String?,
    motionVideoUrl: String? = null,
    videoFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    onCoverRectChanged: (Rect) -> Unit = {},
    motionVideoAllowed: Boolean,
    model: AuraViewModel,
    lowPower: Boolean = false,
) {
    val immGeom = m.immGeom
    val effectiveCoverTheme = btm.m.auraplayer.playback.resolveConfiguredCoverTheme(
        appearance.coverTheme,
        song.isBilibili,
        appearance.bilibiliAutoCover16x9,
    )
    val miniScale = miniMetrics.scale
    val miniCoverSize = miniMetrics.coverSize
    val miniCoverX = miniMetrics.coverX
    val miniCoverY = miniMetrics.coverY
    val aodStatic = LocalStaticAod.current
    val pausedScale by animateFloatAsState(
        if (aodStatic || model.playbackRequested) 1f else 0.92f,
        if (aodStatic) snap() else AuraMotion.scaledTween(220, easing = FastOutSlowInEasing), label = "coverPauseScale",
    )
    // 开启沉浸式封面后，播放/暂停不再缩放封面（保留切歌回弹与常规封面模式的暂停反馈）。
    val immersivePausedScale = if (appearance.immersiveCover) 1f else pausedScale
    // 切歌淡入/回弹只保留一份状态，横竖屏/沉浸分支切换时封面动效不会重新起跳。
    val miniArtFade = remember { Animatable(1f) }
    val miniArtScale = remember { Animatable(1f) }
    LaunchedEffect(song.key, aodStatic) {
        if (!aodStatic && m.e < .45f) {
            miniArtFade.snapTo(.30f)
            miniArtScale.snapTo(.86f)
            launch { miniArtScale.animateTo(1f, spring(dampingRatio = .78f, stiffness = 520f)) }
            miniArtFade.animateTo(1f, AuraMotion.scaledTween(280, easing = FastOutSlowInEasing))
        } else if (aodStatic) {
            miniArtFade.snapTo(1f)
            miniArtScale.snapTo(1f)
        }
    }
    if (immGeom != null) {
        val topLeftDisplayCorner = rememberBottomScreenCornerRadius(0.dp, android.view.RoundedCorner.POSITION_TOP_LEFT)
        val topRightDisplayCorner = rememberBottomScreenCornerRadius(0.dp, android.view.RoundedCorner.POSITION_TOP_RIGHT)
        val bottomLeftDisplayCorner = rememberBottomScreenCornerRadius(0.dp, android.view.RoundedCorner.POSITION_BOTTOM_LEFT)
        val bottomRightDisplayCorner = rememberBottomScreenCornerRadius(0.dp, android.view.RoundedCorner.POSITION_BOTTOM_RIGHT)
        val portraitTopCorner = when {
            m.compactWindow -> minOf(topLeftDisplayCorner, bottomRightDisplayCorner).coerceAtLeast(18.dp)
            topLeftDisplayCorner > 0.dp -> topLeftDisplayCorner
            else -> bottomRightDisplayCorner
        }
        val landscapeLeftTopCorner = if (m.compactWindow) topLeftDisplayCorner.coerceAtLeast(18.dp) else topLeftDisplayCorner
        val landscapeLeftBottomCorner = if (m.compactWindow) bottomLeftDisplayCorner.coerceAtLeast(18.dp) else bottomLeftDisplayCorner
        val landscapeGeom = m.landscapeGeom
        val immCompactX = landscapeGeom?.lyricsCompactCoverX ?: m.smallX
        val immCompactY = landscapeGeom?.lyricsCompactCoverY ?: m.smallY
        val immTargetW = lerp(immGeom.coverWidth, m.small, m.effLyricsProgress)
        val immTargetH = lerp(immGeom.coverHeight, m.small, m.effLyricsProgress)
        val immTargetX = lerp(immGeom.coverX, immCompactX, m.effLyricsProgress)
        val immTargetY = lerp(immGeom.coverY, immCompactY, m.effLyricsProgress)
        val immCurW = lerp(miniCoverSize, immTargetW, m.e)
        val immCurH = lerp(miniCoverSize, immTargetH, m.e)
        val immCurX = lerp(miniCoverX, immTargetX, m.e)
        val immCurY = lerp(miniCoverY, immTargetY, m.e)
        val miniCorner = 13.dp * miniScale
        val immCurTopStartRadius = lerp(
            miniCorner,
            lerp(if (landscapeGeom != null) landscapeLeftTopCorner else portraitTopCorner, 9.dp, m.effLyricsProgress),
            m.e,
        )
        val immCurTopEndRadius = lerp(
            miniCorner,
            lerp(if (landscapeGeom != null) 0.dp else topRightDisplayCorner.takeIf { it > 0.dp } ?: portraitTopCorner, 9.dp, m.effLyricsProgress),
            m.e,
        )
        val immCurBottomStartRadius = if (landscapeGeom != null) {
            lerp(miniCorner, lerp(landscapeLeftBottomCorner, 9.dp, m.effLyricsProgress), m.e)
        } else {
            immersiveCoverBottomCornerRadius(miniCorner, 9.dp, m.e, m.effLyricsProgress)
        }
        val immCurBottomEndRadius = immersiveCoverBottomCornerRadius(miniCorner, 9.dp, m.e, m.effLyricsProgress)
        val immFeather = (m.e * (1f - m.effLyricsProgress)).coerceIn(0f, 1f)
        Cover(
            uri = song.artwork,
            modifier = Modifier
                .offset(immCurX, immCurY)
                .size(immCurW, immCurH)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    scaleX = immersivePausedScale * if (aodStatic) 1f else miniArtScale.value
                    scaleY = immersivePausedScale * if (aodStatic) 1f else miniArtScale.value
                    translationX = m.miniShift
                    this.alpha = m.miniAlpha * (if (aodStatic) 1f else miniArtFade.value) * (1f - m.coverflowReveal) * m.shareChromeAlpha
                }
                .then(if (m.shareChromeBlur > 0.dp) Modifier.graphicsLayer { setCachedBlurUnbounded(m.shareChromeBlur) } else Modifier)
                .playerTrackSwipe(appearance.swipeTracks && active && m.p < .01f && !m.coverflowActive && !model.togetherGuestReadOnly, model::next, model::previous),
            radius = immCurTopStartRadius,
            topEndRadius = immCurTopEndRadius,
            bottomRadius = immCurBottomStartRadius,
            bottomEndRadius = immCurBottomEndRadius,
            onClick = { if (!m.shareActive && m.coverflowReveal < 0.5f) m.sharedClick() },
            onLongClick = { if (!m.shareActive) onCoverLongPress() },
            animation = appearance.coverAnimation,
            animate = active && !lowPower && m.e > .99f && m.coverflowReveal < 0.5f,
            vinylSpin = effectiveCoverTheme == CoverTheme.VINYL,
            spinActive = model.playing && !aodStatic && !lowPower && m.coverflowReveal < 0.5f &&
                !btm.m.auraplayer.ui.LocalSeamlessAnimationActive.current.value &&
                ((active && m.e > .99f) || m.e < .45f),
            transitionKey = song.key,
            mixVisual = mixVisual,
            placeholderTint = m.activeInk.copy(alpha = .3f),
            spatialState = spatialCoverState,
            spatialActive = m.spatialCoverRendering && m.coverflowReveal < 0.5f,
            spatialTilt = m.spatialCoverTilt,
            immersiveFeather = immFeather,
            immersiveHorizontal = landscapeGeom != null,
            motionVideoPath = motionVideoPath,
            motionVideoUrl = if (lowPower) null else motionVideoUrl,
            motionPositionProvider = { model.position },
            motionPlaying = motionVideoAllowed && model.playing && m.motionOverlayAlpha > 0.01f && m.coverflowReveal < 0.5f && mixVisual == null,
            motionOverlayAlpha = m.motionOverlayAlpha * (1f - m.coverflowReveal),
        )
        val immScrimStrength = m.alpha * (1f - m.effLyricsProgress) * (1f - m.coverflowReveal)
        if (immScrimStrength > 0.001f) {
            val isLightPlayer = !LocalPlayerSurfaceStyle.current.isDark
            val scrimTone = when {
                expressive != null -> expressive.surface
                oneUi != null -> oneUi.background
                else -> Color(coverPalette.secondary.tone(if (isLightPlayer) 94 else 14))
            }
            if (landscapeGeom != null) {
                val scrimLeft = immGeom.coverWidth * 0.46f
                val scrimWidth = (immGeom.coverWidth - scrimLeft + 44.dp).coerceAtLeast(1.dp)
                Box(
                    Modifier
                        .offset(x = scrimLeft)
                        .width(scrimWidth)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = m.miniShift
                            this.alpha = immScrimStrength * m.shareChromeAlpha
                        }
                        .graphicsLayer { setPlayerLayerBlur(m.shareChromeBlur) }
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                0.40f to scrimTone.copy(alpha = 0.22f),
                                0.72f to scrimTone.copy(alpha = 0.44f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
            } else {
                val scrimTop = immGeom.coverHeight * 0.44f
                val scrimHeight = (immGeom.coverHeight - scrimTop + 44.dp).coerceAtLeast(1.dp)
                Box(
                    Modifier
                        .offset(y = scrimTop)
                        .fillMaxWidth()
                        .height(scrimHeight)
                        .graphicsLayer {
                            translationX = m.miniShift
                            this.alpha = immScrimStrength * m.shareChromeAlpha
                        }
                        .graphicsLayer { setPlayerLayerBlur(m.shareChromeBlur) }
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.40f to scrimTone.copy(alpha = 0.22f),
                                0.72f to scrimTone.copy(alpha = 0.44f),
                                1f to Color.Transparent,
                            ),
                        ),
                )
            }
        }
    } else {
        val stageCoverHeroRadius = when {
            m.coverflowMetrics != null -> (m.coverflowMetrics.cardSize * 0.088f).coerceIn(16.dp, 26.dp)
            m.tiledWallMetrics != null -> m.tiledWallMetrics.cornerRadius * 1.825f
            else -> m.baseCoverRadius
        }
        // 展开/收起全程在 layout、draw、layer 阶段读取连续进度，避免封面层逐帧重组。
        // 每次图层失效时返回新的形状实例，确保 RenderNode 重新计算圆角轮廓。
        val sharedShapeProvider: () -> Shape = {
            val e = m.e
            val sharedSize = lerp(miniCoverSize, m.fullCoverSize, e)
            val sharedScale = (sharedSize / m.coverSize.coerceAtLeast(1.dp)).coerceAtLeast(0.001f)
            val cornerProgress = if (m.landscapeGeom != null) m.showSmallLandscapeCover else m.p
            val sharedRadius = lerp(
                13.dp * miniScale,
                stageCoverHeroRadius + (9.dp - stageCoverHeroRadius) * cornerProgress,
                e,
            )
            RoundedCornerShape(sharedRadius / sharedScale)
        }
        val animateCover by remember(m, active, lowPower) {
            derivedStateOf { active && !lowPower && m.e > .99f && m.coverflowSharedVis > 0.05f }
        }
        val seamlessPageActive = btm.m.auraplayer.ui.LocalSeamlessAnimationActive.current
        val spinCover by remember(m, active, lowPower, aodStatic) {
            derivedStateOf {
                model.playing && !aodStatic && !lowPower && !seamlessPageActive.value && m.coverflowSharedVis > 0.05f &&
                    ((active && m.e > .99f) || m.e < .45f)
            }
        }
        val spatialActive by remember(m) {
            derivedStateOf { m.spatialCoverRendering && m.coverflowSharedVis > 0.05f }
        }
        val hasMotionVideo = !motionVideoPath.isNullOrBlank() || !motionVideoUrl.isNullOrBlank()
        val motionPlaying by remember(m, hasMotionVideo, motionVideoAllowed, mixVisual, aodStatic) {
            derivedStateOf {
                hasMotionVideo && motionVideoAllowed && model.audiblePlaying && !videoFullscreen && m.motionOverlayAlpha > 0.01f &&
                    m.coverflowSharedVis > 0.05f && mixVisual == null
            }
        }
        val motionAlpha by remember(m, hasMotionVideo) {
            derivedStateOf { if (hasMotionVideo) m.motionOverlayAlpha * m.coverflowSharedVis else 0f }
        }
        val trackSwipeEnabled by remember(m, active, appearance.swipeTracks) {
            derivedStateOf { appearance.swipeTracks && active && m.p < .01f && !m.fullscreen && !m.coverflowActive }
        }
        val portraitSlideDistancePx = if (m.landscapeGeom == null) {
            with(m.density) { (m.w - m.coverX).toPx() }
        } else {
            null
        }
        Cover(
            uri = song.artwork,
            modifier = Modifier
                .offset {
                    val e = m.e
                    val sharedX = lerp(miniCoverX, m.targetCoverX, e)
                    val sharedY = lerp(miniCoverY, m.targetCoverY, e)
                    IntOffset(sharedX.roundToPx(), sharedY.roundToPx())
                }
                .size(m.coverWidth, m.coverSize)
                .graphicsLayer {
                    val e = m.e
                    val sharedScaleX = (lerp(miniCoverSize, m.fullCoverWidth, e) / m.coverWidth.coerceAtLeast(1.dp)).coerceAtLeast(0.001f)
                    val sharedScaleY = (lerp(miniCoverSize, m.fullCoverSize, e) / m.coverSize.coerceAtLeast(1.dp)).coerceAtLeast(0.001f)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = sharedScaleX
                    scaleY = sharedScaleY
                    translationX = m.miniShift
                    val portraitFullscreenHidden = m.fullscreen && !m.landscape && !m.coverflowActive
                    // 封面要在整个展开过程里都看得见：旧实现直接乘 miniAlpha，
                    // 而 miniAlpha 到 e≈0.34 就归零，封面只飞了三分之一便消失、
                    // 再靠全屏布局自己淡入，观感就是"封面没有共享"。
                    // 全程 1：展开/收起都由这一份封面承载，不再中途淡出，
                    // 否则封面飞一半就消失、再让位给另一份淡入，看着就是不共享。
                    // 竖屏也一样：整段展开/收起都由这一份封面承载。竖屏全屏布局里
                    // 没有再画一张封面，这里一旦中途归零，屏幕就直接变成没有封面。
                    val sharedCoverHold = 1f
                    this.alpha = sharedCoverHold * (if (portraitFullscreenHidden) 1f - e * (1f - m.p) else 1f) *
                        m.coverflowSharedVis * m.shareChromeAlpha * (if (aodStatic) 1f else miniArtFade.value)
                }
                // 暂停缩小始终以封面中心为基准，不改变封面位置。
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                    scaleX = pausedScale * if (aodStatic) 1f else miniArtScale.value
                    scaleY = pausedScale * if (aodStatic) 1f else miniArtScale.value
                }
                .then(if (m.shareChromeBlur > 0.dp) Modifier.graphicsLayer { setCachedBlurUnbounded(m.shareChromeBlur) } else Modifier)
                .onGloballyPositioned { onCoverRectChanged(it.boundsInWindow()) }
                .playerTrackSwipe(trackSwipeEnabled && !model.togetherGuestReadOnly, model::next, model::previous),
            radius = stageCoverHeroRadius,
            coverShapeProvider = sharedShapeProvider,
            onClick = { if (!m.shareActive && m.coverflowSharedVis > 0.5f) m.sharedClick() },
            onLongClick = { if (!m.shareActive) onCoverLongPress() },
            animation = appearance.coverAnimation,
            animate = animateCover,
            vinylSpin = effectiveCoverTheme == CoverTheme.VINYL,
            spinActive = spinCover,
            transitionKey = song.key,
            slideDistancePx = portraitSlideDistancePx,
            mixVisual = mixVisual,
            placeholderTint = m.activeInk.copy(alpha = .3f),
            spatialState = spatialCoverState,
            spatialActive = spatialActive,
            spatialTiltProvider = { m.spatialCoverTilt },
            motionVideoPath = motionVideoPath,
            motionVideoUrl = if (lowPower) null else motionVideoUrl,
            motionPositionProvider = { model.position },
            motionPlaying = motionPlaying,
            motionOverlayAlpha = motionAlpha,
        )
    }

}

@Composable
private fun FullPlayerCoverThemeStageLayer(
    m: FullPlayerMetrics,
    model: AuraViewModel,
    song: btm.m.auraplayer.data.Song,
    appearance: NowPlayingConfig,
    coverPalette: CorePalettes,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    backdrop: Backdrop,
    miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    menuTint: Color,
    mixVisual: btm.m.auraplayer.auramix.AuraMixVisualTransition?,
    spatialCoverState: SpatialCoverResolveState,
    spatialTilt: State<Offset>,
    motionVideoPath: String?,
    motionVideoAllowed: Boolean,
    active: Boolean,
    stageVisible: Boolean,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onQualityMenuExpanded: (Boolean) -> Unit,
    onDragActiveChange: (Boolean) -> Unit,
    onCoverLongPress: () -> Unit,
    onCoverflowExit: () -> Unit,
    headerBackVisible: Boolean,
) {
    val metrics by rememberUpdatedState(m)
    val stageVisibleState = rememberUpdatedState(stageVisible)
    val stageMod = remember {
        Modifier
            .fillMaxSize()
            .layout { measurable, constraints ->
                val stage = measurable.measure(constraints)
                layout(stage.width, stage.height) {
                    if (stageVisibleState.value) stage.place(0, 0)
                }
            }
            .graphicsLayer {
                val revealAlpha = metrics.stageRevealAlpha
                alpha = revealAlpha * metrics.shareChromeAlpha
                setPlayerLayerBlur(metrics.shareChromeBlur)
            }
    }
    val heroContentAlpha = remember { derivedStateOf { metrics.stageHeroContentAlpha } }
    val stageInteractive by remember {
        derivedStateOf { !metrics.shareActive && metrics.stageRevealAlpha > 0.45f }
    }
    val stageSettled by remember {
        derivedStateOf { !metrics.shareActive && metrics.e >= 0.985f && metrics.p < 0.01f }
    }
    val stageMotionVisible by remember { derivedStateOf { metrics.stageRevealAlpha > 0.30f } }
    val stageSpatialCoverRendering by remember { derivedStateOf { metrics.spatialCoverRendering } }
    val stageParams = CoverThemeStageParams(
        model = model,
        song = song,
        appearance = appearance,
        coverPalette = coverPalette,
        expressive = expressive,
        oneUi = oneUi,
        backdrop = backdrop,
        miuixBackdrop = miuixBackdrop,
        menuTint = menuTint,
        activeInk = m.activeInk,
        secondaryInk = m.secondaryInk,
        mixVisual = mixVisual,
        spatialCoverState = spatialCoverState,
        spatialCoverRendering = stageSpatialCoverRendering,
        spatialTilt = spatialTilt,
        motionVideoPath = motionVideoPath,
        motionVideoAllowed = motionVideoAllowed && stageMotionVisible,
        active = active,
        interactive = stageInteractive,
        lyricsOpen = lyricsOpen,
        queueOpen = queueOpen,
        topInset = m.effectiveStatus,
        leftInset = m.effectiveLeftInset,
        rightInset = m.effectiveRightInset,
        bottomInset = m.effectiveBottomInset,
        headerTopPadding = m.coverThemeHeaderTopPad,
        reserveSpatialCubeSlot = m.hasCubeOnTitleRow,
        maxWidth = m.w,
        maxHeight = m.h,
        heroContentAlpha = heroContentAlpha,
        stageVisible = stageVisible,
        stageSettled = stageSettled,
        onLyrics = onLyrics,
        onQueue = onQueue,
        onQualityMenuExpanded = onQualityMenuExpanded,
        onDragActiveChange = onDragActiveChange,
        onCoverLongPress = onCoverLongPress,
        onCoverflowExit = onCoverflowExit,
        headerBackVisible = headerBackVisible,
    )
    when (m.activeCoverTheme) {
        CoverTheme.COVERFLOW -> PlayerCoverflowStage(params = stageParams, modifier = stageMod)
        CoverTheme.TILED -> PlayerTiledStage(params = stageParams, modifier = stageMod)
        CoverTheme.SQUARE, CoverTheme.VINYL, CoverTheme.BILIBILI -> Unit
    }
}

@Composable
private fun FullPlayerChromeAndLyricsLayer(
    m: FullPlayerMetrics,
    model: AuraViewModel,
    song: btm.m.auraplayer.data.Song,
    appearance: NowPlayingConfig,
    coverPalette: CorePalettes,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    backdrop: Backdrop,
    active: Boolean,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    queueBlend: Float,
    immersive: Boolean,
    simulatedAod: Boolean,
    aodProgress: Float,
    lowPowerLyrics: Boolean,
    unlockFrameRateLimits: Boolean = false,
    isMultiWindow: Boolean,
    tiledChromeAlpha: Float,
    textHeight: Int,
    spatialTilt: () -> Offset,
    shareTransition: LyricShareTransitionState?,
    onClose: () -> Unit,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onQualityMenuExpanded: (Boolean) -> Unit,
    openSharePage: (Int, Rect?, Rect?) -> Unit,
) {
    val landscapeGeom = m.landscapeGeom
    val immGeom = m.immGeom
    val lyricInk = m.lyricInk
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                // 各控件组分别按波浪阈值淡入；外层只负责分享转场透明度。
                this.alpha = m.shareChromeAlpha
                setPlayerLayerBlur(m.shareChromeBlur)
            },
    ) {
        val handleBase = when {
            m.landscape && immersive -> 0.48f
            immGeom != null && m.p < 0.5f -> 0.48f + 0.52f * (m.p / 0.5f)
            else -> 1f
        }
        val handleAlpha = handleBase * (1f - aodProgress)
        val handleY = when {
            m.coverflowActive -> m.coverThemeHeaderTop + (m.buttonSize - 28.dp) / 2f
            m.landscape || m.compactWindow -> m.effectiveStatus + 2.dp
            immGeom != null -> m.effectiveStatus + 6.dp
            else -> m.effectiveStatus + 12.dp * PlayerPaddingScale
        }
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset(y = handleY)
                .size(104.dp, 28.dp)
                .graphicsLayer { this.alpha = handleAlpha * tiledChromeAlpha * m.alpha }
                .clip(RoundedCornerShape(50))
                .semantics { contentDescription = tr("collapse_player", "收起播放器") }
                .playerSurfaceClick(onClose),
            contentAlignment = Alignment.Center,
        ) {
            val pillWidth = if (m.landscape || isMultiWindow) 52.dp else 80.dp
            val pillHeight = if (m.landscape || isMultiWindow) 4.5.dp else 6.dp
            when {
                expressive != null -> Box(Modifier.width(48.dp).height(4.5.dp).clip(RoundedCornerShape(50)).background(expressive.dragHandleColor))
                oneUi != null -> Box(Modifier.width(48.dp).height(4.5.dp).clip(RoundedCornerShape(50)).background(oneUi.track))
                else -> {
                    val handleAlpha = if (LocalPlayerSurfaceStyle.current.isDark) .36f else .24f
                    Box(Modifier.width(pillWidth).height(pillHeight).clip(RoundedCornerShape(50)).background(m.activeInk.copy(alpha = handleAlpha)))
                }
            }
        }
        if (queueBlend > .001f && m.p > 0f) {
            val queueInnerHorizontalPad = 8.dp
            val queueMod = if (landscapeGeom != null) {
                Modifier
                    .offset(x = landscapeGeom.rightPaneX, y = landscapeGeom.usableTop)
                    .size(
                        landscapeGeom.rightPaneWidth,
                        (landscapeGeom.usableBottom - landscapeGeom.usableTop).coerceAtLeast(1.dp),
                    )
            } else {
                val qTop = m.smallY + m.small + (if (m.compactWindow) 12.dp else 20.dp * PlayerPaddingScale)
                Modifier
                    .offset(y = qTop)
                    .fillMaxWidth()
                    .height((m.seekY + 50.dp - qTop - 8.dp).coerceAtLeast(1.dp))
                    .padding(horizontal = (m.smallX - queueInnerHorizontalPad).coerceAtLeast(0.dp))
            }
            PlayerQueue(
                model,
                backdrop = backdrop,
                horizontalPadding = if (landscapeGeom != null) 4.dp else queueInnerHorizontalPad,
                expressive = expressive,
                oneUi = oneUi,
                modifier = queueMod
                    .graphicsLayer {
                        this.alpha = m.alpha * m.p * queueBlend * (1f - 0.38f * aodProgress)
                        translationY = (1f - m.p) * 24.dp.toPx()
                        val blurPx = ((1f - m.p) * 12f + queueBlend * (1f - queueBlend) * 20f).dp.toPx()
                        setCachedBlur(blurPx)
                    },
            )
        }
        if (landscapeGeom != null) {
            val normalCtrlAlpha = if (m.coverflowActive) 0f else ((1f - m.p) * m.controlsVisibility).coerceIn(0f, 1f)
            val landscapeHeaderReserve = with(m.density) {
                maxOf(46.dp, if (textHeight > 0) textHeight.toDp() else 48.dp)
            }
            val rightCtrlTop = landscapeGeom.controlStackTop + landscapeHeaderReserve + 8.dp
            val rightCtrlHeight = (landscapeGeom.controlStackTop + landscapeGeom.controlStackHeight - rightCtrlTop).coerceAtLeast(110.dp)
            if (normalCtrlAlpha > 0.001f) {
                val lScale = landscapeGeom.controlsScale
                val sliderH = when (appearance.glowProgress) {
                    GlowProgressStyle.ONE -> 32.dp
                    GlowProgressStyle.HYPER -> 26.dp
                    GlowProgressStyle.OFF -> 22.dp
                } * lScale.coerceAtLeast(0.84f)
                Column(
                    Modifier
                        .offset(x = landscapeGeom.rightPaneX, y = rightCtrlTop)
                        .size(landscapeGeom.rightPaneWidth, rightCtrlHeight)
                        .graphicsLayer { this.alpha = normalCtrlAlpha },
                ) {
                    PlayerProgressSection(
                        model = model,
                        song = song,
                        appearance = appearance,
                        coverPalette = coverPalette,
                        expressive = expressive,
                        oneUi = oneUi,
                        backdrop = backdrop,
                        active = active,
                        queueOpen = queueOpen,
                        controlsVisibility = normalCtrlAlpha,
                        sliderHeight = sliderH,
                        footerHeight = (26.dp * lScale.coerceAtLeast(0.88f)).coerceAtLeast(24.dp),
                        horizontalInset = 0.dp,
                        onQualityMenuExpanded = onQualityMenuExpanded,
                        modifier = Modifier.graphicsLayer {
                            this.alpha = (1f - queueBlend) * playerChromeWaveAlpha(m.e, 0f)
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    PlayerTransportSection(
                        model = model,
                        expressive = expressive,
                        oneUi = oneUi,
                        scale = lScale.coerceIn(0.80f, 1.0f),
                        rowHeight = (74.dp * lScale).coerceIn(54.dp, 82.dp),
                        modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .06f) },
                    )
                    Spacer(Modifier.weight(1f))
                    if (appearance.showVolume) {
                        PlayerVolumeSection(
                            expressive = expressive,
                            oneUi = oneUi,
                            height = (38.dp * lScale).coerceIn(30.dp, 42.dp),
                            modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .12f) },
                        )
                    }
                    PlayerBottomActionsSection(
                        model = model,
                        song = song,
                        lyricsOpen = lyricsOpen,
                        queueOpen = queueOpen,
                        expressive = expressive,
                        oneUi = oneUi,
                        rowHeight = (46.dp * lScale).coerceIn(36.dp, 50.dp),
                        bottomTouch = (44.dp * lScale).coerceIn(34.dp, 48.dp),
                        bottomIcon = (28.dp * lScale).coerceIn(22.dp, 31.dp),
                        onLyrics = onLyrics,
                        onQueue = onQueue,
                        modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .18f) },
                    )
                }
            }
            val leftCtrlAlpha = (m.p * m.controlsVisibility).coerceIn(0f, 1f)
            if (leftCtrlAlpha > 0.001f) {
                val tabletControls = landscapeGeom.tabletControls
                val leftCtrlTop = tabletControls?.top
                    ?: (landscapeGeom.lyricsCompactCoverY + landscapeGeom.lyricsCompactCoverSize + 8.dp)
                val leftCtrlHeight = (landscapeGeom.usableBottom - leftCtrlTop).coerceAtLeast(100.dp)
                val clScale = (leftCtrlHeight.value / 190f).coerceIn(0.60f, 0.88f)
                val showLeftVolume = appearance.showVolume && (tabletControls != null || leftCtrlHeight >= 158.dp)
                Column(
                    Modifier
                        .offset(x = landscapeGeom.leftPaneX, y = leftCtrlTop)
                        .size(landscapeGeom.leftPaneWidth, leftCtrlHeight)
                        .graphicsLayer { this.alpha = leftCtrlAlpha },
                    verticalArrangement = if (tabletControls != null) {
                        Arrangement.spacedBy(TabletPlayerControlGap, Alignment.Bottom)
                    } else {
                        Arrangement.Top
                    },
                ) {
                    PlayerProgressSection(
                        model = model,
                        song = song,
                        appearance = appearance,
                        coverPalette = coverPalette,
                        expressive = expressive,
                        oneUi = oneUi,
                        backdrop = backdrop,
                        active = active,
                        queueOpen = queueOpen,
                        controlsVisibility = leftCtrlAlpha,
                        sliderHeight = if (tabletControls != null) TabletPlayerSliderHeight else 20.dp * clScale.coerceAtLeast(0.84f),
                        footerHeight = tabletControls?.progressFooterHeight ?: (20.dp * clScale.coerceAtLeast(0.84f)),
                        horizontalInset = 0.dp,
                        onQualityMenuExpanded = onQualityMenuExpanded,
                        modifier = Modifier.graphicsLayer {
                            this.alpha = (1f - queueBlend) * playerChromeWaveAlpha(m.e, 0f)
                        },
                    )
                    if (tabletControls == null) Spacer(Modifier.weight(1f))
                    PlayerTransportSection(
                        model = model,
                        expressive = expressive,
                        oneUi = oneUi,
                        scale = if (tabletControls != null) .84f else clScale.coerceIn(0.72f, 0.88f),
                        rowHeight = if (tabletControls != null) TabletPlayerTransportHeight else (58.dp * clScale).coerceIn(46.dp, 64.dp),
                        modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .06f) },
                    )
                    if (showLeftVolume) {
                        if (tabletControls == null) Spacer(Modifier.weight(0.6f))
                        PlayerVolumeSection(
                            expressive = expressive,
                            oneUi = oneUi,
                            height = if (tabletControls != null) TabletPlayerVolumeHeight else (32.dp * clScale).coerceIn(26.dp, 36.dp),
                            modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .12f) },
                        )
                    }
                    if (tabletControls == null) Spacer(Modifier.weight(0.6f))
                    PlayerBottomActionsSection(
                        model = model,
                        song = song,
                        lyricsOpen = lyricsOpen,
                        queueOpen = queueOpen,
                        expressive = expressive,
                        oneUi = oneUi,
                        rowHeight = if (tabletControls != null) TabletPlayerActionsHeight else (42.dp * clScale).coerceIn(34.dp, 46.dp),
                        bottomTouch = if (tabletControls != null) 44.dp else (40.dp * clScale).coerceIn(32.dp, 44.dp),
                        bottomIcon = if (tabletControls != null) 28.dp else (26.dp * clScale).coerceIn(20.dp, 29.dp),
                        onLyrics = onLyrics,
                        onQueue = onQueue,
                        modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .18f) },
                    )
                }
            }
        } else {
            val portraitCtrlVis = (m.controlsVisibility * (if (m.usesStageDock) m.p else 1f)).coerceIn(0f, 1f)
            if (portraitCtrlVis > .001f) {
                Column(
                    Modifier
                        .offset(y = m.seekY)
                        .fillMaxWidth()
                        .graphicsLayer { this.alpha = portraitCtrlVis * tiledChromeAlpha }
                        .height(
                            m.controlSize(
                                (m.fullCard.height - 76.dp).coerceAtLeast(1.dp),
                                (m.h - m.normalSeekY - m.portraitNav - 10.dp).coerceAtLeast(m.baseControlsHeight),
                            ),
                        )
                        .padding(horizontal = m.margin),
                ) {
                    val sliderNormalHeight = when (appearance.glowProgress) {
                        GlowProgressStyle.ONE -> 36.dp
                        GlowProgressStyle.HYPER -> 30.dp
                        GlowProgressStyle.OFF -> 24.dp
                    } * m.compactScale
                    val sliderFullHeight = when (appearance.glowProgress) {
                        GlowProgressStyle.ONE -> 31.dp
                        GlowProgressStyle.HYPER -> 26.dp
                        GlowProgressStyle.OFF -> 20.dp
                    } * m.portraitControlsScale
                    PlayerProgressSection(
                        model = model,
                        song = song,
                        appearance = appearance,
                        coverPalette = coverPalette,
                        expressive = expressive,
                        oneUi = oneUi,
                        backdrop = backdrop,
                        active = active,
                        queueOpen = queueOpen,
                        controlsVisibility = portraitCtrlVis,
                        sliderHeight = m.controlSize(sliderFullHeight, sliderNormalHeight),
                        footerHeight = m.controlSize(20.dp * m.portraitControlsScale, 26.dp * m.compactScale),
                        horizontalInset = 0.dp,
                        onQualityMenuExpanded = onQualityMenuExpanded,
                        modifier = Modifier.graphicsLayer {
                            this.alpha = (1f - queueBlend) * playerChromeWaveAlpha(m.e, 0f)
                        },
                    )
                    Spacer(Modifier.weight(1f))
                    PlayerTransportSection(
                        model = model,
                        expressive = expressive,
                        oneUi = oneUi,
                        scale = m.portraitControlsScale,
                        rowHeight = m.controlSize(64.dp * m.portraitControlsScale, 100.dp * m.compactScale),
                        modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .06f) },
                    )
                    Spacer(Modifier.weight(1f))
                    if (appearance.showVolume) {
                        PlayerVolumeSection(
                            expressive = expressive,
                            oneUi = oneUi,
                            height = m.controlSize(32.dp * m.portraitControlsScale, 44.dp * m.compactScale),
                            modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .12f) },
                        )
                    }
                    PlayerBottomActionsSection(
                        model = model,
                        song = song,
                        lyricsOpen = lyricsOpen,
                        queueOpen = queueOpen,
                        expressive = expressive,
                        oneUi = oneUi,
                        rowHeight = m.controlSize(44.dp * m.portraitControlsScale, 56.dp * m.compactScale),
                        bottomTouch = m.controlSize(40.dp * m.portraitControlsScale, 48.dp * m.compactScale),
                        bottomIcon = m.controlSize(27.dp * m.portraitControlsScale, 32.dp * m.compactScale),
                        onLyrics = onLyrics,
                        onQueue = onQueue,
                        modifier = Modifier.graphicsLayer { this.alpha = playerChromeWaveAlpha(m.e, .18f) },
                    )
                }
            }
        }
    }
    // 切歌时歌词跟随封面/背景同一条 300ms 时间线淡入，减少动效和 AOD 下立即切换。
    val lyricTrackFade = remember { Animatable(1f) }
    var lyricFadeSongKey by remember { mutableStateOf(song.key) }
    val lyricFadeStatic = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    LaunchedEffect(song.key) {
        if (lyricFadeSongKey == song.key) return@LaunchedEffect
        lyricFadeSongKey = song.key
        if (lyricFadeStatic) {
            lyricTrackFade.snapTo(1f)
        } else {
            lyricTrackFade.snapTo(0f)
            lyricTrackFade.animateTo(1f, AuraMotion.scaledTween(AuraMotion.TrackChangeMs))
        }
    }
    // 歌词层显隐单独走一条快进快出的时间线：只跟随“歌词页”(lyricsOpen && !queueOpen)。
    // 之前用 lyricProgress*(1-queueBlend) 控制透明度，导致两类残留：
    // ① 歌词页→封面时与封面弹簧同速(≈250ms)淡出，第一行歌词正好压在放大的封面上，明显拖尾；
    // ② 队列淡出/淡入时 (1-queueBlend) 反向回升，把歌词短暂“露”出来（切队列或返回封面时闪现）。
    val lyricsLayerVisible = lyricsOpen && !queueOpen
    val lyricsReveal = remember { Animatable(if (lyricsLayerVisible) 1f else 0f) }
    LaunchedEffect(lyricsLayerVisible) {
        if (lyricsLayerVisible) {
            lyricsReveal.animateTo(1f, AuraMotion.scaledTween(150, easing = FastOutSlowInEasing))
        } else {
            // 退出（回封面/切队列）立即收掉：90ms 内归零，不等封面弹簧走完。
            lyricsReveal.animateTo(0f, AuraMotion.scaledTween(90, easing = FastOutLinearInEasing))
        }
    }
    if (m.p > 0f && queueBlend < .999f && lyricsReveal.value > .001f) {
        val lyricBoxModifier = if (landscapeGeom != null) {
            val bottomReserve = 52.dp * m.controlsVisibility
            Modifier
                .offset(x = landscapeGeom.rightPaneX, y = landscapeGeom.usableTop)
                .size(
                    landscapeGeom.rightPaneWidth,
                    (landscapeGeom.usableBottom - landscapeGeom.usableTop - bottomReserve).coerceAtLeast(1.dp),
                )
        } else {
            val portraitLyricsTop = m.smallY + m.small + (if (m.compactWindow) 10.dp else 20.dp * PlayerPaddingScale)
            val bottomReserve = 56.dp * m.controlsVisibility
            val portraitLyricsBottom = m.seekY - bottomReserve + (m.h - m.portraitNav - m.seekY) * (1f - m.controlsVisibility)
            Modifier
                .offset(y = portraitLyricsTop)
                .fillMaxWidth()
                .height((portraitLyricsBottom - portraitLyricsTop).coerceAtLeast(1.dp))
        }
        val lyricHorizontalPadDp = when {
            landscapeGeom != null -> 10f
            m.w < 330.dp -> 14f
            else -> 26f
        }
        val effectiveLyricScale = model.lyricSize.scale * when {
            landscapeGeom != null && landscapeGeom.rightPaneWidth < 360.dp -> (landscapeGeom.rightPaneWidth.value / 370f).coerceIn(0.76f, 1f)
            !m.landscape && m.w < 330.dp -> (m.w.value / 345f).coerceIn(0.76f, 1f)
            else -> 1f
        }
        val mainLyricScale = effectiveLyricScale * lyricScaleMultiplier(appearance.mainLyricScalePercent)
        val bgLyricScale = effectiveLyricScale * lyricScaleMultiplier(appearance.bgLyricScalePercent)
        Box(
            lyricBoxModifier
                .graphicsLayer {
                    val morphAlpha = m.alpha
                    val shareExitAlpha = if (m.shareActive) 1f - lyricShareSmoothStep(.06f, .62f, m.shareP) else 1f
                    val trackAlpha = lyricTrackFade.value
                    val revealAlpha = lyricsReveal.value
                    this.alpha = morphAlpha * m.p * (1f - queueBlend) * revealAlpha * shareExitAlpha * trackAlpha
                    var tx = 0f
                    var ty = (1f - m.p) * 24.dp.toPx() + (1f - trackAlpha) * 8.dp.toPx()
                    if (m.shareActive && shareTransition != null) {
                        val vp = shareTransition.sourceViewportBounds
                        val srcCenter = shareTransition.sourceRowBounds?.center ?: vp?.center
                        val dstCenter = shareTransition.targetRowBounds?.center ?: shareTransition.targetCardBounds?.center
                        val srcH = shareTransition.sourceRowBounds?.height?.takeIf { it > 0f }
                        val dstH = shareTransition.targetRowBounds?.height?.takeIf { it > 0f }
                        val endScale = if (srcH != null && dstH != null) (dstH / srcH).coerceIn(.48f, .88f) else .62f
                        val scale = 1f + (endScale - 1f) * m.shareP
                        if (vp != null && vp.width > 0f && vp.height > 0f && srcCenter != null) {
                            transformOrigin = TransformOrigin(
                                ((srcCenter.x - vp.left) / vp.width).coerceIn(0f, 1f),
                                ((srcCenter.y - vp.top) / vp.height).coerceIn(0f, 1f),
                            )
                        }
                        scaleX = scale
                        scaleY = scale
                        if (srcCenter != null && dstCenter != null) {
                            tx += (dstCenter.x - srcCenter.x) * m.shareP
                            ty += (dstCenter.y - srcCenter.y) * m.shareP
                        }
                    }
                    translationX = tx
                    translationY = ty
                },
        ) {
            if (model.lyrics.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (model.lyricsLoading) tr("lyrics_loading", "正在获取歌词…") else tr("lyrics_empty", "暂无歌词"),
                        color = lyricInk.copy(alpha = .55f),
                        fontSize = 20.sp,
                    )
                }
            } else {
                val uiScale = model.settings.value.uiScale
                key(uiScale) {
                    AndroidView(
                        factory = { PlayerLyricView(it, uiScale) },
                        update = {
                            val lyricTilt = if (appearance.spatialLyrics) {
                                scaleSpatialParallaxTilt(spatialTilt(), appearance.spatialLyricsSensitivity)
                            } else {
                                Offset.Zero
                            }
                            it.lyricTheme(appearance.lyricTheme)
                            it.tokyoLandmark(appearance.tokyoSceneLandmark)
                            it.spatialLyrics(appearance.spatialLyrics && !lowPowerLyrics)
                            it.spatialTilt(if (lowPowerLyrics) 0f else lyricTilt.x, if (lowPowerLyrics) 0f else lyricTilt.y)
                            // 模拟 AOD 不再用刺眼的纯白，压低到约 72% 亮度；低功耗与 AOD 仍走 30/10Hz 专属限制，
                            // 关闭低功耗时按设置的 120/90/60/40Hz 档位限制歌词帧订阅。
                            it.inkColor(if (simulatedAod) 0xFFB8B8B8.toInt() else lyricInk.toArgb())
                            it.setLowPowerMode(lowPower = lowPowerLyrics, aod = simulatedAod && !unlockFrameRateLimits)
                            it.setFrameRateUnlocked(unlockFrameRateLimits)
                            it.setFrameRateCap(
                                if (!unlockFrameRateLimits && immersive && !appearance.immersiveLowPower) {
                                    appearance.immersiveRefreshRateHz
                                } else 0,
                            )
                            it.submit(
                                lines = model.lyrics,
                                translation = model.showTranslation,
                                pronunciation = model.showPronunciation,
                                textScale = mainLyricScale,
                                horizontalPaddingDp = lyricHorizontalPadDp,
                                bgTextScale = bgLyricScale,
                            )
                            it.setPlaybackSpeed(model.playbackSpeed)
                            // 正偏移 = 歌词整体延后，因此把传给逐字视图的播放头向前减掉偏移量。
                            it.position(model.position - model.lyricOffsetMs, model.playing)
                            it.requestRedraw()
                            it.doubleTapSeek = appearance.lyricDoubleTapSeek
                            it.setLyricIntroDots(appearance.lyricIntroDots && !model.settings.value.reduceMotion)
                            it.onSeek = model::seekTo
                            it.onLongPress = { index -> openSharePage(index, it.rowBoundsInWindow(index)?.toComposeRect(), it.viewportBoundsInWindow().toComposeRect()) }
                            it.keepScreenOn = appearance.keepLyricsAwake && active && lyricsOpen && !simulatedAod
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}

private data class PlayerMetadataMorphGeometry(
    val x: Dp,
    val y: Dp,
    val width: Dp,
    val scale: Float,
)

/** 在 layout / graphicsLayer 阶段读取连续展开进度，避免元数据层逐帧重组。 */
private fun resolvePlayerMetadataMorphGeometry(
    m: FullPlayerMetrics,
    miniTextX: Dp,
    miniTextY: Dp,
    miniTextWidth: Dp,
    measuredTextHeight: Dp,
    miniScale: Float,
    landscapeGeom: LandscapePlayerGeometry?,
    coverThemeDockLayout: CoverThemeDockLayout?,
    dockMetaX: Dp,
    dockMetaY: Dp,
    dockMetaW: Dp,
    dockMetaRowW: Dp,
): PlayerMetadataMorphGeometry {
    val e = m.e
    val p = m.p
    val immGeom = m.immGeom
    val tabletControls = landscapeGeom?.tabletControls
    val compactTargetTextScale = 1f - (if (landscapeGeom != null) .14f else .22f)
    val dockMetaScale = coverThemeDockLayout?.let { it.titleSizeSp / 20f }
    val expandedTextScale = dockMetaScale?.let { it + (compactTargetTextScale - it) * p }
        ?: (1f - (if (landscapeGeom != null) .14f else .22f) * p)
    val textScale = .7f * miniScale + (expandedTextScale - .7f * miniScale) * e
    val metadataSize = if (m.squareCardFullscreen && !m.landscape) 1f - .12f * e * (1f - p) else 1f
    val fullTextX = if (landscapeGeom != null) {
        val normalMetaX = if (coverThemeDockLayout != null) dockMetaX else landscapeGeom.rightPaneX
        val compactMetaX = if (tabletControls != null) landscapeGeom.leftPaneX
        else landscapeGeom.lyricsCompactCoverX + landscapeGeom.lyricsCompactCoverSize + 12.dp
        lerp(normalMetaX, compactMetaX, p)
    } else {
        val compactTextX = m.smallX + m.small + 12.dp * PlayerPaddingScale
        val expandedTextX = when {
            coverThemeDockLayout != null -> dockMetaX
            m.squareCardFullscreen -> m.fullCard.left + 16.dp
            else -> m.portraitColX
        }
        expandedTextX + (compactTextX - expandedTextX) * p
    }
    val fullTextY = if (landscapeGeom != null) {
        val normalMetaY = if (coverThemeDockLayout != null) dockMetaY else landscapeGeom.controlStackTop
        val compactMetaY = if (tabletControls != null) {
            tabletControls.top - TabletPlayerControlGap - measuredTextHeight * .86f
        } else {
            landscapeGeom.lyricsCompactCoverY + (landscapeGeom.lyricsCompactCoverSize - measuredTextHeight * .86f) / 2
        }
        lerp(normalMetaY, compactMetaY, p)
    } else {
        val compactTextY = m.smallY + (m.small - measuredTextHeight * .78f) / 2
        val expandedTextY = if (coverThemeDockLayout != null) dockMetaY else m.titleY
        expandedTextY + (compactTextY - expandedTextY) * p
    }
    val fullTextWidth = if (landscapeGeom != null) {
        val cubeReserve = if (m.hasCubeOnTitleRow) m.buttonSize + m.cubeGap else 0.dp
        val normalMetaW = if (coverThemeDockLayout != null) {
            dockMetaW
        } else {
            (landscapeGeom.rightPaneWidth - 52.dp - cubeReserve).coerceAtLeast(24.dp)
        }
        val compactMetaW = if (tabletControls != null) landscapeGeom.leftPaneWidth else
            (landscapeGeom.leftPaneWidth - landscapeGeom.lyricsCompactCoverSize - 12.dp - 48.dp).coerceAtLeast(24.dp)
        lerp(normalMetaW, compactMetaW, p)
    } else {
        val compactTextX = m.smallX + m.small + 12.dp * PlayerPaddingScale
        val cubeReserve = if (m.hasCubeOnTitleRow) m.buttonSize + m.cubeGap else 0.dp
        val expandedTextWidth = when {
            coverThemeDockLayout != null -> dockMetaW
            m.squareCardFullscreen -> (m.fullCard.width - 84.dp - cubeReserve).coerceAtLeast(24.dp)
            immGeom != null -> (m.portraitColW - m.buttonSize - 8.dp - cubeReserve).coerceAtLeast(24.dp)
            else -> (m.portraitColW - cubeReserve).coerceAtLeast(24.dp)
        }
        expandedTextWidth + ((m.w - compactTextX - 68.dp).coerceAtLeast(24.dp) - expandedTextWidth) * p
    }
    val visualWidth = miniTextWidth + (fullTextWidth - miniTextWidth) * e
    val combinedScale = (textScale * metadataSize).coerceAtLeast(0.01f)
    return PlayerMetadataMorphGeometry(
        x = lerp(miniTextX, fullTextX, e),
        y = miniTextY + (fullTextY - miniTextY) * e,
        width = (visualWidth / combinedScale).coerceAtLeast(1.dp),
        scale = combinedScale,
    )
}

@Composable
private fun PlayerMetadataArtistLine(
    model: AuraViewModel,
    songArtist: String,
    overrideText: String?,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    static: Boolean,
    active: Boolean = true,
) {
    val lyricLines = remember(model.lyrics) { model.lyrics }
    // 静态 AOD 没有逐帧时钟，仍沿用轮询行；迷你歌词则由本地时间线判断换行，不再等 1s 的全局轮询。
    val fallbackText = when {
        overrideText != null -> overrideText.ifBlank { songArtist }
        static -> model.currentLyricLine.ifBlank { songArtist }
        else -> songArtist
    }
    MiniLyricLine(
        fallbackText = fallbackText,
        color = color,
        fontSize = fontSize,
        lineHeight = lineHeight,
        static = static,
        active = active,
        lyricLines = if (overrideText == null && !static) lyricLines else emptyList(),
        position = { model.position },
        positionSampledAt = { model.positionSampledAtUptime },
        // 只在真正播放时推进逐字游标；缓冲/焦点暂停时不再凭墙钟抢跑。
        playing = model.playing,
        speed = model.playbackSpeed,
    )
}

/**
 * 播放页歌名/歌手右侧的状态胶囊：只在“更多”里开启了倍速（非 1×）或定时关闭后才显示并常驻。
 * 倍速胶囊点击循环切换倍速；定时胶囊点击打开操作面板里的定时选项。
 * 倒计时/倍速都用 derivedStateOf 只暴露格式化后的短文案，100ms 轮询不会重组整块元数据层。
 */
@Composable
private fun PlayerPersistentStatusCapsules(
    model: AuraViewModel,
    backdrop: Backdrop,
    miuixBackdrop: MiuixBackdrop,
    enabled: Boolean,
    foreground: Color,
    onTimerClick: () -> Unit,
    togetherState: TogetherListenManager.CapsuleState = TogetherListenManager.CapsuleState.HIDDEN,
    onTogetherClick: (Rect?) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val speedActive by remember(model) { derivedStateOf { kotlin.math.abs(model.playbackSpeed - 1f) > .01f } }
    val timerActive by remember(model) { derivedStateOf { model.sleepRemaining > 0L || model.sleepTimerEnd != null } }
    val togetherActive = togetherState != TogetherListenManager.CapsuleState.HIDDEN
    if (!speedActive && !timerActive && !togetherActive) return
    val speedLabel by remember(model) { derivedStateOf { speedText(model.playbackSpeed) } }
    val albumShort = tr("sleep_timer_album_short", "专辑")
    val queueShort = tr("sleep_timer_queue_short", "列表")
    val trackShort = tr("sleep_timer_track_short", "本曲")
    val timerOff = tr("sleep_timer", "定时")
    val timerLabel by remember(model, albumShort, queueShort, trackShort, timerOff) {
        derivedStateOf {
            when (model.sleepTimerEnd) {
                SleepTimerEnd.ALBUM -> albumShort
                SleepTimerEnd.QUEUE -> queueShort
                SleepTimerEnd.TRACK -> trackShort
                null -> if (model.sleepRemaining > 0L) timerText(model.sleepRemaining) else timerOff
            }
        }
    }
    val shape = RoundedCornerShape(999.dp)
    val fallback = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = .92f)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (speedActive) {
            val speedInteraction = remember { MutableInteractionSource() }
            val speedPress = rememberPressBounce(speedInteraction, enabled)
            Box(
                Modifier
                    .pressBounce(speedPress)
                    .clip(shape)
                    .clickable(
                        interactionSource = speedInteraction,
                        indication = null,
                        enabled = enabled,
                    ) {
                        haptics.performAuraConfirm()
                        model.cyclePlaybackSpeed()
                    },
            ) {
                PlayerStatusCapsule(
                    text = speedLabel,
                    model = model,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                    foreground = foreground,
                    fallbackBackground = fallback,
                )
            }
        }
        if (timerActive) {
            val timerInteraction = remember { MutableInteractionSource() }
            val timerPress = rememberPressBounce(timerInteraction, enabled)
            Box(
                Modifier
                    .pressBounce(timerPress)
                    .clip(shape)
                    .clickable(
                        interactionSource = timerInteraction,
                        indication = null,
                        enabled = enabled,
                        onClick = {
                            haptics.performAuraConfirm()
                            onTimerClick()
                        },
                    ),
            ) {
                PlayerStatusCapsule(
                    text = timerLabel,
                    model = model,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                    foreground = foreground,
                    fallbackBackground = fallback,
                )
            }
        }
        if (togetherActive) {
            val togetherLabel = when (togetherState) {
                TogetherListenManager.CapsuleState.WAITING_ANSWER -> tr("together_capsule_waiting", "待应答")
                TogetherListenManager.CapsuleState.CONNECTING -> tr("together_capsule_connecting", "连接中")
                TogetherListenManager.CapsuleState.LISTENING -> tr("together_capsule_listening", "一起听")
                TogetherListenManager.CapsuleState.HIDDEN -> ""
            }
            val togetherInteraction = remember { MutableInteractionSource() }
            val togetherPress = rememberPressBounce(togetherInteraction, enabled)
            var togetherBounds by remember { mutableStateOf(Rect.Zero) }
            Box(
                Modifier
                    .onGloballyPositioned { togetherBounds = it.boundsInWindow() }
                    .pressBounce(togetherPress)
                    .clip(shape)
                    .clickable(
                        interactionSource = togetherInteraction,
                        indication = null,
                        enabled = enabled,
                        onClick = {
                            haptics.performAuraConfirm()
                            onTogetherClick(togetherBounds.takeIf { it.width > 1f && it.height > 1f })
                        },
                    ),
            ) {
                PlayerStatusCapsule(
                    text = togetherLabel,
                    model = model,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                    foreground = foreground,
                    fallbackBackground = fallback,
                )
            }
        }
    }
}

@Composable
private fun FullPlayerMetadataAndActionsLayer(
    m: FullPlayerMetrics,
    miniMetrics: PlayerMiniMetrics,
    model: AuraViewModel,
    song: btm.m.auraplayer.data.Song,
    appearance: NowPlayingConfig,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    menuTint: Color,
    miniColor: Color,
    mixVisual: btm.m.auraplayer.auramix.AuraMixVisualTransition?,
    spatialCoverRequested: Boolean,
    spatialCoverState: SpatialCoverResolveState,
    tiledChromeAlpha: Float,
    tiledWallDragging: Boolean,
    textHeight: Int,
    onTextHeightChange: (Int) -> Unit,
    queueBlend: Float,
    onToggleSpatialCover: () -> Unit,
    onMore: () -> Unit,
    onLyricMenuExpanded: (Boolean) -> Unit,
    statusCapsulesVisible: Boolean,
    videoFullscreen: Boolean = false,
    onToggleFullscreen: () -> Unit = {},
    togetherCapsuleState: () -> TogetherListenManager.CapsuleState = { TogetherListenManager.CapsuleState.HIDDEN },
    onTogetherCapsuleClick: (Rect?) -> Unit = {},
    backdrop: Backdrop,
) {
    val togetherState = togetherCapsuleState()
    val landscapeGeom = m.landscapeGeom
    val immGeom = m.immGeom
    val measuredTextHeight = with(m.density) { if (textHeight > 0) textHeight.toDp() else 50.sp.toDp() }
    val miniScale = miniMetrics.scale
    val miniHeight = miniMetrics.height
    val miniTextX = miniMetrics.textX
    val miniTextWidth = miniMetrics.textWidth
    val miniTextY = (miniHeight - measuredTextHeight * .7f * miniScale) / 2
    val coverThemeDockLayout = if (m.usesStageDock) {
        resolveCoverThemeDockLayout(
            isLandscape = landscapeGeom != null,
            dockCompact = m.coverflowMetrics?.dockCompact ?: m.tiledWallMetrics?.dockCompact ?: false,
            showCardContainer = false,
            glowProgress = appearance.glowProgress,
            hasExpressive = expressive != null,
            hasOneUi = oneUi != null,
            playing = model.playbackRequested,
        )
    } else {
        null
    }
    val dockMetaScale = coverThemeDockLayout?.let { it.titleSizeSp / 20f }
    val dockHorizontalMargin = m.coverflowMetrics?.dockHorizontalMargin ?: m.tiledWallMetrics?.dockHorizontalMargin ?: 0.dp
    val dockBottomPadding = m.coverflowMetrics?.dockBottomPadding ?: m.tiledWallMetrics?.dockBottomPadding ?: 0.dp
    val dockIncludeVolume = m.coverflowMetrics?.includeVolumeInDock ?: m.tiledWallMetrics?.includeVolumeInDock ?: false
    val dockMetaX = if (coverThemeDockLayout != null) {
        m.effectiveLeftInset + dockHorizontalMargin + coverThemeDockLayout.horizontalPad
    } else {
        0.dp
    }
    val dockMetaH = if (coverThemeDockLayout != null) measuredTextHeight * (dockMetaScale ?: 1f) else 0.dp
    val dockMetaY = if (coverThemeDockLayout != null) {
        val dockBottom = m.h - m.effectiveBottomInset - dockBottomPadding
        if (landscapeGeom != null) {
            val row2H = maxOf(dockMetaH, coverThemeDockLayout.transportHeight)
            dockBottom - coverThemeDockLayout.verticalPad - row2H + (row2H - dockMetaH) / 2f
        } else {
            val progressH = coverThemeDockLayout.sliderHeight + maxOf(coverThemeDockLayout.footerHeight, 24.dp)
            val volumeHAndGap = if (dockIncludeVolume) coverThemeDockLayout.itemGap + coverThemeDockLayout.volumeHeight else 0.dp
            dockBottom -
                coverThemeDockLayout.verticalPad -
                coverThemeDockLayout.actionHeight -
                coverThemeDockLayout.itemGap -
                volumeHAndGap -
                coverThemeDockLayout.transportHeight -
                coverThemeDockLayout.itemGap -
                progressH -
                coverThemeDockLayout.itemGap -
                dockMetaH
        }
    } else {
        0.dp
    }
    val dockMetaRowW = if (coverThemeDockLayout != null) {
        val dockInnerW = (m.w - m.effectiveLeftInset - m.effectiveRightInset - dockHorizontalMargin * 2 - coverThemeDockLayout.horizontalPad * 2)
            .coerceAtLeast(24.dp)
        if (landscapeGeom != null) {
            (dockInnerW - coverThemeDockLayout.transportWidth - coverThemeDockLayout.landscapeMetaRowGap).coerceAtLeast(24.dp)
        } else {
            dockInnerW
        }
    } else {
        0.dp
    }
    val dockMetaW = if (coverThemeDockLayout != null) {
        val cubeReserve = if (m.hasCubeOnTitleRow) m.buttonSize + m.cubeGap else 0.dp
        (dockMetaRowW - cubeReserve).coerceAtLeast(24.dp)
    } else {
        0.dp
    }
    val baseArtistColor = oneUi?.subText ?: expressive?.secondaryInk ?: m.secondaryInk
    val artistColor = if (m.lyricChromeBlend > 0f) lerp(baseArtistColor, m.lyricSubInk, m.lyricChromeBlend) else baseArtistColor
    val mixProgress = mixVisual?.progress?.coerceIn(0f, 1f)
    val mixFromAlpha = mixProgress?.let { (1f - it).coerceIn(0f, 1f) } ?: 0f
    val mixToAlpha = mixProgress?.coerceIn(0f, 1f) ?: 0f
    val aodStatic = LocalStaticAod.current
    val metaInteractive by remember(m, tiledWallDragging, landscapeGeom) {
        derivedStateOf {
            val e = m.e
            val p = m.p
            val sharedMetaVis = if (m.usesStageDock) m.coverflowSharedVis else 1f
            val landscapeMetaChrome = (if (landscapeGeom != null) 1f - e * p * (1f - m.controlsVisibility) else 1f) * sharedMetaVis
            !m.shareActive && !tiledWallDragging && landscapeMetaChrome > 0.1f &&
                (!m.usesStageDock || m.coverflowSharedVis > 0.5f)
        }
    }
    val showMiniArtist by remember(m) { derivedStateOf { m.e < .985f } }
    val actionsVisible by remember(m) { derivedStateOf { m.alpha > 0f } }
    val cubeVisible by remember(m, aodStatic) {
        derivedStateOf {
            val cubeModeVis = (1f - (m.p / 0.72f).coerceIn(0f, 1f))
            val cubeRevealVis = if (m.usesStageDock) m.stageRevealAlpha else 1f
            !aodStatic && m.hasCubeOnTitleRow && cubeModeVis * cubeRevealVis > 0.001f
        }
    }
    val moreVisible by remember(m, aodStatic, landscapeGeom) {
        derivedStateOf {
            val moreVis = if (landscapeGeom != null) 1f - m.p * (1f - m.controlsVisibility) else 1f
            !aodStatic && moreVis > 0.001f
        }
    }
    val singVisible by remember(m, aodStatic, queueBlend) {
        derivedStateOf { !aodStatic && m.alpha > 0f && m.p > 0f && queueBlend < .01f && m.controlsVisibility > .001f }
    }
    fun morphGeometry() = resolvePlayerMetadataMorphGeometry(
        m = m,
        miniTextX = miniTextX,
        miniTextY = miniTextY,
        miniTextWidth = miniTextWidth,
        measuredTextHeight = measuredTextHeight,
        miniScale = miniScale,
        landscapeGeom = landscapeGeom,
        coverThemeDockLayout = coverThemeDockLayout,
        dockMetaX = dockMetaX,
        dockMetaY = dockMetaY,
        dockMetaW = dockMetaW,
        dockMetaRowW = dockMetaRowW,
    )
    val trackFade = remember { Animatable(1f) }
    val trackShift = remember { Animatable(0f) }
    // 倍速/定时/一起听胶囊常驻在元数据行右侧；按实际激活数量预留视觉宽度（不压缩迷你态标题）。
    val activeStatusCapsuleCount by remember(model, togetherState) {
        derivedStateOf {
            val speedActive = kotlin.math.abs(model.playbackSpeed - 1f) > .01f
            val timerActive = model.sleepRemaining > 0L || model.sleepTimerEnd != null
            val togetherActive = togetherState != TogetherListenManager.CapsuleState.HIDDEN
            (if (speedActive) 1 else 0) + (if (timerActive) 1 else 0) + (if (togetherActive) 1 else 0)
        }
    }
    val statusCapsuleReserve = when (activeStatusCapsuleCount) {
        3 -> 196.dp
        2 -> 128.dp
        1 -> 72.dp
        else -> 0.dp
    }
    // 迷你态/过渡前段 alpha 还没上来、或所有胶囊都未开启时不组合 Alive 玻璃胶囊。
    val statusCapsulesRevealed by remember(m, statusCapsulesVisible, activeStatusCapsuleCount) {
        derivedStateOf { activeStatusCapsuleCount > 0 && statusCapsulesVisible && m.alpha > 0.02f }
    }
    val trackMotionStatic = aodStatic || LocalReduceMotion.current || AuraMotion.reduced
    LaunchedEffect(song.key, trackMotionStatic) {
        if (mixVisual == null && !trackMotionStatic) {
            trackFade.snapTo(0f)
            trackShift.snapTo(10f)
            // 与封面、背景、歌词共用 TrackChangeMs，标题不再比封面晚半拍。
            launch { trackShift.animateTo(0f, AuraMotion.scaledTween(AuraMotion.TrackChangeMs)) }
            trackFade.animateTo(1f, AuraMotion.scaledTween(AuraMotion.TrackChangeMs))
        } else {
            trackFade.snapTo(1f)
            trackShift.snapTo(0f)
        }
    }
    Box(
        Modifier
            .offset {
                val geometry = morphGeometry()
                IntOffset(geometry.x.roundToPx(), geometry.y.roundToPx())
            }
            .layout { measurable, constraints ->
                val geometry = morphGeometry()
                // 文字列按 1/scale 反推未缩放宽度；宽屏平板竖屏迷你态下该值可能大于父约束（例如 800dp 屏
                // 反推 851dp）。必须按父约束限幅，避免测量尺寸越界后影响放置/裁切（旧实现 Modifier.width 会自动限幅）。
                val targetWidth = geometry.width.roundToPx()
                    .coerceAtLeast(1)
                    .coerceAtMost(constraints.maxWidth.coerceAtLeast(1))
                val placeable = measurable.measure(
                    Constraints(
                        minWidth = targetWidth,
                        maxWidth = targetWidth,
                        minHeight = 0,
                        maxHeight = Constraints.Infinity,
                    ),
                )
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
            .graphicsLayer {
                val e = m.e
                val p = m.p
                val sharedMetaVis = if (m.usesStageDock) m.coverflowSharedVis else 1f
                val landscapeMetaChrome = (if (landscapeGeom != null) 1f - e * p * (1f - m.controlsVisibility) else 1f) * sharedMetaVis
                translationX = m.miniShift
                this.alpha = m.miniAlpha * m.shareChromeAlpha * landscapeMetaChrome * tiledChromeAlpha
                setPlayerLayerBlur(m.shareChromeBlur)
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .onSizeChanged { onTextHeightChange(it.height) }
                .graphicsLayer {
                    val scale = morphGeometry().scale
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = scale
                    scaleY = scale
                    translationY = if (mixVisual == null && !aodStatic) trackShift.value.dp.toPx() else 0f
                    this.alpha = m.miniAlpha * if (aodStatic) 1f else if (mixVisual == null) trackFade.value else mixFromAlpha
                },
        ) {
            // 标题/歌手文字列：封面页展开到位后按胶囊实际视觉宽度收窄，避免长歌名被常驻胶囊压住；
            // 迷你态不预留空间（按 m.alpha 渐入），保持迷你播放器标题宽度不变。
            Column(
                Modifier
                    .fillMaxWidth()
                    .layout { measurable, constraints ->
                        val geometry = morphGeometry()
                        val reveal = if (statusCapsulesVisible) m.alpha.coerceIn(0f, 1f) else 0f
                        val scale = geometry.scale.coerceAtLeast(0.01f)
                        val reservePx = (statusCapsuleReserve.toPx() * reveal / scale).roundToInt()
                            .coerceIn(0, (constraints.maxWidth - 1).coerceAtLeast(0))
                        val contentWidth = (constraints.maxWidth - reservePx).coerceAtLeast(1)
                        val placeable = measurable.measure(
                            Constraints(
                                minWidth = contentWidth,
                                maxWidth = contentWidth,
                                minHeight = 0,
                                maxHeight = Constraints.Infinity,
                            ),
                        )
                        layout(constraints.maxWidth, placeable.height) { placeable.place(0, 0) }
                    },
            ) {
                Box(Modifier.fillMaxWidth()) {
                    Text(
                        mixVisual?.fromTitle ?: song.title,
                        color = miniColor,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        mixVisual?.fromTitle ?: song.title,
                        color = m.lyricInk,
                        fontSize = 20.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.graphicsLayer { alpha = m.e.coerceIn(0f, 1f) },
                    )
                }
                Box(Modifier.fillMaxWidth()) {
                    if (showMiniArtist) {
                        Box(
                            Modifier.graphicsLayer {
                                alpha = (1f - m.e * 2f).coerceIn(0f, 1f)
                            },
                        ) {
                            PlayerMetadataArtistLine(
                                model = model,
                                songArtist = song.artist,
                                overrideText = mixVisual?.fromArtist,
                                color = miniColor.copy(alpha = .8f),
                                fontSize = 16.sp,
                                lineHeight = 21.sp,
                                static = aodStatic,
                                // 展开/换页导致迷你歌词不可见时停掉逐帧卡拉 OK 游标。
                                active = m.e < 0.02f && !aodStatic,
                            )
                        }
                    }
                    if (appearance.coverArtistLyrics) {
                        // 封面模式歌手行显示歌词：复用迷你播放器的换行过渡与逐字高亮，
                        // 只在封面页完全展开且未进入歌词页时驱动逐字时钟。
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer { alpha = ((m.e - .5f) * 2f).coerceIn(0f, 1f) },
                        ) {
                            PlayerMetadataArtistLine(
                                model = model,
                                songArtist = song.artist,
                                overrideText = null,
                                color = artistColor,
                                fontSize = 16.sp,
                                lineHeight = 21.sp,
                                static = aodStatic,
                                active = !aodStatic && m.e > 0.98f && m.p < 0.02f && mixVisual == null,
                            )
                        }
                    } else {
                        Text(
                            song.artist,
                            color = artistColor,
                            fontSize = 16.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.graphicsLayer {
                                alpha = ((m.e - .5f) * 2f).coerceIn(0f, 1f)
                            },
                        )
                    }
                }
                if (mixVisual != null) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .wrapContentHeight()
                            .graphicsLayer {
                                val scale = morphGeometry().scale
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = scale
                                scaleY = scale
                                this.alpha = m.miniAlpha * mixToAlpha
                            },
                    ) {
                        Text(
                            mixVisual.toTitle,
                            color = m.lyricInk,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            mixVisual.toArtist,
                            color = artistColor,
                            fontSize = 16.sp,
                            lineHeight = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
        // 点击层放在胶囊下方：点歌名歌手仍然触发原来的展开/更多操作，点胶囊由胶囊自己消费。
        Box(
            Modifier
                .matchParentSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = metaInteractive,
                    onClick = m.sharedClick,
                ),
        )
        // 只在封面页存在：切到歌词页/列表页时整块移除，不残留在 compact 元数据旁。
        if (statusCapsulesRevealed) {
            // 与歌名歌手共用同一套缩放/位移，胶囊落在元数据列右端并在两行文字之间垂直居中。
            Box(
                Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val scale = morphGeometry().scale
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = scale
                        scaleY = scale
                        alpha = m.alpha
                    },
            ) {
                PlayerPersistentStatusCapsules(
                    model = model,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                    enabled = metaInteractive,
                    foreground = m.lyricInk,
                    onTimerClick = onMore,
                    togetherState = togetherState,
                    onTogetherClick = onTogetherCapsuleClick,
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
            }
        }
    }

    if (actionsVisible) {
        val compactX = m.w - (if (m.compactWindow) m.normalMargin + m.buttonSize else 68.dp)
        val compactY = m.smallY + (m.small - m.buttonSize) / 2
        fun moreButtonPosition(): DpOffset {
            val p = m.p
            val tabletControls = landscapeGeom?.tabletControls
            val tabletActionCenterX = if (landscapeGeom != null && tabletControls != null) {
                landscapeGeom.leftPaneX + landscapeGeom.leftPaneWidth - 8.dp - m.buttonSize / 2
            } else {
                null
            }
            val tabletActionTop = landscapeGeom?.usableTop?.plus(2.dp) ?: 0.dp
            val moreX: Dp
            val moreY: Dp
            if (landscapeGeom != null) {
                val normalMoreX = if (m.coverflowActive) {
                    m.w - m.effectiveRightInset - 20.dp - m.buttonSize
                } else {
                    landscapeGeom.rightPaneX + landscapeGeom.rightPaneWidth - m.buttonSize
                }
                val compactMoreX = tabletActionCenterX?.minus(m.buttonSize / 2)
                    ?: (landscapeGeom.leftPaneX + landscapeGeom.leftPaneWidth - m.buttonSize)
                val normalMoreY = if (m.coverflowActive) {
                    m.coverThemeHeaderTop
                } else {
                    landscapeGeom.controlStackTop + (measuredTextHeight - m.buttonSize) / 2
                }
                val compactMoreY = if (tabletControls != null) tabletActionTop
                else landscapeGeom.lyricsCompactCoverY + (landscapeGeom.lyricsCompactCoverSize - m.buttonSize) / 2
                moreX = lerp(normalMoreX, compactMoreX, p)
                moreY = lerp(normalMoreY, compactMoreY, p)
            } else {
                val useRightCornerAnchor = m.squareCardFullscreen || m.compactWindow || m.coverSize < m.w * .66f
                val bigX = if (m.coverflowActive) {
                    m.w - m.effectiveRightInset - 20.dp - m.buttonSize
                } else if (m.squareCardFullscreen) {
                    m.fullCard.left + m.fullCard.width - 16.dp - m.buttonSize
                } else if (immGeom != null) {
                    m.portraitColX + m.portraitColW - m.buttonSize
                } else if (useRightCornerAnchor) {
                    maxOf(m.w / 2 + 52.dp, m.w - m.normalMargin - m.buttonSize).coerceAtMost(m.w - m.buttonSize - 6.dp)
                } else {
                    m.coverX + m.coverSize - m.buttonSize
                }
                val bigY = if (m.coverflowActive) {
                    m.coverThemeHeaderTop
                } else if (m.squareCardFullscreen || immGeom != null) {
                    m.titleY + (measuredTextHeight - m.buttonSize) / 2
                } else {
                    m.effectiveStatus + (if (m.compactWindow) 2.dp else 8.dp)
                }
                moreX = bigX + (compactX - bigX) * p
                moreY = bigY + (compactY - bigY) * p
            }
            return DpOffset(moreX, moreY)
        }
        if (cubeVisible) {
            val cubeX: Dp
            val cubeY: Dp
            if (coverThemeDockLayout != null) {
                cubeX = dockMetaX + dockMetaRowW - m.buttonSize
                cubeY = dockMetaY + (dockMetaH - m.buttonSize) / 2f
            } else if (landscapeGeom != null) {
                cubeX = landscapeGeom.rightPaneX + landscapeGeom.rightPaneWidth - m.buttonSize * 2 - m.cubeGap
                cubeY = landscapeGeom.controlStackTop + (measuredTextHeight - m.buttonSize) / 2
            } else if (m.squareCardFullscreen) {
                cubeX = m.fullCard.left + m.fullCard.width - 16.dp - m.buttonSize * 2 - m.cubeGap
                cubeY = m.titleY + (measuredTextHeight - m.buttonSize) / 2
            } else if (immGeom != null) {
                cubeX = m.portraitColX + m.portraitColW - m.buttonSize * 2 - m.cubeGap
                cubeY = m.titleY + (measuredTextHeight - m.buttonSize) / 2
            } else {
                cubeX = m.portraitColX + m.portraitColW - m.buttonSize
                cubeY = m.titleY + (measuredTextHeight - m.buttonSize) / 2
            }
            val cubeGenerating = spatialCoverState is SpatialCoverResolveState.Generating
            PlayerSpatialCubeButton(
                active = spatialCoverRequested,
                generating = cubeGenerating,
                expressive = expressive,
                oneUi = oneUi,
                miuixBackdrop = miuixBackdrop,
                menuTint = menuTint,
                inkColor = m.activeInk,
                enabled = metaInteractive && cubeVisible,
                onClick = onToggleSpatialCover,
                modifier = Modifier
                    .offset(cubeX, cubeY)
                    .size(m.buttonSize)
                    .graphicsLayer {
                        val cubeModeVis = (1f - (m.p / 0.72f).coerceIn(0f, 1f))
                        val cubeRevealVis = if (m.usesStageDock) m.stageRevealAlpha else 1f
                        val cubeCombinedVis = cubeModeVis * cubeRevealVis
                        val visScale = cubeCombinedVis * tiledChromeAlpha
                        this.alpha = m.alpha * m.shareChromeAlpha * visScale
                        scaleX = 0.84f + 0.16f * visScale
                        scaleY = scaleX
                        setPlayerLayerBlur(m.shareChromeBlur)
                    },
            )
        }
        // 16:9 样式专属：全屏胶囊放在歌名上方、水平居中，使用与倍速/定时胶囊同款固定玻璃材质。
        val showBilibiliFullscreenCapsule = song.isBilibili && m.bilibiliCoverTheme && statusCapsulesVisible && !videoFullscreen &&
            m.p < .01f && m.e > .82f && m.alpha > .05f && !m.shareActive
        if (showBilibiliFullscreenCapsule) {
            val geom = morphGeometry()
            val capsuleHeight = 34.dp
            val topY = (geom.y - 10.dp - capsuleHeight).coerceAtLeast(m.effectiveStatus + 4.dp)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(capsuleHeight)
                    .offset { IntOffset(0, topY.roundToPx()) }
                    .graphicsLayer { alpha = m.miniAlpha * m.alpha * m.shareChromeAlpha },
                contentAlignment = Alignment.TopCenter,
            ) {
                PlayerFullscreenCapsule(
                    model = model,
                    foreground = miniColor,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                    onClick = onToggleFullscreen,
                )
            }
        }
        if (moreVisible) {
            PlayerMoreActionButton(
                expressive = expressive,
                oneUi = oneUi,
                miuixBackdrop = miuixBackdrop,
                menuTint = menuTint,
                enabled = metaInteractive && moreVisible,
                onMore = onMore,
                modifier = Modifier
                    .offset {
                        val pos = moreButtonPosition()
                        IntOffset(pos.x.roundToPx(), pos.y.roundToPx())
                    }
                    .size(m.buttonSize)
                    .graphicsLayer {
                        val moreVis = if (landscapeGeom != null) 1f - m.p * (1f - m.controlsVisibility) else 1f
                        this.alpha = m.alpha * m.shareChromeAlpha * moreVis * tiledChromeAlpha
                        scaleX = 1f - .08f * m.p
                        scaleY = scaleX
                        setPlayerLayerBlur(m.shareChromeBlur)
                    },
            )
        }
    }

    if (singVisible) {
        val lowerMenuAnchorX = if (landscapeGeom != null) {
            landscapeGeom.rightPaneX
        } else if (m.squareCardFullscreen) {
            m.margin
        } else {
            m.coverX
        }
        val lowerMenuAnchorY = if (landscapeGeom != null) {
            landscapeGeom.usableBottom - 46.dp
        } else {
            m.seekY - 50.dp
        }
        val menuMaxTop = if (landscapeGeom != null) landscapeGeom.usableTop else m.effectiveStatus + 8.dp
        if (!appearance.singAndTranslationInMoreSheet) {
            // Restore the lyric options puck above the seek bar: translation / pronunciation /
            // translation source (and lyric size when it is not hosted by the overflow sheet).
            LyricOptionsMenu(
                model = model,
                backdrop = miuixBackdrop,
                monetTint = menuTint,
                anchorX = lowerMenuAnchorX,
                anchorY = lowerMenuAnchorY,
                screenWidth = m.w,
                topInset = menuMaxTop,
                showLyricSize = !appearance.lyricSizeInMoreSheet,
                onExpandedChange = onLyricMenuExpanded,
                modifier = Modifier.graphicsLayer {
                    this.alpha = m.alpha * m.p * m.controlsVisibility * m.shareChromeAlpha
                    setPlayerLayerBlur(m.shareChromeBlur)
                },
            )
        }
        if (!appearance.vocalSepInMoreSheet) {
            val singAnchorX = if (landscapeGeom != null) {
                landscapeGeom.rightPaneX + landscapeGeom.rightPaneWidth - 44.dp
            } else {
                m.w - m.margin - 44.dp
            }
            VocalSeparationControl(
                backdrop = miuixBackdrop,
                monetTint = menuTint,
                anchorX = singAnchorX,
                anchorY = lowerMenuAnchorY,
                topInset = menuMaxTop,
                navigationStyle = model.settings.value.navigation,
                modifier = Modifier
                    .graphicsLayer {
                        this.alpha = m.alpha * m.p * m.controlsVisibility * m.shareChromeAlpha
                        setPlayerLayerBlur(m.shareChromeBlur)
                    },
            )
        }
    }
}

@Composable
private fun PlayerProgressSliderHost(
    model: AuraViewModel,
    songKey: String,
    appearance: NowPlayingConfig,
    coverPalette: CorePalettes,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    active: Boolean,
    queueOpen: Boolean,
    controlsVisibility: Float,
    duration: Long,
    scrub: Float?,
    sliderMod: Modifier,
    onScrub: (Float) -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
) {
    // 高频 position 只在这个小叶子组合里读取，进度区其余部分与底部信息不再随 100ms 轮询重组。
    val position = model.position
    val value = scrub ?: if (duration > 0) position.toFloat() / duration else 0f
    // 缓冲段比例：只在进度条叶子组合里读，缓冲位置仅在数值变化时才写入状态，不额外增加重组。
    val bufferedFraction = if (appearance.showBufferedProgress && duration > 0) (model.bufferedPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val playing = model.playing && scrub == null
    val surfaceStyle = LocalPlayerSurfaceStyle.current
    val aodStatic = LocalStaticAod.current
    val sliderMotionStatic = aodStatic || LocalReduceMotion.current || AuraMotion.reduced
    val sliderTrackBlend = remember { Animatable(1f) }
    var sliderBlendKey by remember { mutableStateOf(songKey) }
    LaunchedEffect(songKey) {
        if (sliderBlendKey == songKey) return@LaunchedEffect
        sliderBlendKey = songKey
        if (sliderMotionStatic) {
            sliderTrackBlend.snapTo(1f)
        } else {
            sliderTrackBlend.snapTo(0f)
            sliderTrackBlend.animateTo(1f, AuraMotion.scaledTween(AuraMotion.TrackChangeMs))
        }
    }
    val alignedSliderMod = sliderMod.graphicsLayer {
        val p = sliderTrackBlend.value
        alpha = p
        translationY = (1f - p) * 6.dp.toPx()
    }
    // 切歌时重建滑块及其手势状态，避免旧歌的 dragging/dragFraction 残留到新歌。
    key(songKey) {
        when {
            // 封面模拟 AOD：固定平面进度条，取消 HYPER/ONE 炫光、波纹与发光拖尾。
            aodStatic -> PillSlider(
                value = value,
                label = tr("playback_progress", "播放进度"),
                modifier = alignedSliderMod,
                onChange = onScrub,
                onFinished = onFinish,
                onCancelled = onCancel,
                enabled = duration > 0 && !queueOpen,
                inkColor = surfaceStyle.activeInk,
                staticOnly = true,
                buffered = bufferedFraction,
            )
            appearance.glowProgress != GlowProgressStyle.OFF -> {
                val isLightGlowSurface = (expressive?.dark == false) || (oneUi?.dark == false) ||
                    (!surfaceStyle.isDark && expressive == null && oneUi == null)
                val glowAccent = oneUi?.accentDeep
                    ?: expressive?.primary
                    ?: surfaceStyle.glowAccent
                    ?: vibrantCoverGlowColor(coverPalette, isLightSurface = isLightGlowSurface)
                val glowTrack = when {
                    oneUi != null -> oneUi.track.copy(alpha = if (oneUi.dark) .75f else .85f)
                    expressive != null -> expressive.surfaceContainerHighest.copy(alpha = if (expressive.dark) .55f else .85f)
                    else -> surfaceStyle.activeInk.copy(alpha = if (isLightGlowSurface) .18f else .28f)
                }
                GlowProgressSlider(
                    style = appearance.glowProgress,
                    value = value,
                    playing = playing,
                    label = tr("playback_progress", "播放进度"),
                    accentColor = glowAccent,
                    trackColor = glowTrack,
                    isLightSurface = isLightGlowSurface,
                    waveform = model.app.effects.outputWaveform,
                    active = active && !queueOpen && controlsVisibility > .01f,
                    modifier = alignedSliderMod,
                    onChange = onScrub,
                    onFinished = onFinish,
                    onCancelled = onCancel,
                    enabled = duration > 0 && !queueOpen,
                    buffered = bufferedFraction,
                )
            }
            expressive != null -> MaterialWavyProgressSlider(
                value = value,
                playing = playing,
                label = tr("playback_progress", "播放进度"),
                activeColor = expressive.primary,
                trackColor = expressive.surfaceContainerHighest.copy(alpha = if (expressive.dark) .55f else .85f),
                modifier = alignedSliderMod,
                onChange = onScrub,
                onFinished = onFinish,
                onCancelled = onCancel,
                enabled = duration > 0 && !queueOpen,
                buffered = bufferedFraction,
            )
            oneUi != null -> OneUiPlayerProgressSlider(
                value = value,
                label = tr("playback_progress", "播放进度"),
                colors = oneUi,
                modifier = alignedSliderMod,
                onChange = onScrub,
                onFinished = onFinish,
                onCancelled = onCancel,
                enabled = duration > 0 && !queueOpen,
                buffered = bufferedFraction,
            )
            else -> PillSlider(
                value = value,
                label = tr("playback_progress", "播放进度"),
                modifier = alignedSliderMod,
                onChange = onScrub,
                onFinished = onFinish,
                onCancelled = onCancel,
                enabled = duration > 0 && !queueOpen,
                inkColor = surfaceStyle.activeInk,
                buffered = bufferedFraction,
            )
        }
    }
}

/** 私人 FM 等预览玻璃卡复用播放器同一套进度条皮肤，并支持直接点按/拖动 seek。 */
@Composable
internal fun PlayerProgressBarPreview(
    model: AuraViewModel,
    songKey: String,
    artwork: String,
    appearance: NowPlayingConfig,
    active: Boolean,
    durationHintMs: Long,
    modifier: Modifier = Modifier,
) {
    val position = if (active) model.position else 0L
    val bufferedPosition = if (active) model.bufferedPosition else 0L
    val duration = if (active) {
        model.duration.takeIf { it > 0L } ?: durationHintMs
    } else 0L
    val playing = active && model.playing
    var scrub by remember(songKey) { mutableStateOf<Float?>(null) }
    val value = scrub ?: if (duration > 0L) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    val buffered = if (appearance.showBufferedProgress && duration > 0L) {
        (bufferedPosition.toFloat() / duration).coerceIn(0f, 1f)
    } else 0f
    val finish: () -> Unit = {
        val target = scrub
        if (target != null && duration > 0L) {
            model.seekTo((target * duration).toLong())
        }
        scrub = null
    }
    val cancel: () -> Unit = { scrub = null }
    val surfaceDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val effectiveDark = appearance.resolveDarkTheme(surfaceDark)
    val colorStyle = LocalAuraColorStyle.current
    val coverSeed = rememberPlayerArtworkColorSeed(artwork, useOklab = colorStyle.isOklab)
    val coverPalette = remember(coverSeed) { monetCorePalettes(coverSeed) }
    val expressiveColors = rememberPlayerExpressiveColors(coverSeed, effectiveDark, colorStyle.isOklab, colorStyle.palette)
    val oneUiColors = rememberPlayerOneUiColors(coverSeed, effectiveDark, colorStyle.isOklab, colorStyle.palette)
    val expressive = if (appearance.theme == PlayerTheme.MATERIAL) expressiveColors else null
    val oneUi = if (appearance.theme == PlayerTheme.ONE) oneUiColors else null
    val surfaceStyle = PlayerSurfaceStyle(
        isDark = effectiveDark,
        activeInk = expressive?.activeInk ?: oneUi?.text
            ?: if (effectiveDark) Color.White else Color(0xFF1B1B1B),
        secondaryInk = expressive?.secondaryInk ?: oneUi?.subText
            ?: (if (effectiveDark) Color.White else Color(0xFF444444)).copy(alpha = .88f),
    )
    val aodStatic = LocalStaticAod.current
    CompositionLocalProvider(LocalPlayerSurfaceStyle provides surfaceStyle) {
        key(songKey) {
            when {
                aodStatic -> PillSlider(
                    value = value,
                    label = tr("playback_progress", "播放进度"),
                    modifier = modifier,
                    onChange = { scrub = it },
                    onFinished = finish,
                    onCancelled = cancel,
                    enabled = duration > 0L,
                    inkColor = surfaceStyle.activeInk,
                    staticOnly = true,
                    buffered = buffered,
                )
                appearance.glowProgress != GlowProgressStyle.OFF -> {
                    val isLightGlowSurface = (expressive?.dark == false) || (oneUi?.dark == false) ||
                        (!surfaceStyle.isDark && expressive == null && oneUi == null)
                    val glowAccent = oneUi?.accentDeep
                        ?: expressive?.primary
                        ?: surfaceStyle.glowAccent
                        ?: vibrantCoverGlowColor(coverPalette, isLightSurface = isLightGlowSurface)
                    val glowTrack = when {
                        oneUi != null -> oneUi.track.copy(alpha = if (oneUi.dark) .75f else .85f)
                        expressive != null -> expressive.surfaceContainerHighest.copy(alpha = if (expressive.dark) .55f else .85f)
                        else -> surfaceStyle.activeInk.copy(alpha = if (isLightGlowSurface) .18f else .28f)
                    }
                    GlowProgressSlider(
                        style = appearance.glowProgress,
                        value = value,
                        playing = playing,
                        label = tr("playback_progress", "播放进度"),
                        accentColor = glowAccent,
                        trackColor = glowTrack,
                        isLightSurface = isLightGlowSurface,
                        waveform = model.app.effects.outputWaveform,
                        active = active && duration > 0L,
                        modifier = modifier,
                        onChange = { scrub = it },
                        onFinished = finish,
                        onCancelled = cancel,
                        enabled = duration > 0L,
                        buffered = buffered,
                    )
                }
                expressive != null -> MaterialWavyProgressSlider(
                    value = value,
                    playing = playing,
                    label = tr("playback_progress", "播放进度"),
                    activeColor = expressive.primary,
                    trackColor = expressive.surfaceContainerHighest.copy(alpha = if (expressive.dark) .55f else .85f),
                    modifier = modifier,
                    onChange = { scrub = it },
                    onFinished = finish,
                    onCancelled = cancel,
                    enabled = duration > 0L,
                    buffered = buffered,
                )
                oneUi != null -> OneUiPlayerProgressSlider(
                    value = value,
                    label = tr("playback_progress", "播放进度"),
                    colors = oneUi,
                    modifier = modifier,
                    onChange = { scrub = it },
                    onFinished = finish,
                    onCancelled = cancel,
                    enabled = duration > 0L,
                    buffered = buffered,
                )
                else -> PillSlider(
                    value = value,
                    label = tr("playback_progress", "播放进度"),
                    modifier = modifier,
                    onChange = { scrub = it },
                    onFinished = finish,
                    onCancelled = cancel,
                    enabled = duration > 0L,
                    inkColor = surfaceStyle.activeInk,
                    buffered = buffered,
                )
            }
        }
    }
}

@Composable
private fun PlayerProgressStartTimeText(
    model: AuraViewModel,
    duration: Long,
    scrub: Float?,
    color: Color,
    style: androidx.compose.ui.text.TextStyle,
    modifier: Modifier = Modifier,
) {
    // 时间文本 1Hz 更新：snapshotFlow 在协程里观察 position，只在秒数变化时写入状态。
    val liveSecond by produceState(initialValue = model.position / 1000L, model) {
        snapshotFlow { model.position / 1000L }.distinctUntilChanged().collect { value = it }
    }
    val displayMs = scrub?.let { (it * duration).toLong() } ?: (liveSecond * 1000L)
    Text(
        timeText(displayMs),
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        style = style,
        modifier = modifier,
    )
}

@Composable
internal fun PlayerProgressSection(
    model: AuraViewModel,
    song: btm.m.auraplayer.data.Song,
    appearance: NowPlayingConfig,
    coverPalette: CorePalettes,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    backdrop: Backdrop,
    active: Boolean,
    queueOpen: Boolean,
    controlsVisibility: Float,
    sliderHeight: Dp,
    footerHeight: Dp,
    horizontalInset: Dp,
    onQualityMenuExpanded: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var scrub by remember(song.key) { mutableStateOf<Float?>(null) }
    val duration = model.duration
    val finish: () -> Unit = {
        val targetFraction = scrub
        val total = model.duration
        if (targetFraction != null && total > 0) {
            model.seekTo((targetFraction * total).toLong())
        }
        scrub = null
    }
    val cancel: () -> Unit = { scrub = null }
    val sliderMod = Modifier
        .padding(horizontal = horizontalInset)
        .fillMaxWidth()
        .height(sliderHeight)
        .then(if (queueOpen) Modifier.clearAndSetSemantics {} else Modifier)
    Column(modifier) {
        val surfaceStyle = LocalPlayerSurfaceStyle.current
        PlayerProgressSliderHost(
            model = model,
            songKey = song.key,
            appearance = appearance,
            coverPalette = coverPalette,
            expressive = expressive,
            oneUi = oneUi,
            active = active,
            queueOpen = queueOpen,
            controlsVisibility = controlsVisibility,
            duration = duration,
            scrub = scrub,
            sliderMod = sliderMod,
            onScrub = { scrub = it },
            onFinish = finish,
            onCancel = cancel,
        )
        Box(
            Modifier
                .padding(horizontal = horizontalInset)
                .fillMaxWidth()
                .heightIn(min = maxOf(footerHeight, 24.dp)),
        ) {
            val timeColor = expressive?.timeInk ?: oneUi?.subText ?: surfaceStyle.secondaryInk
            val timeStyle = if (expressive != null || oneUi != null) {
                androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
            } else {
                androidx.compose.ui.text.TextStyle.Default
            }
            PlayerProgressStartTimeText(
                model = model,
                duration = duration,
                scrub = scrub,
                color = timeColor,
                style = timeStyle,
                modifier = Modifier.align(Alignment.CenterStart),
            )
            Text(
                timeText(duration),
                color = timeColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = timeStyle,
                modifier = Modifier.align(Alignment.CenterEnd),
            )
            val actualQuality = model.streamInfo?.level?.let { level -> StreamQuality.entries.firstOrNull { it.level == level } }
            val usbStatus by model.app.effects.usbStatus.collectAsStateWithLifecycle()
            val usbExclusivePrefix = if (usbStatus is UsbExclusiveStatus.Active) "${tr("player_usb_exclusive_badge", "USB 独占")} · " else ""
            if (appearance.showAudioInfo && song.cloud) {
                // Quality is display-only now. The old dropdown both refreshed
                // and changed the stream; keep the badge but remove the trigger.
                val badgeShape = RoundedCornerShape(if (expressive != null || oneUi != null) 50.dp else 8.dp)
                val badgeBg = when {
                    expressive != null -> expressive.tertiaryContainer
                    oneUi != null -> oneUi.cardAlt
                    else -> null
                }
                val badgeFg = when {
                    expressive != null -> expressive.onTertiaryContainer
                    oneUi != null -> oneUi.accentDeep
                    else -> timeColor
                }
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .clip(badgeShape)
                        .then(if (badgeBg != null) Modifier.background(badgeBg) else Modifier)
                        .padding(horizontal = if (badgeBg != null) 11.dp else 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        usbExclusivePrefix + qualityName(actualQuality ?: model.quality, song.isQq, song.isKugou),
                        color = badgeFg,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            } else if (appearance.showAudioInfo) {
                Text(
                    usbExclusivePrefix + localAudioText(model),
                    color = timeColor,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.align(Alignment.Center).padding(horizontal = 45.dp),
                )
            }
        }
    }
}

@Composable
private fun PlayerTransportSection(
    model: AuraViewModel,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    scale: Float,
    rowHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(rowHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        val readOnly = model.togetherGuestReadOnly
        if (expressive != null) {
            if (!readOnly) {
                MaterialExpressiveTransportButton(
                    icon = R.drawable.ic_player_previous,
                    label = tr("previous_track", "上一首"),
                    containerColor = expressive.secondaryContainer,
                    contentColor = expressive.onSecondaryContainer,
                    width = 60.dp * scale,
                    height = 64.dp * scale,
                    iconSize = 36.dp * scale * PlayerIconScale,
                    onClick = model::previous,
                )
            }
            MaterialExpressivePlayPauseButton(
                playing = model.playbackRequested,
                label = if (model.playbackRequested) tr("pause", "暂停") else tr("play", "播放"),
                colors = expressive,
                touchHeight = 76.dp * scale,
                pausedWidth = 86.dp * scale,
                playingWidth = 108.dp * scale,
                iconSize = 44.dp * scale * PlayerIconScale,
                onClick = model::togglePlayback,
            )
            if (!readOnly) {
                MaterialExpressiveTransportButton(
                    icon = R.drawable.ic_player_next,
                    label = tr("next_track", "下一首"),
                    containerColor = expressive.secondaryContainer,
                    contentColor = expressive.onSecondaryContainer,
                    width = 60.dp * scale,
                    height = 64.dp * scale,
                    iconSize = 36.dp * scale * PlayerIconScale,
                    onClick = model::next,
                )
            }
        } else if (oneUi != null) {
            if (!readOnly) {
                OneUiPlayerTransportButton(
                    icon = R.drawable.ic_player_previous,
                    label = tr("previous_track", "上一首"),
                    colors = oneUi,
                    touchSize = 60.dp * scale,
                    iconSize = 34.dp * scale * PlayerIconScale,
                    onClick = model::previous,
                )
            }
            OneUiPlayerPlayPauseButton(
                playing = model.playbackRequested,
                label = if (model.playbackRequested) tr("pause", "暂停") else tr("play", "播放"),
                colors = oneUi,
                touchSize = 76.dp * scale,
                iconSize = 44.dp * scale * PlayerIconScale,
                onClick = model::togglePlayback,
            )
            if (!readOnly) {
                OneUiPlayerTransportButton(
                    icon = R.drawable.ic_player_next,
                    label = tr("next_track", "下一首"),
                    colors = oneUi,
                    touchSize = 60.dp * scale,
                    iconSize = 34.dp * scale * PlayerIconScale,
                    onClick = model::next,
                )
            }
        } else {
            val ink = LocalPlayerSurfaceStyle.current.activeInk
            if (!readOnly) {
                PlayerButton(R.drawable.ic_player_previous, tr("previous_track", "上一首"), ink, 48.dp * scale, 76.dp * scale, model::previous)
            }
            PlayerButton(
                if (model.playbackRequested) R.drawable.ic_player_pause else R.drawable.ic_player_play,
                if (model.playbackRequested) tr("pause", "暂停") else tr("play", "播放"),
                ink,
                60.dp * .88f * scale,
                96.dp * scale,
                model::togglePlayback,
            )
            if (!readOnly) {
                PlayerButton(R.drawable.ic_player_next, tr("next_track", "下一首"), ink, 48.dp * scale, 76.dp * scale, model::next)
            }
        }
    }
}

@Composable
internal fun PlayerVolumeSection(
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    height: Dp,
    modifier: Modifier = Modifier,
) {
    val volModifier = Modifier.then(modifier).fillMaxWidth().height(height)
    when {
        expressive != null -> MaterialExpressiveVolumeSlider(colors = expressive, modifier = volModifier)
        oneUi != null -> OneUiPlayerVolumeSlider(colors = oneUi, modifier = volModifier)
        else -> VolumeControl(volModifier)
    }
}

@Composable
private fun PlayerBottomActionsSection(
    model: AuraViewModel,
    song: btm.m.auraplayer.data.Song,
    lyricsOpen: Boolean,
    queueOpen: Boolean,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    rowHeight: Dp,
    bottomTouch: Dp,
    bottomIcon: Dp,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(rowHeight),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val modeIcon = when (model.playbackMode) {
            1 -> R.drawable.ic_player_shuffle
            2 -> R.drawable.ic_player_repeat_one
            btm.m.auraplayer.HEARTBEAT_PLAYBACK_MODE -> R.drawable.ic_player_heartbeat
            btm.m.auraplayer.ROAMING_PLAYBACK_MODE -> R.drawable.ic_player_roaming
            else -> R.drawable.ic_player_repeat
        }
        val modeDescription = when (model.playbackMode) {
            1 -> tr("shuffle_mode", "随机播放")
            2 -> tr("repeat_one_mode", "单曲循环")
            btm.m.auraplayer.HEARTBEAT_PLAYBACK_MODE -> tr("heartbeat_mode", "心动模式")
            btm.m.auraplayer.ROAMING_PLAYBACK_MODE -> tr("roaming_mode", "漫游模式")
            else -> tr("repeat_all_mode", "列表循环")
        }
        val revision = model.history.revision
        val favorite = model.isFavorite(song)
        val favoriteScale by rememberFavoriteBounce(favorite)
        val favoriteBounceModifier = Modifier.graphicsLayer {
            scaleX = favoriteScale
            scaleY = favoriteScale
        }
        // 触感统一由按钮自身的按压光晕（playerHyperPress）触发，这里不再重复发一次。
        val toggleFavoriteWithFeedback: () -> Unit = {
            model.toggleFavorite(song)
        }
        if (expressive != null) {
            Box(Modifier.semantics { selected = lyricsOpen }) {
                MaterialExpressiveBottomButton(
                    if (lyricsOpen) R.drawable.ic_player_lyrics_on else R.drawable.ic_player_lyrics,
                    tr("lyrics", "歌词"), lyricsOpen, expressive, bottomTouch, bottomIcon * PlayerIconScale, onClick = onLyrics,
                )
            }
            MaterialExpressiveBottomButton(
                modeIcon, modeDescription, false, expressive, bottomTouch, bottomIcon * PlayerIconScale, onClick = model::cyclePlaybackMode,
            )
            Box(favoriteBounceModifier) {
                MaterialExpressiveBottomButton(
                    if (favorite) R.drawable.ic_player_favorite_on else R.drawable.ic_player_favorite,
                    if (favorite) tr("unfavorite", "取消收藏") else tr("favorite", "收藏"),
                    favorite, expressive, bottomTouch, bottomIcon * PlayerIconScale, useTertiary = true,
                ) { toggleFavoriteWithFeedback() }
            }
            Box(Modifier.semantics { selected = queueOpen }) {
                MaterialExpressiveBottomButton(
                    if (queueOpen) R.drawable.ic_player_queue_on else R.drawable.ic_player_queue,
                    tr("play_queue", "播放队列"), queueOpen, expressive, bottomTouch, bottomIcon * PlayerIconScale, onClick = onQueue,
                )
            }
        } else if (oneUi != null) {
            Box(Modifier.semantics { selected = lyricsOpen }) {
                OneUiPlayerBottomButton(
                    if (lyricsOpen) R.drawable.ic_player_lyrics_on else R.drawable.ic_player_lyrics,
                    tr("lyrics", "歌词"), lyricsOpen, oneUi, bottomTouch, bottomIcon * PlayerIconScale, onClick = onLyrics,
                )
            }
            OneUiPlayerBottomButton(
                modeIcon, modeDescription, false, oneUi, bottomTouch, bottomIcon * PlayerIconScale, onClick = model::cyclePlaybackMode,
            )
            Box(favoriteBounceModifier) {
                OneUiPlayerBottomButton(
                    if (favorite) R.drawable.ic_player_favorite_on else R.drawable.ic_player_favorite,
                    if (favorite) tr("unfavorite", "取消收藏") else tr("favorite", "收藏"),
                    favorite, oneUi, bottomTouch, bottomIcon * PlayerIconScale,
                ) { toggleFavoriteWithFeedback() }
            }
            Box(Modifier.semantics { selected = queueOpen }) {
                OneUiPlayerBottomButton(
                    if (queueOpen) R.drawable.ic_player_queue_on else R.drawable.ic_player_queue,
                    tr("play_queue", "播放队列"), queueOpen, oneUi, bottomTouch, bottomIcon * PlayerIconScale, onClick = onQueue,
                )
            }
        } else {
            val ink = LocalPlayerSurfaceStyle.current.activeInk.copy(alpha = .9f)
            Box(Modifier.size(bottomTouch).semantics { selected = lyricsOpen }) {
                PlayerButton(if (lyricsOpen) R.drawable.ic_player_lyrics_on else R.drawable.ic_player_lyrics, tr("lyrics", "歌词"), ink, bottomIcon, bottomTouch, onLyrics)
            }
            PlayerButton(modeIcon, modeDescription, ink, bottomIcon, bottomTouch, model::cyclePlaybackMode)
            Box(favoriteBounceModifier) {
                PlayerButton(
                    if (favorite) R.drawable.ic_player_favorite_on else R.drawable.ic_player_favorite,
                    if (favorite) tr("unfavorite", "取消收藏") else tr("favorite", "收藏"),
                    ink,
                    bottomIcon,
                    bottomTouch,
                    toggleFavoriteWithFeedback,
                )
            }
            Box(Modifier.semantics { selected = queueOpen }) {
                PlayerButton(if (queueOpen) R.drawable.ic_player_queue_on else R.drawable.ic_player_queue, tr("play_queue", "播放队列"), ink, bottomIcon, bottomTouch, onQueue)
            }
        }
    }
}

@Composable
private fun PlayerMoreActionButton(
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    menuTint: Color,
    enabled: Boolean,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            expressive != null -> MaterialExpressiveMoreButton(
                label = tr("more", "更多"),
                colors = expressive,
                buttonSize = CoverThemeHeaderVisualSize,
                iconSize = 24.dp * PlayerIconScale * .92f,
                enabled = enabled,
                onClick = onMore,
            )
            oneUi != null -> OneUiPlayerMoreButton(
                label = tr("more", "更多"),
                colors = oneUi,
                buttonSize = CoverThemeHeaderVisualSize,
                iconSize = 24.dp * PlayerIconScale * .92f,
                enabled = enabled,
                onClick = onMore,
            )
            else -> {
                val ink = LocalPlayerSurfaceStyle.current.activeInk
                val interactionSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(CoverThemeHeaderVisualSize)
                        .playerHyperPress(interactionSource, ink)
                        .clip(CircleShape)
                        .clickable(
                            enabled = enabled,
                            interactionSource = interactionSource,
                            indication = null,
                            role = Role.Button,
                            onClick = onMore,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        AuraMoreHorizontalIcon,
                        tr("more", "更多"),
                        Modifier.size(24.dp * PlayerIconScale * .92f),
                        colorFilter = ColorFilter.tint(ink),
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerSpatialCubeButton(
    active: Boolean,
    generating: Boolean,
    expressive: PlayerExpressiveColors?,
    oneUi: PlayerOneUiColors?,
    miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    menuTint: Color,
    inkColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val iconAlpha by animateFloatAsState(
        targetValue = when {
            generating -> 0.52f
            active -> 1f
            else -> 0.56f
        },
        animationSpec = AuraMotion.scaledTween(220),
        label = "spatialCubeIconAlpha",
    )
    val isDarkSurface = LocalPlayerSurfaceStyle.current.isDark
    val bgTint = when {
        expressive != null && active -> expressive.primaryContainer
        expressive != null -> expressive.surfaceContainerHigh
        oneUi != null && active -> oneUi.chip
        oneUi != null -> oneUi.cardAlt
        active -> inkColor.copy(alpha = if (isDarkSurface) 0.24f else 0.14f)
        else -> menuTint
    }
    val tintColor = when {
        expressive != null && active -> expressive.onPrimaryContainer
        expressive != null -> inkColor
        oneUi != null && active -> oneUi.onChip
        oneUi != null -> inkColor
        else -> inkColor
    }.copy(alpha = iconAlpha)
    val interactionSource = remember { MutableInteractionSource() }
    val pressScale = rememberPressBounce(interactionSource, enabled)
    rememberPressHaptic(interactionSource, enabled)
    Box(
        modifier.pressBounce(pressScale).clickable(
            enabled = enabled,
            interactionSource = interactionSource,
            indication = null,
            role = Role.Button,
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(46.dp * .85f * .92f)
                .then(
                    if (expressive != null || oneUi != null) {
                        Modifier.clip(CircleShape).background(bgTint)
                    } else {
                        Modifier.playerMenuMaterial(miuixBackdrop, bgTint, 50.dp).clip(CircleShape)
                    },
                )
                .indication(interactionSource, LocalIndication.current),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(R.drawable.ic_player_cube),
                tr("player_spatial_cover", "空间封面效果"),
                Modifier.size(21.dp * PlayerIconScale),
                colorFilter = ColorFilter.tint(tintColor),
            )
        }
    }
}

internal fun shouldUseImmersiveCover(
    immersiveCoverSetting: Boolean,
    appleMusicAnimatedCoverEnabled: Boolean,
    appleMusicAnimatedCoverAvailable: Boolean,
    fullscreen: Boolean,
    @Suppress("UNUSED_PARAMETER") hasLandscapeGeometry: Boolean = false,
): Boolean =
    (immersiveCoverSetting || (appleMusicAnimatedCoverEnabled && appleMusicAnimatedCoverAvailable)) &&
        !fullscreen

internal fun shouldShowSpatialCoverButton(
    spatialCoverEnabled: Boolean,
    appleMusicAnimatedCoverEnabled: Boolean,
    motionVideoPath: String?,
): Boolean = spatialCoverEnabled && !(appleMusicAnimatedCoverEnabled && !motionVideoPath.isNullOrBlank())

internal fun immersiveCoverBottomCornerRadius(
    miniCorner: Dp,
    lyricsCorner: Dp,
    expansion: Float,
    lyricsProgress: Float,
): Dp = lerp(
    miniCorner,
    lerp(0.dp, lyricsCorner, lyricsProgress.coerceIn(0f, 1f)),
    expansion.coerceIn(0f, 1f),
)

private fun coverSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal fun computeMotionCoverOverlayAlpha(
    expansion: Float,
    lyricsProgress: Float,
    mixActive: Boolean,
    spatialActive: Boolean,
): Float {
    if (mixActive || spatialActive) return 0f
    val expandFade = coverSmoothstep(0.14f, 0.56f, expansion)
    val lyricsFade = 1f - coverSmoothstep(0.08f, 0.52f, lyricsProgress)
    return (expandFade * lyricsFade).coerceIn(0f, 1f)
}

@Composable
internal fun Cover(uri: String, modifier: Modifier, radius: Dp, bottomRadius: Dp = radius,
                  topEndRadius: Dp = radius, bottomEndRadius: Dp = bottomRadius,
                  coverShapeOverride: Shape? = null,
                  coverShapeProvider: (() -> Shape)? = null,
                  onClick: (() -> Unit)? = null,
                  onLongClick: (() -> Unit)? = null,
                  animation: CoverAnimation = CoverAnimation.DEFAULT, animate: Boolean = false, transitionKey: String = uri,
                  vinylSpin: Boolean = false, spinActive: Boolean = false,
                  slideDistancePx: Float? = null,
                  mixVisual: btm.m.auraplayer.auramix.AuraMixVisualTransition? = null,
                  placeholderTint: Color = Color.White.copy(alpha = .3f),
                  showPlaceholderBackground: Boolean = true,
                  spatialState: SpatialCoverResolveState = SpatialCoverResolveState.Idle,
                  spatialActive: Boolean = false,
                  spatialTilt: Offset = Offset.Zero,
                  spatialTiltProvider: (() -> Offset)? = null,
                  immersiveFeather: Float = 0f,
                  immersiveHorizontal: Boolean = false,
                  motionVideoPath: String? = null,
                  motionVideoUrl: String? = null,
                  motionPositionProvider: (() -> Long)? = null,
                  motionPlaying: Boolean = animate,
                  motionOverlayAlpha: Float = 1f,
                  overlay: (@Composable BoxScope.() -> Unit)? = null,
                  decodeSize: Int = 1600) {
    val progress = mixVisual?.progress?.coerceIn(0f, 1f)
    val reduceMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val isGenerating = spatialActive && spatialState is SpatialCoverResolveState.Generating && mixVisual == null
    val generatingProgress = (spatialState as? SpatialCoverResolveState.Generating)?.progress ?: 0f
    val spatialAssets = (spatialState as? SpatialCoverResolveState.Ready)?.assets
    val coverBlurDp by animateFloatAsState(
        targetValue = if (isGenerating) 22f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = if (isGenerating) 380 else 440, easing = FastOutSlowInEasing),
        label = "spatialCoverComputeBlur",
    )
    val progressOverlayAlpha by animateFloatAsState(
        targetValue = if (isGenerating) 1f else 0f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "spatialProgressOverlayAlpha",
    )
    val animatedGenProgress by animateFloatAsState(
        targetValue = generatingProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "spatialGenProgressBar",
    )
    val showSpatial by animateFloatAsState(
        targetValue = if (spatialActive && spatialAssets != null && mixVisual == null) 1f else 0f,
        animationSpec = AuraMotion.scaledTween(320, easing = FastOutSlowInEasing),
        label = "spatialCoverCrossfade",
    )
    // 黑胶是圆形唱片，不需要矩形封面的羽化玻璃背板/底部模糊层，否则圆形外会露出圆角矩形。
    val feather = if (vinylSpin) 0f else immersiveFeather.coerceIn(0f, 1f)
    // 只有需要羽化底部实时玻璃时才创建/挂载 backdrop，普通封面不额外多一层玻璃采样。
    val coverBackdrop = if (feather > 0.001f && LocalAdvancedMaterialEnabled.current) {
        rememberMiuixBackdrop { drawContent() }
    } else {
        null
    }
    val featherMask = if (feather > 0.001f) {
        Modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                // 13 段 smoothstep 羽化，比原先 5 个硬切点更接近连续透明过渡。
                val stops = smoothstepMaskStops(
                    start = 1f - 0.42f * feather,
                    end = 1f,
                    startAlpha = 1f,
                    endAlpha = 1f - feather,
                )
                drawRect(
                    brush = if (immersiveHorizontal) {
                        Brush.horizontalGradient(*stops)
                    } else {
                        Brush.verticalGradient(*stops)
                    },
                    blendMode = BlendMode.DstIn,
                )
            }
    } else {
        Modifier
    }
    val coverShape: Shape = coverShapeOverride ?: RoundedCornerShape(
        topStart = radius,
        topEnd = topEndRadius,
        bottomStart = bottomRadius,
        bottomEnd = bottomEndRadius,
    )
    val resolvedCoverShape: () -> Shape = { coverShapeProvider?.invoke() ?: coverShape }
    val artShape: Shape = if (vinylSpin) CircleShape else coverShape
    val resolvedArtShape: () -> Shape = { if (vinylSpin) CircleShape else resolvedCoverShape() }
    val placeholderColor = if (showPlaceholderBackground) Color.White.copy(alpha = .12f * (1f - feather)) else Color.Transparent
    val adaptIrregular = LocalAdaptIrregularCovers.current && feather <= 0.001f && !immersiveHorizontal && !vinylSpin && uri.isNotBlank()
    val cachedRatio = rememberCoverAspectRatio(uri, enabled = adaptIrregular)
    var measuredRatio by remember(uri, adaptIrregular) { mutableStateOf<Float?>(null) }
    val coverAspectRatio = measuredRatio ?: cachedRatio
    var spinAngle by remember { mutableFloatStateOf(0f) }
    var spinLastAt by remember { mutableLongStateOf(0L) }
    LaunchedEffect(spinActive) { if (!spinActive) spinLastAt = 0L }
    PlayerFrameEffect(enabled = vinylSpin && spinActive, fps = PLAYER_FRAME_30_FPS) { now ->
        val last = spinLastAt
        spinLastAt = now
        if (last != 0L) {
            val dt = ((now - last) / 1000f).coerceAtMost(.05f)
            spinAngle = (spinAngle + dt * 20f) % 360f
        }
    }
    Box(
        modifier,
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .then(if (adaptIrregular) Modifier.fitCoverAspectRatio(coverAspectRatio) else Modifier.fillMaxSize())
                .then(
                    if (onClick == null) Modifier
                    else Modifier.playerSurfaceClick(onClick, if (vinylSpin) CircleShape else coverShape, onLongClick),
                )
                .then(featherMask),
            contentAlignment = Alignment.Center,
        ) {
        if (mixVisual == null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (coverBlurDp > 0.01f) {
                            Modifier.playerDynamicClip(resolvedCoverShape).graphicsLayer {
                                val blurPx = coverBlurDp * density
                                if (blurPx > 0.01f) {
                                    shape = coverShape
                                    clip = true
                                    renderEffect = if (reduceMotion) null else sharedBlurEffect(blurPx)
                                } else {
                                    renderEffect = null
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                val advancedMaterial = btm.m.auraplayer.ui.LocalAdvancedMaterialEnabled.current
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(if (feather > 0.001f && advancedMaterial && coverBackdrop != null) Modifier.miuixLayerBackdrop(coverBackdrop) else Modifier),
                ) {
                    if (vinylSpin) {
                        val spinNow = spinAngle
                        // 黑胶唱片：旋转的沟槽盘面 + 固定高光层 + 旋转的中央封面标签 + 静止中心轴孔。
                        // 高光不随盘面旋转，接近真实黑胶在固定光源下的反光效果。
                        Box(
                            Modifier
                                .fillMaxSize()
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(
                                Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { rotationZ = spinNow },
                            ) {
                                val r = min(size.width, size.height) / 2f
                                val c = Offset(size.width / 2f, size.height / 2f)
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFF29292C),
                                            Color(0xFF161618),
                                            Color(0xFF0B0B0D),
                                            Color(0xFF030304),
                                        ),
                                        center = Offset(size.width * 0.42f, size.height * 0.36f),
                                        radius = r * 1.25f,
                                    ),
                                    radius = r,
                                    center = c,
                                )
                                // 外圈倒角与亮边。
                                drawCircle(
                                    color = Color(0xFF2D2D31),
                                    radius = r * 0.986f,
                                    center = c,
                                    style = Stroke(width = (r * 0.028f).coerceAtLeast(1f)),
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.13f),
                                    radius = r * 0.966f,
                                    center = c,
                                    style = Stroke(width = (r * 0.006f).coerceAtLeast(1f)),
                                )
                                // 细密同心沟槽：亮暗交替，让唱片质感更接近实体黑胶。
                                val grooveStart = 0.61f
                                val grooveEnd = 0.956f
                                val grooveCount = 28
                                for (i in 0 until grooveCount) {
                                    val fraction = grooveStart + (grooveEnd - grooveStart) * i / (grooveCount - 1)
                                    val alpha = when {
                                        i % 7 == 0 -> 0.075f
                                        i % 2 == 0 -> 0.040f
                                        else -> 0.022f
                                    }
                                    drawCircle(
                                        color = Color.White.copy(alpha = alpha),
                                        radius = r * fraction,
                                        center = c,
                                        style = Stroke(width = (r * 0.0036f).coerceAtLeast(1f)),
                                    )
                                }
                                // 音轨分隔环。
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.10f),
                                    radius = r * 0.878f,
                                    center = c,
                                    style = Stroke(width = (r * 0.0052f).coerceAtLeast(1f)),
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.08f),
                                    radius = r * 0.742f,
                                    center = c,
                                    style = Stroke(width = (r * 0.0044f).coerceAtLeast(1f)),
                                )
                                // 两道很淡的弧形划痕，旋转时提供微弱的运动参照。
                                drawArc(
                                    color = Color.White.copy(alpha = 0.10f),
                                    startAngle = 202f,
                                    sweepAngle = 42f,
                                    useCenter = false,
                                    topLeft = Offset(c.x - r * 0.84f, c.y - r * 0.84f),
                                    size = Size(r * 1.68f, r * 1.68f),
                                    style = Stroke(width = (r * 0.004f).coerceAtLeast(1f), cap = StrokeCap.Round),
                                )
                                drawArc(
                                    color = Color.White.copy(alpha = 0.06f),
                                    startAngle = 24f,
                                    sweepAngle = 26f,
                                    useCenter = false,
                                    topLeft = Offset(c.x - r * 0.905f, c.y - r * 0.905f),
                                    size = Size(r * 1.81f, r * 1.81f),
                                    style = Stroke(width = (r * 0.003f).coerceAtLeast(1f), cap = StrokeCap.Round),
                                )
                            }
                            // 静止高光与边缘环：固定光源反射，不随唱片转动。
                            Canvas(Modifier.fillMaxSize()) {
                                val r = min(size.width, size.height) / 2f
                                val c = Offset(size.width / 2f, size.height / 2f)
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        0f to Color.Transparent,
                                        0.055f to Color.White.copy(alpha = 0.145f),
                                        0.135f to Color.White.copy(alpha = 0.035f),
                                        0.21f to Color.Transparent,
                                        0.50f to Color.Transparent,
                                        0.555f to Color.White.copy(alpha = 0.10f),
                                        0.635f to Color.White.copy(alpha = 0.022f),
                                        0.71f to Color.Transparent,
                                        1f to Color.Transparent,
                                        center = c,
                                    ),
                                    radius = r,
                                    center = c,
                                )
                                // 标签外圈凹槽和暗边。
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.68f),
                                    radius = r * 0.585f,
                                    center = c,
                                    style = Stroke(width = (r * 0.022f).coerceAtLeast(1f)),
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.10f),
                                    radius = r * 0.558f,
                                    center = c,
                                    style = Stroke(width = (r * 0.007f).coerceAtLeast(1f)),
                                )
                                // 封面标签内侧细环，让圆形封面更像唱片贴标。
                                drawCircle(
                                    color = Color.Black.copy(alpha = 0.24f),
                                    radius = r * 0.30f,
                                    center = c,
                                    style = Stroke(width = (r * 0.008f).coerceAtLeast(1f)),
                                )
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.08f),
                                    radius = r * 0.992f,
                                    center = c,
                                    style = Stroke(width = (r * 0.012f).coerceAtLeast(1f)),
                                )
                            }
                            // 中央圆形专辑封面作为唱片标签（随唱片一起旋转）。
                            if (uri.isNotBlank()) {
                                Box(
                                    Modifier
                                        .fillMaxSize(.54f)
                                        .graphicsLayer { rotationZ = spinNow }
                                        .clip(CircleShape),
                                ) {
                                    AnimatedPlayerArtwork(
                                        artwork = uri,
                                        transitionKey = transitionKey,
                                        animation = animation,
                                        enabled = animate,
                                        shape = CircleShape,
                                        placeholderBackgroundColor = placeholderColor,
                                        slideDistancePx = null,
                                        onAspectRatioResolved = null,
                                        decodeSize = decodeSize,
                                    )
                                }
                            } else if (showPlaceholderBackground) {
                                Box(
                                    Modifier
                                        .fillMaxSize(.54f)
                                        .graphicsLayer { rotationZ = spinNow }
                                        .clip(CircleShape)
                                        .background(placeholderColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(painterResource(R.drawable.ic_player_queue), null, Modifier.fillMaxSize(.3f * PlayerIconScale), colorFilter = ColorFilter.tint(placeholderTint))
                                }
                            }
                            // 中心轴孔：深色孔洞 + 一圈金属垫片高光。
                            Box(
                                Modifier
                                    .fillMaxSize(.075f)
                                    .clip(CircleShape)
                                    .background(Color(0xFF1B1B1D)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxSize(.46f)
                                        .clip(CircleShape)
                                        .background(Color(0xFF040405)),
                                )
                            }
                        }
                    } else {
                        Box(Modifier.fillMaxSize()) {
                            if (uri.isNotBlank()) {
                                AnimatedPlayerArtwork(
                                    artwork = uri,
                                    transitionKey = transitionKey,
                                    animation = animation,
                                    enabled = animate,
                                    shape = artShape,
                                    shapeProvider = resolvedArtShape,
                                    placeholderBackgroundColor = placeholderColor,
                                    slideDistancePx = slideDistancePx,
                                    onAspectRatioResolved = if (adaptIrregular) ({ measuredRatio = it }) else null,
                                    decodeSize = decodeSize,
                                )
                            } else if (showPlaceholderBackground) {
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .playerDynamicClip(resolvedArtShape)
                                        .background(placeholderColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Image(painterResource(R.drawable.ic_player_queue), null, Modifier.fillMaxSize(.3f * PlayerIconScale), colorFilter = ColorFilter.tint(placeholderTint))
                                }
                            }
                            if (!motionVideoPath.isNullOrBlank() || !motionVideoUrl.isNullOrBlank()) {
                                AnimatedMotionCoverVideo(
                                    videoPath = motionVideoPath.orEmpty(),
                                    remoteUrl = motionVideoUrl,
                                    positionProvider = if (!motionVideoUrl.isNullOrBlank()) motionPositionProvider else null,
                                    playing = motionPlaying && !(spatialActive && spatialAssets != null),
                                    visibleAlpha = motionOverlayAlpha,
                                    modifier = Modifier.fillMaxSize().playerDynamicClip(resolvedArtShape),
                                )
                            }
                        }
                    }
                    if (spatialAssets != null && showSpatial > 0.001f) {
                        Box(Modifier.fillMaxSize().playerDynamicClip(resolvedArtShape).graphicsLayer { this.alpha = showSpatial }) {
                            SpatialCoverRenderer(
                                assets = spatialAssets,
                                tiltProvider = spatialTiltProvider ?: { spatialTilt },
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
                if (feather > 0.01f && advancedMaterial && coverBackdrop != null) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .playerDynamicClip(resolvedCoverShape)
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .progressiveTextureBlur(
                                backdrop = coverBackdrop,
                                shape = RectangleShape,
                                blurRadius = 3.8f * feather,
                                gradient = if (immersiveHorizontal) ProgressiveBlur.Right else ProgressiveBlur.Bottom,
                            ).drawWithContent {
                                drawContent()
                                val blurStops = smoothstepMaskStops(
                                    start = .54f,
                                    end = 1f,
                                    startAlpha = 0f,
                                    endAlpha = feather,
                                )
                                drawRect(
                                    if (immersiveHorizontal) Brush.horizontalGradient(*blurStops) else Brush.verticalGradient(*blurStops),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    )
                }
            }
            if (progressOverlayAlpha > 0.01f) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .playerDynamicClip(resolvedCoverShape)
                        .background(Color.Black.copy(alpha = 0.36f * progressOverlayAlpha))
                        .graphicsLayer { this.alpha = progressOverlayAlpha },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            tr("spatial_generating_label", "正在计算空间效果"),
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                        Text(
                            "${(animatedGenProgress * 100f).roundToInt().coerceIn(0, 100)}%",
                            color = Color.White.copy(alpha = 0.9f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Box(
                            Modifier
                                .width(120.dp)
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(Color.White.copy(alpha = 0.28f)),
                        ) {
                            Box(
                                Modifier
                                    .fillMaxWidth(animatedGenProgress.coerceIn(0.04f, 1f))
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White),
                            )
                        }
                    }
                }
            }
        } else {
            val fromAlpha = 1f - progress!!
            val toAlpha = progress
            val context = LocalContext.current
            val fromReq = remember(mixVisual.fromArtwork, context) {
                if (mixVisual.fromArtwork.isNotBlank()) ImageRequest.Builder(context).data(mixVisual.fromArtwork.kugouArtworkAt(1024)).size(1600).precision(Precision.INEXACT).build() else null
            }
            val toReq = remember(mixVisual.toArtwork, context) {
                if (mixVisual.toArtwork.isNotBlank()) ImageRequest.Builder(context).data(mixVisual.toArtwork.kugouArtworkAt(1024)).size(1600).precision(Precision.INEXACT).build() else null
            }
            Box(
                Modifier.fillMaxSize().playerDynamicClip(resolvedCoverShape).graphicsLayer {
                    alpha = fromAlpha
                    setCachedBlur(progress * 14f * density, resolvedCoverShape())
                },
            ) {
                if (fromReq != null) AsyncImage(fromReq, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else if (uri.isNotBlank()) AnimatedPlayerArtwork(uri, transitionKey, animation, animate, shape = coverShape, shapeProvider = resolvedCoverShape, placeholderBackgroundColor = placeholderColor, decodeSize = decodeSize)
            }
            Box(
                Modifier.fillMaxSize().playerDynamicClip(resolvedCoverShape).graphicsLayer {
                    alpha = toAlpha
                    setCachedBlur((1f - progress) * 14f * density, resolvedCoverShape())
                },
            ) {
                if (toReq != null) AsyncImage(toReq, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        }
        overlay?.invoke(this)
    }
}

private tailrec fun android.content.Context.findMainActivityOrNull(): MainActivity? = when (this) {
    is MainActivity -> this
    is android.content.ContextWrapper -> baseContext.findMainActivityOrNull()
    else -> null
}

@Composable
private fun PlayerFullscreenCapsule(
    model: AuraViewModel,
    foreground: Color,
    backdrop: Backdrop,
    miuixBackdrop: top.yukonga.miuix.kmp.blur.Backdrop,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .then(
                statusCapsuleMaterial(
                    navigationStyle = model.settings.value.navigation,
                    shape = shape,
                    fallbackBackground = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = .92f),
                    dark = dark,
                    aliveMaterial = true,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                ),
            )
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_player_fullscreen),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(foreground),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = tr("fullscreen", "全屏"),
            color = foreground,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun CoverFullscreenButton(fullscreen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = .44f))
            .border(0.8.dp, Color.White.copy(alpha = .28f), CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val s = size.minDimension
            val stroke = s * .105f
            val color = Color.White
            val inset = if (fullscreen) s * .30f else s * .10f
            val len = s * .24f
            // 四角括号：普通态向外展开，全屏态向内收拢。
            drawLine(color, Offset(inset, inset + len), Offset(inset, inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(inset, inset), Offset(inset + len, inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(s - inset, inset + len), Offset(s - inset, inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(s - inset, inset), Offset(s - inset - len, inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(inset, s - inset - len), Offset(inset, s - inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(inset, s - inset), Offset(inset + len, s - inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(s - inset, s - inset - len), Offset(s - inset, s - inset), stroke, StrokeCap.Round)
            drawLine(color, Offset(s - inset, s - inset), Offset(s - inset - len, s - inset), stroke, StrokeCap.Round)
        }
    }
}

private data class QueueDisplayItem(
    val id: String,
    val originalIndex: Int,
    val song: btm.m.auraplayer.data.Song,
)

private fun buildQueueDisplayItems(songs: List<btm.m.auraplayer.data.Song>): List<QueueDisplayItem> {
    val counts = HashMap<String, Int>(songs.size)
    return songs.mapIndexed { index, song ->
        val occurrence = counts.getOrDefault(song.key, 0)
        counts[song.key] = occurrence + 1
        QueueDisplayItem(
            id = "${song.key}#$occurrence",
            originalIndex = index,
            song = song,
        )
    }
}

private fun swapQueueDisplayItems(
    items: List<QueueDisplayItem>,
    firstId: String,
    secondId: String,
): List<QueueDisplayItem> {
    val mutable = items.toMutableList()
    val a = mutable.indexOfFirst { it.id == firstId }
    val b = mutable.indexOfFirst { it.id == secondId }
    if (a < 0 || b < 0 || a == b) return items
    val tmp = mutable[a]
    mutable[a] = mutable[b]
    mutable[b] = tmp
    return mutable
}

@Composable
private fun QueueSwipeRow(
    song: btm.m.auraplayer.data.Song,
    current: Boolean,
    index: Int,
    model: AuraViewModel,
    dragging: Boolean,
    backdrop: Backdrop?,
    rowModifier: Modifier = Modifier,
    reorderHandle: (Modifier) -> Modifier,
    expressive: PlayerExpressiveColors? = null,
    oneUi: PlayerOneUiColors? = null,
    readOnly: Boolean = false,
    addedBy: String = "",
) {
    val surfaceStyle = LocalPlayerSurfaceStyle.current
    val ink = expressive?.activeInk ?: oneUi?.text ?: surfaceStyle.activeInk
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    val rowShape = RoundedCornerShape(14.dp)
    val rowHighlight = when {
        expressive != null && dragging -> expressive.surfaceContainerHighest.copy(alpha = if (backdrop != null && advancedMaterial) .48f else .85f)
        expressive != null && current -> expressive.secondaryContainer.copy(alpha = if (backdrop != null && advancedMaterial) .55f else .85f)
        oneUi != null && dragging -> oneUi.cardAlt.copy(alpha = if (backdrop != null && advancedMaterial) .52f else 1f)
        oneUi != null && current -> oneUi.chip.copy(alpha = if (backdrop != null && advancedMaterial) .56f else 1f)
        dragging -> if (surfaceStyle.isDark) Color.White.copy(alpha = if (backdrop != null && advancedMaterial) .12f else .22f)
            else Color.White.copy(alpha = if (backdrop != null && advancedMaterial) .36f else .56f)
        current -> if (surfaceStyle.isDark) Color.White.copy(alpha = if (backdrop != null && advancedMaterial) .08f else .14f)
            else Color.White.copy(alpha = if (backdrop != null && advancedMaterial) .26f else .38f)
        else -> Color.Transparent
    }
    val rowTitleInk = when {
        expressive != null && current -> expressive.onSecondaryContainer
        oneUi != null && current -> oneUi.onChip
        else -> ink
    }
    val rowBgModifier = if ((dragging || current) && backdrop != null && advancedMaterial) {
        Modifier.drawAppGlassPlainBackdrop(
            backdrop = backdrop,
            shape = { rowShape },
            effects = {
                vibrancy()
                backdropBlur(22.dp.toPx())
            },
            onDrawSurface = { drawRect(rowHighlight) },
        )
    } else {
        Modifier.background(rowHighlight, rowShape)
    }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val currentIndex by rememberUpdatedState(index)
    val deleteWidth = with(density) { 92.dp.toPx() }
    val offset = remember(song.key) { Animatable(0f) }
    val progress = (-offset.value / deleteWidth).coerceIn(0f, 1f)
    Box(
        rowModifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(rowShape)
            .then(if (dragging) Modifier.border(0.65.dp, ink.copy(alpha = 0.20f), rowShape) else Modifier),
    ) {
        if (!readOnly) {
            Box(Modifier.fillMaxSize().background(ink.copy(alpha = if (progress > .001f) .08f + progress * .22f else 0f)), contentAlignment = Alignment.CenterEnd) {
                Box(Modifier.padding(end = 16.dp).size(38.dp).graphicsLayer {
                    scaleX = .72f + .28f * progress; scaleY = .72f + .28f * progress
                    alpha = progress; this.alpha = progress
                    setCachedBlur(with(density) { ((1f - progress) * 8f).dp.toPx() })
                }.clip(CircleShape).background(ink.copy(alpha = .22f)), contentAlignment = Alignment.Center) {
                    Image(MiuixIcons.Symbol.Delete.toImageVector(), tr("delete", "删除"), Modifier.size(21.dp), colorFilter = ColorFilter.tint(ink))
                }
            }
        }
        val swipeModifier = if (readOnly) Modifier else Modifier.pointerInput(song.key, dragging) {
            if (dragging) return@pointerInput
            detectHorizontalDragGestures(
                onHorizontalDrag = { change, amount ->
                    if (amount < 0f || offset.value < -1f) { change.consume(); scope.launch { offset.snapTo((offset.value + amount).coerceIn(-deleteWidth, 0f)) } }
                },
                onDragEnd = {
                    scope.launch { if (offset.value <= -deleteWidth * .78f) { offset.animateTo(-deleteWidth, spring(.78f, 520f)); model.removeQueue(currentIndex) } else offset.animateTo(0f, spring(.82f, 380f)) }
                },
                onDragCancel = { scope.launch { offset.animateTo(0f, spring(.82f, 380f)) } },
            )
        }
        Row(Modifier.fillMaxWidth().graphicsLayer { translationX = offset.value }
            .clip(rowShape)
            .then(rowBgModifier)
            .then(swipeModifier)
            .clickable(enabled = !dragging && !readOnly) { if (offset.value > -1f) model.queueTo(currentIndex) }
            .padding(vertical = 6.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(song.artwork, Modifier.size(44.dp), 8.dp, decodeSize = 192)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(song.title, color = rowTitleInk, fontSize = 15.sp, fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (addedBy.isNotBlank()) "${song.artist} · ${addedBy} 点播" else song.artist,
                    color = rowTitleInk.copy(alpha = .66f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!readOnly) {
                Box(reorderHandle(Modifier.size(40.dp, 44.dp).clip(CircleShape)).semantics {
                    contentDescription = tr("reorder_queue", "调整播放顺序")
                    customActions = listOf(
                        CustomAccessibilityAction(tr("move_up", "上移")) { if (currentIndex > 0) { model.moveQueue(currentIndex, currentIndex - 1); true } else false },
                        CustomAccessibilityAction(tr("move_down", "下移")) { if (currentIndex < model.queue.lastIndex) { model.moveQueue(currentIndex, currentIndex + 1); true } else false },
                    )
                }, contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.ic_player_reorder), null, Modifier.size(22.dp * PlayerIconScale), colorFilter = ColorFilter.tint(ink.copy(alpha = .42f)))
                }
            }
        }
    }
}

@Composable
private fun PlayerQueue(
    model: AuraViewModel,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    horizontalPadding: Dp = 0.dp,
    expressive: PlayerExpressiveColors? = null,
    oneUi: PlayerOneUiColors? = null,
) {
    val remoteSyncQueue = model.togetherGuestReadOnly && model.togetherRemoteQueue.isNotEmpty()
    val sourceQueue = if (remoteSyncQueue) model.togetherRemoteQueue else model.queue
    val sourceIndex = if (remoteSyncQueue) model.togetherRemoteQueueIndex else model.queueIndex
    val visibleQueue = remember(sourceQueue, sourceIndex, model.playbackMode, remoteSyncQueue) {
        if (model.playbackMode == btm.m.auraplayer.ROAMING_PLAYBACK_MODE) {
            sourceQueue.take((sourceIndex + 1).coerceIn(0, sourceQueue.size))
        } else {
            sourceQueue
        }
    }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = sourceIndex.coerceIn(0, visibleQueue.lastIndex.coerceAtLeast(0)))
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val itemSpacing = 2.dp
    val itemSpacingPx = with(density) { itemSpacing.toPx() }
    val rowShape = RoundedCornerShape(14.dp)

    var displayItems by remember { mutableStateOf(buildQueueDisplayItems(visibleQueue)) }
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragStartIndex by remember { mutableIntStateOf(-1) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    var settlingId by remember { mutableStateOf<String?>(null) }
    val settlingOffset = remember { Animatable(0f) }
    var pendingExpectedKeys by remember { mutableStateOf<List<String>?>(null) }

    LaunchedEffect(visibleQueue) {
        if (draggingId != null) return@LaunchedEffect
        val incomingKeys = visibleQueue.map { it.key }
        val expected = pendingExpectedKeys
        if (expected != null && incomingKeys != expected) {
            delay(380L)
            if (draggingId != null) return@LaunchedEffect
        }
        pendingExpectedKeys = null
        displayItems = buildQueueDisplayItems(visibleQueue)
    }

    val currentItems by rememberUpdatedState(displayItems)

    // 长按拖拽到队列上下边缘时随越界距离渐进加速滚动，保证长队列也能拖到屏外。
    LaunchedEffect(draggingId) {
        val activeId = draggingId ?: return@LaunchedEffect
        val edgePx = with(density) { 56.dp.toPx() }
        val maxStepPx = with(density) { 16.dp.toPx() }
        while (draggingId == activeId) {
            val activeItems = currentItems
            val currentIndex = activeItems.indexOfFirst { it.id == activeId }
            if (currentIndex < 0) break
            val visible = list.layoutInfo.visibleItemsInfo
            val dragged = visible.firstOrNull { it.key == activeId }
            val viewportHeight = list.layoutInfo.viewportSize.height
            if (dragged != null && viewportHeight > 0) {
                val center = dragged.offset + draggingOffsetY + dragged.size / 2f
                val delta = when {
                    center < edgePx -> {
                        val f = ((edgePx - center) / edgePx).coerceIn(0f, 1f)
                        -(0.12f + 0.88f * f * f) * maxStepPx
                    }
                    center > viewportHeight - edgePx -> {
                        val f = ((center - (viewportHeight - edgePx)) / edgePx).coerceIn(0f, 1f)
                        (0.12f + 0.88f * f * f) * maxStepPx
                    }
                    else -> 0f
                }
                if (delta != 0f) {
                    val consumed = list.scrollBy(delta)
                    if (consumed != 0f) draggingOffsetY += consumed
                }
            }
            withFrameNanos { }
        }
    }

    // 当前曲目变化（自动切歌 / 外部播放 / 历史回退）时自动把队列滚回当前项并居中。
    LaunchedEffect(sourceIndex, displayItems) {
        if (draggingId != null || settlingId != null) return@LaunchedEffect
        val target = displayItems.indexOfFirst { it.originalIndex == sourceIndex }
        if (target < 0) return@LaunchedEffect
        delay(60L)
        if (draggingId != null || settlingId != null) return@LaunchedEffect
        val visible = list.layoutInfo.visibleItemsInfo
        if (visible.none { it.index == target }) {
            val rowPx = with(density) { 56.dp.toPx() }.toInt()
            val centerOffset = -((list.layoutInfo.viewportSize.height - rowPx) / 2).coerceAtLeast(0)
            list.animateScrollToItem(target, centerOffset)
        }
    }

    fun startDrag(id: String) {
        val startIdx = currentItems.indexOfFirst { it.id == id }
        if (startIdx < 0) return
        settlingId = null
        scope.launch { settlingOffset.snapTo(0f) }
        draggingId = id
        dragStartIndex = startIdx
        draggingOffsetY = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updateDrag(id: String, deltaY: Float) {
        if (draggingId != id) return
        draggingOffsetY += deltaY
        val activeItems = currentItems
        val currentIndex = activeItems.indexOfFirst { it.id == id }
        if (currentIndex < 0) return

        val visibleItems = list.layoutInfo.visibleItemsInfo
        val draggedInfo = visibleItems.firstOrNull { it.key == id } ?: return
        val layoutSynced = draggedInfo.index == currentIndex &&
            activeItems.getOrNull(currentIndex)?.id == id
        if (!layoutSynced) return

        val draggedCenterY = draggedInfo.offset + draggingOffsetY + draggedInfo.size / 2f

        if (draggingOffsetY > 0f && currentIndex < activeItems.lastIndex) {
            val nextItem = activeItems[currentIndex + 1]
            val nextInfo = visibleItems.firstOrNull { it.key == nextItem.id }
            if (nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f) {
                displayItems = swapQueueDisplayItems(activeItems, id, nextItem.id)
                draggingOffsetY -= (nextInfo.size + itemSpacingPx)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                return
            }
        }

        if (draggingOffsetY < 0f && currentIndex > 0) {
            val prevItem = activeItems[currentIndex - 1]
            val prevInfo = visibleItems.firstOrNull { it.key == prevItem.id }
            if (prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f) {
                displayItems = swapQueueDisplayItems(activeItems, id, prevItem.id)
                draggingOffsetY += (prevInfo.size + itemSpacingPx)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun finishDrag(id: String) {
        if (draggingId != id) return
        val settledFrom = draggingOffsetY
        val from = dragStartIndex
        val to = currentItems.indexOfFirst { it.id == id }
        draggingId = null
        dragStartIndex = -1
        draggingOffsetY = 0f
        if (from >= 0 && to >= 0 && from != to) {
            haptic.performAuraConfirm()
            pendingExpectedKeys = currentItems.map { it.song.key }
            model.moveQueue(from, to)
        }
        if (abs(settledFrom) > 0.5f) {
            settlingId = id
            scope.launch {
                settlingOffset.snapTo(settledFrom)
                settlingOffset.animateTo(0f, AuraMotion.settle())
                if (settlingId == id) settlingId = null
            }
        }
    }

    Box(modifier) {
    WheelLazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    .08f to Color.White,
                    .92f to Color.White,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        },
        contentPadding = PaddingValues(start = horizontalPadding, end = horizontalPadding, top = 8.dp, bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(itemSpacing),
        userScrollEnabled = draggingId == null,
    ) {
        itemsIndexed(displayItems, key = { _, item -> item.id }) { index, item ->
            val isDragging = draggingId == item.id
            val isSettling = settlingId == item.id
            val activeOffsetY = when {
                isDragging -> draggingOffsetY
                isSettling -> settlingOffset.value
                else -> 0f
            }
            val dragScale by animateFloatAsState(
                targetValue = if (isDragging) 1.02f else 1f,
                animationSpec = AuraMotion.sheet(),
                label = "queue_drag_scale_${item.id}",
            )
            val dragAlpha by animateFloatAsState(
                targetValue = if (isDragging) 0.98f else 1f,
                animationSpec = AuraMotion.scaledTween(150),
                label = "queue_drag_alpha_${item.id}",
            )
            val placementModifier = if (isDragging) {
                Modifier
            } else {
                Modifier.animateItem(
                    fadeInSpec = AuraMotion.scaledTween(220),
                    fadeOutSpec = AuraMotion.scaledTween(200),
                    placementSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            val current = if (draggingId != null || pendingExpectedKeys != null) {
                item.originalIndex == sourceIndex
            } else {
                index == sourceIndex
            }
            val readOnlyQueue = model.togetherGuestReadOnly
            val activeIndex = if (draggingId != null || pendingExpectedKeys != null) {
                item.originalIndex
            } else {
                index
            }
            var rowCoords by remember(item.id) { mutableStateOf<LayoutCoordinates?>(null) }
            var handleCoords by remember(item.id) { mutableStateOf<LayoutCoordinates?>(null) }
            var lastRowWindowY by remember(item.id) { mutableFloatStateOf(0f) }
            var lastHandleWindowY by remember(item.id) { mutableFloatStateOf(0f) }

            QueueSwipeRow(
                song = item.song,
                current = current,
                index = activeIndex,
                model = model,
                dragging = isDragging,
                backdrop = backdrop,
                rowModifier = Modifier
                    .zIndex(if (isDragging) 10f else if (isSettling) 5f else 0f)
                    .then(placementModifier)
                    .graphicsLayer {
                        translationY = activeOffsetY
                        scaleX = dragScale
                        scaleY = dragScale
                        alpha = dragAlpha
                        shape = rowShape
                        clip = true
                    }
                    .clip(rowShape)
                    .onGloballyPositioned { rowCoords = it }
                    .then(if (readOnlyQueue) Modifier else Modifier.pointerInput(item.id) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { startOffset ->
                                val coords = rowCoords
                                lastRowWindowY = if (coords != null && coords.isAttached) {
                                    coords.localToWindow(startOffset).y
                                } else {
                                    startOffset.y
                                }
                                startDrag(item.id)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val coords = rowCoords
                                val deltaY = if (coords != null && coords.isAttached) {
                                    val windowY = coords.localToWindow(change.position).y
                                    val d = windowY - lastRowWindowY
                                    lastRowWindowY = windowY
                                    d
                                } else {
                                    dragAmount.y
                                }
                                updateDrag(item.id, deltaY)
                            },
                            onDragEnd = { finishDrag(item.id) },
                            onDragCancel = { finishDrag(item.id) },
                        )
                    }),
                reorderHandle = { base ->
                    if (readOnlyQueue) base else base
                        .onGloballyPositioned { handleCoords = it }
                        .pointerInput(item.id) {
                            detectVerticalDragGestures(
                                onDragStart = { startOffset ->
                                    val coords = handleCoords
                                    lastHandleWindowY = if (coords != null && coords.isAttached) {
                                        coords.localToWindow(startOffset).y
                                    } else {
                                        startOffset.y
                                    }
                                    startDrag(item.id)
                                },
                                onDragEnd = { finishDrag(item.id) },
                                onDragCancel = { finishDrag(item.id) },
                            ) { change, amount ->
                                change.consume()
                                val coords = handleCoords
                                val deltaY = if (coords != null && coords.isAttached) {
                                    val windowY = coords.localToWindow(change.position).y
                                    val d = windowY - lastHandleWindowY
                                    lastHandleWindowY = windowY
                                    d
                                } else {
                                    amount
                                }
                                updateDrag(item.id, deltaY)
                            }
                        }
                },
                expressive = expressive,
                oneUi = oneUi,
                readOnly = readOnlyQueue,
                addedBy = model.togetherQueueAddedBy[item.song.key].orEmpty(),
            )
        }
    }
    }
}

/** Feedback is clipped by the actual cover/handle shape, including during shared transforms. */
@Composable
private fun Modifier.playerSurfaceClick(
    onClick: () -> Unit,
    shape: Shape = RectangleShape,
    onLongClick: (() -> Unit)? = null,
): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val hovered by interactions.collectIsHoveredAsState()
    val pressed by interactions.collectIsPressedAsState()
    val feedback by animateFloatAsState(if (pressed) .14f else if (hovered) .07f else 0f, AuraMotion.scaledTween(120), label = "playerSurfaceFeedback")
    val gesture: Modifier = if (onLongClick == null) {
        clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onClick)
    } else {
        combinedClickable(
            interactionSource = interactions,
            indication = null,
            role = Role.Button,
            onClick = onClick,
            onLongClick = onLongClick,
            onLongClickLabel = tr("coverflow", "封面流转"),
        )
    }
    return gesture
        .drawWithContent {
            drawContent()
            if (feedback > 0f) {
                drawOutline(
                    outline = shape.createOutline(size, layoutDirection, this),
                    color = Color.White.copy(alpha = feedback),
                )
            }
        }
}

@Composable
internal fun PlayerButton(icon: Int, label: String, color: Color, iconSize: Dp, touchSize: Dp, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(touchSize)
            .playerHyperPress(interactionSource, color)
            .clip(RoundedCornerShape(50))
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = { iconSwapTransition() },
            label = "playerButtonIconSwap",
        ) { iconRes ->
            Image(
                painterResource(iconRes),
                null,
                Modifier.size(iconSize * PlayerIconScale),
                colorFilter = ColorFilter.tint(color),
            )
        }
    }
}

@Composable
private fun MiniLyricLine(
    fallbackText: String,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    static: Boolean = false,
    active: Boolean = true,
    lyricLines: List<LyricLine> = emptyList(),
    position: () -> Long = { 0L },
    positionSampledAt: () -> Long = { 0L },
    playing: Boolean = false,
    speed: Float = 1f,
) {
    if (static) {
        Text(
            fallbackText,
            color = color,
            fontSize = fontSize,
            lineHeight = lineHeight,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        return
    }
    val hasLyrics = lyricLines.isNotEmpty()
    val activeSpeed = speed.coerceIn(.25f, 3f)
    val clock = remember(lyricLines) { if (hasLyrics) MiniLyricClock() else null }
    var currentLine by remember(lyricLines) { mutableStateOf<String?>(null) }
    if (hasLyrics && clock != null) {
        fun syncLine(nowMs: Long) {
            // 采样时间补偿：即使 position 状态是 1s 前发布的，也能还原此刻的真实播放位置。
            clock.sync(nowMs, position(), positionSampledAt(), playing, activeSpeed)
            val next = miniLyricLineAt(lyricLines, clock.positionAt(nowMs))
            if (next != currentLine) currentLine = next
        }
        LaunchedEffect(lyricLines, active, playing) {
            if (active) syncLine(SystemClock.uptimeMillis())
        }
        // 换行判定 30fps（暂停 10fps 兜底 seek），只做一次二分与时钟同步；逐字游标仍由 60fps 驱动。
        PlayerFrameEffect(
            enabled = active,
            fps = if (playing) PLAYER_FRAME_30_FPS else PLAYER_FRAME_10_FPS,
        ) { nowMs -> syncLine(nowMs) }
    }
    val text = if (hasLyrics) currentLine ?: fallbackText else fallbackText
    // 单行歌词：进出都是小幅上滑 + 柔和淡出，节奏缩短到 260ms，减少换行时的双图层叠加与等待。
    // 真正唱到当前行时改用逐字游标 + 横向跟随滚动，左右边缘用透明渐隐收口。
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(AuraMotion.scaledTween(260, easing = FastOutSlowInEasing)) { it / 6 } + fadeIn(AuraMotion.scaledTween(220)))
                .togetherWith(slideOutVertically(AuraMotion.scaledTween(180, easing = FastOutSlowInEasing)) { -it / 10 } + fadeOut(AuraMotion.scaledTween(160)))
        },
        label = "miniLyricLine",
    ) { line ->
        val matchingLines = remember(line, lyricLines) {
            if (lyricLines.isEmpty()) emptyList() else lyricLines.filter { it.text == line }
        }
        if (matchingLines.isNotEmpty() && clock != null) {
            MiniKaraokeLine(
                text = line,
                matchingLines = matchingLines,
                color = color,
                fontSize = fontSize,
                lineHeight = lineHeight,
                clock = clock,
                position = position,
                positionSampledAt = positionSampledAt,
                playing = playing,
                speed = speed,
                // 退场中的旧行不再跑逐字帧循环，避免换行时两行同时 60fps 重绘。
                active = active && line == text,
            )
        } else {
            val blur by transition.animateFloat(
                transitionSpec = { AuraMotion.scaledTween(260, easing = FastOutSlowInEasing) },
                label = "miniLyricBlur",
            ) { state -> if (state == EnterExitState.Visible) 0f else 5f }
            Text(
                line,
                color = color,
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = if (blur > 0.01f) Modifier.graphicsLayer { setCachedBlur(blur * density) } else Modifier,
            )
        }
    }
}

private data class MiniKaraokeCharTiming(val start: Int, val end: Int)

/** 把一行歌词的逐字时间展开到字符级别；没有逐字数据时按整行时长均匀分配。 */
private fun miniKaraokeCharTimings(line: LyricLine): List<MiniKaraokeCharTiming> {
    val textLen = line.text.length
    if (textLen <= 0) return emptyList()
    val starts = line.syllableStarts
    val ends = line.syllableEnds
    val charEnds = line.characterEnds
    if (starts != null && ends != null && charEnds != null &&
        starts.size == ends.size && starts.size == charEnds.size && starts.isNotEmpty()
    ) {
        val result = ArrayList<MiniKaraokeCharTiming>(textLen)
        var previousCharEnd = 0
        for (k in starts.indices) {
            val from = previousCharEnd.coerceIn(0, textLen)
            val to = charEnds[k].coerceIn(from, textLen)
            val count = to - from
            if (count > 0) {
                val span = (ends[k] - starts[k]).coerceAtLeast(1)
                for (c in 0 until count) {
                    result += MiniKaraokeCharTiming(
                        starts[k] + span * c / count,
                        starts[k] + span * (c + 1) / count,
                    )
                }
            }
            previousCharEnd = to
        }
        if (result.size >= textLen) return result.take(textLen)
        val span = (line.end - line.start).coerceAtLeast(1)
        while (result.size < textLen) {
            val index = result.size
            result += MiniKaraokeCharTiming(
                line.start + span * index / textLen,
                line.start + span * (index + 1) / textLen,
            )
        }
        return result
    }
    val span = (line.end - line.start).coerceAtLeast(1)
    return List(textLen) { index ->
        MiniKaraokeCharTiming(
            line.start + span * index / textLen,
            line.start + span * (index + 1) / textLen,
        )
    }
}

private fun miniKaraokeCursorXs(
    layout: TextLayoutResult,
    timingCount: Int,
): FloatArray {
    val textLength = layout.layoutInput.text.length
    return FloatArray(timingCount + 1) { offset ->
        layout.getHorizontalPosition(offset.coerceIn(0, textLength), usePrimaryDirection = true)
    }
}

private fun miniKaraokeCursorX(
    cursorXs: FloatArray,
    timings: List<MiniKaraokeCharTiming>,
    positionMs: Long,
): Float {
    if (timings.isEmpty() || cursorXs.isEmpty()) return 0f
    if (positionMs <= timings.first().start.toLong()) return cursorXs.first()
    if (positionMs >= timings.last().end.toLong()) return cursorXs.last()
    var index = timings.indexOfFirst { positionMs < it.end.toLong() }
    if (index < 0) index = timings.lastIndex
    val timing = timings[index]
    val fraction = if (timing.end > timing.start) {
        ((positionMs - timing.start).toFloat() / (timing.end - timing.start)).coerceIn(0f, 1f)
    } else 1f
    val x0 = cursorXs[index.coerceIn(0, cursorXs.lastIndex)]
    val x1 = cursorXs[(index + 1).coerceIn(0, cursorXs.lastIndex)]
    return x0 + (x1 - x0) * fraction
}

private fun miniKaraokeScrollTarget(
    cursorX: Float,
    viewportWidth: Float,
    textWidth: Float,
    endPadding: Float,
): Float {
    if (viewportWidth <= 0f || textWidth <= 0f) return 0f
    val minOffset = min(0f, viewportWidth - textWidth - endPadding)
    return (viewportWidth / 2f - cursorX).coerceIn(minOffset, 0f)
}

private fun miniLyricLineAt(lines: List<LyricLine>, positionMs: Long): String? {
    if (lines.isEmpty()) return null
    var low = 0
    var high = lines.lastIndex
    var index = -1
    while (low <= high) {
        val mid = (low + high) ushr 1
        if (lines[mid].start <= positionMs) {
            index = mid
            low = mid + 1
        } else {
            high = mid - 1
        }
    }
    if (index < 0) return null
    return lines[index].text.trim().ifBlank { null }
}

/**
 * 迷你歌词共享时钟：以带采样时间的位置为锚点，用 uptime 外推到当前帧。
 * 只读全局 position 状态（可能陈旧到 1s），不提高 AuraViewModel 的轮询频率。
 */
private class MiniLyricClock {
    private var anchorPos = 0L
    private var anchorAtMs = 0L
    private var lastSeen = 0L
    private var playing = false
    private var speed = 1f
    private var initialized = false

    fun sync(
        nowMs: Long,
        rawPosition: Long,
        sampledAtUptime: Long,
        playingNow: Boolean,
        speedNow: Float,
    ) {
        val corrected = if (playingNow && sampledAtUptime > 0L) {
            val age = (nowMs - sampledAtUptime).coerceIn(0L, 1500L)
            rawPosition + (age * speedNow).toLong()
        } else {
            rawPosition
        }
        if (!initialized || playingNow != playing || speedNow != speed) {
            anchorPos = corrected
            anchorAtMs = nowMs
            lastSeen = rawPosition
            playing = playingNow
            speed = speedNow
            initialized = true
            return
        }
        val expected = positionAt(nowMs)
        if (rawPosition != lastSeen || abs(corrected - expected) > 24L) {
            if (!playingNow || abs(corrected - expected) > 24L) {
                anchorPos = corrected
                anchorAtMs = nowMs
            }
            lastSeen = rawPosition
        }
    }

    fun positionAt(nowMs: Long): Long =
        anchorPos + if (playing) ((nowMs - anchorAtMs) * speed).toLong() else 0L
}

@Composable
private fun MiniKaraokeLine(
    text: String,
    matchingLines: List<LyricLine>,
    color: Color,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    clock: MiniLyricClock,
    position: () -> Long,
    positionSampledAt: () -> Long,
    playing: Boolean,
    speed: Float,
    active: Boolean = true,
) {
    val density = LocalDensity.current
    val timingPairs = remember(matchingLines) {
        matchingLines.map { it to miniKaraokeCharTimings(it) }
    }
    val viewportWidth = remember { mutableFloatStateOf(0f) }
    val cursorX = remember { mutableFloatStateOf(0f) }
    val scrollX = remember { mutableFloatStateOf(0f) }
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    // 布局完成时一次性缓存每个字符的水平坐标，帧循环只做线性插值，不再逐帧查询文本布局。
    val cursorXs = remember(layoutResult, timingPairs) {
        val layout = layoutResult
        if (layout == null) emptyList() else timingPairs.map { (_, timings) ->
            miniKaraokeCursorXs(layout, timings.size)
        }
    }
    val endPaddingPx = with(density) { 12.dp.toPx() }
    val activeSpeed = speed.coerceIn(.25f, 3f)
    // 暂停时只在 seek 导致位置变化时重组并刷新游标；播放中不读 position，避免 100ms 轮询触发重组。
    val pausedPosition = if (!playing) position() else null
    val lastFrameMs = remember { LongArray(1) }
    val canRun = layoutResult != null && timingPairs.isNotEmpty() && cursorXs.isNotEmpty()

    fun update(nowMs: Long) {
        val layout = layoutResult ?: return
        if (timingPairs.isEmpty() || cursorXs.isEmpty()) return
        val raw = clock.positionAt(nowMs)
        var activeIndex = -1
        for (i in timingPairs.indices) {
            val line = timingPairs[i].first
            if (raw >= line.start && raw <= line.end) { activeIndex = i; break }
        }
        if (activeIndex < 0) activeIndex = 0
        val activeLine = timingPairs[activeIndex].first
        val safePos = raw.coerceIn(activeLine.start.toLong(), activeLine.end.toLong())
        val cx = miniKaraokeCursorX(cursorXs[activeIndex], timingPairs[activeIndex].second, safePos)
        if (abs(cursorX.floatValue - cx) > 0.02f) cursorX.floatValue = cx
        val target = miniKaraokeScrollTarget(
            cursorX = cx,
            viewportWidth = viewportWidth.floatValue,
            textWidth = layout.size.width.toFloat(),
            endPadding = endPaddingPx,
        )
        val previousFrameMs = lastFrameMs[0]
        val dtSeconds = if (previousFrameMs == 0L) 0f else ((nowMs - previousFrameMs) / 1000f).coerceIn(0f, .05f)
        lastFrameMs[0] = nowMs
        val blend = if (playing && dtSeconds > 0f) 1f - exp(-dtSeconds / .25f) else 1f
        val nextScroll = scrollX.floatValue + (target - scrollX.floatValue) * blend
        if (abs(nextScroll - scrollX.floatValue) > 0.02f) scrollX.floatValue = nextScroll
    }

    LaunchedEffect(layoutResult, timingPairs, cursorXs, text, playing, activeSpeed, pausedPosition, active, clock) {
        if (!canRun || !active) return@LaunchedEffect
        val nowMs = SystemClock.uptimeMillis()
        clock.sync(nowMs, pausedPosition ?: position(), positionSampledAt(), playing, activeSpeed)
        lastFrameMs[0] = 0L
        update(nowMs)
    }
    // 改用共享 60fps 帧驱动：不再每帧跟随 vsync，切后台自动停表，展开/隐藏时由 active 关闭。
    PlayerFrameEffect(enabled = active && playing && canRun, fps = PLAYER_FRAME_60_FPS) { nowMs ->
        update(nowMs)
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { viewportWidth.floatValue = it.width.toFloat() },
    ) {
        Box(
            Modifier
                .wrapContentWidth(unbounded = true)
                .graphicsLayer { translationX = scrollX.floatValue },
        ) {
            val baseStyle = TextStyle(
                color = color.copy(alpha = .30f),
                fontSize = fontSize,
                lineHeight = lineHeight,
                fontWeight = FontWeight.SemiBold,
            )
            val sungStyle = baseStyle.copy(color = color)
            BasicText(
                text = text,
                style = baseStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                onTextLayout = { next ->
                    // 文本布局未变时不回写 State，避免每次 measure 触发一次无意义重组。
                    val previous = layoutResult
                    if (previous == null || previous.size != next.size || previous.layoutInput.text != next.layoutInput.text) {
                        layoutResult = next
                    }
                },
            )
            BasicText(
                text = text,
                style = sungStyle,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        val width = size.width.coerceAtLeast(1f)
                        val cx = cursorX.floatValue.coerceIn(0f, width)
                        if (cx <= .5f) {
                            drawRect(Color.Transparent, blendMode = BlendMode.DstIn)
                            return@drawWithContent
                        }
                        val edgePx = (fontSize.toPx() * .35f).coerceAtLeast(1f)
                        val start = ((cx - edgePx) / width).coerceIn(0f, 1f)
                        val end = (cx / width).coerceIn(0f, 1f)
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to Color.White,
                                start to Color.White,
                                end to Color.Transparent,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
        }
    }
}

@Composable
internal fun PillSlider(value: Float, label: String, modifier: Modifier, onChange: (Float) -> Unit,
                       onFinished: () -> Unit, onCancelled: () -> Unit = onFinished, enabled: Boolean = true,
                       inkColor: Color = LocalPlayerSurfaceStyle.current.activeInk,
                       staticOnly: Boolean = false,
                       buffered: Float = 0f) {
    val isDark = LocalPlayerSurfaceStyle.current.isDark
    val change by rememberUpdatedState(onChange); val finish by rememberUpdatedState(onFinished); val cancel by rememberUpdatedState(onCancelled)
    var dragging by remember { mutableStateOf(false) }
    val hyperGlow by animateFloatAsState(
        if (!staticOnly && dragging) 1f else 0f,
        if (staticOnly) snap() else AuraMotion.scaledTween(160, easing = FastOutSlowInEasing),
        label = "volumeHyperGlow",
    )
    Canvas(modifier.semantics {
        contentDescription = label; progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
        if (enabled) setProgress { change(it.coerceIn(0f, 1f)); finish(); true } else disabled()
    }.pointerInput(enabled) {
        if (enabled) awaitEachGesture {
            val down = awaitFirstDown(); down.consume(); dragging = true
            var released = false
            try {
                change((down.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f))
                var pressed = true
                while (pressed) {
                    val event = awaitPointerEvent(); val pointer = event.changes.firstOrNull { it.id == down.id } ?: break
                    pointer.consume(); change((pointer.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)); pressed = pointer.pressed
                    if (!pressed) released = true
                }
            } finally {
                dragging = false
                if (released) finish() else cancel()
            }
        }
    }) {
        val thickness = min(8.dp.toPx(), size.height)
        val top = (size.height - thickness) / 2
        if (!staticOnly && hyperGlow > 0.02f) {
            // 拖动时套用歌曲进度条同款 HYPER 炫光。
            drawHyperGlowProgress(
                fraction = value.coerceIn(0f, 1f),
                dragging = true,
                thicknessPx = thickness,
                accentColor = inkColor,
                trackColor = inkColor.copy(alpha = if (isDark) .32f else .18f),
                isLightSurface = !isDark,
            )
        } else {
            drawRoundRect(inkColor.copy(alpha = if (isDark) .32f else .18f), Offset(0f, top), Size(size.width, thickness), CornerRadius(thickness / 2))
            // 缓冲段：已下载/已缓存到但还没播放到的部分，介于轨道与播放填充之间的不透明度。
            val bufferedWidth = size.width * buffered.coerceIn(0f, 1f)
            if (bufferedWidth > 1f && buffered > value) {
                drawRoundRect(inkColor.copy(alpha = if (isDark) .50f else .40f), Offset(0f, top), Size(bufferedWidth, thickness), CornerRadius(thickness / 2))
            }
            val fill = size.width * value.coerceIn(0f, 1f)
            if (fill > 0) drawRoundRect(inkColor.copy(alpha = if (isDark) .82f else .78f), Offset(0f, top), Size(fill, thickness), CornerRadius(thickness / 2))
        }
    }
}

internal fun nextMediaVolumeStep(current: Int, max: Int, increase: Boolean): Int {
    val safeMax = max.coerceAtLeast(1)
    val safeCurrent = current.coerceIn(0, safeMax)
    val step = (safeMax / 15).coerceAtLeast(1)
    return if (increase) {
        (safeCurrent + step).coerceAtMost(safeMax)
    } else {
        (safeCurrent - step).coerceAtLeast(0)
    }
}

internal fun stepMediaVolume(manager: AudioManager, max: Int, increase: Boolean): Float {
    val safeMax = max.coerceAtLeast(1)
    val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
    if (!manager.isVolumeFixed) {
        val next = nextMediaVolumeStep(current = current, max = safeMax, increase = increase)
        manager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        return manager.getStreamVolume(AudioManager.STREAM_MUSIC) / safeMax.toFloat()
    }
    return current / safeMax.toFloat()
}

@Composable
private fun VolumeControl(modifier: Modifier) {
    val context = LocalContext.current
    val effects = remember(context) { (context.applicationContext as AuraApplication).effects }
    val usbStatus by effects.usbStatus.collectAsStateWithLifecycle()
    val effectsState by effects.state.collectAsStateWithLifecycle()
    val usbActive = usbStatus is UsbExclusiveStatus.Active
    val volumeController = rememberMediaVolumeController()
    var dragVolume by remember { mutableFloatStateOf(volumeController.systemFraction) }
    var adjusting by remember { mutableStateOf(false) }
    val displayedVolume = when {
        usbActive -> if (adjusting) dragVolume else effectsState.usbVolume
        adjusting -> dragVolume
        else -> volumeController.systemFraction
    }
    val sliderEnabled = usbActive || !volumeController.isVolumeFixed
    val volumeDownInteraction = remember { MutableInteractionSource() }
    val volumeUpInteraction = remember { MutableInteractionSource() }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Speaker(
            loud = false,
            modifier = Modifier.size(40.dp),
            interactionSource = volumeDownInteraction,
            enabled = sliderEnabled,
            onClick = {
                if (usbActive) {
                    dragVolume = effects.stepUsbVolume(increase = false, showHud = false)
                } else {
                    dragVolume = volumeController.step(increase = false)
                }
            },
        )
        PillSlider(displayedVolume, tr("media_volume", "媒体音量"), Modifier.weight(1f).height(44.dp), staticOnly = LocalStaticAod.current, onChange = {
            adjusting = true
            dragVolume = it
            if (usbActive) {
                effects.setUsbVolume(it, showHud = false)
            } else {
                volumeController.set(it)
            }
        }, onFinished = {
            adjusting = false
            if (!usbActive) volumeController.refresh()
        }, enabled = sliderEnabled)
        Speaker(
            loud = true,
            modifier = Modifier.size(40.dp),
            interactionSource = volumeUpInteraction,
            enabled = sliderEnabled,
            onClick = {
                if (usbActive) {
                    dragVolume = effects.stepUsbVolume(increase = true, showHud = false)
                } else {
                    dragVolume = volumeController.step(increase = true)
                }
            },
        )
    }
}

@Composable
private fun Speaker(
    loud: Boolean,
    modifier: Modifier,
    interactionSource: MutableInteractionSource,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    rememberPressHaptic(interactionSource, enabled)
    val ink = LocalPlayerSurfaceStyle.current.activeInk
    Image(
        painter = painterResource(if (loud) R.drawable.ic_player_volume_full else R.drawable.ic_player_volume_muted),
        contentDescription = if (loud) tr("volume_up", "增大音量") else tr("volume_down", "减小音量"),
        modifier = modifier
            .pressBloom(interactionSource, CircleShape, ink, .30f, 1.12f)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(10.dp)
            .size(24.dp * PlayerIconScale),
        colorFilter = ColorFilter.tint(ink.copy(alpha = .72f)),
    )
}

internal fun qualityName(value: StreamQuality, isQq: Boolean = false, isKugou: Boolean = false): String = if (isKugou) {
    // 酷狗官方叫「标准 / 高品 / 无损」，别套用网易云的「极高」，否则设置页和播放页两套叫法。
    when (value) {
        StreamQuality.STANDARD -> tr("quality_standard", "标准")
        StreamQuality.HIGHER, StreamQuality.HIGH -> tr("kugou_quality_high", "高品")
        StreamQuality.LOSSLESS -> tr("kugou_quality_lossless", "无损")
        StreamQuality.HIRES -> tr("quality_hires", "Hi-Res")
        else -> tr("quality_standard", "标准")
    }
} else if (isQq) {
    when (value) {
        StreamQuality.STANDARD -> tr("quality_standard", "标准")
        StreamQuality.HIGHER -> tr("quality_higher", "较高")
        StreamQuality.HIGH -> tr("qq_quality_high", "HQ 高品质")
        StreamQuality.LOSSLESS -> tr("qq_quality_lossless", "SQ 无损品质")
        StreamQuality.HIRES -> tr("quality_hires", "Hi-Res")
        StreamQuality.SPATIAL -> tr("qq_quality_spatial", "臻品音质")
        StreamQuality.SURROUND -> tr("quality_surround", "沉浸环绕声")
        StreamQuality.DOLBY -> tr("quality_dolby", "杜比全景声")
        StreamQuality.VIVID -> tr("qq_quality_vivid", "臻品全景声")
        StreamQuality.MASTER -> tr("qq_quality_master", "臻品母带")
    }
} else {
    when (value) {
        StreamQuality.STANDARD -> tr("quality_standard", "标准")
        StreamQuality.HIGHER -> tr("quality_higher", "较高")
        StreamQuality.HIGH -> tr("quality_high", "极高")
        StreamQuality.LOSSLESS -> tr("quality_lossless", "无损")
        StreamQuality.HIRES -> tr("quality_hires", "Hi-Res")
        StreamQuality.SPATIAL -> tr("quality_spatial", "高清臻音")
        StreamQuality.SURROUND -> tr("quality_surround", "沉浸环绕声")
        StreamQuality.DOLBY -> tr("quality_dolby", "杜比全景声")
        StreamQuality.VIVID -> tr("quality_vivid", "臻音全景声")
        StreamQuality.MASTER -> tr("quality_master", "超清母带")
    }
}

private fun timeText(ms: Long) = "${ms.coerceAtLeast(0) / 60000}:${(ms.coerceAtLeast(0) / 1000 % 60).toString().padStart(2, '0')}"

private fun smoothstep01(edge0: Float, edge1: Float, x: Float): Float {
    val span = (edge1 - edge0).coerceAtLeast(1e-4f)
    val t = ((x - edge0) / span).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun localAudioText(model: AuraViewModel): String = model.localAudioDetails?.let { detail ->
    buildList {
        if (detail.codec.isNotBlank()) add(detail.codec)
        val specs = buildList {
            if (detail.sampleRate > 0) add("${java.text.DecimalFormat("0.###").format(detail.sampleRate / 1000.0)} ${tr("khz", "kHz")}")
            if (detail.bits > 0) add("${detail.bits}-${tr("bit", "bit")}")
        }.joinToString(" / ")
        if (specs.isNotBlank()) add(specs)
        if (detail.bitrate > 0) add("${(detail.bitrate / 1000.0).roundToInt()} ${tr("kbps", "kb/s")}")
    }.joinToString(" · ")
}?.takeIf(String::isNotBlank) ?: tr("audio_details_loading", "正在读取音频信息…")
