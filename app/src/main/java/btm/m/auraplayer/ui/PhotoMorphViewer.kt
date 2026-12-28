package btm.m.auraplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlin.math.abs
import top.yukonga.miuix.kmp.basic.Text

/** 全屏图片形变查看请求：anchor 为触点在窗口坐标系中的原始矩形。 */
data class PhotoMorphRequest(
    val id: Long = System.nanoTime(),
    val uri: String,
    val anchor: Rect,
    val anchorCornerRadius: Dp = 22.dp,
    val title: String = "",
    val subtitle: String = "",
)

@Stable
class PhotoMorphOverlayState {
    internal var request by mutableStateOf<PhotoMorphRequest?>(null)

    fun show(request: PhotoMorphRequest) {
        if (request.uri.isBlank() || request.anchor.isEmpty) return
        this.request = request
    }

    fun dismiss() {
        request = null
    }
}

@Composable
internal fun rememberPhotoMorphOverlayState(): PhotoMorphOverlayState = remember { PhotoMorphOverlayState() }

internal val LocalPhotoMorphOverlay = staticCompositionLocalOf<PhotoMorphOverlayState?> { null }

/**
 * 给任意图片加一个"点开全屏形变查看"入口：在点击时读取当前窗口矩形与圆角，
 * 交给根层的 [PhotoMorphOverlayHost] 做共享元素展开/收起。
 */
@Composable
internal fun Modifier.photoMorphClick(
    uri: String,
    title: String = "",
    subtitle: String = "",
    cornerRadius: Dp = 22.dp,
): Modifier {
    val overlay = LocalPhotoMorphOverlay.current
    var anchor by remember(uri) { mutableStateOf(Rect.Zero) }
    if (overlay == null || uri.isBlank()) return this
    return this
        .onGloballyPositioned { anchor = it.boundsInWindow() }
        .clickable(enabled = anchor.width > 0f && anchor.height > 0f) {
            overlay.show(
                PhotoMorphRequest(
                    uri = uri,
                    anchor = anchor,
                    anchorCornerRadius = cornerRadius,
                    title = title,
                    subtitle = subtitle,
                ),
            )
        }
}

/**
 * 全屏沉浸式图片形变查看器：
 * - 缩略图矩形 -> 全屏的连续形变（圆角同步收拢，spring 0.97 / 247 与 HyperSona PhotoMorph 同语义）
 * - 背景与缩略图分属两层，中间不做交叉淡化
 * - 向下拖拽时背景随位移淡出，松手按距离/速度回弹或退出
 * - 返回键回缩到原缩略图位置
 */
@Composable
internal fun PhotoMorphOverlayHost(
    state: PhotoMorphOverlayState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    val dragY = remember { Animatable(0f) }
    var current by remember { mutableStateOf<PhotoMorphRequest?>(null) }
    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    var hostSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }

    val dismiss: () -> Unit = {
        if (current != null) state.dismiss()
    }

    LaunchedEffect(state.request?.id) {
        val incoming = state.request
        if (incoming != null) {
            current = incoming
            dragY.snapTo(0f)
            progress.snapTo(0f)
            progress.animateTo(1f, spring(dampingRatio = .97f, stiffness = 247f))
        } else if (current != null) {
            progress.animateTo(0f, spring(dampingRatio = .97f, stiffness = 247f))
            dragY.snapTo(0f)
            current = null
        }
    }

    val active = current
    BackHandler(enabled = active != null) { dismiss() }
    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned {
                hostOrigin = it.boundsInWindow().topLeft
                hostSize = it.size
            }
            .then(if (active != null) Modifier.pointerInput(active.id) {
                detectTapGestures { dismiss() }
            } else Modifier),
    ) {
        if (active != null) {
            val heightPx = hostSize.height.coerceAtLeast(1).toFloat()
            val anchorPx = with(density) {
                val local = active.anchor.translate(-hostOrigin.x, -hostOrigin.y)
                Rect(local.left, local.top, local.left + active.anchor.width, local.top + active.anchor.height)
            }
            val anchorRadiusPx = with(density) { active.anchorCornerRadius.toPx() }
            val anchorAspect = (active.anchor.width / active.anchor.height.coerceAtLeast(1f)).coerceIn(.5f, 2.5f)
            var contentRatio by remember(active.id) { mutableFloatStateOf(anchorAspect) }
            // 背景与图片两层独立更新：背景只随 progress 淡入，不参与图片形变。
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .graphicsLayer { alpha = progress.value * (1f - abs(dragY.value) / heightPx * .72f).coerceIn(.25f, 1f) * .94f },
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        // 目标矩形按原图比例居中适配整屏；形变过程始终用 FillBounds，
                        // 首帧与缩略图矩形完全重合，落点则还原真实比例，不会二次跳变。
                        val viewportW = size.width.coerceAtLeast(1f)
                        val viewportH = size.height.coerceAtLeast(1f)
                        val ratio = contentRatio.coerceIn(.45f, 2.6f)
                        val fitW = if (viewportW / viewportH > ratio) viewportH * ratio else viewportW
                        val fitH = if (viewportW / viewportH > ratio) viewportH else viewportW / ratio
                        val target = Rect(
                            (viewportW - fitW) * .5f,
                            (viewportH - fitH) * .5f,
                            (viewportW + fitW) * .5f,
                            (viewportH + fitH) * .5f,
                        )
                        val r = lerp(anchorPx, target, p)
                        val dragFraction = (abs(dragY.value) / heightPx).coerceIn(0f, .35f)
                        translationX = r.left
                        translationY = r.top + dragY.value
                        val shrink = 1f - dragFraction * .35f
                        scaleX = (r.width / size.width) * shrink
                        scaleY = (r.height / size.height) * shrink
                        transformOrigin = TransformOrigin(0f, 0f)
                        val radius = (anchorRadiusPx * (1f - p)).coerceAtLeast(0f)
                        shape = RoundedCornerShape(radius)
                        clip = true
                    }
                    .pointerInput(active.id) {
                        val tracker = VelocityTracker()
                        val dismissDistance = with(density) { 120.dp.toPx() }
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onVerticalDrag = { change, amount ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, Offset(0f, dragY.value))
                                scope.launch(start = CoroutineStart.UNDISPATCHED) { dragY.snapTo(dragY.value + amount) }
                            },
                            onDragEnd = {
                                val velocity = tracker.calculateVelocity().y
                                val shouldDismiss = abs(dragY.value) > dismissDistance || abs(velocity) > 1100f
                                if (shouldDismiss) {
                                    scope.launch { state.dismiss() }
                                } else {
                                    scope.launch {
                                        dragY.animateTo(0f, spring(dampingRatio = .82f, stiffness = 300f))
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch { dragY.animateTo(0f, spring(dampingRatio = .82f, stiffness = 300f)) }
                            },
                        )
                    },
            ) {
                val model = remember(active.uri, context) {
                    ImageRequest.Builder(context).data(active.uri).build()
                }
                AsyncImage(
                    model = model,
                    contentDescription = active.title.takeIf { it.isNotBlank() },
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds,
                    onSuccess = { result ->
                        val w = result.result.image.width
                        val h = result.result.image.height
                        if (w > 0 && h > 0) contentRatio = (w.toFloat() / h.toFloat()).coerceIn(.45f, 2.6f)
                    },
                )
            }
            // 关闭按钮与文字说明：出现时机略晚于图片展开，避免首帧参与形变。
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 42.dp, end = 18.dp)
                    .size(40.dp)
                    .graphicsLayer {
                        val a = ((progress.value - .55f) / .35f).coerceIn(0f, 1f)
                        alpha = a * (1f - (abs(dragY.value) / heightPx * 2.2f).coerceIn(0f, 1f))
                    }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = .36f))
                    .clickable(onClick = dismiss),
                contentAlignment = Alignment.Center,
            ) {
                Text("✕", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            }
            if (active.title.isNotBlank() || active.subtitle.isNotBlank()) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxSize()
                        .padding(start = 24.dp, end = 24.dp, bottom = 46.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    androidx.compose.foundation.layout.Column(
                        Modifier
                            .graphicsLayer {
                                val a = ((progress.value - .72f) / .28f).coerceIn(0f, 1f)
                                alpha = a * (1f - (abs(dragY.value) / heightPx * 2.2f).coerceIn(0f, 1f))
                            }
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = .42f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (active.title.isNotBlank()) {
                            Text(active.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (active.subtitle.isNotBlank()) {
                            Text(
                                active.subtitle,
                                color = Color.White.copy(alpha = .72f),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(top = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}