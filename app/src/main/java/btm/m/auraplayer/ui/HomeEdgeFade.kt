// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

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

/**
 * 首页普通横滑列表的左右边缘渐隐：
 * 仅在某一侧确实还有可滚动内容时，把内容层在屏幕边缘 28dp 内羽化到透明；
 * 位于列表起点/终点时不裁掉首尾卡片，不会在静止状态把第一张卡片的左缘淡掉。
 */
@Composable
internal fun homeHorizontalEdgeFade(
    state: LazyListState,
    fadeWidth: Dp = 28.dp,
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
    fadeWidth: Dp = 28.dp,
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
                        colors = listOf(Color.Black.copy(alpha = 1f - startFade), Color.Black),
                        startX = 0f,
                        endX = fadePx,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (fadePx > 0f && endFade > 0.01f) {
                drawRect(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Black, Color.Black.copy(alpha = 1f - endFade)),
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
    LazyRow(
        modifier = modifier.fillMaxWidth().then(fade),
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = horizontalArrangement,
        content = content,
    )
}
