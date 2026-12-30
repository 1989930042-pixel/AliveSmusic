package btm.m.auraplayer.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.size.Dimension
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Network classification and shared HTTP clients for cloud traffic optimization. */
object NetworkTrafficPolicy {
    fun isMetered(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = cm.activeNetwork ?: return cm.isActiveNetworkMetered
        val caps = cm.getNetworkCapabilities(network) ?: return cm.isActiveNetworkMetered
        if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) return false
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return true
        cm.isActiveNetworkMetered
    }.getOrDefault(false)
}

/** 汽水音乐/抖音 CDN 需要独立 Referer 与浏览器 UA，不能复用网易云请求头。 */
internal fun isDouyinMediaHost(host: String): Boolean {
    val h = host.lowercase()
    return h.contains("douyinvod.com") || h.contains("douyin.com") || h.contains("douyincdn") ||
        h.contains("douyinpic.com") || h.contains("qishui") || h.contains("snssdk.com") ||
        h.contains("bytecdn") || h.contains("ibytedtos.com")
}

object CloudHttpClient {
    private val pool = ConnectionPool(8, 5, TimeUnit.MINUTES)

    /** Shared client for NetEase / QQ JSON endpoints (preserves followRedirects = false). */
    val api: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(pool)
            // 默认每主机 5 并发在冷启动时会把私人 FM/首页尾请求排到第二波，放宽到 12 让首屏请求真正并行。
            .dispatcher(Dispatcher().apply {
                maxRequests = 64
                maxRequestsPerHost = 12
            })
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false)
            // 仅观察请求/响应正文字节，不包装响应体、不改变请求线程与超时。
            .eventListener(TrafficMeter.listener(TrafficMeter.CATEGORY_API))
            .build()
    }

    /** Shared client for CDN media streams, artwork, and downloads. */
    val media: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(pool)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .eventListener(TrafficMeter.listener(TrafficMeter.CATEGORY_MEDIA))
            // CDN 对 Referer/UA 做防盗链校验：三平台各自使用对应来源，避免把网易云
            // Referer 发给 QQ/酷狗 CDN 后被 403 拒绝（表现为无法播放或反复重试）。
            .addInterceptor { chain ->
                val request = chain.request()
                val host = request.url.host.lowercase()
                val kugouFamily = host.contains("kugou.com") || host.contains("kugou.net") ||
                    host.contains("kuwo.cn") || host.contains("kugou.cn")
                val qqFamily = host.contains("qq.com") || host.contains("qqmusic")
                val neteaseFamily = host.contains("126.net") || host.contains("163.com") ||
                    host.contains("music.163.com") || host.contains("nosdn.127.net")
                val bilibiliFamily = host.contains("bilibili.com") || host.contains("bilibili.net") ||
                    host.contains("bilivideo.com") || host.contains("bilivideo.cn") ||
                    host.contains("hdslb.com") || host.contains("biliapi.net") ||
                    host.contains("mountaintoys.cn") || host.contains("biliapi.com")
                val bilibiliApiHost = host == "api.bilibili.com" || host == "passport.bilibili.com" ||
                    host == "api.biliapi.net" || host == "passport.biliapi.net" ||
                    host == "app.bilibili.com"
                val douyinFamily = isDouyinMediaHost(host)
                when {
                    douyinFamily -> {
                        // 汽水/抖音 CDN 会校验 Referer；沿用网易云 Referer 会被 403 导致播放一直卡 0。
                        chain.proceed(
                            request.newBuilder()
                                .header("Referer", "https://music.douyin.com/")
                                .header("Origin", "https://music.douyin.com")
                                .header(
                                    "User-Agent",
                                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36",
                                )
                                .build(),
                        )
                    }
                    bilibiliFamily && bilibiliApiHost -> chain.proceed(request)
                    bilibiliFamily -> {
                        // CDN 媒体/封面需要防盗链头；API/Passport 请求已经由 BilibiliApi 设置精确的 UA 与 Cookie，不能覆盖。
                        val builder = request.newBuilder()
                        if (request.header("Referer").isNullOrBlank()) builder.header("Referer", "https://www.bilibili.com/")
                        if (request.header("Origin").isNullOrBlank()) builder.header("Origin", "https://www.bilibili.com")
                        if (request.header("User-Agent").isNullOrBlank()) {
                            builder.header(
                                "User-Agent",
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/157.0.0.0 Safari/537.36",
                            )
                        }
                        chain.proceed(builder.build())
                    }
                    kugouFamily -> {
                        chain.proceed(
                            request.newBuilder()
                                .header("Referer", if (host.contains("kuwo")) "https://www.kuwo.cn/" else "https://www.kugou.com/")
                                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
                                .build(),
                        )
                    }
                    qqFamily -> {
                        chain.proceed(
                            request.newBuilder()
                                .header("Referer", "https://y.qq.com/")
                                .header("Origin", "https://y.qq.com")
                                .header("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36")
                                .build(),
                        )
                    }
                    neteaseFamily -> {
                        chain.proceed(
                            request.newBuilder()
                                .header("Referer", "https://music.163.com/")
                                .build(),
                        )
                    }
                    else -> chain.proceed(request)
                }
            }
            .build()
    }
}

/** Normalizes NetEase / QQ cover URLs into two canonical size tiers to eliminate raw 2-8 MB cover downloads. */
object CloudImageUrl {
    const val THUMBNAIL_TIER_PX = 300
    const val DETAIL_TIER_PX = 800
    private const val THUMBNAIL_THRESHOLD_PX = 360

    fun tierForPixels(maxDimensionPx: Int): Int =
        if (maxDimensionPx in 1..THUMBNAIL_THRESHOLD_PX) THUMBNAIL_TIER_PX else DETAIL_TIER_PX

    fun resizeForTarget(rawUrl: String, maxDimensionPx: Int): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return rawUrl
        val lower = trimmed.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return rawUrl
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return rawUrl
        val host = uri.host?.lowercase().orEmpty()
        val tier = tierForPixels(maxDimensionPx)

        if (host.endsWith(".music.126.net") || host == "music.126.net") {
            val base = if (lower.startsWith("http://")) "https://" + trimmed.removePrefix("http://") else trimmed
            val parsed = runCatching { Uri.parse(base) }.getOrNull() ?: return base
            if (parsed.getQueryParameter("param") != null) return base
            // Skip if URL already carries explicit image processing query or path directives.
            if (parsed.getQueryParameter("imageView") != null) return base
            return parsed.buildUpon()
                .appendQueryParameter("param", "${tier}y${tier}")
                .build()
                .toString()
        }

        if (host == "y.qq.com" && trimmed.contains("/music/photo_new/T002R500x500M000") && tier == THUMBNAIL_TIER_PX) {
            return trimmed.replaceFirst("http://", "https://")
                .replace("/music/photo_new/T002R500x500M000", "/music/photo_new/T002R300x300M000")
        }

        return rawUrl
    }
}

/** Coil pipeline interceptor that downsizes cloud cover URLs to match the requested view dimensions. */
internal class CloudImageResizeInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val data = request.data
        val raw = when (data) {
            is String -> data
            is Uri -> data.toString()
            else -> null
        } ?: return chain.proceed()

        val maxDim = maxOf(
            (chain.size.width as? Dimension.Pixels)?.px ?: 0,
            (chain.size.height as? Dimension.Pixels)?.px ?: 0,
        )
        val resized = CloudImageUrl.resizeForTarget(raw, maxDim)
        if (resized == raw) return chain.proceed()

        val nextData: Any = if (data is Uri) Uri.parse(resized) else resized
        val updated = request.newBuilder().data(nextData).build()
        return chain.withRequest(updated).proceed()
    }
}
