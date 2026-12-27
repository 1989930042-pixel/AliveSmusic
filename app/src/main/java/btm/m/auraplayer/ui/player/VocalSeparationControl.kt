package btm.m.auraplayer.ui.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.R
import btm.m.auraplayer.ui.AuraMotion
import btm.m.auraplayer.ui.LocalReduceMotion
import btm.m.auraplayer.ui.LocalStaticAod
import btm.m.auraplayer.ui.performAuraConfirm
import btm.m.auraplayer.ui.rememberKyantBackdropFromMiuix
import btm.m.auraplayer.ui.statusCapsuleMaterial
import btm.m.auraplayer.ui.tr
import btm.m.auraplayer.vocalsep.VocalSepManager
import btm.m.auraplayer.vocalsep.snapVocalSepStrength
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

/** 滑块收起判定：中点附近视为原声直通。 */
private const val VOCAL_SEP_CENTER_EPS = 0.04f

/**
 * AliveSmusic 玻璃材质的实时人声/伴奏分离控件（功能语义参考 PEACE-MUSIC VocalSlider，
 * 视觉沿用原播放页右侧 AuraSingControl 的 44dp 玻璃胶囊、麦克风图标与水位填充）。
 *
 * 双极性滑块：
 *  - 0.50 中点 = 原声直通（AI 处理器关闭，按字节直通），拖动到中心附近会磁吸并带触感；
 *  - 向下拖 / 接近 0 = 只保留人声、去伴奏；
 *  - 向上拖 / 接近 1 = 只保留伴奏、去人声。
 * 百分比直接显示在调节胶囊内部，不再额外占用左侧文本胶囊。
 * 点击收起态只展开；点击展开态回到原声并收起。
 */
@Composable
internal fun VocalSeparationControl(
    backdrop: Backdrop,
    monetTint: Color,
    anchorX: Dp,
    anchorY: Dp,
    topInset: Dp,
    navigationStyle: String,
    modifier: Modifier = Modifier,
    onExpandedChange: (Boolean) -> Unit = {},
) {
    val strength = VocalSepManager.strengthState.value
    val available = VocalSepManager.availableState.value
    val noMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    var expanded by remember { mutableStateOf(available && abs(strength - 0.5f) > VOCAL_SEP_CENTER_EPS) }
    val appear = remember { Animatable(1f) }
    val tint by animateColorAsState(
        monetTint,
        if (noMotion) snap() else tween(1000),
        label = "vocalSepMonet",
    )
    // 拉长调节胶囊，填充改为被外层胶囊裁剪（顶边平直），参考系统音量条。
    val heightExpanded = 184.dp
    val height by animateDpAsState(
        if (expanded) heightExpanded else 44.dp,
        animationSpec = if (noMotion) snap() else spring(visibilityThreshold = 0.5.dp),
        label = "vocalSepHeight",
    )
    var dragging by remember { mutableStateOf(false) }
    var dragStrength by remember { mutableFloatStateOf(strength) }
    var centerSnapped by remember { mutableStateOf(false) }
    val displayedStrength = if (dragging) dragStrength else strength.coerceIn(0f, 1f)
    val haptics = LocalHapticFeedback.current
    val currentHaptics = rememberUpdatedState(haptics)
    val collapseInteraction = remember { MutableInteractionSource() }
    val collapsedPressed by collapseInteraction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (!noMotion && available && (dragging || (!expanded && collapsedPressed))) .97f else 1f,
        animationSpec = AuraMotion.press(),
        label = "vocalSepPress",
    )

    LaunchedEffect(expanded) { onExpandedChange(expanded) }
    DisposableEffect(Unit) { onDispose { onExpandedChange(false) } }
    BackHandler(expanded && !dragging) { expanded = false }

    val isLight = tint.luminance() >= 0.5f
    val menuInk = if (isLight) Color(0xFF1A1A1E) else Color.White
    val fillInk = if (isLight) Color(0xFF1A1A1E) else Color.White
    val iconOnFillInk = if (isLight) Color.White.copy(alpha = 0.94f) else Color(0xFF1B2028).copy(alpha = 0.88f)
    val buttonSize = 44.dp
    val maxExpandedHeight = minOf(heightExpanded, (anchorY + buttonSize - topInset).coerceAtLeast(buttonSize))
    val currentHeight = buttonSize + (maxExpandedHeight - buttonSize) * ((height - 44.dp) / (heightExpanded - 44.dp)).coerceIn(0f, 1f)
    val radius = 22.dp
    val shape = RoundedCornerShape(radius)
    val materialDark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val fallbackBackground = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
    val kyantBackdrop = rememberKyantBackdropFromMiuix(backdrop)
    val capsuleMaterial = statusCapsuleMaterial(
        navigationStyle = navigationStyle,
        shape = shape,
        fallbackBackground = fallbackBackground,
        dark = materialDark,
        aliveMaterial = true,
        backdrop = kyantBackdrop,
        miuixBackdrop = backdrop,
    )
    val density = LocalDensity.current
    val currentHeightPx = with(density) { maxExpandedHeight.toPx().coerceAtLeast(1f) }
    val percent = (abs(displayedStrength - 0.5f) * 200f).roundToInt().coerceIn(0, 100)
    val percentOnFill = displayedStrength * currentHeight.value > currentHeight.value - 15f
    val snappedVisual = expanded && abs(displayedStrength - 0.5f) <= 0.0005f
    val percentTextColor = (if (percentOnFill) iconOnFillInk else menuInk).copy(
        alpha = if (percent == 0) 0.58f else 0.94f,
    )
    val percentStyle = MiuixTheme.textStyles.footnote2.copy(
        shadow = Shadow(
            color = (if (isLight == percentOnFill) Color.Black else Color.White).copy(alpha = 0.55f),
            offset = Offset.Zero,
            blurRadius = 4f,
        ),
    )

    fun commit(value: Float) {
        val next = value.coerceIn(0f, 1f)
        if (abs(next - dragStrength) < 0.0001f && abs(next - VocalSepManager.strength) < 0.0001f) return
        dragStrength = next
        VocalSepManager.setStrength(next)
    }

    Box(Modifier.fillMaxSize().then(modifier)) {
        if (expanded) {
            Box(
                Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { if (!dragging) expanded = false },
            )
        }

        val gestures = if (expanded) {
            Modifier
                .pointerInput(maxExpandedHeight) {
                    detectTapGestures { offset ->
                        // 展开态单击：中心吸附区回到原声（关闭 AI 直通）并收起，
                        // 其他位置按点击高度设置强度（同样经过中点吸附）。
                        val raw = (1f - offset.y / currentHeightPx).coerceIn(0f, 1f)
                        val snapped = snapVocalSepStrength(raw, wasSnapped = false)
                        if (snapped == 0.5f) {
                            centerSnapped = false
                            commit(0.5f)
                            expanded = false
                            currentHaptics.value.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else {
                            commit(snapped)
                        }
                    }
                }
                .pointerInput(maxExpandedHeight) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            dragging = true
                            centerSnapped = false
                            val raw = (1f - offset.y / currentHeightPx).coerceIn(0f, 1f)
                            val snapped = snapVocalSepStrength(raw, wasSnapped = false)
                            val enteringCenter = snapped == 0.5f
                            if (enteringCenter && abs(VocalSepManager.strength - 0.5f) > 0.001f) {
                                currentHaptics.value.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            centerSnapped = enteringCenter
                            dragStrength = VocalSepManager.strength.coerceIn(0f, 1f)
                            commit(snapped)
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val raw = (1f - change.position.y / currentHeightPx).coerceIn(0f, 1f)
                            val snapped = snapVocalSepStrength(raw, wasSnapped = centerSnapped)
                            val nowSnapped = snapped == 0.5f
                            if (nowSnapped && !centerSnapped) {
                                currentHaptics.value.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            centerSnapped = nowSnapped
                            commit(snapped)
                        },
                        onDragEnd = {
                            dragging = false
                            centerSnapped = false
                        },
                        onDragCancel = {
                            dragging = false
                            centerSnapped = false
                        },
                    )
                }
        } else {
            Modifier.clickable(
                interactionSource = collapseInteraction,
                indication = null,
            ) {
                if (available) {
                    currentHaptics.value.performAuraConfirm()
                    expanded = true
                }
            }
        }

        Box(
            Modifier
                .offset(anchorX, anchorY + buttonSize - currentHeight)
                .size(buttonSize, currentHeight)
                .graphicsLayer {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                    scaleX = pressScale
                    scaleY = pressScale
                },
            contentAlignment = Alignment.BottomCenter,
        ) {
            // Keep the Alive glass surface behind icons/fill so all UI styles remain consistent.
            Box(
                Modifier
                    .matchParentSize()
                    .then(capsuleMaterial)
                    .clip(shape)
                    .alpha(appear.value)
                    .then(gestures)
                    .semantics { contentDescription = tr("vocal_sep_title", "人声与伴奏分离") },
            )
            Box(Modifier.matchParentSize().clip(shape), contentAlignment = Alignment.BottomCenter) {
                if (expanded && height > 46.dp) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(shape),
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        // 只由外层胶囊裁剪：底部随胶囊圆角，顶边保持水平直线，不再每段进度都带圆角。
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(displayedStrength.coerceIn(0f, 1f))
                                .background(fillInk.copy(alpha = 0.72f)),
                        )
                        // 中点刻度：原声直通位置，上下分别是人声/伴奏方向；吸附时加亮。
                        androidx.compose.foundation.Canvas(
                            Modifier
                                .matchParentSize()
                                .alpha(if (snappedVisual) 0.8f else 0.35f),
                        ) {
                            val y = size.height * 0.5f
                            drawLine(
                                color = iconOnFillInk,
                                start = androidx.compose.ui.geometry.Offset(size.width * 0.22f, y),
                                end = androidx.compose.ui.geometry.Offset(size.width * 0.78f, y),
                                strokeWidth = (if (snappedVisual) 1.6.dp else 1.dp).toPx(),
                            )
                        }
                    }
                }

                val inFill = expanded && displayedStrength > 0.22f && (currentHeight - buttonSize).value > 0.5f
                val iconColor = if (inFill) iconOnFillInk else menuInk.copy(alpha = 0.90f)
                Box(
                    Modifier
                        .size(buttonSize)
                        .align(Alignment.BottomCenter)
                        .then(
                            if (expanded || !available) Modifier
                            else Modifier.background(menuInk.copy(alpha = if (isLight) 0.14f else 0.20f), shape),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painterResource(R.drawable.ic_player_mic),
                        contentDescription = tr("vocal_sep_title", "人声与伴奏分离"),
                        colorFilter = ColorFilter.tint(iconColor),
                        modifier = Modifier.size(21.dp),
                    )
                }

                if (expanded && available && height > 64.dp) {
                    Text(
                        text = "$percent%",
                        color = percentTextColor,
                        style = percentStyle,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp),
                    )
                }
            }
        }
    }
}