// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.KUGOU_ROAMING_PROVIDER
import btm.m.auraplayer.data.HeartbeatFeedMerge
import btm.m.auraplayer.data.Song
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 心动：酷狗个性化推荐歌曲，支持全部播放、随机播放与换一批。 */
@Composable
internal fun KugouGuessPage(model: AuraViewModel, padding: PaddingValues, onLogin: () -> Unit = {}) {
    LaunchedEffect(model.cloudEnabled) { model.refreshKugouGuess() }
    LaunchedEffect(model.account?.userId, model.cloudEnabled) {
        if (model.cloudEnabled && model.account != null) model.refreshRoamingPreview()
    }
    // 和收藏页一样把列表滚动交给页面级 ScrollBehavior，大标题才会跟着收成顶栏小标题。
    val pageScroll = LocalPageScroll.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val veil = rememberAuraBlurVeilState(Unit)
    val noMotion = LocalReduceMotion.current || LocalStaticAod.current
    val listState = rememberLazyListState()
    var spin by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    // 无限加载：首屏来自 model.kugouGuessSongs，滑到底后把续页结果累积到 extraSongs；「换一批」清空重置。
    var extraSongs by remember { mutableStateOf<List<Song>>(emptyList()) }
    var loadingMore by remember { mutableStateOf(false) }
    var moreFailed by remember { mutableStateOf(false) }
    val songs = remember(model.kugouGuessSongs, extraSongs) { model.kugouGuessSongs + extraSongs }
    LaunchedEffect(model.kugouLoggedIn) {
        if (model.kugouFmPreviewSong == null) model.refreshKugouFmPreview()
    }
    val loadMore: () -> Unit = {
        if (!loadingMore && !moreFailed && !refreshing && !model.kugouGuessLoading && songs.isNotEmpty()) {
            loadingMore = true
            scope.launch {
                val seen = songs
                val baseCount = model.kugouGuessSongs.size
                val fresh: List<Song>? = try {
                    model.loadKugouGuessMore(seen)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
                try {
                    val merged = HeartbeatFeedMerge.append(seen, fresh)
                    if (merged == null) {
                        moreFailed = true
                    } else {
                        extraSongs = merged.drop(baseCount)
                    }
                } finally {
                    loadingMore = false
                }
            }
        }
    }
    val refreshBatch: () -> Unit = {
        if (!refreshing && !model.kugouGuessLoading) {
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            spin++
            refreshing = true
            scope.launch {
                val hadSongs = songs.isNotEmpty()
                extraSongs = emptyList()
                moreFailed = false
                try {
                    if (hadSongs && !noMotion) veil.cover()
                    model.refreshKugouGuess(force = true)
                    if (model.kugouGuessLoading) {
                        snapshotFlow { model.kugouGuessLoading }.first { !it }
                    }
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
    LaunchedEffect(nearListEnd, songs.size, loadingMore, moreFailed, model.kugouGuessLoading) {
        if (nearListEnd && !loadingMore && !moreFailed && !refreshing && !model.kugouGuessLoading && songs.isNotEmpty()) {
            loadMore()
        }
    }
    val pageMargin = LocalAuraLayout.current.pageMargin
    val railBleed = LocalRailContentInset.current
    val fmHorizontalPadding = pageMargin + railBleed
    // 与首页统一：列表只保留上下内距，FM 舞台按整屏宽度布局，其余内容自己补左右 pageMargin。
    val listPadding = PaddingValues(
        top = padding.calculateTopPadding(),
        bottom = padding.calculateBottomPadding(),
    )
    AuraBlurRevealHost(
        state = veil,
        modifier = Modifier.fillMaxSize(),
        loadingLabel = tr("refreshing", "正在刷新…"),
    ) {
    WheelLazyColumn(
        state = listState,
        // 必须占满可用高度，否则列表短时滚动联动不成立，大标题收不起来，
        // 顶栏看起来就和收藏页不是一个动效。
        modifier = Modifier
            .fillMaxSize()
            .then(if (pageScroll != null) Modifier.nestedScroll(pageScroll.nestedScrollConnection) else Modifier),
        contentPadding = listPadding,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item("heartbeat_personal_fm_kugou") {
            PersonalFmHomeCardSection(
                model = model,
                horizontalPadding = fmHorizontalPadding,
                endPadding = pageMargin,
                edgeFadeEnabled = true,
                provider = KUGOU_ROAMING_PROVIDER,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 16.dp),
                onLoginNeeded = onLogin,
            )
        }
        item("guess_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = pageMargin)
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GuessChip(tr("play_all", "播放全部"), primary = true) {
                    if (songs.isNotEmpty()) model.play(songs, 0, shuffle = false)
                }
                GuessChip(tr("shuffle", "随机播放")) {
                    if (songs.isNotEmpty()) model.play(songs, 0, shuffle = true)
                }
                GuessChip(tr("refresh", "换一批"), leadingRefresh = true, spin = spin, onClick = refreshBatch)
            }
        }
        if (songs.isEmpty()) {
            item("guess_state") {
                when {
                    model.kugouGuessLoading -> SongListSkeleton(rows = 6, horizontalPadding = pageMargin)
                    else -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text(
                            if (model.kugouGuessFailed) tr("heartbeat_failed", "获取心动推荐失败，点「换一批」重试")
                            else tr("heartbeat_empty", "暂无心动推荐"),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        } else {
            itemsIndexed(songs, key = { index, song -> "guess-$index-${song.key}" }) { index, song ->
                Box(Modifier.fillMaxWidth().padding(horizontal = pageMargin)) {
                    SongRow(
                        song = song,
                        model = model,
                        onClick = { model.playFromListTap(songs, index) },
                    )
                }
            }
            item("guess_more") {
                when {
                    loadingMore -> SongListSkeleton(rows = 2, horizontalPadding = pageMargin)
                    moreFailed -> Box(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            tr("load_more_retry", "加载失败，点击重试"),
                            color = MiuixTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            modifier = Modifier.clickable {
                                moreFailed = false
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

@Composable
internal fun GuessChip(
    label: String,
    primary: Boolean = false,
    leadingRefresh: Boolean = false,
    spin: Int = 0,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    val interaction = remember { MutableInteractionSource() }
    val staticAod = LocalStaticAod.current
    val angle = remember { Animatable(0f) }
    var lastSpin by remember { mutableIntStateOf(spin) }
    LaunchedEffect(spin) {
        if (spin != lastSpin) {
            lastSpin = spin
            if (!staticAod) {
                angle.snapTo(0f)
                angle.animateTo(360f, tween(420, easing = FastOutSlowInEasing))
            }
        }
    }
    Box(
        Modifier
            .clip(shape)
            .background(
                if (primary) MiuixTheme.colorScheme.primary
                else MiuixTheme.colorScheme.surfaceContainer
            )
            .pressBloom(interaction, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .defaultMinSize(minHeight = 34.dp)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (leadingRefresh) {
                val ink = if (primary) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface
                Image(
                    imageVector = MiuixIcons.Symbol.Refresh.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(15.dp)
                        .graphicsLayer { rotationZ = angle.value },
                    colorFilter = ColorFilter.tint(ink),
                )
            }
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (primary) MiuixTheme.colorScheme.onPrimary else MiuixTheme.colorScheme.onSurface,
            )
        }
    }
}
