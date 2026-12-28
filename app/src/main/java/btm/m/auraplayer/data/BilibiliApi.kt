package btm.m.auraplayer.data

import android.util.Log
import btm.m.auraplayer.lyrics.LyricLine
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Base64
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Provider id stored on [Song.provider] / [CloudPlaylist.provider]. */
const val PROVIDER_BILIBILI = "bilibili"

val Song.isBilibili: Boolean get() = cloud && provider == PROVIDER_BILIBILI

/** Bilibili 视频 BV 号（aura://bilibili/<bvid>/<cid>）。 */
val Song.bilibiliBvid: String
    get() = uri.substringAfter("aura://bilibili/", "").substringBefore('?').substringBefore('/').trim()

/** 当前分P的 cid；搜索结果/收藏夹里尚未解析时为 0。 */
val Song.bilibiliCid: Long
    get() = uri.substringBefore('?').substringAfterLast('/').toLongOrNull() ?: 0L

data class BilibiliPage(
    val cid: Long,
    val page: Int,
    val title: String,
    val durationMs: Long,
)

data class BilibiliVideo(
    val bvid: String,
    val aid: Long,
    val cid: Long,
    val title: String,
    val up: String,
    val upMid: Long,
    val upFace: String = "",
    val cover: String,
    val durationMs: Long,
    val description: String = "",
    val pages: List<BilibiliPage> = emptyList(),
    val pubdate: Long = 0L,
    val tname: String = "",
)

data class BilibiliPlayStream(
    val audioUrl: String,
    val videoUrl: String? = null,
    val audioId: Int = 0,
    val audioCodec: String = "",
    val videoCodec: String = "",
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val durationMs: Long = 0L,
)

data class BilibiliAccount(val mid: Long, val nickname: String, val avatar: String)

data class BilibiliLoginQr(val key: String, val url: String)

sealed interface BilibiliQrState {
    data object Waiting : BilibiliQrState
    data object Scanned : BilibiliQrState
    data class Confirmed(val cookie: String, val account: BilibiliAccount?) : BilibiliQrState
    data object Expired : BilibiliQrState
    data class Failed(val message: String) : BilibiliQrState
}

data class BilibiliVideoPage(
    val items: List<BilibiliVideo>,
    val hasMore: Boolean,
    val total: Int = 0,
)

data class BilibiliFavoritePage(
    val items: List<Song>,
    val hasMore: Boolean,
    val total: Int = 0,
)

data class BilibiliFolderImportResult(
    val folder: CloudPlaylist,
    val sourceTitle: String,
    val total: Int,
    val added: Int,
)

private val BILIBILI_FOLDER_ID_URL = Regex("""(?:[?&]fid=|/detail/ml|/favlist\?fid=)(\d+)""")
private val BILIBILI_BV_REGEX = Regex("""BV[0-9A-Za-z]{8,}""")

/** 从 B 站收藏夹分享链接/纯 ID 中解析收藏夹 media_id；不是收藏夹链接时返回 0。 */
internal fun parseBilibiliFolderId(input: String): Long {
    val text = input.trim()
    if (text.isEmpty()) return 0L
    val match = BILIBILI_FOLDER_ID_URL.find(text)
    if (match != null) return match.groupValues[1].toLongOrNull()?.takeIf { it > 0L } ?: 0L
    return text.toLongOrNull()?.takeIf { it > 0L && !text.contains("BV", ignoreCase = true) } ?: 0L
}

/** 提取文本中的所有 BV 号（去重）。 */
internal fun parseBilibiliBvids(input: String): List<String> =
    BILIBILI_BV_REGEX.findAll(input).map { it.value }.distinct().toList()

/** Standard Bilibili WBI signing (wts + mixin-key MD5). */
internal object BilibiliWbi {
    private val mixinKeyEncTab = intArrayOf(
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
        27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
    )
    private val chrFilter = Regex("[!'()*]")

    fun fileName(url: String): String =
        url.substringAfterLast('/').substringBeforeLast('.', url.substringAfterLast('/'))

    fun mixinKey(imgUrl: String, subUrl: String): String {
        val orig = fileName(imgUrl) + fileName(subUrl)
        if (orig.length < 64) return ""
        return buildString(32) { mixinKeyEncTab.forEach { append(orig[it]) } }
    }

    fun encode(value: String): String =
        URLEncoder.encode(value.replace(chrFilter, ""), "UTF-8")
            .replace("+", "%20")
            .replace("*", "%2A")
            .replace("%7E", "~")

    fun sign(params: Map<String, String>, mixinKey: String, wts: Long): Map<String, String> {
        val signed = LinkedHashMap<String, String>(params.size + 2)
        signed.putAll(params)
        signed["wts"] = wts.toString()
        if (mixinKey.length != 32) return signed
        val query = signed.keys.sorted().joinToString("&") { key ->
            "${encode(key)}=${encode(signed.getValue(key))}"
        }
        signed["w_rid"] = md5(query + mixinKey)
        return signed
    }

    fun md5(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}

/**
 * Bilibili UGC (投稿视频) Web API client.
 *
 * API 协议字段参考 PiliPlus（GPLv3）与 Bilibili 公开 Web 接口；本文件为 AliveSmusic 的独立 Kotlin 实现。
 */
class BilibiliApi(
    private val cookieProvider: () -> String,
    private val client: OkHttpClient = CloudHttpClient.media,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private val apiBase = "https://api.bilibili.com"
    private val passportBase = "https://passport.bilibili.com"

    @Volatile private var mixinKeyCache: String = ""
    @Volatile private var mixinKeyDay: String = ""
    @Volatile private var mixinKeyFailAt: Long = 0L
    @Volatile private var buvid3: String = ""
    @Volatile private var buvid4: String = ""
    @Volatile private var buvidFetchedAt: Long = 0L

    private val playCache = ConcurrentHashMap<String, Pair<Long, BilibiliPlayStream>>()
    private val playLocks = ConcurrentHashMap<String, Any>()
    private val cidCache = ConcurrentHashMap<String, Long>()
    private val cidLocks = ConcurrentHashMap<String, Any>()
    private val detailCache = ConcurrentHashMap<String, Pair<Long, BilibiliVideo>>()
    private val lyricCache = ConcurrentHashMap<String, Pair<Long, List<LyricLine>>>()

    fun clearCaches() {
        playCache.clear()
        playLocks.clear()
        cidCache.clear()
        cidLocks.clear()
        detailCache.clear()
        lyricCache.clear()
        mixinKeyCache = ""
        mixinKeyDay = ""
    }

    // ---------------------------------------------------------------------
    // HTTP core
    // ---------------------------------------------------------------------

    private fun rawRequestBuilder(
        url: String,
        params: Map<String, String> = emptyMap(),
        cookie: String = "",
        userAgent: String = BILIBILI_USER_AGENT,
        passportStyle: Boolean = false,
    ): Request.Builder {
        val builder = url.toHttpUrl().newBuilder()
        params.forEach { (key, value) -> builder.addQueryParameter(key, value) }
        val request = Request.Builder()
            .url(builder.build())
            .header("User-Agent", userAgent)
            .header("Accept", "application/json, text/plain, */*")
        if (!passportStyle) {
            request.header("Accept-Language", BILIBILI_ACCEPT_LANGUAGE)
            request.header("Referer", BILIBILI_REFERER)
            request.header("Origin", BILIBILI_ORIGIN)
        }
        if (cookie.isNotBlank()) request.header("Cookie", cookie)
        return request
    }

    /**
     * B 站大量 Web 接口会校验 buvid3/buvid4 风控指纹；仅带 SESSDATA 登录 cookie 时，
     * 收藏夹等接口可能返回 data:null 或直接风控。这里在首次需要时匿名申请一组设备指纹并拼接到请求 cookie。
     * 登录接口本身（passport）不附加 buvid，避免影响扫码轮询的 Set-Cookie。
     */
    private fun ensureBuvidCookie(cookie: String): String {
        if (cookie.contains("buvid3=")) return cookie
        val now = nowMs()
        if (buvid3.isBlank() || now - buvidFetchedAt > BUViD_TTL_MS) {
            synchronized(this) {
                if (buvid3.isBlank() || nowMs() - buvidFetchedAt > BUViD_TTL_MS) {
                    val data = runCatching {
                        val raw = rawRequestBuilder("$apiBase/x/frontend/finger/spi").get().build()
                        client.newCall(raw).execute().use { response ->
                            if (!response.isSuccessful) return@use null
                            parseJsonResponse(response).optJSONObject("data")
                        }
                    }.getOrNull()
                    val b3 = data?.optString("b_3").orEmpty()
                    val b4 = data?.optString("b_4").orEmpty()
                    if (b3.isNotBlank()) {
                        buvid3 = b3
                        buvid4 = b4
                        buvidFetchedAt = nowMs()
                    }
                }
            }
        }
        if (buvid3.isBlank()) return cookie
        return buildString {
            if (cookie.isNotBlank()) {
                append(cookie)
                append("; ")
            }
            append("buvid3=").append(buvid3)
            if (buvid4.isNotBlank()) append("; buvid4=").append(buvid4)
            if (!cookie.contains("b_nut=")) append("; b_nut=").append((now / 1000L).toString())
        }
    }

    private fun requestBuilder(
        url: String,
        params: Map<String, String> = emptyMap(),
        cookieOverride: String? = null,
    ): Request.Builder {
        val cookie = cookieOverride ?: cookieProvider()
        return rawRequestBuilder(url, params, ensureBuvidCookie(cookie))
    }

    private fun parseJsonResponse(response: okhttp3.Response): JSONObject {
        if (!response.isSuccessful) throw IOException("BILIBILI_HTTP_${response.code}")
        val body = response.body?.string().orEmpty()
        if (body.isBlank()) throw IOException("BILIBILI_EMPTY_RESPONSE")
        return try {
            JSONObject(body)
        } catch (_: Throwable) {
            throw IOException("BILIBILI_BAD_JSON")
        }
    }

    private fun getJson(
        url: String,
        params: Map<String, String> = emptyMap(),
        cookieOverride: String? = null,
    ): JSONObject {
        val request = requestBuilder(url, params, cookieOverride).get().build()
        client.newCall(request).execute().use { response -> return parseJsonResponse(response) }
    }

    internal fun csrfFromCookie(cookie: String): String =
        cookie.split(';').asSequence().map { it.trim() }
            .firstOrNull { it.startsWith("bili_jct=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }
            ?: throw IOException("BILIBILI_CSRF_MISSING")

    private fun postFormJson(
        url: String,
        fields: Map<String, String>,
        cookieOverride: String? = null,
    ): JSONObject {
        val cookie = ensureBuvidCookie(cookieOverride ?: cookieProvider())
        val csrf = csrfFromCookie(cookie)
        val form = FormBody.Builder()
            .apply {
                fields.forEach { (key, value) -> add(key, value) }
                add("csrf", csrf)
            }
            .build()
        val request = rawRequestBuilder(url, cookie = cookie).post(form).build()
        client.newCall(request).execute().use { response -> return parseJsonResponse(response) }
    }

    private fun requireOk(json: JSONObject, what: String): JSONObject {
        val code = json.optInt("code", -1)
        if (code != 0) {
            val message = json.optString("message").ifBlank { json.optString("msg") }.ifBlank { "BILIBILI_ERROR_$code" }
            throw IOException("$what: $message ($code)")
        }
        return json.optJSONObject("data") ?: JSONObject()
    }

    private fun wbiMixinKey(forceRefresh: Boolean = false): String {
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMs()))
        val cached = mixinKeyCache
        if (!forceRefresh && cached.isNotEmpty() && day == mixinKeyDay) return cached
        val now = nowMs()
        if (!forceRefresh && now - mixinKeyFailAt in 0 until 60_000L) return ""
        try {
            val json = getJson("$apiBase/x/web-interface/nav")
            val data = json.optJSONObject("data") ?: JSONObject()
            val wbi = data.optJSONObject("wbi_img") ?: JSONObject()
            val key = BilibiliWbi.mixinKey(wbi.optString("img_url"), wbi.optString("sub_url"))
            if (key.length == 32) {
                mixinKeyCache = key
                mixinKeyDay = day
                mixinKeyFailAt = 0L
                return key
            }
        } catch (e: Throwable) {
            Log.w(TAG, "wbi keys unavailable: ${e.message}")
        }
        mixinKeyFailAt = now
        return ""
    }

    private fun signed(params: Map<String, String>): Map<String, String> {
        val mixin = wbiMixinKey()
        return BilibiliWbi.sign(params, mixin, nowMs() / 1000L)
    }

    // ---------------------------------------------------------------------
    // Account / QR login
    // ---------------------------------------------------------------------

    fun generateLoginQr(): BilibiliLoginQr {
        val data = requireOk(getJson("$passportBase/x/passport-login/web/qrcode/generate"), "bili_qr")
        val url = data.optString("url")
        val key = data.optString("qrcode_key")
        if (url.isBlank() || key.isBlank()) throw IOException("BILIBILI_QR_EMPTY")
        return BilibiliLoginQr(key = key, url = url)
    }

    fun pollLoginQr(qrcodeKey: String): BilibiliQrState {
        // 对齐 BBPlayer：二维码轮询使用 BiliApp UA，且不附带 Web Origin/Referer，避免 Passport 接口返回异常 Set-Cookie。
        val response = client.newCall(
            rawRequestBuilder(
                "$passportBase/x/passport-login/web/qrcode/poll",
                mapOf("qrcode_key" to qrcodeKey),
                userAgent = BILIBILI_PASSPORT_USER_AGENT,
                passportStyle = true,
            ).get().build(),
        ).execute()
        val body: String
        val setCookies: List<String>
        response.use {
            if (!it.isSuccessful) return BilibiliQrState.Failed("HTTP ${it.code}")
            body = it.body?.string().orEmpty()
            setCookies = it.headers.values("Set-Cookie")
        }
        val json = runCatching { JSONObject(body) }.getOrNull()
            ?: return BilibiliQrState.Failed("二维码响应解析失败")
        if (json.optInt("code", -1) != 0) {
            return BilibiliQrState.Failed(json.optString("message").ifBlank { "二维码请求失败" })
        }
        val data = json.optJSONObject("data") ?: JSONObject()
        return when (data.optInt("code", -1)) {
            86101 -> BilibiliQrState.Waiting
            86090 -> BilibiliQrState.Scanned
            86038 -> BilibiliQrState.Expired
            0 -> {
                val cookie = cookieFromLoginResponse(setCookies, data.optString("url"))
                if (cookie.isBlank()) return BilibiliQrState.Failed("登录成功但未获取到 Cookie")
                mixinKeyCache = ""
                mixinKeyDay = ""
                val account = runCatching { accountFromNav(cookie) }.getOrNull()
                BilibiliQrState.Confirmed(cookie, account)
            }
            else -> BilibiliQrState.Failed(data.optString("message").ifBlank { "二维码状态 ${data.optInt("code")}" })
        }
    }

    private fun cookieFromLoginResponse(setCookies: List<String>, redirectUrl: String): String {
        val values = LinkedHashMap<String, String>()
        setCookies.forEach { raw ->
            val pair = raw.substringBefore(';').trim()
            val name = pair.substringBefore('=', "")
            val value = pair.substringAfter('=', "")
            if (name.isNotBlank() && value.isNotBlank()) values[name] = value
        }
        // 登录成功时部分客户端环境读不到 Set-Cookie，从 data.url 的 query 里再兜底解析一次。
        val query = redirectUrl.substringAfter('?', "")
        if (query.isNotBlank()) {
            query.split('&').forEach { part ->
                val name = part.substringBefore('=', "")
                val value = part.substringAfter('=', "")
                if (name.isNotBlank() && value.isNotBlank() && name !in values) values[name] = value
            }
        }
        // 保留全部登录 Set-Cookie（含 buvid3/buvid4/b_nut 等设备指纹），与 BBPlayer 行为一致；
        // 之前只挑 5 个字段会丢掉后续收藏夹接口依赖的 Cookie。
        val ordered = listOf("SESSDATA", "bili_jct", "DedeUserID", "DedeUserID__ckMd5", "sid")
        val parts = ArrayList<String>()
        ordered.forEach { name -> values[name]?.let { parts += "$name=$it" } }
        values.forEach { (name, value) ->
            if (name !in ordered) parts += "$name=$value"
        }
        return parts.joinToString("; ")
    }

    fun accountFromNav(cookieOverride: String? = null): BilibiliAccount? {
        val json = getJson("$apiBase/x/web-interface/nav", cookieOverride = cookieOverride)
        val data = json.optJSONObject("data") ?: return null
        val isLogin = data.optBoolean("isLogin", false) || (json.optInt("code", -1) == 0 && data.optLong("mid", 0L) > 0L)
        if (!isLogin) return null
        val mid = data.optLong("mid", 0L)
        if (mid <= 0L) return null
        return BilibiliAccount(
            mid = mid,
            nickname = data.optString("uname").ifBlank { "Bilibili $mid" },
            avatar = normalizeImageUrl(data.optString("face")),
        )
    }

    fun fetchAccount(mid: Long, fallbackName: String, fallbackAvatar: String): BilibiliAccount? {
        val account = runCatching { accountFromNav() }.getOrNull()
        if (account != null) return account
        return if (mid > 0L) BilibiliAccount(mid, fallbackName.ifBlank { "Bilibili $mid" }, fallbackAvatar) else null
    }

    // ---------------------------------------------------------------------
    // Search / popular / video detail
    // ---------------------------------------------------------------------

    fun searchVideos(keyword: String, page: Int = 1, pageSize: Int = 20): BilibiliVideoPage {
        val query = keyword.trim()
        if (query.isEmpty()) return BilibiliVideoPage(emptyList(), false, 0)
        val params = signed(
            mapOf(
                "search_type" to "video",
                "keyword" to query,
                "page" to page.coerceAtLeast(1).toString(),
                "page_size" to pageSize.coerceIn(1, 50).toString(),
                "platform" to "pc",
                "web_location" to "1430654",
            ),
        )
        var json = getJson("$apiBase/x/web-interface/wbi/search/type", params)
        // WBI 偶发失败时退回旧接口（实测当前仍可用），避免直接空结果。
        if (json.optInt("code", -1) != 0 && params["w_rid"] != null) {
            json = getJson(
                "$apiBase/x/web-interface/search/type",
                mapOf(
                    "search_type" to "video",
                    "keyword" to query,
                    "page" to page.coerceAtLeast(1).toString(),
                    "page_size" to pageSize.coerceIn(1, 50).toString(),
                ),
            )
        }
        val data = requireOk(json, "bili_search")
        val array = data.optJSONArray("result") ?: JSONArray()
        val items = ArrayList<BilibiliVideo>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val bvid = o.optString("bvid")
            if (!bvid.startsWith("BV")) continue
            val type = o.optString("type")
            if (type.isNotBlank() && type != "video") continue
            val title = cleanTitle(o.optString("title"))
            if (title.isBlank()) continue
            items += BilibiliVideo(
                bvid = bvid,
                aid = o.optLong("aid", 0L),
                cid = 0L,
                title = title,
                up = o.optString("author").ifBlank { "未知UP主" },
                upMid = o.optLong("mid", 0L),
                cover = normalizeImageUrl(o.optString("pic")),
                durationMs = parseDurationText(o.optString("duration")),
                description = cleanDescription(o.optString("description")),
                pages = emptyList(),
                pubdate = o.optLong("pubdate", 0L),
                tname = o.optString("typename").ifBlank { o.optString("tname") },
            )
        }
        val numPages = data.optInt("numPages", 0)
        val numResults = data.optInt("numResults", 0)
        val hasMore = if (numPages > 0) page < numPages else items.size >= pageSize
        return BilibiliVideoPage(items, hasMore && items.isNotEmpty(), numResults)
    }

    fun popular(page: Int = 1, pageSize: Int = 20): BilibiliVideoPage {
        val data = requireOk(
            getJson("$apiBase/x/web-interface/popular", mapOf("pn" to page.coerceAtLeast(1).toString(), "ps" to pageSize.coerceIn(1, 50).toString())),
            "bili_popular",
        )
        val items = parseVideoList(data)
        val noMore = data.optBoolean("no_more", false)
        return BilibiliVideoPage(items, hasMore = !noMore && items.size >= pageSize, total = 0)
    }

    /** 全站排行榜（rid=0 / type=all），需带匿名 buvid3/buvid4 指纹，否则容易返回 -352。 */
    fun rankingVideos(): BilibiliVideoPage {
        val data = requireOk(
            getJson("$apiBase/x/web-interface/ranking/v2", mapOf("rid" to "0", "type" to "all")),
            "bili_ranking",
        )
        val items = parseVideoList(data)
        return BilibiliVideoPage(items, hasMore = false, total = items.size)
    }

    /** 入站必刷（popular/precious），公开接口，一次返回完整榜单。 */
    fun preciousVideos(): BilibiliVideoPage {
        val data = requireOk(
            getJson("$apiBase/x/web-interface/popular/precious", mapOf("page_size" to "100", "page" to "1")),
            "bili_precious",
        )
        val items = parseVideoList(data)
        return BilibiliVideoPage(items, hasMore = false, total = items.size)
    }

    /** 热门 / 排行榜 / 入站必刷共用同一套视频条目结构（owner + stat 等字段一致）。 */
    private fun parseVideoList(data: JSONObject): List<BilibiliVideo> {
        val array = data.optJSONArray("list") ?: JSONArray()
        val items = ArrayList<BilibiliVideo>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val bvid = o.optString("bvid")
            if (!bvid.startsWith("BV")) continue
            val title = cleanTitle(o.optString("title"))
            if (title.isBlank()) continue
            val owner = o.optJSONObject("owner") ?: JSONObject()
            items += BilibiliVideo(
                bvid = bvid,
                aid = o.optLong("aid", 0L),
                cid = o.optLong("cid", 0L),
                title = title,
                up = owner.optString("name").ifBlank { "未知UP主" },
                upMid = owner.optLong("mid", 0L),
                upFace = normalizeImageUrl(owner.optString("face")),
                cover = normalizeImageUrl(o.optString("pic")),
                durationMs = (o.optLong("duration", 0L) * 1000L).coerceAtLeast(0L),
                description = cleanDescription(o.optString("desc")),
                pages = emptyList(),
                pubdate = o.optLong("pubdate", 0L),
                tname = o.optString("tname").ifBlank { o.optString("typename") },
            )
        }
        return items
    }

    fun videoDetail(bvid: String, forceRefresh: Boolean = false): BilibiliVideo {
        val key = bvid.trim()
        if (key.isBlank()) throw IOException("BILIBILI_BAD_BVID")
        val now = nowMs()
        if (!forceRefresh) {
            detailCache[key]?.takeIf { now - it.first < DETAIL_TTL_MS }?.let { return it.second }
        }
        val data = requireOk(getJson("$apiBase/x/web-interface/view", mapOf("bvid" to key)), "bili_view")
        val owner = data.optJSONObject("owner") ?: JSONObject()
        val videoCid = data.optLong("cid", 0L)
        val totalDuration = data.optLong("duration", 0L) * 1000L
        val pages = ArrayList<BilibiliPage>()
        data.optJSONArray("pages")?.let { arr ->
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val cid = p.optLong("cid", 0L)
                if (cid <= 0L) continue
                pages += BilibiliPage(
                    cid = cid,
                    page = p.optInt("page", pages.size + 1),
                    title = cleanTitle(p.optString("part")).ifBlank { "P${pages.size + 1}" },
                    durationMs = p.optLong("duration", 0L) * 1000L,
                )
            }
        }
        if (pages.isEmpty() && videoCid > 0L) {
            pages += BilibiliPage(videoCid, 1, cleanTitle(data.optString("title")), totalDuration)
        }
        val video = BilibiliVideo(
            bvid = data.optString("bvid").ifBlank { key },
            aid = data.optLong("aid", 0L),
            cid = videoCid.takeIf { it > 0L } ?: pages.firstOrNull()?.cid ?: 0L,
            title = cleanTitle(data.optString("title")).ifBlank { key },
            up = owner.optString("name").ifBlank { "未知UP主" },
            upMid = owner.optLong("mid", 0L),
            upFace = normalizeImageUrl(owner.optString("face")),
            cover = normalizeImageUrl(data.optString("pic")),
            durationMs = totalDuration.takeIf { it > 0L } ?: pages.firstOrNull()?.durationMs ?: 0L,
            description = cleanDescription(data.optString("desc")),
            pages = pages,
            pubdate = data.optLong("pubdate", 0L),
        )
        detailCache[key] = now to video
        trimCache(detailCache, 48)
        return video
    }

    fun toSong(video: BilibiliVideo, page: BilibiliPage? = null): Song {
        val pages = video.pages
        val selected = page ?: pages.firstOrNull()
        val cid = selected?.cid ?: video.cid.coerceAtLeast(0L)
        val singlePage = pages.size <= 1
        val baseTitle = video.title.ifBlank { video.bvid }
        val title = if (singlePage || selected == null || selected.page <= 1) {
            baseTitle
        } else {
            val part = selected.title.trim()
            if (part.isBlank() || part == baseTitle) "$baseTitle · P${selected.page}" else "$baseTitle · P${selected.page} $part"
        }
        val duration = selected?.durationMs?.takeIf { it > 0L } ?: video.durationMs
        return Song(
            id = video.aid,
            title = title,
            artist = video.up,
            album = baseTitle,
            albumId = video.aid,
            artistId = video.upMid,
            duration = duration.coerceAtLeast(0L),
            uri = "aura://bilibili/${video.bvid}/${cid.coerceAtLeast(0L)}",
            artwork = bilibiliCoverUrl(video.cover),
            added = (video.pubdate * 1000L).takeIf { it > 0L } ?: 0L,
            track = selected?.page ?: 1,
            cloud = true,
            albumArtist = video.up,
            artists = if (video.up.isNotBlank()) listOf(SongArtist(video.upMid, video.up, video.upFace, remoteId = video.bvid)) else emptyList(),
            provider = PROVIDER_BILIBILI,
            vip = false,
            albumRemoteId = video.bvid,
        )
    }

    fun toSongs(video: BilibiliVideo): List<Song> {
        val pages = video.pages
        if (pages.size <= 1) return listOf(toSong(video, pages.firstOrNull()))
        return pages.map { page -> toSong(video, page) }
    }

    // ---------------------------------------------------------------------
    // Favorites (requires login cookie + mid)
    // ---------------------------------------------------------------------

    private fun parseFavoriteFolder(o: JSONObject, fallbackMid: Long = 0L): CloudPlaylist? {
        val mediaId = o.optLong("id", 0L).takeIf { it > 0L } ?: o.optLong("fid", 0L)
        if (mediaId <= 0L) return null
        return CloudPlaylist(
            id = mediaId,
            name = o.optString("title").ifBlank { "收藏夹 $mediaId" },
            count = o.optInt("media_count", 0),
            artwork = normalizeImageUrl(o.optString("cover")),
            creatorId = o.optLong("mid", 0L).takeIf { it > 0L } ?: fallbackMid,
            provider = PROVIDER_BILIBILI,
            remoteId = mediaId.toString(),
        )
    }

    fun favoriteFolders(mid: Long): List<CloudPlaylist> {
        if (mid <= 0L) throw IOException("BILIBILI_LOGIN_REQUIRED")
        // 对齐 BBPlayer：created/list-all 只传 up_mid，额外的 type/web_location 参数在部分账号上会触发空 data。
        val json = getJson(
            "$apiBase/x/v3/fav/folder/created/list-all",
            mapOf("up_mid" to mid.toString()),
        )
        val code = json.optInt("code", -1)
        if (code == -101) throw IOException("BILIBILI_LOGIN_EXPIRED")
        if (code != 0) {
            val message = json.optString("message").ifBlank { "BILIBILI_ERROR_$code" }
            throw IOException("bili_fav_folder: $message ($code)")
        }
        // data 为 null：可能是登录态失效被风控，或隐私设置隐藏了收藏夹；用 nav 区分，避免把过期会话显示成空收藏夹。
        if (json.isNull("data")) {
            val account = runCatching { accountFromNav() }.getOrNull()
            if (account == null) throw IOException("BILIBILI_LOGIN_EXPIRED")
            return emptyList()
        }
        val data = json.optJSONObject("data") ?: return emptyList()
        val array = data.optJSONArray("list") ?: return emptyList()
        val result = ArrayList<CloudPlaylist>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            parseFavoriteFolder(o, mid)?.let { result += it }
        }
        return result
    }

    /** 任意公开收藏夹的基本信息（用于导入前获取标题与封面）。 */
    fun favoriteFolderInfo(mediaId: Long): CloudPlaylist? {
        if (mediaId <= 0L) throw IOException("BILIBILI_BAD_FOLDER")
        val data = requireOk(
            getJson("$apiBase/x/v3/fav/folder/info", mapOf("media_id" to mediaId.toString(), "platform" to "web")),
            "bili_fav_info",
        )
        return parseFavoriteFolder(data)
    }

    /** 新建一个 B 站收藏夹（需要 bili_jct CSRF），返回新建的收藏夹。 */
    fun createFavoriteFolder(title: String, intro: String = "", privacy: Int = 0): CloudPlaylist {
        val cleanTitle = title.trim().ifBlank { throw IOException("BILIBILI_EMPTY_TITLE") }
        // B 站收藏夹标题上限 20 个字符，超出会被服务端拒绝。
        val safeTitle = cleanTitle.take(20)
        val data = requireOk(
            postFormJson(
                "$apiBase/x/v3/fav/folder/add",
                mapOf(
                    "title" to safeTitle,
                    "intro" to intro.trim(),
                    "privacy" to privacy.coerceIn(0, 1).toString(),
                    "cover" to "",
                ),
            ),
            "bili_fav_create",
        )
        val folder = parseFavoriteFolder(data)
            ?: CloudPlaylist(
                id = data.optLong("id", 0L),
                name = safeTitle,
                count = 0,
                artwork = normalizeImageUrl(data.optString("cover")),
                creatorId = data.optLong("mid", 0L),
                provider = PROVIDER_BILIBILI,
                remoteId = data.optLong("id", 0L).toString(),
            )
        if (folder.id <= 0L) throw IOException("BILIBILI_FAV_CREATE_EMPTY")
        return folder
    }

    /** 批量把视频稿件（aid）加入收藏夹；B 站单次 batch-deal 上限按 20 个一组分批。 */
    fun addVideosToFavoriteFolder(folderId: Long, aids: List<Long>) {
        if (folderId <= 0L) throw IOException("BILIBILI_BAD_FOLDER")
        val valid = aids.filter { it > 0L }.distinct()
        if (valid.isEmpty()) return
        valid.chunked(20).forEach { chunk ->
            requireOk(
                postFormJson(
                    "$apiBase/x/v3/fav/resource/batch-deal",
                    mapOf(
                        "resources" to chunk.joinToString(",") { "$it:2" },
                        "add_media_ids" to folderId.toString(),
                        "del_media_ids" to "",
                    ),
                ),
                "bili_fav_add",
            )
        }
    }

    /** 读取收藏夹内的全部视频稿件 aid（按页翻完），用于复制/导入收藏夹。 */
    fun favoriteVideoAids(mediaId: Long, maxPages: Int = 50): List<Long> {
        if (mediaId <= 0L) throw IOException("BILIBILI_BAD_FOLDER")
        val result = LinkedHashSet<Long>()
        var page = 1
        while (page <= maxPages) {
            val data = requireOk(
                getJson(
                    "$apiBase/x/v3/fav/resource/list",
                    mapOf(
                        "media_id" to mediaId.toString(),
                        "pn" to page.toString(),
                        "ps" to "40",
                    ),
                ),
                "bili_fav_list",
            )
            val array = data.optJSONArray("medias") ?: JSONArray()
            var added = 0
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                if (o.optInt("type", 2) != 2 || o.optInt("attr", 0) and 1 != 0) continue
                val aid = o.optLong("id", 0L)
                if (aid > 0L && result.add(aid)) added++
            }
            if (!data.optBoolean("has_more", false) || added == 0) break
            page++
        }
        return result.toList()
    }

    fun favoriteItems(mediaId: Long, page: Int = 1, pageSize: Int = 40): BilibiliFavoritePage {
        if (mediaId <= 0L) throw IOException("BILIBILI_BAD_FOLDER")
        // 对齐 BBPlayer：只传 media_id / pn / ps=40，避免多余排序与筛选参数触发收藏夹接口异常。
        val data = requireOk(
            getJson(
                "$apiBase/x/v3/fav/resource/list",
                mapOf(
                    "media_id" to mediaId.toString(),
                    "pn" to page.coerceAtLeast(1).toString(),
                    "ps" to pageSize.coerceIn(1, 40).toString(),
                ),
            ),
            "bili_fav_list",
        )
        val array = data.optJSONArray("medias") ?: JSONArray()
        val items = ArrayList<Song>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val type = o.optInt("type", 2)
            if (type != 2) continue
            val bvid = o.optString("bvid").ifBlank { o.optString("bv_id") }
            if (!bvid.startsWith("BV")) continue
            val title = cleanTitle(o.optString("title")).ifBlank { bvid }
            val upper = o.optJSONObject("upper") ?: JSONObject()
            val upperName = upper.optString("name").ifBlank { "未知UP主" }
            val upperMid = upper.optLong("mid", 0L)
            val durationMs = o.optLong("duration", 0L) * 1000L
            val cover = normalizeImageUrl(o.optString("cover"))
            val aid = o.optLong("id", 0L)
            items += Song(
                id = aid,
                title = title,
                artist = upperName,
                album = title,
                albumId = aid,
                artistId = upperMid,
                duration = durationMs.coerceAtLeast(0L),
                uri = "aura://bilibili/$bvid/0",
                artwork = bilibiliCoverUrl(cover),
                added = o.optLong("fav_time", 0L) * 1000L,
                track = 1,
                cloud = true,
                albumArtist = upperName,
                artists = listOf(SongArtist(upperMid, upperName, normalizeImageUrl(upper.optString("face")), remoteId = bvid)),
                provider = PROVIDER_BILIBILI,
                albumRemoteId = bvid,
            )
        }
        val info = data.optJSONObject("info") ?: JSONObject()
        val total = info.optInt("media_count", 0)
        val hasMore = data.optBoolean("has_more", false)
        return BilibiliFavoritePage(items, hasMore && items.isNotEmpty(), total)
    }

    // ---------------------------------------------------------------------
    // Playback streams
    // ---------------------------------------------------------------------

    fun resolveCid(bvid: String, cid: Long): Long {
        if (cid > 0L) return cid
        if (bvid.isBlank()) return 0L
        cidCache[bvid]?.takeIf { it > 0L }?.let { return it }
        // 同一 BV 的音频与封面视频会并发解析 cid，合并成一次 view 请求。
        val lock = cidLocks.computeIfAbsent(bvid) { Any() }
        try {
            synchronized(lock) {
                cidCache[bvid]?.takeIf { it > 0L }?.let { return it }
                val detail = videoDetail(bvid)
                val resolved = detail.pages.firstOrNull()?.cid?.takeIf { it > 0L } ?: detail.cid
                if (resolved > 0L) cidCache[bvid] = resolved
                return resolved
            }
        } finally {
            cidLocks.remove(bvid, lock)
        }
    }

    fun resolveAudioBlocking(bvid: String, cid: Long): String {
        val resolvedCid = resolveCid(bvid, cid)
        if (resolvedCid <= 0L) throw IOException("BILIBILI_NO_CID")
        return playInfo(bvid, resolvedCid, forceRefresh = false).audioUrl
    }

    /** 沉浸式封面静音视频流；失败返回 null，由封面静态图兜底。 */
    fun resolveVideoBlocking(bvid: String, cid: Long): String? {
        return runCatching {
            val resolvedCid = resolveCid(bvid, cid)
            if (resolvedCid <= 0L) null else playInfo(bvid, resolvedCid, forceRefresh = false).videoUrl
        }.getOrNull()
    }

    fun playInfo(bvid: String, cid: Long, forceRefresh: Boolean = false): BilibiliPlayStream {
        if (bvid.isBlank() || cid <= 0L) throw IOException("BILIBILI_BAD_PLAY_PARAMS")
        val cacheKey = "$bvid:$cid"
        if (!forceRefresh) {
            playCache[cacheKey]?.takeIf { nowMs() - it.first < PLAY_URL_TTL_MS }?.let { return it.second }
        }
        if (forceRefresh) {
            return fetchPlayInfo(bvid, cid, cacheKey)
        }
        // 音频取源与封面视频取源并发命中同一 BV/CID 时只发一次 playurl，
        // 后到的请求等待首个请求结果，避免重复签名、重复网络往返与相互挤占带宽。
        val lock = playLocks.computeIfAbsent(cacheKey) { Any() }
        try {
            synchronized(lock) {
                playCache[cacheKey]?.takeIf { nowMs() - it.first < PLAY_URL_TTL_MS }?.let { return it.second }
                return fetchPlayInfo(bvid, cid, cacheKey)
            }
        } finally {
            playLocks.remove(cacheKey, lock)
        }
    }

    private fun fetchPlayInfo(bvid: String, cid: Long, cacheKey: String): BilibiliPlayStream {
        val dmImgStr = Base64.getEncoder().encodeToString(ByteArray(16) { 0x41 })
        val dmCoverStr = Base64.getEncoder().encodeToString(ByteArray(32) { 0x42 })
        val params = signed(
            mapOf(
                "bvid" to bvid,
                "cid" to cid.toString(),
                "qn" to "127",
                "fnval" to "4048",
                "fourk" to "1",
                "fnver" to "0",
                "try_look" to "1",
                "gaia_source" to "pre-load",
                "web_location" to "1315873",
                "platform" to "pc",
                "voice_balance" to "0",
                "dm_img_list" to "[]",
                "dm_img_str" to dmImgStr,
                "dm_cover_img_str" to dmCoverStr,
                "dm_img_inter" to "{\"ds\":[],\"wh\":[0,0,0],\"of\":[0,0,0]}",
            ),
        )
        var json = getJson("$apiBase/x/player/wbi/playurl", params)
        if (json.optInt("code", -1) != 0) {
            val fallback = getJson(
                "$apiBase/x/player/playurl",
                params.filterKeys { it != "w_rid" && it != "wts" },
            )
            if (fallback.optInt("code", -1) == 0) json = fallback
        }
        val data = requireOk(json, "bili_playurl")
        val stream = parsePlayStream(data)
        playCache[cacheKey] = nowMs() to stream
        trimCache(playCache, 64)
        return stream
    }

    private fun parsePlayStream(data: JSONObject): BilibiliPlayStream {
        val timelength = data.optLong("timelength", 0L)
        val dash = data.optJSONObject("dash")
        if (dash != null) {
            val durationMs = dash.optLong("duration", 0L).let { if (it > 0L) it * 1000L else timelength }
            val flac = dash.optJSONObject("flac")?.optJSONObject("audio")
            val standardAudio = dash.optJSONArray("audio")
            val dolbyAudio = dash.optJSONObject("dolby")?.optJSONArray("audio")
            val chosenAudio: Pair<String, JSONObject>? = run {
                val candidates = ArrayList<Pair<String, JSONObject>>()
                if (standardAudio != null) {
                    for (i in 0 until standardAudio.length()) {
                        standardAudio.optJSONObject(i)?.let { streamPair(it) }?.let { candidates += it }
                    }
                }
                // 优先 AAC：FLAC 码率与首包体积大，冷启动/切歌时要更久才出声；
                // AAC 30280 起播快且兼容性好，无 AAC 时再退回 FLAC / 其它标准轨 / 杜比。
                val aac = candidates.filter { it.second.optString("codecs").startsWith("mp4a", ignoreCase = true) }
                aac.maxByOrNull { it.second.optLong("bandwidth", 0L) }
                    ?: flac?.let(::streamPair)
                    ?: candidates.maxByOrNull { it.second.optLong("bandwidth", 0L) }
                    ?: if (dolbyAudio != null) {
                        (0 until dolbyAudio.length()).asSequence()
                            .mapNotNull { dolbyAudio.optJSONObject(it)?.let(::streamPair) }
                            .firstOrNull()
                    } else null
            }
            val audioUrl = chosenAudio?.first.orEmpty()
            val audioObj = chosenAudio?.second
            val videos = ArrayList<Pair<String, JSONObject>>()
            dash.optJSONArray("video")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let(::streamPair)?.let { videos += it }
                }
            }
            // 封面动态视频只是静音氛围层：统一限制到 720p，优先 AVC 兼容硬解，减少首帧加载与流量消耗。
            // 若服务端没有 <=720p 的候选，退回高度最小的那一档（不选 4K/8K/高码率轨）。
            val upTo720 = videos.filter { it.second.optInt("height", 0) in 1..720 }
            val cappedVideos = upTo720.ifEmpty {
                val positive = videos.filter { it.second.optInt("height", 0) in 1..Int.MAX_VALUE }
                if (positive.isNotEmpty()) {
                    val minHeight = positive.minOf { it.second.optInt("height", 0) }
                    positive.filter { it.second.optInt("height", 0) == minHeight }
                } else videos.take(1)
            }
            val avc = cappedVideos.filter { it.second.optString("codecs").startsWith("avc1", ignoreCase = true) }
            val chosenVideo = (avc.ifEmpty { cappedVideos }).maxWithOrNull(
                compareBy<Pair<String, JSONObject>> { it.second.optInt("height", 0) }
                    .thenBy { it.second.optInt("id", 0) }
                    .thenBy { it.second.optLong("bandwidth", 0L) },
            )
            if (audioUrl.isNotBlank()) {
                return BilibiliPlayStream(
                    audioUrl = audioUrl,
                    videoUrl = chosenVideo?.first,
                    audioId = audioObj?.optInt("id", 0) ?: 0,
                    audioCodec = audioObj?.optString("codecs").orEmpty(),
                    videoCodec = chosenVideo?.second?.optString("codecs").orEmpty(),
                    videoWidth = chosenVideo?.second?.optInt("width", 0) ?: 0,
                    videoHeight = chosenVideo?.second?.optInt("height", 0) ?: 0,
                    durationMs = durationMs,
                )
            }
        }
        // 没有 DASH 时退回 durl（音视频合并 mp4），ExoPlayer 可只播音轨，封面视频也可复用同一直链。
        val durl = data.optJSONArray("durl")
        val firstDurl = durl?.optJSONObject(0)
        val durlUrl = firstDurl?.let { streamPair(it)?.first }.orEmpty()
        if (durlUrl.isNotBlank()) {
            val lengthMs = if (timelength > 0L) timelength else firstDurl?.optLong("length", 0L) ?: 0L
            return BilibiliPlayStream(
                audioUrl = durlUrl,
                videoUrl = durlUrl,
                audioCodec = "durl",
                videoCodec = "durl",
                durationMs = lengthMs,
            )
        }
        throw IOException("BILIBILI_NO_STREAM")
    }

    private fun streamPair(o: JSONObject): Pair<String, JSONObject>? {
        val url = o.optString("baseUrl").ifBlank { o.optString("base_url") }
            .ifBlank { o.optString("url") }
            .let(::normalizeHttpUrl)
        if (url.isNotBlank()) return url to o
        val backups = o.optJSONArray("backupUrl") ?: o.optJSONArray("backup_url")
        if (backups != null) {
            for (i in 0 until backups.length()) {
                val u = normalizeHttpUrl(backups.optString(i))
                if (u.isNotBlank()) return u to o
            }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Subtitles -> LyricLine
    // ---------------------------------------------------------------------

    fun fetchLyrics(song: Song): List<LyricLine> {
        if (!song.isBilibili) return emptyList()
        val bvid = song.bilibiliBvid
        if (bvid.isBlank()) return emptyList()
        return runCatching {
            val cid = resolveCid(bvid, song.bilibiliCid)
            if (cid <= 0L) return emptyList()
            val key = "$bvid:$cid"
            val now = nowMs()
            lyricCache[key]?.let { (savedAt, lines) ->
                val ttl = if (lines.isEmpty()) EMPTY_LYRIC_TTL_MS else LYRIC_TTL_MS
                if (now - savedAt < ttl) return lines
            }
            val subtitles = playerSubtitles(bvid, cid)
            val lines = pickSubtitleLines(subtitles)
            lyricCache[key] = now to lines
            trimCache(lyricCache, 64)
            lines
        }.getOrElse { error ->
            Log.w(TAG, "subtitle fetch failed for $bvid: ${error.message}")
            emptyList()
        }
    }

    private data class BilibiliSubtitle(val lan: String, val lanDoc: String, val url: String, val isAi: Boolean) {
        val isChinese: Boolean
            get() = lan.contains("zh", ignoreCase = true) || lanDoc.contains("中文") ||
                lanDoc.contains("简体") || lanDoc.contains("繁体") || lanDoc.contains("國語") || lanDoc.contains("粤語")
    }

    private fun playerSubtitles(bvid: String, cid: Long): List<BilibiliSubtitle> {
        val wbiParams = signed(mapOf("bvid" to bvid, "cid" to cid.toString()))
        var json = getJson("$apiBase/x/player/wbi/v2", wbiParams)
        if (json.optInt("code", -1) != 0) {
            json = getJson("$apiBase/x/player/v2", mapOf("bvid" to bvid, "cid" to cid.toString()))
        }
        if (json.optInt("code", -1) != 0) return emptyList()
        val data = json.optJSONObject("data") ?: return emptyList()
        val array = data.optJSONObject("subtitle")?.optJSONArray("subtitles") ?: return emptyList()
        val result = ArrayList<BilibiliSubtitle>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val rawUrl = o.optString("subtitle_url")
            if (rawUrl.isBlank()) continue
            val type = o.optInt("type", 0)
            result += BilibiliSubtitle(
                lan = o.optString("lan"),
                lanDoc = o.optString("lan_doc"),
                url = normalizeHttpUrl(if (rawUrl.startsWith("//")) "https:$rawUrl" else rawUrl),
                isAi = type == 1,
            )
        }
        return result
    }

    private fun pickSubtitleLines(subtitles: List<BilibiliSubtitle>): List<LyricLine> {
        if (subtitles.isEmpty()) return emptyList()
        val sorted = subtitles.filter { it.url.isNotBlank() }.sortedWith(
            compareBy<BilibiliSubtitle>(
                { if (it.isChinese) 0 else 1 },
                { if (it.isAi) 1 else 0 },
                { when (it.lan.lowercase(Locale.US)) {
                    "zh-hans", "zh-cn", "ai-zh" -> 0
                    else -> if (it.lan.contains("zh", ignoreCase = true)) 1 else 2
                } },
                { it.lan },
            ),
        )
        for (subtitle in sorted.take(4)) {
            val lines = runCatching { downloadSubtitle(subtitle.url) }.getOrNull().orEmpty()
            if (lines.isNotEmpty()) return lines
        }
        return emptyList()
    }

    private fun downloadSubtitle(url: String): List<LyricLine> {
        val request = requestBuilder(url).get().build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val body = response.body?.string().orEmpty()
            if (body.isBlank()) return emptyList()
            return parseSubtitleJson(body)
        }
    }

    private fun parseSubtitleJson(body: String): List<LyricLine> {
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return emptyList()
        val array = json.optJSONArray("body") ?: return emptyList()
        val lines = ArrayList<LyricLine>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val content = o.optString("content").trim()
            if (content.isBlank()) continue
            val fromSec = o.optDouble("from", -1.0)
            if (fromSec.isNaN() || fromSec < 0.0) continue
            val toSec = o.optDouble("to", fromSec)
            val start = (fromSec * 1000.0).toLong().coerceAtLeast(0L)
            val end = (toSec * 1000.0).toLong().let { if (it <= start) start + MIN_LINE_MS else it }
            lines += LyricLine(content, null, null, start.toInt(), end.toInt(), false, null, null, null)
        }
        return lines
    }

    private fun <K, V> trimCache(cache: ConcurrentHashMap<K, V>, max: Int) {
        if (cache.size <= max) return
        cache.keys.asSequence().take(cache.size - max).toList().forEach { cache.remove(it) }
    }

    companion object {
        private const val TAG = "AuraBilibili"
        const val BILIBILI_REFERER = "https://www.bilibili.com/"
        const val BILIBILI_ORIGIN = "https://www.bilibili.com"
        const val BILIBILI_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36"
        const val BILIBILI_ACCEPT_LANGUAGE = "zh-CN,zh;q=0.9,en;q=0.8"
        const val BILIBILI_PASSPORT_USER_AGENT =
            "Mozilla/5.0 (iPhone; CPU iPhone OS 14_0_1 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 BiliApp/6.66.0"
        private const val PLAY_URL_TTL_MS = 10 * 60 * 1000L
        private const val BUViD_TTL_MS = 6 * 60 * 60 * 1000L
        private const val DETAIL_TTL_MS = 5 * 60 * 1000L
        private const val LYRIC_TTL_MS = 6 * 60 * 60 * 1000L
        private const val EMPTY_LYRIC_TTL_MS = 2 * 60 * 1000L
        private const val MIN_LINE_MS = 150

        internal fun normalizeHttpUrl(raw: String): String {
            val trimmed = raw.trim()
            return when {
                trimmed.isEmpty() -> ""
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.startsWith("http://") -> "https://" + trimmed.removePrefix("http://")
                else -> trimmed
            }
        }

        internal fun normalizeImageUrl(raw: String): String = normalizeHttpUrl(raw)

        /** 封面列表统一压到 960x540 webp，避免整张 1080P 原图进列表；播放页仍足够清晰。 */
        internal fun bilibiliCoverUrl(raw: String, width: Int = 960): String {
            val normalized = normalizeImageUrl(raw)
            if (normalized.isEmpty()) return ""
            if (!normalized.contains("hdslb.com") || normalized.contains("@")) return normalized
            val height = (width * 9 / 16).coerceAtLeast(1)
            return "$normalized@${width}w_${height}h_1c.webp"
        }

        internal fun cleanTitle(raw: String): String {
            val withoutTags = raw.replace(Regex("<[^>]*>"), "")
            return withoutTags
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&#x27;", "'")
                .replace("&nbsp;", " ")
                .replace("\u200b", "")
                .replace("\u200c", "")
                .replace("\u200d", "")
                .trim()
        }

        private fun cleanDescription(raw: String): String =
            cleanTitle(raw).takeUnless { it == "-" }.orEmpty()

        internal fun parseDurationText(raw: String): Long {
            val text = raw.trim()
            if (text.isEmpty()) return 0L
            if (!text.contains(':')) return (text.toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1000L
            val parts = text.split(':').mapNotNull { it.trim().toLongOrNull() }
            if (parts.isEmpty()) return 0L
            var seconds = 0L
            parts.forEach { seconds = seconds * 60L + it }
            return seconds * 1000L
        }
    }
}

/** 保留给 UI 的统一格式化：秒 -> mm:ss / h:mm:ss。 */
internal fun formatBilibiliDuration(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}