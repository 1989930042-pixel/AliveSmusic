// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.util.SparseArray
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

// 模糊揭示样式使用的底色不透明度（冷启动圆形揭示用不透明纯色底，避免透出未完成内容）。
private const val VEIL_TINT_ALPHA = 0.94f
private const val VEIL_MAX_REVEAL_BLUR_DP = 16f
// 冷启动毛玻璃遮罩：外圈保持半透明白（透出被模糊的首页形成磨砂玻璃），整页轻模糊随揭示同步收敛到清晰。
private const val COLD_START_GLASS_ALPHA = 0.86f
private const val COLD_START_GLASS_BLUR_DP = 22f
// 中心统一晕开：轻柔起势、舒展打开、末尾长尾收住；720ms 兼顾优雅与冷启动速度。
private val AuraRevealEasing = CubicBezierEasing(0.24f, 0.02f, 0.14f, 1f)
private const val COLD_START_REVEAL_MS = 720
private const val COLD_START_MIN_COVER_MS = 90L
private const val COLD_START_START_PROBE_MS = 80L
private const val AURA_LOGO_TEXT = "AliveSmusic"
// 冷启动品牌字揭示着色器：只作用于中央约 150dp 的小离屏层，波前经过文字时做局部模糊与轻微折射；
// 全屏遮罩只用单次径向渐变绘制（不再对整屏做离屏 RenderEffect 与多采样）。
private const val WORDMARK_REVEAL_AGSL = """
uniform shader content;
uniform float2 center;
uniform float2 resolution;
uniform float hole;
uniform float feather;
uniform float progress;
uniform float blurRadius;

half4 main(float2 fragCoord) {
    float2 delta = fragCoord - center;
    float dist = length(delta);
    float soft = max(feather * 0.42, 0.001);
    float maskFactor = smoothstep(hole - soft, hole + soft, dist);
    if (maskFactor <= 0.001) {
        return half4(0.0);
    }
    float2 dir = delta / max(dist, 0.001);
    float2 lo = float2(0.5, 0.5);
    float2 hi = resolution - float2(0.5, 0.5);
    float travel = 1.0 - progress * 0.35;
    // Primary wavefront plus a decaying trailing wave for a layered water ripple.
    float frontBand = 1.0 - smoothstep(0.0, soft * 1.55, abs(dist - hole));
    float trailBand = 1.0 - smoothstep(0.0, soft * 1.30, abs(dist - (hole - soft * 1.70)));
    float bend = (frontBand + trailBand * 0.30) * travel;
    float2 base = fragCoord - dir * (bend * feather * 0.62);
    float band = max(frontBand, trailBand * 0.55);
    half4 col;
    if (band > 0.015) {
        float br = blurRadius * band;
        col = content.eval(clamp(base, lo, hi)) * 0.20;
        col += content.eval(clamp(base + float2(br, 0.0), lo, hi)) * 0.10;
        col += content.eval(clamp(base - float2(br, 0.0), lo, hi)) * 0.10;
        col += content.eval(clamp(base + float2(0.0, br), lo, hi)) * 0.10;
        col += content.eval(clamp(base - float2(0.0, br), lo, hi)) * 0.10;
        col += content.eval(clamp(base + float2(br * 0.7, br * 0.7), lo, hi)) * 0.10;
        col += content.eval(clamp(base + float2(-br * 0.7, br * 0.7), lo, hi)) * 0.10;
        col += content.eval(clamp(base + float2(br * 0.7, -br * 0.7), lo, hi)) * 0.10;
        col += content.eval(clamp(base + float2(-br * 0.7, -br * 0.7), lo, hi)) * 0.10;
        // Dispersion: split R/B radial samples for a subtle warm/cool fringe at the wavefront.
        float split = max(frontBand, trailBand * 0.45) * feather * 0.085;
        half4 warm = content.eval(clamp(base + dir * split, lo, hi));
        half4 cool = content.eval(clamp(base - dir * split, lo, hi));
        float w = frontBand * 0.72;
        float g = frontBand * 0.06;
        col = half4(
            col.r * (1.0 - w) + warm.r * w,
            col.g * (1.0 - g) + (warm.g * 0.5 + cool.g * 0.5) * g,
            col.b * (1.0 - w) + cool.b * w,
            col.a
        );
    } else {
        // Very light dispersion tail just outside the front; local to the wordmark layer.
        float split = (1.0 - smoothstep(0.0, soft * 2.2, abs(dist - hole))) * soft * 0.065;
        col = content.eval(clamp(base, lo, hi));
        if (split > 0.05) {
            half4 warm = content.eval(clamp(base + dir * split, lo, hi));
            half4 cool = content.eval(clamp(base - dir * split, lo, hi));
            col = half4(
                col.r * 0.65 + warm.r * 0.35,
                col.g,
                col.b * 0.65 + cool.b * 0.35,
                col.a
            );
        }
    }
    return col * maskFactor;
}
"""
private const val CIRCULAR_FEATHER_DP = 30f
private const val CIRCULAR_EDGE_PAD_DP = 10f
private const val WORDMARK_LAYER_SIZE_DP = 150f

/**
 * 文字局部揭示着色器与两个交替复用的 RenderEffect 包装，避免逐帧分配 JNI 对象。
 * 两个槽位各自持有独立的 RuntimeShader，避免同一 shader 被多个 effect 共享时触发厂商渲染问题。
 */
private class AuraWordmarkRevealShader(
    val shaders: Array<RuntimeShader>,
    val effects: Array<androidx.compose.ui.graphics.RenderEffect>,
) {
    var slot: Int = 0
}

/** 中心晕开的波前半径：与全屏遮罩和中央文字着色器共用同一公式，保证文字和遮罩同步晕开。 */
private fun circularHole(p: Float, maxRadius: Float, soft: Float, edgePad: Float): Float =
    -soft + p * (maxRadius + soft * 2f + edgePad)
// 首屏与私人 FM 预览就绪后，再给整页其余请求一小段收尾窗口；能在这段时间内完成就真正等完再揭罩，
// 超时则直接进入揭示，避免被榜单/关注等慢尾段拖长。
private const val COLD_START_FULL_GRACE_MS = 180L
// 揭罩前在遮罩下方留一小段稳定时间：覆盖私人 FM 卡片 100ms 淡入与首帧布局落定，揭罩后不再闪动。
private const val COLD_START_SETTLE_MS = 140L
// 首屏硬上限：首屏顶部数据+私人 FM 视觉预热都没回也先放行，绝不长期卡住。
private const val COLD_START_MAX_WAIT_MS = 1800L

/** 遮罩揭示样式：冷启动用中心圆形扩散；心动页/酷狗猜你喜欢沿用模糊转清晰。 */
internal enum class AuraRevealStyle { Blur, Circular }

/** 半径按 0.5px 吸附后复用 BlurEffect，避免逐帧新建 RenderEffect 对象。 */
private fun cachedAuraBlurEffect(cache: SparseArray<BlurEffect>, radiusPx: Float): BlurEffect {
    val key = (radiusPx * 2f).roundToInt().coerceAtLeast(1)
    cache.get(key)?.let { return it }
    val r = key / 2f
    return BlurEffect(r, r, TileMode.Clamp).also { cache.put(key, it) }
}

/**
 * 全屏遮罩状态：加载期间整屏盖住当前内容（不挂整屏 RenderEffect）；完成后按样式从中心揭示：
 * 冷启动为圆形扩散变清，心动页等沿用模糊→清晰，避免内容切换时出现白屏或突然跳变。
 */
@Stable
internal class AuraBlurVeilState(initialCovered: Boolean = false) {
    var active by mutableStateOf(initialCovered)
        private set
    var loading by mutableStateOf(initialCovered)
        private set
    internal val progress = Animatable(if (initialCovered) 0f else 1f)

    suspend fun cover() {
        progress.stop()
        progress.snapTo(0f)
        loading = true
        active = true
    }

    suspend fun reveal(durationMs: Int = COLD_START_REVEAL_MS) {
        loading = false
        progress.stop()
        if (durationMs <= 0) {
            progress.snapTo(1f)
            active = false
            return
        }
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMs, easing = AuraRevealEasing))
        active = false
    }

    fun cancel() {
        loading = false
        active = false
    }
}

@Composable
internal fun rememberAuraBlurVeilState(key: Any? = Unit): AuraBlurVeilState =
    remember(key) { AuraBlurVeilState() }

/**
 * 盖在页面内容上的模糊揭示容器。内容本身不做透明度闪烁：
 * 「模糊→清晰」样式只在揭示阶段挂模糊；冷启动「圆形毛玻璃」样式在加载期就对整页做轻模糊（22dp），
 * 揭示时模糊半径随进度平滑收敛到 0，配合半透明玻璃遮罩从中心晕开，清晰度变化不驱动列表重组。
 */
@Composable
internal fun AuraBlurRevealHost(
    state: AuraBlurVeilState,
    modifier: Modifier = Modifier,
    loadingLabel: String? = null,
    style: AuraRevealStyle = AuraRevealStyle.Blur,
    content: @Composable () -> Unit,
) {
    val noMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    val active = state.active
    // 显式读取 loading：揭示开始时立刻重组掉加载胶囊，而不是等 active=false 才消失。
    val loading = state.loading
    // 模糊样式只在短促的揭示阶段挂模糊；冷启动圆形样式全程（含加载期）给整页一层轻毛玻璃模糊，
    // 揭示时半径从 22dp 平滑衰减到 0（只改 RenderEffect 半径，不触发布局/组合）。
    val attachRevealBlur = when (style) {
        AuraRevealStyle.Blur -> active && !loading && !noMotion
        AuraRevealStyle.Circular -> active && !noMotion
    }
    val blurCache = remember { SparseArray<BlurEffect>(96) }
    Box(modifier) {
        Box(
            Modifier
                .fillMaxSize()
                .then(
                    if (attachRevealBlur) {
                        Modifier.graphicsLayer {
                            // 半径只在绘制层读取 progress，随揭示连续衰减并按 0.5px 档缓存 BlurEffect，
                            // 避免分档跳变造成的“阶梯感”，也不触发布局/组合重组。
                            val reveal = state.progress.value.coerceIn(0f, 1f)
                            val blurDp = if (style == AuraRevealStyle.Blur) {
                                VEIL_MAX_REVEAL_BLUR_DP * (1f - reveal).pow(1.6f)
                            } else {
                                COLD_START_GLASS_BLUR_DP * (1f - reveal).pow(1.5f)
                            }
                            val radiusPx = blurDp.dp.toPx()
                            renderEffect = if (radiusPx > 0.5f) {
                                cachedAuraBlurEffect(blurCache, radiusPx)
                            } else {
                                null
                            }
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            content()
        }
        if (active) {
            AuraBlurVeilOverlay(
                progress = { state.progress.value },
                loading = loading,
                loadingLabel = loadingLabel,
                style = style,
                modifier = Modifier.matchParentSize().zIndex(20f),
            )
        }
    }
}

/** 冷启动中心品牌环形字：主题蓝 AliveSmusic 沿圆环排列，无底圆、无胶片，做同一个揭示层的组成部分。 */
private fun DrawScope.drawAuraColdStartWordmark(
    center: Offset,
    radius: Float,
    scale: Float,
    alpha: Float,
    primary: Color,
    textPaint: android.graphics.Paint,
) {
    if (alpha <= 0.004f) return
    // 圆形排列品牌字：沿圆环逐字旋转，顶部起始、顺时针均匀排布一圈。
    textPaint.color = primary.toArgb()
    textPaint.textSize = 13.sp.toPx() * scale
    textPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
    val fm = textPaint.fontMetrics
    val baselineShift = (fm.ascent + fm.descent) * 0.5f
    val ringRadius = radius * scale * 0.70f
    val count = AURA_LOGO_TEXT.length
    val step = 360f / count
    val start = -180f + step * 0.5f
    val native = drawContext.canvas.nativeCanvas
    for (i in 0 until count) {
        native.save()
        native.rotate(start + i * step, center.x, center.y)
        native.drawText(
            AURA_LOGO_TEXT[i].toString(),
            center.x,
            center.y - ringRadius - baselineShift,
            textPaint,
        )
        native.restore()
    }
}

/**
 * 冷启动遮罩：主题浅色为白 / 深色为黑，外圈保持 [outerAlpha] 半透明（透出下层已模糊的首页形成毛玻璃），
 * 从中心用羽化圆窗向外柔和晕开。全程只用单一主题底色与波前羽化，不含暗色噪点/色散/描边；
 * 玻璃质感由遮罩半透明 + 下层整页轻模糊 + 中心柔光共同构成。
 */
private fun DrawScope.drawCircularRevealMask(
    center: Offset,
    hole: Float,
    soft: Float,
    maskColor: Color,
    outerAlpha: Float,
) {
    val outer = (hole + soft).coerceAtLeast(0.001f)
    val inner = (hole - soft).coerceAtLeast(0f)
    val start = (inner / outer).coerceIn(0f, 0.999f)
    val span = 1f - start
    fun tint(a: Float) = Color(
        red = maskColor.red,
        green = maskColor.green,
        blue = maskColor.blue,
        alpha = (a * outerAlpha).coerceIn(0f, 1f),
    )
    val stops = ArrayList<Pair<Float, Color>>(8)
    fun addStop(frac: Float, color: Color) {
        val pos = frac.coerceIn(0f, 1f)
        if (stops.isEmpty() || pos > stops.last().first + 0.0008f) stops += pos to color
    }
    addStop(0f, tint(0f))
    if (start > 0.001f) addStop(start, tint(0f))
    fun ramp(frac: Float) = start + span * frac
    // 柔和的白雾羽化：中段略微提亮形成一点毛玻璃高光感，但全部保持同一底色、无暗边。
    addStop(ramp(0.16f), tint(0.075f))
    addStop(ramp(0.34f), tint(0.24f))
    addStop(ramp(0.52f), tint(0.49f))
    addStop(ramp(0.66f), tint(0.72f))
    addStop(ramp(0.82f), tint(0.90f))
    addStop(1f, tint(1f))
    drawRect(
        brush = Brush.radialGradient(
            colorStops = stops.toTypedArray(),
            center = center,
            radius = outer,
        ),
    )
}

/**
 * 中央 150dp 小图层：加载期直接绘制环形 AliveSmusic（无 shader、无离屏层）；
 * 揭示期使用标准 Compose graphicsLayer + 局部 AGSL，只对这个 150dp 区域做模糊/轻扭曲，
 * 波前扫过后由父级移除，不再参与后续帧绘制。
 */
@Composable
private fun CircularWordmarkReveal(
    progress: () -> Float,
    primary: Color,
    maxRadiusPx: Float,
    activeReveal: Boolean,
    modifier: Modifier = Modifier,
) {
    val textPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = android.graphics.Paint.Align.CENTER
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD)
        }
    }
    // 两个独立 shader + 两个 RenderEffect 交替使用；创建失败时退回文字 alpha 淡出，不影响全屏径向遮罩。
    val reveal = remember {
        runCatching {
            val shaderA = RuntimeShader(WORDMARK_REVEAL_AGSL)
            val shaderB = RuntimeShader(WORDMARK_REVEAL_AGSL)
            val effectA = AndroidRenderEffect.createRuntimeShaderEffect(shaderA, "content").asComposeRenderEffect()
            val effectB = AndroidRenderEffect.createRuntimeShaderEffect(shaderB, "content").asComposeRenderEffect()
            AuraWordmarkRevealShader(arrayOf(shaderA, shaderB), arrayOf(effectA, effectB))
        }.getOrNull()
    }
    val revealState = reveal
    val layerModifier = if (activeReveal && revealState != null) {
        Modifier.graphicsLayer {
            val p = progress().coerceIn(0f, 1f)
            val feather = CIRCULAR_FEATHER_DP.dp.toPx()
            val soft = feather * 0.42f
            val hole = circularHole(p, maxRadiusPx.coerceAtLeast(1f), soft, CIRCULAR_EDGE_PAD_DP.dp.toPx())
            revealState.slot = revealState.slot xor 1
            val slot = revealState.slot
            val shader = revealState.shaders[slot]
            val halfW = size.width * 0.5f
            val halfH = size.height * 0.5f
            shader.setFloatUniform("center", halfW, halfH)
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("hole", hole)
            shader.setFloatUniform("feather", feather)
            shader.setFloatUniform("progress", p)
            shader.setFloatUniform("blurRadius", 8.dp.toPx())
            renderEffect = revealState.effects[slot]
        }
    } else {
        Modifier
    }
    Box(modifier.then(layerModifier)) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val wordmarkRadius = 62.dp.toPx()
            if (!activeReveal) {
                drawAuraColdStartWordmark(center, wordmarkRadius, 1f, 1f, primary, textPaint)
            } else if (reveal == null) {
                // 无 shader 兜底：按波前位置同步淡出。
                val p = progress().coerceIn(0f, 1f)
                val feather = CIRCULAR_FEATHER_DP.dp.toPx()
                val soft = feather * 0.42f
                val hole = circularHole(p, maxRadiusPx.coerceAtLeast(1f), soft, CIRCULAR_EDGE_PAD_DP.dp.toPx())
                val inner = wordmarkRadius * 0.55f
                val outer = wordmarkRadius * 1.12f
                val fade = ((hole - inner) / (outer - inner)).coerceIn(0f, 1f)
                val alpha = 1f - fade
                if (alpha > 0.004f) {
                    drawAuraColdStartWordmark(center, wordmarkRadius, 1f, alpha, primary, textPaint)
                }
            } else {
                drawAuraColdStartWordmark(center, wordmarkRadius, 1f, 1f, primary, textPaint)
            }
        }
    }
}

@Composable
private fun AuraBlurVeilOverlay(
    progress: () -> Float,
    loading: Boolean,
    loadingLabel: String?,
    style: AuraRevealStyle,
    modifier: Modifier,
) {
    val surface = MiuixTheme.colorScheme.surface
    val container = MiuixTheme.colorScheme.surfaceContainer
    val primary = MiuixTheme.colorScheme.primary
    val onContainer = MiuixTheme.colorScheme.onSurfaceVariantSummary
    BoxWithConstraints(
        modifier
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
            .drawBehind {
                // 只在绘制阶段读取进度：状态变化只重绘遮罩，不触发每帧重组/布局。
                val p = progress().coerceIn(0f, 1f)
                val center = Offset(size.width * 0.5f, size.height * 0.5f)
                val maxRadius = hypot(size.width, size.height) * 0.5f
                if (style == AuraRevealStyle.Circular) {
                    // 冷启动毛玻璃遮罩：浅色白 / 深色黑的外圈保持半透明（下层整页轻模糊透出磨砂质感），
                    // 中心用羽化圆窗向外晕开；中心叠一层随揭示淡出的柔光，衬出玻璃的通透层次。
                    val darkSurface = surface.luminance() < 0.5f
                    val circularMask = if (darkSurface) Color.Black else Color.White
                    val feather = CIRCULAR_FEATHER_DP.dp.toPx()
                    val soft = feather * 0.42f
                    val hole = circularHole(p, maxRadius, soft, CIRCULAR_EDGE_PAD_DP.dp.toPx())
                    val glow = (1f - p).coerceIn(0f, 1f).pow(2.2f)
                    if (hole - soft < maxRadius) {
                        drawCircularRevealMask(center, hole, soft, circularMask, COLD_START_GLASS_ALPHA - 0.12f * (1f - glow))
                    }
                    if (glow > 0.01f) {
                        val glowRadius = 240.dp.toPx() * (0.86f + 0.14f * (1f - glow))
                        val strength = (if (darkSurface) 0.10f else 0.28f) * glow
                        drawCircle(
                            brush = Brush.radialGradient(
                                colorStops = arrayOf(
                                    0f to Color.White.copy(alpha = strength),
                                    0.42f to Color.White.copy(alpha = strength * 0.55f),
                                    1f to Color.White.copy(alpha = 0f),
                                ),
                                center = center,
                                radius = glowRadius,
                            ),
                            radius = glowRadius,
                            center = center,
                        )
                    }
                } else if (p <= 0.002f) {
                    // 模糊样式：未开始揭示（含加载期）铺满磨砂底色；与揭示起始边缘同透明度，无闪变。
                    drawRect(surface.copy(alpha = VEIL_TINT_ALPHA))
                } else {
                    // 模糊样式：径向到屏幕四角后继续淡出，避免末尾突然切掉。
                    val edge = (p * 1.04f).coerceIn(0.001f, 0.996f)
                    val fade = (1f - p).pow(1.35f)
                    val edgeAlpha = VEIL_TINT_ALPHA * fade
                    val inner = (edge * 0.46f).coerceAtLeast(0.0005f)
                    drawRect(
                        brush = Brush.radialGradient(
                            colorStops = arrayOf(
                                0f to surface.copy(alpha = 0f),
                                inner to surface.copy(alpha = edgeAlpha * 0.26f),
                                edge to surface.copy(alpha = edgeAlpha),
                                1f to surface.copy(alpha = edgeAlpha),
                            ),
                            center = center,
                            radius = maxRadius,
                        ),
                    )
                }
            },
    ) {
        if (style == AuraRevealStyle.Circular) {
            val density = LocalDensity.current
            val maxRadiusPx = hypot(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()) * 0.5f
            val featherPx = with(density) { CIRCULAR_FEATHER_DP.dp.toPx() }
            val softPx = featherPx * 0.42f
            val edgePadPx = with(density) { CIRCULAR_EDGE_PAD_DP.dp.toPx() }
            val wordmarkOuterPx = with(density) {
                62.dp.toPx() * 0.70f + 16.sp.toPx() + 8.dp.toPx()
            }
            // 波前完全扫过文字后移除小图层，后续帧只剩一次全屏径向渐变。
            val wordmarkPassed by remember(maxRadiusPx, softPx, edgePadPx, wordmarkOuterPx) {
                derivedStateOf {
                    val p = progress().coerceIn(0f, 1f)
                    p > 0.001f &&
                        circularHole(p, maxRadiusPx.coerceAtLeast(1f), softPx, edgePadPx) - softPx >= wordmarkOuterPx
                }
            }
            if (!wordmarkPassed) {
                CircularWordmarkReveal(
                    progress = progress,
                    primary = primary,
                    maxRadiusPx = maxRadiusPx,
                    activeReveal = !loading,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(WORDMARK_LAYER_SIZE_DP.dp),
                )
            }
        } else {
            AnimatedVisibility(
                visible = loading && loadingLabel != null,
                modifier = Modifier.align(Alignment.Center),
                enter = fadeIn(AuraMotion.scaledTween(220)) + scaleIn(AuraMotion.scaledTween(260), initialScale = 0.90f),
                exit = fadeOut(tween(170)) + scaleOut(tween(190), targetScale = 0.92f),
            ) {
                if (loadingLabel != null) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AuraBlurVeilSpinner()
                        Text(
                            loadingLabel,
                            fontSize = 12.sp,
                            color = onContainer.copy(alpha = 0.78f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AuraBlurVeilSpinner() {
    val color = MiuixTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "auraBlurVeilSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(980, easing = LinearEasing)),
        label = "auraBlurVeilSpinnerAngle",
    )
    Canvas(Modifier.size(20.dp)) {
        rotate(angle) {
            drawArc(
                color = color,
                startAngle = -90f,
                sweepAngle = 270f,
                useCenter = false,
                style = Stroke(width = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
    }
}

/**
 * 冷启动闸门：按进程只触发一次。冷启动首页全部可见分区加载完成前，整页盖着模糊遮罩 + 加载胶囊；
 * 全部就绪后等两帧布局稳定，再从中心向四周晕开。遮罩下方直接渲染真实首页内容并全速加载封面，
 * 不用骨架替换真实分区；等待条件只包含首页可见数据，会员/已购等附属请求不参与。
 */
@Stable
internal class AuraColdStartGateState(
    initialPending: Boolean,
) {
    var pending by mutableStateOf(initialPending)
    // 冷启动 claim 成功时首帧就同步盖上遮罩，不再等 refresh 把 loading 置 true，避免先闪一帧空内容。
    val veil = AuraBlurVeilState(initialCovered = initialPending)
}

/** 进程级冷启动占位：同一进程只在第一次真实展示首页时播放一次。 */
internal object AuraColdStartClaims {
    private const val RUNNING = 1
    private const val DONE = 2
    private val states = HashMap<String, Int>()

    @Synchronized
    fun tryBegin(scope: String): Boolean {
        if (states.containsKey(scope)) return false
        states[scope] = RUNNING
        return true
    }

    @Synchronized
    fun complete(scope: String) {
        states[scope] = DONE
    }

    @Synchronized
    fun release(scope: String) {
        if (states[scope] == RUNNING) states.remove(scope)
    }

    @Synchronized
    fun isDone(scope: String): Boolean = states[scope] == DONE

    @Synchronized
    internal fun resetForTest() {
        states.clear()
    }
}

/** 只创建一次进程级冷启动闸门状态，不在这里读取 loading，避免把高频加载状态提升到根壳重组。 */
@Composable
internal fun rememberAuraColdStartGateState(scope: String): AuraColdStartGateState {
    val claimed = remember(scope) { AuraColdStartClaims.tryBegin(scope) }
    return remember(scope) {
        AuraColdStartGateState(initialPending = claimed)
    }
}

/**
 * 根级冷启动闸门：等待首页首屏顶部数据（推荐、雷达封面、每日推荐）与私人 FM 预览卡视觉预热全部就绪，
 * 再给整页加载一小段收尾/稳定窗口；首页首屏与私人 FM 在该窗口内已完成，随后才从中心圆形扩散揭示。
 */
@Composable
internal fun AuraHomeColdStartGateBinder(
    model: btm.m.auraplayer.AuraViewModel,
    homeContent: String,
    state: AuraColdStartGateState,
    revealDurationMs: Int = COLD_START_REVEAL_MS,
) {
    val loading = when (homeContent) {
        "qq" -> model.qqLoading || model.qqSpotlightLoading ||
            model.qqChartsLoading || model.qqDiscoverAlbumsLoading
        "kugou" -> model.kugouLoading || model.kugouHomeLoading ||
            model.kugouChartsLoading || model.kugouGuessLoading
        "bilibili" -> model.bilibiliHomeLoading
        "local" -> !model.libraryReady
        else -> model.cloudHomeLoading
    }
    // 网易云首屏就绪要求：推荐/雷达/每日推荐顶部数据已落定（避免稍后“今日精选”从上方插入把 FM 顶下去），
    // 且可见时私人 FM 预览卡的歌曲、封面、取色全部预热完成；榜单/关注/发现专辑等慢尾段不阻塞。
    val neteaseFirstScreenReady = model.cloudHomeFirstScreenReady || model.cloudHomeFailed
    val personalFmVisible = model.account != null &&
        "personal_fm" !in model.settings.value.homeLayout(btm.m.auraplayer.data.HomeSectionTarget.NETEASE).hidden
    val personalFmSettled = !personalFmVisible ||
        (model.roamingPreviewSong != null && model.roamingPreviewVisualReady) ||
        (model.roamingPreviewSong == null && !model.roamingPreviewLoading)
    val ready = when (homeContent) {
        "qq" -> model.qqRecommended.isNotEmpty() || model.qqPlaylists.isNotEmpty() || model.qqFailed
        "kugou" -> model.kugouRecommended.isNotEmpty() || model.kugouPlaylists.isNotEmpty() ||
            model.kugouDailySongs.isNotEmpty() || model.kugouNewSongs.isNotEmpty() || model.kugouFailed
        "bilibili" -> model.bilibiliHomeSongs.isNotEmpty() || model.bilibiliHomeFailed
        "local" -> model.libraryReady
        else -> neteaseFirstScreenReady && (personalFmSettled || model.cloudHomeFailed)
    }
    AuraColdStartGateEffect(state, loading, ready, revealDurationMs, scope = "home")
}

@Composable
internal fun rememberAuraColdStartGate(
    scope: String,
    loading: Boolean,
    revealDurationMs: Int = COLD_START_REVEAL_MS,
): AuraColdStartGateState {
    val state = rememberAuraColdStartGateState(scope)
    AuraColdStartGateEffect(state, loading, ready = false, revealDurationMs = revealDurationMs, scope = scope)
    return state
}

@Composable
private fun AuraColdStartGateEffect(
    state: AuraColdStartGateState,
    loading: Boolean,
    ready: Boolean,
    revealDurationMs: Int,
    scope: String,
) {
    val claimedAtEntry = remember(state) { state.pending }
    if (!claimedAtEntry) return
    val latestLoading by rememberUpdatedState(loading)
    val latestReady by rememberUpdatedState(ready)
    val noMotion = LocalReduceMotion.current || LocalStaticAod.current || AuraMotion.reduced
    LaunchedEffect(state) {
        var completed = false
        try {
            val coverAt = withFrameNanos { it }
            // 给首页 refresh 协程一点起跑时间：若 120ms 内既没有加载也没有内容（例如用户隐藏了全部分区），
            // 直接放行，不为了等遮罩而硬拖时间。
            var started = latestLoading || latestReady
            if (!started) {
                started = withTimeoutOrNull(COLD_START_START_PROBE_MS) {
                    snapshotFlow { latestLoading || latestReady }.first { it }
                } == true
            }
            // 等首屏顶部与私人 FM 视觉预热就绪；有硬上限兜底，不等待发现专辑/榜单/心动等慢尾段，
            // 也不会出现 loading 标志卡住导致遮罩停留 10 秒的情况。
            var readyTimedOut = false
            if (started && !latestReady) {
                readyTimedOut = withTimeoutOrNull(COLD_START_MAX_WAIT_MS) {
                    snapshotFlow { latestReady }.first { it }
                } == null
            }
            if (started && !readyTimedOut) {
                // 首屏与 FM 已齐：若整页刷新只差最后一点，用一小段收尾窗口尽量等它全部加载完；
                // 超时则不继续拖，避免被慢接口拖长遮罩。
                if (latestLoading) {
                    withTimeoutOrNull(COLD_START_FULL_GRACE_MS) {
                        snapshotFlow { latestLoading }.first { !it }
                    }
                }
                // 遮罩下面再稳定一小会：让私人 FM 卡片入场淡入、主题色和首帧布局全部落定，
                // 圆形扩散开始时看到的就是完整稳定首屏，揭罩后不再补图/变位置。
                if (!noMotion) delay(COLD_START_SETTLE_MS)
            }
            val coveredMs = (withFrameNanos { it } - coverAt) / 1_000_000L
            val minCover = if (noMotion) 80L else COLD_START_MIN_COVER_MS
            if (coveredMs < minCover) delay(minCover - coveredMs)
            // 遮罩下方的真实内容已经渲染并在并发加载封面，等两帧让首屏布局稳定后再揭示。
            withFrameNanos { }
            withFrameNanos { }
            state.pending = false
            val duration = if (noMotion) 180 else revealDurationMs
            AuraColdStartClaims.complete(scope)
            completed = true
            state.veil.reveal(duration)
        } finally {
            if (state.veil.active) state.veil.cancel()
            if (!completed && !AuraColdStartClaims.isDone(scope)) {
                AuraColdStartClaims.release(scope)
            }
        }
    }
}
