// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.AggregateAlbum
import btm.m.auraplayer.data.AggregatePlaylist
import btm.m.auraplayer.data.SongSort
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 「聚合」导航页：排版与收藏页一致——顶部本地收藏大卡，下方自建歌单 / 收藏歌单 / 收藏专辑。
 * 所有数据来自 [btm.m.auraplayer.data.AggregateLibraryStore] 的本地资料库，不跟随云端刷新或取消。
 */
@Composable
internal fun AggregatePage(
    model: AuraViewModel,
    padding: PaddingValues,
    openPage: (String) -> Unit,
) {
    val settings = model.settings.value
    val revision = model.aggregate.revision
    val favoriteSongs = remember(revision) { model.aggregate.favoriteSongs() }
    val createdPlaylists = remember(revision) { model.aggregate.createdPlaylists() }
    val collectedPlaylists = remember(revision) { model.aggregate.collectedPlaylists() }
    val collectedAlbums = remember(revision) { model.aggregate.collectedAlbums() }

    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val cardRadius = settings.homeSidebar.cornerRadiusDp.dp.coerceIn(18.dp, 30.dp)
    val gridRadius = (cardRadius - 3.dp).coerceAtLeast(15.dp)
    val cardShape = RoundedCornerShape(cardRadius)
    val gridShape = rememberAuraSquircleShape(gridRadius)
    val container = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (dark) 0.58f else 0.76f)
    val borderColor = MiuixTheme.colorScheme.outline.copy(alpha = 0.16f)
    val showBorder = settings.homeSidebar.showBorder
    val pageMargin = LocalAuraLayout.current.pageMargin
    val navigationStyle = settings.navigation

    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabBlur = remember { Animatable(0f) }
    var tabReady by remember { mutableStateOf(false) }
    LaunchedEffect(tab) {
        if (!tabReady) tabReady = true else {
            tabBlur.snapTo(7f)
            tabBlur.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
        }
    }

    var createOpen by rememberSaveable { mutableStateOf(false) }
    var createName by rememberSaveable { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<AggregatePlaylist?>(null) }
    var menuCreated by remember { mutableStateOf<AggregatePlaylist?>(null) }
    var menuCollected by remember { mutableStateOf<AggregatePlaylist?>(null) }
    var menuAlbum by remember { mutableStateOf<AggregateAlbum?>(null) }

    val pageScroll = LocalPageScroll.current
    // 外层 padding 已带 pageMargin；列表只取上下内距，左右内距交给内容层统一处理，避免双重边距把页面压窄。
    val verticalPadding = PaddingValues(
        top = padding.calculateTopPadding(),
        bottom = padding.calculateBottomPadding(),
    )
    WheelLazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .then(if (pageScroll != null) Modifier.nestedScroll(pageScroll.nestedScrollConnection) else Modifier),
        contentPadding = verticalPadding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("aggregate_content") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = pageMargin),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val favoriteCoverKey = "aggregate:favorites"
                val favoriteSortRevision = model.playlistSort.revision
                val favoriteSort = remember(favoriteCoverKey, favoriteSortRevision) {
                    model.playlistSortOrder(favoriteCoverKey)
                }
                val favoriteReverse = remember(favoriteCoverKey, favoriteSortRevision) {
                    model.playlistReverseOrder(favoriteCoverKey)
                }
                val favoriteCover = rememberPlaylistCoverForTracks(
                    model,
                    favoriteCoverKey,
                    "",
                    favoriteSongs,
                    favoriteSort,
                    favoriteReverse,
                    false,
                )
                LikedMusicHeroCard(
                    model = model,
                    artwork = favoriteCover,
                    subtitle = if (favoriteSongs.isEmpty()) tr("no_songs_yet", "暂无歌曲")
                    else "${favoriteSongs.size} ${tr("song_count", "首歌曲")}",
                    loggedIn = true,
                    isKugou = false,
                    onClick = {
                        val before = model.activeCollectionId
                        model.openAggregateFavoriteSongs()
                        if (model.activeCollectionId != before) openPage("collection:${model.activeCollectionId}")
                    },
                    title = tr("aggregate_local_favorites", "本地收藏"),
                )

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    Text(
                        tr("my_playlists", "我的歌单"),
                        modifier = Modifier.weight(1f),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    LibraryChip(tr("new_playlist", "新建"), navigationStyle) {
                        createName = ""
                        createOpen = true
                    }
                    LibraryChip(
                        if (model.aggregateImportRunning) tr("importing", "导入中…") else tr("aggregate_import_short", "从收藏导入"),
                        navigationStyle,
                    ) {
                        if (!model.aggregateImportRunning) model.importFavoritesIntoAggregate()
                    }
                }
                if (model.aggregateImportRunning || model.aggregateImportStatus.isNotBlank()) {
                    Text(
                        text = if (model.aggregateImportRunning) {
                            model.aggregateImportStatus.ifBlank { tr("aggregate_importing", "正在整理各音源收藏…") }
                        } else {
                            model.aggregateImportStatus
                        },
                        fontSize = 12.sp,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    )
                }

                FavoriteFilterSlider(selected = tab, navigationStyle = navigationStyle, onSelect = { tab = it })

                val entries = remember(tab, createdPlaylists, collectedPlaylists, collectedAlbums, revision) {
                    when (tab) {
                        0 -> createdPlaylists.map { entry ->
                            FavoriteGridEntry(
                                key = "agg-created:${entry.id}",
                                title = entry.name,
                                subtitle = "${entry.displayCount} ${tr("songs", "首")}",
                                artwork = entry.artwork.ifBlank { entry.songs.firstOrNull()?.artwork.orEmpty() },
                                cover = {
                                    val coverKey = "aggregate:created:${entry.id}"
                                    val sortRevision = model.playlistSort.revision
                                    val sort = remember(coverKey, sortRevision) { model.playlistSortOrder(coverKey) }
                                    val reverse = remember(coverKey, sortRevision) { model.playlistReverseOrder(coverKey) }
                                    rememberPlaylistCoverForTracks(
                                        model, coverKey, entry.artwork, entry.songs, sort, reverse, false,
                                    )
                                },
                                onClick = {
                                    val before = model.activeCollectionId
                                    model.openAggregatePlaylist(entry, created = true)
                                    if (model.activeCollectionId != before) openPage("collection:${model.activeCollectionId}")
                                },
                                onLongClick = { menuCreated = entry },
                                seamless = true,
                            )
                        }
                        1 -> collectedPlaylists.map { entry ->
                            FavoriteGridEntry(
                                key = "agg-collected:${entry.id}",
                                title = entry.name,
                                subtitle = "${entry.displayCount} ${tr("songs", "首")}",
                                artwork = entry.artwork.ifBlank { entry.songs.firstOrNull()?.artwork.orEmpty() },
                                cover = {
                                    val coverKey = "aggregate:collected:${entry.id}"
                                    val sortRevision = model.playlistSort.revision
                                    val sort = remember(coverKey, sortRevision) { model.playlistSortOrder(coverKey) }
                                    val reverse = remember(coverKey, sortRevision) { model.playlistReverseOrder(coverKey) }
                                    rememberPlaylistCoverForTracks(
                                        model, coverKey, entry.artwork, entry.songs, sort, reverse, false,
                                    )
                                },
                                onClick = {
                                    val before = model.activeCollectionId
                                    model.openAggregatePlaylist(entry, created = false)
                                    if (model.activeCollectionId != before) openPage("collection:${model.activeCollectionId}")
                                },
                                onLongClick = { menuCollected = entry },
                                seamless = true,
                            )
                        }
                        else -> collectedAlbums.map { entry ->
                            FavoriteGridEntry(
                                key = "agg-album:${entry.key}",
                                title = entry.album.title,
                                subtitle = entry.album.artist.ifBlank { "${entry.displayCount} ${tr("songs", "首")}" },
                                artwork = entry.album.artwork.ifBlank { entry.songs.firstOrNull()?.artwork.orEmpty() },
                                cover = {
                                    val coverKey = "aggregate:album:${entry.key}"
                                    val sortRevision = model.playlistSort.revision
                                    val sort = remember(coverKey, sortRevision) { model.playlistSortOrder(coverKey) }
                                    val reverse = remember(coverKey, sortRevision) { model.playlistReverseOrder(coverKey) }
                                    val coverTracks = entry.songs.ifEmpty { entry.album.tracks }
                                    rememberPlaylistCoverForTracks(
                                        model, coverKey, entry.album.artwork, coverTracks, sort, reverse, false,
                                    )
                                },
                                onClick = {
                                    val before = model.activeCollectionId
                                    model.openAggregateAlbum(entry)
                                    if (model.activeCollectionId != before) openPage("collection:${model.activeCollectionId}")
                                },
                                onLongClick = { menuAlbum = entry },
                                seamless = true,
                            )
                        }
                    }
                }

                AnimatedContent(
                    targetState = tab,
                    transitionSpec = {
                        (fadeIn(AuraMotion.scaledTween(220)) + scaleIn(AuraMotion.scaledTween(220), initialScale = .985f)) togetherWith
                            (fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 1.01f))
                    },
                    label = "aggregateTabContent",
                ) { _ ->
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.blur(tabBlur.value.dp)) {
                            if (entries.isEmpty()) {
                                FavoriteStateCard(
                                    when (tab) {
                                        0 -> tr("aggregate_no_created", "暂无自建歌单，点「新建」创建一个吧")
                                        1 -> tr("aggregate_no_collected_playlists", "暂无收藏歌单，可从收藏页一键导入")
                                        else -> tr("aggregate_no_albums", "暂无收藏专辑，点击专辑星标或从收藏页导入")
                                    },
                                    cardShape, container, showBorder, borderColor, navigationStyle, onClick = {},
                                )
                            } else {
                                FavoriteGrid(
                                    entries, gridShape, gridRadius, container, showBorder, borderColor,
                                    navigationStyle,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    WindowDialog(createOpen, title = tr("new_playlist", "新建歌单"), onDismissRequest = { createOpen = false }) {
        AuraTextField(createName, { createName = it.take(40) }, Modifier.fillMaxWidth(), label = tr("playlist_name", "歌单名称"), singleLine = true)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ createOpen = false }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({
                if (createName.isNotBlank()) {
                    model.aggregate.createPlaylist(createName)
                    createOpen = false
                }
            }, Modifier.weight(1f), enabled = createName.isNotBlank()) { Text(tr("create", "创建")) }
        }
    }

    val renaming = renameTarget
    WindowDialog(renaming != null, title = tr("rename_playlist", "重命名歌单"), onDismissRequest = { renameTarget = null }) {
        var name by remember(renaming?.id) { mutableStateOf(renaming?.name.orEmpty()) }
        AuraTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = tr("playlist_name", "歌单名称"), singleLine = true)
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ renameTarget = null }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({
                renaming?.let { target ->
                    if (name.isNotBlank()) {
                        model.aggregate.renameCreatedPlaylist(target.id, name)
                        renameTarget = null
                    }
                }
            }, Modifier.weight(1f), enabled = name.isNotBlank()) { Text(tr("save", "保存")) }
        }
    }

    WindowDialog(menuCreated != null, title = menuCreated?.name, onDismissRequest = { menuCreated = null }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassDialogButton({ menuCreated?.let { renameTarget = it }; menuCreated = null }, Modifier.fillMaxWidth()) {
                Text(tr("rename_playlist", "重命名歌单"))
            }
            GlassDialogButton({
                menuCreated?.let { model.aggregate.deleteCreatedPlaylist(it.id) }
                menuCreated = null
            }, Modifier.fillMaxWidth()) { Text(tr("delete_playlist", "删除歌单")) }
        }
    }

    WindowDialog(menuCollected != null, title = menuCollected?.name, onDismissRequest = { menuCollected = null }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassDialogButton({
                menuCollected?.let { entry -> model.aggregate.setCollectedPlaylist(entry, false) }
                menuCollected = null
            }, Modifier.fillMaxWidth()) { Text(tr("aggregate_remove_collected", "移除本地收藏")) }
        }
    }

    WindowDialog(menuAlbum != null, title = menuAlbum?.album?.title, onDismissRequest = { menuAlbum = null }) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassDialogButton({
                menuAlbum?.let { entry -> model.aggregate.setCollectedAlbum(entry.key, entry.album, entry.songs, false) }
                menuAlbum = null
            }, Modifier.fillMaxWidth()) { Text(tr("aggregate_remove_album", "移除本地收藏")) }
        }
    }
}
