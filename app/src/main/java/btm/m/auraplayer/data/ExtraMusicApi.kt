package btm.m.auraplayer.data

import android.content.Context
import android.content.SharedPreferences
import java.util.Base64
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

internal const val PROVIDER_SODA = "soda"
internal const val PROVIDER_BODIAN = "bodian"
internal const val PROVIDER_KUWO = "kuwo"
internal val EXTRA_MUSIC_PROVIDERS = listOf(PROVIDER_SODA, PROVIDER_BODIAN, PROVIDER_KUWO)

internal fun isExtraMusicProvider(provider: String?): Boolean = provider in EXTRA_MUSIC_PROVIDERS

data class ExtraAccount(
    val provider: String,
    val uid: String,
    val nickname: String,
    val avatar: String,
    val session: String,
    val likedId: String = "",
)

data class ExtraHomeSongSection(val id: String, val title: String, val songs: List<Song>)
data class ExtraHomePlaylistSection(val id: String, val title: String, val items: List<CloudPlaylist>)
data class ExtraHome(
    val songs: List<ExtraHomeSongSection> = emptyList(),
    val playlists: List<ExtraHomePlaylistSection> = emptyList(),
)

data class ExtraQr(
    val provider: String,
    val token: String,
    val imageBase64: String = "",
    val url: String = "",
    val extra: String = "",
)

sealed interface ExtraLoginPoll {
    data object Waiting : ExtraLoginPoll
    data object Scanned : ExtraLoginPoll
    data object Expired : ExtraLoginPoll
    data class Confirmed(val account: ExtraAccount) : ExtraLoginPoll
    data class Failed(val message: String) : ExtraLoginPoll
}

internal fun extraProviderLabel(provider: String): String = when (provider) {
    PROVIDER_SODA -> "汽水音乐"
    PROVIDER_BODIAN -> "波点音乐"
    PROVIDER_KUWO -> "酷我音乐"
    else -> provider
}

private fun stableId(raw: String): Long = raw.toLongOrNull() ?: (raw.hashCode().toLong() and 0x7FFFFFFFL)

private fun JSONObject.str(vararg keys: String): String = keys.firstNotNullOfOrNull { key ->
    optString(key).trim().takeUnless { it.isEmpty() || it == "null" }
}.orEmpty()

private fun JSONObject.objOrNull(key: String): JSONObject? = optJSONObject(key)

private fun bodyText(response: okhttp3.Response): String = response.body?.string().orEmpty()

/**
 * 汽水音乐 / 波点音乐 / 酷我音乐 的轻量直连接口。
 * 协议实现参考 Tingchuan-Standard（汽水 PC 端、波点 bd-api、酷我移动/网页端），
 * 数据层只保留 AliveSmusic 当前架构需要的搜索、首页、榜单歌单、取流、歌词与扫码登录。
 */
internal object ExtraMusicApi {
    @Volatile private var appContext: Context? = null
    @Volatile private var boundContext: Context? = null
    @Volatile private var testPrefs: SharedPreferences? = null

    private val client: OkHttpClient by lazy {
        CloudHttpClient.api.newBuilder()
            .callTimeout(18, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .build()
    }
    private val noRedirectClient: OkHttpClient by lazy {
        CloudHttpClient.api.newBuilder()
            .callTimeout(18, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private val homeCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, ExtraHome>>()
    private val catalogCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<CloudPlaylist>>>()
    private val playlistCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, List<Song>>>()
    private val sherlock = Any()

    @Volatile private var sodaDirectoryCache: Pair<Long, List<Song>>? = null
    @Volatile private var sodaDiscoverCache: Pair<Long, List<CloudPlaylist>>? = null
    @Volatile private var sodaChartsCache: Pair<Long, List<ExtraHomeSongSection>>? = null

    fun bind(context: Context) {
        appContext = context.applicationContext
        boundContext = context.applicationContext
        testPrefs = null
    }

    internal fun bindPreferencesForTest(prefs: SharedPreferences) {
        testPrefs = prefs
    }

    private fun context(): Context = boundContext ?: appContext ?: throw IllegalStateException("ExtraMusicApi not bound")

    private fun prefs(): SharedPreferences =
        testPrefs ?: context().getSharedPreferences("aura.cloud", Context.MODE_PRIVATE)

    private fun md5Upper(text: String): String =
        MessageDigest.getInstance("MD5").digest(text.toByteArray()).joinToString("") { "%02X".format(it) }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun cleanAvatar(raw: String): String {
        val value = raw.trim()
        return when {
            value.startsWith("//") -> "https:$value"
            value.startsWith("http://") -> "https://" + value.removePrefix("http://")
            value.startsWith("https://") -> value
            else -> ""
        }
    }

    private fun normalizeImage(raw: String): String {
        val value = raw.trim().replace("{size}", "500")
        if (value.isBlank()) return ""
        val absolute = when {
            value.startsWith("//") -> "https:$value"
            value.startsWith("http://") -> "https://" + value.removePrefix("http://")
            value.startsWith("https://") -> value
            value.matches(Regex("[A-Za-z0-9_./-]{4,200}")) ->
                "https://img1.kuwo.cn/star/albumcover/500/" + value.replaceFirst(Regex("^(?:120|150|240|300|500|700)/"), "")
            else -> return ""
        }
        return if (absolute.contains("img1.kwcdn.kuwo.cn")) absolute.replace("img1.kwcdn.kuwo.cn", "img1.kuwo.cn") else absolute
    }

    internal fun extraLrcFromLines(lines: List<Triple<Long, Long, String>>): String = buildString {
        for ((start, _, text) in lines.sortedBy { it.first }) {
            val minute = start / 60000L
            val second = (start % 60000L) / 1000L
            val cent = (start % 1000L) / 10L
            append("[%02d:%02d.%02d]%s\n".format(minute, second, cent, text))
        }
    }

    // ───────────────────────── 通用入口 ─────────────────────────

    fun home(provider: String, force: Boolean = false): ExtraHome {
        require(isExtraMusicProvider(provider))
        val now = System.currentTimeMillis()
        if (!force) homeCache[provider]?.takeIf { now - it.first in 0..300_000L }?.let { return it.second }
        val result = when (provider) {
            PROVIDER_SODA -> sodaHome()
            PROVIDER_BODIAN -> bodianHome()
            else -> kuwoHome()
        }
        homeCache[provider] = now to result
        return result
    }

    fun catalog(provider: String, force: Boolean = false): List<CloudPlaylist> {
        require(isExtraMusicProvider(provider))
        val now = System.currentTimeMillis()
        if (!force) catalogCache[provider]?.takeIf { now - it.first in 0..300_000L }?.let { return it.second }
        val result = when (provider) {
            PROVIDER_SODA -> sodaCatalog()
            PROVIDER_BODIAN -> bodianCatalog()
            else -> kuwoCatalog()
        }
        catalogCache[provider] = now to result
        return result
    }

    fun search(provider: String, query: String, offset: Int, pageSize: Int = 30): CloudPage<Song> {
        require(isExtraMusicProvider(provider))
        val q = query.trim()
        if (q.isEmpty()) return CloudPage(emptyList(), offset, false)
        return when (provider) {
            PROVIDER_SODA -> sodaSearch(q, offset, pageSize)
            PROVIDER_BODIAN -> bodianSearch(q, offset, pageSize)
            else -> kuwoSearch(q, offset, pageSize)
        }
    }

    /** 支持分享链接/纯 ID 直接解析；不支持的输入返回 null。 */
    fun resolveInput(provider: String, input: String): CloudPage<Song>? {
        val value = input.trim()
        return when (provider) {
            PROVIDER_SODA -> {
                val playlistId = Regex("playlist_id=([0-9]{10,22})").find(value)?.groupValues?.get(1)
                val trackId = Regex("track_id=([0-9]{10,22})").find(value)?.groupValues?.get(1)
                when {
                    playlistId != null -> CloudPage(sodaPlaylistTracks(playlistId, ""), 0, false)
                    trackId != null -> sodaTrackSong(trackId)?.let { CloudPage(listOf(it), 0, false) }
                    value.matches(Regex("[0-9]{10,22}")) -> {
                        val tracks = sodaPlaylistTracks(value, accountSession(PROVIDER_SODA) ?: "")
                        if (tracks.isNotEmpty()) CloudPage(tracks, 0, false) else sodaTrackSong(value)?.let { CloudPage(listOf(it), 0, false) }
                    }
                    else -> null
                }
            }
            PROVIDER_BODIAN -> if (value.matches(Regex("[0-9]{4,20}"))) {
                bodianTrack(value)?.let { CloudPage(listOf(it), 0, false) }
            } else null
            PROVIDER_KUWO -> {
                val rid = Regex("(?:musicId=|rid=|MUSIC_)([0-9]{4,20})").find(value)?.groupValues?.get(1)
                if (rid != null) kuwoTrack(rid)?.let { CloudPage(listOf(it), 0, false) } else null
            }
            else -> null
        }
    }

    fun playlistPage(provider: String, remoteId: String, offset: Int, pageSize: Int): CloudPage<Song> {
        require(isExtraMusicProvider(provider))
        return when (provider) {
            PROVIDER_SODA -> {
                val id = remoteId.substringAfter(':', remoteId)
                val key = "$provider:$remoteId"
                val all = playlistCache[key]?.takeIf { System.currentTimeMillis() - it.first < 180_000L }?.second
                    ?: when {
                        remoteId.startsWith("album:") -> sodaAlbumTracks(id)
                        remoteId.startsWith("chart:") -> sodaChartSongs(id)
                        else -> sodaPlaylistTracks(id, accountSession(provider) ?: "")
                    }.also { playlistCache[key] = System.currentTimeMillis() to it }
                val from = offset.coerceAtLeast(0)
                val slice = all.drop(from).take(pageSize)
                CloudPage(slice, from + slice.size, from + slice.size < all.size, all.size)
            }
            PROVIDER_BODIAN -> when {
                remoteId.startsWith("chart:") -> bodianChartPage(remoteId.removePrefix("chart:"), offset, pageSize)
                remoteId == "liked" || remoteId.startsWith("own:") || remoteId.startsWith("pl:") -> {
                    val id = when {
                        remoteId == "liked" -> {
                            val session = accountSession(provider) ?: throw IOException("BODIAN_LOGIN_REQUIRED")
                            bodianFondId(session) ?: throw IOException("BODIAN_LIKED_MISSING")
                        }
                        else -> remoteId.substringAfter(':')
                    }
                    val session = accountSession(provider) ?: ""
                    val own = remoteId.startsWith("own:") || remoteId == "liked"
                    val page = bodianPlaylistPage(id, offset, pageSize, session, own)
                    if (page.items.isEmpty() && !remoteId.startsWith("own:") && remoteId != "liked" && session.isNotBlank()) {
                        bodianPlaylistPage(id, offset, pageSize, session, true)
                    } else page
                }
                else -> bodianPlaylistPage(remoteId, offset, pageSize, accountSession(provider) ?: "", false)
            }
            else -> when {
                remoteId.startsWith("chart:") -> kuwoChartPage(remoteId.removePrefix("chart:"), offset, pageSize)
                remoteId.startsWith("own:") -> kuwoOwnPlaylistPage(remoteId.removePrefix("own:"), offset)
                else -> {
                    val id = remoteId.substringAfter(':', remoteId)
                    kuwoEditorialPage(id, offset, pageSize)
                }
            }
        }
    }

    fun accountPlaylists(provider: String, account: ExtraAccount): List<CloudPlaylist> = when (provider) {
        PROVIDER_SODA -> sodaAccountPlaylists(account.session)
        PROVIDER_BODIAN -> bodianAccountPlaylists(account)
        PROVIDER_KUWO -> kuwoAccountPlaylists(account.session)
        else -> emptyList()
    }

    fun audio(provider: String, id: String, level: String = "128"): String? {
        // 设置项沿用网易云档位字符串（standard/higher/exhigh/lossless/hires…），统一折算为本模块档位。
        val normalized = when (level.lowercase()) {
            "flac", "lossless", "hires", "master", "jymaster", "vivid", "dolby", "sky", "jyeffect" -> "flac"
            "320", "higher", "exhigh" -> "320"
            else -> "128"
        }
        return when (provider) {
            PROVIDER_SODA -> sodaAudio(id)
            PROVIDER_BODIAN -> bodianAudio(id, normalized)
            PROVIDER_KUWO -> kuwoAudio(id, normalized)
            else -> null
        }
    }

    /** 返回 LRC 文本；找不到时返回 null。 */
    fun lyrics(provider: String, song: Song): String? = runCatching {
        when (provider) {
            PROVIDER_SODA -> sodaLyrics(trackIdOf(song))
            PROVIDER_BODIAN -> bodianLyrics(trackIdOf(song))
            PROVIDER_KUWO -> kuwoLyrics(trackIdOf(song))
            else -> null
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    fun clearCaches(provider: String? = null) {
        if (provider == null) {
            homeCache.clear(); catalogCache.clear(); playlistCache.clear()
            sodaDirectoryCache = null; sodaDiscoverCache = null; sodaChartsCache = null
        } else {
            homeCache.remove(provider); catalogCache.remove(provider)
            playlistCache.keys.removeAll { it.startsWith("$provider:") }
            if (provider == PROVIDER_SODA) {
                sodaDirectoryCache = null; sodaDiscoverCache = null; sodaChartsCache = null
            }
        }
    }

    private fun trackIdOf(song: Song): String =
        song.uri.substringBefore('?').substringAfterLast('/').ifBlank { song.id.toString() }

    // 账号会话由 AuraApplication 统一持久化；这里做轻量读取，避免所有接口都传 account 参数。
    private fun accountSession(provider: String): String? {
        val raw = prefs().getString("extraAccount.$provider", "").orEmpty()
        if (raw.isBlank()) return null
        return runCatching { JSONObject(raw).optString("session").takeIf { it.isNotBlank() } }.getOrNull()
    }

    // ───────────────────────── 汽水音乐 ─────────────────────────

    private data class SodaDevice(val deviceId: String, val installId: String, val cookie: String)

    private fun sodaDevice(): SodaDevice {
        val p = prefs()
        val did = p.getString("extra.soda.did", "").orEmpty()
        val iid = p.getString("extra.soda.iid", "").orEmpty()
        return if (did.matches(Regex("[0-9]{10,24}")) && iid.matches(Regex("[0-9]{10,24}"))) {
            SodaDevice(did, iid, p.getString("extra.soda.cookie", "").orEmpty())
        } else {
            SodaDevice("7293846150283746", "7293846150283747", "")
        }
    }

    private fun saveSodaDevice(device: SodaDevice) {
        prefs().edit()
            .putString("extra.soda.did", device.deviceId)
            .putString("extra.soda.iid", device.installId)
            .putString("extra.soda.cookie", device.cookie)
            .apply()
    }

    private fun sodaPcUrl(path: String, device: SodaDevice): String {
        val query = listOf(
            "aid" to "386088", "app_name" to "luna_pc", "region" to "cn", "geo_region" to "cn",
            "os_region" to "cn", "sim_region" to "", "device_id" to device.deviceId,
            "iid" to device.installId, "fp" to device.deviceId, "cdid" to "",
            "version_name" to "3.7.0", "version_code" to "30070000", "channel" to "official",
            "build_mode" to "master", "network_carrier" to "", "ac" to "wifi",
            "tz_name" to "Asia/Shanghai", "resolution" to "", "device_platform" to "windows",
            "device_type" to "Windows", "os_version" to "Windows 10",
        ).joinToString("&") { "${it.first}=${encode(it.second)}" }
        return "https://api.qishui.com$path?$query"
    }

    private fun sodaPcRequest(
        path: String,
        cookie: String,
        device: SodaDevice,
        body: JSONObject? = null,
        extraQuery: List<Pair<String, String>> = emptyList(),
    ): JSONObject {
        val base = sodaPcUrl(path, device)
        val url = if (extraQuery.isEmpty()) base else base + "&" + extraQuery.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        val builder = Request.Builder().url(url)
            .header("Accept", "application/json")
            .header("User-Agent", "LunaPC/3.7.0(452316191)")
        if (cookie.isNotBlank()) builder.header("Cookie", cookie)
        if (body != null) {
            val payload = body.toString()
            builder.header("Content-Type", "application/json; charset=utf-8")
            builder.header("X-SS-STUB", md5Upper(payload))
            builder.header("X-Luna-Background-Type", "foreground")
            builder.header("X-Luna-Is-Background-Req", "0")
            builder.header("X-Luna-Is-Local-User", "0")
            builder.post(payload.toRequestBody(jsonMedia))
        } else {
            builder.get()
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = bodyText(response)
            if (!response.isSuccessful) throw IOException("SODA_HTTP_${response.code}")
            if (text.isBlank()) throw IOException("SODA_EMPTY")
            return runCatching { JSONObject(text) }.getOrElse { throw IOException("SODA_FORMAT") }
        }
    }

    private fun sodaRoot(root: JSONObject): JSONObject = root.optJSONObject("data") ?: root

    private fun sodaCheckStatus(root: JSONObject) {
        val status = root.optInt("status_code", root.optJSONObject("status_info")?.optInt("status_code", 0) ?: 0)
        if (status != 0) {
            val msg = root.optJSONObject("status_info")?.optString("status_msg").orEmpty()
                .ifBlank { root.optString("message") }.ifBlank { "SODA_$status" }
            throw IOException(msg)
        }
    }

    private fun sodaCover(cover: JSONObject?): String {
        if (cover == null) return ""
        val urls = cover.optJSONArray("urls") ?: return ""
        val uri = cover.optString("uri")
        val candidates = (0 until urls.length()).mapNotNull { cleanAvatar(urls.optString(it)).takeIf(String::isNotBlank) }
        candidates.firstOrNull { !it.endsWith("/") && !it.endsWith("/img/") }?.let { return it }
        if (!uri.matches(Regex("tos-cn-v-[0-9a-zA-Z-]{1,32}/[a-zA-Z0-9_-]{6,120}"))) return ""
        val cdn = candidates.firstOrNull { it.endsWith("/img/") && (it.contains("luna.douyinpic.com")) } ?: return ""
        return cdn.trimEnd('/') + "/" + uri + "~c5_375x375.jpg"
    }

    private fun sodaSong(track: JSONObject): Song? {
        val id = track.str("track_id", "trackId", "id").takeIf { it.matches(Regex("[0-9]{8,24}")) && it.any { c -> c != '0' } } ?: return null
        val title = stripTranslatedTitleSuffix(
            track.str("originalName", "original_name", "name_original", "name", "trackName", "title")
        ).takeIf { it.isNotBlank() } ?: return null
        val album = track.optJSONObject("album")
        val artists = track.optJSONArray("artists")
        val artist = buildList {
            if (artists != null) for (i in 0 until artists.length()) artists.optJSONObject(i)?.str("name")?.takeIf(String::isNotBlank)?.let(::add)
        }.joinToString(" / ").ifBlank { track.str("artistName", "artist") }
        val rawDuration = track.optDouble("duration", 0.0)
        val duration = track.optLong("durationMs").takeIf { it > 0L }
            ?: track.optLong("duration_ms").takeIf { it > 0L }
            ?: when {
                rawDuration <= 0.0 || !rawDuration.isFinite() -> 0L
                rawDuration < 7200.0 -> (rawDuration * 1000.0).toLong()
                else -> rawDuration.toLong()
            }
        val cover = sodaCover(album?.optJSONObject("url_cover")).ifBlank { sodaCover(track.optJSONObject("url_cover")) }
        return Song(
            id = stableId(id), title = title, artist = artist,
            album = album?.str("name").orEmpty().ifBlank { track.str("albumName", "album_name") },
            albumId = album?.str("id", "album_id")?.toLongOrNull() ?: 0L,
            albumRemoteId = album?.str("id", "album_id").orEmpty(),
            duration = duration,
            uri = "aura://soda/$id",
            artwork = cover.ifBlank { track.str("cover", "artwork", "cover_url") },
            cloud = true, provider = PROVIDER_SODA,
            vip = track.optBoolean("vip") || track.optJSONObject("label_info")?.optBoolean("only_vip_playable") == true,
        )
    }

    private fun sodaMediaTrack(row: JSONObject): Song? {
        val entity = row.optJSONObject("entity") ?: row
        val track = entity.optJSONObject("track_wrapper")?.optJSONObject("track")
            ?: entity.optJSONObject("track")
            ?: row.optJSONObject("track_wrapper")?.optJSONObject("track")
            ?: row.optJSONObject("track")
            ?: row.optJSONObject("ranked_track")
            ?: return null
        return sodaSong(track)
    }

    private fun sodaDiscoverRaw(): JSONObject = sodaPcRequest("/luna/pc/discover", "", sodaDevice(), JSONObject())

    private fun sodaParseDiscover(root: JSONObject): Pair<List<ExtraHomeSongSection>, List<CloudPlaylist>> {
        val blocks = sodaRoot(root).optJSONArray("blocks") ?: return emptyList<ExtraHomeSongSection>() to emptyList<CloudPlaylist>()
        val songSections = ArrayList<ExtraHomeSongSection>()
        val playlists = LinkedHashMap<String, CloudPlaylist>()
        for (i in 0 until blocks.length()) {
            val block = blocks.optJSONObject(i) ?: continue
            val inner = block.optJSONArray("inner_block") ?: continue
            val blockType = block.optString("type")
            for (j in 0 until inner.length()) {
                val item = inner.optJSONObject(j) ?: continue
                val type = item.optString("type")
                val id = item.str("inner_block_id")
                if (type == "discover_track_top_list" || blockType == "discover_top_song_list") {
                    if (!id.matches(Regex("[0-9]{10,22}"))) continue
                    val rows = item.optJSONArray("resources")
                    val songs = (0 until (rows?.length() ?: 0)).mapNotNull { index ->
                        rows?.optJSONObject(index)?.let { entry ->
                            val entity = entry.optJSONObject("entity") ?: entry
                            sodaMediaTrack(entity.optJSONObject("ranked_track") ?: entity)
                        }
                    }.distinctBy { it.key }
                    if (songs.isNotEmpty()) {
                        songSections.add(ExtraHomeSongSection("chart:$id", item.str("title").ifBlank { "汽水榜单" }, songs))
                    }
                } else if (type == "discover_playlist" || blockType == "discover_feed_playlist") {
                    val entry = item.optJSONArray("resources")?.optJSONObject(0)?.optJSONObject("entity")?.optJSONObject("playlist")
                    val pid = entry?.str("id").orEmpty().ifBlank { id }
                    if (!pid.matches(Regex("[0-9]{10,22}"))) continue
                    val title = entry?.str("title").orEmpty().ifBlank { item.str("title") }
                    if (title.isBlank()) continue
                    val cover = sodaCover(entry?.optJSONObject("url_cover"))
                    val count = entry?.optInt("count_tracks", 0)?.takeIf { it > 0 }
                        ?: entry?.optJSONObject("resource_cnt")?.optInt("track_cnt", 0)?.takeIf { it > 0 } ?: 0
                    playlists.putIfAbsent(pid, CloudPlaylist(stableId(pid), title, count, cover, provider = PROVIDER_SODA, remoteId = "pl:$pid"))
                }
            }
        }
        return songSections to playlists.values.toList()
    }

    private fun sodaDiscoverPlaylists(): List<CloudPlaylist> {
        val now = System.currentTimeMillis()
        sodaDiscoverCache?.takeIf { now - it.first in 0..600_000L }?.let { return it.second }
        val playlists = runCatching { sodaParseDiscover(sodaDiscoverRaw()).second }.getOrDefault(emptyList())
        if (playlists.isNotEmpty()) sodaDiscoverCache = now to playlists
        return playlists
    }

    private fun sodaCharts(): List<ExtraHomeSongSection> {
        val now = System.currentTimeMillis()
        sodaChartsCache?.takeIf { now - it.first in 0..600_000L }?.let { return it.second }
        val sections = runCatching { sodaParseDiscover(sodaDiscoverRaw()).first }.getOrDefault(emptyList())
        if (sections.isNotEmpty()) sodaChartsCache = now to sections
        return sections
    }

    private fun sodaChartRoot(chartId: String): JSONObject {
        if (!chartId.matches(Regex("[0-9]{10,22}"))) throw IOException("SODA_CHART_ID")
        return sodaPcRequest("/luna/pc/charts/$chartId", "", sodaDevice())
    }

    private fun sodaChartSongs(chartId: String): List<Song> {
        val root = sodaChartRoot(chartId)
        val chart = sodaRoot(root).optJSONObject("chart") ?: return emptyList()
        val rows = chart.optJSONArray("track_ranks") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { index ->
            rows.optJSONObject(index)?.optJSONObject("track")?.let(::sodaSong)
                ?: rows.optJSONObject(index)?.let(::sodaMediaTrack)
        }.distinctBy { it.key }
    }

    private fun sodaPlaylistTracks(playlistId: String, cookie: String): List<Song> {
        if (!playlistId.matches(Regex("[0-9]{10,22}"))) return emptyList()
        val device = sodaDevice()
        val fromApi = runCatching {
            val root = sodaPcRequest(
                "/luna/pc/playlist/detail", cookie, device,
                extraQuery = listOf("playlist_id" to playlistId, "cursor" to "0", "count" to "200"),
            )
            val page = sodaRoot(root)
            parseSodaPlaylistRows(page.optJSONArray("media_resources"))
        }.getOrDefault(emptyList())
        if (fromApi.isNotEmpty()) return fromApi
        return runCatching { sodaSharePlaylist(playlistId) }.getOrDefault(emptyList())
    }

    private fun parseSodaPlaylistRows(rows: JSONArray?): List<Song> {
        if (rows == null) return emptyList()
        return (0 until rows.length()).mapNotNull { i -> rows.optJSONObject(i)?.let(::sodaMediaTrack) }.distinctBy { it.key }
    }

    private fun sodaShareJson(type: String, id: String): JSONObject {
        val url = "https://music.douyin.com/qishui/share/$type?${if (type == "track") "track_id" else "playlist_id"}=$id"
        val req = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Referer", "https://music.douyin.com/")
            .build()
        val html = client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw IOException("SODA_SHARE_${response.code}")
            bodyText(response)
        }
        val marker = "_ROUTER_DATA = "
        val jsonText = html.substringAfter(marker, "").substringBefore("</script>").trim()
        if (jsonText.isBlank()) throw IOException("SODA_SHARE_FORMAT")
        val loader = JSONObject(jsonText).optJSONObject("loaderData") ?: throw IOException("SODA_SHARE_FORMAT")
        val page = loader.optJSONObject("${type}_page") ?: throw IOException("SODA_SHARE_FORMAT")
        return if (type == "track") page.optJSONObject("audioWithLyricsOption") ?: throw IOException("SODA_TRACK_FORMAT") else page
    }

    private fun sodaSharePlaylist(playlistId: String): List<Song> {
        val page = sodaShareJson("playlist", playlistId)
        val rows = page.optJSONArray("medias") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            val track = rows.optJSONObject(i)?.optJSONObject("entity")?.optJSONObject("track") ?: return@mapNotNull null
            sodaSong(track)
        }.distinctBy { it.key }
    }

    private fun sodaTrackInfo(id: String): JSONObject? = runCatching { sodaShareJson("track", id) }.getOrNull()

    private fun sodaTrackSong(id: String): Song? {
        val info = sodaTrackInfo(id) ?: return null
        if (info.optInt("status_code", 0) != 0) return null
        if (!info.optBoolean("hasCopyright", true)) return null
        val title = stripTranslatedTitleSuffix(
            info.str("originalName", "original_name", "name_original", "name", "track_name", "title")
        ).ifBlank { null } ?: return null
        val artists = info.optJSONArray("artists")
        val artist = buildList {
            if (artists != null) for (i in 0 until artists.length()) artists.optJSONObject(i)?.str("name")?.takeIf(String::isNotBlank)?.let(::add)
        }.joinToString(" / ").ifBlank { info.str("artist", "artistName", "singer") }
        val cover = sodaCover(info.optJSONObject("album")?.optJSONObject("url_cover"))
            .ifBlank { sodaCover(info.optJSONObject("url_cover")) }
        val seconds = info.optDouble("duration", 0.0)
        return Song(
            id = stableId(id), title = title, artist = artist,
            album = info.optJSONObject("album")?.str("name").orEmpty(),
            duration = if (seconds > 0 && seconds < 7200) (seconds * 1000).toLong() else 0L,
            uri = "aura://soda/$id",
            artwork = cover,
            cloud = true, provider = PROVIDER_SODA,
            vip = info.optBoolean("encrypt", false) || info.optString("group_playable_level") == "vip",
        )
    }

    private fun sodaAlbumTracks(albumId: String): List<Song> {
        val root = sodaPcRequest("/luna/pc/albums/$albumId", accountSession(PROVIDER_SODA) ?: "", sodaDevice())
        val rows = sodaRoot(root).optJSONArray("tracks") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            sodaSong(row.optJSONObject("track") ?: row)
        }.distinctBy { it.key }
    }

    private fun sodaHome(): ExtraHome {
        val (charts, playlists) = runCatching { sodaParseDiscover(sodaDiscoverRaw()) }.getOrDefault(emptyList<ExtraHomeSongSection>() to emptyList())
        val songSections = charts.ifEmpty { listOf("7036274230471712007" to "热歌榜", "7060812597884869927" to "新歌榜")
            .mapNotNull { (id, title) -> runCatching { ExtraHomeSongSection("chart:$id", title, sodaChartSongs(id)) }.getOrNull() }
            .filter { it.songs.isNotEmpty() } }
        val playlistSections = buildList {
            if (playlists.isNotEmpty()) add(ExtraHomePlaylistSection("discover_playlists", "推荐歌单", playlists))
            val chartItems = songSections.map { section ->
                val id = section.id.removePrefix("chart:")
                CloudPlaylist(stableId("chart:$id"), section.title, section.songs.size, section.songs.firstOrNull()?.artwork.orEmpty(), provider = PROVIDER_SODA, remoteId = "chart:$id")
            }
            if (chartItems.isNotEmpty()) add(ExtraHomePlaylistSection("charts", "汽水榜单", chartItems))
        }
        return ExtraHome(songSections, playlistSections)
    }

    private fun sodaCatalog(): List<CloudPlaylist> {
        val playlists = sodaDiscoverPlaylists()
        val charts = sodaCharts().map { section ->
            val id = section.id.removePrefix("chart:")
            CloudPlaylist(stableId("chart:$id"), section.title, section.songs.size, section.songs.firstOrNull()?.artwork.orEmpty(), provider = PROVIDER_SODA, remoteId = "chart:$id")
        }
        return charts + playlists
    }

    private fun sodaDirectory(): List<Song> {
        val now = System.currentTimeMillis()
        sodaDirectoryCache?.takeIf { now - it.first in 0..900_000L }?.let { return it.second }
        val songs = java.util.Collections.synchronizedMap(LinkedHashMap<String, Song>())
        sodaCharts().forEach { section -> section.songs.forEach { songs.putIfAbsent(it.key, it) } }
        // 发现页全部歌单并行拉取，尽量扩大可按歌名/歌手检索的曲库范围；加载失败不影响其余来源。
        val playlists = sodaDiscoverPlaylists()
        if (playlists.isNotEmpty()) {
            val lock = Any()
            val pool = java.util.concurrent.Executors.newFixedThreadPool(4)
            try {
                val futures = playlists.map { playlist ->
                    pool.submit {
                        val id = playlist.remoteId.removePrefix("pl:")
                        val tracks = runCatching { sodaPlaylistTracks(id, "") }.getOrDefault(emptyList())
                        if (tracks.isNotEmpty()) synchronized(lock) { tracks.forEach { songs.putIfAbsent(it.key, it) } }
                    }
                }
                futures.forEach { runCatching { it.get(12, TimeUnit.SECONDS) } }
            } finally {
                pool.shutdownNow()
            }
        }
        val result = songs.values.toList()
        if (result.isNotEmpty()) sodaDirectoryCache = now to result
        return result
    }

    private fun sodaSearch(query: String, offset: Int, pageSize: Int): CloudPage<Song> {
        val resolved = resolveInput(PROVIDER_SODA, query)
        if (resolved != null && resolved.items.isNotEmpty()) return resolved
        val tokens = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        val matches = sodaDirectory().filter { song ->
            val haystack = (song.title + " " + song.artist + " " + song.album).lowercase()
            tokens.all { haystack.contains(it) }
        }
        val page = matches.drop(offset).take(pageSize)
        return CloudPage(page, offset + page.size, offset + page.size < matches.size, matches.size)
    }

    private fun sodaAudio(id: String): String? {
        if (!id.matches(Regex("[0-9]{8,24}"))) return null
        val info = sodaTrackInfo(id) ?: return null
        val duration = info.optDouble("duration", 0.0)
        if (duration <= 0.0 || !duration.isFinite()) return null
        if (info.optInt("status_code", -1) != 0 || !info.optBoolean("hasCopyright")) return null
        if (info.optBoolean("encrypt", true)) return null
        if (info.optString("group_playable_level") != "free") return null
        if (info.optDouble("previewStart", -1.0) != 0.0) return null
        if (info.optDouble("previewEnd", 0.0) < duration - 0.05) return null
        return cleanAvatar(info.optString("url")).takeIf { it.startsWith("https://") }
    }

    private fun sodaLyrics(id: String): String? {
        val info = sodaTrackInfo(id) ?: return null
        if (info.optInt("status_code", -1) != 0) return null
        val rows = info.optJSONObject("lyrics")?.optJSONArray("sentences") ?: return null
        val lines = ArrayList<Triple<Long, Long, String>>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val start = row.optLong("startMs", -1L)
            val end = row.optLong("endMs", -1L)
            val text = row.optString("text").trim()
            if (start >= 0L && end > start && text.isNotBlank()) lines.add(Triple(start, end, text))
        }
        return if (lines.isEmpty()) null else extraLrcFromLines(lines)
    }

    // ───────────────────────── 波点音乐 ─────────────────────────

    private fun bodianDeviceId(): String {
        val p = prefs()
        p.getString("extra.bodian.devid", "")?.takeIf { it.length == 32 }?.let { return it }
        val id = UUID.randomUUID().toString().replace("-", "")
        p.edit().putString("extra.bodian.devid", id).apply()
        return id
    }

    private fun bodianCall(path: String, args: List<Pair<String, String>> = emptyList(), session: String = ""): JSONObject {
        val devid = bodianDeviceId()
        val query = if (session.isNotBlank()) {
            args + listOf("uid" to session.substringBefore(':').trim(), "token" to session.substringAfter(':').trim())
        } else args
        val url = ("https://bd-api.kuwo.cn/api/$path").toHttpUrlBuilder()
            .apply { query.forEach { addQueryParameter(it.first, it.second) } }
            .build()
        val builder = Request.Builder().url(url)
            .header("User-Agent", "Dart/3.3 (dart:io)")
            .header("plat", "win").header("channel", "W1").header("ver", "1.1.7")
            .header("svrver", "13").header("api-ver", "application/json")
            .header("brand", "Windows").header("net", "wifi")
            .header("devid", devid).header("qimei36", devid)
        if (session.isNotBlank()) {
            builder.header("uid", session.substringBefore(':'))
            builder.header("token", session.substringAfter(':'))
        }
        client.newCall(builder.build()).execute().use { response ->
            val text = bodyText(response)
            if (!response.isSuccessful) throw IOException("BODIAN_HTTP_${response.code}")
            val json = runCatching { JSONObject(text) }.getOrElse { throw IOException("BODIAN_FORMAT") }
            val code = json.optInt("code", 200)
            if (code != 200) throw IOException("BODIAN_$code")
            return json.optJSONObject("data") ?: JSONObject().put("list", json.optJSONArray("data"))
        }
    }

    private fun bodianPost(path: String, body: JSONObject): JSONObject {
        val devid = bodianDeviceId()
        val url = "https://bd-api.kuwo.cn/api/$path"
        val req = Request.Builder().url(url)
            .header("User-Agent", "Dart/3.3 (dart:io)")
            .header("plat", "win").header("channel", "W1").header("ver", "1.1.7")
            .header("svrver", "13").header("api-ver", "application/json")
            .header("brand", "Windows").header("net", "wifi")
            .header("devid", devid).header("qimei36", devid)
            .header("Content-Type", "application/json; charset=utf-8")
            .post(body.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { response ->
            val text = bodyText(response)
            if (!response.isSuccessful) throw IOException("BODIAN_HTTP_${response.code}")
            val json = runCatching { JSONObject(text) }.getOrElse { throw IOException("BODIAN_FORMAT") }
            val code = json.optInt("code", 200)
            if (code != 200) throw IOException("BODIAN_$code")
            return json.optJSONObject("data") ?: JSONObject()
        }
    }

    // 避免引入 OkHttp UrlBuilder 扩展名冲突的小工具。
    private fun String.toHttpUrlBuilder(): okhttp3.HttpUrl.Builder = toHttpUrl().newBuilder()

    private fun bodianSong(row: JSONObject): Song? {
        val id = row.str("musicId", "music_id", "rid", "id").takeIf { it.matches(Regex("[0-9]{1,20}")) && (it.toLongOrNull() ?: 0L) > 0L } ?: return null
        val title = stripTranslatedTitleSuffix(
            row.str("originalName", "original_name", "name_original", "name", "songName", "title")
        ).takeIf { it.isNotBlank() } ?: return null
        val artist = row.str("artist").ifBlank {
            val artists = row.optJSONArray("artists")
            buildList {
                if (artists != null) for (i in 0 until artists.length()) artists.optJSONObject(i)?.str("name")?.takeIf(String::isNotBlank)?.let(::add)
            }.joinToString(" / ")
        }
        val pay = row.optJSONObject("payInfo")
        val vip = (pay?.optInt("paytype", 0) ?: 0) > 0 || pay?.optBoolean("cannotOnlinePlay") == true ||
            (pay?.optInt("cannotOnlinePlay", 0) ?: 0) == 1 || (pay?.optInt("listen_fragment", 0) ?: 0) > 0
        val cover = listOf("albumPic", "albumPic120", "pic", "cover", "albumPic500")
            .firstNotNullOfOrNull { normalizeImage(row.optString(it)).takeIf(String::isNotBlank) }.orEmpty()
        val rawDuration = row.optDouble("duration", 0.0)
        val duration = row.optLong("durationMs").takeIf { it > 0L } ?: when {
            rawDuration <= 0.0 || !rawDuration.isFinite() -> 0L
            rawDuration < 10000.0 -> (rawDuration * 1000).toLong()
            else -> rawDuration.toLong()
        }
        return Song(
            id = id.toLongOrNull() ?: return null, title = title, artist = artist,
            album = row.str("album", "albumName"),
            albumRemoteId = row.str("albumId", "albumid"),
            duration = duration,
            uri = "aura://bodian/$id",
            artwork = cover, cloud = true, provider = PROVIDER_BODIAN, vip = vip,
        )
    }

    private fun bodianTrackPage(data: JSONObject, rows: JSONArray, offset: Int, size: Int): CloudPage<Song> {
        val songs = (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::bodianSong) }.distinctBy { it.key }
        if (rows.length() > 0 && songs.isEmpty()) throw IOException("BD_TRACK_FORMAT")
        val total = data.optInt("total", 0).takeIf { it > 0 }
        val next = offset + size
        val more = when {
            songs.isEmpty() -> false
            total != null -> next < total
            data.optInt("pages", 0) > 0 -> offset / size + 1 < data.optInt("pages")
            else -> rows.length() >= size
        }
        return CloudPage(songs, next, more, total)
    }

    private fun bodianSearch(query: String, offset: Int, size: Int): CloudPage<Song> {
        val data = bodianCall("search/music/list", listOf(
            "keyword" to query.ifBlank { "热门" }, "pn" to (offset / size).toString(),
            "rn" to size.toString(), "correct" to "1",
        ))
        val rows = data.optJSONArray("resultList") ?: return CloudPage(emptyList(), offset, false)
        return bodianTrackPage(data, rows, offset, size)
    }

    private fun bodianHome(): ExtraHome {
        val songSections = ArrayList<ExtraHomeSongSection>()
        listOf(1, 12).forEach { module ->
            val data = runCatching { bodianCall("service/home/module", listOf("moduleId" to module.toString())) }.getOrNull() ?: return@forEach
            val rows = data.optJSONArray("songList") ?: return@forEach
            for (i in 0 until minOf(rows.length(), 10)) {
                val row = rows.optJSONObject(i) ?: continue
                val title = row.optString("title").trim()
                if (title.isBlank() || title == "null") continue
                if (module == 12 && title == "潮趣日推") continue
                val cards = row.optJSONArray("songs") ?: continue
                val songs = (0 until cards.length()).mapNotNull { cards.optJSONObject(it)?.let(::bodianSong) }.distinctBy { it.key }
                if (songs.isNotEmpty()) {
                    songSections.add(ExtraHomeSongSection("module:$module:$title", title, songs))
                }
            }
        }
        val playlists = bodianCatalog()
        val sections = buildList {
            if (playlists.isNotEmpty()) add(ExtraHomePlaylistSection("bodian_catalog", "榜单与精选歌单", playlists))
        }
        return ExtraHome(songSections, sections)
    }

    private fun bodianShelves(kind: String): List<CloudPlaylist> {
        val rows: JSONArray? = when (kind) {
            "chart" -> {
                val data = runCatching { bodianCall("service/home/bangNew") }.getOrNull()
                val groups = data?.optJSONArray("bangList") ?: data?.optJSONArray("list") ?: data
                val collected = JSONArray()
                if (groups is JSONArray) {
                    for (i in 0 until groups.length()) {
                        val group = groups.optJSONObject(i) ?: continue
                        val inner = group.optJSONArray("bangList")
                        if (inner != null) for (j in 0 until inner.length()) inner.optJSONObject(j)?.let { collected.put(it) }
                        else collected.put(group)
                    }
                }
                collected
            }
            else -> runCatching {
                bodianCall("service/category/playlist", listOf("pn" to "1", "rn" to "24"))
            }.getOrNull()?.optJSONArray("playLists") ?: runCatching {
                bodianCall("service/category/playlist", listOf("pn" to "1", "rn" to "24"))
            }.getOrNull()?.optJSONArray("playlists")
        }
        if (rows == null) return emptyList()
        val prefix = if (kind == "chart") "chart:" else "pl:"
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val id = row.str("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CloudPlaylist(
                id = stableId("$prefix$id"), name = row.str("name").ifBlank { if (kind == "chart") "波点榜单" else "波点歌单" },
                count = row.optString("musicCount", row.optString("musicnum", "")).toIntOrNull() ?: 0,
                artwork = normalizeImage(row.str("pic", "cover", "img")),
                provider = PROVIDER_BODIAN, remoteId = "$prefix$id",
            )
        }.distinctBy { it.remoteId }
    }

    private fun bodianCatalog(): List<CloudPlaylist> =
        bodianShelves("chart") + bodianShelves("plaza")

    private fun bodianPlaylistPage(id: String, offset: Int, size: Int, session: String, own: Boolean): CloudPage<Song> {
        val data = bodianCall(
            "service/playlist/$id/musicList",
            listOf("pn" to (1 + offset / size).toString(), "rn" to size.toString(), "source" to if (own) "5" else "4"),
            session,
        )
        val rows = data.optJSONArray("musicList") ?: data.optJSONArray("songList") ?: data.optJSONArray("songs")
            ?: data.optJSONArray("list") ?: data.optJSONObject("musicList")?.optJSONArray("list")
            ?: return CloudPage(emptyList(), offset, false)
        return bodianTrackPage(data, rows, offset, size)
    }

    private fun bodianChartPage(id: String, offset: Int, size: Int): CloudPage<Song> {
        if (!id.matches(Regex("[0-9]{1,20}"))) return CloudPage(emptyList(), offset, false)
        val data = bodianCall("service/bang/$id/musics", listOf("pn" to (1 + offset / size).toString(), "rn" to size.toString()))
        val rows = data.optJSONArray("musics") ?: data.optJSONArray("musicList") ?: return CloudPage(emptyList(), offset, false)
        return bodianTrackPage(data, rows, offset, size)
    }

    private fun bodianTrack(id: String): Song? {
        if (!id.matches(Regex("[0-9]{1,20}"))) return null
        val data = runCatching { bodianCall("service/music/detail", listOf("musicId" to id)) }.getOrNull() ?: return null
        val row = data.optJSONObject("music") ?: data.optJSONObject("song") ?: data
        return bodianSong(row)
    }

    private fun bodianFondId(session: String): String? {
        val uid = session.substringBefore(':')
        if (uid.isBlank()) return null
        val data = runCatching { bodianCall("service/playlist/fond", listOf("userId" to uid, "fromUid" to uid), session) }.getOrNull() ?: return null
        fun idOf(obj: JSONObject?): String? {
            if (obj == null) return null
            for (key in listOf("id", "playListId", "playlistId", "listId")) {
                val raw = obj.optString(key).trim()
                if (raw.matches(Regex("[0-9]{1,20}")) && raw.any { it != '0' }) return raw
            }
            for (key in listOf("playList", "playlist", "info", "list")) idOf(obj.optJSONObject(key))?.let { return it }
            return null
        }
        return idOf(data)
    }

    private fun bodianAccountPlaylists(account: ExtraAccount): List<CloudPlaylist> {
        val result = ArrayList<CloudPlaylist>()
        val fondId = bodianFondId(account.session)
        result.add(CloudPlaylist(stableId("bodian:liked"), "我的喜欢", 0, "", specialType = 5, provider = PROVIDER_BODIAN, remoteId = "liked"))
        val data = runCatching { bodianCall("service/playlist/userCreate", listOf("userId" to account.uid), account.session) }.getOrNull()
        val rows = data?.optJSONArray("playLists") ?: data?.optJSONArray("playlists") ?: data?.optJSONArray("list")
        if (rows != null) {
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val id = row.str("id").takeIf { it.isNotBlank() } ?: continue
                if (id == fondId) continue
                result.add(CloudPlaylist(
                    id = stableId("bodian:own:$id"), name = row.str("name").ifBlank { "波点歌单" },
                    count = row.optString("musicCount", "").toIntOrNull() ?: 0,
                    artwork = normalizeImage(row.str("pic")),
                    provider = PROVIDER_BODIAN, remoteId = "own:$id",
                ))
            }
        }
        return result.distinctBy { it.remoteId }
    }

    private fun bodianAudio(id: String, level: String): String? {
        if (!id.matches(Regex("[0-9]{1,20}"))) return null
        val tiers = when (level) {
            "flac" -> listOf("flac" to "2000kflac", "320" to "320kmp3", "128" to "128kmp3")
            "320" -> listOf("320" to "320kmp3", "128" to "128kmp3")
            else -> listOf("128" to "128kmp3")
        }
        val devid = bodianDeviceId()
        for ((format, br) in tiers) {
            val data = runCatching {
                bodianCall("play/music/v2/audioUrl", listOf(
                    "devId" to devid, "musicId" to id, "format" to format, "br" to br, "freeSign" to "",
                ), accountSession(PROVIDER_BODIAN) ?: "")
            }.getOrNull() ?: continue
            val returned = data.str("musicId", "music_id")
            if (returned.isNotBlank() && returned != id) continue
            val candidates = listOf(data) + listOfNotNull(data.optJSONObject("audio"), data.optJSONObject("audioInfo"))
            for (item in candidates) {
                for (key in listOf("audioHttpsUrl", "audioUrl", "audio_https_url", "audio_url", "backupAudioUrl")) {
                    val raw = item.str(key)
                    if (raw.isBlank()) continue
                    val link = cleanAvatar(raw)
                    if (link.startsWith("https://")) return link
                }
            }
        }
        return null
    }

    private fun bodianLyrics(id: String): String? {
        if (!id.matches(Regex("[0-9]{1,20}"))) return null
        val query = "type=lyric&req=2&lrcx=0&rid=$id&songname=&artist=&corp=kuwo&fromchannel=bodian"
        val encoded = Base64.getEncoder().encodeToString(query.toByteArray())
        val req = Request.Builder().url("https://mlyric.kuwo.cn/mobi.s?f=bodian&q=${encode(encoded)}")
            .header("User-Agent", "Mozilla/5.0").build()
        val text = client.newCall(req).execute().use { if (it.isSuccessful) bodyText(it) else "" }
        val content = runCatching { JSONObject(text).optJSONObject("data")?.optString("content").orEmpty() }.getOrDefault("")
        if (content.isBlank()) return null
        return runCatching { String(Base64.getDecoder().decode(content.trim()), Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    // ───────────────────────── 酷我音乐 ─────────────────────────

    private val kuwoChartDefs = listOf("16" to "酷我热歌榜", "17" to "酷我新歌榜", "93" to "酷我飙升榜", "158" to "短视频热歌榜")

    private fun kuwoText(url: String): String {
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)").build()
        return client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw IOException("KUWO_HTTP_${response.code}")
            bodyText(response)
        }
    }

    private fun parseLooseKuwoJson(body: String): JSONObject? {
        val text = body.trim()
        if (text.isEmpty()) return null
        runCatching { return JSONObject(text) }.getOrNull()?.let { return it }
        return runCatching { JSONObject(text.replace('\'', '"')) }.getOrNull()
    }

    private fun kuwoSong(row: JSONObject): Song? {
        val rid = row.str("MUSICRID", "rid").removePrefix("MUSIC_").takeIf { it.matches(Regex("[0-9]{1,20}")) } ?: return null
        val title = pickKuwoTitle(row).takeIf { it.isNotBlank() } ?: return null
        val pay = row.optJSONObject("payInfo")
        val cover = listOf("web_albumpic_short", "album_pic", "albumpic", "albumpic_short", "pic")
            .firstNotNullOfOrNull { normalizeImage(row.optString(it)).takeIf(String::isNotBlank) }
            ?: "https://artistpicserver.kuwo.cn/pic.web?corp=kuwo&type=rid_pic&pictype=500&size=500&rid=$rid"
        val vip = if (pay != null) {
            pay.optInt("paytype", 0) > 0 || pay.optInt("listen_fragment", 0) > 0 || pay.optInt("cannotOnlinePlay", 0) > 0
        } else row.optInt("bitSwitch", 1) == 0
        val seconds = row.str("DURATION", "duration", "song_duration").toLongOrNull() ?: 0L
        return Song(
            id = rid.toLongOrNull() ?: return null, title = title,
            artist = row.str("ARTIST", "artist"), album = row.str("ALBUM", "album"),
            albumRemoteId = row.str("ALBUMID", "albumid", "albumId"),
            duration = if (seconds in 1..86400) seconds * 1000L else 0L,
            uri = "aura://kuwo/$rid", artwork = cover,
            cloud = true, provider = PROVIDER_KUWO, vip = vip,
        )
    }

    private fun kuwoChartPage(id: String, offset: Int, size: Int): CloudPage<Song> {
        if (kuwoChartDefs.none { it.first == id }) return CloudPage(emptyList(), offset, false)
        val url = "https://kbangserver.kuwo.cn/ksong.s?from=pc&fmt=json&pn=${offset / size}&rn=$size&type=bang&data=content&id=$id"
        val json = parseLooseKuwoJson(kuwoText(url)) ?: return CloudPage(emptyList(), offset, false)
        val rows = json.optJSONArray("musiclist") ?: json.optJSONArray("musicList") ?: return CloudPage(emptyList(), offset, false)
        val songs = (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val rid = row.optLong("rid", row.optLong("id")).takeIf { it > 0 } ?: return@mapNotNull null
            val title = pickKuwoTitle(row).ifBlank { return@mapNotNull null }
            val seconds = row.optLong("song_duration").takeIf { it > 0 } ?: row.optLong("duration")
            Song(
                id = rid, title = title, artist = row.optString("artist"), album = row.optString("album"),
                albumRemoteId = row.optString("albumid"),
                duration = seconds.coerceIn(0, 86400) * 1000L,
                uri = "aura://kuwo/$rid", provider = PROVIDER_KUWO, cloud = true,
                artwork = normalizeImage(row.str("albumpic", "pic")).ifBlank {
                    if (i == 0 && offset == 0) normalizeImage(json.optString("v9_pic2")) else ""
                }.ifBlank { "https://artistpicserver.kuwo.cn/pic.web?corp=kuwo&type=rid_pic&pictype=500&size=500&rid=$rid" },
                vip = row.optJSONObject("payInfo")?.optInt("listen_fragment") == 1 || row.optInt("pay") > 0 || row.optBoolean("isListenFee"),
            )
        }.distinctBy { it.key }
        val total = json.optInt("num", json.optInt("total", 0)).takeIf { it > 0 }
        val next = offset + size
        return CloudPage(songs, next, songs.isNotEmpty() && (total?.let { next < it } ?: (rows.length() >= size)), total)
    }

    private fun kuwoChartSection(id: String, title: String): ExtraHomeSongSection? {
        val page = runCatching { kuwoChartPage(id, 0, 30) }.getOrNull() ?: return null
        if (page.items.isEmpty()) return null
        return ExtraHomeSongSection("chart:$id", title, page.items)
    }

    private fun kuwoDecodeShelves(rows: JSONArray): List<CloudPlaylist> = (0 until rows.length()).mapNotNull { i ->
        val row = rows.optJSONObject(i) ?: return@mapNotNull null
        val pid = row.str("id").takeIf { it.matches(Regex("[0-9]{1,20}")) && it.any { c -> c != '0' } } ?: return@mapNotNull null
        val title = row.str("name").ifBlank { "酷我歌单" }
        CloudPlaylist(
            id = stableId("kuwo:$pid"), name = title,
            count = listOf("total", "songnum", "musicnum", "count").firstNotNullOfOrNull { key -> row.optInt(key, 0).takeIf { it > 0 } } ?: 0,
            artwork = normalizeImage(listOf("img500", "img", "img300", "pic").firstNotNullOfOrNull { k -> row.optString(k).takeIf { it.isNotBlank() } }.orEmpty()),
            provider = PROVIDER_KUWO, remoteId = "pl:$pid",
        )
    }.distinctBy { it.remoteId }

    private fun kuwoEditorialLists(): List<CloudPlaylist> = runCatching {
        val json = parseLooseKuwoJson(kuwoText("https://wapi.kuwo.cn/api/www/rcm/index/playlist?id=rec&pn=1&rn=18&httpsStatus=1")) ?: return emptyList()
        val rows = json.optJSONObject("data")?.optJSONArray("list") ?: return emptyList()
        kuwoDecodeShelves(rows)
    }.getOrDefault(emptyList())

    private fun kuwoHotShelves(): List<CloudPlaylist> = runCatching {
        val json = parseLooseKuwoJson(kuwoText("https://wapi.kuwo.cn/api/pc/classify/playlist/getRcmPlayList?pn=0&rn=18&order=hot")) ?: return emptyList()
        val rows = json.optJSONObject("data")?.optJSONArray("data") ?: return emptyList()
        kuwoDecodeShelves(rows)
    }.getOrDefault(emptyList())

    private fun kuwoCatalog(): List<CloudPlaylist> {
        val charts = kuwoChartDefs.map { (id, title) ->
            CloudPlaylist(stableId("chart:$id"), title, 30, "", provider = PROVIDER_KUWO, remoteId = "chart:$id")
        }
        return charts + kuwoEditorialLists() + kuwoHotShelves()
    }

    private fun kuwoHome(): ExtraHome {
        val songSections = kuwoChartDefs.take(3).mapNotNull { (id, title) -> kuwoChartSection(id, title) }
        val shelves = kuwoEditorialLists().ifEmpty { kuwoHotShelves() }
        val sections = buildList {
            if (shelves.isNotEmpty()) add(ExtraHomePlaylistSection("kuwo_editorial", "每日推荐歌单", shelves))
        }
        return ExtraHome(songSections, sections)
    }

    private fun kuwoSearch(query: String, offset: Int, size: Int): CloudPage<Song> {
        val page = offset / size
        val url = "https://www.kuwo.cn/search/searchMusicBykeyWord".toHttpUrlBuilder()
            .addQueryParameter("vipver", "1").addQueryParameter("client", "kt").addQueryParameter("ft", "music")
            .addQueryParameter("cluster", "0").addQueryParameter("strategy", "2012")
            .addQueryParameter("encoding", "utf8").addQueryParameter("rformat", "json")
            .addQueryParameter("mobi", "1").addQueryParameter("issubtitle", "1")
            .addQueryParameter("show_copyright_off", "1")
            .addQueryParameter("pn", page.toString()).addQueryParameter("rn", size.toString())
            .addQueryParameter("all", query.ifBlank { "热门" })
            .build().toString()
        val json = parseLooseKuwoJson(kuwoText(url)) ?: throw IOException("KUWO_FORMAT")
        val rows = json.optJSONArray("abslist") ?: return CloudPage(emptyList(), offset, false)
        val songs = (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::kuwoSong) }.distinctBy { it.key }
        val total = json.optString("TOTAL").toIntOrNull()?.takeIf { it >= 0 }
        val next = offset + size
        return CloudPage(songs, next, songs.isNotEmpty() && (total?.let { next < it } ?: (rows.length() >= size)), total)
    }

    private fun kuwoEditorialPage(id: String, offset: Int, size: Int): CloudPage<Song> {
        if (!id.matches(Regex("[0-9]{1,20}"))) return CloudPage(emptyList(), offset, false)
        val json = parseLooseKuwoJson(kuwoText("https://wapi.kuwo.cn/api/www/playlist/playListInfo?pid=$id&pn=${offset / size + 1}&rn=$size"))
            ?: return CloudPage(emptyList(), offset, false)
        val data = json.optJSONObject("data") ?: return CloudPage(emptyList(), offset, false)
        val rows = data.optJSONArray("musiclist") ?: data.optJSONArray("musicList") ?: return CloudPage(emptyList(), offset, false)
        val songs = (0 until rows.length()).mapNotNull { rows.optJSONObject(it)?.let(::kuwoSong) }.distinctBy { it.key }
        val total = data.optInt("total", data.optInt("songnum", 0)).takeIf { it > 0 }
        val next = offset + size
        return CloudPage(songs, next, songs.isNotEmpty() && (total?.let { next < it } ?: (rows.length() >= size)), total)
    }

    private fun kuwoProfileAndPlaylists(session: String): List<CloudPlaylist> {
        val uid = session.substringBefore(':')
        val sid = session.substringAfter(':', "")
        if (uid.isBlank() || sid.isBlank()) return emptyList()
        val url = "https://nplserver.kuwo.cn/pl.svc".toHttpUrlBuilder()
            .addQueryParameter("encode", "utf-8").addQueryParameter("plat", "pc")
            .addQueryParameter("corp", "kuwo").addQueryParameter("uid", uid)
            .addQueryParameter("sid", sid).addQueryParameter("devid", "0")
            .addQueryParameter("prod", "MUSIC_9.6.0.0_UG1")
            .addQueryParameter("ttime", System.currentTimeMillis().toString())
            .addQueryParameter("source", " ")
            .addQueryParameter("op", "pl3_getuserlists")
            .build().toString()
        val req = Request.Builder().url(url).header("User-Agent", "kwmusic/9.6.0.0").build()
        val body = client.newCall(req).execute().use { if (it.isSuccessful) bodyText(it) else "" }
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val rows = json.optJSONObject("data")?.optJSONArray("plist") ?: json.optJSONArray("plist") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val type = row.optString("type")
            val liked = type.equals("MYFAVORITE", true)
            val name = row.str("title", "name", "dissname", "specialname")
            if (name.isBlank() && !liked) return@mapNotNull null
            val id = row.str("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            CloudPlaylist(
                id = stableId("kuwo:own:$id"), name = name.ifBlank { "我喜欢" },
                count = row.optString("musicnum").toIntOrNull() ?: 0,
                artwork = normalizeImage(row.str("pic", "img", "cover", "web_albumpic_short")),
                specialType = if (liked) 5 else 0,
                provider = PROVIDER_KUWO, remoteId = "own:$id",
            )
        }.distinctBy { it.remoteId }
    }

    private fun kuwoAccountPlaylists(session: String): List<CloudPlaylist> = kuwoProfileAndPlaylists(session)

    private fun kuwoOwnPlaylistPage(id: String, offset: Int): CloudPage<Song> {
        val session = accountSession(PROVIDER_KUWO) ?: return CloudPage(emptyList(), offset, false)
        val uid = session.substringBefore(':')
        val sid = session.substringAfter(':', "")
        if (uid.isBlank() || sid.isBlank() || !id.matches(Regex("[0-9A-Za-z_-]{1,32}"))) return CloudPage(emptyList(), offset, false)
        val url = "https://nplserver.kuwo.cn/pl.svc".toHttpUrlBuilder()
            .addQueryParameter("encode", "utf-8").addQueryParameter("plat", "pc")
            .addQueryParameter("corp", "kuwo").addQueryParameter("uid", uid)
            .addQueryParameter("sid", sid).addQueryParameter("devid", "0")
            .addQueryParameter("prod", "MUSIC_9.6.0.0_UG1")
            .addQueryParameter("ttime", System.currentTimeMillis().toString())
            .addQueryParameter("source", " ")
            .addQueryParameter("op", "pl3_getlist").addQueryParameter("pid", id)
            .addQueryParameter("sig", "0").addQueryParameter("pn", "0")
            .build().toString()
        val req = Request.Builder().url(url).header("User-Agent", "kwmusic/9.6.0.0").build()
        val body = client.newCall(req).execute().use { if (it.isSuccessful) bodyText(it) else "" }
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return CloudPage(emptyList(), offset, false)
        val rows = json.optJSONObject("info")?.optJSONArray("musiclist")
            ?: json.optJSONObject("data")?.optJSONObject("info")?.optJSONArray("musiclist")
            ?: json.optJSONObject("data")?.optJSONArray("musiclist")
            ?: return CloudPage(emptyList(), offset, false)
        val all = (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val rid = row.str("id").removePrefix("MUSIC_").takeIf { it.matches(Regex("[0-9]{1,20}")) } ?: return@mapNotNull null
            val name = pickKuwoTitle(row).ifBlank { return@mapNotNull null }
            Song(
                id = rid.toLongOrNull() ?: return@mapNotNull null, title = name,
                artist = row.optString("artist"), album = row.optString("album"),
                duration = (row.optLong("song_duration").takeIf { it > 0 } ?: row.optLong("duration")).coerceIn(0, 86400) * 1000L,
                uri = "aura://kuwo/$rid",
                artwork = normalizeImage(row.str("albumpic", "pic", "album_pic", "web_albumpic_short")),
                cloud = true, provider = PROVIDER_KUWO, vip = row.optInt("pay", 0) > 0,
            )
        }.distinctBy { it.key }
        val slice = all.drop(offset.coerceAtLeast(0)).take(30)
        return CloudPage(slice, offset.coerceAtLeast(0) + slice.size, offset + slice.size < all.size, all.size)
    }

    private fun kuwoTrack(rid: String): Song? {
        if (!rid.matches(Regex("[0-9]{1,20}"))) return null
        val page = runCatching { kuwoSearch(rid, 0, 5) }.getOrNull() ?: return null
        return page.items.firstOrNull { it.id.toString() == rid } ?: page.items.firstOrNull()
    }

    private fun kuwoAudio(rid: String, level: String): String? {
        if (!rid.matches(Regex("[0-9]{1,20}"))) return null
        val br = when (level) {
            "flac" -> "flac"
            "320" -> "320kmp3"
            else -> "128kmp3"
        }
        val signed = runCatching {
            val url = "https://mobi.kuwo.cn/mobi.s".toHttpUrlBuilder()
                .addQueryParameter("f", "web")
                .addQueryParameter("source", "kwplayercar_ar_6.0.0.9_B_jiakong_vh.apk")
                .addQueryParameter("from", "PC").addQueryParameter("type", "convert_url_with_sign")
                .addQueryParameter("br", br).addQueryParameter("rid", rid)
                .addQueryParameter("user", UUID.randomUUID().toString())
                .build().toString()
            val json = JSONObject(kuwoText(url))
            json.optJSONObject("data")?.optString("url").orEmpty().trim()
        }.getOrDefault("")
        var candidate = signed
        if (candidate.isBlank()) {
            if (level != "128") return null
            candidate = runCatching {
                kuwoText("https://antiserver.kuwo.cn/anti.s?type=convert_url&rid=MUSIC_$rid&format=mp3&response=url").trim()
            }.getOrDefault("")
        }
        return cleanAvatar(candidate).takeIf { it.startsWith("https://") }
    }

    private fun kuwoLyrics(rid: String): String? {
        if (!rid.matches(Regex("[0-9]{1,20}"))) return null
        val req = Request.Builder().url("https://www.kuwo.cn/openapi/v1/www/lyric/getlyric?musicId=$rid&httpsStatus=1")
            .header("User-Agent", "Mozilla/5.0").header("Referer", "https://www.kuwo.cn/").build()
        val text = client.newCall(req).execute().use { if (it.isSuccessful) bodyText(it) else "" }
        val rows = runCatching { JSONObject(text).optJSONObject("data")?.optJSONArray("lrclist") }.getOrNull() ?: return null
        val lines = ArrayList<Triple<Long, Long, String>>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val time = row.optDouble("time", -1.0)
            val textLine = row.optString("lineLyric").trim()
            if (time >= 0.0 && time.isFinite() && textLine.isNotBlank()) {
                val start = (time * 1000.0).toLong()
                lines.add(Triple(start, start + 1L, textLine))
            }
        }
        return if (lines.isEmpty()) null else extraLrcFromLines(lines)
    }

    // ───────────────────────── 扫码登录 ─────────────────────────

    fun startLogin(provider: String): ExtraQr = when (provider) {
        PROVIDER_SODA -> sodaQrCreate()
        PROVIDER_BODIAN -> bodianQrCreate()
        PROVIDER_KUWO -> kuwoQrCreate()
        else -> throw IOException("UNSUPPORTED_PROVIDER")
    }

    fun pollLogin(provider: String, qr: ExtraQr): ExtraLoginPoll = runCatching {
        when (provider) {
            PROVIDER_SODA -> sodaQrPoll(qr)
            PROVIDER_BODIAN -> bodianQrPoll(qr)
            PROVIDER_KUWO -> kuwoQrPoll(qr)
            else -> ExtraLoginPoll.Failed("不支持的音源")
        }
    }.getOrElse { ExtraLoginPoll.Failed(it.message ?: "网络异常，请稍后重试") }

    private fun sodaRegisterDevice(): SodaDevice {
        val common = listOf("aid" to "386088", "channel" to "official", "os" to "Windows",
            "os_version" to "Windows 10: 10.0", "device_platform" to "PC", "app_version" to "3.7.0")
            .joinToString("&") { "${it.first}=${encode(it.second)}" }
        val header = JSONObject()
            .put("aid", 386088).put("channel", "official").put("os", "Windows")
            .put("os_version", "Windows 10: 10.0").put("device_platform", "PC").put("app_version", "3.7.0")
            .put("device_id", "").put("install_id", "").put("sdk_version", "1.0").put("sdk_version_code", 1)
            .put("mc", "00:00:00:00:00:00").put("package", "com.soda.music").put("language", "zh-CN")
            .put("device_model", "no detected").put("time_zone", "Asia/Shanghai").put("tz_name", "Asia/Shanghai")
            .put("tz_offset", 0).put("resolution", "no detected").put("app_region", "cn").put("app_language", "zh-CN")
            .put("display_name", "汽水音乐").put("pc_uuid", UUID.randomUUID().toString()).put("pc_serial", "")
        val body = JSONObject().put("header", header).put("gen_time", System.currentTimeMillis()).put("magic_tag", "ss_app_log")
        val req = Request.Builder().url("https://api.qishui.com/service/2/desktop/device_register/?$common")
            .header("User-Agent", "LunaPC/3.7.0(official)").header("Content-Type", "application/json")
            .post(body.toString().toRequestBody(jsonMedia)).build()
        client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw IOException("SODA_DEVICE_HTTP_${response.code}")
            val json = JSONObject(bodyText(response))
            val did = json.optString("device_id_str").ifBlank { json.optString("device_id") }
            val iid = json.optString("install_id_str").ifBlank { json.optString("install_id") }
            if (did.isBlank() || iid.isBlank()) throw IOException("SODA_DEVICE_EMPTY")
            val cookie = response.headers.values("Set-Cookie").mapNotNull { raw ->
                val pair = raw.substringBefore(';').trim()
                val name = pair.substringBefore('=', "").trim()
                val value = pair.substringAfter('=', "").trim()
                if (name.isBlank() || value.isBlank() || value == "null" || name.startsWith("reg-store")) null else "$name=$value"
            }.joinToString("; ")
            return SodaDevice(did, iid, cookie)
        }
    }

    private fun sodaQrCreate(): ExtraQr {
        val saved = prefs()
        val device = prefs().getString("extra.soda.did", "").orEmpty().let { did ->
            val iid = saved.getString("extra.soda.iid", "").orEmpty()
            if (did.matches(Regex("[0-9]{10,24}")) && iid.matches(Regex("[0-9]{10,24}"))) {
                SodaDevice(did, iid, saved.getString("extra.soda.cookie", "").orEmpty())
            } else sodaRegisterDevice().also(::saveSodaDevice)
        }
        val query = listOf(
            "aid" to "386088", "passport_jssdk_version" to "2.4.13", "passport_jssdk_type" to "normal",
            "is_from_ttaccountsdk" to "1", "account_sdk_source" to "web", "language" to "zh",
            "device_platform" to "PC", "version_code" to "3.7.0", "is_new_login" to "1",
            "is_from_iesaccountsaas" to "1", "device_id" to device.deviceId, "did" to device.deviceId,
            "install_id" to device.installId, "iid" to device.installId,
            "next" to "https://api.qishui.com", "need_logo" to "false", "need_short_url" to "false", "is_new_login" to "1",
        ).joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        val builder = Request.Builder().url("https://api.qishui.com/passport/web/get_qrcode/?$query")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Accept", "application/json, text/plain, */*").get()
        if (device.cookie.isNotBlank()) builder.header("Cookie", device.cookie)
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("SODA_QR_${response.code}")
            val root = JSONObject(bodyText(response))
            val data = root.optJSONObject("data") ?: root
            val token = data.optString("token").ifBlank { root.optString("token") }
            val indexUrl = data.optString("qrcode_index_url")
            if (token.isBlank() || indexUrl.isBlank()) throw IOException("汽水未返回完整二维码")
            val scanToken = runCatching { indexUrl.toHttpUrl().queryParameter("token") }.getOrNull().orEmpty().ifBlank { token }
            val cookie = mergeCookies(device.cookie, response.headers.values("Set-Cookie").mapNotNull { raw ->
                val pair = raw.substringBefore(';').trim()
                val name = pair.substringBefore('=', "").trim(); val value = pair.substringAfter('=', "").trim()
                if (name.isBlank() || value.isBlank() || value == "null" || name.startsWith("reg-store")) null else "$name=$value"
            })
            val deviceJson = JSONObject().put("did", device.deviceId).put("iid", device.installId).put("cookie", cookie)
            val scanUrl = "https://bff-pc.qishui.com/light/invoke/scan_login?token=${encode(scanToken).replace("+", "%20")}&os=Windows&computer_name=Android"
            return ExtraQr(PROVIDER_SODA, token, url = scanUrl, extra = deviceJson.toString())
        }
    }

    private fun mergeCookies(existing: String, additions: List<String>): String {
        val map = LinkedHashMap<String, String>()
        existing.split(';').map { it.trim() }.filter { '=' in it }.forEach { map[it.substringBefore('=')] = it.substringAfter('=') }
        additions.forEach { pair -> if ('=' in pair) map[pair.substringBefore('=')] = pair.substringAfter('=') }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun cookiePairs(setCookies: List<String>): List<String> = setCookies.mapNotNull { raw ->
        val pair = raw.substringBefore(';').trim()
        val name = pair.substringBefore('=', "").trim(); val value = pair.substringAfter('=', "").trim()
        if (name.isBlank() || value.isBlank() || value == "null" || name.startsWith("reg-store")) null else "$name=$value"
    }

    private fun hasSodaSession(cookie: String): Boolean = cookie.split(';').map { it.trim() }.any { pair ->
        val name = pair.substringBefore('=').trim().lowercase()
        val value = pair.substringAfter('=', "").trim()
        name in setOf("sessionid", "sessionid_ss", "sid_guard", "sid_tt") && value.isNotBlank() && value != "null"
    }

    private fun sodaQrPoll(qr: ExtraQr): ExtraLoginPoll {
        val deviceJson = runCatching { JSONObject(qr.extra) }.getOrNull() ?: return ExtraLoginPoll.Failed("二维码信息无效")
        val did = deviceJson.optString("did"); val iid = deviceJson.optString("iid")
        val cookie = deviceJson.optString("cookie")
        val device = SodaDevice(did, iid, cookie)
        val query = listOf(
            "aid" to "386088", "passport_jssdk_version" to "2.4.13", "passport_jssdk_type" to "normal",
            "is_from_ttaccountsdk" to "1", "account_sdk_source" to "web", "language" to "zh",
            "device_platform" to "PC", "version_code" to "3.7.0", "is_new_login" to "1",
            "is_from_iesaccountsaas" to "1", "device_id" to did, "did" to did,
            "install_id" to iid, "iid" to iid,
        ).joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        val fields = listOf("next" to "https://api.qishui.com", "need_logo" to "false", "need_short_url" to "false",
            "is_new_login" to "1", "token" to qr.token, "is_frontier" to "true")
        val form = fields.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        val csrf = cookie.split(';').map { it.trim() }.firstOrNull { it.startsWith("passport_csrf_token=") }?.substringAfter('=').orEmpty()
            .ifBlank { cookie.split(';').map { it.trim() }.firstOrNull { it.startsWith("passport_csrf_token_default=") }?.substringAfter('=').orEmpty() }
        val req = Request.Builder().url("https://api.qishui.com/passport/web/check_qrconnect/?$query")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36")
            .header("Accept", "application/json")
            .header("x-tt-passport-csrf-token", csrf)
            .header("Cookie", cookie)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
            .build()
        noRedirectClient.newCall(req).execute().use { response ->
            val text = bodyText(response)
            if (!response.isSuccessful) return ExtraLoginPoll.Waiting
            val root = runCatching { JSONObject(text) }.getOrNull() ?: return ExtraLoginPoll.Failed("扫码状态响应无效")
            val data = root.optJSONObject("data") ?: root
            val status = data.optString("status").lowercase()
            val redirect = data.optString("redirect_url").ifBlank { data.optString("redirectUrl") }
                .ifBlank { root.optString("redirect_url") }
            var session = mergeCookies(cookie, cookiePairs(response.headers.values("Set-Cookie")))
            when (status) {
                "scanned", "2" -> return ExtraLoginPoll.Scanned
                "expired", "expire", "timeout" -> return ExtraLoginPoll.Expired
            }
            val confirmed = status in setOf("confirmed", "success", "3", "logged_in") || redirect.isNotBlank() || hasSodaSession(session)
            if (!confirmed) return ExtraLoginPoll.Waiting
            var next: okhttp3.HttpUrl? = if (redirect.isNotBlank()) runCatching {
                "https://api.qishui.com/".toHttpUrl().resolve(redirect)
            }.getOrNull() else null
            var hop = 0
            while (!hasSodaSession(session) && next != null && hop < 5) {
                hop++
                val target = next
                val host = target.host.lowercase()
                if (!(host == "qishui.com" || host.endsWith(".qishui.com") || host == "douyin.com" || host.endsWith(".douyin.com"))) break
                val builder = Request.Builder().url(target).header("Accept", "application/json")
                    .header("User-Agent", "LunaPC/3.0.0(290101097)").get()
                if (target.host.equals("api.qishui.com", true)) builder.header("Cookie", session)
                val res = runCatching { noRedirectClient.newCall(builder.build()).execute() }.getOrNull() ?: break
                res.use {
                    val loc = it.header("Location").orEmpty()
                    session = mergeCookies(session, cookiePairs(it.headers.values("Set-Cookie")))
                    next = if (loc.isBlank()) null else runCatching { target.resolve(loc) }.getOrNull()
                }
            }
            if (!hasSodaSession(session)) return ExtraLoginPoll.Failed("已确认但未取得会话，请重试")
            saveSodaSession(session)
            val account = sodaProfile(session, device)
            return ExtraLoginPoll.Confirmed(account)
        }
    }

    private fun saveSodaSession(cookie: String) {
        val p = prefs()
        p.edit().putString("extra.soda.cookie", cookie).apply()
    }

    private fun sodaProfile(cookie: String, device: SodaDevice): ExtraAccount {
        val root = runCatching { sodaPcRequest("/luna/pc/me", cookie, device) }.getOrNull()
        val data = root?.let { sodaRoot(it) }
        val user = data?.optJSONObject("user") ?: data?.optJSONObject("user_info") ?: data
        val uid = user?.str("id", "user_id", "uid").orEmpty().ifBlank { md5Upper(cookie).take(16) }
        val nickname = user?.str("nickname", "name", "user_name").orEmpty().ifBlank { "汽水用户" }
        val avatar = sodaCover(user?.optJSONObject("avatar_url"))
            .ifBlank { sodaCover(user?.optJSONObject("medium_avatar_url")) }
            .ifBlank { cleanAvatar(user?.optString("avatar").orEmpty()) }
        return ExtraAccount(PROVIDER_SODA, uid, nickname, avatar, cookie)
    }

    private fun sodaAccountPlaylists(cookie: String): List<CloudPlaylist> {
        if (cookie.isBlank()) return emptyList()
        val out = ArrayList<CloudPlaylist>()
        runCatching {
            val root = sodaPcRequest(
                "/luna/pc/me/collection/mixed", cookie, sodaDevice(),
                extraQuery = listOf("cursor" to "0", "count" to "50", "item_types" to "album", "item_types" to "playlist"),
            )
            val rows = sodaRoot(root).optJSONArray("mixed_collections") ?: return@runCatching
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val playlist = row.optJSONObject("playlist")
                val album = row.optJSONObject("album")
                val item = playlist ?: album ?: continue
                val id = item.str("id").takeIf { it.matches(Regex("[0-9]{10,22}")) } ?: continue
                val type = if (playlist != null) "pl" else "album"
                out.add(CloudPlaylist(
                    id = stableId("soda:$type:$id"), name = item.str("title", "name").ifBlank { "汽水收藏" },
                    count = listOf("count_tracks", "count", "track_count").firstNotNullOfOrNull { item.optInt(it, 0).takeIf { n -> n > 0 } } ?: 0,
                    artwork = sodaCover(item.optJSONObject("url_cover")),
                    provider = PROVIDER_SODA, remoteId = "$type:$id",
                ))
            }
        }
        return out.distinctBy { it.remoteId }
    }

    private fun bodianQrCreate(): ExtraQr {
        val data = bodianCall("ucenter/login/qrCode")
        val id = data.optString("qrCode")
        if (id.isBlank()) throw IOException("波点未签发扫码标识，请稍后重试")
        return ExtraQr(PROVIDER_BODIAN, id, url = "https://bodian-oia.kuwo.cn/bodian/download.html?pageName=login_pc&pt=3&id=$id")
    }

    private fun bodianQrPoll(qr: ExtraQr): ExtraLoginPoll {
        val json = bodianCall("ucenter/login/qrCodeStatus", listOf("qrCode" to qr.token))
        return when (json.optInt("status", -1)) {
            1 -> ExtraLoginPoll.Waiting
            2 -> ExtraLoginPoll.Expired
            3 -> {
                val data = bodianPost("ucenter/users/login", JSONObject().put("authType", 10).put("qrCode", qr.token))
                val token = data.optString("token")
                val uid = data.optString("id")
                if (token.isBlank() || uid.isBlank()) return ExtraLoginPoll.Failed("授权信息不完整")
                val user = data.optJSONObject("userInfo") ?: JSONObject()
                val avatar = listOf("avatar", "avatarUrl", "headImg", "headimg", "pic", "image", "photo")
                    .firstNotNullOfOrNull { key -> user.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let(::normalizeImage)?.takeIf(String::isNotBlank) }
                    .orEmpty()
                val nickname = listOf("nickname", "nickName", "name", "userName")
                    .firstNotNullOfOrNull { key -> user.optString(key).takeIf { it.isNotBlank() && it != "null" } }.orEmpty()
                ExtraLoginPoll.Confirmed(ExtraAccount(PROVIDER_BODIAN, uid, nickname.ifBlank { "波点用户" }, avatar, "$uid:$token"))
            }
            else -> if (json.has("status")) ExtraLoginPoll.Waiting else ExtraLoginPoll.Failed("扫码状态响应无效")
        }
    }

    private fun kuwoDevId(): String {
        val p = prefs()
        p.getString("extra.kuwo.devid", "")?.takeIf { it.length == 16 }?.let { return it }
        val id = UUID.randomUUID().toString().replace("-", "").take(16)
        p.edit().putString("extra.kuwo.devid", id).apply()
        return id
    }

    private fun kuwoQrCreate(): ExtraQr {
        val url = "https://i.kuwo.cn/qrlogin/token".toHttpUrlBuilder()
            .addQueryParameter("devId", kuwoDevId()).addQueryParameter("devName", "PC")
            .addQueryParameter("src", "mbox").addQueryParameter("from", "pc")
            .addQueryParameter("devType", "pc").addQueryParameter("version", "1.0.0")
            .build().toString()
        val json = runCatching { JSONObject(kuwoText(url)) }.getOrElse { throw IOException("KUWO_QR_FORMAT") }
        val token = json.optString("token")
        if (json.optInt("ret", -1) != 0 || token.isBlank()) throw IOException("酷我未签发扫码标识，请稍后重试")
        val req = Request.Builder().url("https://i.kuwo.cn/qrlogin/qrcode/unionPC/$token").build()
        val bytes = client.newCall(req).execute().use { response ->
            if (!response.isSuccessful) throw IOException("KUWO_QR_${response.code}")
            response.body?.bytes() ?: ByteArray(0)
        }
        if (bytes.isEmpty() || bytes.size > 2_000_000) throw IOException("KUWO_QR_SIZE")
        return ExtraQr(PROVIDER_KUWO, token, imageBase64 = Base64.getEncoder().encodeToString(bytes))
    }

    private fun kuwoQrPoll(qr: ExtraQr): ExtraLoginPoll {
        val raw = kuwoText("https://i.kuwo.cn/qrlogin/check/${qr.token}")
        val json = runCatching { JSONObject(raw) }.getOrElse { return ExtraLoginPoll.Failed("扫码状态响应无效") }
        val uid = json.optString("uid")
        val sid = json.optString("sid")
        if (uid.isNotBlank() && sid.isNotBlank()) {
            val nickname = listOf("nickname", "nickName", "name", "userName")
                .firstNotNullOfOrNull { key -> json.optString(key).takeIf { it.isNotBlank() && it != "null" } }.orEmpty()
            val avatar = listOf("avatar", "avatarUrl", "headimg", "headImg", "pic", "logo")
                .firstNotNullOfOrNull { key -> json.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let(::normalizeImage)?.takeIf(String::isNotBlank) }.orEmpty()
            return ExtraLoginPoll.Confirmed(ExtraAccount(PROVIDER_KUWO, uid, nickname.ifBlank { "酷我用户" }, avatar, "$uid:$sid"))
        }
        return when (json.optInt("ret", -1)) {
            1002 -> ExtraLoginPoll.Scanned
            1003, 1004 -> ExtraLoginPoll.Expired
            else -> ExtraLoginPoll.Waiting
        }
    }
}