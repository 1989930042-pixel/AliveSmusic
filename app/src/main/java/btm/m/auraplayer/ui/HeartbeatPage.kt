// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.HeartbeatFeedMerge
import btm.m.auraplayer.data.Song
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val HEARTBEAT_LIMIT = 30
// 滑动到距底部还剩这么多行时自动续页，用户几乎感觉不到等待。
internal const val HEARTBEAT_LOAD_MORE_AHEAD = 6

/**
 * 当前生效的云端音源（底栏「心动」页用）。与首页/收藏页的口径一致：
 * 明确的单音源优先（默认音乐服务、首页内容）；「全部（聚合）」或本地首页时按已登录音源推断。
 */
internal fun heartbeatSource(model: AuraViewModel): String {
    val settings = model.settings.value
    for (candidate in listOf(settings.cloudSource, settings.homeContent)) {
        if (candidate == "qq" || candidate == "netease" || candidate == "kugou") return candidate
    }
    return when {
        model.account != null -> "netease"
        model.qqAccount != null || model.app.qqCookie.isNotBlank() -> "qq"
        model.kugouLoggedIn -> "kugou"
        else -> "netease"
    }
}

/** 心动：按当前音乐服务展示个性化推荐。此前整页写死酷狗，QQ/网易云音源下会播到酷狗歌曲并提示未登录酷狗。 */
@Composable
internal fun HeartbeatPage(model: AuraViewModel, padding: PaddingValues, open: (String) -> Unit) {
    when (heartbeatSource(model)) {
        "kugou" -> KugouGuessPage(model, padding, onLogin = { open("login") })
        "qq" -> SourceHeartbeatPage(model, padding, source = "qq", onLogin = { open("qq_login") })
        else -> SourceHeartbeatPage(model, padding, source = "netease", onLogin = { open("login") })
    }
}

/**
 * 心动/猜你喜欢刷新与首屏的揭示行：新行首次组合就从透明轻微上浮并逐条错峰。
 * 旧行不再整体淡出成空白，换一批期间由全屏模糊遮罩承接；AOD / 减少动效下直接静态显示。
 */
@Composable
internal fun RefreshRevealRow(
    order: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val staticAod = LocalStaticAod.current || LocalReduceMotion.current
    val progress = remember { Animatable(if (staticAod) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            val wait = order.coerceIn(0, 8) * 24L
            if (wait > 0) delay(wait)
            progress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }
    Box(
        modifier.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * 12.dp.toPx()
        },
    ) {
        content()
    }
}

private class HeartbeatFeedState {
    var songs by mutableStateOf<List<Song>>(emptyList())
    var loading by mutableStateOf(true)
    var failed by mutableStateOf(false)
    var batch by mutableIntStateOf(0)
    // 无限加载：page 是已成功续到的页数（0 = 只有首屏）；loadingMore/moreFailed 控制尾行与自动重试。
    var page by mutableIntStateOf(0)
    var loadingMore by mutableStateOf(false)
    var moreFailed by mutableStateOf(false)
}

@Composable
private fun SourceHeartbeatPage(
    model: AuraViewModel,
    padding: PaddingValues,
    source: String,
    onLogin: () -> Unit,
) {
    val state = remember(source) { HeartbeatFeedState() }
    val scope = rememberCoroutineScope()
    val loggedIn = if (source == "qq") {
        model.qqAccount != null || model.app.qqCookie.isNotBlank()
    } else {
        model.account != null
    }
    val sessionKey = if (source == "qq") {
        model.qqAccount?.userId ?: if (model.app.qqCookie.isNotBlank()) 1L else 0L
    } else {
        model.account?.userId ?: 0L
    }
    LaunchedEffect(model.account?.userId, model.cloudEnabled) {
        if (model.cloudEnabled && model.account != null) model.refreshRoamingPreview()
    }
    LaunchedEffect(source, sessionKey, state.batch) {
        if (!loggedIn) {
            state.songs = emptyList()
            state.loading = false
            state.failed = false
            state.loadingMore = false
            state.moreFailed = false
            return@LaunchedEffect
        }
        state.loading = true
        state.failed = false
        state.loadingMore = false
        state.moreFailed = false
        try {
            val previous = state.songs.mapTo(hashSetOf()) { it.key }
            val loaded = runCatching {
                if (source == "qq") model.loadQqHeartbeatSongs(state.batch, previous)
                else model.fetchCloudDailySongs(refresh = state.batch > 0)
            }.getOrNull().orEmpty()
            if (loaded.isNotEmpty()) {
                val fresh = loaded.distinctBy { it.key }
                state.songs = (if (state.batch > 0) fresh.sortedBy { it.key in previous } else fresh).take(HEARTBEAT_LIMIT)
                state.page = 0
                state.failed = false
            } else if (state.songs.isEmpty()) {
                state.failed = true
            }
        } finally {
            state.loading = false
        }
    }

    // 无限加载：滑到距底部几行时自动续一页；接口暂时没新歌就把现有列表洗牌铺到后面，保证永远滑不到底。
    val loadMore: () -> Unit = {
        if (loggedIn && !state.loading && !state.loadingMore && !state.moreFailed && state.songs.isNotEmpty()) {
            val startedBatch = state.batch
            state.loadingMore = true
            scope.launch {
                val seen = state.songs
                val nextPage = state.page + 1
                val fresh: List<Song>? = try {
                    when (source) {
                        "qq" -> model.loadQqHeartbeatMore(nextPage, seen)
                        else -> model.loadNeteaseHeartbeatMore(nextPage, seen)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                try {
                    if (state.batch != startedBatch) return@launch
                    val merged = HeartbeatFeedMerge.append(seen, fresh)
                    if (merged == null) {
                        state.moreFailed = true
                    } else {
                        state.songs = merged
                        state.page = nextPage
                    }
                } finally {
                    if (state.batch == startedBatch) state.loadingMore = false
                }
            }
        }
    }
    val songs = state.songs
    val pageScroll = LocalPageScroll.current
    val haptics = LocalHapticFeedback.current
    val veil = rememberAuraBlurVeilState(source to sessionKey)
    val noMotion = LocalReduceMotion.current || LocalStaticAod.current
    val listState = rememberLazyListState()
    var refreshSpin by remember(source) { mutableIntStateOf(0) }
    var refreshing by remember(source) { mutableStateOf(false) }
    val refreshBatch: () -> Unit = {
        if (!loggedIn) {
            onLogin()
        } else if (!refreshing && !state.loading) {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            refreshSpin++
            refreshing = true
            scope.launch {
                val hadSongs = state.songs.isNotEmpty()
                try {
                    // 保留旧列表在遮罩下面，遮罩完整盖住换批过程，不再先把旧列表淡出成空白。
                    if (hadSongs && !noMotion) veil.cover()
                    state.failed = false
                    state.loading = true
                    state.batch++
                    // 批次切换前已同步置 loading=true，这里不会误把旧的空闲状态当成加载完成。
                    snapshotFlow { state.loading }.first { !it }
                    if (hadSongs) {
                        withFrameNanos { }
                        listState.scrollToItem(0)
                        if (!noMotion) {
                            withFrameNanos { }
                            withFrameNanos { }
                            veil.reveal(480)
                        }
                    }
                } finally {
                    if (veil.active) veil.cancel()
                    refreshing = false
                }
            }
        }
    }
    val nearListEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount > 0 && last >= info.totalItemsCount - HEARTBEAT_LOAD_MORE_AHEAD
        }
    }
    LaunchedEffect(nearListEnd, state.songs.size, state.loading, state.loadingMore, state.moreFailed, loggedIn) {
        if (nearListEnd && loggedIn && !state.loading && !state.loadingMore && !state.moreFailed && state.songs.isNotEmpty()) {
            loadMore()
        }
    }
    AuraBlurRevealHost(
        state = veil,
        modifier = Modifier.fillMaxSize(),
        loadingLabel = tr("refreshing", "正在刷新…"),
    ) {
    WheelLazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (pageScroll != null) Modifier.nestedScroll(pageScroll.nestedScrollConnection) else Modifier),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item("heartbeat_personal_fm_$source") {
            PersonalFmHomeCardSection(
                model = model,
                horizontalPadding = 18.dp,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp),
                onLoginNeeded = onLogin,
            )
        }
        item("heartbeat_header_$source") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(top = 2.dp, bottom = 8.dp),
            ) {
                Text(
                    tr("heartbeat_summary", "根据你的听歌口味推荐，可随时换一批"),
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GuessChip(tr("play_all", "播放全部"), primary = true) {
                        if (songs.isNotEmpty()) model.play(songs, 0, shuffle = false)
                    }
                    GuessChip(tr("shuffle", "随机播放")) {
                        if (songs.isNotEmpty()) model.play(songs, 0, shuffle = true)
                    }
                    GuessChip(tr("refresh", "换一批"), leadingRefresh = true, spin = refreshSpin, onClick = refreshBatch)
                }
            }
        }
        if (songs.isEmpty()) {
            item("heartbeat_state_$source") {
                when {
                    !loggedIn -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (source == "qq") tr("qq_login_required", "请先登录 QQ音乐") else tr("login_required", "请先登录网易云音乐"),
                            color = MiuixTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable(onClick = onLogin),
                        )
                    }
                    state.loading -> SongListSkeleton(rows = 6, horizontalPadding = 18.dp)
                    else -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (state.failed) tr("heartbeat_failed", "获取心动推荐失败，点「换一批」重试") else tr("heartbeat_empty", "暂无心动推荐"),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(songs, key = { index, song -> "heartbeat-$source-$index-${song.key}" }) { index, song ->
                RefreshRevealRow(
                    order = index % 20,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    SongRow(
                        song = song,
                        model = model,
                        onClick = { model.playFromListTap(songs, index) },
                    )
                }
            }
            item("heartbeat_more_$source") {
                when {
                    state.loadingMore -> SongListSkeleton(rows = 2, horizontalPadding = 18.dp)
                    state.moreFailed -> Box(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            tr("load_more_retry", "加载失败，点击重试"),
                            color = MiuixTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                state.moreFailed = false
                                loadMore()
                            },
                        )
                    }
                    else -> Spacer(Modifier.fillMaxWidth().padding(bottom = 8.dp))
                }
            }
        }
    }
    }
}