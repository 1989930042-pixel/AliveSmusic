package btm.m.auraplayer.data

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import btm.m.auraplayer.AuraApplication
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** 签名页单次请求的结果：响应状态、响应体与 WebView Cookie 快照。 */
internal class SodaPageResponse(
    val status: Int,
    val body: String,
    val cookieHeader: String,
    val responseUrl: String = "",
)

/**
 * 汽水扫码登录的「签名页」：隐藏的 0×0 WebView 运行随包的官方安全组件
 * （assets/soda/security/：security_host.html + sdk-glue.js + bdms.js）。
 *
 * 页面以 https://api.qishui.com/ 为同源基址，passport XHR 由页面发出，bdms 自动补
 * a_bogus；登录态写入 WebView 的 CookieManager。仅在纯 HTTP 通道被风控限流时作为兜底。
 */
internal object SodaWebSigner {
    private const val PAGE_ORIGIN = "https://api.qishui.com/"
    private const val ASSET_DIR = "soda/security"
    private const val PAGE_LOAD_TIMEOUT_MS = 30_000L
    private const val BDMS_READY_TIMEOUT_MS = 30_000L
    private const val REQUEST_TIMEOUT_MS = 45_000L

    /** 与官方桌面端一致的护照 UA。 */
    private const val PASSPORT_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "SodaMusic/3.2.1 Chrome/136.0.7103.59 Electron/36.4.0 Safari/537.36"

    private val securityAssets = setOf("react.js", "react-dom.js", "sdk-glue.js")
    private val mainHandler = Handler(Looper.getMainLooper())
    private var page: SignerPage? = null

    /** 开一个二维码会话：重置汽水 Cookie 与页面 localStorage，再种本会话 msToken。 */
    fun beginSession(msToken: String) = runBlocking { ensurePage().beginSession(msToken) }

    /** 经签名页发一次 passport 请求；校验 a_bogus 并返回 Cookie 快照。 */
    fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: String?,
    ): SodaPageResponse = runBlocking { ensurePage().request(method, url, headers, body) }

    fun close() {
        val current = page ?: return
        page = null
        current.destroy()
    }

    /** Activity 销毁时释放仍挂在其窗口上的隐藏 WebView，避免窗口泄漏。 */
    fun onActivityDestroyed(activity: Activity) {
        val current = page ?: return
        if (current.ownsActivity(activity)) close()
    }

    private suspend fun ensurePage(): SignerPage {
        val existing = page
        if (existing != null && existing.isAlive) return existing
        existing?.destroy()
        return withContext(Dispatchers.Main) {
            val activity = currentActivity()
                ?: throw IllegalStateException("请回到应用界面内再发起汽水登录")
            val created = SignerPage(activity)
            created.load()
            page = created
            created
        }
    }

    private fun currentActivity(): Activity? {
        val app = ExtraMusicApi.context()?.applicationContext as? AuraApplication ?: return null
        return app.foregroundActivity()
    }

    private class SignerPage(activity: Activity) {
        private val activityRef = WeakReference(activity)
        private val webView = WebView(activity)
        private val pending = ConcurrentHashMap<Int, CompletableDeferred<String>>()
        private val requestId = AtomicInteger(0)
        private val loaded = CompletableDeferred<Unit>()
        private var destroyed = false

        val isAlive: Boolean
            get() = !destroyed && activityRef.get()?.let { it === currentActivity() } == true

        fun ownsActivity(activity: Activity): Boolean = activityRef.get() === activity

        init {
            // 挂到窗口上（0 尺寸、不可见）：未挂载的 WebView 定时器与渲染可能被系统节流。
            runCatching {
                (activity.window.decorView as? ViewGroup)?.addView(
                    webView,
                    ViewGroup.LayoutParams(0, 0),
                )
            }
        }

        @SuppressLint("SetJavaScriptEnabled")
        fun load() {
            webView.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                userAgentString = PASSPORT_USER_AGENT
            }
            CookieManager.getInstance().apply {
                setAcceptCookie(true)
                setAcceptThirdPartyCookies(webView, true)
            }
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    if (loaded.isActive) loaded.complete(Unit)
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    interceptSecurityAsset(view, request.url.toString())

                @Deprecated("Deprecated in Java")
                override fun shouldInterceptRequest(view: WebView, url: String): WebResourceResponse? =
                    interceptSecurityAsset(view, url)
            }
            webView.addJavascriptInterface(Bridge(), "__qishuiAndroid")
            val html = webView.context.assets.open("$ASSET_DIR/security_host.html")
                .use { it.readBytes().toString(Charsets.UTF_8) }
            webView.loadDataWithBaseURL(PAGE_ORIGIN, html, "text/html", "utf-8", null)
        }

        suspend fun beginSession(msToken: String) {
            withTimeout(PAGE_LOAD_TIMEOUT_MS) { loaded.await() }
            clearSodaCookies()
            val quotedToken = JSONObject.quote(msToken)
            evaluate(
                "(function(){try{localStorage.clear();" +
                    "localStorage.setItem('xmst',$quotedToken);" +
                    "localStorage.setItem('xmsty',$quotedToken);" +
                    "return 'ok';}catch(e){return 'err:'+e;}})()",
            )
            // 同步在 CookieManager 也种一份 xmst/xmsty，确保首个 XHR 就带上 msToken。
            runCatching {
                val manager = CookieManager.getInstance()
                listOf("https://api.qishui.com/", "https://www.qishui.com/").forEach { url ->
                    manager.setCookie(url, "xmst=$msToken; Path=/; Domain=.qishui.com")
                    manager.setCookie(url, "xmsty=$msToken; Path=/; Domain=.qishui.com")
                    manager.setCookie(url, "xmst=$msToken; Path=/")
                    manager.setCookie(url, "xmsty=$msToken; Path=/")
                }
                manager.flush()
            }
            // 等 sdk-glue 动态加载 bdms.js 完成，页面才具备签名能力。
            withTimeout(BDMS_READY_TIMEOUT_MS) {
                while (!evaluate("(window.bdms ? '1' : '0')").contains("1")) delay(200)
            }
        }

        suspend fun request(
            method: String,
            url: String,
            headers: Map<String, String>,
            body: String?,
        ): SodaPageResponse {
            val id = requestId.incrementAndGet()
            val deferred = CompletableDeferred<String>()
            pending[id] = deferred
            val spec = JSONObject().apply {
                put("method", method.uppercase())
                put("url", url)
                put("headers", JSONObject().apply { headers.forEach { (k, v) -> put(k, v) } })
                if (body != null) put("body", body)
                put("timeout", 20_000)
            }.toString()
            val js = "(function(){var id=$id;var spec=JSON.parse(${JSONObject.quote(spec)});" +
                "var done=function(r){try{__qishuiAndroid.onResult(id,JSON.stringify(r));}catch(e){}};" +
                "try{Promise.resolve(window.__qishuiRequest(spec)).then(" +
                "function(r){done({ok:true,result:r});}," +
                "function(e){done({ok:false,error:String(e&&e.message||e)});});}" +
                "catch(e){done({ok:false,error:String(e&&e.message||e)});}})()"
            try {
                evaluate(js)
                val raw = withTimeout(REQUEST_TIMEOUT_MS) { deferred.await() }
                return parseResponse(raw, url)
            } finally {
                pending.remove(id)
            }
        }

        private fun parseResponse(raw: String, requestUrl: String): SodaPageResponse {
            val root = runCatching { JSONObject(raw) }.getOrElse {
                throw IllegalStateException("汽水签名页返回异常数据")
            }
            if (!root.optBoolean("ok", true)) {
                throw IllegalStateException("汽水签名页请求失败：${root.optString("error").ifBlank { "未知错误" }}")
            }
            val result = root.optJSONObject("result") ?: throw IllegalStateException("汽水签名页缺少响应")
            val status = result.optString("status").toIntOrNull() ?: result.optInt("status", 0)
            val body = result.optString("body")
            val responseUrl = result.optString("responseURL")
            // redirect 后的 responseURL 会变成回调地址并丢掉最初的 a_bogus 查询参数，
            // 不能据此判定签名缺失；真正是否通过风控由服务端响应码/错误码决定。
            // requestUrl 仅在诊断可用时顺带记录，不再作为硬拦截条件（旧实现会把已签名但发生
            // 302 的确认响应当成「a_bogus 缺失」直接失败，导致扫码确认后永远没有结果）。
            val cookieUrls = listOf(requestUrl, responseUrl)
                .map { it.trim() }
                .filter { it.startsWith("https://") || it.startsWith("http://") }
                .distinct()
            val cookieHeader = cookieUrls
                .map { harvestCookieHeader(it) }
                .filter { it.isNotBlank() }
                .joinToString("; ")
            return SodaPageResponse(status, body, cookieHeader, responseUrl)
        }

        private fun harvestCookieHeader(url: String): String =
            runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull().orEmpty()

        private suspend fun evaluate(script: String): String = withContext(Dispatchers.Main) {
            if (destroyed) throw IllegalStateException("汽水签名页已关闭")
            val result = CompletableDeferred<String>()
            webView.evaluateJavascript(script) { value -> result.complete(value ?: "null") }
            withTimeout(PAGE_LOAD_TIMEOUT_MS) { result.await() }
        }

        /**
         * 只清理 qishui 域下的 Cookie，避免把网易云/QQ 的 WebView 登录态一起抹掉。
         * 每个二维码使用独立会话，防止护照服务按设备身份连续返回 error_code=7。
         */
        private fun clearSodaCookies() {
            val manager = CookieManager.getInstance()
            val urls = listOf("https://api.qishui.com/", "https://www.qishui.com/")
            val names = LinkedHashSet<String>()
            urls.forEach { url ->
                manager.getCookie(url)?.split(';')?.forEach { part ->
                    part.substringBefore('=').trim().takeIf { it.isNotEmpty() }?.let(names::add)
                }
            }
            names += listOf(
                "xmst", "xmsty", "sessionid", "sessionid_ss", "sid_guard", "sid_tt",
                "odin_tt", "passport_csrf_token", "passport_csrf_token_default", "s_v_web_id",
            )
            names.forEach { name ->
                urls.forEach { url ->
                    runCatching { manager.setCookie(url, "$name=; Max-Age=0; Path=/; Domain=.qishui.com") }
                    runCatching { manager.setCookie(url, "$name=; Max-Age=0; Path=/") }
                }
            }
            manager.flush()
        }

        fun destroy() {
            if (destroyed) return
            destroyed = true
            pending.values.forEach {
                if (it.isActive) it.completeExceptionally(IllegalStateException("汽水签名页已关闭"))
            }
            pending.clear()
            if (loaded.isActive) loaded.cancel()
            val detach: () -> Unit = {
                runCatching { (webView.parent as? ViewGroup)?.removeView(webView) }
                runCatching { webView.destroy() }
                Unit
            }
            if (Looper.myLooper() == Looper.getMainLooper()) detach() else mainHandler.post(detach)
        }

        private inner class Bridge {
            @JavascriptInterface
            fun onResult(id: Int, json: String) {
                pending[id]?.complete(json)
            }
        }
    }

    /** 相对路径的 react/sdk-glue 与字节 CDN 的 bdms.js 全部改由本地资产应答。 */
    private fun interceptSecurityAsset(view: WebView, url: String): WebResourceResponse? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        val name = uri.path?.substringAfterLast('/') ?: return null
        val asset = when {
            name == "bdms.js" -> "bdms.js"
            uri.host == "api.qishui.com" && name in securityAssets -> name
            else -> return null
        }
        return runCatching {
            val bytes = view.context.assets.open("$ASSET_DIR/$asset").use { it.readBytes() }
            WebResourceResponse("text/javascript; charset=utf-8", null, bytes.inputStream())
        }.getOrNull()
    }
}