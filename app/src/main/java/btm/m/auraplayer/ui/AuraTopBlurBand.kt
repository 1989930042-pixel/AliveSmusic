// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.ui.navigation.alive.aliveContainerTint
import btm.m.auraplayer.ui.navigation.alive.rememberAliveMaterial
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 页面顶部按钮行的统一高度，也是顶部模糊渐隐带覆盖的按钮行范围。 */
internal val AuraTopBarRowHeight = 56.dp

internal fun auraTopBlurBandHeight(statusTop: Dp, rowHeight: Dp = AuraTopBarRowHeight): Dp =
    statusTop + rowHeight

internal fun auraTopBlurGradient(tint: Color): Array<Pair<Float, Color>> = arrayOf(
    0f to tint,
    0.34f to tint.copy(alpha = tint.alpha * 0.86f),
    0.66f to tint.copy(alpha = tint.alpha * 0.44f),
    0.88f to tint.copy(alpha = tint.alpha * 0.12f),
    1f to Color.Transparent,
)

/**
 * 页面顶部模糊渐隐带：只覆盖状态栏 + 顶部按钮行，模糊半径与着色强度
 * 全部来自 Alive 材质统一设置（blur / tintScale 百分比），下方用连续渐变收口。
 */
@Composable
internal fun AuraTopBlurBand(
    backdrop: MiuixBackdrop?,
    modifier: Modifier = Modifier,
    rowHeight: Dp = AuraTopBarRowHeight,
    strength: () -> Float = { 1f },
) {
    val aliveMaterial = rememberAliveMaterial()
    val surface = MiuixTheme.colorScheme.surface
    val accent = MiuixTheme.colorScheme.primary
    val dark = surface.luminance() < .5f
    val tint = remember(dark, accent, aliveMaterial.tintScale) {
        aliveContainerTint(dark, accent, aliveMaterial.tintScale)
    }
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bandHeight = auraTopBlurBandHeight(statusTop, rowHeight)
    // 一镜展开/收起期间继续实时模糊采样：源页先被整页快照录下来，若在转场开始就关掉模糊，
    // 顶部模糊带会跟着快照退化成静态染色，看起来就是“一镜展开时顶部模糊消失”。
    val advanced = LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported() && backdrop != null
    val blurScale = LocalAuraBlurScale.current
    // 模糊半径统一受省电/热状态/一镜展开分档控制；底部 Alive 栏的实时玻璃采样不在此处降级。
    val blurRadiusPx = with(LocalDensity.current) { (aliveMaterial.blur * blurScale()).toPx() }
    val bandActive by remember(strength) { derivedStateOf { strength() > 0.01f } }
    val gradient = remember(tint) { Brush.verticalGradient(*auraTopBlurGradient(tint)) }
    Box(
        modifier
            .fillMaxWidth()
            .height(bandHeight)
            .graphicsLayer { alpha = strength().coerceIn(0f, 1f) },
    ) {
        // 遮罩完全隐藏时不组合模糊着色器与渐变层，避免静止页面持续占用 GPU。
        if (bandActive) {
            val activeBackdrop = backdrop
            if (advanced && activeBackdrop != null && blurRadiusPx > 0.01f) {
                Box(
                    Modifier
                        .matchParentSize()
                        .progressiveTextureBlur(
                            backdrop = activeBackdrop,
                            shape = RectangleShape,
                            blurRadius = blurRadiusPx,
                            gradient = ProgressiveBlur.Top.copy(curve = .5f),
                        ),
                )
            }
            if (tint.alpha > 0.001f) {
                Box(Modifier.matchParentSize().background(gradient))
            }
        }
    }
}
