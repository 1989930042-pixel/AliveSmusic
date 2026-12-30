package btm.m.auraplayer.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import java.io.File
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
import java.security.SecureRandom
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

internal const val PROVIDER_SODA = "soda"
internal const val PROVIDER_BODIAN = "bodian"
internal const val PROVIDER_KUWO = "kuwo"
/** 汽水 passport 网页接口使用的官方 PC 客户端 UA（对齐 myMusic 最新纯 HTTP 登录通道）。 */
internal const val SODA_PASSPORT_USER_AGENT = "LunaPC/3.0.0(290101097)"
/** 汽水 PC 端取流 / 加密音频下载使用的客户端 UA（与 Luna PC 业务接口保持一致）。 */
internal const val SODA_PLAYER_USER_AGENT = "LunaPC/3.7.0(452316191)"
internal val EXTRA_MUSIC_PROVIDERS = listOf(PROVIDER_SODA, PROVIDER_BODIAN, PROVIDER_KUWO)

internal fun isExtraMusicProvider(provider: String?): Boolean = provider in EXTRA_MUSIC_PROVIDERS

data class ExtraAccount(
    val provider: String,
    val uid: String,
    val nickname: String,
    val avatar: String,
    val session: String,
    val likedId: String = "",
    /** 账号会员档位文案，如 VIP / SVIP；空串表示未识别或无会员。 */
    val vipLabel: String = "",
    /** 会员到期时间（毫秒），0 表示未知/无。 */
    val vipExpireAt: Long = 0L,
)

data class ExtraHomeSongSection(val id: String, val title: String, val songs: List<Song>)
data class ExtraHomePlaylistSection(val id: String, val title: String, val items: List<CloudPlaylist>)
data class ExtraHome(
    val songs: List<ExtraHomeSongSection> = emptyList(),
    val playlists: List<ExtraHomePlaylistSection> = emptyList(),
)

/** 扩展音源首页在「首页排序 / 逐卡片 CoverFlow / 隐藏」里使用的一个分区。 */
data class ExtraHomeSectionRef(
    val layoutId: String,
    val title: String,
    val songSection: ExtraHomeSongSection? = null,
    val playlistSection: ExtraHomePlaylistSection? = null,
) {
    val itemCount: Int get() = songSection?.songs?.size ?: playlistSection?.items?.size ?: 0
}

internal fun ExtraHome.sectionRefs(): List<ExtraHomeSectionRef> =
    songs.map { ExtraHomeSectionRef("song:${it.id}", it.title.ifBlank { "推荐歌曲" }, songSection = it) } +
        playlists.map { ExtraHomeSectionRef("playlist:${it.id}", it.title.ifBlank { "推荐歌单" }, playlistSection = it) }

internal fun ExtraHome.layoutIdOrder(): List<String> = sectionRefs().map { it.layoutId }

internal fun ExtraHome.sectionTitleFor(layoutId: String): String =
    sectionRefs().firstOrNull { it.layoutId == layoutId }?.title.orEmpty()

/** 按用户保存的顺序和隐藏集合排列首页分区；隐藏项不返回，未记录的动态分区按接口原顺序追加。 */
internal fun ExtraHome.applyLayout(layout: HomeSectionLayoutConfig, target: HomeSectionTarget): List<ExtraHomeSectionRef> {
    val refs = sectionRefs()
    val available = refs.map { it.layoutId }
    val normalized = layout.normalized(target, available)
    val order = normalized.order + available.filter { it !in normalized.order }
    val byId = refs.associateBy { it.layoutId }
    return order.mapNotNull { id -> byId[id] }.filter { it.layoutId !in normalized.hidden }
}

data class ExtraQr(
    val provider: String,
    val token: String,
    val imageBase64: String = "",
    val url: String = "",
    val extra: String = "",
    /** 服务端返回的扫码提示文案，例如「请使用「抖音 APP」扫码验证」。 */
    val hint: String = "",
)

sealed interface ExtraLoginPoll {
    data object Waiting : ExtraLoginPoll
    data object Scanned : ExtraLoginPoll
    data object Expired : ExtraLoginPoll
    data class Confirmed(val account: ExtraAccount) : ExtraLoginPoll
    /** 手机已确认，正在同步登录 Cookie / 校验账号资料。 */
    data object Confirming : ExtraLoginPoll
    data class Failed(val message: String) : ExtraLoginPoll
    /** 服务端要求二次验证（如汽水 2046），需要用户按文案完成验证后重新取码。 */
    data class Verification(val message: String, val url: String = "") : ExtraLoginPoll
    /** 触发临时限流（如汽水 7 号），应冷却后继续轮询。 */
    data class RateLimited(val message: String, val retryAfterSeconds: Int = 10) : ExtraLoginPoll
}

/** 汽水音乐「VIP天天送」任务中心状态（全部来自服务端）。 */
data class SodaWelfareInfo(
    val statusCode: Int = -1,
    val statusMsg: String = "",
    val entranceAuthorized: Boolean = true,
    val activityActive: Boolean = false,
    val activityStartDate: String = "",
    val activityEndDate: String = "",
    val appliedCount: Int = 0,
    val latestApplyDate: String = "",
    val todayClaimed: Boolean = false,
    val pendingDays: Int = 0,
    val rulesTitle: String = "",
    val rules: String = "",
    val taskMinutes: List<Int> = emptyList(),
    val tasksFinished: Int = 0,
    val vipActive: Boolean = false,
    val vipType: String = "",
    val vipExpireAt: Long = 0L,
) {
    val notLoggedIn: Boolean get() = statusCode == 1000003
    val ok: Boolean get() = statusCode == 0
    val claimable: Boolean get() = ok && entranceAuthorized && activityActive && !todayClaimed
    val activityPeriod: String
        get() = when {
            activityStartDate.isNotBlank() && activityEndDate.isNotBlank() -> "$activityStartDate ~ $activityEndDate"
            activityActive -> "活动进行中"
            else -> ""
        }
    val vipLabel: String
        get() = when {
            !vipActive -> "无 VIP"
            vipType.equals("free_vip", true) -> "免费 VIP"
            vipType.equals("svip", true) -> "SVIP"
            vipType.isNotBlank() -> vipType.uppercase()
            else -> "VIP"
        }
}

data class SodaApplyFreeVipResult(
    val success: Boolean,
    val message: String,
    val applyStatus: Int? = null,
)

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
internal data class SodaPlayCandidate(
    val url: String,
    val backupUrl: String = "",
    val quality: String = "",
    val bitrate: Long = 0L,
    val size: Long = 0L,
    val playAuth: String = "",
)

internal fun sodaQualityRank(quality: String, bitrate: Long): Int {
    val q = quality.lowercase()
    if (q.contains("lossless") || q.contains("flac") || q.contains("hi_res") ||
        q.contains("hires") || q == "hi-res") return 100
    if (q.contains("spatial") || q.contains("highest") || q.contains("atmos")) return 90
    if (q.contains("higher") || q.contains("exhigh") || q.contains("320")) return 80
    if (q.contains("medium") || q.contains("standard") || q.contains("128")) return 40
    if (bitrate >= 900_000L) return 100
    if (bitrate >= 300_000L) return 90
    if (bitrate >= 200_000L) return 80
    if (bitrate >= 100_000L) return 40
    return 20
}

private fun sodaFirstString(vararg values: String?): String =
    values.firstOrNull { !it.isNullOrBlank() }.orEmpty()

internal fun sodaPlayCandidatesFromRoot(root: JSONObject?): List<SodaPlayCandidate> {
    if (root == null) return emptyList()
    val arrays = listOfNotNull(
        root.optJSONArray("video_list"),
        root.optJSONArray("VideoList"),
        root.optJSONArray("play_info_list"),
        root.optJSONArray("PlayInfoList"),
        root.optJSONObject("data")?.optJSONArray("video_list"),
        root.optJSONObject("data")?.optJSONArray("play_info_list"),
        root.optJSONObject("data")?.optJSONArray("PlayInfoList"),
        root.optJSONObject("Result")?.optJSONObject("Data")?.optJSONArray("PlayInfoList"),
        root.optJSONObject("result")?.optJSONObject("data")?.optJSONArray("play_info_list"),
    )
    val list = arrays.firstOrNull { it.length() > 0 } ?: return emptyList()
    val out = ArrayList<SodaPlayCandidate>(list.length())
    for (i in 0 until list.length()) {
        val item = list.optJSONObject(i) ?: continue
        val meta = item.optJSONObject("video_meta") ?: item.optJSONObject("VideoMeta") ?: JSONObject()
        val enc = item.optJSONObject("encrypt_info") ?: item.optJSONObject("EncryptInfo") ?: JSONObject()
        val main = sodaFirstString(
            item.optString("MainPlayUrl"),
            item.optString("main_play_url"),
            item.optString("main_url"),
            item.optString("MainUrl"),
            item.optString("BackupPlayUrl"),
            item.optString("backup_play_url"),
            item.optString("backup_url"),
        )
        if (main.isBlank()) continue
        val backup = sodaFirstString(
            item.optString("BackupPlayUrl"),
            item.optString("backup_play_url"),
            item.optString("backup_url"),
        )
        val quality = sodaFirstString(
            meta.optString("quality"),
            item.optString("Quality"),
            item.optString("quality"),
        )
        val bitrate = meta.optLong("bitrate").takeIf { it > 0L }
            ?: meta.optLong("real_bitrate").takeIf { it > 0L }
            ?: item.optLong("Bitrate").takeIf { it > 0L }
            ?: item.optLong("bitrate")
        val size = meta.optLong("size").takeIf { it > 0L }
            ?: item.optLong("Size").takeIf { it > 0L }
            ?: item.optLong("size")
        val playAuth = sodaFirstString(
            enc.optString("spade_a"),
            item.optString("PlayAuth"),
            item.optString("play_auth"),
            item.optString("PlayAuthToken"),
            item.optString("spade_a"),
        )
        out.add(SodaPlayCandidate(main, backup, quality, bitrate, size, playAuth))
    }
    return out
}

internal fun sodaPlayCandidatesFromVideoModel(videoModel: Any?): List<SodaPlayCandidate> = when (videoModel) {
    is JSONObject -> sodaPlayCandidatesFromRoot(videoModel)
    is String -> if (videoModel.isBlank()) emptyList() else runCatching {
        sodaPlayCandidatesFromRoot(JSONObject(videoModel))
    }.getOrDefault(emptyList())
    else -> emptyList()
}

internal fun sodaTrackPlayerJson(payload: JSONObject?): JSONObject? {
    payload ?: return null
    return payload.optJSONObject("track_player")
        ?: payload.optJSONObject("trackPlayer")
        ?: payload.optJSONObject("data")?.optJSONObject("track_player")
        ?: payload.optJSONObject("data")?.optJSONObject("trackPlayer")
}

internal fun sodaOrderPlayCandidates(candidates: List<SodaPlayCandidate>, level: String): List<SodaPlayCandidate> {
    if (candidates.isEmpty()) return emptyList()
    val sorted = candidates.sortedWith(
        compareByDescending<SodaPlayCandidate> { sodaQualityRank(it.quality, it.bitrate) }
            .thenByDescending { it.size },
    )
    val wanted = when (level) {
        "flac", "lossless", "hires", "master" -> 100
        "320", "higher", "exhigh" -> 80
        else -> 40
    }
    val selected = if (wanted >= 100) sorted.first() else {
        sorted.firstOrNull { sodaQualityRank(it.quality, it.bitrate) <= wanted } ?: sorted.last()
    }
    return listOf(selected) + sorted.filterNot { it === selected }
}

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
    private val sodaAudioClient: OkHttpClient by lazy {
        CloudHttpClient.api.newBuilder()
            .callTimeout(60, TimeUnit.SECONDS)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            // CloudHttpClient.api 默认关闭重定向；播放信息/音频 CDN 会 302，必须跟随。
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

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

    internal fun context(): Context = boundContext ?: appContext ?: throw IllegalStateException("ExtraMusicApi not bound")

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
            PROVIDER_SODA -> sodaAudio(id, normalized)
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

    private val sodaRandom = SecureRandom()

    private fun validSodaDeviceId(value: String): Boolean = value.matches(Regex("[1-9][0-9]{9,23}"))

    private fun newSodaDeviceId(length: Int): String = buildString {
        append(('1'.code + sodaRandom.nextInt(8)).toChar())
        repeat(length - 1) { append(('0'.code + sodaRandom.nextInt(10)).toChar()) }
    }

    /** 护照设备身份跨登录持久化；没有或损坏时才生成新的 16/15 位数字身份。 */
    private fun ensureSodaDeviceIdentity(): Pair<String, String> {
        val p = prefs()
        var did = p.getString("extra.soda.did", "").orEmpty().trim()
        var iid = p.getString("extra.soda.iid", "").orEmpty().trim()
        if (!validSodaDeviceId(did) || !validSodaDeviceId(iid)) {
            did = newSodaDeviceId(16)
            iid = newSodaDeviceId(15)
            p.edit().putString("extra.soda.did", did).putString("extra.soda.iid", iid)
                .putString("extra.soda.cookie", "").apply()
        }
        return did to iid
    }

    private fun sodaDevice(): SodaDevice {
        val p = prefs()
        val (did, iid) = ensureSodaDeviceIdentity()
        return SodaDevice(did, iid, p.getString("extra.soda.cookie", "").orEmpty())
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

    private fun sodaAudio(id: String, level: String = "128"): String? {
        if (!id.matches(Regex("[0-9]{8,24}"))) return null
        val device = sodaDevice()
        val cookie = accountSession(PROVIDER_SODA).orEmpty().ifBlank { device.cookie }.trim()
        if (cookie.isNotBlank()) {
            // 已登录（含 VIP）优先走 PC 端 track_v2：返回完整曲流（可能带 spade_a 加密），
            // 不再依赖分享页的 60 秒试听/encrypt 拒绝逻辑。
            val fromPc = runCatching { sodaPcTrackAudio(id, level, cookie, device) }
                .onFailure { Log.w("AuraSoda", "PC track_v2 audio failed: ${it.message}") }
                .getOrNull()
            if (!fromPc.isNullOrBlank()) return fromPc
        }
        // 未登录或 PC 取流失败：回退分享页可解码的免费/试听流。
        val info = sodaTrackInfo(id) ?: return null
        return sodaAudioUrlFromInfo(info, ::cleanAvatar)
    }

    private fun sodaNormalizeMediaUrl(raw: String): String {
        val value = raw.trim()
        return when {
            value.startsWith("//") -> "https:$value"
            value.startsWith("http://") -> "https://" + value.removePrefix("http://")
            value.startsWith("/") -> "https://api.qishui.com$value"
            else -> value
        }
    }

    private fun sodaPcGetJson(url: String, cookie: String): JSONObject? {
        val normalized = sodaNormalizeMediaUrl(url)
        if (!normalized.startsWith("https://")) return null
        val builder = Request.Builder().url(normalized)
            .header("Accept", "application/json")
            .header("User-Agent", SODA_PLAYER_USER_AGENT)
        if (cookie.isNotBlank()) builder.header("Cookie", cookie)
        sodaAudioClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val text = bodyText(response)
            if (text.isBlank()) return null
            return runCatching { JSONObject(text) }.getOrNull()
        }
    }

    private fun sodaPcTrackAudio(id: String, level: String, cookie: String, device: SodaDevice): String? {
        val body = JSONObject()
            .put("media_type", "track")
            .put("queue_type", "search_one_track")
            .put("scene_name", "search")
            .put("track_id", id)
        val payload = sodaPcRequest("/luna/pc/track_v2", cookie, device, body = body)
        val player = sodaTrackPlayerJson(payload)
        var candidates = sodaPlayCandidatesFromVideoModel(player?.opt("video_model") ?: player?.opt("videoModel"))
        if (candidates.isEmpty()) {
            val infoUrl = player?.optString("url_player_info").orEmpty().ifBlank {
                player?.optString("urlPlayerInfo").orEmpty()
            }.ifBlank {
                payload.optJSONObject("data")?.optJSONObject("track_player")?.optString("url_player_info").orEmpty()
            }
            if (infoUrl.isNotBlank()) {
                val playerInfo = runCatching { sodaPcGetJson(infoUrl, cookie) }.getOrNull()
                candidates = sodaPlayCandidatesFromRoot(playerInfo)
            }
        }
        if (candidates.isEmpty()) return null
        for (candidate in sodaOrderPlayCandidates(candidates, level).take(3)) {
            val resolved = runCatching { sodaResolveCandidate(id, candidate, cookie) }
                .onFailure { Log.w("AuraSoda", "resolve candidate failed: ${it.message}") }
                .getOrNull()
            if (!resolved.isNullOrBlank()) return resolved
        }
        return null
    }

    private fun sodaResolveCandidate(id: String, candidate: SodaPlayCandidate, cookie: String): String? {
        val direct = sodaNormalizeMediaUrl(candidate.url.ifBlank { candidate.backupUrl })
        if (candidate.playAuth.isBlank()) {
            return direct.takeIf { it.startsWith("https://") || it.startsWith("http://") }
        }
        val cacheDir = sodaCacheDir() ?: return null
        val cached = sodaFindCachedAudio(cacheDir, id, candidate.quality)
        val file = cached ?: run {
            if (direct.isBlank()) return null
            val encrypted = sodaDownloadBytes(direct, cookie)
            val decrypted = SodaAudioDecryptor.decryptAudio(encrypted, candidate.playAuth)
            val ext = if (decrypted.size >= 4 && decrypted[0] == 'f'.code.toByte() &&
                decrypted[1] == 'L'.code.toByte() && decrypted[2] == 'a'.code.toByte() &&
                decrypted[3] == 'C'.code.toByte()) "flac" else "m4a"
            val target = File(cacheDir, sodaCacheFileName(id, candidate.quality, ext))
            val tmp = File(cacheDir, target.name + ".tmp")
            tmp.writeBytes(decrypted)
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            pruneSodaAudioCache(cacheDir)
            target
        }
        return SodaLocalAudioServer.urlFor(cacheDir, file)
    }

    private fun sodaDownloadBytes(url: String, cookie: String): ByteArray {
        val builder = Request.Builder().url(url)
            .header("User-Agent", SODA_PLAYER_USER_AGENT)
        if (cookie.isNotBlank()) builder.header("Cookie", cookie)
        sodaAudioClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("SODA_AUDIO_${response.code}")
            val bytes = response.body?.bytes() ?: throw IOException("SODA_AUDIO_EMPTY")
            if (bytes.size < 1024) throw IOException("SODA_AUDIO_SHORT")
            if (bytes.size > 120 * 1024 * 1024) throw IOException("SODA_AUDIO_TOO_LARGE")
            return bytes
        }
    }

    private fun sodaCacheDir(): File? = runCatching {
        context().cacheDir.resolve("soda_decrypted").apply { if (!exists()) mkdirs() }
    }.getOrNull()

    private fun sodaQualityKey(quality: String): String =
        quality.lowercase().replace(Regex("[^a-z0-9]"), "").take(16).ifBlank { "audio" }

    private fun sodaCacheFileName(id: String, quality: String, ext: String): String =
        "soda_${id}_${sodaQualityKey(quality)}.$ext"

    private fun sodaFindCachedAudio(dir: File, id: String, quality: String): File? {
        val base = sodaCacheFileName(id, quality, "m4a").removeSuffix(".m4a")
        return listOf(File(dir, "$base.m4a"), File(dir, "$base.flac")).firstOrNull {
            it.isFile && it.length() > 64L * 1024L
        }
    }

    private fun pruneSodaAudioCache(dir: File) {
        runCatching {
            val files = dir.listFiles()?.filter { it.isFile && !it.name.endsWith(".tmp") }
                ?.sortedByDescending { it.lastModified() } ?: return
            var total = 0L
            files.forEachIndexed { index, file ->
                total += file.length()
                if (index >= 24 || total > 320L * 1024 * 1024) {
                    file.delete()
                }
            }
        }
    }

    /**
     * 汽水分享页会为大部分歌曲返回免费的 60 秒试听片段（group_playable_level=pay，
     * URL 本身就是 previewStart..previewEnd 的片段），此前把非 free 或 previewStart!=0 的歌曲全部拒绝，
     * 导致绝大多数汽水歌曲永远解析不到 URL、播放卡在 0。这里接受可解码的完整曲与合法试听片段，
     * 仅拒绝加密流、无版权/状态异常以及无效地址。
     */
    internal fun sodaAudioUrlFromInfo(
        info: JSONObject,
        normalizeUrl: (String) -> String = { raw ->
            raw.trim().let { if (it.startsWith("//")) "https:$it" else if (it.startsWith("http://")) "https://" + it.removePrefix("http://") else it }
        },
    ): String? {
        if (info.optInt("status_code", -1) != 0 || !info.optBoolean("hasCopyright")) return null
        if (info.optBoolean("encrypt", true)) return null
        val duration = info.optDouble("duration", 0.0)
        if (duration <= 0.0 || !duration.isFinite()) return null
        val previewStart = info.optDouble("previewStart", 0.0)
        val previewEnd = info.optDouble("previewEnd", duration)
        val fullFree = info.optString("group_playable_level") == "free" &&
            previewStart <= 0.05 && previewEnd >= duration - 0.05
        val validPreview = previewStart.isFinite() && previewEnd.isFinite() &&
            previewStart >= 0.0 && previewEnd > previewStart + 0.5
        if (!fullFree && !validPreview) return null
        return normalizeUrl(info.optString("url")).takeIf { it.startsWith("https://") }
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

    private val kuwoPlaylistSigs = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun kuwoCloudListUrl(uid: String, sid: String, op: String, devid: String = kuwoDevId()): String {
        val ttime = System.currentTimeMillis().toString()
        // op 里的 &pid=&sig=&pn= 是协议的一部分，不能做 URL 编码；其余字段按普通 query 编码。
        return "https://nplserver.kuwo.cn/pl.svc?op=$op&encode=utf-8&plat=pc&corp=kuwo" +
            "&uid=${encode(uid)}&sid=${encode(sid)}&devid=${encode(devid)}" +
            "&prod=${encode("MUSIC_9.6.0.0_UG1")}&ttime=$ttime&source=%20"
    }

    private fun kuwoProfileAndPlaylists(session: String): List<CloudPlaylist> {
        val uid = session.substringBefore(':')
        val sid = session.substringAfter(':', "")
        if (uid.isBlank() || sid.isBlank()) return emptyList()
        val url = kuwoCloudListUrl(uid, sid, "pl3_getuserlists")
        val req = Request.Builder().url(url).header("User-Agent", "kwmusic/9.6.0.0").build()
        val body = client.newCall(req).execute().use { if (it.isSuccessful) bodyText(it) else "" }
        val json = parseLooseKuwoJson(body) ?: return emptyList()
        if (json.optString("errcode", json.optInt("errcode", -1).toString()).toIntOrNull() != 0) return emptyList()
        val rows = json.optJSONObject("data")?.optJSONArray("plist") ?: json.optJSONArray("plist") ?: return emptyList()
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.optJSONObject(i) ?: return@mapNotNull null
            val type = row.optString("type")
            val liked = type.equals("MYFAVORITE", true)
            val name = row.str("title", "name", "dissname", "specialname")
            if (name.isBlank() && !liked) return@mapNotNull null
            val id = row.str("id", "pid").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            kuwoPlaylistSigs[id] = row.str("sig", "sign")
            CloudPlaylist(
                id = stableId("kuwo:own:$id"), name = name.ifBlank { "我喜欢" },
                count = row.optString("musicnum").ifBlank { row.optString("musicnum", row.optString("music_num")) }.toIntOrNull() ?: 0,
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
        var sig = kuwoPlaylistSigs[id]
        if (sig == null) {
            runCatching { kuwoProfileAndPlaylists(session) }
            sig = kuwoPlaylistSigs[id].orEmpty()
        }
        val op = "pl3_getlist&pid=$id&sig=${sig.orEmpty()}&pn="
        val url = kuwoCloudListUrl(uid, sid, op)
        val req = Request.Builder().url(url).header("User-Agent", "kwmusic/9.6.0.0").build()
        val body = client.newCall(req).execute().use { if (it.isSuccessful) bodyText(it) else "" }
        val json = parseLooseKuwoJson(body) ?: return CloudPage(emptyList(), offset, false)
        if (json.optString("errcode", json.optInt("errcode", -1).toString()).toIntOrNull() != 0) return CloudPage(emptyList(), offset, false)
        val rows = json.optJSONObject("info")?.optJSONArray("musiclist")
            ?: json.optJSONObject("data")?.optJSONObject("info")?.optJSONArray("musiclist")
            ?: json.optJSONObject("data")?.optJSONArray("musiclist")
            ?: json.optJSONArray("musiclist")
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

    fun startLogin(provider: String, useWebSigner: Boolean = false): ExtraQr = when (provider) {
        PROVIDER_SODA -> if (useWebSigner) sodaWebQrCreate() else sodaQrCreate()
        PROVIDER_BODIAN -> bodianQrCreate()
        PROVIDER_KUWO -> kuwoQrCreate()
        else -> throw IOException("UNSUPPORTED_PROVIDER")
    }

    fun pollLogin(provider: String, qr: ExtraQr): ExtraLoginPoll = runCatching {
        when (provider) {
            PROVIDER_SODA -> {
                val channel = runCatching { JSONObject(qr.extra).optString("channel") }.getOrNull()
                if (channel == "web") sodaWebQrPoll(qr) else sodaQrPoll(qr)
            }
            PROVIDER_BODIAN -> bodianQrPoll(qr)
            PROVIDER_KUWO -> kuwoQrPoll(qr)
            else -> ExtraLoginPoll.Failed("不支持的音源")
        }
    }.getOrElse { ExtraLoginPoll.Failed(it.message ?: "网络异常，请稍后重试") }

    /** 结束扫码/取消登录时释放汽水隐藏 WebView 签名页。 */
    fun closeLogin(provider: String) {
        if (provider == PROVIDER_SODA) SodaWebSigner.close()
    }

    /** 导入已有会话：汽水用于绕过扫码频繁/二次验证，也支持从浏览器复制整段 Cookie。 */
    fun importCookie(provider: String, rawCookie: String): ExtraAccount {
        if (provider != PROVIDER_SODA) throw IOException("该音源暂不支持 Cookie 导入")
        val cookie = normalizeCookieInput(rawCookie)
        if (!hasSodaSession(cookie)) throw IOException("Cookie 中缺少 sessionid 等登录字段")
        val saved = prefs()
        val (did, iid) = ensureSodaDeviceIdentity()
        val device = SodaDevice(did, iid, saved.getString("extra.soda.cookie", "").orEmpty())
        val merged = mergeCookies(pruneSodaSessionCookies(device.cookie), cookie.split(';').map { it.trim() })
        val account = sodaProfile(merged, device.copy(cookie = merged))
        saveSodaSession(merged)
        return account
    }

    fun sendKuwoSmsCode(mobile: String): String {
        val normalized = mobile.trim()
        if (!normalized.matches(Regex("1[0-9]{10}"))) throw IOException("请输入正确的 11 位手机号")
        val plain = "mobile=$normalized&type=1${kuwoLoginTail()}"
        val url = "http://pc.i.kuwo.cn/US_NEW/kuwo/send_sms?${kuwoLoginQuery(plain)}"
        val json = runCatching { JSONObject(kuwoText(url)) }.getOrNull() ?: throw IOException("验证码发送响应无效")
        val result = json.str("result")
        val msg = json.str("msg", "message")
        if (result.equals("succ", true)) return msg.ifBlank { "验证码已发送" }
        throw IOException(msg.ifBlank { "验证码发送失败（$result）" })
    }

    fun loginKuwoSms(mobile: String, code: String): ExtraAccount {
        val normalized = mobile.trim()
        val smsCode = code.trim()
        if (!normalized.matches(Regex("1[0-9]{10}"))) throw IOException("请输入正确的 11 位手机号")
        if (!smsCode.matches(Regex("[0-9]{4,8}"))) throw IOException("请输入短信验证码")
        val plain = "mobile=$normalized&code=$smsCode&tm=${System.currentTimeMillis() / 1000}${kuwoLoginTail()}"
        val url = "http://pc.i.kuwo.cn/US_NEW/kuwo/login_sms?${kuwoLoginQuery(plain)}"
        return parseKuwoLogin(kuwoText(url), "酷我短信登录")
    }

    fun loginKuwoPassword(username: String, password: String, captcha: String = ""): ExtraAccount {
        val user = username.trim()
        if (user.isBlank() || password.isBlank()) throw IOException("请输入账号和密码")
        val plain = buildString {
            append("username=").append(user).append("&password=").append(password).append("&loginType=1")
            if (captcha.isNotBlank()) append("&code=").append(captcha.trim())
            append(kuwoLoginTail())
        }
        val url = "http://pc.i.kuwo.cn/US_NEW/kuwo/login_kw?${kuwoLoginQuery(plain)}"
        return parseKuwoLogin(kuwoText(url), "酷我账号登录")
    }

    /** 酷我会话自动续期；失败返回 null，由调用方保留原会话。 */
    fun renewKuwoSession(session: String): ExtraAccount? {
        val uid = session.substringBefore(':')
        val sid = session.substringAfter(':', "")
        if (uid.isBlank() || sid.isBlank()) return null
        val plain = "uid=$uid&sid=$sid${kuwoLoginTail()}"
        val url = "http://pc.i.kuwo.cn/US_NEW/kuwo/login/auto_login?${kuwoLoginQuery(plain)}"
        return runCatching { parseKuwoLogin(kuwoText(url), "酷我自动续期", fallbackUid = uid, fallbackSid = sid) }.getOrNull()
    }

    private fun kuwoLoginTail(): String =
        "&from=pc&dev_id=${kuwoDevId()}&dev_name=酷我音乐PC端&version=MUSIC_9.3.4.0_MBOX" +
            "&src=mbox&sx=${kuwoSx()}"

    private fun kuwoSx(): String {
        val p = prefs()
        p.getString("extra.kuwo.sx", "")?.takeIf { it.length == 16 }?.let { return it }
        val sx = UUID.randomUUID().toString().replace("-", "").take(16)
        p.edit().putString("extra.kuwo.sx", sx).apply()
        return sx
    }

    private fun kuwoDesEncode(plain: String, key: String): String {
        val keyBytes = key.toByteArray(Charsets.UTF_8).copyOf(8)
        val raw = plain.toByteArray(Charsets.UTF_8)
        val paddedLen = ((raw.size + 7) / 8).coerceAtLeast(1) * 8
        val input = raw.copyOf(paddedLen)
        val cipher = Cipher.getInstance("DES/ECB/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keyBytes, "DES"))
        return Base64.getEncoder().encodeToString(cipher.doFinal(input))
    }

    private fun kuwoLoginQuery(plain: String): String =
        "type=login&f=pc&q=${encode(kuwoDesEncode(plain, "kw@#d09b"))}"

    private fun parseKuwoLogin(raw: String, action: String, fallbackUid: String = "", fallbackSid: String = ""): ExtraAccount {
        val json = parseLooseKuwoJson(raw) ?: throw IOException("$action 响应无效")
        val result = json.str("result")
        val uid = json.str("uid", "userid").ifBlank { fallbackUid }
        val sid = json.str("sid").ifBlank { fallbackSid }
        if (!result.equals("succ", true) || uid.isBlank() || uid == "0" || sid.isBlank()) {
            val msg = json.str("msg", "message").ifBlank { result }.ifBlank { "未知错误" }
            throw IOException("$action 失败：$msg")
        }
        val info = json.optJSONObject("userInfo") ?: json.optJSONObject("userinfo") ?: JSONObject()
        val nickname = info.str("nickName", "nickname", "name").ifBlank { "酷我用户" }
        val avatar = listOf("pic120", "pic", "headImg", "avatar").firstNotNullOfOrNull { key ->
            info.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let(::normalizeImage)?.takeIf(String::isNotBlank)
        }.orEmpty()
        val vip = info.optInt("vip", 0) > 0 || info.optBoolean("isVip", false)
        return ExtraAccount(
            PROVIDER_KUWO, uid, nickname, avatar, "$uid:$sid",
            vipLabel = if (vip) "VIP" else "",
        )
    }

    /** 汽水「VIP 天天送」：读取活动状态。 */
    fun sodaWelfare(cookie: String): SodaWelfareInfo {
        if (!hasSodaSession(cookie)) return SodaWelfareInfo(statusCode = 1000003, statusMsg = "未登录汽水音乐")
        val device = sodaDevice().let { it.copy(cookie = cookie) }
        val url = sodaWelfareUrl("/luna/commerce/v2/commerce_info", device)
        val body = """{"includes":["treasure","play_entitlements","activity_free_vip","membership"]}"""
        val response = sodaWelfareRequest(url, body, cookie)
        return parseSodaWelfareInfo(response)
    }

    /** 汽水「VIP 天天送」：领取今天 1 天免费 VIP。 */
    fun applySodaFreeVip(cookie: String): SodaApplyFreeVipResult {
        if (!hasSodaSession(cookie)) return SodaApplyFreeVipResult(false, "请先登录汽水音乐", 1000003)
        val device = sodaDevice().let { it.copy(cookie = cookie) }
        val url = sodaWelfareUrl("/luna/commerce/v2/apply_free_vip", device)
        val response = sodaWelfareRequest(url, "{}", cookie)
        return parseSodaFreeVipResult(response)
    }

    private fun sodaWelfareUrl(path: String, device: SodaDevice): String {
        val query = listOf(
            "aid" to "386088", "app_name" to "luna_pc", "region" to "cn", "geo_region" to "cn",
            "os_region" to "cn", "sim_region" to "", "device_id" to device.deviceId,
            "cdid" to "", "iid" to device.installId, "version_name" to "3.3.0",
            "version_code" to "30030000", "channel" to "official", "build_mode" to "master",
            "network_carrier" to "", "ac" to "wifi", "tz_name" to "Asia/Shanghai", "resolution" to "",
            "device_platform" to "windows", "device_type" to "Windows", "os_version" to "Windows 11",
            "fp" to device.deviceId,
        ).joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        return "https://api.qishui.com$path?$query"
    }

    private fun sodaWelfareRequest(url: String, payload: String, cookie: String): String {
        val req = Request.Builder().url(url)
            .header("Content-Type", "application/json; charset=utf-8")
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131 Safari/537.36")
            .header("x-luna-background-type", "foreground")
            .header("x-luna-is-background-req", "0")
            .header("x-luna-is-local-user", "1")
            .header("Cookie", cookie)
            .post(payload.toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { response ->
            val text = bodyText(response)
            if (!response.isSuccessful) throw IOException("汽水服务请求失败（HTTP ${response.code}）")
            return text
        }
    }

    internal fun parseSodaWelfareInfo(raw: String, todayDate: String = java.time.LocalDate.now().toString()): SodaWelfareInfo {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return SodaWelfareInfo(statusMsg = "返回无法解析")
        val statusCode = root.optInt("status_code", 0)
        val statusMsg = root.str("status_info", "status_msg")
        if (statusCode != 0) return SodaWelfareInfo(statusCode = statusCode, statusMsg = statusMsg)
        val treasure = root.optJSONObject("treasure")
        val entitlement = root.optJSONObject("play_entitlements")
        val activity = root.optJSONObject("activity_free_vip")
        val membership = root.optJSONObject("membership")
        val nowSec = System.currentTimeMillis() / 1000
        val startSec = activity?.optLong("start_time_sec", 0L) ?: 0L
        val endSec = activity?.optLong("end_time_sec", 0L) ?: 0L
        val startDate = activity?.str("start_date").orEmpty()
        val endDate = activity?.str("end_date").orEmpty()
        val activeByDate = runCatching {
            if (startDate.length >= 10 && endDate.length >= 10) {
                val today = java.time.LocalDate.parse(todayDate.take(10))
                val start = java.time.LocalDate.parse(startDate.take(10))
                val end = java.time.LocalDate.parse(endDate.take(10))
                !today.isBefore(start) && !today.isAfter(end)
            } else false
        }.getOrDefault(false)
        val activeByTime = startSec > 0L && endSec > 0L && nowSec in startSec..endSec
        val calendar = activity?.optJSONArray("calendar_dates")
        var pending = 0
        var claimedInCalendar = false
        if (calendar != null) {
            for (i in 0 until calendar.length()) {
                val row = calendar.optJSONObject(i) ?: continue
                when (row.optInt("status", 0)) {
                    5 -> pending++
                    8 -> claimedInCalendar = true
                }
            }
        }
        val latestApply = activity?.str("latest_apply_date").orEmpty()
        val claimedToday = latestApply == todayDate || claimedInCalendar
        val tasks = entitlement?.optJSONArray("reward_tasks_time_ms")
        val minutes = buildList {
            if (tasks != null) for (i in 0 until tasks.length()) {
                val ms = tasks.optLong(i, 0L)
                if (ms > 0L) add((ms / 60_000L).toInt().coerceAtLeast(1))
            }
        }.distinct().sorted()
        val vipActive = membership?.optBoolean("is_membership", false) == true || membership?.optBoolean("is_vip", false) == true
        return SodaWelfareInfo(
            statusCode = statusCode,
            statusMsg = statusMsg,
            entranceAuthorized = treasure?.optJSONObject("config")?.optBoolean("entrance_authorize", true) ?: true,
            activityActive = if (startSec > 0L && endSec > 0L) activeByTime else activeByDate,
            activityStartDate = startDate,
            activityEndDate = endDate,
            appliedCount = activity?.optInt("applied_cnt", 0) ?: 0,
            latestApplyDate = latestApply,
            todayClaimed = claimedToday,
            pendingDays = pending,
            rulesTitle = activity?.optJSONObject("activity_rules")?.str("title").orEmpty(),
            rules = activity?.optJSONObject("activity_rules")?.str("content").orEmpty(),
            taskMinutes = minutes,
            tasksFinished = entitlement?.optInt("reward_tasks_finished", 0) ?: 0,
            vipActive = vipActive,
            vipType = membership?.str("membership_type").orEmpty(),
            vipExpireAt = (membership?.optLong("expire_time", 0L) ?: 0L) * 1000L,
        )
    }

    internal fun parseSodaFreeVipResult(raw: String): SodaApplyFreeVipResult {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return SodaApplyFreeVipResult(false, "返回无法解析")
        val statusCode = root.optInt("status_code", 0)
        val statusMsg = root.str("status_info", "status_msg")
        val data = root.optJSONObject("data")
        val applyStatus = when {
            root.has("apply_status") -> root.optInt("apply_status")
            data?.has("apply_status") == true -> data.optInt("apply_status")
            else -> null
        }
        val toast = root.str("toast").ifBlank { data?.str("toast").orEmpty() }
        val success = statusCode == 0 && applyStatus == 0
        val message = when {
            toast.isNotBlank() -> toast
            success -> "已领取免费 VIP"
            statusCode == 1000003 -> "未登录汽水音乐"
            applyStatus == 3 -> "今天已经领过了"
            applyStatus == 13 -> "活动已结束"
            applyStatus == 2 -> "当前设备已达到领取上限"
            applyStatus == 1 -> "账号存在风控限制，暂时无法领取"
            statusMsg.isNotBlank() -> statusMsg
            else -> "领取失败（$statusCode）"
        }
        return SodaApplyFreeVipResult(success, message, applyStatus)
    }

    private fun normalizeCookieInput(raw: String): String {
        val text = raw.trim().removePrefix("Cookie:").removePrefix("cookie:").trim()
        val pairs = text.split(';', '\n', '\r').mapNotNull { part ->
            val pair = part.trim()
            val idx = pair.indexOf('=')
            if (idx <= 0) null else {
                val name = pair.substring(0, idx).trim()
                val value = pair.substring(idx + 1).trim()
                if (name.isBlank() || value.isBlank()) null else "$name=$value"
            }
        }
        return pairs.joinToString("; ")
    }

    private val SODA_SESSION_COOKIE_NAMES = setOf(
        "sessionid", "sessionid_ss", "sid_guard", "sid_tt", "uid_tt", "uid_tt_ss",
        "passport_auth_status", "passport_auth_status_ss",
    )

    private fun pruneSodaSessionCookies(cookie: String): String =
        cookie.split(';').map { it.trim() }.filter { '=' in it }
            .filterNot { it.substringBefore('=').trim().lowercase() in SODA_SESSION_COOKIE_NAMES }
            .joinToString("; ")

    /**
     * 汽水扫码登录的二维码必须原样编码服务端返回的 qrcode_index_url。
     * 改写成 bff-pc.qishui.com/light/invoke/scan_login 只会上报「已扫码」，手机端确认落不了地，
     * 表现为官方 App 提示已登录 PC，但 PC 轮询始终收不到确认态和 session。
     */
    internal fun sodaOfficialScanUrl(indexUrl: String): String {
        val raw = indexUrl.trim()
        require(raw.isNotBlank() && raw.contains("token=")) { "汽水二维码地址无效" }
        return raw
    }

    /** 汽水 copywriting 是带富文本标签的 JSON 字符串，解析成可读提示；失败时回退原文本。 */
    internal fun parseSodaQrHint(raw: String): String {
        val text = raw.trim()
        if (text.isBlank()) return ""
        val json = runCatching { JSONObject(text) }.getOrNull()
        val source = json?.str("desc", "description", "title").orEmpty().ifBlank { text }
        return source.replace(Regex("\\[[^\\]]+\\]"), "").trim()
    }

    private val sodaQrSessionCookies = ConcurrentHashMap<String, String>()
    private val sodaQrValidateAttempts = ConcurrentHashMap<String, Int>()

    internal fun sodaRandomHex(length: Int): String {
        val chars = "0123456789abcdef"
        return buildString(length) { repeat(length) { append(chars[sodaRandom.nextInt(chars.length)]) } }
    }

    internal fun sodaNewMsToken(): String {
        val bytes = ByteArray(88)
        sodaRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) + "=="
    }

    /** 对齐护照 JS-SDK 公共参数：完整参数、按 key 排序，并带上与 Cookie 一致的 msToken。 */
    internal fun sodaPassportQuery(deviceId: String, installId: String, msToken: String, bizTraceId: String): String {
        val params = linkedMapOf(
            "passport_jssdk_version" to "2.4.13",
            "passport_jssdk_type" to "normal",
            "is_from_ttaccountsdk" to "1",
            "aid" to "386088",
            "language" to "zh",
            "account_sdk_source" to "web",
            "p_js_v" to "2.4.13",
            "p_js_t" to "pro",
            "p_zt" to "3.3.5",
            "p_ver" to "1.0.29",
            "request_host" to "app%3A%2F%2Fresources",
            "p_bd" to "1.0.0.41",
            "is_new_login" to "1",
            "is_from_iesaccountsaas" to "1",
            "device_platform" to "PC",
            "version_code" to "3.5.2",
            "account_sdk_source_info" to "00",
            "biz_trace_id" to bizTraceId,
            "device_id" to deviceId,
            "install_id" to installId,
            "did" to deviceId,
            "iid" to installId,
            "msToken" to msToken,
        )
        return params.toSortedMap().entries.joinToString("&") { "${encode(it.key)}=${encode(it.value)}" }
    }

    private val SODA_COOKIE_ATTRIBUTES = setOf(
        "path", "domain", "expires", "max-age", "samesite", "secure", "httponly",
    )

    private fun parseSodaCookieMap(cookie: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        cookie.split(';').forEach { raw ->
            val pair = raw.trim()
            val idx = pair.indexOf('=')
            if (idx <= 0) return@forEach
            val name = pair.substring(0, idx).trim()
            val value = pair.substring(idx + 1).trim()
            if (name.isBlank() || name.lowercase() in SODA_COOKIE_ATTRIBUTES) return@forEach
            if (value.isBlank() || value == "null" || name.startsWith("reg-store")) return@forEach
            map[name] = value
        }
        return map
    }

    private fun mergeCookies(existing: String, additions: List<String>): String {
        val map = parseSodaCookieMap(existing)
        additions.forEach { raw ->
            parseSodaCookieMap(raw).forEach { (name, value) -> map[name] = value }
        }
        return map.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    private fun cookiePairs(setCookies: List<String>): List<String> = setCookies.mapNotNull { raw ->
        parseSodaCookieMap(raw).entries.firstOrNull()?.let { "${it.key}=${it.value}" }
    }

    private val SODA_LOGIN_COOKIE_NAMES = setOf("sessionid", "sessionid_ss", "sid_guard", "sid_tt")

    internal fun sodaSessionSignature(cookie: String): String {
        val map = parseSodaCookieMap(cookie)
        return SODA_LOGIN_COOKIE_NAMES.sorted().mapNotNull { name ->
            map[name]?.takeIf { it.isNotBlank() }?.let { "$name=$it" }
        }.joinToString(";")
    }

    /** 判断轮询响应是否新下发了会话 Cookie；即使同响应带 error_code=7 也必须视为已登录。 */
    internal fun sodaHasNewSessionCookie(cookie: String, baseline: String): Boolean {
        val current = parseSodaCookieMap(cookie)
        val base = parseSodaCookieMap(baseline)
        return SODA_LOGIN_COOKIE_NAMES.any { name ->
            val value = current[name].orEmpty().trim()
            value.isNotBlank() && value != "null" && value != base[name].orEmpty().trim()
        }
    }

    private fun hasSodaSession(cookie: String): Boolean = SODA_LOGIN_COOKIE_NAMES.any { name ->
        val value = parseSodaCookieMap(cookie)[name].orEmpty().trim()
        value.isNotBlank() && value != "null"
    }

    /**
     * 轮询表单：字段顺序与取值对齐 myMusic / libresoda。
     * is_frontier 必须回传服务端出码时的原始值（当前接口返回 false），本地写死 true 会被护照风控拦成 error_code=7。
     */
    internal fun sodaQrPollForm(token: String, isFrontier: Boolean): String = listOf(
        "need_logo" to "false",
        "need_short_url" to "false",
        "is_frontier" to if (isFrontier) "true" else "false",
        "token" to token,
        "is_new_login" to "1",
        "next" to "https://api.qishui.com",
    ).sortedBy { it.first }.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }

    internal data class SodaQrProbe(
        val cookie: String,
        val hasNewSession: Boolean,
        val confirmed: Boolean,
        val errorCode: Int,
        val status: String,
        val message: String,
        val redirectUrl: String,
        val verifyUrl: String,
        val location: String,
        val payloadValid: Boolean,
    )

    /**
     * 解析一次 check_qrconnect 响应：先合并 Set-Cookie 并识别新会话，再读取状态/错误码。
     * 服务端可能在 error_code=7 的同一响应里下发 sessionid，顺序反了就会丢掉登录态。
     */
    internal fun sodaEvaluateQrResponse(
        httpCode: Int,
        setCookies: List<String>,
        location: String,
        body: String,
        currentCookie: String,
        sessionBaseline: String,
    ): SodaQrProbe {
        var cookie = mergeCookies(currentCookie, cookiePairs(setCookies))
        val root = runCatching { JSONObject(body) }.getOrNull()
        val data = root?.optJSONObject("data") ?: root
        val errorCode = data?.optInt("error_code", root?.optInt("error_code", 0) ?: 0) ?: 0
        val message = data?.str("description", "message").orEmpty().ifBlank { root?.str("message", "status_info").orEmpty() }
        val status = data?.optString("status").orEmpty().trim().lowercase()
        val redirect = data?.optString("redirect_url").orEmpty().ifBlank { data?.optString("redirectUrl").orEmpty() }
            .ifBlank { root?.optString("redirect_url").orEmpty() }
        val verifyUrl = data?.str("verify_url", "url", "verify_h5_url").orEmpty()
            .ifBlank { data?.optString("redirect_url").takeIf { errorCode == 2046 }.orEmpty() }
        val bodySession = listOf(
            data?.str("session_cookie").orEmpty(), data?.str("sessionid").orEmpty(), data?.str("session_id").orEmpty(),
            root?.str("session_cookie").orEmpty(), root?.str("sessionid").orEmpty(),
            data?.optJSONObject("auth")?.str("sessionid", "session_cookie", "session_id").orEmpty(),
            data?.optJSONObject("data")?.str("session_cookie", "sessionid").orEmpty(),
        ).firstOrNull { it.isNotBlank() && it != "0" && !it.equals("null", true) && !it.equals("false", true) }.orEmpty()
        if (bodySession.isNotBlank()) {
            cookie = if ('=' in bodySession) mergeCookies(cookie, listOf(bodySession))
            else mergeCookies(cookie, listOf("sessionid=$bodySession"))
        }
        // 只认服务端状态（status=3/confirmed/success、logged_in、session_cookie/会话字段），
        // 不能仅凭 cookie jar 里新出现的 sessionid 就提前判成功。
        val confirmed = status in setOf("3", "confirmed", "success", "logged_in") ||
            data?.optBoolean("logged_in", false) == true ||
            root?.optBoolean("logged_in", false) == true ||
            bodySession.isNotBlank()
        return SodaQrProbe(
            cookie = cookie,
            hasNewSession = bodySession.isNotBlank() || sodaHasNewSessionCookie(cookie, sessionBaseline),
            confirmed = confirmed,
            errorCode = errorCode,
            status = status,
            message = message,
            redirectUrl = redirect,
            verifyUrl = verifyUrl,
            location = location.trim(),
            payloadValid = root != null,
        )
    }

    private fun isSodaCallbackHost(host: String): Boolean {
        val h = host.lowercase()
        return h == "qishui.com" || h.endsWith(".qishui.com") ||
            h == "douyin.com" || h.endsWith(".douyin.com") ||
            h == "zijieapi.com" || h.endsWith(".zijieapi.com") ||
            h == "snssdk.com" || h.endsWith(".snssdk.com")
    }

    /** 只跟随汽水/抖音/字节登录域名的回调，收集整个回调链下发的会话 Cookie。 */
    private fun sodaFollowCallback(startUrl: String, session: String, maxHops: Int = 6): String {
        var merged = session
        var next: okhttp3.HttpUrl? = runCatching {
            if ("://" in startUrl) startUrl.toHttpUrl() else "https://api.qishui.com/".toHttpUrl().resolve(startUrl)
        }.getOrNull() ?: return merged
        var hop = 0
        while (next != null && hop < maxHops) {
            val current = next
            if (!isSodaCallbackHost(current.host)) break
            hop++
            val req = Request.Builder().url(current)
                .header("Accept", "application/json, text/html, */*")
                .header("User-Agent", SODA_PASSPORT_USER_AGENT)
                .apply { if (merged.isNotBlank()) header("Cookie", merged) }
                .get().build()
            val response = runCatching { noRedirectClient.newCall(req).execute() }.getOrNull() ?: break
            var following: okhttp3.HttpUrl? = null
            response.use {
                merged = mergeCookies(merged, cookiePairs(it.headers.values("Set-Cookie")))
                val location = it.header("Location").orEmpty()
                if (location.isNotBlank()) {
                    following = runCatching { current.resolve(location) }.getOrNull()
                }
            }
            next = following
        }
        return merged
    }

    private fun finishSodaLogin(session: String, device: SodaDevice, token: String, callbackUrl: String): ExtraLoginPoll {
        var merged = session
        if (callbackUrl.isNotBlank()) {
            merged = sodaFollowCallback(callbackUrl, merged)
            sodaQrSessionCookies[token] = merged
        }
        if (!hasSodaSession(merged)) return ExtraLoginPoll.Confirming
        val attempt = (sodaQrValidateAttempts[token] ?: 0) + 1
        sodaQrValidateAttempts[token] = attempt
        val account = runCatching { sodaProfile(merged, device.copy(cookie = merged)) }.getOrElse { error ->
            // 会话刚在风控响应的同包里下发时，资料接口可能还需要几拍才能识别；多给两次轮询。
            if (attempt >= 5) {
                sodaQrSessionCookies.remove(token)
                sodaQrValidateAttempts.remove(token)
                return ExtraLoginPoll.Failed("汽水登录校验失败：${error.message ?: "网络异常"}，请重新获取二维码")
            }
            // 保留刚拿到的会话 Cookie，下一轮继续用完整 Cookie 校验一次。
            sodaQrSessionCookies[token] = merged
            return ExtraLoginPoll.Confirming
        }
        sodaQrValidateAttempts.remove(token)
        sodaQrSessionCookies.remove(token)
        saveSodaSession(merged)
        return ExtraLoginPoll.Confirmed(account)
    }

    private fun sodaQrCreate(): ExtraQr {
        val (did, iid) = ensureSodaDeviceIdentity()
        val msToken = sodaNewMsToken()
        val verifyPortrait = UUID.randomUUID().toString() + ".login"
        val traceId = sodaRandomHex(16)
        val query = sodaPassportQuery(did, iid, msToken, traceId) + "&" +
            listOf(
                "next" to "https://api.qishui.com",
                "need_logo" to "false",
                "need_short_url" to "false",
            ).sortedBy { it.first }.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        // 每次出码都使用全新登录 Cookie（xmst/xmsty 为本会话 msToken），旧账号 sessionid 不带进新会话；
        // 设备身份 did/iid 持久化复用，避免被护照风控视为新设备。
        val seedCookie = "xmst=$msToken; xmsty=$msToken"
        val builder = Request.Builder().url("https://api.qishui.com/passport/web/get_qrcode/?$query")
            .header("User-Agent", SODA_PASSPORT_USER_AGENT)
            .header("Accept", "application/json, text/javascript")
            .header("x-tt-passport-verify-portrait", verifyPortrait)
            .header("x-tt-passport-trace-id", traceId)
            .header("Cookie", seedCookie)
            .get()
        client.newCall(builder.build()).execute().use { response ->
            val text = bodyText(response)
            if (!response.isSuccessful) throw IOException("获取汽水二维码失败（HTTP ${response.code}）")
            val root = runCatching { JSONObject(text) }.getOrNull() ?: throw IOException("获取汽水二维码失败（响应无效）")
            val data = root.optJSONObject("data") ?: root
            val token = data.optString("token").ifBlank { root.optString("token") }
            val indexUrl = data.optString("qrcode_index_url")
            if (token.isBlank() || indexUrl.isBlank()) {
                throw IOException(root.str("message", "description").ifBlank { "汽水未返回完整二维码" })
            }
            val initialCookie = mergeCookies(seedCookie, cookiePairs(response.headers.values("Set-Cookie")))
            val sessionBase = sodaSessionSignature(initialCookie)
            val scanUrl = sodaOfficialScanUrl(indexUrl)
            // 官方 get_qrcode 直接返回与 sdk-next 一致的 PNG 二维码，优先展示官方图，避免长 URL 二次编码误差。
            val officialQr = data.optString("qrcode").trim().takeIf {
                it.startsWith("data:image", true) || (it.length > 64 && it.none { ch -> ch.isWhitespace() })
            }.orEmpty()
            val hint = parseSodaQrHint(data.str("copywriting").ifBlank { root.str("copywriting", "description") })
            // 保留服务端出码时的 is_frontier（当前接口返回 false），轮询时原样回传。
            val isFrontier = data.optBoolean("is_frontier", root.optBoolean("is_frontier", false))
            sodaQrSessionCookies.clear()
            sodaQrValidateAttempts.clear()
            sodaQrSessionCookies[token] = initialCookie
            val deviceJson = JSONObject()
                .put("did", did).put("iid", iid).put("cookie", initialCookie)
                .put("sessionBase", sessionBase)
                .put("msToken", msToken)
                .put("verifyPortrait", verifyPortrait)
                .put("isFrontier", isFrontier)
            return ExtraQr(PROVIDER_SODA, token, url = scanUrl, imageBase64 = officialQr, extra = deviceJson.toString(), hint = hint)
        }
    }

    /**
     * 汽水 WebView 兼容出码：走隐藏 WebView 里的官方安全组件签名，再以同源 XHR 请求
     * 护照接口，避开纯 HTTP 通道被风控返回 error_code=7 的情况。二维码与纯 HTTP 通道完全同源。
     */
    private fun sodaWebQrCreate(): ExtraQr {
        val (did, iid) = ensureSodaDeviceIdentity()
        val msToken = sodaNewMsToken()
        val verifyPortrait = UUID.randomUUID().toString() + ".login"
        val traceId = sodaRandomHex(16)
        val query = sodaPassportQuery(did, iid, msToken, traceId) + "&" +
            listOf(
                "next" to "https://api.qishui.com",
                "need_logo" to "false",
                "need_short_url" to "false",
            ).sortedBy { it.first }.joinToString("&") { "${encode(it.first)}=${encode(it.second)}" }
        val seedCookie = "xmst=$msToken; xmsty=$msToken"
        SodaWebSigner.beginSession(msToken)
        val resp = SodaWebSigner.request(
            "GET",
            "https://api.qishui.com/passport/web/get_qrcode/?$query",
            linkedMapOf(
                "Accept" to "application/json, text/javascript",
                "x-tt-passport-verify-portrait" to verifyPortrait,
                "x-tt-passport-trace-id" to traceId,
            ),
            null,
        )
        val text = resp.body
        if (resp.status !in 200..299) throw IOException("获取汽水二维码失败（HTTP ${resp.status}）")
        val root = runCatching { JSONObject(text) }.getOrNull() ?: throw IOException("获取汽水二维码失败（响应无效）")
        val data = root.optJSONObject("data") ?: root
        val token = data.optString("token").ifBlank { root.optString("token") }
        val indexUrl = data.optString("qrcode_index_url")
        if (token.isBlank() || indexUrl.isBlank()) {
            throw IOException(root.str("message", "description").ifBlank { "汽水未返回完整二维码" })
        }
        val initialCookie = mergeCookies(seedCookie, listOf(resp.cookieHeader))
        val sessionBase = sodaSessionSignature(initialCookie)
        val scanUrl = sodaOfficialScanUrl(indexUrl)
        val officialQr = data.optString("qrcode").trim().takeIf {
            it.startsWith("data:image", true) || (it.length > 64 && it.none { ch -> ch.isWhitespace() })
        }.orEmpty()
        val hint = parseSodaQrHint(data.str("copywriting").ifBlank { root.str("copywriting", "description") })
        val isFrontier = data.optBoolean("is_frontier", root.optBoolean("is_frontier", false))
        sodaQrSessionCookies.clear()
        sodaQrValidateAttempts.clear()
        sodaQrSessionCookies[token] = initialCookie
        val deviceJson = JSONObject()
            .put("did", did).put("iid", iid).put("cookie", initialCookie)
            .put("sessionBase", sessionBase)
            .put("msToken", msToken)
            .put("verifyPortrait", verifyPortrait)
            .put("isFrontier", isFrontier)
            .put("channel", "web")
        return ExtraQr(PROVIDER_SODA, token, url = scanUrl, imageBase64 = officialQr, extra = deviceJson.toString(), hint = hint)
    }

    private fun sodaWebQrPoll(qr: ExtraQr): ExtraLoginPoll {
        val deviceJson = runCatching { JSONObject(qr.extra) }.getOrNull()
            ?: return ExtraLoginPoll.Failed("二维码信息无效")
        val fallbackIdentity = ensureSodaDeviceIdentity()
        val did = deviceJson.optString("did").ifBlank { fallbackIdentity.first }
        val iid = deviceJson.optString("iid").ifBlank { fallbackIdentity.second }
        val cookie = sodaQrSessionCookies[qr.token] ?: deviceJson.optString("cookie")
        val sessionBase = deviceJson.optString("sessionBase")
        val device = SodaDevice(did, iid, cookie)
        val verifyPortrait = deviceJson.optString("verifyPortrait").ifBlank { UUID.randomUUID().toString() + ".login" }
        val msToken = deviceJson.optString("msToken").ifBlank {
            parseSodaCookieMap(cookie)["xmst"].orEmpty().ifBlank { sodaNewMsToken() }
        }
        val traceId = sodaRandomHex(16)
        val query = sodaPassportQuery(did, iid, msToken, traceId)
        val isFrontier = deviceJson.optBoolean("isFrontier", false)
        val form = sodaQrPollForm(qr.token, isFrontier)
        val stub = MessageDigest.getInstance("MD5").digest(form.toByteArray())
            .joinToString("") { "%02X".format(it) }
        val requestUrl = "https://api.qishui.com/passport/web/check_qrconnect/?$query"
        val resp = runCatching {
            SodaWebSigner.request(
                "POST",
                requestUrl,
                linkedMapOf(
                    "Accept" to "application/json, text/javascript",
                    "Content-Type" to "application/x-www-form-urlencoded",
                    "x-ss-stub" to stub,
                    "x-tt-passport-verify-portrait" to verifyPortrait,
                    "x-tt-passport-trace-id" to traceId,
                ),
                form,
            )
        }.getOrElse {
            return ExtraLoginPoll.Failed("汽水 WebView 签名请求失败：${it.message ?: "未知错误"}")
        }
        val merged = mergeCookies(cookie, listOf(resp.cookieHeader))
        var session = merged
        if (session.isNotBlank()) sodaQrSessionCookies[qr.token] = session
        val probe = sodaEvaluateQrResponse(
            resp.status, emptyList(), "", resp.body, session, sessionBase,
        )
        session = probe.cookie
        if (session.isNotBlank()) sodaQrSessionCookies[qr.token] = session
        if (probe.confirmed) {
            val callback = probe.redirectUrl.ifBlank {
                if (resp.responseUrl.isNotBlank() && resp.responseUrl != requestUrl &&
                    !resp.responseUrl.startsWith("https://api.qishui.com/passport/web/check_qrconnect")
                ) resp.responseUrl else ""
            }
            return finishSodaLogin(session, device, qr.token, callback)
        }
        // 轮询响应（包括 error_code=7 限流同包）已经下发新的 sessionid：先拿这份会话去校验资料，
        // 校验成功才算登录；不能因为 error_code=7 就永远停在「正在确认」里吞掉已经落地的登录态。
        if (probe.hasNewSession) {
            val callback = probe.redirectUrl.ifBlank {
                if (resp.responseUrl.isNotBlank() && resp.responseUrl != requestUrl &&
                    !resp.responseUrl.startsWith("https://api.qishui.com/passport/web/check_qrconnect")
                ) resp.responseUrl else ""
            }
            return finishSodaLogin(session, device, qr.token, callback)
        }
        if (probe.errorCode == 2046) {
            return ExtraLoginPoll.Verification(
                "汽水要求二次安全验证，请稍后重试或改用「导入 Cookie 登录」",
                probe.verifyUrl,
            )
        }
        if (probe.errorCode == 7) {
            return ExtraLoginPoll.RateLimited("汽水正在确认登录，请稍候…", 5)
        }
        if (probe.errorCode == 1049 || resp.status == 429 || probe.message.contains("频繁") || probe.message.contains("访问")) {
            return ExtraLoginPoll.RateLimited("汽水登录请求过于频繁，稍后继续查询登录状态…", 10)
        }
        if (probe.errorCode == 2 || probe.status in setOf("expired", "expire", "timeout", "5", "refused", "canceled", "cancelled", "4")) {
            sodaQrSessionCookies.remove(qr.token)
            sodaQrValidateAttempts.remove(qr.token)
            return ExtraLoginPoll.Expired
        }
        if (resp.status !in 200..399) {
            return ExtraLoginPoll.Failed("汽水扫码服务异常（HTTP ${resp.status}）")
        }
        if (!probe.payloadValid) return ExtraLoginPoll.Failed("扫码状态响应无效")
        if (probe.errorCode != 0) {
            return ExtraLoginPoll.Failed(probe.message.ifBlank { "汽水扫码异常（${probe.errorCode}）" })
        }
        return when (probe.status) {
            "scanned", "2", "scaned" -> ExtraLoginPoll.Scanned
            "new", "1", "" -> ExtraLoginPoll.Waiting
            else -> ExtraLoginPoll.Waiting
        }
    }

    private fun sodaQrPoll(qr: ExtraQr): ExtraLoginPoll {
        val deviceJson = runCatching { JSONObject(qr.extra) }.getOrNull() ?: return ExtraLoginPoll.Failed("二维码信息无效")
        val fallbackIdentity = ensureSodaDeviceIdentity()
        val did = deviceJson.optString("did").ifBlank { fallbackIdentity.first }
        val iid = deviceJson.optString("iid").ifBlank { fallbackIdentity.second }
        val cookie = sodaQrSessionCookies[qr.token] ?: deviceJson.optString("cookie")
        val sessionBase = deviceJson.optString("sessionBase")
        val device = SodaDevice(did, iid, cookie)
        val verifyPortrait = deviceJson.optString("verifyPortrait").ifBlank { UUID.randomUUID().toString() + ".login" }
        val msToken = deviceJson.optString("msToken").ifBlank {
            parseSodaCookieMap(cookie)["xmst"].orEmpty().ifBlank { sodaNewMsToken() }
        }
        val traceId = sodaRandomHex(16)
        val query = sodaPassportQuery(did, iid, msToken, traceId)
        val isFrontier = deviceJson.optBoolean("isFrontier", false)
        val form = sodaQrPollForm(qr.token, isFrontier)
        val stub = MessageDigest.getInstance("MD5").digest(form.toByteArray())
            .joinToString("") { "%02X".format(it) }
        val builder = Request.Builder().url("https://api.qishui.com/passport/web/check_qrconnect/?$query")
            .header("User-Agent", SODA_PASSPORT_USER_AGENT)
            .header("Accept", "application/json, text/javascript")
            .header("x-tt-passport-verify-portrait", verifyPortrait)
            .header("x-tt-passport-trace-id", traceId)
            .header("x-ss-stub", stub)
            .header("Content-Type", "application/x-www-form-urlencoded")
        if (cookie.isNotBlank()) builder.header("Cookie", cookie)
        val req = builder.post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType())).build()
        noRedirectClient.newCall(req).execute().use { response ->
            val text = bodyText(response)
            val location = response.header("Location").orEmpty()
            val probe = sodaEvaluateQrResponse(
                response.code, response.headers.values("Set-Cookie"), location, text, cookie, sessionBase,
            )
            var session = probe.cookie
            if (session.isNotBlank()) sodaQrSessionCookies[qr.token] = session

            // 只认服务端确认态（status=3/confirmed/success、logged_in、session_cookie/会话字段）；
            // 其余响应（含 error_code=7）先合并且保留 Cookie，再继续轮询，避免提前拿未完成会话去校验。
            if (probe.confirmed) {
                val callback = probe.redirectUrl.ifBlank { if (response.code in 300..399) probe.location else "" }
                return finishSodaLogin(session, device, qr.token, callback)
            }
            if (probe.location.isNotBlank() && response.code in 300..399) {
                session = sodaFollowCallback(probe.location, session)
                sodaQrSessionCookies[qr.token] = session
                if (sodaHasNewSessionCookie(session, sessionBase)) {
                    return finishSodaLogin(session, device, qr.token, "")
                }
            }
            // 即使响应带 error_code=7（限流）或非 confirmed 状态，只要同包/回调已经下发新会话
            // cookie，也应该进入资料校验；校验失败会继续保留 Cookie 并在后续轮询重试，
            // 绝不能把已经从「已扫码/已确认」用户手里拿到的登录态卡在 RateLimited 里丢掉。
            if (probe.hasNewSession) {
                return finishSodaLogin(session, device, qr.token, probe.redirectUrl)
            }
            if (probe.errorCode == 2046) {
                return ExtraLoginPoll.Verification(
                    "汽水要求二次安全验证，请稍后重试或改用「导入 Cookie 登录」",
                    probe.verifyUrl,
                )
            }
            // 7 是临时限流：冷却 5 秒后继续轮询，绝不能终止；Cookie 已在上面合并保存。
            if (probe.errorCode == 7) {
                return ExtraLoginPoll.RateLimited("汽水正在确认登录，请稍候…", 5)
            }
            if (probe.errorCode == 1049 || response.code == 429 || probe.message.contains("频繁") || probe.message.contains("访问")) {
                return ExtraLoginPoll.RateLimited("汽水登录请求过于频繁，稍后继续查询登录状态…", 10)
            }
            if (probe.errorCode == 2 || probe.status in setOf("expired", "expire", "timeout", "5", "refused", "canceled", "cancelled", "4")) {
                sodaQrSessionCookies.remove(qr.token)
                sodaQrValidateAttempts.remove(qr.token)
                return ExtraLoginPoll.Expired
            }
            if (response.code in 300..399 && !probe.payloadValid) {
                return ExtraLoginPoll.Confirming
            }
            if (response.code !in 200..399) {
                return ExtraLoginPoll.Failed("汽水扫码服务异常（HTTP ${response.code}）")
            }
            if (!probe.payloadValid) return ExtraLoginPoll.Failed("扫码状态响应无效")
            if (probe.errorCode != 0) {
                return ExtraLoginPoll.Failed(probe.message.ifBlank { "汽水扫码异常（${probe.errorCode}）" })
            }
            when (probe.status) {
                "scanned", "2", "scaned" -> return ExtraLoginPoll.Scanned
                "new", "1", "" -> return ExtraLoginPoll.Waiting
            }
            return ExtraLoginPoll.Waiting
        }
    }

    private fun saveSodaSession(cookie: String) {
        val p = prefs()
        p.edit().putString("extra.soda.cookie", cookie).apply()
    }

    private fun sodaProfile(cookie: String, device: SodaDevice): ExtraAccount {
        val root = runCatching { sodaPcRequest("/luna/pc/me", cookie, device) }.getOrElse {
            throw IOException("汽水会话校验失败：${it.message ?: "网络异常"}")
        }
        val statusCode = root.optInt("status_code", 0)
        if (statusCode != 0) {
            val msg = root.str("status_info", "status_msg").ifBlank { "SODA_$statusCode" }
            throw IOException("汽水会话无效：$msg")
        }
        val data = sodaRoot(root)
        val user = data.optJSONObject("my_info") ?: data.optJSONObject("myInfo")
            ?: data.optJSONObject("user") ?: data.optJSONObject("user_info")
            ?: data.optJSONObject("userInfo") ?: data.optJSONObject("account")
            ?: data.optJSONObject("me") ?: data
        val uid = user.str("id", "user_id", "userId", "uid", "sec_uid", "open_id").ifBlank {
            data.str("user_id", "userId", "uid", "id")
        }.ifBlank { md5Upper(cookie).take(16) }
        val nickname = user.str("nickname", "nick_name", "nickName", "display_name", "name", "public_name")
            .ifBlank { data.str("nickname", "nick_name", "name") }.ifBlank { "汽水用户" }
        val avatar = sodaCover(user.optJSONObject("avatar_url") ?: user.optJSONObject("avatarUrl"))
            .ifBlank { sodaCover(user.optJSONObject("medium_avatar_url")) }
            .ifBlank { cleanAvatar(user.str("avatar", "avatar_url", "larger_avatar_url", "medium_avatar_url")) }
            .ifBlank { cleanAvatar(data.str("avatar", "avatar_url")) }
        val vipStage = user.str("vip_stage", "vipStage", "vip_level", "vipLevel", "membership_type")
            .ifBlank { data.str("vip_stage", "vipStage") }
            .ifBlank { data.optJSONObject("membership")?.str("membership_type", "vip_stage").orEmpty() }
        val vipActive = vipStage.equals("vip", true) || vipStage.equals("svip", true) ||
            user.optBoolean("is_vip", false) || user.optBoolean("isVip", false) ||
            data.optBoolean("is_vip", false) ||
            data.optJSONObject("membership")?.optBoolean("is_membership", false) == true
        val vipLabel = when {
            !vipActive && vipStage.isBlank() -> ""
            vipStage.equals("svip", true) -> "SVIP"
            vipStage.equals("vip", true) -> "VIP"
            vipActive -> "VIP"
            else -> ""
        }
        val vipExpireSec = user.optLong("vip_expire_time", user.optLong("expire_time", 0L))
            .takeIf { it > 0L }
            ?: data.optJSONObject("membership")?.optLong("expire_time", 0L)?.takeIf { it > 0L } ?: 0L
        return ExtraAccount(
            PROVIDER_SODA, uid, nickname, avatar, cookie,
            vipLabel = vipLabel,
            vipExpireAt = if (vipExpireSec > 10_000_000_000L) vipExpireSec else vipExpireSec * 1000L,
        )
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
        val json = try {
            bodianCall("ucenter/login/qrCodeStatus", listOf("qrCode" to qr.token))
        } catch (e: IOException) {
            return when (e.message) {
                "BODIAN_11027" -> ExtraLoginPoll.Scanned
                "BODIAN_11028" -> ExtraLoginPoll.Expired
                else -> ExtraLoginPoll.Failed(e.message ?: "波点扫码状态查询失败")
            }
        }
        return when (val status = json.optInt("status", -1)) {
            1 -> ExtraLoginPoll.Waiting
            2 -> ExtraLoginPoll.Expired
            3 -> {
                val data = bodianPost("ucenter/users/login", JSONObject().put("authType", 10).put("qrCode", qr.token))
                val token = data.optString("token")
                val uid = data.optString("id")
                if (token.isBlank() || uid.isBlank()) return ExtraLoginPoll.Failed("授权信息不完整")
                val user = data.optJSONObject("userInfo") ?: JSONObject()
                val avatar = listOf("avatar", "avatarUrl", "headImg", "headimg", "headImage", "pic", "image", "photo")
                    .firstNotNullOfOrNull { key -> user.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let(::normalizeImage)?.takeIf(String::isNotBlank) }
                    .orEmpty()
                val nickname = listOf("nickname", "nickName", "name", "userName")
                    .firstNotNullOfOrNull { key -> user.optString(key).takeIf { it.isNotBlank() && it != "null" } }.orEmpty()
                ExtraLoginPoll.Confirmed(ExtraAccount(PROVIDER_BODIAN, uid, nickname.ifBlank { "波点用户" }, avatar, "$uid:$token"))
            }
            else -> ExtraLoginPoll.Failed("波点扫码状态异常（$status）")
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
        val payload = json.optJSONObject("data") ?: json
        val uid = payload.str("uid", "userid").ifBlank { json.str("uid", "userid") }
        val sid = payload.str("sid").ifBlank { json.str("sid") }
        if (uid.isNotBlank() && sid.isNotBlank() && uid != "0" && sid != "0") {
            val info = json.optJSONObject("userInfo") ?: payload.optJSONObject("userInfo")
                ?: json.optJSONObject("userinfo") ?: payload.optJSONObject("userinfo") ?: JSONObject()
            val nickname = info.str("nickName", "nickname", "name", "userName")
                .ifBlank { json.str("nickname", "nickName", "name", "userName") }
            val avatar = listOf("pic120", "pic", "headImg", "headimg", "avatar", "avatarUrl", "logo")
                .firstNotNullOfOrNull { key ->
                    (info.optString(key).takeIf { it.isNotBlank() && it != "null" }
                        ?: json.optString(key).takeIf { it.isNotBlank() && it != "null" })
                        ?.let(::normalizeImage)?.takeIf(String::isNotBlank)
                }.orEmpty()
            val vip = info.optInt("vip", 0) > 0 || info.optBoolean("isVip", false)
            return ExtraLoginPoll.Confirmed(
                ExtraAccount(PROVIDER_KUWO, uid, nickname.ifBlank { "酷我用户" }, avatar, "$uid:$sid", vipLabel = if (vip) "VIP" else ""),
            )
        }
        val ret = json.optInt("ret", Int.MIN_VALUE)
        return when (ret) {
            1001 -> {
                val scan = runCatching { JSONObject(kuwoText("https://i.kuwo.cn/qrlogin/check/checkScan/${qr.token}")) }.getOrNull()
                if (scan != null && scan.optInt("ret", -1) == 0 && scan.optString("token") == qr.token) return ExtraLoginPoll.Scanned
                val cancel = runCatching { JSONObject(kuwoText("https://i.kuwo.cn/qrlogin/check/checkCancel/${qr.token}")) }.getOrNull()
                if (cancel != null && cancel.optInt("ret", -1) == 0 && cancel.optString("token") == qr.token) return ExtraLoginPoll.Expired
                ExtraLoginPoll.Waiting
            }
            1002 -> ExtraLoginPoll.Scanned
            1003, 1004, -1 -> ExtraLoginPoll.Expired
            else -> ExtraLoginPoll.Failed("酷我扫码状态异常（$ret）")
        }
    }
}