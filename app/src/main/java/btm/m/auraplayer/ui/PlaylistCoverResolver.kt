package btm.m.auraplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.SongSort
import btm.m.auraplayer.data.playlistDisplayTracks

/** 展示顺序中第一首带封面的歌曲；跳过前面没有封面的条目，而不是直接取第一首。 */
internal fun firstNonBlankSongArtwork(songs: List<Song>): String {
    for (song in songs) if (song.artwork.isNotBlank()) return song.artwork
    return ""
}

/**
 * V3.9.78 统一歌单封面规则（所有歌单一致，含「我喜欢的音乐」）：
 * 固定取当前排序/正倒序下展示顺序第一首带封面的歌曲；歌曲列表还没加载或都没有封面时，
 * 回退到官方封面兜底。
 *
 * [tracks] 必须是已经按当前排序和正倒序处理过的展示顺序列表。
 */
internal fun resolvePlaylistCoverUri(
    officialArtwork: String,
    tracks: List<Song>,
): String {
    val official = officialArtwork.trim()
    return firstNonBlankSongArtwork(tracks).ifBlank { official }
}

internal fun resolvePlaylistCoverUri(
    officialArtwork: String,
    rawTracks: List<Song>,
    sort: SongSort,
    reverseOrder: Boolean,
    reversedPaging: Boolean,
): String = resolvePlaylistCoverUri(
    officialArtwork,
    playlistDisplayTracks(rawTracks.distinctBy { it.key }, sort, reverseOrder, reversedPaging),
)

/**
 * 卡片与歌单详情共用的唯一封面入口：
 * 1) 当前排序/正倒序下展示顺序第一张非空歌曲封面（来自与详情同一份的分页数据源）；
 * 2) 歌曲未加载/无封面时，用该歌单上一次解析出的封面（[AuraViewModel] 记忆 + 持久化）；
 * 3) 仍没有则回退官方封面。
 */
@Composable
internal fun rememberPlaylistCover(
    model: AuraViewModel,
    playlist: CloudPlaylist?,
): String {
    if (playlist == null) return ""
    val key = model.collectionKeyOf(playlist)
    val sortRevision = model.playlistSort.revision
    val sort = remember(key, sortRevision) { model.playlistSortOrder(key) }
    val reversed = remember(key, sortRevision) { model.playlistReverseOrder(key) }
    val source = model.playlistCoverTracks(playlist)
    val effectiveReversed = reversed && !source.forwardOnly
    val songCover = remember(source.songs, source.reversedPaging, source.forwardOnly, sort, reversed) {
        val displayed = playlistDisplayTracks(
            source.songs.distinctBy { it.key },
            sort,
            effectiveReversed,
            source.reversedPaging,
        )
        firstNonBlankSongArtwork(displayed)
    }
    LaunchedEffect(key, songCover) {
        if (songCover.isNotBlank()) model.rememberPlaylistCoverUri(key, songCover)
    }
    val remembered = model.rememberedPlaylistCoverUri(key)
    return songCover.ifBlank { remembered.ifBlank { playlist.artwork.trim() } }
}

/** 兼容旧调用点：喜欢歌单现在也走统一的「排序第一首 + 兜底」规则。 */
@Composable
internal fun rememberLikedPlaylistCover(
    model: AuraViewModel,
    playlist: CloudPlaylist?,
): String = rememberPlaylistCover(model, playlist)

/** 详情页本地歌单/无 CloudPlaylist 对象时使用：与统一规则一致，只是曲目由调用方给出。 */
@Composable
internal fun rememberPlaylistCoverForTracks(
    model: AuraViewModel,
    collectionKey: String,
    officialArtwork: String,
    rawTracks: List<Song>,
    sort: SongSort,
    reverseOrder: Boolean,
    reversedPaging: Boolean,
): String {
    val songCover = remember(rawTracks, sort, reverseOrder, reversedPaging) {
        val displayed = playlistDisplayTracks(
            rawTracks.distinctBy { it.key },
            sort,
            reverseOrder,
            reversedPaging,
        )
        firstNonBlankSongArtwork(displayed)
    }
    LaunchedEffect(collectionKey, songCover) {
        if (songCover.isNotBlank() && collectionKey.isNotBlank()) {
            model.rememberPlaylistCoverUri(collectionKey, songCover)
        }
    }
    val remembered = if (collectionKey.isNotBlank()) model.rememberedPlaylistCoverUri(collectionKey) else ""
    return songCover.ifBlank { remembered.ifBlank { officialArtwork.trim() } }
}

/** 保留上次有效值：刷新期间歌曲列表暂时为空时不闪回占位图 / 官方封面。 */
@Composable
internal fun rememberRetainedCover(key: Any?, candidate: String, initial: String = ""): String {
    var retained by remember(key) { mutableStateOf(initial) }
    LaunchedEffect(candidate) {
        if (candidate.isNotBlank()) retained = candidate
    }
    return candidate.ifBlank { retained }
}