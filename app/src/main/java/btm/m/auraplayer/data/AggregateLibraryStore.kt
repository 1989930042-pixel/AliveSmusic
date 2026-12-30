// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * 聚合页里本地保存的自建歌单 / 收藏歌单。与云端歌单不同，这里保存完整歌曲快照，
 * 因此可以同时混放不同音源的歌曲，也不会因为取消云端收藏或退出账号而丢歌。
 */
data class AggregatePlaylist(
    val id: String,
    val name: String,
    val artwork: String = "",
    val songs: List<Song> = emptyList(),
    val provider: String = "",
    val cloudId: Long = 0L,
    val remoteId: String = "",
    val sourceKey: String = "",
    /** 云端原歌单曲目数：导入/收藏时尚未抓全曲目也能显示大致数量。 */
    val playableCount: Int = 0,
    val createdAt: Long = 0L,
    /** 用户在聚合页里手动移除过歌曲：本地快照视为用户编辑过的最终结果，空列表也不再回退到云端计数/重新拉取。 */
    val localEdited: Boolean = false,
) {
    val displayCount: Int
        get() = if (localEdited) songs.size else songs.size.takeIf { it > 0 } ?: playableCount.coerceAtLeast(0)
}

/** 聚合页里本地保存的收藏专辑（保存专辑资料与已抓到的曲目快照）。 */
data class AggregateAlbum(
    val key: String,
    val album: CatalogAlbum,
    val songs: List<Song> = emptyList(),
    val createdAt: Long = 0L,
    /** 用户在聚合页里手动移除过曲目：即使删空也保持为空快照，不再回退到云端专辑曲目。 */
    val localEdited: Boolean = false,
) {
    val displayCount: Int
        get() = if (localEdited) songs.size
        else songs.size.takeIf { it > 0 } ?: album.tracks.size.takeIf { it > 0 } ?: album.count
}

data class AggregateData(
    val favoriteSongs: List<Song> = emptyList(),
    val createdPlaylists: List<AggregatePlaylist> = emptyList(),
    val collectedPlaylists: List<AggregatePlaylist> = emptyList(),
    val collectedAlbums: List<AggregateAlbum> = emptyList(),
)

/**
 * 「聚合」页的本地资料库。所有写入都走 [SharedPreferences] 持久化，并递增 [revision]
 * 让 Compose 页面刷新；不主动请求任何云端接口同步，云端收藏只通过手动「一键导入」汇入。
 */
class AggregateLibraryStore(context: Context) {
    private val prefs = context.getSharedPreferences("aura.aggregate.library", Context.MODE_PRIVATE)
    private val lock = Any()
    var revision by mutableStateOf(0)
        private set
    private var data: AggregateData = load()

    fun snapshot(): AggregateData { revision; return synchronized(lock) { data } }

    fun favoriteSongs(): List<Song> { revision; return synchronized(lock) { data.favoriteSongs } }
    fun createdPlaylists(): List<AggregatePlaylist> { revision; return synchronized(lock) { data.createdPlaylists } }
    fun collectedPlaylists(): List<AggregatePlaylist> { revision; return synchronized(lock) { data.collectedPlaylists } }
    fun collectedAlbums(): List<AggregateAlbum> { revision; return synchronized(lock) { data.collectedAlbums } }

    fun isFavoriteSong(key: String): Boolean { revision; return synchronized(lock) { data.favoriteSongs.any { it.key == key } } }

    fun setFavoriteSong(song: Song, favorite: Boolean) {
        update { current ->
            if (favorite) {
                val existing = current.favoriteSongs
                if (existing.firstOrNull()?.key == song.key) current
                else current.copy(favoriteSongs = listOf(song) + existing.filterNot { it.key == song.key })
            } else {
                val next = current.favoriteSongs.filterNot { it.key == song.key }
                if (next.size == current.favoriteSongs.size) current else current.copy(favoriteSongs = next)
            }
        }
    }

    /** 批量合并收藏歌曲，返回本次新增的数量；已存在的歌曲不重复加入。 */
    fun addFavoriteSongs(songs: List<Song>): Int {
        var added = 0
        update { current ->
            val (merged, count) = mergeFavoriteSongs(current.favoriteSongs, songs)
            added = count
            if (count == 0) current else current.copy(favoriteSongs = merged)
        }
        return added
    }

    fun removeFavoriteSong(key: String) {
        removeFavoriteSongs(setOf(key))
    }

    fun removeFavoriteSongs(songKeys: Set<String>) {
        if (songKeys.isEmpty()) return
        update { current ->
            val next = current.favoriteSongs.filterNot { it.key in songKeys }
            if (next.size == current.favoriteSongs.size) current else current.copy(favoriteSongs = next)
        }
    }

    fun createPlaylist(name: String): AggregatePlaylist {
        val trimmed = name.trim().take(40).ifBlank { "新歌单" }
        val entry = AggregatePlaylist(
            id = "agg_" + UUID.randomUUID(),
            name = trimmed,
            createdAt = System.currentTimeMillis(),
        )
        update { current -> current.copy(createdPlaylists = current.createdPlaylists + entry) }
        return entry
    }

    fun renameCreatedPlaylist(id: String, name: String) {
        val trimmed = name.trim().take(40)
        if (trimmed.isBlank()) return
        update { current ->
            val next = current.createdPlaylists.map { if (it.id == id) it.copy(name = trimmed) else it }
            if (next == current.createdPlaylists) current else current.copy(createdPlaylists = next)
        }
    }

    fun deleteCreatedPlaylist(id: String) {
        update { current ->
            val next = current.createdPlaylists.filterNot { it.id == id }
            if (next.size == current.createdPlaylists.size) current else current.copy(createdPlaylists = next)
        }
    }

    /** 向聚合页自建歌单追加任意音源的歌曲，返回实际新增数量。 */
    fun addSongsToCreatedPlaylist(id: String, songs: List<Song>): Int {
        var added = 0
        update { current ->
            val next = current.createdPlaylists.map { playlist ->
                if (playlist.id != id) playlist else {
                    val keys = playlist.songs.mapTo(HashSet()) { it.key }
                    val fresh = songs.filter { keys.add(it.key) }
                    added = fresh.size
                    if (fresh.isEmpty()) playlist else playlist.copy(
                        songs = playlist.songs + fresh,
                        artwork = playlist.artwork.ifBlank { fresh.firstOrNull()?.artwork.orEmpty() },
                    )
                }
            }
            if (added == 0) current else current.copy(createdPlaylists = next)
        }
        return added
    }

    fun removeSongsFromCreatedPlaylist(id: String, songKeys: Set<String>) {
        if (songKeys.isEmpty()) return
        update { current ->
            val next = current.createdPlaylists.map { playlist ->
                if (playlist.id != id) playlist else removeSongsFromAggregatePlaylist(playlist, songKeys)
            }
            if (next == current.createdPlaylists) current else current.copy(createdPlaylists = next)
        }
    }

    /** 从聚合页收藏歌单的本地快照移除歌曲；不请求云端，不改变歌单的云端收藏状态。 */
    fun removeSongsFromCollectedPlaylist(id: String, songKeys: Set<String>) {
        if (songKeys.isEmpty()) return
        update { current ->
            val next = current.collectedPlaylists.map { playlist ->
                if (playlist.id != id) playlist
                else removeSongsFromAggregatePlaylist(playlist, songKeys, markLocalEdited = true)
            }
            if (next == current.collectedPlaylists) current else current.copy(collectedPlaylists = next)
        }
    }

    /** 从聚合页收藏专辑的本地快照移除曲目；同时收窄 album.tracks，避免删空后重新回退到云端曲目。 */
    fun removeSongsFromCollectedAlbum(key: String, songKeys: Set<String>) {
        if (songKeys.isEmpty()) return
        update { current ->
            val next = current.collectedAlbums.map { entry ->
                if (entry.key != key) entry else removeSongsFromAggregateAlbum(entry, songKeys)
            }
            if (next == current.collectedAlbums) current else current.copy(collectedAlbums = next)
        }
    }

    fun isPlaylistCollected(id: String): Boolean {
        revision
        return synchronized(lock) { data.collectedPlaylists.any { it.id == id } }
    }

    fun setCollectedPlaylist(entry: AggregatePlaylist, collected: Boolean) {
        update { current ->
            if (!collected) {
                val next = current.collectedPlaylists.filterNot { it.id == entry.id }
                if (next.size == current.collectedPlaylists.size) current else current.copy(collectedPlaylists = next)
            } else {
                val existing = current.collectedPlaylists.firstOrNull { it.id == entry.id }
                val merged = if (existing == null) entry else entry.copy(
                    songs = mergeOrderedSongs(entry.songs, existing.songs),
                    artwork = entry.artwork.ifBlank { existing.artwork },
                    createdAt = existing.createdAt.takeIf { it > 0L } ?: entry.createdAt,
                    localEdited = existing.localEdited || entry.localEdited,
                )
                val next = if (existing == null) listOf(merged) + current.collectedPlaylists
                else current.collectedPlaylists.map { if (it.id == entry.id) merged else it }
                if (next == current.collectedPlaylists) current else current.copy(collectedPlaylists = next)
            }
        }
    }

    fun importCreatedPlaylists(entries: List<AggregatePlaylist>): Int {
        var added = 0
        update { current ->
            val (merged, count) = mergePlaylists(current.createdPlaylists, entries)
            added = count
            if (merged == current.createdPlaylists) current else current.copy(createdPlaylists = merged)
        }
        return added
    }

    fun importCollectedPlaylists(entries: List<AggregatePlaylist>): Int {
        var added = 0
        update { current ->
            val (merged, count) = mergePlaylists(current.collectedPlaylists, entries)
            added = count
            if (merged == current.collectedPlaylists) current else current.copy(collectedPlaylists = merged)
        }
        return added
    }

    fun isAlbumCollected(key: String): Boolean {
        revision
        return synchronized(lock) { data.collectedAlbums.any { it.key == key } }
    }

    fun setCollectedAlbum(key: String, album: CatalogAlbum, songs: List<Song>, collected: Boolean) {
        update { current ->
            if (!collected) {
                val next = current.collectedAlbums.filterNot { it.key == key }
                if (next.size == current.collectedAlbums.size) current else current.copy(collectedAlbums = next)
            } else {
                val snapshotSongs = songs.ifEmpty { album.tracks }
                val entry = AggregateAlbum(key, album.copy(tracks = snapshotSongs), snapshotSongs, System.currentTimeMillis())
                val existing = current.collectedAlbums.firstOrNull { it.key == key }
                val merged = if (existing == null) entry else entry.copy(
                    songs = mergeOrderedSongs(entry.songs, existing.songs),
                    album = entry.album.copy(
                        tracks = mergeOrderedSongs(entry.songs, existing.songs),
                        count = entry.album.count.takeIf { it > 0 } ?: existing.album.count,
                        artwork = entry.album.artwork.ifBlank { existing.album.artwork },
                    ),
                    createdAt = existing.createdAt.takeIf { it > 0L } ?: entry.createdAt,
                    localEdited = existing.localEdited || entry.localEdited,
                )
                val next = if (existing == null) listOf(merged) + current.collectedAlbums
                else current.collectedAlbums.map { if (it.key == key) merged else it }
                if (next == current.collectedAlbums) current else current.copy(collectedAlbums = next)
            }
        }
    }

    fun importCollectedAlbums(entries: List<AggregateAlbum>): Int {
        var added = 0
        update { current ->
            val (merged, count) = mergeAlbums(current.collectedAlbums, entries)
            added = count
            if (merged == current.collectedAlbums) current else current.copy(collectedAlbums = merged)
        }
        return added
    }

    fun clearAll() {
        update { AggregateData() }
    }

    private inline fun update(transform: (AggregateData) -> AggregateData) {
        var changed = false
        synchronized(lock) {
            val next = transform(data)
            if (next != data) {
                data = next
                changed = true
                persist(next)
            }
        }
        if (changed) revision++
    }

    private fun load(): AggregateData {
        val raw = prefs.getString("data", null) ?: return AggregateData()
        return runCatching { decodeAggregateData(JSONObject(raw)) }.getOrDefault(AggregateData())
    }

    private fun persist(value: AggregateData) {
        prefs.edit().putString("data", encodeAggregateData(value).toString()).apply()
    }
}

internal fun mergeOrderedSongs(primary: List<Song>, secondary: List<Song>): List<Song> {
    if (primary.isEmpty()) return secondary.distinctBy { it.key }
    if (secondary.isEmpty()) return primary.distinctBy { it.key }
    val seen = primary.mapTo(LinkedHashSet()) { it.key }
    return (primary + secondary.filter { seen.add(it.key) }).distinctBy { it.key }
}

internal fun mergeFavoriteSongs(existing: List<Song>, incoming: List<Song>): Pair<List<Song>, Int> {
    val seen = existing.mapTo(HashSet()) { it.key }
    val fresh = incoming.filter { seen.add(it.key) }
    return if (fresh.isEmpty()) existing to 0 else (fresh + existing).distinctBy { it.key } to fresh.size
}

internal fun mergePlaylists(existing: List<AggregatePlaylist>, incoming: List<AggregatePlaylist>): Pair<List<AggregatePlaylist>, Int> {
    if (incoming.isEmpty()) return existing to 0
    val byId = existing.associateBy { it.id }.toMutableMap()
    var added = 0
    val order = existing.toMutableList()
    for (entry in incoming) {
        val old = byId[entry.id]
        if (old == null) {
            byId[entry.id] = entry
            order.add(entry)
            added++
        } else {
            val merged = entry.copy(
                songs = mergeOrderedSongs(entry.songs, old.songs),
                artwork = entry.artwork.ifBlank { old.artwork },
                playableCount = if (entry.playableCount > 0) entry.playableCount else old.playableCount,
                createdAt = old.createdAt.takeIf { it > 0L } ?: entry.createdAt,
                localEdited = old.localEdited || entry.localEdited,
            )
            if (merged != old) {
                byId[entry.id] = merged
                val index = order.indexOfFirst { it.id == entry.id }
                if (index >= 0) order[index] = merged
            }
        }
    }
    return if (order == existing) existing to 0 else order to added
}

internal fun mergeAlbums(existing: List<AggregateAlbum>, incoming: List<AggregateAlbum>): Pair<List<AggregateAlbum>, Int> {
    if (incoming.isEmpty()) return existing to 0
    val byKey = existing.associateBy { it.key }.toMutableMap()
    var added = 0
    val order = existing.toMutableList()
    for (entry in incoming) {
        val old = byKey[entry.key]
        if (old == null) {
            byKey[entry.key] = entry
            order.add(entry)
            added++
        } else {
            val merged = entry.copy(
                songs = mergeOrderedSongs(entry.songs, old.songs),
                album = entry.album.copy(
                    tracks = mergeOrderedSongs(entry.songs, old.songs),
                    artwork = entry.album.artwork.ifBlank { old.album.artwork },
                    count = entry.album.count.takeIf { it > 0 } ?: old.album.count,
                ),
                createdAt = old.createdAt.takeIf { it > 0L } ?: entry.createdAt,
                localEdited = old.localEdited || entry.localEdited,
            )
            if (merged != old) {
                byKey[entry.key] = merged
                val index = order.indexOfFirst { it.key == entry.key }
                if (index >= 0) order[index] = merged
            }
        }
    }
    return if (order == existing) existing to 0 else order to added
}

internal fun removeSongsFromAggregatePlaylist(
    playlist: AggregatePlaylist,
    songKeys: Set<String>,
    markLocalEdited: Boolean = false,
): AggregatePlaylist {
    if (songKeys.isEmpty()) return playlist
    val kept = playlist.songs.filterNot { it.key in songKeys }
    if (kept.size == playlist.songs.size) return playlist
    return playlist.copy(songs = kept, localEdited = playlist.localEdited || markLocalEdited)
}

internal fun removeSongsFromAggregateAlbum(entry: AggregateAlbum, songKeys: Set<String>): AggregateAlbum {
    if (songKeys.isEmpty()) return entry
    val kept = entry.songs.filterNot { it.key in songKeys }
    if (kept.size == entry.songs.size) return entry
    return entry.copy(
        songs = kept,
        album = entry.album.copy(tracks = kept),
        localEdited = true,
    )
}

internal fun encodeAggregateData(value: AggregateData): JSONObject = JSONObject().apply {
    put("version", 1)
    put("favoriteSongs", JSONArray().apply { value.favoriteSongs.forEach { put(aggregateSongToJson(it)) } })
    put("createdPlaylists", JSONArray().apply { value.createdPlaylists.forEach { put(aggregatePlaylistToJson(it)) } })
    put("collectedPlaylists", JSONArray().apply { value.collectedPlaylists.forEach { put(aggregatePlaylistToJson(it)) } })
    put("collectedAlbums", JSONArray().apply { value.collectedAlbums.forEach { put(aggregateAlbumToJson(it)) } })
}

internal fun decodeAggregateData(json: JSONObject): AggregateData = AggregateData(
    favoriteSongs = decodeSongArray(json.optJSONArray("favoriteSongs")),
    createdPlaylists = decodePlaylistArray(json.optJSONArray("createdPlaylists")),
    collectedPlaylists = decodePlaylistArray(json.optJSONArray("collectedPlaylists")),
    collectedAlbums = decodeAlbumArray(json.optJSONArray("collectedAlbums")),
)

private fun decodeSongArray(array: JSONArray?): List<Song> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        array.optJSONObject(i)?.let(::aggregateSongFromJson)?.let(::add)
    }
}

private fun decodePlaylistArray(array: JSONArray?): List<AggregatePlaylist> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        array.optJSONObject(i)?.let(::aggregatePlaylistFromJson)?.let(::add)
    }
}

private fun decodeAlbumArray(array: JSONArray?): List<AggregateAlbum> = buildList {
    if (array == null) return@buildList
    for (i in 0 until array.length()) {
        array.optJSONObject(i)?.let(::aggregateAlbumFromJson)?.let(::add)
    }
}

private fun aggregatePlaylistToJson(playlist: AggregatePlaylist) = JSONObject().apply {
    put("id", playlist.id)
    put("name", playlist.name)
    put("artwork", playlist.artwork)
    put("provider", playlist.provider)
    put("cloudId", playlist.cloudId)
    put("remoteId", playlist.remoteId)
    put("sourceKey", playlist.sourceKey)
    put("playableCount", playlist.playableCount)
    put("createdAt", playlist.createdAt)
    put("localEdited", playlist.localEdited)
    put("songs", JSONArray().apply { playlist.songs.forEach { put(aggregateSongToJson(it)) } })
}

private fun aggregatePlaylistFromJson(obj: JSONObject): AggregatePlaylist? {
    val id = obj.optString("id").ifBlank { return null }
    val songs = decodeSongArray(obj.optJSONArray("songs"))
    return AggregatePlaylist(
        id = id,
        name = obj.optString("name").ifBlank { "未命名歌单" },
        artwork = obj.optString("artwork").ifBlank { songs.firstOrNull()?.artwork.orEmpty() },
        songs = songs,
        provider = obj.optString("provider"),
        cloudId = obj.optLong("cloudId", 0L),
        remoteId = obj.optString("remoteId"),
        sourceKey = obj.optString("sourceKey"),
        playableCount = obj.optInt("playableCount", 0),
        createdAt = obj.optLong("createdAt", 0L),
        localEdited = obj.optBoolean("localEdited", false),
    )
}

private fun aggregateAlbumToJson(entry: AggregateAlbum) = JSONObject().apply {
    put("key", entry.key)
    put("createdAt", entry.createdAt)
    put("localEdited", entry.localEdited)
    put("album", JSONObject().apply {
        val album = entry.album
        put("id", album.id)
        put("title", album.title)
        put("artwork", album.artwork)
        put("artistId", album.artistId)
        put("artist", album.artist)
        put("published", album.published)
        put("count", album.count)
        put("type", album.type)
        put("subType", album.subType)
        put("provider", album.provider)
        put("remoteId", album.remoteId)
    })
    put("songs", JSONArray().apply { entry.songs.forEach { put(aggregateSongToJson(it)) } })
}

private fun aggregateAlbumFromJson(obj: JSONObject): AggregateAlbum? {
    val key = obj.optString("key").ifBlank { return null }
    val albumJson = obj.optJSONObject("album") ?: return null
    val songs = decodeSongArray(obj.optJSONArray("songs"))
    val album = CatalogAlbum(
        id = albumJson.optLong("id", 0L),
        title = albumJson.optString("title"),
        artwork = albumJson.optString("artwork").ifBlank { songs.firstOrNull()?.artwork.orEmpty() },
        artistId = albumJson.optLong("artistId", 0L),
        artist = albumJson.optString("artist"),
        published = albumJson.optLong("published", 0L),
        count = albumJson.optInt("count", 0),
        type = albumJson.optString("type"),
        subType = albumJson.optString("subType"),
        tracks = songs,
        provider = albumJson.optString("provider"),
        remoteId = albumJson.optString("remoteId"),
    )
    return AggregateAlbum(key, album, songs, obj.optLong("createdAt", 0L), obj.optBoolean("localEdited", false))
}

internal fun aggregateSongToJson(song: Song): JSONObject = JSONObject().apply {
    put("id", song.id)
    put("title", song.title)
    put("artist", song.artist)
    put("album", song.album)
    put("albumId", song.albumId)
    put("artistId", song.artistId)
    put("duration", song.duration)
    put("uri", song.uri)
    put("artwork", song.artwork)
    put("relativePath", song.relativePath)
    put("added", song.added)
    put("track", song.track)
    put("cloud", song.cloud)
    put("volume", song.volume)
    put("year", song.year)
    put("modified", song.modified)
    put("composer", song.composer)
    put("albumArtist", song.albumArtist)
    put("artists", encodeSongArtists(song.artists))
    put("playCount", song.playCount)
    put("provider", song.provider)
    put("fileName", song.fileName)
    put("vip", song.vip)
    put("albumRemoteId", song.albumRemoteId)
}

internal fun aggregateSongFromJson(obj: JSONObject): Song? = runCatching {
    val uri = obj.optString("uri")
    val title = obj.optString("title")
    if (uri.isBlank() && title.isBlank()) return@runCatching null
    Song(
        id = obj.optLong("id", 0L),
        title = title,
        artist = obj.optString("artist"),
        album = obj.optString("album"),
        albumId = obj.optLong("albumId", 0L),
        artistId = obj.optLong("artistId", 0L),
        duration = obj.optLong("duration", 0L),
        uri = uri,
        artwork = obj.optString("artwork"),
        relativePath = obj.optString("relativePath"),
        added = obj.optLong("added", 0L),
        track = obj.optInt("track", 0),
        cloud = obj.optBoolean("cloud", false),
        volume = obj.optString("volume", "external_primary"),
        year = obj.optInt("year", 0),
        modified = obj.optLong("modified", 0L),
        composer = obj.optString("composer"),
        albumArtist = obj.optString("albumArtist"),
        artists = decodeSongArtists(obj.optString("artists")),
        playCount = obj.optInt("playCount", 0),
        provider = obj.optString("provider"),
        fileName = obj.optString("fileName"),
        vip = obj.optBoolean("vip", false),
        albumRemoteId = obj.optString("albumRemoteId"),
    )
}.getOrNull()
