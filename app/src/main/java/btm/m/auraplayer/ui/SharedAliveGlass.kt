// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.ui.navigation.alive.AliveMaterial
import btm.m.auraplayer.ui.navigation.alive.rememberAliveMaterialSettings
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow

/**
 * 播放器「更多」面板及其级联菜单共用的轻量 Alive 毛玻璃参数。
 * 模糊 / 高光 / 白底不透明度 / 阴影都来自设置- Alive 材质自定义，多处弹层共享同一口径。
 */
@Immutable
internal data class SharedAliveGlassStyle(
    val blur: Dp,
    val surfaceAlpha: Float,
    val highlightAlpha: Float,
    val glowAlpha: Float,
    val rimWidth: Dp,
    val shadowAlpha: Float,
    val enabled: Boolean,
)

@Composable
internal fun rememberSharedAliveGlassStyle(): SharedAliveGlassStyle {
    val settings = rememberAliveMaterialSettings()
    val material = remember(settings) { settings.material() }
    return sharedAliveGlassStyleFor(material)
}

/** 纯函数映射，便于单测共享参数口径。 */
internal fun sharedAliveGlassStyleFor(material: AliveMaterial): SharedAliveGlassStyle {
    val defaults = AliveMaterial.Default
    // 轻量方向：Alive 默认 14dp 的 100% 映射到 10dp，调节仍按 0~200% 线性缩放。
    val blur = (material.blur * 0.714f).coerceIn(0.dp, 24.dp)
    val tintScale = (material.tintScale / defaults.tintScale).coerceIn(0f, 2f)
    val rimScale = (material.rimAlpha / defaults.rimAlpha).coerceIn(0f, 2f)
    val glowScale = (material.glowAlpha / defaults.glowAlpha).coerceIn(0f, 3f)
    return SharedAliveGlassStyle(
        blur = blur,
        // 100% 着色强度对应 64% 白底，与更多面板原观感一致；0% 为通透玻璃，200% 接近实白。
        surfaceAlpha = (0.64f * tintScale).coerceIn(0f, 0.96f),
        highlightAlpha = (0.42f * rimScale).coerceIn(0f, 0.94f),
        glowAlpha = (0.12f * glowScale).coerceIn(0f, 0.55f),
        rimWidth = (0.8.dp * (0.85f + 0.15f * rimScale)).coerceIn(0.4.dp, 1.8.dp),
        shadowAlpha = material.shadowAlpha.coerceIn(0f, 2f),
        enabled = true,
    )
}

/**
 * 与播放器更多面板同款的白色半透明毛玻璃表面。
 * 高级材质关闭或缺少背景采样时退化为半透明白底，避免纯色硬切。
 */
@Composable
internal fun Modifier.sharedAliveGlass(
    backdrop: Backdrop?,
    shape: Shape,
    shadowRadius: Dp? = null,
    showBorder: Boolean = true,
): Modifier {
    val style = rememberSharedAliveGlassStyle()
    val advanced = backdrop != null &&
        LocalAdvancedMaterialEnabled.current &&
        top.yukonga.miuix.kmp.material.isRuntimeShaderSupported() &&
        !LocalSeamlessLiteChrome.current

    if (!advanced) {
        val fallback = Modifier.clip(shape).background(Color.White.copy(alpha = (style.surfaceAlpha + 0.22f).coerceIn(0f, 1f)), shape)
        return if (showBorder && style.highlightAlpha > 0.01f) {
            fallback.border(style.rimWidth, Color.White.copy(alpha = (style.highlightAlpha * 0.7f).coerceIn(0f, 0.8f)), shape)
        } else fallback
    }

    val shadowModifier = if (shadowRadius != null && style.shadowAlpha > 0.01f) {
        val alpha = (0.16f * style.shadowAlpha).coerceIn(0f, 0.42f)
        Modifier.shadow(
            elevation = shadowRadius,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = alpha),
            spotColor = Color.Black.copy(alpha = alpha),
        )
    } else Modifier

    val borderBrush = Brush.verticalGradient(
        0f to Color.White.copy(alpha = (style.highlightAlpha + style.glowAlpha).coerceIn(0f, 0.96f)),
        0.46f to Color.White.copy(alpha = (style.highlightAlpha * 0.52f + style.glowAlpha * 0.35f).coerceIn(0f, 0.85f)),
        1f to Color.White.copy(alpha = (style.highlightAlpha * 0.24f + style.glowAlpha * 0.15f).coerceIn(0f, 0.6f)),
    )
    val glass = shadowModifier
        .clip(shape)
        .drawLiquidGlassBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                if (style.blur.value > 0.05f) blur(style.blur.toPx())
            },
            highlight = { if (style.highlightAlpha > 0.005f) Highlight.Default.copy(alpha = style.highlightAlpha) else null },
            shadow = { null },
            innerShadow = null,
            onDrawSurface = {
                drawRect(Color.White.copy(alpha = style.surfaceAlpha.coerceIn(0f, 1f)))
                if (style.glowAlpha > 0.005f) {
                    // 内晕光：沿面板上缘铺一层柔白光，随 Alive "内晕光" 参数联动。
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.White.copy(alpha = (style.glowAlpha * 1.6f).coerceIn(0f, 0.45f)),
                            0.35f to Color.White.copy(alpha = style.glowAlpha * 0.55f),
                            0.75f to Color.Transparent,
                        ),
                    )
                }
            },
            useMochi = false,
            thick = false,
            followAppGlassMaterial = false,
        )
    return if (showBorder && (style.highlightAlpha + style.glowAlpha) > 0.01f) {
        glass.border(style.rimWidth, borderBrush, shape)
    } else glass
}

/** 给非 Composable 位置（如 popup modifier 构造）用：带固定默认外形的共享玻璃。 */
@Composable
internal fun sharedAliveGlassStyleSnapshot(): SharedAliveGlassStyle = rememberSharedAliveGlassStyle()