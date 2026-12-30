package btm.m.auraplayer.playback

import android.content.Context
import btm.m.auraplayer.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

enum class PlayerTheme { AURORA, AURORA_BLUR, BLUR, COLOR, FULLSCREEN, MATERIAL, ONE }
enum class PlayerColorTheme { FOLLOW_APP, LIGHT, DARK }
enum class GlowProgressStyle { OFF, HYPER, ONE }
enum class MaterialPlayerBackground { MATERIAL, BLUR, AURORA, AURORA_BLUR }
enum class PlayerWeather { NONE, SNOW, RAIN }
enum class CoverAnimation { DEFAULT, CARD, BLUR, COVER, PAGE, STACK, VERTICAL_FLIP, HORIZONTAL_FLIP }
enum class CoverTheme { SQUARE, COVERFLOW, TILED, VINYL, BILIBILI }

/** 自动 16:9 只在当前是 B 站曲目且开关开启时生效；不改写用户保存的 coverTheme，切回其他音源即还原。 */
internal fun resolveConfiguredCoverTheme(
    configured: CoverTheme,
    isBilibiliSong: Boolean,
    bilibiliAutoCover16x9: Boolean,
): CoverTheme = if (isBilibiliSong && bilibiliAutoCover16x9) CoverTheme.BILIBILI else configured
enum class StatusBarHideMode { NEVER, ALWAYS, NOW_PLAYING_ONLY, LANDSCAPE_ONLY }
enum class LyricCopyMode {
    ASK_EVERY_TIME,
    ORIGINAL_ONLY,
    ORIGINAL_AND_TRANSLATION,
    ORIGINAL_AND_PRONUNCIATION,
    ORIGINAL_PRONUNCIATION_AND_TRANSLATION,
    PRONUNCIATION_AND_TRANSLATION,
}
enum class LyricTheme {
    BLUR,
    DEEP_STAR_SEA,
    AFTERGLOW_SHORE,
    STREAMING_SHADOWS,
    LIGHT_YEAR_DRIFT,
    NEON_CITY,
    WIND_LETTER,
    STAR_MOON,
    LIME_SODA,
    MONET_GARDEN,
    FADED_FILM,
    TOKYO_CITYSCAPE,
}

enum class TokyoSceneTime {
    FOLLOW_SYSTEM,
    DAWN,
    MORNING,
    NOON,
    DUSK,
    NIGHT,
}

enum class TokyoSceneLandmark {
    CITY_WALK,
    SHIBUYA_CROSSING,
    TOKYO_TOWER,
    SHINJUKU_NEON,
    ASAKUSA_LANTERN,
    ODAIBA_BAY,
}

internal const val PARALLAX_SENSITIVITY_MIN = 0.2f
internal const val PARALLAX_SENSITIVITY_MAX = 2.5f
internal const val PARALLAX_SENSITIVITY_DEFAULT = 1.0f
internal const val LYRIC_SCALE_MIN_PERCENT = -100f
internal const val LYRIC_SCALE_MAX_PERCENT = 200f
internal const val LYRIC_SCALE_DEFAULT_PERCENT = 0f
internal val IMMERSIVE_REFRESH_RATE_OPTIONS = listOf(120, 90, 60, 40)
internal const val IMMERSIVE_REFRESH_RATE_DEFAULT_HZ = 60

internal fun clampImmersiveRefreshRate(value: Int): Int =
    value.takeIf { it in IMMERSIVE_REFRESH_RATE_OPTIONS } ?: IMMERSIVE_REFRESH_RATE_DEFAULT_HZ

internal fun clampParallaxSensitivity(value: Float): Float {
    if (!value.isFinite()) return PARALLAX_SENSITIVITY_DEFAULT
    return ((value.coerceIn(PARALLAX_SENSITIVITY_MIN, PARALLAX_SENSITIVITY_MAX) * 10f).roundToInt() / 10f)
}

internal fun clampLyricScalePercent(value: Float): Float {
    if (!value.isFinite()) return LYRIC_SCALE_DEFAULT_PERCENT
    val rounded = (value.coerceIn(LYRIC_SCALE_MIN_PERCENT, LYRIC_SCALE_MAX_PERCENT) * 10f).roundToInt() / 10f
    return if (rounded == -0.0f) 0f else rounded
}

internal fun lyricScaleMultiplier(percent: Float): Float =
    (1f + clampLyricScalePercent(percent) / 100f).coerceAtLeast(0f)

internal fun formatLyricScalePercent(percent: Float): String =
    String.format(Locale.US, "%.1f%%", clampLyricScalePercent(percent))

internal fun shouldPromptLyricThemePowerNotice(
    target: LyricTheme,
    dismissed: Boolean,
): Boolean = target != LyricTheme.BLUR && !dismissed

internal fun shouldPromptSpatialLyricsPowerNotice(
    enabling: Boolean,
    dismissed: Boolean,
): Boolean = enabling && !dismissed

internal fun shouldPromptSpatialCoverPowerNotice(
    enabling: Boolean,
    dismissed: Boolean,
): Boolean = enabling && !dismissed

data class NowPlayingConfig(
    val theme: PlayerTheme = PlayerTheme.AURORA,
    val blur: Int = 0,
    val weather: PlayerWeather = PlayerWeather.NONE,
    val coverAnimation: CoverAnimation = CoverAnimation.DEFAULT,
    val immersiveCover: Boolean = false,
    val appleMusicAnimatedCover: Boolean = false,
    val albumAnimatedCover: Boolean = false,
    val appleMusicAlbumRecordLabel: Boolean = false,
    val appleMusicArtistArtwork: Boolean = false,
    val artistAnimatedCover: Boolean = false,
    val artistWordmarkLogo: Boolean = true,
    val coverTheme: CoverTheme = CoverTheme.SQUARE,
    /** B 站音源自动切到 16:9 视频封面样式；不覆盖用户原 coverTheme，切回其他音源自动恢复。 */
    val bilibiliAutoCover16x9: Boolean = false,
    val tiledSwitchDwellSeconds: Float = 2.0f,
    val coverflowParallax: Boolean = false,
    val coverflowParallaxSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val tiledParallax: Boolean = false,
    val tiledParallaxSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val landscapeAutoCoverflow: Boolean = false,
    val showVolume: Boolean = true,
    val openFromNotification: Boolean = true,
    val keepLyricsAwake: Boolean = false,
    val showAudioInfo: Boolean = true,
    val swipeTracks: Boolean = true,
    /** 歌单列表单击歌曲只播放当前这首，而不是把整个歌单塞进队列。 */
    val singleTapPlaysOnlySong: Boolean = false,
    /** 歌曲行左右滑快捷操作：右滑收藏、左滑加入下一首播放；可关闭避免误触。 */
    val songRowSwipeActions: Boolean = true,
    /** 封面模式歌手行显示歌词：把播放页歌手行替换为当前歌词，带换行过渡与逐字高亮。 */
    val coverArtistLyrics: Boolean = false,
    val immersiveLyrics: Boolean = false,
    val immersiveSeconds: Int = 5,
    /** 歌词双击跳转：关闭时单击歌词直接跳转；开启后需双击歌词才跳转。 */
    val lyricDoubleTapSeek: Boolean = false,
    /** 首句人声前显示 Apple Music 风格呼吸三点等待动画。 */
    val lyricIntroDots: Boolean = true,
    /** AI 逐字歌词（实验）：网络借真实逐字轴 + 端侧能量/起音对齐，默认关闭。 */
    val aiWordLyrics: Boolean = false,
    /** 沉浸歌词低功耗：30Hz、降亮度、关闭歌词模糊/发光/逐字与背景模糊、暂停封面/背景动效。关闭后恢复完整动效并使用沉浸歌词刷新率档位。 */
    val immersiveLowPower: Boolean = true,
    /** 沉浸歌词完整动效时的刷新率上限，可选 120/90/60/40Hz；低功耗（30Hz）与模拟 AOD（10Hz）不受此项影响。 */
    val immersiveRefreshRateHz: Int = IMMERSIVE_REFRESH_RATE_DEFAULT_HZ,
    /** 模拟 AOD：歌词/封面/列表模式静置 15 秒后进入纯黑低亮显示，降低刷新的目标档位，触摸立即退出。 */
    val simulatedAod: Boolean = false,
    val fullscreenGlass: Boolean = true,
    val materialBackground: MaterialPlayerBackground = MaterialPlayerBackground.MATERIAL,
    val materialColorMix: Int = 50,
    val glowProgress: GlowProgressStyle = GlowProgressStyle.OFF,
    /** 进度条缓冲段：在播放进度条上叠加半透明色显示已缓存区间。 */
    val showBufferedProgress: Boolean = true,
    val lyricTheme: LyricTheme = LyricTheme.BLUR,
    val tokyoSceneTime: TokyoSceneTime = TokyoSceneTime.FOLLOW_SYSTEM,
    val tokyoSceneLandmark: TokyoSceneLandmark = TokyoSceneLandmark.CITY_WALK,
    val lyricThemePowerNoticeDismissed: Boolean = false,
    val spatialLyrics: Boolean = false,
    val spatialLyricsSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val spatialLyricsPowerNoticeDismissed: Boolean = false,
    val spatialCover: Boolean = false,
    val spatialCoverSensitivity: Float = PARALLAX_SENSITIVITY_DEFAULT,
    val spatialCoverPowerNoticeDismissed: Boolean = false,
    val spatialCoverDepthModel: String = "depth_anything_v2_small",
    val spatialCoverMattingModel: String = "matting_u2netp",
    val spatialCoverHardwareAcceleration: Boolean = true,
    val spatialCoverViewActive: Boolean = true,
    val mainLyricScalePercent: Float = LYRIC_SCALE_DEFAULT_PERCENT,
    val bgLyricScalePercent: Float = LYRIC_SCALE_DEFAULT_PERCENT,
    val statusBarHideMode: StatusBarHideMode = StatusBarHideMode.NEVER,
    val lyricCopyMode: LyricCopyMode = LyricCopyMode.ASK_EVERY_TIME,
    val colorThemes: Map<PlayerTheme, PlayerColorTheme> = emptyMap(),
    val lyricSizeInMoreSheet: Boolean = false,
    /** 将歌词翻译/发音按钮收进「更多」面板，隐藏播放页上的翻译按钮；歌词大小会随之一并进入「更多」。 */
    val singAndTranslationInMoreSheet: Boolean = false,
    /** 将人声与伴奏分离胶囊收进「更多」面板，隐藏播放页右侧的分离控件。 */
    val vocalSepInMoreSheet: Boolean = false,
    val preferEmbeddedLyrics: Boolean = true,
    val preferLyricLibrary: Boolean = true,
    /** 蓝牙歌词：把当前歌词行写入媒体会话 TITLE，让蓝牙耳机/车机显示歌词。 */
    val bluetoothLyrics: Boolean = false,
    /** ColorOS 锁屏逐字歌词：把完整歌词时间轴发布到平台 MediaSession 的 lyricInfo 字段。 */
    val colorOsLyrics: Boolean = false,
) {
    val usesArtworkBackground: Boolean
        get() = theme == PlayerTheme.AURORA_BLUR ||
            theme == PlayerTheme.BLUR ||
            theme == PlayerTheme.FULLSCREEN ||
            (theme == PlayerTheme.MATERIAL && (materialBackground == MaterialPlayerBackground.BLUR || materialBackground == MaterialPlayerBackground.AURORA_BLUR))

    val hasBlurControl: Boolean
        get() = theme == PlayerTheme.BLUR ||
            theme == PlayerTheme.AURORA_BLUR ||
            (theme == PlayerTheme.MATERIAL && (materialBackground == MaterialPlayerBackground.BLUR || materialBackground == MaterialPlayerBackground.AURORA_BLUR))
    // 0 keeps the existing default. Negative values approach clear, positive values add blur.
    val blurRadius get() = if (blur < 0) 48f * (blur.coerceAtLeast(-64) + 64) / 64 else 48f + blur.coerceAtMost(96)

    fun colorThemeFor(target: PlayerTheme = theme): PlayerColorTheme =
        colorThemes[target] ?: PlayerColorTheme.FOLLOW_APP

    fun withColorTheme(value: PlayerColorTheme, target: PlayerTheme = theme): NowPlayingConfig =
        copy(colorThemes = colorThemes + (target to value))

    fun resolveDarkTheme(appDark: Boolean, target: PlayerTheme = theme): Boolean = when (colorThemeFor(target)) {
        PlayerColorTheme.FOLLOW_APP -> appDark
        PlayerColorTheme.LIGHT -> false
        PlayerColorTheme.DARK -> true
    }
}

/**
 * 这些安装包名沿用各伪装支线的首次启动默认开启行为：
 * 旧 vivo/Apple Music、kugou、universal(咪咕) flavor 通过 BuildConfig 开关开启，
 * 主线 APK 后处理重打包出的伪装包则靠这里的运行时包名判断生效。
 */
private val COLOR_OS_LYRICS_DEFAULT_ON_PACKAGES = setOf(
    "com.apple.android.music",
    "com.kugou.android",
    "cmccwm.mobilemusic",
)

/** 首次启动是否默认打开 ColorOS 锁屏歌词：兼容旧 flavor 编译开关与重打包伪装包的运行时包名。 */
internal fun isColorOsLyricsDefaultOn(packageName: String, buildDefault: Boolean): Boolean =
    buildDefault || packageName in COLOR_OS_LYRICS_DEFAULT_ON_PACKAGES

/** Dedicated appearance/interaction storage, shared by settings, activity and player. */
class NowPlayingSettings(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences("aura.now-playing.v1", Context.MODE_PRIVATE)
    private val colorOsLyricsDefaultOn = isColorOsLyricsDefaultOn(appContext.packageName, BuildConfig.DEFAULT_COLOR_OS_LYRICS)
    private val mutable = MutableStateFlow(loadInitial())
    val state = mutable.asStateFlow()

    private fun loadInitial(): NowPlayingConfig {
        var current = NowPlayingCodec.decode(prefs.getString("config", "{}")!!)
        // 回退上一版误加的一次性默认开启迁移：被它改成 true 的配置恢复为默认关闭。
        if (prefs.getBoolean("migration.single_tap_default_on", false)) {
            current = if (current.singleTapPlaysOnlySong) current.copy(singleTapPlaysOnlySong = false) else current
            prefs.edit()
                .putString("config", NowPlayingCodec.encode(current))
                .remove("migration.single_tap_default_on")
                .apply()
        }
        // ColorOS 锁屏歌词支线（酷狗/Apple/咪咕等 flavor 与重打包伪装包）首次启动/升级后默认打开 ColorOS 锁屏歌词，只迁移一次，之后尊重用户开关。
        if (colorOsLyricsDefaultOn && !prefs.getBoolean("migration.coloros_lyrics_branch_on", false)) {
            current = current.copy(colorOsLyrics = true)
            prefs.edit()
                .putString("config", NowPlayingCodec.encode(current))
                .putBoolean("migration.coloros_lyrics_branch_on", true)
                .apply()
        }
        return current
    }

    fun update(change: (NowPlayingConfig) -> NowPlayingConfig) {
        val next = change(mutable.value).let {
            it.copy(
                blur = it.blur.coerceIn(-64, 96),
                immersiveSeconds = it.immersiveSeconds.coerceIn(0, 30),
                immersiveRefreshRateHz = clampImmersiveRefreshRate(it.immersiveRefreshRateHz),
                materialColorMix = it.materialColorMix.coerceIn(0, 100),
                tiledSwitchDwellSeconds = ((it.tiledSwitchDwellSeconds.coerceIn(0.1f, 5.0f) * 10f).roundToInt() / 10f),
                coverflowParallaxSensitivity = clampParallaxSensitivity(it.coverflowParallaxSensitivity),
                tiledParallaxSensitivity = clampParallaxSensitivity(it.tiledParallaxSensitivity),
                spatialLyricsSensitivity = clampParallaxSensitivity(it.spatialLyricsSensitivity),
                spatialCoverSensitivity = clampParallaxSensitivity(it.spatialCoverSensitivity),
                mainLyricScalePercent = clampLyricScalePercent(it.mainLyricScalePercent),
                bgLyricScalePercent = clampLyricScalePercent(it.bgLyricScalePercent),
            )
        }
        mutable.value = next
        prefs.edit().putString("config", NowPlayingCodec.encode(next)).apply()
        btm.m.auraplayer.widget.WidgetUpdateCoordinator.requestUpdate(appContext)
    }
}

internal object NowPlayingCodec {
    fun encode(c: NowPlayingConfig): String = JSONObject().apply {
        put("theme", c.theme.name)
        if (c.colorThemes.isNotEmpty()) {
            put("colorThemes", JSONObject().apply {
                c.colorThemes.forEach { (playerTheme, colorTheme) -> put(playerTheme.name, colorTheme.name) }
            })
        }
        put("blur", c.blur); put("weather", c.weather.name)
        put("coverAnimation", c.coverAnimation.name); put("immersiveCover", c.immersiveCover); put("showVolume", c.showVolume)
        put("openFromNotification", c.openFromNotification); put("keepLyricsAwake", c.keepLyricsAwake)
        put("showAudioInfo", c.showAudioInfo); put("swipeTracks", c.swipeTracks)
        put("singleTapPlaysOnlySong", c.singleTapPlaysOnlySong)
        put("songRowSwipeActions", c.songRowSwipeActions)
        put("coverArtistLyrics", c.coverArtistLyrics)
        put("immersiveLyrics", c.immersiveLyrics); put("immersiveSeconds", c.immersiveSeconds)
        put("lyricDoubleTapSeek", c.lyricDoubleTapSeek)
        put("lyricIntroDots", c.lyricIntroDots)
        put("aiWordLyrics", c.aiWordLyrics)
        put("immersiveLowPower", c.immersiveLowPower)
        put("immersiveRefreshRateHz", c.immersiveRefreshRateHz)
        put("simulatedAod", c.simulatedAod)
        put("fullscreenGlass", c.fullscreenGlass); put("materialBackground", c.materialBackground.name)
        put("materialColorMix", c.materialColorMix); put("glowProgress", c.glowProgress.name)
        put("showBufferedProgress", c.showBufferedProgress)
        put("lyricTheme", c.lyricTheme.name)
        put("tokyoSceneTime", c.tokyoSceneTime.name)
        put("tokyoSceneLandmark", c.tokyoSceneLandmark.name)
        put("lyricThemePowerNoticeDismissed", c.lyricThemePowerNoticeDismissed)
        put("spatialLyrics", c.spatialLyrics)
        put("spatialLyricsSensitivity", c.spatialLyricsSensitivity.toDouble())
        put("spatialLyricsPowerNoticeDismissed", c.spatialLyricsPowerNoticeDismissed)
        put("spatialCover", c.spatialCover)
        put("spatialCoverSensitivity", c.spatialCoverSensitivity.toDouble())
        put("spatialCoverPowerNoticeDismissed", c.spatialCoverPowerNoticeDismissed)
        put("spatialCoverDepthModel", c.spatialCoverDepthModel)
        put("spatialCoverMattingModel", c.spatialCoverMattingModel)
        put("spatialCoverHardwareAcceleration", c.spatialCoverHardwareAcceleration)
        put("spatialCoverViewActive", c.spatialCoverViewActive)
        put("appleMusicAnimatedCover", c.appleMusicAnimatedCover)
        put("albumAnimatedCover", c.albumAnimatedCover)
        put("appleMusicAlbumRecordLabel", c.appleMusicAlbumRecordLabel)
        put("appleMusicArtistArtwork", c.appleMusicArtistArtwork)
        put("artistAnimatedCover", c.artistAnimatedCover)
        put("artistWordmarkLogo", c.artistWordmarkLogo)
        put("coverTheme", c.coverTheme.name)
        put("bilibiliAutoCover16x9", c.bilibiliAutoCover16x9)
        put("tiledSwitchDwellSeconds", c.tiledSwitchDwellSeconds.toDouble())
        put("coverflowParallax", c.coverflowParallax)
        put("coverflowParallaxSensitivity", c.coverflowParallaxSensitivity.toDouble())
        put("tiledParallax", c.tiledParallax)
        put("tiledParallaxSensitivity", c.tiledParallaxSensitivity.toDouble())
        put("landscapeAutoCoverflow", c.landscapeAutoCoverflow)
        put("mainLyricScalePercent", c.mainLyricScalePercent.toDouble())
        put("bgLyricScalePercent", c.bgLyricScalePercent.toDouble())
        put("statusBarHideMode", c.statusBarHideMode.name)
        put("lyricCopyMode", c.lyricCopyMode.name)
        put("lyricSizeInMoreSheet", c.lyricSizeInMoreSheet)
        put("singAndTranslationInMoreSheet", c.singAndTranslationInMoreSheet)
        put("vocalSepInMoreSheet", c.vocalSepInMoreSheet)
        put("preferEmbeddedLyrics", c.preferEmbeddedLyrics)
        put("preferLyricLibrary", c.preferLyricLibrary)
        put("bluetoothLyrics", c.bluetoothLyrics)
        put("colorOsLyrics", c.colorOsLyrics)
    }.toString()
    fun decode(raw: String): NowPlayingConfig = runCatching {
        val j = JSONObject(raw); val defaults = NowPlayingConfig()
        val colorThemesObj = j.optJSONObject("colorThemes")
        val parsedColorThemes = buildMap {
            if (colorThemesObj != null) {
                for (playerTheme in PlayerTheme.entries) {
                    val rawMode = colorThemesObj.optString(playerTheme.name, "")
                    val parsedMode = PlayerColorTheme.entries.firstOrNull { it.name == rawMode }
                    if (parsedMode != null) put(playerTheme, parsedMode)
                }
            }
        }
        defaults.copy(
            theme = PlayerTheme.entries.firstOrNull { it.name == j.optString("theme") } ?: defaults.theme,
            colorThemes = parsedColorThemes,
            blur = j.optInt("blur", 0).coerceIn(-64, 96),
            weather = PlayerWeather.entries.firstOrNull { it.name == j.optString("weather") } ?: defaults.weather,
            coverAnimation = CoverAnimation.entries.firstOrNull { it.name == j.optString("coverAnimation") } ?: defaults.coverAnimation,
            immersiveCover = j.optBoolean("immersiveCover", defaults.immersiveCover),
            showVolume = j.optBoolean("showVolume", defaults.showVolume),
            openFromNotification = j.optBoolean("openFromNotification", defaults.openFromNotification),
            keepLyricsAwake = j.optBoolean("keepLyricsAwake", defaults.keepLyricsAwake),
            showAudioInfo = j.optBoolean("showAudioInfo", defaults.showAudioInfo),
            swipeTracks = j.optBoolean("swipeTracks", defaults.swipeTracks),
            singleTapPlaysOnlySong = j.optBoolean("singleTapPlaysOnlySong", defaults.singleTapPlaysOnlySong),
            songRowSwipeActions = j.optBoolean("songRowSwipeActions", defaults.songRowSwipeActions),
            coverArtistLyrics = j.optBoolean("coverArtistLyrics", defaults.coverArtistLyrics),
            immersiveLyrics = j.optBoolean("immersiveLyrics", defaults.immersiveLyrics),
            immersiveSeconds = j.optInt("immersiveSeconds", defaults.immersiveSeconds).coerceIn(0, 30),
            lyricDoubleTapSeek = j.optBoolean("lyricDoubleTapSeek", defaults.lyricDoubleTapSeek),
            lyricIntroDots = j.optBoolean("lyricIntroDots", defaults.lyricIntroDots),
            aiWordLyrics = j.optBoolean("aiWordLyrics", defaults.aiWordLyrics),
            immersiveLowPower = j.optBoolean("immersiveLowPower", defaults.immersiveLowPower),
            immersiveRefreshRateHz = clampImmersiveRefreshRate(j.optInt("immersiveRefreshRateHz", defaults.immersiveRefreshRateHz)),
            simulatedAod = j.optBoolean("simulatedAod", j.optBoolean("simulatedAodInImmersive", defaults.simulatedAod)),
            fullscreenGlass = j.optBoolean("fullscreenGlass", defaults.fullscreenGlass),
            materialBackground = MaterialPlayerBackground.entries.firstOrNull { it.name == j.optString("materialBackground") } ?: defaults.materialBackground,
            materialColorMix = j.optInt("materialColorMix", defaults.materialColorMix).coerceIn(0, 100),
            glowProgress = GlowProgressStyle.entries.firstOrNull { it.name == j.optString("glowProgress") } ?: defaults.glowProgress,
            showBufferedProgress = j.optBoolean("showBufferedProgress", defaults.showBufferedProgress),
            lyricTheme = LyricTheme.entries.firstOrNull { it.name == j.optString("lyricTheme") } ?: defaults.lyricTheme,
            tokyoSceneTime = TokyoSceneTime.entries.firstOrNull { it.name == j.optString("tokyoSceneTime") } ?: defaults.tokyoSceneTime,
            tokyoSceneLandmark = TokyoSceneLandmark.entries.firstOrNull { it.name == j.optString("tokyoSceneLandmark") } ?: defaults.tokyoSceneLandmark,
            lyricThemePowerNoticeDismissed = j.optBoolean("lyricThemePowerNoticeDismissed", defaults.lyricThemePowerNoticeDismissed),
            spatialLyrics = j.optBoolean("spatialLyrics", defaults.spatialLyrics),
            spatialLyricsSensitivity = j.optDouble(
                "spatialLyricsSensitivity",
                defaults.spatialLyricsSensitivity.toDouble(),
            ).toFloat().let(::clampParallaxSensitivity),
            spatialLyricsPowerNoticeDismissed = j.optBoolean("spatialLyricsPowerNoticeDismissed", defaults.spatialLyricsPowerNoticeDismissed),
            spatialCover = j.optBoolean("spatialCover", defaults.spatialCover),
            spatialCoverSensitivity = j.optDouble(
                "spatialCoverSensitivity",
                defaults.spatialCoverSensitivity.toDouble(),
            ).toFloat().let(::clampParallaxSensitivity),
            spatialCoverPowerNoticeDismissed = j.optBoolean("spatialCoverPowerNoticeDismissed", defaults.spatialCoverPowerNoticeDismissed),
            spatialCoverDepthModel = j.optString("spatialCoverDepthModel", defaults.spatialCoverDepthModel).ifBlank { defaults.spatialCoverDepthModel },
            spatialCoverMattingModel = j.optString("spatialCoverMattingModel", defaults.spatialCoverMattingModel).ifBlank { defaults.spatialCoverMattingModel },
            spatialCoverHardwareAcceleration = j.optBoolean("spatialCoverHardwareAcceleration", defaults.spatialCoverHardwareAcceleration),
            spatialCoverViewActive = j.optBoolean("spatialCoverViewActive", defaults.spatialCoverViewActive),
            appleMusicAnimatedCover = j.optBoolean("appleMusicAnimatedCover", defaults.appleMusicAnimatedCover),
            albumAnimatedCover = j.optBoolean("albumAnimatedCover", defaults.albumAnimatedCover),
            appleMusicAlbumRecordLabel = j.optBoolean("appleMusicAlbumRecordLabel", defaults.appleMusicAlbumRecordLabel),
            appleMusicArtistArtwork = j.optBoolean("appleMusicArtistArtwork", defaults.appleMusicArtistArtwork),
            artistAnimatedCover = j.optBoolean("artistAnimatedCover", defaults.artistAnimatedCover),
            artistWordmarkLogo = j.optBoolean("artistWordmarkLogo", defaults.artistWordmarkLogo),
            coverTheme = run {
                val parsed = CoverTheme.entries.firstOrNull { it.name == j.optString("coverTheme") } ?: defaults.coverTheme
                // 旧版独立「黑胶封面旋转」开关迁移为封面主题里的「黑胶」选项。
                if (j.optBoolean("vinylSpin", false) && parsed == CoverTheme.SQUARE) CoverTheme.VINYL else parsed
            },
            bilibiliAutoCover16x9 = j.optBoolean("bilibiliAutoCover16x9", defaults.bilibiliAutoCover16x9),
            tiledSwitchDwellSeconds = ((j.optDouble("tiledSwitchDwellSeconds", defaults.tiledSwitchDwellSeconds.toDouble()).toFloat().coerceIn(0.1f, 5.0f) * 10f).roundToInt() / 10f),
            coverflowParallax = j.optBoolean("coverflowParallax", defaults.coverflowParallax),
            coverflowParallaxSensitivity = j.optDouble(
                "coverflowParallaxSensitivity",
                defaults.coverflowParallaxSensitivity.toDouble(),
            ).toFloat().let(::clampParallaxSensitivity),
            tiledParallax = j.optBoolean("tiledParallax", defaults.tiledParallax),
            tiledParallaxSensitivity = j.optDouble(
                "tiledParallaxSensitivity",
                defaults.tiledParallaxSensitivity.toDouble(),
            ).toFloat().let(::clampParallaxSensitivity),
            landscapeAutoCoverflow = j.optBoolean("landscapeAutoCoverflow", defaults.landscapeAutoCoverflow),
            mainLyricScalePercent = j.optDouble(
                "mainLyricScalePercent",
                defaults.mainLyricScalePercent.toDouble(),
            ).toFloat().let(::clampLyricScalePercent),
            bgLyricScalePercent = j.optDouble(
                "bgLyricScalePercent",
                defaults.bgLyricScalePercent.toDouble(),
            ).toFloat().let(::clampLyricScalePercent),
            statusBarHideMode = StatusBarHideMode.entries.firstOrNull { it.name == j.optString("statusBarHideMode") }
                ?: defaults.statusBarHideMode,
            lyricCopyMode = LyricCopyMode.entries.firstOrNull { it.name == j.optString("lyricCopyMode") }
                ?: defaults.lyricCopyMode,
            lyricSizeInMoreSheet = j.optBoolean("lyricSizeInMoreSheet", defaults.lyricSizeInMoreSheet),
            singAndTranslationInMoreSheet = j.optBoolean("singAndTranslationInMoreSheet", defaults.singAndTranslationInMoreSheet),
            vocalSepInMoreSheet = j.optBoolean("vocalSepInMoreSheet", defaults.vocalSepInMoreSheet),
            preferEmbeddedLyrics = j.optBoolean("preferEmbeddedLyrics", defaults.preferEmbeddedLyrics),
            preferLyricLibrary = j.optBoolean("preferLyricLibrary", defaults.preferLyricLibrary),
            bluetoothLyrics = j.optBoolean("bluetoothLyrics", defaults.bluetoothLyrics),
            colorOsLyrics = j.optBoolean("colorOsLyrics", defaults.colorOsLyrics),
        )
    }.getOrDefault(NowPlayingConfig())
}
