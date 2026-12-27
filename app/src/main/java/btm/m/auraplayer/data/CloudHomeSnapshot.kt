// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 网易云首页首屏快照：按「账号 + 快照版本」隔离落盘。
 * 网络刷新前先用上次成功结果同步回填，界面首帧即有内容；后台刷新成功后覆盖，
 * 失败时保留旧快照且不显示错误页，实现 stale-while-revalidate。
 */
internal data class CloudHomeSnapshot(
    val savedAt: Long,
    val firstScreenReady: Boolean,
    val homeItems: List<CloudHomeItem>,
    val recommendedPlaylists: List<CloudHomeItem>,
    val discoverAlbums: List<CloudHomeItem>,
    val followedAlbums: List<CloudHomeItem>,
    val publicBanners: List<CloudHomeItem>,
    val charts: List<NeteaseChartItem>,
    val recentSongs: List<Song>,
    val dailySongs: List<Song>,
) {
    val isEmpty: Boolean
        get() = homeItems.isEmpty() && recommendedPlaylists.isEmpty() && discoverAlbums.isEmpty() &&
            followedAlbums.isEmpty() && publicBanners.isEmpty() && charts.isEmpty() &&
            recentSongs.isEmpty() && dailySongs.isEmpty()
}

internal object CloudHomeSnapshotStore {
    private const val VERSION = 1
    private const val MAX_AGE_MS = 7L * 24 * 60 * 60 * 1000
    private const val MAX_ITEMS = 24
    private const val MAX_BANNERS = 12
    private const val MAX_CHARTS = 16
    private const val MAX_TRACKS = 3
    private const val MAX_RECENT = 20
    private const val MAX_DAILY = 30

    private val allChartSpecs: Map<String, NeteaseChartSpec> by lazy {
        (NeteaseChartCatalog.featuredSpecs + NeteaseChartCatalog.genreSpecs +
            NeteaseChartCatalog.globalSpecs + NeteaseChartCatalog.languageSpecs)
            .associateBy { "${it.source.name}:${it.id}" }
    }

    private fun file(context: Context, userId: Long?): File =
        File(context.filesDir, "cloud_home_snapshot_v${VERSION}_${userId ?: 0L}.json")

    @Synchronized
    fun write(context: Context, userId: Long?, snapshot: CloudHomeSnapshot) {
        if (snapshot.isEmpty) return
        val target = file(context, userId)
        runCatching {
            val existingAt = if (target.exists()) {
                runCatching { JSONObject(target.readText()).optLong("savedAt", 0L) }.getOrDefault(0L)
            } else 0L
            if (existingAt > snapshot.savedAt) return
            val json = encode(snapshot)
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(json.toString())
                tmp.delete()
            }
        }
    }

    @Synchronized
    fun read(context: Context, userId: Long?, nowMs: Long = System.currentTimeMillis()): CloudHomeSnapshot? {
        val target = file(context, userId)
        if (!target.exists()) return null
        return runCatching {
            val root = JSONObject(target.readText())
            if (root.optInt("version", 0) != VERSION) return null
            val savedAt = root.optLong("savedAt", 0L)
            if (savedAt <= 0L || nowMs - savedAt > MAX_AGE_MS) return null
            val snapshot = decode(root, savedAt)
            snapshot.takeUnless { it.isEmpty }
        }.getOrNull()
    }

    private fun encode(snapshot: CloudHomeSnapshot): JSONObject = JSONObject().apply {
        put("version", VERSION)
        put("savedAt", snapshot.savedAt)
        put("firstScreenReady", snapshot.firstScreenReady)
        put("homeItems", encodeItems(snapshot.homeItems, MAX_ITEMS))
        put("recommendedPlaylists", encodeItems(snapshot.recommendedPlaylists, MAX_ITEMS))
        put("discoverAlbums", encodeItems(snapshot.discoverAlbums, MAX_ITEMS))
        put("followedAlbums", encodeItems(snapshot.followedAlbums, MAX_ITEMS))
        put("publicBanners", encodeItems(snapshot.publicBanners, MAX_BANNERS))
        put("charts", encodeCharts(snapshot.charts))
        put("recentSongs", encodeSongs(snapshot.recentSongs, MAX_RECENT))
        put("dailySongs", encodeSongs(snapshot.dailySongs, MAX_DAILY))
    }

    private fun decode(root: JSONObject, savedAt: Long): CloudHomeSnapshot = CloudHomeSnapshot(
        savedAt = savedAt,
        firstScreenReady = root.optBoolean("firstScreenReady", true),
        homeItems = decodeItems(root.optJSONArray("homeItems")),
        recommendedPlaylists = decodeItems(root.optJSONArray("recommendedPlaylists")),
        discoverAlbums = decodeItems(root.optJSONArray("discoverAlbums")),
        followedAlbums = decodeItems(root.optJSONArray("followedAlbums")),
        publicBanners = decodeItems(root.optJSONArray("publicBanners")),
        charts = decodeCharts(root.optJSONArray("charts")),
        recentSongs = decodeSongs(root.optJSONArray("recentSongs")),
        dailySongs = decodeSongs(root.optJSONArray("dailySongs")),
    )

    private fun encodeItems(items: List<CloudHomeItem>, limit: Int): JSONArray = JSONArray().apply {
        items.asSequence().filter { it.id > 0L && it.title.isNotBlank() }.take(limit).forEach { item ->
            put(JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("subtitle", item.subtitle)
                put("artwork", item.artwork)
                put("kind", item.kind)
                put("sourceId", item.sourceId)
                put("section", item.section)
                put("actionType", item.actionType)
                put("actionId", item.actionId)
            })
        }
    }

    private fun decodeItems(array: JSONArray?): List<CloudHomeItem> {
        if (array == null) return emptyList()
        val out = ArrayList<CloudHomeItem>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            val title = o.optString("title")
            if (id <= 0L || title.isBlank()) continue
            out += CloudHomeItem(
                id = id,
                title = title,
                subtitle = o.optString("subtitle"),
                artwork = o.optString("artwork"),
                kind = o.optString("kind", "playlist"),
                sourceId = o.optLong("sourceId", id),
                section = o.optString("section"),
                actionType = o.optString("actionType"),
                actionId = o.optLong("actionId", id),
            )
        }
        return out
    }

    private fun encodeCharts(charts: List<NeteaseChartItem>): JSONArray = JSONArray().apply {
        charts.asSequence().take(MAX_CHARTS).forEach { chart ->
            put(JSONObject().apply {
                put("source", chart.spec.source.name)
                put("id", chart.spec.id)
                put("artwork", chart.artwork)
                put("topSongArtwork", chart.topSongArtwork)
                put("updateFrequency", chart.updateFrequency)
                put("tracks", JSONArray().apply {
                    chart.tracks.take(MAX_TRACKS).forEach { track ->
                        put(JSONObject().put("title", track.title).put("artist", track.artist))
                    }
                })
            })
        }
    }

    private fun decodeCharts(array: JSONArray?): List<NeteaseChartItem> {
        if (array == null) return emptyList()
        val out = ArrayList<NeteaseChartItem>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val spec = allChartSpecs["${o.optString("source")}:${o.optLong("id")}"] ?: continue
            val tracksArray = o.optJSONArray("tracks")
            val tracks = ArrayList<NeteaseChartTrackPreview>(tracksArray?.length() ?: 0)
            if (tracksArray != null) {
                for (j in 0 until tracksArray.length()) {
                    val t = tracksArray.optJSONObject(j) ?: continue
                    val title = t.optString("title")
                    if (title.isBlank()) continue
                    tracks += NeteaseChartTrackPreview(title, t.optString("artist"))
                }
            }
            out += NeteaseChartItem(
                spec = spec,
                artwork = o.optString("artwork"),
                topSongArtwork = o.optString("topSongArtwork"),
                updateFrequency = o.optString("updateFrequency", spec.defaultFrequency),
                tracks = tracks,
            )
        }
        return out
    }

    private fun encodeSongs(songs: List<Song>, limit: Int): JSONArray = JSONArray().apply {
        songs.asSequence().filter { it.id > 0L && it.title.isNotBlank() }.take(limit).forEach { song ->
            put(JSONObject().apply {
                put("id", song.id)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("albumId", song.albumId)
                put("artistId", song.artistId)
                put("duration", song.duration)
                put("uri", song.uri)
                put("artwork", song.artwork)
                put("cloud", song.cloud)
                put("provider", song.provider)
                put("vip", song.vip)
                put("albumRemoteId", song.albumRemoteId)
            })
        }
    }

    private fun decodeSongs(array: JSONArray?): List<Song> {
        if (array == null) return emptyList()
        val out = ArrayList<Song>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optLong("id", 0L)
            val title = o.optString("title")
            if (id <= 0L || title.isBlank()) continue
            out += Song(
                id = id,
                title = title,
                artist = o.optString("artist"),
                album = o.optString("album"),
                albumId = o.optLong("albumId", 0L),
                artistId = o.optLong("artistId", 0L),
                duration = o.optLong("duration", 0L),
                uri = o.optString("uri"),
                artwork = o.optString("artwork"),
                cloud = o.optBoolean("cloud", true),
                provider = o.optString("provider"),
                vip = o.optBoolean("vip", false),
                albumRemoteId = o.optString("albumRemoteId"),
            )
        }
        return out
    }
}
