package btm.m.auraplayer.playback

import android.content.Context
import btm.m.auraplayer.data.PROVIDER_BODIAN
import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.data.PROVIDER_KUWO
import btm.m.auraplayer.data.PROVIDER_QQ
import btm.m.auraplayer.data.PROVIDER_SODA

enum class StreamQuality(val level: String) { STANDARD("standard"), HIGHER("higher"), HIGH("exhigh"), LOSSLESS("lossless"), HIRES("hires"), SPATIAL("jyeffect"), SURROUND("sky"), DOLBY("dolby"), VIVID("vivid"), MASTER("jymaster") }
enum class LyricTranslationSource { LLM, NETWORK }
enum class NextTrackPreloadPolicy { OFF, WIFI_ONLY, WIFI_AND_CELLULAR }

/** Kept separate from appearance/library preferences; shared with the playback service. */
class PlaybackPreferences(context: Context) {
    companion object {
        const val CELLULAR_QUALITY_FOLLOW = "follow"
        const val DEFAULT_AUDIO_CACHE_MAX_MB = 2048
        val AUDIO_CACHE_LIMIT_OPTIONS_MB = listOf(512, 1024, 2048, 4096, 8192)
        /** V3.9.79: 移动网络自动降档的音质上限可选档位（三音源都支持的档位）。 */
        val CELLULAR_DOWNGRADE_OPTIONS = listOf(
            StreamQuality.STANDARD, StreamQuality.HIGHER, StreamQuality.HIGH, StreamQuality.LOSSLESS,
        )
        /** 默认上限：极高（约 320 kbps，4 分钟一首约 8–10 MB，远低于无损 ~46 MB / 母带 ~160 MB）。 */
        val DEFAULT_CELLULAR_DOWNGRADE = StreamQuality.HIGH
        const val PREF_CELLULAR_AUTO_DOWNGRADE = "cellular_auto_downgrade"
        const val PREF_CELLULAR_DOWNGRADE_QUALITY = "cellular_downgrade_quality"

        /**
         * 各音源实际支持的档位归一化：酷狗只有 128 / 320 / flac 三档（没有 exhigh），
         * 上限「极高」在酷狗要落成 higher(320)，否则同一个 320k 会以 exhigh / higher 两个 key
         * 各存一份缓存、互相命中不到。
         */
        fun normalizeQualityForProvider(provider: String, quality: StreamQuality): StreamQuality = when (provider) {
            PROVIDER_KUGOU -> if (quality == StreamQuality.HIGH) StreamQuality.HIGHER else quality
            PROVIDER_SODA -> StreamQuality.STANDARD
            PROVIDER_BODIAN, PROVIDER_KUWO -> when {
                quality == StreamQuality.HIGH -> StreamQuality.HIGHER
                quality.ordinal >= StreamQuality.LOSSLESS.ordinal -> StreamQuality.LOSSLESS
                else -> quality
            }
            else -> quality
        }

        /**
         * 移动网络降档的核心判定（纯函数，便于单测）：
         * 非计量网络 / 开关关闭（cap=null）→ 原样；请求档位不高于上限 → 原样；
         * 高于上限 → 降到上限，并按音源归一化到该音源真实存在的档位。
         */
        fun resolveEffectiveQuality(
            provider: String,
            requested: StreamQuality,
            metered: Boolean,
            cap: StreamQuality?,
        ): StreamQuality {
            if (!metered || cap == null) return requested
            if (requested.ordinal <= cap.ordinal) return requested
            return normalizeQualityForProvider(provider, cap)
        }
    }

    private val prefs = context.getSharedPreferences("aura.playback", Context.MODE_PRIVATE)
    private val bootCount = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1)

    init {
        // V3.9.79: 旧版只有「移动网络音质上限」下拉（默认 follow=跟随默认，等于不降档）。
        // 首次进入带自动降档开关的版本时一次性迁移：开关默认开启，上限沿用旧值（若旧值是有效档位）或取默认「极高」。
        if (!prefs.contains(PREF_CELLULAR_AUTO_DOWNGRADE)) {
            val legacyRaw = prefs.getString("cellular_quality", null)
            val legacyCap = StreamQuality.entries.firstOrNull { it.level == legacyRaw }
            val target = legacyCap?.takeIf { it in CELLULAR_DOWNGRADE_OPTIONS } ?: DEFAULT_CELLULAR_DOWNGRADE
            prefs.edit()
                .putBoolean(PREF_CELLULAR_AUTO_DOWNGRADE, true)
                .putString(PREF_CELLULAR_DOWNGRADE_QUALITY, target.level)
                .apply()
        }
    }
    var quality: StreamQuality
        get() = StreamQuality.entries.firstOrNull { it.level == prefs.getString("quality", "standard") } ?: StreamQuality.STANDARD
        set(value) { prefs.edit().putString("quality", value.level).apply() }
    var neteaseQuality: StreamQuality
        get() {
            val raw = prefs.getString("netease_quality", null) ?: prefs.getString("quality", StreamQuality.STANDARD.level)
            return StreamQuality.entries.firstOrNull { it.level == raw } ?: StreamQuality.STANDARD
        }
        set(value) { prefs.edit().putString("netease_quality", value.level).putString("quality", value.level).apply() }
    var qqQuality: StreamQuality
        get() = StreamQuality.entries.firstOrNull { it.level == prefs.getString("qq_quality", StreamQuality.STANDARD.level) }
            ?: StreamQuality.STANDARD
        set(value) { prefs.edit().putString("qq_quality", value.level).apply() }

    /** 酷狗音质：标准 128 / 高品 320 / 无损 flac 三档，默认标准。 */
    var kugouQuality: StreamQuality
        get() {
            val raw = prefs.getString("kugou_quality", StreamQuality.STANDARD.level)
            // 旧版本设置页把 320k 存成了 exhigh，酷狗接口只认 higher，读到就顺手迁移。
            val normalized = if (raw == StreamQuality.HIGH.level) StreamQuality.HIGHER.level else raw
            return StreamQuality.entries.firstOrNull { it.level == normalized } ?: StreamQuality.STANDARD
        }
        set(value) { prefs.edit().putString("kugou_quality", value.level).apply() }

    /** 扩展音源默认音质：汽水仅标准；波点/酷我支持标准、较高(320k)、无损(FLAC)。 */
    fun extraQuality(provider: String): StreamQuality {
        val raw = prefs.getString("extra_quality_$provider", StreamQuality.STANDARD.level) ?: StreamQuality.STANDARD.level
        return normalizeQualityForProvider(provider, StreamQuality.entries.firstOrNull { it.level == raw } ?: StreamQuality.STANDARD)
    }

    fun setExtraQuality(provider: String, value: StreamQuality) {
        prefs.edit().putString("extra_quality_$provider", normalizeQualityForProvider(provider, value).level).apply()
    }

    fun defaultQualityForProvider(provider: String): StreamQuality = when (provider) {
        PROVIDER_QQ -> qqQuality
        PROVIDER_KUGOU -> kugouQuality
        PROVIDER_SODA, PROVIDER_BODIAN, PROVIDER_KUWO -> extraQuality(provider)
        else -> neteaseQuality
    }

    fun defaultQualityFor(isQq: Boolean): StreamQuality = if (isQq) qqQuality else neteaseQuality
    /** V3.9.79: 移动网络自动降档开关；开启后移动数据下高于 [cellularDowngradeQuality] 的请求自动降档。 */
    var cellularAutoDowngrade: Boolean
        get() = prefs.getBoolean(PREF_CELLULAR_AUTO_DOWNGRADE, true)
        set(value) { prefs.edit().putBoolean(PREF_CELLULAR_AUTO_DOWNGRADE, value).apply() }

    /** 移动网络自动降档的音质上限（标准 / 较高 / 极高 / 无损）。 */
    var cellularDowngradeQuality: StreamQuality
        get() = StreamQuality.entries.firstOrNull {
            it.level == prefs.getString(PREF_CELLULAR_DOWNGRADE_QUALITY, DEFAULT_CELLULAR_DOWNGRADE.level)
        } ?: DEFAULT_CELLULAR_DOWNGRADE
        set(value) { prefs.edit().putString(PREF_CELLULAR_DOWNGRADE_QUALITY, value.level).apply() }

    /** 当前生效的移动网络上限；开关关闭时为 null（跟随默认音质）。 */
    val cellularQuality: StreamQuality?
        get() = if (cellularAutoDowngrade) cellularDowngradeQuality else null
    var wifiOnlyMotionCover: Boolean
        get() = prefs.getBoolean("wifi_only_motion_cover", true)
        set(value) { prefs.edit().putBoolean("wifi_only_motion_cover", value).apply() }
    var audioCacheMaxMb: Int
        get() = prefs.getInt("audio_cache_max_mb", DEFAULT_AUDIO_CACHE_MAX_MB).coerceIn(512, 8192)
        set(value) { prefs.edit().putInt("audio_cache_max_mb", value.coerceIn(512, 8192)).apply() }
    /** 播放失败时自动跳到下一首；默认开启，避免单曲故障卡住整个队列。 */
    var autoSkipOnError: Boolean
        get() = prefs.getBoolean("auto_skip_on_error", true)
        set(value) { prefs.edit().putBoolean("auto_skip_on_error", value).apply() }
    /** 自动跳过时是否弹「已自动跳过」提示；只影响提示，不影响跳过行为本身。 */
    var autoSkipToast: Boolean
        get() = prefs.getBoolean("auto_skip_toast", true)
        set(value) { prefs.edit().putBoolean("auto_skip_toast", value).apply() }
    /** 「上一首」在播放超过 3 秒时先回到当前曲开头；关闭后始终切到上一首。 */
    var previousRestartsCurrent: Boolean
        get() = prefs.getBoolean("previous_restarts_current", true)
        set(value) { prefs.edit().putBoolean("previous_restarts_current", value).apply() }
    /** 智能换源：云端曲目播放失败并重试仍失败时，自动搜索其他音源并原位切换。 */
    var smartSourceSwitch: Boolean
        get() = prefs.getBoolean("smart_source_switch", true)
        set(value) { prefs.edit().putBoolean("smart_source_switch", value).apply() }
    /** 进入应用自动续播上次音乐：仅当退出时正在播放且本进程首次恢复状态时生效；默认关闭。 */
    var autoResumeOnLaunch: Boolean
        get() = prefs.getBoolean("auto_resume_on_launch", false)
        set(value) { prefs.edit().putBoolean("auto_resume_on_launch", value).apply() }
    /** 长音频（>=10 分钟）切走后再回来时恢复上次进度；短歌不受影响。 */
    var resumeLongTracks: Boolean
        get() = prefs.getBoolean("resume_long_tracks", true)
        set(value) { prefs.edit().putBoolean("resume_long_tracks", value).apply() }

    /** 下一首预加载策略；默认仅 Wi-Fi，避免移动网络下额外消耗流量。 */
    var nextTrackPreload: NextTrackPreloadPolicy
        get() = NextTrackPreloadPolicy.entries.firstOrNull {
            it.name == prefs.getString("next_track_preload", NextTrackPreloadPolicy.WIFI_ONLY.name)
        } ?: NextTrackPreloadPolicy.WIFI_ONLY
        set(value) { prefs.edit().putString("next_track_preload", value.name).apply() }

    /** V3.9.79: 按音源解析计量网络下的实际音质（三音源共用同一判据）。 */
    fun effectiveQuality(provider: String, requested: StreamQuality, metered: Boolean): StreamQuality =
        resolveEffectiveQuality(provider, requested, metered, cellularQuality)
    var translation: Boolean
        get() = prefs.getBoolean("translation", true)
        set(value) { prefs.edit().putBoolean("translation", value).apply() }
    var translationSource: LyricTranslationSource
        get() = LyricTranslationSource.entries.firstOrNull { it.name == prefs.getString("translation_source", "LLM") }
            ?: LyricTranslationSource.LLM
        set(value) { prefs.edit().putString("translation_source", value.name).apply() }
    var pronunciation: Boolean
        get() = prefs.getBoolean("pronunciation", true)
        set(value) { prefs.edit().putBoolean("pronunciation", value).apply() }
    var speed: Float
        get() = prefs.getFloat("speed", 1f).coerceIn(.5f, 3f)
        set(value) { prefs.edit().putFloat("speed", value.coerceIn(.5f, 3f)).apply() }
    var sleepDeadline: Long
        get() = if (prefs.getInt("sleepBootCount", -2) == bootCount) prefs.getLong("sleepDeadline", 0L) else 0L
        set(value) { prefs.edit().putLong("sleepDeadline", value).putInt("sleepBootCount", bootCount).apply() }
    var sleepMinutes: Int
        get() = prefs.getInt("sleepMinutes", 0)
        set(value) { prefs.edit().putInt("sleepMinutes", value).apply() }
}


data class StreamInfo(val level: String, val codec: String, val bitrate: Int, val sampleRate: Int, val bits: Int = 0, val isTrial: Boolean = false)
data class CloudQuality(val quality: StreamQuality, val audio: AudioDetails)
data class DownloadSource(val url: String, val codec: String, val quality: StreamQuality)
object PlaybackStreams {
    val records = java.util.concurrent.ConcurrentHashMap<Long, StreamInfo>()
    val qqRecords = java.util.concurrent.ConcurrentHashMap<String, StreamInfo>()

    fun forSong(song: btm.m.auraplayer.data.Song): StreamInfo? =
        if (song.provider == btm.m.auraplayer.data.PROVIDER_QQ) {
            val mid = song.uri.substringAfter("aura://qqmusic/", "").substringBefore('?').trim('/')
            if (mid.isNotEmpty()) qqRecords[mid] else null
        } else if (song.cloud) {
            records[song.id]
        } else {
            null
        }
}
