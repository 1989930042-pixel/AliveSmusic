// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Shape
import btm.m.auraplayer.ui.navigation.NavigationMaterial
import btm.m.auraplayer.ui.navigation.NavigationStyle
import btm.m.auraplayer.ui.navigation.withNavigationHighlight
import btm.m.auraplayer.ui.navigation.alive.AliveMaterial
import btm.m.auraplayer.ui.navigation.alive.aliveSurface
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.kyant.backdrop.Backdrop as KyantBackdrop

/**
 * 固定玻璃胶囊配方：50% 不透明度、50% 高光、80% 内晕光。
 * 播放页倍速/定时/人声伴奏分离胶囊与全屏过场卡片共用，不跟随导航/Alive 材质的自定义参数。
 */
internal val STATUS_CAPSULE_RECIPE = NavigationMaterial(opacity = 50, highlight = 50, innerGlow = 80)
internal val STATUS_CAPSULE_ALIVE_MATERIAL = AliveMaterial.Default.copy(
    tintScale = .5f,
    rimAlpha = AliveMaterial.Default.rimAlpha * .5f,
    glowAlpha = AliveMaterial.Default.glowAlpha * .8f,
    glowPressedAlpha = AliveMaterial.Default.glowPressedAlpha * .8f,
)
private val StatusCapsuleDefaultRadius: (Size) -> Float = { size -> minOf(size.width, size.height) / 2f }

/**
 * 播放页持久/工具胶囊统一固定材质：直接复用定时倒计时胶囊的配方与回退底色，
 * 不跟随主题风格/Expressive/OneUI 分支，也不读取通用菜单 tint。
 */
@Composable
internal fun Modifier.playerStatusCapsuleSurface(
    navigationStyle: String,
    shape: Shape,
    backdrop: KyantBackdrop?,
    miuixBackdrop: MiuixBackdrop?,
    aliveMaterial: Boolean = true,
    aliveRadius: (Size) -> Float = StatusCapsuleDefaultRadius,
): Modifier = statusCapsuleMaterial(
    navigationStyle = navigationStyle,
    shape = shape,
    fallbackBackground = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = .92f),
    dark = MiuixTheme.colorScheme.surface.luminance() < .5f,
    aliveMaterial = aliveMaterial,
    backdrop = backdrop,
    miuixBackdrop = miuixBackdrop,
    aliveRadius = aliveRadius,
)

/**
 * 固定材质胶囊/浮层表面：根据当前导航材质分派 Alive / Hyper / Soft 玻璃实现，
 * 不可用或关闭高级材质时退回纯色背景。
 */
@Composable
internal fun statusCapsuleMaterial(
    navigationStyle: String,
    shape: Shape,
    fallbackBackground: Color,
    dark: Boolean,
    aliveMaterial: Boolean,
    backdrop: KyantBackdrop?,
    miuixBackdrop: MiuixBackdrop?,
    aliveRadius: (Size) -> Float = StatusCapsuleDefaultRadius,
): Modifier {
    if (!aliveMaterial) return Modifier.background(fallbackBackground, shape)
    val recipe = STATUS_CAPSULE_RECIPE
    val advanced = LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported()
    if (navigationStyle == NavigationStyle.SMOOTH.preferenceValue || usesSolidGlass()) {
        return Modifier.background(fallbackBackground, shape)
    }
    if (usesAliveGlass()) {
        val kyant = backdrop ?: if (miuixBackdrop != null) rememberKyantBackdropFromMiuix(miuixBackdrop) else null
        return if (advanced && kyant != null) {
            Modifier.aliveSurface(
                backdrop = kyant,
                shape = shape,
                radius = aliveRadius,
                dark = dark,
                accent = MiuixTheme.colorScheme.primary,
                material = STATUS_CAPSULE_ALIVE_MATERIAL,
                fallback = fallbackBackground,
            )
        } else {
            Modifier.background(fallbackBackground, shape)
        }
    }
    if (navigationStyle == NavigationStyle.HYPER_OS.preferenceValue || navigationStyle == NavigationStyle.ALIVE.preferenceValue) {
        val miuix = miuixBackdrop ?: if (backdrop != null) rememberMiuixBackdropSource(backdrop) else null
        return if (advanced && miuix != null) {
            Modifier
                .materialOptics(shape, recipe, dark, followLight = false)
                .miuixHyperGlassSurface(
                    backdrop = miuix,
                    shape = shape,
                    material = GlassNavigationBarDefaults.material(),
                    stroke = GlassNavigationBarDefaults.stroke().withNavigationHighlight(recipe),
                    shadow = GlassShadows.Float.withMaterialShadow(recipe.shadowScale()),
                    fill = MiuixTheme.colorScheme.surfaceContainer,
                    alpha = 1f,
                    navigationMaterial = recipe,
                )
        } else {
            Modifier
                .background(fallbackBackground, shape)
                .materialOptics(shape, recipe, dark, followLight = false)
        }
    }
    return if (advanced && backdrop != null) {
        Modifier.softGlassSurface(
            backdrop = backdrop,
            shape = shape,
            fill = MiuixTheme.colorScheme.surfaceContainer,
            thick = true,
            dark = dark,
            navigationMaterial = recipe,
            opticsInnerGlow = true,
            opticsFollowLight = false,
        )
    } else {
        Modifier.background(fallbackBackground, shape)
    }
}