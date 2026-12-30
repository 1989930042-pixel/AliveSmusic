// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Arrangement

/** 横滑列表两侧羽化宽度：收窄到 32dp，只柔和裁掉贴边部分，避免大片卡片被浅色背景洗白。 */
internal const val HOME_EDGE_FADE_WIDTH_DP = 32

/** 羽化蒙版四段 alpha：0 为最外侧全透明，1 为内侧不裁剪；过渡集中在外侧，内侧尽快恢复原图。 */
private val HomeEdgeFadeStopAlphas = floatArrayOf(0f, 0.44f, 0.80f, 1f)
private val HomeEdgeFadeStopPositions = floatArrayOf(0f, 0.30f, 0.62f, 1f)

internal fun homeEdgeFadeStops(
    fade: Float,
    reverse: Boolean = false,
): Array<Pair<Float, Color>> {
    val progress = fade.coerceIn(0f, 1f)
    val stops = HomeEdgeFadeStopAlphas.indices.map { index ->
        val position = HomeEdgeFadeStopPositions[index]
        val alpha = (1f - progress) + progress * HomeEdgeFadeStopAlphas[index]
        position to Color.Black.copy(alpha = alpha.coerceIn(0f, 1f))
    }
    if (!reverse) return stops.toTypedArray()
    // 右侧蒙版从内侧（alpha=1）过渡到外侧（alpha=0）。
    // Brush.horizontalGradient 要求 colorStops 位置按升序排列；原实现直接把位置倒序
    // （1, .68, .34, 0）传给 Shader，右侧渐变实际失效，导致左边羽化、右边硬切的明显不对称。
    return stops.reversed()
        .map { (position, color) -> (1f - position) to color }
        .toTypedArray()
}

/**
 * 首页普通横滑列表的左右边缘渐隐：
 * 仅在某一侧确实还有可滚动内容时，把内容层在屏幕边缘 32dp 内羽化到透明；
 * 位于列表起点/终点时不裁掉首尾卡片，不会在静止状态把第一张卡片的左缘淡掉。
 */
@Composable
internal fun homeHorizontalEdgeFade(
    state: LazyListState,
    fadeWidth: Dp = HOME_EDGE_FADE_WIDTH_DP.dp,
): Modifier {
    val canScrollBackward by remember(state) {
        derivedStateOf { state.firstVisibleItemIndex > 0 || state.firstVisibleItemScrollOffset > 0 }
    }
    val canScrollForward by remember(state) {
        derivedStateOf { state.canScrollForward }
    }
    return homeConditionalEdgeFade(
        startVisible = canScrollBackward,
        endVisible = canScrollForward,
        fadeWidth = fadeWidth,
    )
}

/** 通用左右边缘羽化：由调用方决定两侧是否还有可滚动内容（如 CoverFlow 进度）。 */
@Composable
internal fun homeConditionalEdgeFade(
    startVisible: Boolean,
    endVisible: Boolean,
    fadeWidth: Dp = HOME_EDGE_FADE_WIDTH_DP.dp,
): Modifier {
    val fadePx = with(LocalDensity.current) { fadeWidth.toPx() }
    val startFade by animateFloatAsState(
        targetValue = if (startVisible) 1f else 0f,
        animationSpec = tween(160),
        label = "homeEdgeStartFade",
    )
    val endFade by animateFloatAsState(
        targetValue = if (endVisible) 1f else 0f,
        animationSpec = tween(160),
        label = "homeEdgeEndFade",
    )
    return Modifier
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            if (fadePx > 0f && startFade > 0.01f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = homeEdgeFadeStops(startFade),
                        startX = 0f,
                        endX = fadePx,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (fadePx > 0f && endFade > 0.01f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = homeEdgeFadeStops(endFade, reverse = true),
                        startX = size.width - fadePx,
                        endX = size.width,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** 首页普通横滑列表统一外壳：自动持有 LazyListState 并应用左右边缘渐隐。 */
@Composable
internal fun HomeEdgeFadeLazyRow(
    contentPadding: PaddingValues = PaddingValues(0.dp),
    horizontalArrangement: Arrangement.Horizontal = Arrangement.Start,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    content: LazyListScope.() -> Unit,
) {
    val fade = homeHorizontalEdgeFade(state)
    // MochiOverscroll：横向滑到边界时橡皮筋式越界回弹，且默认不把越界手势透传给父级。
    ProvideMochiOverscroll {
        LazyRow(
            modifier = modifier.fillMaxWidth().then(fade),
            state = state,
            contentPadding = contentPadding,
            horizontalArrangement = horizontalArrangement,
            content = content,
        )
    }
}
