// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 私人 FM 会话的独立存档。
 *
 * 主播放队列会被普通歌单覆盖，而 PlaybackService 只持久化「当前队列」；
 * 这里按来源（网易云空串 / 酷狗 kugou）单独保存离开 FM 时的队列、当前曲目、进度与去重窗口，
 * 让用户播完别的歌单再回到私人 FM 时能接着上次那首继续，而不是重新拉一批从头开始。
 */
class RoamingSessionStore(context: Context) {
    private val prefs = context.getSharedPreferences("aura.roaming.session", Context.MODE_PRIVATE)

    data class Snapshot(
        val provider: String,
        val songs: List<Song>,
        val index: Int,
        val positionMs: Long,
        val seenKeys: List<String>,
        val updatedAtMs: Long,
    )

    fun load(provider: String): Snapshot? {
        val raw = prefs.getString(key(provider), null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val savedProvider = root.optString("provider", provider)
            if (savedProvider != provider) return null
            val array = root.optJSONArray("songs") ?: return null
            val songs = buildList(array.length()) {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let(::decodeSong)?.let(::add)
                }
            }
            if (songs.isEmpty()) return null
            val seenArray = root.optJSONArray("seen")
            val seen = buildList {
                if (seenArray != null) {
                    for (i in 0 until seenArray.length()) {
                        seenArray.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            Snapshot(
                provider = savedProvider,
                songs = songs,
                index = root.optInt("index", 0).coerceIn(0, songs.lastIndex),
                positionMs = root.optLong("position", 0L).coerceAtLeast(0L),
                seenKeys = seen,
                updatedAtMs = root.optLong("updatedAt", 0L),
            )
        }.getOrNull()
    }

    fun save(
        provider: String,
        songs: List<Song>,
        index: Int,
        positionMs: Long,
        seenKeys: List<String>,
    ) {
        if (songs.isEmpty()) return
        val root = JSONObject().apply {
            put("provider", provider)
            put("index", index.coerceIn(0, songs.lastIndex))
            put("position", positionMs.coerceAtLeast(0L))
            put("updatedAt", System.currentTimeMillis())
            put("songs", JSONArray().apply { songs.forEach { put(encodeSong(it)) } })
            put("seen", JSONArray().apply { seenKeys.forEach { put(it) } })
        }
        prefs.edit().putString(key(provider), root.toString()).apply()
    }

    /** 只读取存档里的当前曲目，避免冷启动首页为了预览解码整队歌曲。 */
    fun loadCurrent(provider: String): Song? {
        val raw = prefs.getString(key(provider), null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val array = root.optJSONArray("songs") ?: return@runCatching null
            if (array.length() == 0) return@runCatching null
            val index = root.optInt("index", 0).coerceIn(0, array.length() - 1)
            array.optJSONObject(index)?.let(::decodeSong)
        }.getOrNull()
    }

    /** 首页私人 FM 卡片的上次预览曲，按账号隔离，冷启动首帧即可先展示再后台刷新。 */
    fun loadPreview(userId: Long): Song? {
        val raw = prefs.getString(previewKey(userId), null) ?: return null
        return runCatching { JSONObject(raw) }.getOrNull()?.let(::decodeSong)
    }

    fun savePreview(userId: Long, song: Song) {
        prefs.edit().putString(previewKey(userId), encodeSong(song).toString()).apply()
    }

    fun clear(provider: String) {
        prefs.edit().remove(key(provider)).apply()
    }

    fun clearAll() {
        prefs.edit().clear().apply()
    }

    private fun key(provider: String) = "session_${provider.ifBlank { "netease" }}"
    private fun previewKey(userId: Long) = "preview_$userId"

    private fun encodeSong(song: Song): JSONObject = JSONObject().apply {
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

    private fun decodeSong(obj: JSONObject): Song? = runCatching {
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
}