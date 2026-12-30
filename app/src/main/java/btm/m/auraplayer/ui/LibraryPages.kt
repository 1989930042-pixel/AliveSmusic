package btm.m.auraplayer.ui

import android.widget.Toast
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.R
import btm.m.auraplayer.data.*
import btm.m.auraplayer.ui.navigation.InteractiveHighlight
import btm.m.auraplayer.ui.player.findCachedArtworkMemoryEntry
import btm.m.auraplayer.ui.player.heroActionPress
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.size.Precision
import coil3.toBitmap
import com.itos.coui.search.CouiSearchBarDefaults
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedCornerStyle
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurTransitions
import btm.m.auraplayer.ui.navigation.appleMusicTabIcon
import btm.m.auraplayer.ui.player.LocalSongActions
import btm.m.auraplayer.ui.player.SongActionRequest
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt

@Composable
fun AuraTabIcon(index: Int, color: Color) {
    androidx.compose.foundation.Image(auraTabImageVector(index), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(color))
}

internal fun auraTabImageVector(index: Int) = when (index) {
    0 -> appleMusicTabIcon(0)
    1 -> appleMusicTabIcon(1)
    3 -> AuraMyTabIcon
    4 -> appleMusicTabIcon(2)
    5 -> AuraAggregateTabIcon
    else -> appleMusicTabIcon(3)
}

/** 「聚合」页签图标：叠放的音乐库轮廓（Material library_music），与其他 Apple Music 风格页签一致。 */
private val AuraAggregateTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "AuraAggregateTab",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(
            "M20 2H8c-1.1 0-2 .9-2 2v12c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V4c0-1.1-.9-2-2-2zm-2 5h-3v5.5c0 1.38-1.12 2.5-2.5 2.5S10 13.88 10 12.5s1.12-2.5 2.5-2.5c.57 0 1.08.19 1.5.51V5h4v2zM4 6H2v14c0 1.1.9 2 2 2h14v-2H4V6z",
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

/** 「我的」页签图标：Material person 轮廓，保持与 Apple Music 页签图标一致的填充风格。 */
private val AuraMyTabIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "AuraMyTab",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = PathParser().parsePathString(
            "M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v2h16v-2c0-2.66-5.33-4-8-4z",
        ).toNodes(),
        fill = SolidColor(Color.Black),
    ).build()
}

// Slightly tighter than the mini player's 13.dp artwork corners.
internal val ListArtworkCornerRadius = 11.dp
/** 歌单封面（收藏网格、首页卡片、详情页头图）统一请求尺寸：同一张位图可被共享元素与详情页直接复用，避免二次解码和尺寸不一致。 */
internal const val PlaylistCoverRequestPx = 512
// 歌单全宽 Hero 需要比列表卡片更高的采样；来源卡片的 512px 缓存图先作为共享转场占位，
// 高清图到达后再无缝替换，避免展开首帧空白或整段发糊。
private const val PlaylistHeroCoverRequestPx = 1024

/** 歌单 Hero 全宽封面的高度：随屏宽/屏高伸缩，并限制在手机与平板都稳定的范围内。 */
internal fun playlistHeroCoverHeight(maxWidth: Dp, screenHeight: Dp): Dp =
    minOf(maxWidth, screenHeight * .46f).coerceAtLeast(220.dp).coerceAtMost(420.dp)
internal val LocalFastScrolling = compositionLocalOf { false }

@Composable
fun Artwork(
    uri: String,
    modifier: Modifier = Modifier,
    circular: Boolean = false,
    cornerRadius: Dp = 16.dp,
    adaptIrregular: Boolean = !circular,
    shape: Shape? = null,
    useMemoryPlaceholderScan: Boolean = true,
    useLocalThumbnail: Boolean = false,
    deferInSeamlessLite: Boolean = true,
    fadeInOnLoad: Boolean = false,
    /** 显式解码尺寸（px）；同一封面在不同位置传同一尺寸可命中同一内存缓存并支持同步直出。 */
    requestSizePx: Int? = null,
    /** 列表小封面允许非精确采样，用略低的分辨率换取更快的解码和更小的内存占用。 */
    compactRequest: Boolean = false,
    /** 占位背景色；null 时沿用主题蓝渐变，歌单全宽 Hero 传入主题底色避免共享转场露出蓝色矩形。 */
    placeholderColor: Color? = null,
) {
    val context = LocalContext.current
    // 一镜展开期目标页画的是已离屏录制的纹理，此时发起的封面解码/纹理上传在展开期看不到；
    // 默认延后到页面真正落地后再请求，hero 大封面可传 false 以保持与来源卡片的封面连续性。
    val seamlessDeferred = if (deferInSeamlessLite) !LocalSeamlessSettled.current else false
    val seamlessInvalidate = LocalSeamlessContentInvalidator.current
    val markSeamlessHeroReady = LocalSeamlessHeroReady.current
    val deferLoading = seamlessDeferred
    val adapt = adaptIrregular && !circular && LocalAdaptIrregularCovers.current && uri.isNotBlank() && !deferLoading
    val thumbnail = useLocalThumbnail && uri.startsWith("${LocalAudioArtwork.SCHEME}://")
    val cachedBitmap = remember(uri, context, thumbnail, deferLoading) {
        if (thumbnail) LocalArtworkThumbnail(uri).cachedBitmap(SingletonImageLoader.get(context)) else null
    }
    val cachedRatio = rememberCoverAspectRatio(uri, enabled = adapt && !thumbnail)
    var measuredRatio by remember(uri, adapt) { mutableStateOf<Float?>(null) }
    val aspectRatio = cachedBitmap?.let { normalizeCoverAspectRatio(it.width.toFloat(), it.height.toFloat()) }
        ?: measuredRatio ?: cachedRatio
    val cachedEntry = remember(uri, context, thumbnail, cachedBitmap, useMemoryPlaceholderScan) {
        if (uri.isBlank() || cachedBitmap != null || thumbnail || !useMemoryPlaceholderScan) null
        else findCachedArtworkMemoryEntry(SingletonImageLoader.get(context), uri)
    }
    // 同步直出：命中同一 URI 且尺寸够用时直接画缓存位图，不等 AsyncImage 的异步回调。
    // hero 大封面靠它在展开首帧就带上真图，避免封面就绪后再补录一次整页。
    // 只有缓存图分辨率足够时才同步直出；取色用的 96px 采样图或旧的小缩略图只能当占位，继续加载目标尺寸高清图，避免大封面永久发糊。
    val minSyncWidth = requestSizePx?.let { (it * 4) / 5 } ?: 0
    val syncBitmap = remember(cachedEntry, minSyncWidth) {
        cachedEntry
            ?.takeIf { it.exactUriMatch && it.image.width >= minSyncWidth }
            ?.let { runCatching { it.image.toBitmap() }.getOrNull() }
    }
    // Hero 大图会主动请求更高分辨率；来源卡片已解码的 512px 缓存可作为转场层的临时封面，
    // 保证展开期间封面立即在场，高清结果到达后再替换。取色用的 96px 采样图不参与。
    val heroPlaceholderBitmap = remember(cachedEntry, deferInSeamlessLite) {
        if (deferInSeamlessLite) null
        else cachedEntry
            ?.takeIf { it.exactUriMatch && it.image.width >= 320 }
            ?.let { runCatching { it.image.toBitmap().asImageBitmap() }.getOrNull() }
    }
    val request = remember(uri, context, deferLoading, thumbnail, cachedBitmap, syncBitmap, cachedEntry, requestSizePx, compactRequest) {
        if (uri.isBlank() || deferLoading || cachedBitmap != null || syncBitmap != null) null
        else if (thumbnail) LocalArtworkThumbnail(uri).request(context)
        else {
            ImageRequest.Builder(context)
                .data(uri)
                .apply { cachedEntry?.key?.let { placeholderMemoryCacheKey(it) } }
                .apply { if (requestSizePx != null) size(requestSizePx) }
                .apply { if (compactRequest) precision(Precision.INEXACT) }
                .build()
        }
    }
    // 同步直出或已有来源封面缓存时，hero 封面在首帧就存在：直接告诉转场封面已就绪，
    // 页面内容可以从 4% 进度开始淡入，不必等到 34% 兜底点（与 v41 的时序一致）。
    LaunchedEffect(syncBitmap, heroPlaceholderBitmap, deferInSeamlessLite) {
        if (!deferInSeamlessLite && (syncBitmap != null || heroPlaceholderBitmap != null)) {
            markSeamlessHeroReady?.invoke()
        }
    }
    // 同步直出不会触发 AsyncImage 的 onSuccess，自适应封面要在这里补登记一次宽高比。
    LaunchedEffect(syncBitmap, adapt) {
        if (adapt && syncBitmap != null) {
            recordCoverAspectRatio(uri, syncBitmap.width.toFloat(), syncBitmap.height.toFloat())
                ?.let { measuredRatio = it }
        }
    }
    val smoothCards = LocalSmoothCornerCards.current
    val effectiveShape = shape ?: if (circular) CircleShape else if (smoothCards && cornerRadius > 0.dp) {
        AuraSmoothRoundedCornerShape(cornerRadius)
    } else RoundedCornerShape(cornerRadius)
    // 歌单 Hero 封面就在页面树内作为共享元素参与一镜展开：不再登记独立 hero 层，
    // 避免离屏纹理与独立层坐标/裁剪不一致时把占位背景露成蓝色矩形。
    var asyncLoaded by remember(uri, request) { mutableStateOf(false) }
    var fadeEntered by remember(uri, fadeInOnLoad) { mutableStateOf(!fadeInOnLoad) }
    LaunchedEffect(uri, fadeInOnLoad) {
        if (fadeInOnLoad && !fadeEntered) {
            delay(16)
            fadeEntered = true
        }
    }
    val imageReady = cachedBitmap != null || syncBitmap != null || asyncLoaded
    val fadeEnabled = fadeInOnLoad && LocalSeamlessSettled.current
    val imageAlpha by animateFloatAsState(
        targetValue = if (!fadeEnabled || !fadeEntered || imageReady) 1f else 0f,
        animationSpec = tween(240, easing = FastOutSlowInEasing),
        label = "artworkFadeIn",
    )
    val imageModifier = Modifier.fillMaxSize().graphicsLayer { alpha = imageAlpha }
    val placeholder = placeholderColor?.let { SolidColor(it) }
        ?: Brush.linearGradient(listOf(MiuixTheme.colorScheme.primaryContainer, MiuixTheme.colorScheme.surfaceContainer))
    val cardModifier = (if (adapt) Modifier.fitCoverAspectRatio(aspectRatio) else Modifier.fillMaxSize())
        .clip(effectiveShape)
        .background(placeholder)
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(cardModifier, contentAlignment = Alignment.Center) {
            if (cachedBitmap != null) {
                Image(
                    bitmap = remember(cachedBitmap) { cachedBitmap.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier,
                )
            } else if (syncBitmap != null) {
                Image(
                    bitmap = remember(syncBitmap) { syncBitmap.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = imageModifier,
                )
            } else {
                Text("♫", fontSize = 28.sp, color = MiuixTheme.colorScheme.primary.copy(alpha = .7f))
                if (request != null) AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = { state ->
                        asyncLoaded = true
                        if (!deferInSeamlessLite) {
                            seamlessInvalidate?.invoke()
                            markSeamlessHeroReady?.invoke()
                        }
                        if (adapt) {
                            recordCoverAspectRatio(
                                uri,
                                state.result.image.width.toFloat(),
                                state.result.image.height.toFloat(),
                            )?.let { measuredRatio = it }
                        }
                    },
                    modifier = imageModifier,
                )
            }
        }
    }
}

private fun durationText(ms: Long): String = "${ms / 60000}:${(ms / 1000 % 60).toString().padStart(2, '0')}"

internal fun Song.shouldShowVipBadge(settings: btm.m.auraplayer.data.Appearance): Boolean =
    cloud && vip && when (provider) {
        btm.m.auraplayer.data.PROVIDER_QQ -> settings.qqShowVipBadge
        btm.m.auraplayer.data.PROVIDER_KUGOU -> settings.kugouShowVipBadge
        btm.m.auraplayer.data.PROVIDER_SODA -> settings.sodaShowVipBadge
        btm.m.auraplayer.data.PROVIDER_BODIAN -> settings.bodianShowVipBadge
        btm.m.auraplayer.data.PROVIDER_KUWO -> settings.kuwoShowVipBadge
        else -> settings.neteaseShowVipBadge
    }

@Composable
internal fun SongVipBadge(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Image(
        painter = painterResource(R.drawable.ic_vip_badge),
        contentDescription = "VIP",
        modifier = modifier.width(26.dp).height(13.5.dp),
        colorFilter = ColorFilter.tint(tint),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    model: AuraViewModel,
    onClick: () -> Unit,
    onLongAction: (() -> Unit)? = null,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    showDragHandle: Boolean = false,
    onLongPress: (() -> Unit)? = null,
    dragHandleModifier: Modifier = Modifier,
    outerVerticalPadding: Dp = 2.dp,
    useLocalThumbnail: Boolean = false,
) {
    val layout = LocalAuraLayout.current
    val artworkSize = if (layout.tablet) 48.dp else 44.dp
    // 列表小封面只展示 44~48dp，按布局尺寸的约 82% 采样已足够清晰，又能明显减少云封面的解码与位图内存。
    val rowArtworkRequestPx = with(LocalDensity.current) {
        (artworkSize.toPx() * 0.82f).roundToInt().coerceIn(96, 160)
    }
    val openActions = LocalSongActions.current
    val backdrop = LocalToolbarBackdrop.current
    val haptics = LocalHapticFeedback.current
    val isCurrent = model.current?.key == song.key
    val showVip = model.showVipBadge(song)

    @Composable
    fun NowPlayingMarker(tint: Color) {
        if (!isCurrent) return
        Row(verticalAlignment = Alignment.CenterVertically) {
            PlayingEqualizerBars(playing = model.playing, tint = tint)
            Spacer(Modifier.width(5.dp))
        }
    }
    val rowInteraction = remember { MutableInteractionSource() }
    val rowPressModifier = Modifier.pressScaleInDraw(rowInteraction)
    val rowInteractionModifier = if (onLongPress != null && !selectionMode) {
        Modifier.combinedClickable(
            interactionSource = rowInteraction,
            indication = null,
            onClick = onClick,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongPress()
            },
        )
    } else {
        Modifier.clickable(interactionSource = rowInteraction, indication = null, onClick = onClick)
    }

    @Composable
    fun RowArtwork() {
        Artwork(
            song.artwork,
            Modifier.size(artworkSize),
            cornerRadius = ListArtworkCornerRadius,
            useMemoryPlaceholderScan = false,
            useLocalThumbnail = useLocalThumbnail,
            requestSizePx = rowArtworkRequestPx,
            compactRequest = true,
        )
    }

    @Composable
    fun SelectionLeading() {
        AnimatedVisibility(
            visible = selectionMode,
            enter = expandHorizontally(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.Start) +
                fadeIn(AuraMotion.scaledTween(200)) +
                scaleIn(AuraMotion.scaledTween(240), initialScale = 0.78f),
            exit = shrinkHorizontally(tween(220, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start) +
                fadeOut(tween(160)) +
                scaleOut(AuraMotion.scaledTween(220), targetScale = 0.78f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AuraCheckbox(
                    checked = selected,
                    onCheckedChange = onClick,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
            }
        }
    }

    @Composable
    fun TrailingActions(buttonSize: Dp, iconSize: Dp, moreTint: Color, dragTint: Color) {
        AnimatedVisibility(
            visible = !selectionMode,
            enter = expandHorizontally(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.End) +
                fadeIn(AuraMotion.scaledTween(200)) +
                scaleIn(AuraMotion.scaledTween(240), initialScale = 0.8f),
            exit = shrinkHorizontally(tween(200, easing = FastOutSlowInEasing), shrinkTowards = Alignment.End) +
                fadeOut(tween(160)) +
                scaleOut(AuraMotion.scaledTween(200), targetScale = 0.8f),
        ) {
            IconButton(onClick = { openActions(SongActionRequest(song, backdrop, onLongAction)) }, modifier = Modifier.size(buttonSize)) {
                Image(AuraMoreHorizontalIcon, tr("more", "更多"), Modifier.size(iconSize), colorFilter = ColorFilter.tint(moreTint))
            }
        }
        if (showDragHandle) {
            AnimatedVisibility(
                visible = selectionMode,
                enter = expandHorizontally(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.End) +
                    fadeIn(AuraMotion.scaledTween(200)) +
                    scaleIn(AuraMotion.scaledTween(240), initialScale = 0.8f),
                exit = shrinkHorizontally(tween(200, easing = FastOutSlowInEasing), shrinkTowards = Alignment.End) +
                    fadeOut(tween(160)) +
                    scaleOut(AuraMotion.scaledTween(200), targetScale = 0.8f),
            ) {
                Box(
                    modifier = Modifier
                        .size(buttonSize)
                        .clip(CircleShape)
                        .then(dragHandleModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        imageVector = AuraDragHandleIcon,
                        contentDescription = tr("drag_to_reorder", "拖动排序"),
                        modifier = Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(dragTint),
                    )
                }
            }
        }
    }

    when (LocalAppUiStyle.current) {
        AppUiStyle.ONE -> {
            val palette = rememberActiveOneUiPalette()
            val targetBg = when {
                selectionMode && selected -> Color(palette.chip).copy(alpha = 0.86f)
                isCurrent -> Color(palette.chip).copy(alpha = 0.72f)
                else -> Color.Transparent
            }
            val rowBg by animateColorAsState(targetBg, AuraMotion.scaledTween(180), label = "oneRowBg")
            val titleColor = if (isCurrent) Color(palette.accentDeep) else Color(palette.text)
            val subColor = Color(palette.subText)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = outerVerticalPadding)
                    .then(rowPressModifier)
                    .clip(RoundedCornerShape(16.dp))
                    .background(rowBg)
                    .then(rowInteractionModifier)
                    .padding(vertical = 7.dp, horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionLeading()
                RowArtwork()
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NowPlayingMarker(Color(palette.accentDeep))
                        Text(
                            song.title.ifBlank { tr("unknown_title", "未命名歌曲") },
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 15.5.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = titleColor,
                        )
                    }
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (showVip) SongVipBadge(Color(palette.accentDeep))
                        Text(
                            "${song.artist} · ${song.album}",
                            fontSize = 13.sp,
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(durationText(song.duration), fontSize = 12.sp, color = subColor)
                    TrailingActions(
                        buttonSize = 40.dp,
                        iconSize = 20.dp,
                        moreTint = if (isCurrent) Color(palette.accentDeep) else subColor,
                        dragTint = subColor,
                    )
                }
            }
            return
        }
        AppUiStyle.MATERIAL -> {
            val scheme = rememberActiveExpressiveScheme()
            val targetBg = when {
                selectionMode && selected -> scheme.primaryContainer.copy(alpha = 0.52f)
                isCurrent -> scheme.secondaryContainer
                else -> Color.Transparent
            }
            val rowBg by animateColorAsState(targetBg, AuraMotion.scaledTween(180), label = "materialRowBg")
            val titleColor = if (isCurrent) scheme.onSecondaryContainer else scheme.onSurface
            val subColor = if (isCurrent) scheme.onSecondaryContainer.copy(alpha = 0.78f) else scheme.onSurfaceVariant
            val vipTint = if (isCurrent) scheme.onSecondaryContainer else scheme.primary
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = outerVerticalPadding)
                    .then(rowPressModifier)
                    .clip(RoundedCornerShape(18.dp))
                    .background(rowBg)
                    .then(rowInteractionModifier)
                    .padding(vertical = 6.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SelectionLeading()
                RowArtwork()
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        NowPlayingMarker(scheme.primary)
                        Text(
                            song.title.ifBlank { tr("unknown_title", "未命名歌曲") },
                            modifier = Modifier.weight(1f, fill = false),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 15.5.sp,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                            color = titleColor,
                        )
                    }
                    Row(
                        modifier = Modifier.padding(top = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        if (showVip) SongVipBadge(vipTint)
                        Text(
                            "${song.artist} · ${song.album}",
                            fontSize = 13.sp,
                            color = subColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(durationText(song.duration), fontSize = 12.sp, color = subColor)
                    TrailingActions(
                        buttonSize = 40.dp,
                        iconSize = 20.dp,
                        moreTint = if (isCurrent) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
                        dragTint = scheme.onSurfaceVariant,
                    )
                }
            }
            return
        }
        AppUiStyle.HYPER -> Unit
    }
    val hyperTargetBg = if (selectionMode && selected) {
        MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.38f)
    } else {
        Color.Transparent
    }
    val hyperRowBg by animateColorAsState(hyperTargetBg, AuraMotion.scaledTween(180), label = "hyperRowBg")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = outerVerticalPadding)
            .then(rowPressModifier)
            .clip(RoundedCornerShape(12.dp))
            .background(hyperRowBg)
            .then(rowInteractionModifier)
            .padding(vertical = 5.5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SelectionLeading()
        RowArtwork()
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                NowPlayingMarker(MiuixTheme.colorScheme.primary)
                Text(song.title.ifBlank { tr("unknown_title", "未命名歌曲") }, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface)
            }
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (showVip) SongVipBadge(MiuixTheme.colorScheme.primary)
                Text("${song.artist} · ${song.album}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(durationText(song.duration), style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            TrailingActions(
                buttonSize = 44.dp,
                iconSize = 22.dp,
                moreTint = MiuixTheme.colorScheme.primary,
                dragTint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
fun SectionTitle(title: String) { Text(title, style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold) }

/**
 * 歌单详情追加分页专用：只记录云歌单原始顺序里新追加的歌曲键。
 * 揭示序号在 onTracks 里就按当前展示列表的从上到下顺序预分配，不依赖 Lazy 组合/回收顺序；
 * 即使默认倒序让新页插到列表前部、列表从下往上补组合，屏幕上的新行仍按从上到下错峰揭示。
 * 首屏已有数据或刷新重排只重建基线，不播放揭示动画。序号有有效期，快速滑到的旧页不会补播。
 */
internal class PlaylistAppendRevealTracker(
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val known = HashSet<String>()
    private val pending = HashMap<String, Int>()
    private var expiresAt = 0L
    private var initialized = false

    fun onTracks(tracks: List<Song>) {
        if (pending.isNotEmpty() && now() > expiresAt) pending.clear()
        if (!initialized) {
            initialized = true
            tracks.forEach { known.add(it.key) }
            return
        }
        if (tracks.isEmpty()) {
            known.clear(); pending.clear()
            return
        }
        if (tracks.size <= known.size) {
            known.clear(); tracks.mapTo(known) { it.key }; pending.clear()
            return
        }
        // 先只收集新增键，不构建整份当前键集合；若 「旧键数 + 新增键数 ≠ 当前曲目数」，
        // 说明存在删除/替换/重排，重新建立基线。这样 700 首大歌单翻页追加是 O(n) 无大分配。
        val additions = ArrayList<String>(4)
        for (song in tracks) {
            if (song.key !in known) additions.add(song.key)
        }
        if (known.size + additions.size != tracks.size) {
            known.clear(); tracks.mapTo(known) { it.key }; pending.clear()
            return
        }
        additions.forEachIndexed { index, key ->
            known.add(key)
            // 直接按展示列表顺序固定序号：默认倒序时新页会 prepend，但屏幕顶部行仍先出现。
            pending[key] = index.coerceIn(0, 8)
        }
        if (additions.isNotEmpty()) expiresAt = now() + 1800L
    }

    fun consumeOrder(key: String): Int {
        if (pending.isEmpty()) return -1
        if (now() > expiresAt) {
            pending.clear()
            return -1
        }
        return pending.remove(key) ?: -1
    }
}

/** 歌单详情新增行动效：淡入并从下方轻微上浮，按追加顺序逐条错峰；AOD 下直接静态显示。 */
@Composable
private fun Modifier.playlistAppendReveal(songKey: String, order: Int): Modifier {
    val initialOrder = remember(songKey) { order.coerceIn(-1, 8) }
    if (initialOrder < 0 || LocalStaticAod.current || LocalReduceMotion.current) return this
    val progress = remember(songKey) { Animatable(0f) }
    LaunchedEffect(songKey) {
        val wait = initialOrder * AuraMotion.StaggerStepMs
        if (wait > 0) delay(wait)
        progress.animateTo(1f, tween(AuraMotion.RevealMs, easing = AuraMotion.StandardEasing))
    }
    return graphicsLayer {
        val p = progress.value
        alpha = p
        translationY = (1f - p) * AuraMotion.RevealRiseDp.dp.toPx()
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun LazyListScope.songRows(
    tracks: List<Song>,
    model: AuraViewModel,
    columns: Int,
    horizontalPadding: Dp = 0.dp,
    onRemove: ((Song) -> Unit)? = null,
    onRemoveAllowed: ((Song) -> Boolean)? = null,
    onPlay: ((Int) -> Unit)? = null,
    selectionMode: Boolean = false,
    selectedKeys: Set<String> = emptySet(),
    onToggleSelect: ((Song) -> Unit)? = null,
    onLongPress: ((Song) -> Unit)? = null,
    revealOrderFor: ((Song) -> Int)? = null,
    initialRevealOrderFor: ((Song) -> Int)? = null,
    showDividers: Boolean = false,
    // 本地 content 封面统一走 224px 采样 + 磁盘缩略图缓存；网络封面会自动忽略该开关。
    useLocalThumbnails: Boolean = true,
    swipeActionsEnabled: Boolean = false,
    onSwipeAction: ((Song, SongSwipeAction) -> Unit)? = null,
) {
    val rowCount = (tracks.size + columns - 1) / columns
    items(
        rowCount,
        key = { rowIndex ->
            val start = rowIndex * columns
            val end = minOf(start + columns, tracks.size)
            buildString {
                append("row:")
                for (i in start until end) {
                    if (i > start) append('|')
                    append(tracks[i].key)
                }
            }
        },
        contentType = { "song_row" },
    ) { rowIndex ->
        val start = rowIndex * columns
        val end = (start + columns).coerceAtMost(tracks.size)
        val firstSong = tracks[start]
        val rowInitialOrder = if (start < end) initialRevealOrderFor?.invoke(firstSong) ?: -1 else -1
        // 落地首屏渐显挂在整行容器上，让分隔线和歌曲一起浮出；分页追加仍按单曲原有节奏揭示。
        Column(
            Modifier
                .fillMaxWidth()
                .animateItem()
                .playlistAppendReveal("initial-row:${firstSong.key}", rowInitialOrder),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for (index in start until end) {
                    val song = tracks[index]
                    val revealOrder = revealOrderFor?.invoke(song) ?: -1
                    Box(Modifier.weight(1f).playlistAppendReveal(song.key, revealOrder)) {
                        val rowContent: @Composable () -> Unit = {
                            SongRow(
                                song = song,
                                model = model,
                                onClick = {
                                    if (selectionMode && onToggleSelect != null) onToggleSelect(song)
                                    else if (onPlay != null) onPlay(index)
                                    // 设置里可切换"单击只播这一首"，默认保持整张歌单入队。
                                    else model.playFromListTap(tracks, index)
                                },
                                onLongAction = onRemove?.takeIf { onRemoveAllowed?.invoke(song) != false }?.let { { it(song) } },
                                selectionMode = selectionMode,
                                selected = song.key in selectedKeys,
                                showDragHandle = false,
                                onLongPress = onLongPress?.let { { it(song) } },
                                useLocalThumbnail = useLocalThumbnails,
                            )
                        }
                        if (swipeActionsEnabled && columns == 1 && !selectionMode && onSwipeAction != null) {
                            SwipeableSongRow(
                                enabled = true,
                                isFavorite = model.isFavorite(song),
                                onAction = { action -> onSwipeAction(song, action) },
                            ) { rowContent() }
                        } else {
                            rowContent()
                        }
                    }
                }
                repeat(columns - (end - start)) { Spacer(Modifier.weight(1f)) }
            }
            if (showDividers && columns == 1 && rowIndex < rowCount - 1) {
                PlaylistSongDivider(Modifier.padding(horizontal = horizontalPadding))
            }
        }
    }
}

@Composable
internal fun PermissionCard(onClick: () -> Unit) {
    SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(18.dp)) {
        Text(tr("permission_title", "让 Aura 找到你的音乐"), fontWeight = FontWeight.Bold)
        Text(tr("permission_summary", "授权读取音频后，歌曲、专辑和艺术家会自动出现在这里"), style = MiuixTheme.textStyles.body2,
            modifier = Modifier.padding(vertical = 10.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        GlassDialogButton(onClick, colors = ButtonDefaults.buttonColorsPrimary()) { Text(tr("grant_audio", "授权读取音乐")) }
    }
}

@Composable
fun SongsPage(
    model: AuraViewModel,
    padding: PaddingValues,
    requestPermission: () -> Unit,
    selectionMode: Boolean = false,
    selectedKeys: Set<String> = emptySet(),
    onEnterSelection: (Song) -> Unit = {},
    onToggleSelect: (Song) -> Unit = {},
    onOpenSecondary: (Int) -> Unit = {},
) {
    val songs = model.sortedSongs
    val columns = LocalAuraLayout.current.listColumns
    val listState = rememberLazyListState()
    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    var isFastScrolling by remember { mutableStateOf(false) }
    val effectivePadding = if (selectionMode) {
        PaddingValues(
            start = padding.calculateStartPadding(androidx.compose.ui.platform.LocalLayoutDirection.current),
            top = padding.calculateTopPadding(),
            end = padding.calculateEndPadding(androidx.compose.ui.platform.LocalLayoutDirection.current),
            bottom = padding.calculateBottomPadding() + 72.dp,
        )
    } else {
        padding
    }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshLibrary()
            snapshotFlow { model.scanning }.first { !it }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    val context = LocalContext.current
    val headerCount = if (model.hasPermission) 1 else 2
    var firstViewportReady by remember { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Use the smallest song cover to cover the viewport across all row styles.
        val viewportRows = (maxHeight / 44.dp).toInt().coerceIn(1, 40) + 1
        val prefetchRows = 6
        val fastScrollingState = rememberUpdatedState(isFastScrolling)
        val prefetchLimit = prefetchRows.coerceAtMost(4) * columns
        LaunchedEffect(songs, columns, headerCount, viewportRows, context) {
            if (songs.isEmpty()) return@LaunchedEffect
            fun songsInRows(startRow: Int, endRow: Int): List<Song> {
                val start = ((startRow - headerCount).coerceAtLeast(0) * columns).coerceAtMost(songs.size)
                val end = ((endRow - headerCount).coerceAtLeast(0) * columns).coerceAtMost(songs.size)
                return songs.subList(start, end)
            }

            if (!firstViewportReady) {
                val firstRow = listState.firstVisibleItemIndex
                LocalArtworkThumbnail.prefetchCached(
                    context,
                    songsInRows(firstRow, firstRow + viewportRows + prefetchRows),
                )
                firstViewportReady = true
            }

            var lastStart = listState.firstVisibleItemIndex
            snapshotFlow {
                val items = listState.layoutInfo.visibleItemsInfo
                items.firstOrNull()?.index?.let { it..items.last().index }
            }.collectLatest { visible ->
                if (visible == null) return@collectLatest
                // 拖滚动条时封面本来就不加载，预取没有意义，跳过可以避免和帧渲染抢 IO。
                if (fastScrollingState.value) return@collectLatest
                val before = songsInRows(visible.first - prefetchRows, visible.first)
                val afterStart = visible.last + 1
                val after = songsInRows(afterStart, afterStart + prefetchRows)
                val upcoming = if (visible.first < lastStart) before + after else after + before
                lastStart = visible.first
                LocalArtworkThumbnail.prefetchCached(context, upcoming, prefetchLimit)
            }
        }
        if (!firstViewportReady && (model.scanning || model.songs.isNotEmpty())) return@BoxWithConstraints

        CompositionLocalProvider(LocalFastScrolling provides isFastScrolling) {
            AuraPullToRefresh(
                isRefreshing = isRefreshing,
                onRefresh = { isRefreshing = true },
                modifier = Modifier.fillMaxSize(),
                pullToRefreshState = pullToRefreshState,
                contentPadding = effectivePadding,
                topAppBarScrollBehavior = LocalPageScroll.current,
                color = MiuixTheme.colorScheme.primary,
                refreshTexts = listOf(
                    tr("pull_to_refresh", "下拉刷新"),
                    tr("release_to_refresh", "松开刷新"),
                    tr("refreshing", "正在刷新…"),
                    tr("refresh_completed", "刷新完成"),
                ),
            ) {
                WheelLazyColumn(pageContentModifier(), state = listState, contentPadding = effectivePadding) {
        item("song_categories", contentType = "song_categories") {
            val bookmarkCount = remember(model.lyricBookmarks.revision) { model.lyricBookmarks.count() }
            val categoryItems = listOf(
                tr("albums", "专辑") to 0,
                tr("artists", "艺术家") to 1,
                tr("playback_lists", "播放列表") to 2,
                tr("lyric_bookmarks", "歌词收藏夹") to 3,
            )
            if (LocalAppUiStyle.current == AppUiStyle.ONE) {
                val palette = rememberActiveOneUiPalette()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categoryItems.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { (label, target) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color(palette.card))
                                        .clickable { onOpenSecondary(target) }
                                        .padding(horizontal = 10.dp, vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = Color(palette.accentDeep),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
                val scheme = rememberActiveExpressiveScheme()
                Column(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    categoryItems.chunked(2).forEach { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            rowItems.forEach { (label, target) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(scheme.secondaryContainer)
                                        .clickable { onOpenSecondary(target) }
                                        .padding(horizontal = 10.dp, vertical = 14.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = scheme.onSecondaryContainer,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    Column {
                        Preference(tr("albums", "专辑"), onClick = { onOpenSecondary(0) })
                        Preference(tr("artists", "艺术家"), onClick = { onOpenSecondary(1) })
                        Preference(tr("playback_lists", "播放列表"), onClick = { onOpenSecondary(2) })
                        Preference(
                            tr("lyric_bookmarks", "歌词收藏夹"),
                            summary = bookmarkCount.takeIf { it > 0 }?.let { tr("lyric_bookmarks_count_badge", "%d 条").format(it) },
                            onClick = { onOpenSecondary(3) },
                        )
                    }
                }
            }
        }
        if (!model.hasPermission) item { PermissionCard(requestPermission) }
        else if (model.songs.isEmpty()) item { Box(Modifier.fillMaxWidth().animateItem()) { EmptyState(tr("no_songs", "没有找到歌曲"), tr("check_filters", "请检查音乐权限、文件夹与筛选设置"), tr("rescan", "重新扫描"), { model.refreshLibrary() }) } }
                songRows(
                    tracks = songs,
                    model = model,
                    columns = columns,
                    selectionMode = selectionMode,
                    selectedKeys = selectedKeys,
                    onToggleSelect = onToggleSelect,
                    onLongPress = onEnterSelection,
                    useLocalThumbnails = true,
                )
                }
            }
        }
        LocalSongsFastScroller(
            listState = listState,
            songs = songs,
            sortOrder = model.songSort.order,
            columns = columns,
            headerCount = headerCount,
            currentPlayingKey = model.current?.key,
            contentPadding = effectivePadding,
            onDraggingChange = { isFastScrolling = it },
        )
    }
}

@Composable
internal fun DownloadedMusicPage(model: AuraViewModel, padding: PaddingValues) {
    val songs = model.downloadedSongs
    val columns = LocalAuraLayout.current.listColumns
    LaunchedEffect(Unit) { model.refreshDownloadedSongs() }
    WheelLazyColumn(pageContentModifier(), contentPadding = padding) {
        if (songs.isEmpty()) item { Box(Modifier.fillMaxWidth().animateItem()) { EmptyState(tr("no_downloaded_music", "暂无已下载的音乐"), tr("downloaded_music_hint", "下载完成的网易云音乐会出现在这里")) } }
        songRows(songs, model, columns)
    }
}

@Composable
fun CollectionTile(title: String, subtitle: String, art: String, modifier: Modifier = Modifier, circular: Boolean = false, foreground: Color = MiuixTheme.colorScheme.onSurface, onClick: () -> Unit) {
    val context = LocalContext.current
    val seamlessSource = rememberSeamlessCardSource(
        cornerRadius = if (circular) 999.dp else 16.dp,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
        // 按下就开始预取封面主色，展开落地时直接命中缓存，不用落地后再解码取色。
        onPress = { prefetchHomeBannerTheme(context, art) },
    )
    Column(modifier.clip(RoundedCornerShape(18.dp)).clickable { seamlessSource.runClick(onClick) }.padding(2.dp)) {
        // 列表卡片与歌单详情页头图统一按 512px 请求，Coil 内存缓存命中同一张图，展开时无需重新解码。
        Artwork(art, Modifier.fillMaxWidth().aspectRatio(1f).then(seamlessSource?.modifier ?: Modifier), circular, requestSizePx = PlaylistCoverRequestPx)
        Text(title, color = foreground, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 10.dp))
        Text(subtitle, style = MiuixTheme.textStyles.body2, maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = foreground.copy(alpha = .66f), modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
fun AlbumsArtistsPage(model: AuraViewModel, padding: PaddingValues, tab: Int) {
    val collections = remember(model.songs, tab) {
        if (tab == 0) model.songs.groupBy { "${it.volume}:${it.albumId}:${it.album}" }.map { (key, tracks) ->
            MusicCollection("album:$key", tracks.first().album, tracks.first().artist, tracks.sortedBy { it.track }, tracks.first().artwork)
        }.sortedBy { it.title }
        else model.songs.groupBy { "${it.volume}:${it.artistId}:${it.artist}" }.map { (key, tracks) ->
            MusicCollection("artist:$key", tracks.first().artist, "${tracks.size} ${tr("song_count", "首歌曲")}", tracks, tracks.first().artwork)
        }.sortedBy { it.title }
    }
    val layout = LocalAuraLayout.current
    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (collections.isEmpty()) item { Box(Modifier.fillMaxWidth().animateItem()) { EmptyState(tr("no_collections", "暂无内容"), tr("library_content_hint", "本地音乐会自动归类到这里")) } }
        items(collections.chunked(layout.gridColumns), key = { pair -> pair.joinToString("|") { it.key } }, contentType = { "collection_row" }) { pair ->
            Row(Modifier.fillMaxWidth().animateItem(), horizontalArrangement = Arrangement.spacedBy(if (layout.tablet) 12.dp else 14.dp)) {
                pair.forEach { collection -> CollectionTile(collection.title, collection.subtitle, collection.artwork, Modifier.weight(1f), tab == 1) { model.openCollection(collection) } }
                repeat(layout.gridColumns - pair.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

internal fun filterPlaylistSongs(songs: List<Song>, query: String): List<Song> {
    val terms = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (terms.isEmpty()) return songs
    return songs.filter { song ->
        terms.all { term ->
            song.title.contains(term, ignoreCase = true) ||
                song.artist.contains(term, ignoreCase = true) ||
                song.album.contains(term, ignoreCase = true) ||
                song.albumArtist.contains(term, ignoreCase = true)
        }
    }
}

internal fun shouldAutoLoadRemainingPlaylistTracks(
    searchActive: Boolean,
    hasMore: Boolean,
    loading: Boolean,
    failed: Boolean,
    accountRequiredMissing: Boolean = false,
): Boolean = searchActive && hasMore && !loading && !failed && !accountRequiredMissing

@Composable
internal fun PlaylistHeaderSearchBar(
    query: String,
    expanded: Boolean,
    onQueryChange: (String) -> Unit,
    onExpandedChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
    placeholder: String = tr("playlist_search_hint", "搜索歌单内歌曲、歌手或专辑"),
    /** 歌单封面铺到搜索框后方时为胶囊加更实的浅色玻璃底，保证深色文字可读。 */
    overHero: Boolean = false,
    /** 由封面上的搜索按钮主动唤出时递增，用于展开后立即聚焦并拉起键盘。 */
    focusRequestToken: Int = 0,
    /** 搜索胶囊在窗口中的位置，用于搜索按钮→搜索框的无缝位移/展开动画。 */
    onBarBounds: ((Rect) -> Unit)? = null,
    /** 无缝变形期间隐藏取消按钮的入场布局动画，保证搜索框目标宽度一次到位。 */
    animateCancel: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(expanded, focusRequestToken) {
        if (expanded) {
            withFrameNanos { }
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }
    if (LocalAppUiStyle.current == AppUiStyle.ONE) {
        val palette = rememberActiveOneUiPalette()
        val focusManager = LocalFocusManager.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalAuraLayout.current.pageMargin)
                .padding(top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .onGloballyPositioned { onBarBounds?.invoke(it.boundsInWindow()) }
                    .clip(CircleShape)
                    .background(if (overHero) Color(palette.cardAlt).copy(alpha = .94f) else Color(palette.cardAlt), CircleShape)
                    .clickable { if (!expanded) onExpandedChange(true) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    MiuixIcons.Symbol.Search.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = Color(palette.subText),
                )
                Spacer(Modifier.width(12.dp))
                BasicTextField(
                    value = query,
                    onValueChange = {
                        if (!expanded) onExpandedChange(true)
                        onQueryChange(it)
                    },
                    singleLine = true,
                    textStyle = MiuixTheme.textStyles.body1.copy(color = Color(palette.text)),
                    cursorBrush = SolidColor(Color(palette.accentDeep)),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        onSearch()
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    placeholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MiuixTheme.textStyles.body1,
                                    color = Color(palette.subText),
                                )
                            }
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                        Icon(MiuixIcons.Symbol.Close1.toImageVector(), tr("clear", "清空"), Modifier.size(18.dp), tint = Color(palette.subText))
                    }
                }
            }
            if (expanded || query.isNotEmpty()) {
                OneUiButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        onQueryChange("")
                        onExpandedChange(false)
                    },
                ) {
                    Text(tr("cancel", "取消"), fontSize = 13.5.sp)
                }
            }
        }
        return
    }
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        val focusManager = LocalFocusManager.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = LocalAuraLayout.current.pageMargin)
                .padding(top = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .onGloballyPositioned { onBarBounds?.invoke(it.boundsInWindow()) }
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh, CircleShape)
                    .clickable { if (!expanded) onExpandedChange(true) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    MiuixIcons.Symbol.Search.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = scheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                BasicTextField(
                    value = query,
                    onValueChange = {
                        if (!expanded) onExpandedChange(true)
                        onQueryChange(it)
                    },
                    singleLine = true,
                    textStyle = MiuixTheme.textStyles.body1.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(scheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        onSearch()
                    }),
                    modifier = Modifier.weight(1f).focusRequester(focusRequester),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (query.isEmpty()) {
                                Text(
                                    placeholder,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MiuixTheme.textStyles.body1,
                                    color = scheme.onSurfaceVariant,
                                )
                            }
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(32.dp)) {
                        Icon(MiuixIcons.Symbol.Close1.toImageVector(), tr("clear", "清空"), Modifier.size(18.dp), tint = scheme.onSurfaceVariant)
                    }
                }
            }
            if (expanded || query.isNotEmpty()) {
                MaterialExpressiveButton(
                    onClick = {
                        focusManager.clearFocus()
                        keyboard?.hide()
                        onQueryChange("")
                        onExpandedChange(false)
                    },
                ) {
                    Text(tr("cancel", "取消"), fontSize = 13.5.sp)
                }
            }
        }
        return
    }
    val scheme = MiuixTheme.colorScheme
    val shape = remember { Capsule(RoundedCornerStyle.Continuous) }
    val focusManager = LocalFocusManager.current
    val animationScope = rememberCoroutineScope()
    val highlight = remember(animationScope) {
        InteractiveHighlight(animationScope) { size, offset ->
            Offset(offset.x.coerceIn(0f, size.width), offset.y.coerceIn(0f, size.height))
        }
    }
    val searchActive = expanded || query.isNotEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 8.dp)
            .height(CouiSearchBarDefaults.height)
            .padding(horizontal = CouiSearchBarDefaults.horizontalMargin),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(CouiSearchBarDefaults.surfaceHeight)
                .onGloballyPositioned { onBarBounds?.invoke(it.boundsInWindow()) }
                .clip(shape)
                .playlistHeaderSearchSurface(shape, overHero)
                .then(highlight.gestureModifier)
                .then(highlight.modifier)
                .clickable(interactionSource = null, indication = null) {
                    if (!expanded) onExpandedChange(true)
                    focusRequester.requestFocus()
                    keyboard?.show()
                }
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                contentDescription = null,
                modifier = Modifier.size(CouiSearchBarDefaults.iconSize),
                tint = scheme.onSurfaceVariantSummary,
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = {
                    if (!expanded) onExpandedChange(true)
                    onQueryChange(it)
                },
                singleLine = true,
                textStyle = MiuixTheme.textStyles.body1.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(scheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = {
                    focusManager.clearFocus()
                    keyboard?.hide()
                    onSearch()
                }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (query.isEmpty()) {
                            Text(
                                text = placeholder,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MiuixTheme.textStyles.body1,
                                color = scheme.onSurfaceVariantSummary,
                            )
                        }
                        inner()
                    }
                },
            )
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Close1.toImageVector(),
                        contentDescription = tr("clear", "清空"),
                        modifier = Modifier.size(18.dp),
                        tint = scheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                Spacer(Modifier.width(8.dp))
            }
        }
        AnimatedVisibility(
            visible = searchActive,
            enter = if (animateCancel) {
                fadeIn(AuraMotion.scaledTween(220)) + expandHorizontally(expandFrom = Alignment.End)
            } else {
                EnterTransition.None
            },
            exit = if (animateCancel) {
                fadeOut(AuraMotion.scaledTween(180)) + shrinkHorizontally(shrinkTowards = Alignment.End)
            } else {
                ExitTransition.None
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(CouiSearchBarDefaults.cancelGap))
                Box(
                    modifier = Modifier
                        .height(CouiSearchBarDefaults.surfaceHeight)
                        .clip(shape)
                        .playlistHeaderSearchSurface(shape, overHero)
                        .clickable {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            onQueryChange("")
                            onExpandedChange(false)
                        }
                        .padding(horizontal = CouiSearchBarDefaults.cancelPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tr("cancel", "取消"),
                        color = scheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun Modifier.playlistHeaderSearchSurface(shape: Capsule, overHero: Boolean = false): Modifier {
    val backdrop = LocalToolbarBackdrop.current
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val colorStyle = LocalAppInterfaceStyle.current == AppInterfaceStyle.COLOR
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    val surfaceTint = when {
        LocalAuraColorStyle.current.isDynamicEnabled || usesHyperGlass() ->
            lerp(scheme.surfaceContainer, scheme.primaryContainer, if (dark) .22f else .16f)
        dark -> Color(0xFF242424)
        else -> Color(0xFFF5F5F5)
    }
    if (backdrop == null || !advancedMaterial || !isRuntimeShaderSupported()) {
        val alpha = when {
            overHero -> .94f
            advancedMaterial -> .92f
            else -> 1f
        }
        return background(surfaceTint.copy(alpha = alpha), shape)
    }
    val tintAlpha = when {
        overHero -> if (usesMochiGlass()) .62f else .76f
        usesMochiGlass() -> if (colorStyle) .32f else .26f
        colorStyle -> .62f
        else -> .58f
    }
    val collapsed = LocalToolbarCollapsed.current
    val tokenShadow = SearchMaterialTokens.shadow(SearchMaterialTokens.Toolbar, dark)
    // 歌单页搜索框叠在封面/hero 上时只保留很轻的贴边阴影：原折叠态加重的阴影会在浅色背景上
    // 形成一圈明显的灰黑光晕，和 Sonify 式干净搜索胶囊不符，也会在搜索展开/收起时显得脏。
    val searchShadow = if (overHero) {
        tokenShadow.copy(
            alpha = tokenShadow.alpha * .32f,
            radius = tokenShadow.radius * .55f,
        )
    } else {
        tokenShadow.copy(
            alpha = tokenShadow.alpha + collapsed() * .18f,
        )
    }
    return materialSurfaceShadow(shape, searchShadow)
        .drawAppGlassBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur((if (colorStyle) 14.dp else 4.dp).toPx())
            lens(
                10.dp.toPx(),
                (if (colorStyle) 0.dp else 24.dp).toPx(),
                depthEffect = true,
                chromaticAberration = !colorStyle,
            )
        },
        highlight = { Highlight.Default.copy(alpha = if (colorStyle) .82f else .65f) },
        shadow = null,
        onDrawSurface = { drawRect(surfaceTint.copy(alpha = tintAlpha)) },
    )
}

/**
 * 歌单页搜索按钮 → 顶栏搜索框的无缝位移/展开动画层。
 * 直接按屏幕坐标插值圆角矩形与图标位置，起始帧与封面上的圆形搜索按钮重合，结束帧与顶栏胶囊等宽等高；
 * 进度只在绘制/图层阶段读取，动画过程不触发整页重组。
 */
@Composable
internal fun PlaylistSearchMorphOverlay(
    from: Rect,
    target: Rect,
    progress: () -> Float,
    overlayAlpha: () -> Float = { 1f },
    accentOverride: Color? = null,
) {
    if (from.width <= 0f || target.width <= 0f) return
    val density = LocalDensity.current
    val scheme = MiuixTheme.colorScheme
    val heroAccent = accentOverride ?: scheme.primary
    val dark = scheme.surface.luminance() < .5f
    val surfaceTint = when {
        LocalAuraColorStyle.current.isDynamicEnabled || usesHyperGlass() ->
            lerp(scheme.surfaceContainer, scheme.primaryContainer, if (dark) .22f else .16f)
        dark -> Color(0xFF242424)
        else -> Color(0xFFF5F5F5)
    }
    val surfaceColor = surfaceTint.copy(alpha = if (dark) .86f else .92f)
    val heroContainer = heroAccent.copy(alpha = .16f)
    val iconSize = 22.dp
    val iconSizePx = with(density) { iconSize.toPx() }
    val targetIconInsetPx = with(density) {
        (if (LocalAppUiStyle.current == AppUiStyle.HYPER) 22.dp else 26.dp).toPx()
    }
    val iconBaseX = from.center.x - iconSizePx / 2f
    val iconBaseY = from.center.y - iconSizePx / 2f
    val targetIconX = target.left + targetIconInsetPx
    val targetIconY = target.top + target.height / 2f
    val iconBaseModifier = Modifier
        .offset { IntOffset(iconBaseX.roundToInt(), iconBaseY.roundToInt()) }
        .size(iconSize)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = overlayAlpha().coerceIn(0f, 1f) }) {
    Canvas(Modifier.fillMaxSize()) {
        val p = progress().coerceIn(0f, 1f)
        val w = from.width + (target.width - from.width) * p
        val h = from.height + (target.height - from.height) * p
        val cx = from.center.x + (target.center.x - from.center.x) * p
        val cy = from.center.y + (target.center.y - from.center.y) * p
        val radius = h / 2f
        val topLeft = Offset(cx - w / 2f, cy - h / 2f)
        val size = Size(w, h)
        // 起始帧：与封面圆形搜索按钮同色；结束帧：接近顶栏玻璃搜索胶囊的底色，随后由真实搜索框淡入接棒。
        drawRoundRect(
            color = androidx.compose.ui.graphics.lerp(heroContainer, surfaceColor, p),
            topLeft = topLeft,
            size = size,
            cornerRadius = CornerRadius(radius, radius),
        )
        if (p > .08f) {
            drawRoundRect(
                color = Color.White.copy(alpha = (if (dark) .10f else .34f) * p),
                topLeft = topLeft,
                size = size,
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 0.8.dp.toPx()),
            )
        }
    }
    // 图标从圆形按钮中心滑到搜索框左侧；起始用按钮前景色，结束用搜索框图标色，交叉淡入淡出。
    val iconVector = MiuixIcons.Symbol.Search.toImageVector()
    Icon(
        imageVector = iconVector,
        contentDescription = null,
        tint = heroAccent,
        modifier = iconBaseModifier.graphicsLayer {
            val p = progress().coerceIn(0f, 1f)
            val cx = from.center.x + (targetIconX - from.center.x) * p
            val cy = from.center.y + (targetIconY - from.center.y) * p
            translationX = cx - from.center.x
            translationY = cy - from.center.y
            val s = 1f - .08f * p
            scaleX = s
            scaleY = s
            alpha = (1f - p).coerceIn(0f, 1f)
        },
    )
    Icon(
        imageVector = iconVector,
        contentDescription = null,
        tint = scheme.onSurfaceVariantSummary,
        modifier = iconBaseModifier.graphicsLayer {
            val p = progress().coerceIn(0f, 1f)
            val cx = from.center.x + (targetIconX - from.center.x) * p
            val cy = from.center.y + (targetIconY - from.center.y) * p
            translationX = cx - from.center.x
            translationY = cy - from.center.y
            val s = 1f - .08f * p
            scaleX = s
            scaleY = s
            alpha = p.coerceIn(0f, 1f)
        },
    )
    }
}

/**
 * Covers the strip that PullToRefresh opens above the playlist hero while the user pulls down.
 *
 * It lives *under* PullToRefresh so the refresh indicator stays on top, and it paints exactly one
 * copy of the artwork: the same blurred cover, bottom-aligned with the hero and scaled up so its
 * top edge reaches the window top. `PlaylistHeroHeader` hides its own backdrop as soon as this
 * layer is active, so the two never end up drawn together at different scales.
 */
@Composable
private fun PlaylistHeroStretchBackdrop(
    bannerTheme: HomeBannerTheme,
    pageTopWindow: State<Float>,
    heroTopWindow: State<Float>,
    heroHeightPx: State<Float>,
    modifier: Modifier = Modifier,
) {
    // 始终组合这层（高度为 0 时由 layout 收敛），避免首帧先 return、等 hero 测量回调后再组合一次。
    val heroHeight = heroHeightPx.value
    val heroHeightDp = with(LocalDensity.current) { heroHeight.toDp() }

    Box(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val gap = (heroTopWindow.value - pageTopWindow.value).coerceAtLeast(0f)
                val height = (gap + heroHeight).roundToInt()
                    .coerceIn(0, constraints.maxHeight)
                if (height == 0) {
                    layout(constraints.maxWidth, 0) {}
                } else {
                    val placeable = measurable.measure(
                        Constraints.fixed(constraints.maxWidth, height),
                    )
                    layout(constraints.maxWidth, height) { placeable.place(0, 0) }
                }
            }
            .clipToBounds(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(heroHeightDp)
                .graphicsLayer {
                    val gap = heroTopWindow.value - pageTopWindow.value
                    if (gap > 0.5f && size.height > 0f) {
                        alpha = 1f
                        val scale = (size.height + gap) / size.height
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        translationY = gap
                    } else {
                        alpha = 0f
                    }
                },
        ) {
            // 下拉拉伸区域不再绘制封面模糊纹理，直接使用歌单页的纯色主题背景。
            Box(Modifier.matchParentSize().background(bannerTheme.surfaceColor))
        }
    }
}

@Composable
private fun PlaylistSongDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(start = 56.dp),
        thickness = 0.6.dp,
        color = MiuixTheme.colorScheme.onSurface.copy(alpha = .08f),
    )
}

@Composable
private fun PlaylistHeroHeader(
    title: String,
    coverUri: String,
    metaText: String,
    bannerTheme: HomeBannerTheme,
    playEnabled: Boolean,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    /** null = 不显示收藏按钮；true/false = 已收藏/未收藏（仅酷狗的他人歌单）。 */
    collected: Boolean? = null,
    onToggleCollect: () -> Unit = {},
    /** 非空时在操作行显示圆形搜索按钮（Sonify 布局）。 */
    onSearch: (() -> Unit)? = null,
    /** 搜索态暂时隐藏其余操作按钮，只让圆形搜索按钮无缝变形为顶部搜索框。 */
    searchActive: Boolean = false,
    /** 搜索按钮在窗口中的位置，用于搜索按钮 → 搜索框的无缝位移动画。 */
    onSearchBounds: ((Rect) -> Unit)? = null,
    /** 滚出顶部时的 hero 退让进度（0=顶部，1=完全退让），只在绘制期读取以保持帧锁定。 */
    coverScroll: () -> Float = { 0f },
) {
    val adaptiveTextColors = rememberAdaptiveBannerTextColors(
        bannerUri = coverUri,
        bannerStyle = LocalBannerStyle.IMMERSIVE,
        styleConfig = LocalBannerStyleConfig(backgroundStyle = HomeBackgroundStyle.COLOR),
        bannerTheme = bannerTheme,
    )
    val titleColor = if (bannerTheme.isCustom) adaptiveTextColors.titleColor else MiuixTheme.colorScheme.onSurface
    val subtitleColor = if (bannerTheme.isCustom) adaptiveTextColors.subtitleColor else MiuixTheme.colorScheme.onSurfaceVariantSummary
    val accent = if (bannerTheme.isCustom) bannerTheme.accent else MiuixTheme.colorScheme.primary
    val onAccent = if (bannerTheme.isCustom) bannerTheme.onAccent else MiuixTheme.colorScheme.onPrimary
    val surfaceColor = bannerTheme.surfaceColor
    val collectScale by rememberFavoriteBounce(collected == true)
    val heroReveal = rememberSeamlessHeroReveal()
    val actionSqueeze by animateFloatAsState(
        targetValue = if (searchActive) 1f else 0f,
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "playActionSqueeze",
    )
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp
    val heroSinkPx = with(LocalDensity.current) { 78.dp.toPx() }
    val contentOverlap = 28.dp

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .background(surfaceColor),
    ) {
        val coverHeight = playlistHeroCoverHeight(maxWidth, screenHeight)
        // 全宽 1:1 大封面铺到状态栏/顶栏/搜索框下方，底部用连续渐隐直接溶入主题表面色。
        // 不再叠加预模糊倒影带：那层灰黑横带会把标题区和歌曲列表整体压低，也容易在浅色封面上显脏。
        Column(Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(coverHeight),
            ) {
                // 封面保持清晰且只跟随列表自然上移：不叠加实时模糊/缩放/下沉。
                Artwork(
                    coverUri,
                    Modifier.fillMaxSize(),
                    cornerRadius = 0.dp,
                    adaptIrregular = false,
                    deferInSeamlessLite = false,
                    fadeInOnLoad = true,
                    requestSizePx = PlaylistHeroCoverRequestPx,
                    placeholderColor = surfaceColor,
                )
                // 封面底部向主题底色渐隐，保留上方约一半清晰封面；末段完全落到 surfaceColor，
                // 与下方表面无硬接缝，也保证标题和操作区有足够对比度。
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(coverHeight * .48f)
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.28f to surfaceColor.copy(alpha = .12f),
                                0.55f to surfaceColor.copy(alpha = .52f),
                                0.80f to surfaceColor.copy(alpha = .90f),
                                1f to surfaceColor,
                            )
                        ),
                )
            }
        }

        // Sonify 风格：标题与 meta 居中落在封面底部渐隐区，操作行由「圆形随机 + 主播放胶囊 + 可选的圆形收藏」组成。
        // 一镜展开期间前景文字与按钮先隐藏，落地后再随 heroReveal 柔和上浮，封面单独完成共享元素形变。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = coverHeight - contentOverlap)
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp)
                .graphicsLayer {
                    val p = coverScroll().coerceIn(0f, 1f)
                    val t = ((p - .55f) / .40f).coerceIn(0f, 1f)
                    val scrollFade = 1f - t * t * (3f - 2f * t)
                    val reveal = heroReveal.value
                    alpha = scrollFade * reveal
                    translationY = -(1f - scrollFade) * heroSinkPx * .16f + (1f - reveal) * 18.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = title,
                fontSize = 26.sp,
                lineHeight = 32.sp,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(4.dp))
            MochiBlurCrossfade(
                targetState = metaText,
                transition = MochiBlurTransitions.Subtle,
                modifier = Modifier.fillMaxWidth(),
            ) { shownMeta ->
                Text(
                    text = shownMeta,
                    style = MiuixTheme.textStyles.body2,
                    color = subtitleColor,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(16.dp))
            // 刻意不用 backdrop 玻璃采样，避免在歌单页录制层内自引用导致部分机型进入时闪退。
            // 搜索态保留 52dp 高度，操作行向搜索按钮一侧挤压、轻微模糊并淡出，让位给顶部搜索框。
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .graphicsLayer {
                        val p = actionSqueeze
                        alpha = 1f - p * 0.94f
                        scaleX = 1f - p * 0.62f
                        scaleY = 1f - p * 0.10f
                        translationX = 42.dp.toPx() * p
                        transformOrigin = TransformOrigin(1f, 0.5f)
                    },
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val actionEnabled = !searchActive
                PlaylistHeroRoundButton(
                    iconRes = R.drawable.ic_player_shuffle,
                    description = tr("shuffle", "随机播放"),
                    container = accent.copy(alpha = .16f),
                    content = accent,
                    glowColor = accent,
                    enabled = playEnabled && actionEnabled,
                    onClick = onShuffle,
                )
                PlaylistHeroPillButton(
                    iconRes = R.drawable.ic_player_play,
                    iconSize = 20.dp,
                    label = tr("play", "播放"),
                    container = accent,
                    content = onAccent,
                    enabled = playEnabled && actionEnabled,
                    glowColor = accent,
                    modifier = Modifier.weight(1f),
                    onClick = onPlay,
                )
                if (collected != null) {
                    PlaylistHeroRoundButton(
                        description = if (collected) tr("uncollect_playlist", "取消收藏")
                        else tr("collect_playlist", "收藏歌单"),
                        container = if (collected) accent else accent.copy(alpha = .16f),
                        content = if (collected) onAccent else accent,
                        glowColor = accent,
                        enabled = actionEnabled,
                        customIcon = {
                            CollectStarIcon(
                                checked = collected,
                                tint = if (collected) onAccent else accent,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        scaleX = collectScale
                                        scaleY = collectScale
                                    },
                            )
                        },
                        onClick = onToggleCollect,
                    )
                }
                if (onSearch != null) {
                    PlaylistHeroRoundButton(
                        iconVector = MiuixIcons.Symbol.Search.toImageVector(),
                        description = tr("search", "搜索"),
                        container = accent.copy(alpha = .16f),
                        content = accent,
                        glowColor = accent,
                        enabled = actionEnabled,
                        onBounds = onSearchBounds,
                        onClick = onSearch,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlaylistHeroRoundButton(
    iconRes: Int? = null,
    iconVector: ImageVector? = null,
    description: String,
    container: Color,
    content: Color,
    glowColor: Color = container,
    enabled: Boolean = true,
    iconScale: Float = 1f,
    onBounds: ((Rect) -> Unit)? = null,
    customIcon: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .onGloballyPositioned { onBounds?.invoke(it.boundsInWindow()) }
            // 按下瞬间直接响应；光晕与高光按按钮自身轮廓（圆形 / 胶囊）绘制，所有 Hero 按钮共用同一反馈。
            .heroActionPress(
                glowColor = glowColor,
                pressScale = 1.08f,
                enabled = enabled,
                onClick = onClick,
            )
            .clip(CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        if (customIcon != null) {
            customIcon()
        } else {
            val iconModifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
            if (iconVector != null) {
                Icon(
                    imageVector = iconVector,
                    contentDescription = description,
                    modifier = iconModifier,
                    tint = content,
                )
            } else if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    contentDescription = description,
                    modifier = iconModifier,
                    colorFilter = ColorFilter.tint(content),
                )
            }
        }
    }
}

@Composable
private fun PlaylistHeroPillButton(
    iconRes: Int,
    iconSize: Dp,
    label: String,
    container: Color,
    content: Color,
    enabled: Boolean,
    glowColor: Color = container,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(52.dp)
            // 与圆形按钮共用同一按压反馈：同形胶囊光晕、白色高光与 1.08 弹簧放大完全统一。
            .heroActionPress(
                glowColor = glowColor,
                pressScale = 1.08f,
                enabled = enabled,
                onClick = onClick,
            )
            .clip(CircleShape)
            .alpha(if (enabled) 1f else 0.45f)
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                colorFilter = ColorFilter.tint(content),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                color = content,
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CollectionPage(
    model: AuraViewModel,
    padding: PaddingValues,
    collection: MusicCollection,
    cloud: CloudPlaylistContent?,
    searchQuery: String = "",
    searchExpanded: Boolean = false,
    onSearchOpen: (() -> Unit)? = null,
    /** 封面搜索按钮实时窗口位置，供页面级无缝变形动画使用。 */
    onSearchAnchorChanged: (Rect) -> Unit = {},
    /** 顶栏搜索框胶囊底部的窗口 Y 坐标；搜索展开后用于把首条歌曲对齐到搜索框下方。 */
    searchHeaderBottomProvider: () -> Float = { 0f },
    immersiveTopPadding: Dp = 0.dp,
    bannerTheme: HomeBannerTheme? = null,
    addToPlaylist: Boolean = false,
    onDismissAddToPlaylist: () -> Unit = {},
    sortOrder: SongSort = SongSort.DEFAULT,
    reverseOrder: Boolean = false,
    selectionMode: Boolean = false,
    selectedKeys: Set<String> = emptySet(),
    onEnterSelection: (Song) -> Unit = {},
    onToggleSelect: (Song) -> Unit = {},
    onResetSortToDefault: () -> Unit = {},
    providedRawTracks: List<Song>? = null,
    providedTracks: List<Song>? = null,
    providedFilteredTracks: List<Song>? = null,
    providedCoverUri: String? = null,
    active: Boolean = true,
) {
    // 落地前保持轻量：网络补拉/取色只在 entry.settled 且完整材质错峰挂载后启动，
    // 不和弹簧尾帧、离屏纹理释放、Alive 材质首次挂载撞在同一帧。
    val seamlessSettled = LocalSeamlessSettled.current
    val seamlessChromeReady = LocalSeamlessChromeReady.current
    val seamlessPageReady = seamlessSettled && seamlessChromeReady
    val revision = model.history.revision
    val localPlaylist = remember(collection.key, revision) { model.history.playlists().find { "playlist:${it.id}" == collection.key } }
    // 只在确实需要的分支里构建索引：云端歌单首帧不再对整个曲库做 associateBy，
    // 避免容器展开动画刚开始时在主轴丢一帧。DetailPage 已算好的列表优先复用，避免双份排序/过滤。
    val rawTracks = remember(providedRawTracks, localPlaylist, model.songs, cloud?.songs, collection.songs) {
        providedRawTracks ?: when {
            localPlaylist != null -> {
                val byKey = model.songs.associateBy { it.key }
                localPlaylist.songKeys.mapNotNull(byKey::get).distinctBy { it.key }
            }
            cloud?.songs != null -> cloud.songs.distinctBy { it.key }
            else -> {
                val visible = model.songs.mapTo(HashSet(model.songs.size)) { it.key }
                collection.songs.filter { it.cloud || it.key in visible }.distinctBy { it.key }
            }
        }
    }
    val tracks = remember(providedTracks, rawTracks, sortOrder, reverseOrder) {
        providedTracks ?: run {
            val sorted = sortOrder.applyToPlaylist(rawTracks)
            if (reverseOrder) sorted.reversed() else sorted
        }
    }
    val filtering = searchQuery.isNotBlank()
    val searchActive = filtering || searchExpanded
    // 空歌单兜底：云端页拿到 0 首但歌单本身有曲目（或加载失败）时，自动执行一次与下拉刷新等价的绕过缓存刷新。
    var emptyRecoveryDone by remember(collection.key) { mutableStateOf(false) }
    // 一镜展开期间不发起歌单首屏请求；落地后由这里补发，避免首屏响应在展开窗口里重组整页。
    LaunchedEffect(seamlessPageReady, cloud, cloud?.songs?.size, cloud?.loading, cloud?.failed, cloud?.hasMore) {
        val c = cloud ?: return@LaunchedEffect
        if (!seamlessPageReady) return@LaunchedEffect
        if (c.songs.isEmpty() && !c.loading && !c.failed && c.hasMore) {
            model.ensureCloudPlaylistLoaded(c)
        }
    }
    LaunchedEffect(seamlessPageReady, cloud, cloud?.songs?.size, cloud?.loading, cloud?.failed, cloud?.loadedAt) {
        // 一镜展开/收起期间不抢主线程和网络，落地并让界面空闲一拍后再触发补拉。
        if (!seamlessPageReady) return@LaunchedEffect
        delay(260)
        val c = cloud ?: return@LaunchedEffect
        if (!emptyRecoveryDone && !c.loading && c.songs.isEmpty() &&
            (c.failed || c.playlist.count > 0 || c.total > 0)) {
            emptyRecoveryDone = true
            model.refreshCloudContent(c)
        }
    }
    LaunchedEffect(seamlessPageReady, cloud, searchActive, cloud?.songs?.size, cloud?.loading, cloud?.hasMore, cloud?.failed, model.account != null) {
        if (!seamlessPageReady) return@LaunchedEffect
        // 只让出一帧给首屏布局/揭示动效，不再固定等 200ms，翻页衔接更跟手。
        withFrameNanos { }
        if (cloud != null && shouldAutoLoadRemainingPlaylistTracks(
                searchActive = searchActive,
                hasMore = cloud.hasMore,
                loading = cloud.loading,
                failed = cloud.failed,
                accountRequiredMissing = cloud.source == "playlist" &&
                    cloud.playlist.provider != PROVIDER_QQ &&
                    cloud.playlist.provider != PROVIDER_KUGOU &&
                    model.account == null,
            )
        ) {
            model.loadMoreCloudSongsFor(cloud)
        }
    }
    // 歌单页落地后顺序补拉剩余页，避免 700 首歌单长期只显示/播放前几十首。
    LaunchedEffect(seamlessPageReady, cloud, cloud?.songs?.size, cloud?.loading, cloud?.hasMore, cloud?.failed) {
        val c = cloud ?: return@LaunchedEffect
        if (!seamlessPageReady || c.loading || c.failed || !c.hasMore) return@LaunchedEffect
        if (c.source == "playlist") {
            // 逐页紧接着补拉，只按帧让出，避免 700 首歌单每翻一页白等 300ms。
            withFrameNanos { }
            model.loadMoreCloudSongsFor(c)
        }
    }
    val filteredTracks = remember(providedFilteredTracks, tracks, searchQuery) {
        providedFilteredTracks ?: filterPlaylistSongs(tracks, searchQuery)
    }
    val isLocalUserPlaylist = localPlaylist != null
    val isAggregateCollection = model.isAggregateCollectionKey(collection.key)
    val isOwnedCloudPlaylist = model.isOwnedNeteasePlaylist(cloud)
    val isOwnedKugouPlaylist = cloud?.takeIf { it.source == "playlist" }?.playlist?.let {
        it.provider == PROVIDER_KUGOU && model.isKugouOwnPlaylist(it)
    } == true
    val isOwnedQqPlaylist = model.isOwnedQqPlaylist(cloud)
    // 酷狗的他人歌单沿用云端收藏并镜像到聚合页；其他音源的他人歌单在聚合页本地收藏，
    // 不向官方发收藏请求（官方不支持或会改变收藏页语义）。
    val kugouCollectable = cloud?.playlist?.takeIf {
        it.provider == PROVIDER_KUGOU && it.specialType != 5 && !model.isKugouOwned(it) && it.remoteId.count { c -> c == '_' } >= 3
    }
    val aggregateCollectPlaylist = cloud?.playlist?.takeIf { playlist ->
        cloud.source == "playlist" && playlist.specialType != 5 &&
            !isOwnedCloudPlaylist && !isOwnedKugouPlaylist && !isOwnedQqPlaylist
    }
    val aggregatePlaylistKey = aggregateCollectPlaylist?.let { model.collectionKeyOf(it) }.orEmpty()
    val localCollectable = aggregateCollectPlaylist?.takeIf { kugouCollectable == null }
    val playlistCollectedState: Boolean? = when {
        kugouCollectable != null -> model.isKugouCollected(kugouCollectable.remoteId)
        localCollectable != null -> model.isAggregatePlaylistCollected(aggregatePlaylistKey)
        else -> null
    }
    val onPlaylistCollectToggle: () -> Unit = {
        if (kugouCollectable != null) {
            val target = !model.isKugouCollected(kugouCollectable.remoteId)
            model.toggleKugouCollect(kugouCollectable) { ok ->
                if (ok && model.settings.value.aggregateAutoCollectPlaylists) {
                    model.setAggregatePlaylistCollected(aggregatePlaylistKey, kugouCollectable, tracks, target)
                }
            }
        } else if (localCollectable != null) {
            model.toggleAggregatePlaylistCollect(aggregatePlaylistKey, localCollectable, tracks)
        }
    }
    val canReorder = !filtering && sortOrder == SongSort.DEFAULT && (isLocalUserPlaylist || isOwnedCloudPlaylist)

    val fallbackSongCover = remember(
        collection.artwork,
        cloud?.playlist?.artwork,
        cloud?.playlist?.specialType,
        tracks,
    ) {
        firstNonBlankSongArtwork(tracks)
    }
    LaunchedEffect(collection.key, fallbackSongCover) {
        if (fallbackSongCover.isNotBlank()) model.rememberPlaylistCoverUri(collection.key, fallbackSongCover)
    }
    val fallbackCoverUri = fallbackSongCover.ifBlank {
        val official = collection.artwork.ifBlank { cloud?.playlist?.artwork.orEmpty() }
        model.rememberedPlaylistCoverUri(collection.key).ifBlank { official }
    }
    val candidateCoverUri = providedCoverUri?.takeIf { it.isNotBlank() } ?: fallbackCoverUri
    var retainedCoverUri by remember(collection.key) { mutableStateOf("") }
    LaunchedEffect(candidateCoverUri) {
        if (candidateCoverUri.isNotBlank()) retainedCoverUri = candidateCoverUri
    }
    val coverUri = candidateCoverUri.ifBlank { retainedCoverUri }
    // 转场期间先跳过封面取色解码，真正落地并挂载完整材质后再补主题色，避免尾段抢帧；
    // 详情页直接使用取色结果，不做 420ms 九路颜色动画。
    val resolvedTheme = bannerTheme ?: rememberHomeBannerTheme(
        coverUri,
        enabled = seamlessPageReady,
        animate = false,
    )
    // 歌曲列表等展开动画真正落地（再多让一帧绘制）后再进入组合，避免一镜展开期间列表首屏
    // 组合/封面请求拖慢弹簧尾帧；普通进入（seamlessSettled 默认 true）首帧直接显示。
    var listContentVisible by remember(collection.key) { mutableStateOf(seamlessSettled) }
    LaunchedEffect(seamlessSettled, collection.key) {
        if (seamlessSettled) {
            if (!listContentVisible) {
                withFrameNanos { }
                listContentVisible = true
            }
        } else {
            listContentVisible = false
        }
    }
    // 取色完成或材质切换时通知转场重录纹理；收起/落地后 invalidator 自身会忽略。
    val seamlessInvalidate = LocalSeamlessContentInvalidator.current
    LaunchedEffect(resolvedTheme, seamlessSettled) {
        if (!seamlessSettled || resolvedTheme.isCustom) seamlessInvalidate?.invoke()
    }
    val listeningRank = cloud?.source == "rank"
    val rankByKey = remember(tracks, listeningRank) {
        if (listeningRank) tracks.mapIndexed { index, song -> song.key to (index + 1) }.toMap() else emptyMap()
    }
    val layout = LocalAuraLayout.current
    val pageMargin = layout.pageMargin
    val columns = layout.listColumns
    val listState = rememberLazyListState()
    val playlistReveal = remember(collection.key) { PlaylistAppendRevealTracker() }
    // 一镜展开期间不构建整份歌曲键集合：等落地后列表首屏组合完成两帧再建立分页揭示基线，
    // 避免大歌单 O(n) 初始化挤占转场尾帧与 hero 落地渐显；普通进入仍首帧同步建立。
    // 用非状态的布尔数组记录，基线建立后不触发整页重组，不打断首屏歌曲渐显动画。
    val playlistRevealReady = remember(collection.key) { booleanArrayOf(seamlessSettled) }
    val latestPlaylistTracks by rememberUpdatedState(tracks)
    LaunchedEffect(seamlessSettled, collection.key, cloud != null) {
        if (cloud == null || !seamlessSettled || playlistRevealReady[0]) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        playlistRevealReady[0] = true
        playlistReveal.onTracks(latestPlaylistTracks)
    }
    remember(collection.key, tracks, cloud != null) {
        // 必须用排序后的 tracks：新页歌曲按当前排序落入列表后，新行揭示序号按展示顺序领取。
        if (cloud != null && playlistRevealReady[0]) playlistReveal.onTracks(tracks)
        Unit
    }
    val playlistRevealOrder: ((Song) -> Int)? = remember(collection.key, cloud != null) {
        if (cloud != null) ({ song: Song -> playlistReveal.consumeOrder(song.key) }) else null
    }
    // 落地后的主题色动画会让本页每帧重组一次；时长是对全表求和，必须缓存，
    // 否则 700 首的歌单在动画期间每帧都要重新累加一遍。
    val countText = remember(filtering, filteredTracks.size, cloud?.total, tracks.size) {
        if (filtering) "${filteredTracks.size} / ${cloud?.total ?: tracks.size} ${tr("song_count", "首歌曲")}"
        else "${cloud?.total ?: tracks.size} ${tr("song_count", "首歌曲")}"
    }
    val durationText = remember(filtering, filteredTracks, tracks) {
        formatAlbumTotalDuration(if (filtering) filteredTracks else tracks)
    }
    val metaText = remember(countText, durationText) {
        listOfNotNull(countText, durationText).joinToString(" · ")
    }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val auraApp = LocalContext.current.applicationContext as AuraApplication
    val nowPlayingConfig by auraApp.nowPlaying.state.collectAsStateWithLifecycle()
    val songRowSwipeEnabled = nowPlayingConfig.songRowSwipeActions && !selectionMode && !searchActive
    // 左右滑只执行快捷操作本身：不弹 Toast，也不提供撤销胶囊。
    fun performSongSwipe(song: Song, action: SongSwipeAction) {
        when (action) {
            SongSwipeAction.Favorite -> model.toggleFavorite(song)
            SongSwipeAction.PlayNext -> model.requestPlayNext(song)
        }
    }
    var orderedTracks by remember(collection.key) { mutableStateOf(filteredTracks) }
    var draggingKey by remember(collection.key) { mutableStateOf<String?>(null) }
    var dragSource by remember(collection.key) { mutableStateOf<String?>(null) }
    var draggingOffsetY by remember(collection.key) { mutableFloatStateOf(0f) }
    var settlingKey by remember(collection.key) { mutableStateOf<String?>(null) }
    val settlingOffset = remember(collection.key) { Animatable(0f) }

    LaunchedEffect(filteredTracks) {
        if (draggingKey == null && settlingKey != null && orderedTracks != filteredTracks) {
            settlingKey = null
            orderedTracks = filteredTracks
        }
    }
    LaunchedEffect(selectionMode, canReorder) {
        if (!selectionMode || !canReorder) {
            draggingKey = null
            dragSource = null
            draggingOffsetY = 0f
            settlingKey = null
            settlingOffset.snapTo(0f)
        }
    }

    val currentTracks by rememberUpdatedState(orderedTracks)
    val currentFilteredTracks by rememberUpdatedState(filteredTracks)
    val currentLocalPlaylist by rememberUpdatedState(localPlaylist)
    val currentCloud by rememberUpdatedState(cloud)
    val currentSortOrder by rememberUpdatedState(sortOrder)

    val scrollContext = LocalContext.current
    val toastContext = LocalContext.current

    var containerWindowPos by remember { mutableStateOf(Offset.Zero) }
    var activeSlotWindowPos by remember { mutableStateOf(Offset.Zero) }
    var activeSlotWidthPx by remember { mutableIntStateOf(0) }

    LaunchedEffect(draggingKey) {
        val key = draggingKey ?: return@LaunchedEffect
        val topEdgePx = with(density) { 120.dp.toPx() }
        val bottomEdgePx = with(density) { 120.dp.toPx() }
        val maxStepPx = with(density) { 20.dp.toPx() }
        while (draggingKey == key) {
            val viewportHeight = listState.layoutInfo.viewportSize.height.toFloat()
            if (viewportHeight > 0f && activeSlotWidthPx > 0) {
                val relTop = activeSlotWindowPos.y - containerWindowPos.y + draggingOffsetY
                val relBottom = relTop + with(density) { 64.dp.toPx() }
                val scrollDelta = when {
                    relTop < topEdgePx -> {
                        val f = ((topEdgePx - relTop) / topEdgePx).coerceIn(0f, 1f)
                        -(0.12f + 0.88f * f * f) * maxStepPx
                    }
                    relBottom > viewportHeight - bottomEdgePx -> {
                        val f = ((relBottom - (viewportHeight - bottomEdgePx)) / bottomEdgePx).coerceIn(0f, 1f)
                        (0.12f + 0.88f * f * f) * maxStepPx
                    }
                    else -> 0f
                }
                if (abs(scrollDelta) > 0.5f) {
                    val consumed = listState.scrollBy(scrollDelta)
                    if (abs(consumed) > 0.5f) {
                        draggingOffsetY += consumed
                    }
                }
            }
            delay(16)
        }
    }

    fun startDrag(key: String) {
        if (!canReorder || !selectionMode) return
        settlingKey = null
        orderedTracks = currentFilteredTracks
        scope.launch { settlingOffset.snapTo(0f) }
        draggingKey = key
        draggingOffsetY = 0f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun updateDrag(key: String, deltaY: Float) {
        if (draggingKey != key) return
        draggingOffsetY += deltaY
        val activeTracks = currentTracks
        val currentIndex = activeTracks.indexOfFirst { it.key == key }
        if (currentIndex < 0) return

        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val draggedInfo = visibleItems.firstOrNull { it.key == key } ?: return
        val draggedCenterY = draggedInfo.offset + draggingOffsetY + draggedInfo.size / 2f

        if (draggingOffsetY > 0f && currentIndex < activeTracks.lastIndex) {
            val nextSong = activeTracks[currentIndex + 1]
            val nextInfo = visibleItems.firstOrNull { it.key == nextSong.key }
            if (nextInfo != null && nextInfo.index == draggedInfo.index + 1 &&
                draggedCenterY > nextInfo.offset + nextInfo.size / 2f
            ) {
                orderedTracks = activeTracks.toMutableList().apply {
                    add(currentIndex + 1, removeAt(currentIndex))
                }
                draggingOffsetY -= nextInfo.size
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                return
            }
        }

        if (draggingOffsetY < 0f && currentIndex > 0) {
            val prevSong = activeTracks[currentIndex - 1]
            val prevInfo = visibleItems.firstOrNull { it.key == prevSong.key }
            if (prevInfo != null && prevInfo.index == draggedInfo.index - 1 &&
                draggedCenterY < prevInfo.offset + prevInfo.size / 2f
            ) {
                orderedTracks = activeTracks.toMutableList().apply {
                    add(currentIndex - 1, removeAt(currentIndex))
                }
                draggingOffsetY += prevInfo.size
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    fun finishDrag(key: String) {
        if (draggingKey != key) return
        val settledFrom = draggingOffsetY
        val finalOrder = currentTracks
        draggingKey = null
        draggingOffsetY = 0f
        if (finalOrder != currentFilteredTracks) {
            haptic.performAuraConfirm()
            if (currentSortOrder != SongSort.DEFAULT) onResetSortToDefault()
            val local = currentLocalPlaylist
            val activeCloud = currentCloud
            if (local != null) {
                model.reorderLocalPlaylist(local.id, finalOrder.map { it.key })
            } else if (activeCloud != null && isOwnedCloudPlaylist) {
                model.reorderCloudPlaylist(activeCloud, finalOrder)
            }
        }
        if (abs(settledFrom) > 0.5f) {
            settlingKey = key
            scope.launch {
                settlingOffset.snapTo(settledFrom)
                settlingOffset.animateTo(0f, AuraMotion.settle())
                if (settlingKey == key) settlingKey = null
            }
        }
    }

    val surfaceBg = MiuixTheme.colorScheme.surface
    val cardContainerColor = MiuixTheme.colorScheme.surfaceContainerHigh
    val dark = surfaceBg.luminance() < 0.5f
    val bottomExtra = if (selectionMode) 76.dp else 0.dp
    val isDraggingOrSettling = canReorder && (draggingKey != null || settlingKey != null)
    val displayTracks = if (isDraggingOrSettling) orderedTracks else filteredTracks
    // 一镜展开落地后的首屏歌曲错峰渐显：只在转场进入时记录原始列表前 8 行一次，
    // 之后搜索筛选/排序变化产生的新行不会重复触发入场动画；普通进入完全不启用。
    val initialRevealOrderFor: ((Song) -> Int)? = remember(collection.key) {
        if (seamlessSettled || displayTracks.isEmpty()) {
            null
        } else {
            val orders = HashMap<String, Int>(9)
            val limit = minOf(displayTracks.size, 8)
            for (i in 0 until limit) orders[displayTracks[i].key] = i
            ({ song: Song -> orders[song.key] ?: -1 })
        }
    }
    val playDisplayedSong: (Song, Int) -> Unit = { song, displayIndex ->
        if (filtering) {
            val fullIndex = tracks.indexOfFirst { it.key == song.key }.takeIf { it >= 0 } ?: displayIndex
            model.playPlaylistSearchResult(song, tracks, fullIndex, cloud)
        } else {
            model.playCollectionFromTap(displayTracks, displayIndex, cloud)
        }
    }
    // V3.9.68: 长按歌曲直接进入图2的多选批量模式（底部工具栏已有删除），不再弹额外的小面板；
    // 单曲移除仍可从行尾“更多”或批量删除完成，四个来源（本地/网易云/酷狗/QQ）统一走同一套删除。
    var playlistConfirmSong by remember(collection.key) { mutableStateOf<Song?>(null) }
    var playlistRemoving by remember(collection.key) { mutableStateOf(false) }
    val canRemoveSong: (Song) -> Boolean = { song ->
        isAggregateCollection ||
            localPlaylist != null ||
            (isOwnedCloudPlaylist && song.netease && song.id > 0L) ||
            (isOwnedKugouPlaylist && song.isKugou && song.kugouHash.isNotBlank()) ||
            (isOwnedQqPlaylist && song.isQq && song.qqMid().isNotBlank())
    }
    val onSongLongPress: (Song) -> Unit = { song -> onEnterSelection(song) }
    val requestRemoveSong: (Song) -> Unit = { song -> playlistConfirmSong = song }
    PrefetchNearEnd(
        listState = listState,
        enabled = cloud != null && cloud.hasMore && !cloud.loading && !cloud.failed,
    ) {
        cloud?.let(model::loadMoreCloudSongsFor)
    }
    LaunchedEffect(seamlessSettled, displayTracks, columns) {
        if (!seamlessSettled || displayTracks.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collectLatest { scrolling ->
                if (scrolling) return@collectLatest
                delay(160)
                val start = ((listState.firstVisibleItemIndex - 1).coerceAtLeast(0) * columns)
                    .coerceIn(0, displayTracks.size)
                val end = (start + 8 * columns).coerceAtMost(displayTracks.size)
                if (start < end) {
                    LocalArtworkThumbnail.prefetchCached(scrollContext, displayTracks.subList(start, end), 16)
                }
            }
    }
    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember(collection.key) { mutableStateOf(false) }
    // Window-space anchors for the pull-to-refresh stretch effect. Written during layout and
    // read inside PlaylistHeroStretchBackdrop / the hero's graphicsLayer only, so pulling never
    // recomposes this page.
    val pageTopWindow = remember { mutableFloatStateOf(0f) }
    val heroTopWindow = remember { mutableFloatStateOf(0f) }
    val heroHeightPx = remember { mutableFloatStateOf(0f) }
    // 搜索态列表定位：目标让首条歌曲正好落在顶栏搜索胶囊下方（参考 Sonify 搜索结果布局）。
    val searchResultsGapPx = with(density) { 14.dp.toPx() }
    val fallbackSearchResultsTopPx = WindowInsets.statusBars.getTop(density).toFloat() +
        with(density) { (AuraTopBarRowHeight + CouiSearchBarDefaults.height + 36.dp).toPx() }
    fun searchResultsScrollOffsetPx(): Int {
        val barBottom = searchHeaderBottomProvider()
        val resultsTop = if (barBottom > 0f) {
            (barBottom - pageTopWindow.floatValue) + searchResultsGapPx
        } else {
            fallbackSearchResultsTopPx
        }
        val heroHeight = heroHeightPx.floatValue
        if (heroHeight <= 0f) return -1
        return (heroHeight - resultsTop).coerceAtLeast(0f).roundToInt()
    }
    var searchWasExpanded by remember(collection.key) { mutableStateOf(searchExpanded) }
    LaunchedEffect(searchExpanded) {
        val wasExpanded = searchWasExpanded
        searchWasExpanded = searchExpanded
        if (searchExpanded) {
            // 等顶栏搜索框完成布局并上报胶囊底边，再用同一段 tween 把列表平滑上移到搜索结果位置。
            withFrameNanos { }
            withFrameNanos { }
            val targetOffset = searchResultsScrollOffsetPx()
            if (targetOffset >= 0) {
                val currentOffset = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else 0
                val delta = (targetOffset - currentOffset).toFloat()
                if (delta > 1f) {
                    listState.animateScrollBy(delta, tween(durationMillis = 380, easing = FastOutSlowInEasing))
                }
            }
        } else if (wasExpanded) {
            // 取消搜索平滑回到歌单顶部，圆形搜索按钮与其他操作按钮随之恢复。
            withFrameNanos { }
            val currentOffset = if (listState.firstVisibleItemIndex == 0) listState.firstVisibleItemScrollOffset else -1
            if (currentOffset > 0) {
                listState.animateScrollBy(-currentOffset.toFloat(), tween(durationMillis = 340, easing = FastOutSlowInEasing))
            } else {
                listState.animateScrollToItem(0)
            }
        }
    }
    LaunchedEffect(searchQuery) {
        // 输入、清空关键词时结果始终从搜索框下方的第一条重新开始，不再跳回被顶栏遮住的 hero 顶部。
        if (searchExpanded) {
            withFrameNanos { }
            val targetOffset = searchResultsScrollOffsetPx()
            if (targetOffset >= 0) listState.scrollToItem(0, scrollOffset = targetOffset)
        }
    }

    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            when {
                cloud != null -> {
                    model.refreshCloudSongs()
                    snapshotFlow { model.cloudCollection?.loading == true }.first { !it }
                }
                collection.key == "cloud:daily" -> {
                    model.refreshCloudDailyCollectionNow()
                }
                else -> {
                    model.refreshLibrary()
                    snapshotFlow { model.scanning }.first { !it }
                }
            }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    // ---------- 歌单悬浮定位按钮：状态与行为 ----------
    val uploadProgress = if (listContentVisible) {
        model.neteaseCloudUploadProgress.takeIf { cloud?.source == NETEASE_CLOUD_DRIVE_SOURCE }
    } else null
    val currentSongKey = model.current?.key
    val currentTrackIndex = if (currentSongKey == null) -1 else displayTracks.indexOfFirst { it.key == currentSongKey }
    val locateController = LocalCollectionLocateController.current
    val locateOwner = remember(collection.key) { Any() }
    var locateBusy by remember(collection.key) { mutableStateOf(false) }
    var locateGeneration by remember(collection.key) { mutableIntStateOf(0) }
    val locateJob = remember(collection.key) { arrayOfNulls<Job>(1) }
    var locateExtraBottomPx by remember(collection.key) { mutableIntStateOf(0) }
    val locateExtraBottom = with(density) { locateExtraBottomPx.coerceAtLeast(0).toDp() }
    var locateExtraTopPx by remember(collection.key) { mutableIntStateOf(0) }
    val locateExtraTop = with(density) { locateExtraTopPx.coerceAtLeast(0).toDp() }
    var locateFlashKey by remember(collection.key) { mutableStateOf<String?>(null) }
    val locateFlash = remember(collection.key) { Animatable(0f) }
    val locateStatusTopPx = WindowInsets.statusBars.getTop(density).toFloat()
    val locateTopInsetPx = locateStatusTopPx + with(density) { AuraTopBarRowHeight.toPx() }
    val locateBottomPadding = padding.calculateBottomPadding()
    val locateBottomInsetPx = remember(density, locateBottomPadding) {
        with(density) { locateBottomPadding.toPx() }
    }
    val currentRowFullyVisible by remember(listState, currentSongKey, locateTopInsetPx, locateBottomInsetPx) {
        derivedStateOf {
            val songKey = currentSongKey ?: return@derivedStateOf false
            val info = listState.layoutInfo
            val viewport = info.viewportSize.height
            if (viewport <= 0) return@derivedStateOf false
            info.visibleItemsInfo.any { item ->
                collectionLocateRowKeyMatches(item.key, songKey) &&
                    item.offset >= locateTopInsetPx &&
                    item.offset + item.size <= viewport - locateBottomInsetPx
            }
        }
    }
    val locateAvailable = currentSongKey != null && currentTrackIndex >= 0 &&
        !searchActive && !selectionMode && !isDraggingOrSettling &&
        active && seamlessSettled && listContentVisible
    val locateVisible = locateAvailable && !currentRowFullyVisible
    val locateInvokerRef = remember(collection.key) { arrayOfNulls<() -> Unit>(1) }
    val stableLocateClick: () -> Unit = remember(collection.key) { { locateInvokerRef[0]?.invoke() } }
    val performLocate: () -> Unit = {
        val songKey = currentSongKey
        if (songKey != null && !locateBusy) {
            locateJob[0]?.cancel()
            val generation = ++locateGeneration
            locateBusy = true
            locateJob[0] = scope.launch {
                try {
                    locateFlashKey = null
                    locateFlash.snapTo(0f)
                    if (locateExtraBottomPx != 0 || locateExtraTopPx != 0) {
                        locateExtraBottomPx = 0
                        locateExtraTopPx = 0
                        withFrameNanos { }
                        withFrameNanos { }
                    }
                    val trackIndex = displayTracks.indexOfFirst { it.key == songKey }
                    if (trackIndex < 0) return@launch
                    val rowColumns = collectionLocateRowColumns(columns, listeningRank, canReorder, selectionMode)
                    val itemIndex = 1 + (if (uploadProgress != null) 1 else 0) + trackIndex / rowColumns
                    listState.animateScrollToItem(itemIndex)
                    withFrameNanos { }
                    var centered = false
                    for (attempt in 0 until 5) {
                        val info = listState.layoutInfo
                        val viewportH = info.viewportSize.height.toFloat()
                        val item = info.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                        if (item == null) {
                            listState.animateScrollToItem(itemIndex)
                            withFrameNanos { }
                            continue
                        }
                        val delta = item.offset + item.size / 2f - viewportH / 2f
                        if (abs(delta) <= 1f) {
                            centered = true
                            break
                        }
                        listState.animateScrollBy(delta, tween(300, easing = FastOutSlowInEasing))
                        withFrameNanos { }
                        val after = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                            ?: continue
                        val remaining = after.offset + after.size / 2f - viewportH / 2f
                        if (abs(remaining) <= 1f) {
                            centered = true
                            break
                        }
                        if (remaining > 1f) {
                            // 末尾空间不足被夹住：补足底部留白后再次滚动到正中。
                            locateExtraBottomPx += ceil(remaining).toInt() + 2
                            withFrameNanos { }
                            withFrameNanos { }
                        } else {
                            // 列表顶部空间不足：补足顶部留白，让前几行也能滚到屏幕正中。
                            locateExtraTopPx += ceil(-remaining).toInt() + 2
                            withFrameNanos { }
                            withFrameNanos { }
                        }
                    }
                    if (!centered) {
                        val info = listState.layoutInfo
                        val viewportH = info.viewportSize.height.toFloat()
                        val item = info.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                        if (item != null) {
                            val delta = item.offset + item.size / 2f - viewportH / 2f
                            if (delta > 1f) {
                                locateExtraBottomPx += ceil(delta).toInt() + 2
                                withFrameNanos { }
                                withFrameNanos { }
                                listState.animateScrollBy(delta, tween(200, easing = FastOutSlowInEasing))
                                withFrameNanos { }
                            } else if (delta < -1f) {
                                locateExtraTopPx += ceil(-delta).toInt() + 2
                                withFrameNanos { }
                                withFrameNanos { }
                                listState.animateScrollBy(delta, tween(200, easing = FastOutSlowInEasing))
                                withFrameNanos { }
                            }
                        }
                    }
                    val flashItem = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
                    if (flashItem != null) {
                        locateFlashKey = songKey
                        locateFlash.snapTo(0f)
                        locateFlash.animateTo(1f, tween(110))
                        locateFlash.animateTo(0f, tween(560, easing = LinearOutSlowInEasing))
                        if (locateFlashKey == songKey) locateFlashKey = null
                    }
                } finally {
                    if (locateGeneration == generation) {
                        locateBusy = false
                        locateJob[0] = null
                    }
                }
            }
        }
    }
    locateInvokerRef[0] = performLocate
    LaunchedEffect(collection.key, currentSongKey, searchActive, selectionMode, isDraggingOrSettling, active) {
        if (searchActive || selectionMode || isDraggingOrSettling || !active || locateBusy ||
            locateExtraBottomPx != 0 || locateExtraTopPx != 0 || locateFlashKey != null) {
            locateGeneration++
            locateJob[0]?.cancel()
            locateJob[0] = null
            locateBusy = false
            if (locateExtraBottomPx != 0) locateExtraBottomPx = 0
            if (locateExtraTopPx != 0) locateExtraTopPx = 0
            if (locateFlashKey != null) locateFlashKey = null
            locateFlash.snapTo(0f)
        }
    }
    SideEffect {
        locateController?.update(locateOwner, locateVisible, stableLocateClick)
    }
    DisposableEffect(locateController, locateOwner) {
        onDispose { locateController?.clear(locateOwner) }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { pageTopWindow.floatValue = it.positionInWindow().y },
    ) {

    // Always compose the stretch layer so its layout and cached blurred texture are warm
    // before the seamless expansion settles. It stays invisible until the refresh pull opens
    // a gap above the hero.
    PlaylistHeroStretchBackdrop(
        bannerTheme = resolvedTheme,
        pageTopWindow = pageTopWindow,
        heroTopWindow = heroTopWindow,
        heroHeightPx = heroHeightPx,
    )
    AuraPullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = { if (draggingKey == null) isRefreshing = true },
        modifier = Modifier.fillMaxSize(),
        pullToRefreshState = pullToRefreshState,
        contentPadding = PaddingValues(top = 0.dp, bottom = padding.calculateBottomPadding()),
        topAppBarScrollBehavior = LocalPageScroll.current,
        color = MiuixTheme.colorScheme.primary,
        refreshTexts = listOf(
            tr("pull_to_refresh", "下拉刷新"),
            tr("release_to_refresh", "松开刷新"),
            tr("refreshing", "正在刷新…"),
            tr("refresh_completed", "刷新完成"),
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    if (selectionMode && canReorder) containerWindowPos = it.positionInWindow()
                },
        ) {
        // 歌单详情不能再把 isScrollInProgress 当作「快速滚动」：列表在手指刚按下时就会进入
        // scroll-in-progress，之前会把整页歌曲封面切到延迟加载而瞬间消失。滚动时只保留
        // 下方预取节流，封面本身保持正常显示。
        CompositionLocalProvider(LocalFastScrolling provides false) {
        WheelLazyColumn(
            pageContentModifier().let { if (searchActive) it.imePadding() else it },
            state = listState,
            contentPadding = PaddingValues(
                top = locateExtraTop,
                bottom = padding.calculateBottomPadding() + bottomExtra + locateExtraBottom +
                    // 搜索态首条结果要滚到搜索框下方；结果很少时内容高度不足，
                    // LazyColumn 会把滚动偏移夹回顶部导致列表向下位移。按屏幕高度与结果行数
                    // 补足可滚动余量（每行按保守下界 48dp 估算），既保证目标偏移始终可达，
                    // 结果多到能撑满一屏后也不再产生多余空白。
                    if (searchActive) {
                        (LocalConfiguration.current.screenHeightDp.dp - 48.dp * displayTracks.size)
                            .coerceAtLeast(0.dp)
                    } else 0.dp,
            ),
            userScrollEnabled = draggingKey == null,
        ) {
            item("playlist_hero", contentType = "playlist_hero") {
                Box(
                    Modifier.onGloballyPositioned { coords ->
                        heroTopWindow.floatValue = coords.positionInWindow().y
                        heroHeightPx.floatValue = coords.size.height.toFloat()
                    },
                ) {
                PlaylistHeroHeader(
                    title = collection.title,
                    coverUri = coverUri,
                    metaText = metaText,
                    bannerTheme = resolvedTheme,
                    playEnabled = displayTracks.isNotEmpty(),
                    onPlay = { model.playCollection(displayTracks, content = if (filtering) null else cloud) },
                    onShuffle = { model.playCollection(displayTracks, content = if (filtering) null else cloud, shuffle = true) },
                    collected = playlistCollectedState,
                    onToggleCollect = onPlaylistCollectToggle,
                    onSearch = onSearchOpen,
                    searchActive = searchActive,
                    onSearchBounds = onSearchAnchorChanged,
                    coverScroll = {
                        val h = heroHeightPx.floatValue
                        val p = if (listState.firstVisibleItemIndex > 0) {
                            1f
                        } else if (h > 1f) {
                            ((pageTopWindow.floatValue - heroTopWindow.floatValue) / h).coerceIn(0f, 1f)
                        } else 0f
                        p
                    },
                )
                }
            }
            if (listContentVisible) {
            if (uploadProgress != null) item("cloud_upload_progress", contentType = "cloud_upload_progress") {
                Text(
                    tr("netease_cloud_upload_progress", "正在上传第 %1\$d 首，共 %2\$d 首")
                        .format(uploadProgress.first, uploadProgress.second),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = pageMargin, vertical = 12.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (displayTracks.isEmpty() && uploadProgress == null && (cloud == null || !cloud.loading && !cloud.failed && !cloud.hasMore)) item("playlist_empty", contentType = "playlist_empty") {
                Box(Modifier.padding(horizontal = pageMargin)) { EmptyState(tr("no_songs", "没有找到歌曲")) }
            }
            if (listeningRank) {
                itemsIndexed(displayTracks, key = { _, song -> "rank-${song.key}" }, contentType = { _, _ -> "rank_song" }) { index, song ->
                    val rank = rankByKey[song.key] ?: (index + 1)
                    Box(Modifier.padding(horizontal = pageMargin)) {
                        RankSongRow(
                            rank = rank,
                            song = song,
                            model = model,
                            selectionMode = selectionMode,
                            selected = song.key in selectedKeys,
                            onClick = {
                                if (selectionMode) onToggleSelect(song)
                                else playDisplayedSong(song, index)
                            },
                            onLongPress = { onEnterSelection(song) },
                        )
                    }
                }
            } else if (canReorder && (selectionMode || columns == 1)) {
                itemsIndexed(displayTracks, key = { _, song -> song.key }, contentType = { _, _ -> "collection_song" }) { index, song ->
                    val isDragging = draggingKey == song.key
                    val isSettling = settlingKey == song.key
                    val isFloating = isDragging || isSettling
                    val appendRevealOrder = if (!selectionMode) playlistRevealOrder?.invoke(song) ?: -1 else -1
                    val rowRevealOrder = when {
                        appendRevealOrder >= 0 -> appendRevealOrder
                        selectionMode -> -1
                        else -> initialRevealOrderFor?.invoke(song) ?: -1
                    }
                    val placementModifier = if (isDragging || isSettling || !selectionMode) {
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
                    var rowCoords by remember(song.key) { mutableStateOf<LayoutCoordinates?>(null) }
                    var handleCoords by remember(song.key) { mutableStateOf<LayoutCoordinates?>(null) }
                    var lastRowWindowY by remember(song.key) { mutableFloatStateOf(0f) }
                    var lastHandleWindowY by remember(song.key) { mutableFloatStateOf(0f) }
                    val dragEnabled = selectionMode && canReorder
                    val slotPositionedModifier = if (dragEnabled) {
                        Modifier.onGloballyPositioned {
                            rowCoords = it
                            if (isDragging) {
                                val pos = it.positionInWindow()
                                if (pos != activeSlotWindowPos) activeSlotWindowPos = pos
                                if (it.size.width != activeSlotWidthPx) activeSlotWidthPx = it.size.width
                            }
                        }
                    } else {
                        Modifier
                    }
                    val rowDragModifier = if (dragEnabled) {
                        Modifier.pointerInput(song.key, selectionMode, canReorder) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startOffset ->
                                    if (draggingKey != null) return@detectDragGesturesAfterLongPress
                                    val coords = rowCoords
                                    if (coords != null && coords.isAttached) {
                                        activeSlotWindowPos = coords.positionInWindow()
                                        activeSlotWidthPx = coords.size.width
                                        lastRowWindowY = coords.localToWindow(startOffset).y
                                    } else {
                                        lastRowWindowY = startOffset.y
                                    }
                                    dragSource = "row"
                                    startDrag(song.key)
                                },
                                onDrag = { change, dragAmount ->
                                    if (dragSource != "row") return@detectDragGesturesAfterLongPress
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
                                    updateDrag(song.key, deltaY)
                                },
                                onDragEnd = {
                                    if (dragSource == "row") {
                                        dragSource = null
                                        finishDrag(song.key)
                                    }
                                },
                                onDragCancel = {
                                    if (dragSource == "row") {
                                        dragSource = null
                                        finishDrag(song.key)
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    }
                    val handleDragModifier = if (dragEnabled) {
                        Modifier
                            .onGloballyPositioned { handleCoords = it }
                            .pointerInput(song.key, selectionMode, canReorder) {
                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        if (draggingKey != null) return@detectDragGestures
                                        val slotCoords = rowCoords
                                        if (slotCoords != null && slotCoords.isAttached) {
                                            activeSlotWindowPos = slotCoords.positionInWindow()
                                            activeSlotWidthPx = slotCoords.size.width
                                        }
                                        val coords = handleCoords
                                        lastHandleWindowY = if (coords != null && coords.isAttached) {
                                            coords.localToWindow(startOffset).y
                                        } else {
                                            startOffset.y
                                        }
                                        dragSource = "handle"
                                        startDrag(song.key)
                                    },
                                    onDrag = { change, dragAmount ->
                                        if (dragSource != "handle") return@detectDragGestures
                                        change.consume()
                                        val coords = handleCoords
                                        val deltaY = if (coords != null && coords.isAttached) {
                                            val windowY = coords.localToWindow(change.position).y
                                            val d = windowY - lastHandleWindowY
                                            lastHandleWindowY = windowY
                                            d
                                        } else {
                                            dragAmount.y
                                        }
                                        updateDrag(song.key, deltaY)
                                    },
                                    onDragEnd = {
                                        if (dragSource == "handle") {
                                            dragSource = null
                                            finishDrag(song.key)
                                        }
                                    },
                                    onDragCancel = {
                                        if (dragSource == "handle") {
                                            dragSource = null
                                            finishDrag(song.key)
                                        }
                                    },
                                )
                            }
                    } else {
                        Modifier
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = pageMargin)
                            .then(placementModifier)
                            .playlistAppendReveal(song.key, rowRevealOrder)
                            .graphicsLayer { alpha = if (isFloating) 0f else 1f }
                            .then(slotPositionedModifier),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(rowDragModifier),
                        ) {
                        val rowContent: @Composable () -> Unit = {
                            SongRow(
                                song = song,
                                model = model,
                                onClick = {
                                    if (selectionMode) onToggleSelect(song)
                                    else playDisplayedSong(song, index)
                                },
                                onLongAction = if (canRemoveSong(song)) ({ requestRemoveSong(song) }) else null,
                                selectionMode = selectionMode,
                                selected = song.key in selectedKeys,
                                showDragHandle = true,
                                onLongPress = { onSongLongPress(song) },
                                dragHandleModifier = handleDragModifier,
                            )
                        }
                        if (songRowSwipeEnabled && !isFloating) {
                            SwipeableSongRow(
                                enabled = draggingKey == null && settlingKey == null,
                                isFavorite = model.isFavorite(song),
                                onAction = { action -> performSongSwipe(song, action) },
                            ) { rowContent() }
                        } else {
                            rowContent()
                        }
                        }
                        if (!selectionMode && index < displayTracks.lastIndex) {
                            PlaylistSongDivider()
                        }
                    }
                }
            } else {
                songRows(
                    tracks = displayTracks,
                    model = model,
                    // 平板歌单详情固定两列，避免三列时单行信息被压得过窄。
                    columns = minOf(columns, 2),
                    horizontalPadding = pageMargin,
                    onRemove = if (localPlaylist != null || isAggregateCollection ||
                        isOwnedCloudPlaylist || isOwnedKugouPlaylist || isOwnedQqPlaylist
                    ) requestRemoveSong else null,
                    onRemoveAllowed = canRemoveSong,
                    onPlay = { index ->
                        displayTracks.getOrNull(index)?.let { song -> playDisplayedSong(song, index) }
                    },
                    selectionMode = selectionMode,
                    selectedKeys = selectedKeys,
                    onToggleSelect = onToggleSelect,
                    onLongPress = onSongLongPress,
                    revealOrderFor = playlistRevealOrder,
                    initialRevealOrderFor = initialRevealOrderFor,
                    showDividers = columns == 1,
                    swipeActionsEnabled = songRowSwipeEnabled && columns == 1,
                    onSwipeAction = { song, action -> performSongSwipe(song, action) },
                )
            }
            if (cloud != null && (cloud.hasMore || cloud.loading || cloud.failed)) item("cloud_song_paging", contentType = "cloud_song_paging") {
                val detail = if (searchActive && cloud.total > 0) "(${cloud.songs.size}/${cloud.total})" else ""
                Box(Modifier.padding(horizontal = pageMargin)) {
                    CloudPagingFooter(cloud.loading, cloud.failed, detail) { model.loadMoreCloudSongsFor(cloud) }
                }
            }
            }
        }
        }

        PlaylistScrollIndicator(
            listState = listState,
            songs = displayTracks,
            sortOrder = sortOrder,
            columns = collectionLocateRowColumns(columns, listeningRank, canReorder, selectionMode),
            headerCount = 1 + if (uploadProgress != null) 1 else 0,
            contentPadding = PaddingValues(top = 72.dp, bottom = padding.calculateBottomPadding()),
            enabled = !searchActive && !selectionMode && !isDraggingOrSettling &&
                listContentVisible && displayTracks.isNotEmpty(),
            modifier = Modifier.align(Alignment.CenterEnd),
        )

        val activeKey = draggingKey ?: settlingKey
        val activeSong = activeKey?.let { key -> displayTracks.firstOrNull { it.key == key } }
        if (activeSong != null && activeSlotWidthPx > 0) {
            val isDragging = draggingKey == activeSong.key
            val dragScale by animateFloatAsState(
                targetValue = if (isDragging) 1.045f else 1f,
                animationSpec = AuraMotion.sheet(),
                label = "playlist_floating_scale",
            )
            val dragElevation by animateDpAsState(
                targetValue = if (isDragging) 18.dp else 0.dp,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                label = "playlist_floating_elevation",
            )
            val slotWidthDp = with(density) { activeSlotWidthPx.toDp() }
            val rowCorner = when (LocalAppUiStyle.current) {
                AppUiStyle.ONE -> 16.dp
                AppUiStyle.MATERIAL -> 18.dp
                AppUiStyle.HYPER -> 12.dp
            }
            val rowShape = RoundedCornerShape(rowCorner)
            val floatingTint = cardContainerColor.copy(alpha = if (dark) 0.94f else 0.96f)
            Box(
                modifier = Modifier
                    .offset {
                        val activeOffsetY = if (draggingKey == activeSong.key) draggingOffsetY else settlingOffset.value
                        IntOffset(
                            (activeSlotWindowPos.x - containerWindowPos.x).roundToInt(),
                            (activeSlotWindowPos.y - containerWindowPos.y + activeOffsetY).roundToInt(),
                        )
                    }
                    .width(slotWidthDp)
                    .zIndex(10f)
                    .graphicsLayer {
                        scaleX = dragScale
                        scaleY = dragScale
                        shape = rowShape
                        clip = true
                        shadowElevation = dragElevation.toPx()
                    }
                    .clip(rowShape)
                    .background(floatingTint, rowShape)
                    .border(0.75.dp, MiuixTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.14f else 0.08f), rowShape),
            ) {
                SongRow(
                    song = activeSong,
                    model = model,
                    onClick = {},
                    selectionMode = true,
                    selected = activeSong.key in selectedKeys,
                    showDragHandle = true,
                    outerVerticalPadding = 0.dp,
                )
            }
        }
        }
    }
    if (locateFlashKey != null) {
        Canvas(
            Modifier
                .matchParentSize()
                .zIndex(8f),
        ) {
            val songKey = locateFlashKey ?: return@Canvas
            val alpha = locateFlash.value
            if (alpha <= 0f) return@Canvas
            val row = listState.layoutInfo.visibleItemsInfo.firstOrNull {
                collectionLocateRowKeyMatches(it.key, songKey)
            } ?: return@Canvas
            val stroke = 1.5.dp.toPx()
            drawRect(
                color = CollectionLocateFlashColor.copy(alpha = 0.9f * alpha),
                topLeft = Offset(stroke / 2f, row.offset + stroke / 2f),
                size = Size(size.width - stroke, row.size - stroke),
                style = Stroke(width = stroke),
            )
        }
    }
    }
    val pendingRemoveSong = playlistConfirmSong
    if (pendingRemoveSong != null) {
        val pendingKey = pendingRemoveSong.key
        val localOwner = localPlaylist
        val aggregateOwner = collection.key.takeIf { isAggregateCollection }
        val cloudOwner = cloud?.takeIf { isOwnedCloudPlaylist || isOwnedKugouPlaylist || isOwnedQqPlaylist }?.playlist
        BatchDeleteConfirmDialog(
            show = true,
            title = tr("remove_from_playlist", "从歌单移除"),
            summary = when {
                aggregateOwner != null -> tr(
                    "remove_song_confirm_aggregate",
                    "确认将《%s》从当前聚合歌单移除吗？不会删除歌曲文件，也不会取消云端收藏。",
                ).format(pendingRemoveSong.title.ifBlank { tr("unknown_title", "未命名歌曲") })
                localOwner != null -> tr(
                    "remove_song_confirm_local",
                    "确认将《%s》从当前歌单移除吗？只会从歌单移除，不会删除本地音频文件。",
                ).format(pendingRemoveSong.title.ifBlank { tr("unknown_title", "未命名歌曲") })
                else -> tr("remove_song_confirm_cloud", "确认将《%s》从云端歌单中移除吗？")
                    .format(pendingRemoveSong.title.ifBlank { tr("unknown_title", "未命名歌曲") })
            },
            confirmLabel = tr("remove", "移除"),
            busy = playlistRemoving,
            onDismiss = { if (!playlistRemoving) playlistConfirmSong = null },
            onConfirm = {
                if (!playlistRemoving) {
                    if (localOwner != null) {
                        model.removeSongsFromLocalPlaylist(localOwner.id, setOf(pendingKey))
                        playlistConfirmSong = null
                        Toast.makeText(toastContext, tr("removed_from_playlist", "已从歌单移除"), Toast.LENGTH_SHORT).show()
                    } else if (aggregateOwner != null) {
                        if (model.removeSongsFromAggregateCollection(aggregateOwner, setOf(pendingKey))) {
                            playlistConfirmSong = null
                            Toast.makeText(toastContext, tr("removed_from_playlist", "已从歌单移除"), Toast.LENGTH_SHORT).show()
                        } else {
                            playlistConfirmSong = null
                        }
                    } else if (cloudOwner != null) {
                        playlistRemoving = true
                        val done: (Boolean) -> Unit = { ok ->
                            playlistRemoving = false
                            if (ok) {
                                if (playlistConfirmSong?.key == pendingKey) playlistConfirmSong = null
                                Toast.makeText(toastContext, tr("removed_from_playlist", "已从歌单移除"), Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(toastContext, tr("playlist_remove_failed", "移除失败，请重试"), Toast.LENGTH_SHORT).show()
                            }
                        }
                        model.removeSongsFromCloudPlaylist(cloud, listOf(pendingRemoveSong), done)
                    } else {
                        playlistConfirmSong = null
                    }
                }
            },
        )
    }
    if (addToPlaylist && localPlaylist != null) PlaylistSongPicker(model, localPlaylist, onDismissAddToPlaylist)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RankSongRow(
    rank: Int,
    song: Song,
    model: AuraViewModel,
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
) {
    val openActions = LocalSongActions.current
    val backdrop = LocalToolbarBackdrop.current
    val haptics = LocalHapticFeedback.current
    val isCurrentRank = model.current?.key == song.key
    val rowInteraction = remember { MutableInteractionSource() }
    val rowPressModifier = Modifier.pressScale(rowInteraction)
    val rowBg by animateColorAsState(
        targetValue = if (selectionMode && selected) MiuixTheme.colorScheme.primaryContainer.copy(alpha = 0.38f) else Color.Transparent,
        animationSpec = AuraMotion.scaledTween(180),
        label = "rankRowBg",
    )
    val interactionModifier = if (onLongPress != null) {
        Modifier.combinedClickable(
            interactionSource = rowInteraction,
            indication = null,
            onClick = onClick,
            onLongClick = {
                if (!selectionMode) {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress()
                }
            },
        )
    } else {
        Modifier.clickable(interactionSource = rowInteraction, indication = null, onClick = onClick)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .then(rowPressModifier)
            .clip(RoundedCornerShape(12.dp))
            .background(rowBg)
            .then(interactionModifier)
            .padding(vertical = 5.5.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = selectionMode,
            enter = expandHorizontally(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.Start) +
                fadeIn(AuraMotion.scaledTween(200)) +
                scaleIn(AuraMotion.scaledTween(240), initialScale = 0.78f),
            exit = shrinkHorizontally(tween(220, easing = FastOutSlowInEasing), shrinkTowards = Alignment.Start) +
                fadeOut(tween(160)) +
                scaleOut(AuraMotion.scaledTween(220), targetScale = 0.78f),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AuraCheckbox(
                    checked = selected,
                    onCheckedChange = onClick,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
            }
        }
        Text(rank.toString(), Modifier.width(30.dp), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontWeight = FontWeight.Bold)
        Artwork(song.artwork, Modifier.size(44.dp), cornerRadius = ListArtworkCornerRadius, useMemoryPlaceholderScan = false)
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (isCurrentRank) {
                    PlayingEqualizerBars(playing = model.playing, tint = MiuixTheme.colorScheme.primary)
                    Spacer(Modifier.width(5.dp))
                }
                Text(song.title.ifBlank { tr("unknown_title", "未命名歌曲") }, modifier = Modifier.weight(1f, fill = false), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 15.sp,
                    fontWeight = if (isCurrentRank) FontWeight.Bold else FontWeight.Medium)
            }
            Row(
                modifier = Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (model.showVipBadge(song)) SongVipBadge(MiuixTheme.colorScheme.primary)
                Text("${song.artist} · ${song.album}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("${song.playCount} ${tr("play_count", "次")}", style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        AnimatedVisibility(
            visible = !selectionMode,
            enter = expandHorizontally(tween(240, easing = FastOutSlowInEasing), expandFrom = Alignment.End) +
                fadeIn(AuraMotion.scaledTween(200)) +
                scaleIn(AuraMotion.scaledTween(240), initialScale = 0.8f),
            exit = shrinkHorizontally(tween(200, easing = FastOutSlowInEasing), shrinkTowards = Alignment.End) +
                fadeOut(tween(160)) +
                scaleOut(AuraMotion.scaledTween(200), targetScale = 0.8f),
        ) {
            IconButton(onClick = { openActions(SongActionRequest(song, backdrop)) }, modifier = Modifier.size(44.dp)) {
                Image(AuraMoreHorizontalIcon, tr("more", "更多"), Modifier.size(22.dp), colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
fun LocalPlaylistsPage(model: AuraViewModel, padding: PaddingValues) {
    val revision = model.history.revision
    val playlists = remember(revision) { model.history.playlists() }
    val importedRevision = model.importedPlaylistsRevision
    val importedPlaylists = remember(importedRevision) { model.importedPlaylists() }
    val songByKey = remember(model.songs) { model.songs.associateBy { it.key } }
    var creating by remember { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var editing by remember { mutableStateOf<LocalPlaylist?>(null) }
    var deletion by remember { mutableStateOf<LocalPlaylist?>(null) }
    var importedDeletion by remember { mutableStateOf<ImportedPlaylist?>(null) }
    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        run {
            items(playlists, key = { it.id }, contentType = { "local_playlist_row" }) { playlist ->
                val tracks = playlist.songKeys.mapNotNull(songByKey::get)
                SeamlessCard(Modifier.fillMaxWidth().animateItem(), cornerRadius = 22.5.dp) {
                    Row(Modifier.fillMaxWidth().clickable { model.openCollection(MusicCollection("playlist:${playlist.id}", playlist.name, "", tracks)) }
                        .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Artwork(tracks.firstOrNull()?.artwork.orEmpty(), Modifier.size(50.dp), cornerRadius = ListArtworkCornerRadius, useMemoryPlaceholderScan = false)
                        Column(Modifier.weight(1f).padding(start = 14.dp)) {
                            Text(playlist.name, fontWeight = FontWeight.SemiBold)
                            Text("${tracks.size} ${tr("song_count", "首歌曲")}", style = MiuixTheme.textStyles.body2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                        }
                        GlassIconDropdownMenu(DropdownEntry(listOf(
                            DropdownItem(tr("add_songs", "添加歌曲"), onClick = { editing = playlist }),
                            DropdownItem(tr("delete", "删除"), onClick = { deletion = playlist }),
                        )), LocalToolbarBackdrop.current) { Text("···", fontSize = 24.sp) }
                    }
                }
            }
            if (importedPlaylists.isNotEmpty()) {
                item("imported_header") {
                    Text(
                        tr("imported_playlists_title", "导入的歌单"),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                    )
                }
                items(importedPlaylists, key = { "imported:" + it.id }, contentType = { "imported_playlist_row" }) { playlist ->
                    val providerLabel = when (playlist.provider) {
                        PROVIDER_QQ -> "QQ 音乐"
                        PROVIDER_KUGOU -> "酷狗"
                        "", "auto" -> "网易云"
                        else -> "网易云"
                    }
                    SeamlessCard(Modifier.fillMaxWidth().animateItem(), cornerRadius = 22.5.dp) {
                        Row(Modifier.fillMaxWidth().clickable { model.openImportedPlaylist(playlist) }
                            .padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Artwork(playlist.songs.firstOrNull()?.artwork.orEmpty(), Modifier.size(50.dp), cornerRadius = ListArtworkCornerRadius, useMemoryPlaceholderScan = false)
                            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                                Text(playlist.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${playlist.songs.size} ${tr("song_count", "首歌曲")} · ${tr("imported_label", "导入")} · $providerLabel",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            GlassIconDropdownMenu(DropdownEntry(listOf(
                                DropdownItem(tr("delete", "删除"), onClick = { importedDeletion = playlist }),
                            )), LocalToolbarBackdrop.current) { Text("···", fontSize = 24.sp) }
                        }
                    }
                }
            }
            item("create_playlist") {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    Preference(tr("new_playlist", "新建歌单")) { creating = true; name = "" }
                }
            }
        }
    }
    WindowDialog(creating, title = tr("new_playlist", "新建歌单"), onDismissRequest = { creating = false }) {
        AuraTextField(name, { name = it }, label = tr("playlist_name", "歌单名称"), singleLine = true, modifier = Modifier.fillMaxWidth())
        GlassDialogButton({
            model.history.savePlaylists(playlists + LocalPlaylist(UUID.randomUUID().toString(), name.trim(), emptyList()))
            creating = false
        }, Modifier.fillMaxWidth().padding(top = 16.dp), enabled = name.isNotBlank(), colors = ButtonDefaults.buttonColorsPrimary()) { Text(tr("create", "创建")) }
    }
    WindowDialog(deletion != null, title = tr("delete_playlist", "删除歌单？"), summary = tr("delete_playlist_summary", "只会删除歌单，不会删除音乐文件"), onDismissRequest = { deletion = null }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ deletion = null }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({ model.history.savePlaylists(playlists.filterNot { it.id == deletion?.id }); deletion = null }, Modifier.weight(1f)) { Text(tr("delete", "删除")) }
        }
    }
    WindowDialog(importedDeletion != null, title = tr("delete_playlist_confirm", "删除这个歌单？"), summary = importedDeletion?.name, onDismissRequest = { importedDeletion = null }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ importedDeletion = null }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({
                importedDeletion?.let { model.deleteImportedPlaylist(it.id) }
                importedDeletion = null
            }, Modifier.weight(1f)) { Text(tr("delete", "删除")) }
        }
    }
    editing?.let { PlaylistSongPicker(model, it) { editing = null } }
}

@Composable
internal fun CloudPagingFooter(loading: Boolean, failed: Boolean, load: () -> Unit) =
    CloudPagingFooter(loading, failed, "", load)

@Composable
internal fun CloudPagingFooter(loading: Boolean, failed: Boolean, detail: String, load: () -> Unit) {
    if (!loading && !failed) LaunchedEffect(Unit) { load() }
    Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
        if (failed) GlassDialogButton(load) { Text(tr("cloud_load_retry", "加载失败，点击重试")) }
        else AuraRefreshIndicator(
            label = if (detail.isBlank()) tr("loading", "正在加载…") else "${tr("loading", "正在加载…")} $detail",
        )
    }
}

@Composable
private fun PlaylistSongPicker(model: AuraViewModel, playlist: LocalPlaylist, dismiss: () -> Unit) {
    var selected by remember(playlist.id) { mutableStateOf(playlist.songKeys.toSet()) }
    WindowDialog(true, title = tr("add_songs", "添加歌曲"), onDismissRequest = dismiss) {
        WheelLazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
            items(model.songs, key = { it.key }, contentType = { "playlist_picker_song" }) { song ->
                Box(Modifier.fillMaxWidth().animateItem()) {
                    BasicComponent(title = song.title, summary = song.artist, onClick = { selected = if (song.key in selected) selected - song.key else selected + song.key },
                        endActions = { AuraCheckbox(checked = song.key in selected, onCheckedChange = { selected = if (song.key in selected) selected - song.key else selected + song.key }) })
                }
            }
        }
        GlassDialogButton({
            model.history.savePlaylists(model.history.playlists().map {
                if (it.id == playlist.id) {
                    val retained = it.songKeys.filter { key -> key in selected }
                    val added = selected.filterNot { key -> key in retained }
                    it.copy(songKeys = retained + added)
                } else it
            })
            dismiss()
        }, Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColorsPrimary()) { Text(tr("save", "保存")) }
    }
}


