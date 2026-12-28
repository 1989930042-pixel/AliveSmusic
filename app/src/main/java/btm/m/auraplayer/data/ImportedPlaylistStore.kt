// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 应用内保存的导入歌单：不依赖任何平台账号，歌曲快照自带 aura:// 流地址。 */
data class ImportedPlaylist(
    val id: String,
    val name: String,
    val provider: String,
    val songs: List<Song>,
    val createdAtMs: Long,
)

class ImportedPlaylistStore(context: Context) {
    private val prefs = context.getSharedPreferences("aura.imported.playlists", Context.MODE_PRIVATE)

    fun loadAll(): List<ImportedPlaylist> {
        val raw = prefs.getString("playlists", null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let(::decodePlaylist)?.let(::add)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(playlist: ImportedPlaylist) {
        val next = listOf(playlist) + loadAll().filterNot { it.id == playlist.id }
        write(next.take(40))
    }

    fun delete(id: String) {
        write(loadAll().filterNot { it.id == id })
    }

    fun newId(): String = UUID.randomUUID().toString()

    private fun write(list: List<ImportedPlaylist>) {
        val array = JSONArray()
        list.forEach { playlist ->
            array.put(JSONObject().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("provider", playlist.provider)
                put("createdAt", playlist.createdAtMs)
                put("songs", JSONArray().apply { playlist.songs.forEach { put(encodeSong(it)) } })
            })
        }
        // 同步写入，删除后立即冷启动不会读回旧歌单。
        prefs.edit().putString("playlists", array.toString()).commit()
    }

    private fun decodePlaylist(obj: JSONObject): ImportedPlaylist? = runCatching {
        val id = obj.optString("id").ifBlank { return@runCatching null }
        val songsArray = obj.optJSONArray("songs") ?: JSONArray()
        val songs = buildList {
            for (i in 0 until songsArray.length()) {
                songsArray.optJSONObject(i)?.let(::decodeSong)?.let(::add)
            }
        }
        if (songs.isEmpty()) return@runCatching null
        ImportedPlaylist(
            id = id,
            name = obj.optString("name").ifBlank { "导入歌单" },
            provider = obj.optString("provider"),
            songs = songs,
            createdAtMs = obj.optLong("createdAt", 0L),
        )
    }.getOrNull()

    companion object {
        // 与 RoamingSessionStore 保持同一份 Song 字段清单，新增字段时两处同步。
        private fun encodeSong(song: Song): JSONObject = JSONObject().apply {
            put("id", song.id); put("title", song.title); put("artist", song.artist); put("album", song.album)
            put("albumId", song.albumId); put("artistId", song.artistId); put("duration", song.duration)
            put("uri", song.uri); put("artwork", song.artwork); put("relativePath", song.relativePath)
            put("added", song.added); put("track", song.track); put("cloud", song.cloud)
            put("volume", song.volume); put("year", song.year); put("modified", song.modified)
            put("composer", song.composer); put("albumArtist", song.albumArtist)
            put("artists", encodeSongArtists(song.artists)); put("playCount", song.playCount)
            put("provider", song.provider); put("fileName", song.fileName)
            put("vip", song.vip); put("albumRemoteId", song.albumRemoteId)
        }

        private fun decodeSong(obj: JSONObject): Song? = runCatching {
            val uri = obj.optString("uri")
            val title = obj.optString("title")
            if (uri.isBlank() && title.isBlank()) return@runCatching null
            Song(
                id = obj.optLong("id", 0L), title = title, artist = obj.optString("artist"),
                album = obj.optString("album"), albumId = obj.optLong("albumId", 0L),
                artistId = obj.optLong("artistId", 0L), duration = obj.optLong("duration", 0L),
                uri = uri, artwork = obj.optString("artwork"), relativePath = obj.optString("relativePath"),
                added = obj.optLong("added", 0L), track = obj.optInt("track", 0),
                cloud = obj.optBoolean("cloud", false), volume = obj.optString("volume", "external_primary"),
                year = obj.optInt("year", 0), modified = obj.optLong("modified", 0L),
                composer = obj.optString("composer"), albumArtist = obj.optString("albumArtist"),
                artists = decodeSongArtists(obj.optString("artists")), playCount = obj.optInt("playCount", 0),
                provider = obj.optString("provider"), fileName = obj.optString("fileName"),
                vip = obj.optBoolean("vip", false), albumRemoteId = obj.optString("albumRemoteId"),
            )
        }.getOrNull()
    }
}
