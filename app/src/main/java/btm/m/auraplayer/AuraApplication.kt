package btm.m.auraplayer

import org.json.JSONObject

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.content.res.Configuration
import androidx.media3.common.MediaItem
import btm.m.auraplayer.data.*
import btm.m.auraplayer.ui.I18n
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath
import java.lang.ref.WeakReference

/**
 * 通知栏自定义按钮与播放界面之间的轻量桥，由 AuraViewModel 存活期间注册：
 * 收藏、播放模式（含心动/漫游等模式）都走与播放界面完全一致的逻辑和状态。
 */
interface NotificationControlsBridge {
    fun isFavorite(song: Song): Boolean
    fun toggleFavorite(song: Song)

    /** 与播放界面底部按钮同一口径：0 列表循环 / 1 随机 / 2 单曲 / 3 心动模式 / 4 漫游模式。 */
    fun playbackMode(): Int
    fun cyclePlaybackMode()
    fun selectPlaybackMode(mode: Int)

    /** vivo 原子岛「我喜欢的音乐 / 本地音乐」列表入口；不支持的 listId 返回 null。 */
    fun vivoIslandListItems(listId: String): List<MediaItem>?

    /**
     * 原子岛收藏/本地列表点歌：用这套歌曲替换原生播放队列，返回整条可播放队列。
     * 由 MediaLibraryService.onSetMediaItems 的主线程回调调用；未命中时返回 null。
     */
    fun prepareVivoIslandListPlayback(listId: String, index: Int): List<MediaItem>?
}

class AuraApplication : Application(), SingletonImageLoader.Factory {
    internal val localArtworkThumbnailCache by lazy {
        DiskCache.Builder()
            .directory(noBackupFilesDir.resolve(LocalArtworkThumbnail.CACHE_DIRECTORY).toOkioPath())
            .maxSizeBytes(128L * 1024 * 1024)
            .build()
    }
    lateinit var nowPlaying: btm.m.auraplayer.playback.NowPlayingSettings; private set
    lateinit var rearScreen: btm.m.auraplayer.rear.RearScreenSettings; private set
    lateinit var llmTranslation: btm.m.auraplayer.lyrics.LlmTranslationSettings; private set
    lateinit var rearPrivilege: btm.m.auraplayer.rear.RearScreenPrivilegeManager; private set
    lateinit var effects: btm.m.auraplayer.audio.EffectsStore; private set
    lateinit var auraMix: btm.m.auraplayer.auramix.AuraMixSettings; private set
    lateinit var settings: AuraSettings; private set
    lateinit var cutoutRing: CutoutRingSettings; private set
    lateinit var desktopWidget: DesktopWidgetSettings; private set
    lateinit var cutoutRingController: btm.m.auraplayer.ui.CutoutRingOverlayController; private set
    lateinit var lyricsRepository: btm.m.auraplayer.lyrics.LyricsRepository; private set
    lateinit var floatingLyrics: FloatingLyricsSettings; private set
    lateinit var floatingLyricsController: btm.m.auraplayer.ui.FloatingLyricsOverlayController; private set
    lateinit var hyperIslandLyrics: HyperIslandLyricsSettings; private set
    lateinit var lyriconProviderController: btm.m.auraplayer.playback.LyriconProviderController; private set
    lateinit var hyperIslandLyricsController: btm.m.auraplayer.playback.HyperIslandLyricsController; private set
    internal lateinit var navigationMaterial: btm.m.auraplayer.ui.navigation.NavigationMaterialStore; private set
    internal lateinit var aliveMaterial: btm.m.auraplayer.ui.navigation.alive.AliveMaterialStore; private set
    lateinit var history: LibraryHistory; private set
    lateinit var aggregate: AggregateLibraryStore; private set
    lateinit var deletedPlaylists: DeletedPlaylistStore; private set
    lateinit var lyricBookmarks: LyricBookmarkStore; private set
    lateinit var neteaseListenStore: NeteaseListenStore; private set
    lateinit var listeningProfileStore: ListeningProfileStore; private set
    lateinit var session: SecureSession; private set
    lateinit var api: NeteaseApi; private set
    lateinit var qq: QqMusicApi; private set
    lateinit var kugou: KugouApi; private set
    lateinit var bilibili: BilibiliApi; private set
    @Volatile var bilibiliCookie: String = ""; private set
    @Volatile var bilibiliMid: Long = 0L; private set
    @Volatile var bilibiliNickname: String = ""; private set
    @Volatile var bilibiliAvatar: String = ""; private set
    @Volatile var kugouCookie: String = ""; private set
    @Volatile var kugouNickname: String = ""; private set
    @Volatile var kugouAvatar: String = ""; private set
    @Volatile var qqEndpoint: String = ""; private set
    @Volatile var qqUin: String = ""; private set
    @Volatile var qqCookie: String = ""; private set
    @Volatile var qqAccountsState: MultiAccountState = MultiAccountState(); private set
    @Volatile var accountsState: MultiAccountState = MultiAccountState(); private set
    @Volatile var cookie: String = ""; private set
    @Volatile var endpoint: String = ""; private set
    /**
     * 通知栏自定义按钮（收藏 / 播放模式）与界面状态之间的轻量桥：由 AuraViewModel 存活期间注册，
     * 这样在通知栏点按钮时也能走与页面完全一致的收藏/播放模式逻辑并同步界面状态。
     */
    @Volatile var notificationControlsBridge: NotificationControlsBridge? = null
    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var resumedActivityRef: WeakReference<Activity>? = null
    /** 本地会话（Keystore 解密）放到 IO 线程完成后置真；ViewModel 等它再恢复账号与云端首页。 */
    private val _sessionReady = MutableStateFlow(false)
    internal val sessionReady: StateFlow<Boolean> = _sessionReady.asStateFlow()
    /** 用户先于冷启动读取写入了会话时，丢弃旧的读取结果，避免覆盖新登录态。 */
    @Volatile private var sessionWriteRevision = 0L
    private val lyricLibraryLazy by lazy { btm.m.auraplayer.lyrics.LyricLibraryStore(this) }
    val lyricLibrary: btm.m.auraplayer.lyrics.LyricLibraryStore get() = lyricLibraryLazy

    /** 当前前台 Activity；汽水 WebView 签名页需要挂到它的窗口上运行隐藏 WebView。 */
    fun foregroundActivity(): Activity? =
        resumedActivityRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // 统一内存压力分级：内存吃紧清图片/翻译/空间封面内存缓存，UI 隐藏只保留可快速恢复的内存。
        runCatching { CacheGovernor.onTrimMemory(this, level) }
    }

    override fun onCreate() {
        super.onCreate()
        TrafficUsageReport.markProcessStart()
        CrashLogStore.install(this)
        JankRecorder.install(this)
        settings = AuraSettings(this)
        navigationMaterial = btm.m.auraplayer.ui.navigation.NavigationMaterialStore(this)
        aliveMaterial = btm.m.auraplayer.ui.navigation.alive.AliveMaterialStore(this)
        nowPlaying = btm.m.auraplayer.playback.NowPlayingSettings(this)
        rearScreen = btm.m.auraplayer.rear.RearScreenSettings(this)
        llmTranslation = btm.m.auraplayer.lyrics.LlmTranslationSettings(this)
        rearPrivilege = btm.m.auraplayer.rear.RearScreenPrivilegeManager(this)
        effects = btm.m.auraplayer.audio.EffectsStore(this)
        effects.registerProcessUsbMonitor()
        // 实时 MSS 人声/伴奏分离（PEACE-MUSIC 移植）：启动时探测随包模型并恢复用户开关/方向。
        btm.m.auraplayer.vocalsep.VocalSepManager.init(this)
        auraMix = btm.m.auraplayer.auramix.AuraMixSettings(this)
        history = LibraryHistory(this)
        aggregate = AggregateLibraryStore(this)
        deletedPlaylists = DeletedPlaylistStore(this)
        lyricBookmarks = LyricBookmarkStore(this)
        neteaseListenStore = NeteaseListenStore(this)
        listeningProfileStore = ListeningProfileStore(this)
        session = SecureSession(this)
        endpoint = getSharedPreferences("aura.cloud", MODE_PRIVATE).getString("endpoint", "").orEmpty()
        val sharedMetadataCache = CloudMetadataCache(cacheDir.resolve("cloud-metadata"))
        api = NeteaseApi({ endpoint }, { cookie }, metadataCache = sharedMetadataCache)
        getSharedPreferences("aura.cloud", MODE_PRIVATE).let {
            qqEndpoint = it.getString("qqEndpoint", "").orEmpty(); qqUin = it.getString("qqUin", "").orEmpty()
        }
        val qqPrefs = getSharedPreferences("aura.cloud", MODE_PRIVATE)
        val legacyQq = qqPrefs.getLong("qqUserId", 0L).takeIf { it > 0L }?.let { id ->
            CloudAccount(id, qqPrefs.getString("qqNickname", "").orEmpty().ifBlank { "QQ $id" },
                qqPrefs.getString("qqAvatar", "").orEmpty())
        }
        qqPrefs.edit().remove("qqUserId").remove("qqNickname").remove("qqAvatar").apply()
        val sessionReadRevision = sessionWriteRevision
        // Keystore AES/GCM 解密与 QQ 会话迁移写回都放到 IO 线程，首帧不再等三次 Keystore 调用。
        startupScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                val accounts = MultiAccountStateCodec.decode(session.read())
                val rawQq = session.readQq()
                val qqState = MultiAccountStateCodec.migrateLegacyAccount(MultiAccountStateCodec.decode(rawQq), legacyQq)
                val encodedQq = MultiAccountStateCodec.encode(qqState)
                // 旧版每次启动都无条件重写 QQ 会话；仅在迁移/内容变化时回写，减少一次 Keystore 加密。
                if (encodedQq.isNotEmpty() && encodedQq != rawQq.trim()) session.saveQq(encodedQq)
                LoadedSession(accounts, qqState, session.readBilibili())
            }
            if (sessionWriteRevision == sessionReadRevision) {
                accountsState = loaded.accounts
                cookie = loaded.accounts.activeCookie
                qqAccountsState = loaded.qqState
                qqCookie = loaded.qqState.activeCookie
                qqAccountsState.activeAccount?.let { qqUin = it.userId.toString() }
                bilibiliCookie = loaded.bilibiliCookie
            }
            _sessionReady.value = true
        }
        qq = QqMusicApi({ qqEndpoint }, { qqUin }, { qqCookie }, metadataCache = sharedMetadataCache)
        getSharedPreferences("aura.cloud", MODE_PRIVATE).let { prefs ->
            kugouCookie = prefs.getString("kugouCookie", "").orEmpty()
            kugouNickname = prefs.getString("kugouNickname", "").orEmpty()
            kugouAvatar = prefs.getString("kugouAvatar", "").orEmpty()
        }
        kugou = KugouApi(this) { kugouCookie }
        getSharedPreferences("aura.cloud", MODE_PRIVATE).let { prefs ->
            bilibiliMid = prefs.getLong("bilibiliMid", 0L)
            bilibiliNickname = prefs.getString("bilibiliNickname", "").orEmpty()
            bilibiliAvatar = prefs.getString("bilibiliAvatar", "").orEmpty()
        }
        bilibili = BilibiliApi({ bilibiliCookie })
        ExtraMusicApi.bind(this)
        I18n.initialize(this, settings.value.language)
        cutoutRing = CutoutRingSettings(this)
        desktopWidget = DesktopWidgetSettings(this)
        cutoutRingController = btm.m.auraplayer.ui.CutoutRingOverlayController(this, cutoutRing)
        lyricsRepository = btm.m.auraplayer.lyrics.LyricsRepository(
            context = this,
            llmConfigProvider = { llmTranslation.current },
            llmApiKeyProvider = { llmTranslation.apiKeyFor() },
            preferEmbeddedLyricsProvider = { nowPlaying.state.value.preferEmbeddedLyrics },
            lyricLibraryProvider = { lyricLibrary },
            preferLyricLibraryProvider = { nowPlaying.state.value.preferLyricLibrary },
            aiWordLyricsProvider = { nowPlaying.state.value.aiWordLyrics },
            bilibiliLyricsProvider = { song -> bilibili.fetchLyrics(song) },
            extraLyricsProvider = { song ->
                if (isExtraMusicProvider(song.provider)) {
                    btm.m.auraplayer.lyrics.LyricParse.parse(
                        ExtraMusicApi.lyrics(song.provider, song).orEmpty(),
                        null,
                        null,
                        song.duration,
                    )
                } else emptyList()
            },
        )
        floatingLyrics = FloatingLyricsSettings(this)
        floatingLyricsController = btm.m.auraplayer.ui.FloatingLyricsOverlayController(this, floatingLyrics)
        hyperIslandLyrics = HyperIslandLyricsSettings(this)
        lyriconProviderController = btm.m.auraplayer.playback.LyriconProviderController(this)
        hyperIslandLyricsController = btm.m.auraplayer.playback.HyperIslandLyricsController(this, hyperIslandLyrics)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) {
                resumedActivityRef = WeakReference(activity)
            }

            override fun onActivityDestroyed(activity: Activity) {
                if (resumedActivityRef?.get() === activity) resumedActivityRef = null
                SodaWebSigner.onActivityDestroyed(activity)
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        })
        // 启动首帧后再做下载恢复、缓存治理与小组件刷新，把启动路径让给 Compose 首屏。
        startupScope.launch {
            delay(650L)
            withContext(Dispatchers.IO) {
                purgeLegacyAuraSingData()
                runCatching { CacheGovernor.resetCachesAfterUpdate(this@AuraApplication) }
                runCatching { CacheGovernor.runHousekeeping(this@AuraApplication) }
                runCatching { btm.m.auraplayer.download.MusicDownloads.resume(this@AuraApplication) }
            }
            if (btm.m.auraplayer.widget.WidgetUpdateCoordinator.hasActiveWidgets(this@AuraApplication)) {
                runCatching { btm.m.auraplayer.widget.WidgetUpdateCoordinator.requestUpdate(this@AuraApplication) }
            }
        }
    }
    /**
     * 旧 Aura Sing 的离线 ONNX 分离已整体移除。清理它下载/生成的大模型、缓存词干与临时解码文件，
     * 释放用户磁盘；共享的 QNN 运行库仍被“空间封面”使用，不在此处删除。
     */
    private fun purgeLegacyAuraSingData() {
        listOf(
            filesDir.resolve("aura_sing_models"),
            filesDir.resolve("aura_sing_cache"),
            filesDir.resolve("aura_sing_qnn_cache"),
            cacheDir.resolve("aura_sing_tmp"),
        ).forEach { dir -> runCatching { dir.deleteRecursively() } }
        runCatching { getSharedPreferences("aura.sing.v1", MODE_PRIVATE).edit().clear().apply() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        cutoutRingController.onConfigurationChanged()
        floatingLyricsController.onConfigurationChanged()
        if (btm.m.auraplayer.widget.WidgetUpdateCoordinator.hasActiveWidgets(this)) {
            btm.m.auraplayer.widget.WidgetUpdateCoordinator.requestUpdate(this)
        }
    }
    override fun newImageLoader(context: Context): ImageLoader {
        // 封面加载预算：内存缓存限制在堆上限的 1/4（32~96MB），磁盘 128MB；
        // 解码/网络请求使用有界并发，避免列表快速滑动或 AOD 切歌时大量 Bitmap 同时解码造成 GC 抖动与发热。
        val memoryBudget = (Runtime.getRuntime().maxMemory() / 4L).coerceIn(32L * 1024 * 1024, 96L * 1024 * 1024)
        return ImageLoader.Builder(context)
            .components {
                add(CloudImageResizeInterceptor())
                add(OkHttpNetworkFetcherFactory(callFactory = { CloudHttpClient.media }))
                add(LocalAudioArtworkFetcher.Factory(context))
                add(LocalArtworkThumbnail.Factory { localArtworkThumbnailCache })
            }
            .memoryCache { MemoryCache.Builder().maxSizeBytes(memoryBudget).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("artwork").toOkioPath()).maxSizeBytes(128L * 1024 * 1024).build() }
            .decoderCoroutineContext(Dispatchers.IO.limitedParallelism(2))
            .fetcherCoroutineContext(Dispatchers.IO.limitedParallelism(3))
            .build()
    }
    private data class LoadedSession(
        val accounts: MultiAccountState,
        val qqState: MultiAccountState,
        val bilibiliCookie: String,
    )
    private fun persistAccounts(next: MultiAccountState) {
        sessionWriteRevision++
        accountsState = next
        cookie = next.activeCookie
        val encoded = MultiAccountStateCodec.encode(next)
        if (encoded.isEmpty()) session.clear() else session.save(encoded)
    }
    fun savedAccounts(): List<StoredCloudAccount> = accountsState.accounts
    fun activeStoredAccount(): StoredCloudAccount? = accountsState.activeAccount
    fun neteaseAudioCacheScope(): String {
        activeStoredAccount()?.userId?.takeIf { it > 0L }?.let { return "u$it" }
        val activeCookie = cookie.trim()
        return if (activeCookie.isNotEmpty()) "c${CloudMetadataCache.digest(activeCookie).take(12)}" else "guest"
    }
    fun qqAudioCacheScope(): String {
        activeStoredQqAccount()?.userId?.takeIf { it > 0L }?.let { return "q$it" }
        val uin = qqUin.trim()
        if (uin.isNotEmpty() && uin != "0") return "q$uin"
        val activeCookie = qqCookie.trim()
        return if (activeCookie.isNotEmpty()) "c${CloudMetadataCache.digest(activeCookie).take(12)}" else "guest"
    }
    fun saveAccountSession(user: CloudAccount, cookieValue: String) =
        persistAccounts(MultiAccountStateCodec.upsertAndActivate(accountsState, user, cookieValue))
    fun switchAccount(userId: Long): StoredCloudAccount? {
        persistAccounts(MultiAccountStateCodec.switchActive(accountsState, userId))
        return accountsState.activeAccount
    }
    fun removeAccount(userId: Long): StoredCloudAccount? {
        persistAccounts(MultiAccountStateCodec.removeAccount(accountsState, userId))
        return accountsState.activeAccount
    }
    fun saveCookie(value: String) {
        persistAccounts(MultiAccountState(legacyCookie = value.trim()))
    }
    fun clearCookie() {
        persistAccounts(MultiAccountStateCodec.deactivateActive(accountsState))
    }
    fun useOfficialService() {
        if (endpoint.isNotBlank()) clearCookie()
        endpoint = ""
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit().remove("endpoint").apply()
    }
    /** Saves the self-hosted QQMusicApi address, QQ number and optional y.qq.com cookie. A blank endpoint uses official QQ endpoints. */
    fun saveQq(endpointValue: String, uin: String, cookieValue: String) {
        val normalized = endpointValue.trim().takeIf { it.isNotEmpty() }?.let { NeteaseApi.normalizeEndpoint(it) }.orEmpty()
        qqEndpoint = normalized
        persistQqAccounts(qqAccountsState.copy(activeUserId = 0L, legacyCookie = cookieValue.trim()))
        qqUin = QqSession.normalizeUin(uin).ifEmpty { QqSession(qqCookie).uin() }
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .putString("qqEndpoint", qqEndpoint).putString("qqUin", qqUin).apply()
    }
    fun useQqOfficialService() {
        if (qqEndpoint.isNotBlank()) clearQqSession()
        qqEndpoint = ""
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit().remove("qqEndpoint").apply()
    }
    fun saveQqAccount(user: CloudAccount, cookieValue: String) {
        persistQqAccounts(MultiAccountStateCodec.upsertAndActivate(qqAccountsState, user, cookieValue))
    }
    private fun persistQqAccounts(next: MultiAccountState) {
        sessionWriteRevision++
        qqAccountsState = next
        qqCookie = next.activeCookie
        qqUin = next.activeAccount?.userId?.toString() ?: QqSession(qqCookie).uin()
        session.saveQq(MultiAccountStateCodec.encode(next))
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit().putString("qqUin", qqUin).apply()
    }
    fun savedQqAccounts(): List<StoredCloudAccount> = qqAccountsState.accounts
    fun activeStoredQqAccount(): StoredCloudAccount? = qqAccountsState.activeAccount
    fun savedQqAccount(): CloudAccount? = qqAccountsState.activeAccount?.toAccount()
    fun switchQqAccount(userId: Long): StoredCloudAccount? {
        persistQqAccounts(MultiAccountStateCodec.switchActive(qqAccountsState, userId))
        return qqAccountsState.activeAccount
    }
    fun removeQqAccount(userId: Long): StoredCloudAccount? {
        persistQqAccounts(MultiAccountStateCodec.removeAccount(qqAccountsState, userId))
        return qqAccountsState.activeAccount
    }
    fun clearQqSession() = persistQqAccounts(MultiAccountStateCodec.deactivateActive(qqAccountsState))

    /** 酷狗概念版登录态：整段 cookie（token; userid; dfid）原样保存，供本地服务器透传。 */
    fun saveKugouSession(cookieValue: String) {
        kugouCookie = cookieValue.trim()
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit().putString("kugouCookie", kugouCookie).apply()
    }
    fun clearKugouSession() {
        saveKugouSession("")
        kugouNickname = ""
        kugouAvatar = ""
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .remove("kugouNickname").remove("kugouAvatar").apply()
    }

    /** Bilibili 登录 Cookie 使用 Android Keystore 加密保存；资料字段只存昵称/头像/mid。 */
    fun saveBilibiliSession(cookieValue: String) {
        val next = cookieValue.trim()
        sessionWriteRevision++
        bilibiliCookie = next
        session.saveBilibili(next)
        bilibili.clearCaches()
    }
    fun saveBilibiliProfile(mid: Long, nickname: String, avatar: String) {
        bilibiliMid = mid.coerceAtLeast(0L)
        bilibiliNickname = nickname
        bilibiliAvatar = avatar
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .putLong("bilibiliMid", bilibiliMid)
            .putString("bilibiliNickname", nickname)
            .putString("bilibiliAvatar", avatar)
            .apply()
    }
    fun clearBilibiliSession() {
        sessionWriteRevision++
        bilibiliCookie = ""
        session.saveBilibili("")
        bilibiliMid = 0L
        bilibiliNickname = ""
        bilibiliAvatar = ""
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .remove("bilibiliMid").remove("bilibiliNickname").remove("bilibiliAvatar").apply()
        bilibili.clearCaches()
    }
    fun bilibiliAudioCacheScope(): String {
        if (bilibiliMid > 0L) return "b$bilibiliMid"
        val active = bilibiliCookie.trim()
        return if (active.isNotEmpty()) "c${CloudMetadataCache.digest(active).take(12)}" else "guest"
    }
    fun saveKugouProfile(nickname: String, avatar: String) {
        kugouNickname = nickname
        kugouAvatar = avatar
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .putString("kugouNickname", nickname).putString("kugouAvatar", avatar).apply()
    }
    fun kugouAudioCacheScope(): String {
        val active = kugouCookie.trim()
        if (active.isEmpty()) return "guest"
        val userId = active.split(';').map { it.trim() }
            .firstOrNull { it.startsWith("userid=") }?.substringAfter('=')?.trim().orEmpty()
        return if (userId.isNotBlank()) "k$userId" else "c${CloudMetadataCache.digest(active).take(12)}"
    }
    fun saveEndpoint(value: String) {
        val normalized = NeteaseApi.normalizeEndpoint(value)
        if (endpoint != normalized) clearCookie()
        endpoint = normalized
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit().putString("endpoint", normalized).apply()
    }
    // ───────── 汽水 / 波点 / 酷我 账号与缓存作用域 ─────────
    private fun extraAccountKey(provider: String) = "extraAccount.$provider"

    fun extraAccount(provider: String): ExtraAccount? {
        val raw = getSharedPreferences("aura.cloud", MODE_PRIVATE).getString(extraAccountKey(provider), "").orEmpty()
        if (raw.isBlank()) return null
        return runCatching {
            val json = JSONObject(raw)
            ExtraAccount(
                provider = provider,
                uid = json.optString("uid"),
                nickname = json.optString("nickname"),
                avatar = json.optString("avatar"),
                session = json.optString("session"),
                likedId = json.optString("likedId"),
                vipLabel = json.optString("vipLabel"),
                vipExpireAt = json.optLong("vipExpireAt", 0L),
            )
        }.getOrNull()
    }

    fun saveExtraAccount(account: ExtraAccount) {
        val json = JSONObject()
            .put("uid", account.uid).put("nickname", account.nickname)
            .put("avatar", account.avatar).put("session", account.session)
            .put("likedId", account.likedId)
            .put("vipLabel", account.vipLabel).put("vipExpireAt", account.vipExpireAt)
        getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .putString(extraAccountKey(account.provider), json.toString()).apply()
        ExtraMusicApi.clearCaches(account.provider)
    }

    fun clearExtraAccount(provider: String) {
        // 汽水登录态单独缓存在 extra.soda.cookie（get_qrcode/check_qrconnect 会读取它）；
        // 只删 extraAccount.soda 会让退出后仍带旧 sessionid 发请求，必须一起清掉。
        val editor = getSharedPreferences("aura.cloud", MODE_PRIVATE).edit()
            .remove(extraAccountKey(provider))
        if (provider == PROVIDER_SODA) {
            editor.remove("extra.soda.cookie").remove("extra.soda.welfare")
        }
        editor.apply()
        ExtraMusicApi.clearCaches(provider)
    }

    fun extraAudioCacheScope(provider: String): String {
        val active = extraAccount(provider)?.session.orEmpty().trim()
        return if (active.isEmpty()) "guest$provider" else "e" + CloudMetadataCache.digest("$provider:$active").take(12)
    }

}
