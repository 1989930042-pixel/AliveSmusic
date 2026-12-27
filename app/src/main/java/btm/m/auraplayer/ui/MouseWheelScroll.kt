// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * 带鼠标滚轮支持的垂直 LazyColumn。
 * 平板/手机连接鼠标后，滚轮事件在 Initial pass 中直接换算为列表滚动，避免被外层手势或自定义下拉刷新吞掉，
 * 同时兼容触屏拖动、惯性滚动和现有 overscroll 效果。
 */
@Composable
fun WheelLazyColumn(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    reverseLayout: Boolean = false,
    verticalArrangement: Arrangement.Vertical =
        if (!reverseLayout) Arrangement.Top else Arrangement.Bottom,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    flingBehavior: FlingBehavior = ScrollableDefaults.flingBehavior(),
    userScrollEnabled: Boolean = true,
    overscrollEffect: OverscrollEffect? = rememberOverscrollEffect(),
    content: LazyListScope.() -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val stepPx = with(density) { 64.dp.toPx() }
    val stateRef = rememberUpdatedState(state)
    val scrollEnabledRef = rememberUpdatedState(userScrollEnabled)
    val wheelEvents = remember { Channel<Float>(Channel.UNLIMITED) }
    LaunchedEffect(wheelEvents) {
        for (first in wheelEvents) {
            // Coalesce a burst of wheel events into one scroll step instead of launching a
            // coroutine per event (trackpads can emit dozens per frame).
            var total = first
            while (true) {
                total += wheelEvents.tryReceive().getOrNull() ?: break
            }
            stateRef.value.scrollBy(total)
        }
    }
    val wheelModifier = Modifier.pointerInput(Unit) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.type != PointerEventType.Scroll || !scrollEnabledRef.value) continue
                if (event.changes.any { it.isConsumed }) continue
                val change = event.changes.firstOrNull { it.scrollDelta != Offset.Zero } ?: continue
                val delta = change.scrollDelta.y * stepPx
                if (delta == 0f) continue
                val current = stateRef.value
                val canScroll = if (delta > 0f) current.canScrollForward else current.canScrollBackward
                if (!canScroll) continue
                event.changes.forEach { it.consume() }
                wheelEvents.trySend(delta)
            }
        }
    }
    // 整页任意列表滚动时，统一让尚未发起的封面请求与装饰动效暂停，停稳后再恢复；
    // 只读派生的滚动布尔值，列表滚动本身不会重组行内容。
    val scrolling by remember(state) { derivedStateOf { state.isScrollInProgress } }
    CompositionLocalProvider(LocalFastScrolling provides scrolling) {
        LazyColumn(
            modifier = modifier.then(wheelModifier),
            state = state,
            contentPadding = contentPadding,
            reverseLayout = reverseLayout,
            verticalArrangement = verticalArrangement,
            horizontalAlignment = horizontalAlignment,
            flingBehavior = flingBehavior,
            userScrollEnabled = userScrollEnabled,
            overscrollEffect = overscrollEffect,
            content = content,
        )
    }
}

/**
 * 距离列表底部约 [threshold] 项时提前触发下一页加载，避免滚到分页尾部才出现加载等待。
 * 只在可见区间变化时检查，不读取正式组合期状态。
 */
@Composable
internal fun PrefetchNearEnd(
    listState: LazyListState,
    enabled: Boolean,
    threshold: Int = 10,
    onLoadMore: () -> Unit,
) {
    val latestOnLoadMore = rememberUpdatedState(onLoadMore)
    val latestEnabled = rememberUpdatedState(enabled)
    LaunchedEffect(listState, threshold) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible to info.totalItemsCount
        }.distinctUntilChanged().collect { (lastVisible, total) ->
            if (latestEnabled.value && total > 0 && lastVisible >= total - threshold) {
                latestOnLoadMore.value()
            }
        }
    }
}
