// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import btm.m.auraplayer.ui.AuraMotion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import btm.m.auraplayer.ui.LocalStaticAod
import btm.m.auraplayer.ui.performAuraConfirm

/**
 * 播放页按钮统一触感：按下瞬间发一次轻确认，与喜欢按钮 / 倍速定时胶囊同一手感。
 * 跟随 [MutableInteractionSource] 的按压态触发，因此按钮是否真的可点（clickable enabled）由调用方决定传参。
 */
@Composable
internal fun rememberPressHaptic(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    val pressed by interactionSource.collectIsPressedAsState()
    LaunchedEffect(pressed) {
        if (pressed && enabled) haptics.performAuraConfirm()
    }
}

/**
 * Replaces the circular ripple with a press scale-up plus a HYPER-style bloom:
 * a soft accent halo behind the control and a white core glow over it.
 */
@Composable
internal fun Modifier.playerHyperPress(
    interactionSource: MutableInteractionSource,
    glowColor: Color,
    pressScale: Float = 1.15f,
): Modifier {
    val staticAod = LocalStaticAod.current
    val pressed by interactionSource.collectIsPressedAsState()
    // 所有走这套按压光晕的播放页按钮（播放/暂停、上一首/下一首、模式、收藏、歌词、队列、更多、迷你播放器…）
    // 统一补上按下触感；AOD/减少动效下仍保留触感，不依赖动画。
    rememberPressHaptic(interactionSource)
    val scale by animateFloatAsState(
        targetValue = if (pressed && !staticAod) pressScale else 1f,
        animationSpec = if (staticAod) snap() else spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "playerPressScale",
    )
    val glow by animateFloatAsState(
        targetValue = if (pressed && !staticAod) 1f else 0f,
        animationSpec = if (staticAod) snap() else AuraMotion.scaledTween(150),
        label = "playerPressGlow",
    )
    return this
        .graphicsLayer {
            transformOrigin = TransformOrigin(0.5f, 0.5f)
            scaleX = scale
            scaleY = scale
        }
        .drawWithContent {
            if (!staticAod && glow > 0.01f) {
                val haloRadius = size.minDimension * 0.95f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            glowColor.copy(alpha = 0.55f * glow),
                            glowColor.copy(alpha = 0.20f * glow),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = haloRadius,
                    ),
                    radius = haloRadius,
                )
            }
            drawContent()
            if (!staticAod && glow > 0.01f) {
                val coreRadius = size.minDimension * 0.62f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.30f * glow),
                            Color.White.copy(alpha = 0.10f * glow),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = coreRadius,
                    ),
                    radius = coreRadius,
                )
            }
        }
}

/**
 * 首页卡片按钮的按压反馈：pointerInput 直接跟踪按下（不经过 clickable 的按压判定延迟，
 * 快速点一下也会立刻响应），弹簧放大 + 白色高光闪光（画在内容之上，不被胶囊背景遮挡）。
 * 动画值只在绘制阶段读取，不触发逐帧重组。
 */
@Composable
internal fun Modifier.homePressBloom(
    glowColor: Color,
    pressScale: Float = 1.16f,
    flashAlpha: Float = 0.36f,
    flashScale: Float = 0.78f,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val staticAod = LocalStaticAod.current
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val scale = remember { Animatable(1f) }
    val flash = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    return this
        .graphicsLayer {
            transformOrigin = TransformOrigin(0.5f, 0.5f)
            scaleX = scale.value
            scaleY = scale.value
        }
        .drawWithContent {
            drawContent()
            val f = flash.value
            if (!staticAod && f > 0.01f) {
                val radius = size.maxDimension * flashScale
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = flashAlpha * f),
                            glowColor.copy(alpha = 0.24f * f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width / 2f, size.height / 2f),
                        radius = radius,
                    ),
                    radius = radius,
                )
            }
        }
        .pointerInput(enabled, staticAod) {
            if (!enabled) return@pointerInput
            detectTapGestures(
                onPress = {
                    if (!staticAod) haptics.performAuraConfirm()
                    if (!staticAod) {
                        scope.launch { scale.animateTo(pressScale, AuraMotion.scaledTween(80, easing = FastOutSlowInEasing)) }
                        scope.launch { flash.animateTo(1f, AuraMotion.scaledTween(60)) }
                    }
                    val released = tryAwaitRelease()
                    if (released) {
                        scope.launch {
                            if (!staticAod) {
                                // 快速点按也补足一次完整的「弹一下」，不会因为松手太快看不到反馈。
                                if (scale.value < pressScale * 0.86f) {
                                    scale.animateTo(pressScale, AuraMotion.scaledTween(55, easing = FastOutSlowInEasing))
                                }
                                launch { flash.animateTo(0f, AuraMotion.scaledTween(220)) }
                                scale.animateTo(
                                    1f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                            }
                        }
                    } else {
                        scope.launch {
                            scale.animateTo(1f, AuraMotion.scaledTween(120))
                            flash.animateTo(0f, AuraMotion.scaledTween(120))
                        }
                    }
                },
                onTap = { currentOnClick() },
            )
        }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            if (enabled) {
                onClick {
                    currentOnClick()
                    true
                }
            } else {
                disabled()
            }
        }
}

/**
 * 歌单 Hero 全部操作按钮（圆形与播放胶囊）共用的即时按压反馈：
 * - pointerInput 在按下瞬间直接驱动，不经过 clickable 的按压判定延迟；
 * - 弹簧放大 1.08，光晕与白色高光都按控件自身外轮廓（圆形 / 胶囊）绘制，形状完全一致；
 * - 常态不发光，松手或取消立即回落。
 */
@Composable
internal fun Modifier.heroActionPress(
    glowColor: Color,
    pressScale: Float = 1.08f,
    enabled: Boolean = true,
    onClick: () -> Unit,
): Modifier {
    val staticAod = LocalStaticAod.current
    val haptics = LocalHapticFeedback.current
    val currentOnClick by rememberUpdatedState(onClick)
    val scale = remember { Animatable(1f) }
    val glow = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    return this
        .graphicsLayer {
            transformOrigin = TransformOrigin(0.5f, 0.5f)
            scaleX = scale.value
            scaleY = scale.value
        }
        .drawWithContent {
            val g = glow.value
            val capsuleRadius = CornerRadius(size.height / 2f, size.height / 2f)
            if (!staticAod && g > 0.01f) {
                // 同形柔光：按按钮高度比例向外扩几层胶囊圆角光晕，圆形自然得到圆形光晕。
                val steps = listOf(
                    0.16f to 0.055f,
                    0.11f to 0.09f,
                    0.065f to 0.14f,
                )
                for ((expandRatio, alpha) in steps) {
                    val expand = size.height * expandRatio
                    val w = size.width + expand * 2f
                    val h = size.height + expand * 2f
                    val r = h / 2f
                    drawRoundRect(
                        color = glowColor.copy(alpha = alpha * g),
                        topLeft = Offset(-expand, -expand),
                        size = androidx.compose.ui.geometry.Size(w, h),
                        cornerRadius = CornerRadius(r, r),
                    )
                }
            }
            drawContent()
            if (!staticAod && g > 0.01f) {
                // 白色核心高光同样贴合控件轮廓：圆形是圆形高光，胶囊是横向胶囊高光。
                drawRoundRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.03f * g),
                            Color.White.copy(alpha = 0.13f * g),
                            Color.White.copy(alpha = 0.03f * g),
                            Color.Transparent,
                        ),
                    ),
                    size = size,
                    cornerRadius = capsuleRadius,
                )
            }
        }
        .pointerInput(enabled, staticAod) {
            if (!enabled) return@pointerInput
            detectTapGestures(
                onPress = {
                    if (!staticAod) haptics.performAuraConfirm()
                    if (!staticAod) {
                        scope.launch { scale.animateTo(pressScale, AuraMotion.scaledTween(68, easing = FastOutSlowInEasing)) }
                        scope.launch { glow.animateTo(1f, AuraMotion.scaledTween(48)) }
                    }
                    val released = tryAwaitRelease()
                    if (released) {
                        scope.launch {
                            if (!staticAod) {
                                if (scale.value < pressScale * 0.88f) {
                                    scale.animateTo(pressScale, AuraMotion.scaledTween(42, easing = FastOutSlowInEasing))
                                }
                                launch { glow.animateTo(0f, AuraMotion.scaledTween(190)) }
                                scale.animateTo(
                                    1f,
                                    spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMedium,
                                    ),
                                )
                            }
                        }
                    } else {
                        scope.launch {
                            scale.animateTo(1f, AuraMotion.scaledTween(110))
                            glow.animateTo(0f, AuraMotion.scaledTween(100))
                        }
                    }
                },
                onTap = { currentOnClick() },
            )
        }
        .semantics(mergeDescendants = true) {
            role = Role.Button
            if (enabled) {
                onClick {
                    currentOnClick()
                    true
                }
            } else {
                disabled()
            }
        }
}
