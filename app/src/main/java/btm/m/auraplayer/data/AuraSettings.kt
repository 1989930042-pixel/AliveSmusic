package btm.m.auraplayer.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

internal val homeContentSources = listOf("local", "netease", PROVIDER_QQ, PROVIDER_KUGOU, PROVIDER_BILIBILI, PROVIDER_SODA, PROVIDER_BODIAN, PROVIDER_KUWO)

/** 云端音乐音源列表（按「我的」页面展示顺序）。 */
internal val CLOUD_MUSIC_SOURCES = listOf("netease", PROVIDER_QQ, PROVIDER_KUGOU, PROVIDER_BILIBILI, PROVIDER_SODA, PROVIDER_BODIAN, PROVIDER_KUWO)
internal val DEFAULT_CLOUD_VISIBLE_SOURCES: Set<String> = CLOUD_MUSIC_SOURCES.toSet()
internal val CLOUD_SOURCE_VALUES: Set<String> = CLOUD_MUSIC_SOURCES.toSet()
/** 搜索「全部聚合」伪音源：在全部已登录云端音源中合并搜索。 */
internal const val CLOUD_SEARCH_SOURCE_ALL = "all"

/** 「我的」页面展示的云端音源至少保留一个，未知值一律丢弃。 */
internal fun normalizeCloudVisibleSources(values: Set<String>?): Set<String> {
    val filtered = CLOUD_MUSIC_SOURCES.filterTo(LinkedHashSet()) { it in values.orEmpty() }
    return filtered.ifEmpty { DEFAULT_CLOUD_VISIBLE_SOURCES }
}

internal fun normalizeHomeContent(value: String?) = when (value) {
    "cloud", "netease" -> "netease"
    PROVIDER_QQ -> PROVIDER_QQ
    PROVIDER_KUGOU -> PROVIDER_KUGOU
    PROVIDER_BILIBILI -> PROVIDER_BILIBILI
    PROVIDER_SODA -> PROVIDER_SODA
    PROVIDER_BODIAN -> PROVIDER_BODIAN
    PROVIDER_KUWO -> PROVIDER_KUWO
    else -> "local"
}

/** 读取持久化的导航材质：必须完整保留所有可选材质（含「流畅材质」），未知值才回退 Alive 材质。 */
internal fun decodeNavigationPreference(raw: String?): String = when (raw) {
    "liquid_glass" -> "liquid_glass"
    "smooth" -> "smooth"
    else -> "hyper_os"
}

internal val NAVIGATION_OFFSET_DP_RANGE = -64..96
internal val UI_SCALE_PERCENT_HUNDREDTHS_RANGE = 4_000..20_000
internal val SEAMLESS_SPEED_RANGE = 0.5f..2.0f
internal val SEAMLESS_DIM_RANGE = 0f..0.6f
internal const val DEFAULT_SEAMLESS_DIM = 0.32f
internal val SEAMLESS_BACKDROP_BLUR_RANGE = 0f..2f
internal const val DEFAULT_SEAMLESS_BACKDROP_BLUR = 1f
internal const val DEFAULT_UI_SCALE_PERCENT = 100
internal val LOCAL_BANNER_HEIGHT_DP_RANGE = 80..360
internal val HOME_BACKGROUND_BLUR_DP_RANGE = 8..120
internal val HOME_SIDEBAR_WIDTH_PERCENT_RANGE = 76..92
internal val HOME_SIDEBAR_CORNER_DP_RANGE = 0..48
internal val HOME_SIDEBAR_BLUR_OFFSET_RANGE = -64..72
internal val HOME_SIDEBAR_TOP_SONG_LIMITS = listOf(3, 6, 10)
internal val HOME_SIDEBAR_TOP_ALBUM_LIMITS = listOf(2, 4, 6)
internal val SEARCH_DEBOUNCE_MS_RANGE = 100..800
internal val SEARCH_HISTORY_LIMITS = listOf(5, 10, 15, 20)
internal val SEARCH_BACKGROUND_PERCENT_RANGE = -100..100
internal val SEARCH_BACKGROUND_DARKEN_PERCENT_RANGE = 0..100

enum class SearchMaterial(
    val key: String,
    val glassMaterial: AppGlassMaterial?,
) {
    FOLLOW_GLOBAL("follow_global", null),
    HYPER_GLASS("hyper_glass", AppGlassMaterial.HYPER_GLASS),
    LIQUID_GLASS("liquid_glass", AppGlassMaterial.GLASS),
    SOLID("solid", AppGlassMaterial.GLASS);

    companion object {
        fun fromKey(key: String?): SearchMaterial = entries.firstOrNull { it.key == key } ?: FOLLOW_GLOBAL
    }
}

enum class SearchContentScope(val key: String) {
    LOCAL("local"),
    CLOUD("cloud");

    companion object {
        val ALL_SET: Set<SearchContentScope> = entries.toSet()
        fun fromKey(raw: String?): SearchContentScope? = entries.firstOrNull { it.key == raw }
    }
}

enum class LocalSearchField(val key: String) {
    TITLE("title"),
    ARTIST("artist"),
    ALBUM("album"),
    FILENAME("filename");

    companion object {
        val DEFAULT_SET: Set<LocalSearchField> = setOf(TITLE, ARTIST, ALBUM)
        fun fromKey(raw: String?): LocalSearchField? = entries.firstOrNull { it.key == raw }
    }
}

data class SearchSettingsConfig(
    val sources: Set<SearchContentScope> = SearchContentScope.ALL_SET,
    val defaultScope: SearchContentScope = SearchContentScope.LOCAL,
    val showCategoryTabs: Boolean = true,
    val defaultCategory: SearchCategory = SearchCategory.ALL,
    val localFields: Set<LocalSearchField> = LocalSearchField.DEFAULT_SET,
    val multiKeyword: Boolean = true,
    val ignoreCase: Boolean = true,
    val prioritizeTitleMatch: Boolean = true,
    val autoFocusKeyboard: Boolean = true,
    val restoreSearchOnBack: Boolean = false,
    val rememberQuery: Boolean = true,
    val rememberFilters: Boolean = false,
    val historyEnabled: Boolean = true,
    val historyLimit: Int = 10,
    val debounceMs: Int = 300,
    val closeOnPlay: Boolean = false,
    val showResultMore: Boolean = true,
    val material: SearchMaterial = SearchMaterial.FOLLOW_GLOBAL,
    val fullScreenBlurPercent: Int = 0,
    val fullScreenOpacityPercent: Int = 0,
    val fullScreenDarkenPercent: Int = 30,
    val searchLyrics: Boolean = true,
) {
    internal val fullScreenBlurScale: Float get() = 1f + fullScreenBlurPercent / 100f

    internal fun categories(scope: SearchContentScope, cloudSource: String): List<SearchCategory> {
        val cloud = scope == SearchContentScope.CLOUD
        val aggregate = cloud && cloudSource == CLOUD_SEARCH_SOURCE_ALL
        val bilibili = cloud && cloudSource == PROVIDER_BILIBILI
        // 汽水 / 波点 / 酷我搜索当前只提供单曲命中；不能再把它们当网易云展示专辑/歌手/歌词/声音/播客，
        // 否则用户切到这些筛选后必然空列表。
        val songOnly = cloud && (aggregate || cloudSource == PROVIDER_SODA ||
            cloudSource == PROVIDER_BODIAN || cloudSource == PROVIDER_KUWO)
        val netease = cloud && cloudSource != PROVIDER_QQ && cloudSource != PROVIDER_KUGOU &&
            cloudSource != PROVIDER_BILIBILI && cloudSource != CLOUD_SEARCH_SOURCE_ALL &&
            cloudSource != PROVIDER_SODA && cloudSource != PROVIDER_BODIAN && cloudSource != PROVIDER_KUWO
        return SearchCategory.entries.filter { category ->
            when (category) {
                SearchCategory.ALL, SearchCategory.SONG -> true
                else -> if (songOnly) false else when (category) {
                    SearchCategory.LYRICS -> searchLyrics && !bilibili
                    SearchCategory.VOICE, SearchCategory.BLOG -> netease
                    SearchCategory.ALBUM, SearchCategory.ARTIST -> !bilibili
                    else -> true
                }
            }
        }
    }

    fun effectiveSources(cloudDisabled: Boolean): Set<SearchContentScope> =
        if (cloudDisabled) setOf(SearchContentScope.LOCAL)
        else sources.ifEmpty { setOf(SearchContentScope.LOCAL) }

    fun effectiveDefaultScope(cloudDisabled: Boolean): SearchContentScope {
        val allowed = effectiveSources(cloudDisabled)
        return if (defaultScope in allowed) defaultScope else allowed.first()
    }

    fun normalized(): SearchSettingsConfig {
        val safeSources = sources.ifEmpty { setOf(SearchContentScope.LOCAL) }
        val safeDefault = if (defaultScope in safeSources) defaultScope else safeSources.first()
        val safeFields = localFields.ifEmpty { setOf(LocalSearchField.TITLE) }
        val safeDebounce = ((debounceMs.coerceIn(SEARCH_DEBOUNCE_MS_RANGE) + 25) / 50) * 50
        val safeHistoryLimit = if (historyLimit in SEARCH_HISTORY_LIMITS) historyLimit else 10
        return copy(
            sources = safeSources,
            defaultScope = safeDefault,
            localFields = safeFields,
            historyLimit = safeHistoryLimit,
            debounceMs = safeDebounce.coerceIn(SEARCH_DEBOUNCE_MS_RANGE),
            material = SearchMaterial.FOLLOW_GLOBAL,
            fullScreenBlurPercent = fullScreenBlurPercent.coerceIn(SEARCH_BACKGROUND_PERCENT_RANGE),
            fullScreenOpacityPercent = fullScreenOpacityPercent.coerceIn(SEARCH_BACKGROUND_PERCENT_RANGE),
            fullScreenDarkenPercent = fullScreenDarkenPercent.coerceIn(SEARCH_BACKGROUND_DARKEN_PERCENT_RANGE),
        )
    }
}

enum class SidebarSwipeGesture(val key: String) {
    DISABLED("disabled"),
    LEFT("left"),
    RIGHT("right"),
    BOTH("both");

    companion object {
        fun fromKey(raw: String?): SidebarSwipeGesture = entries.firstOrNull { it.key == raw } ?: DISABLED
    }
}

data class HomeSidebarConfig(
    val enabled: Boolean = true,
    val sources: Set<ListeningSource> = ListeningSource.ALL_SET,
    val defaultPeriod: ArchivePeriod = ArchivePeriod.WEEK,
    val swipeGesture: SidebarSwipeGesture = SidebarSwipeGesture.DISABLED,
    val showHeaderButton: Boolean = true,
    val showDurationCard: Boolean = true,
    val showHeatmap: Boolean = true,
    val showTopSongs: Boolean = true,
    val topSongsLimit: Int = 6,
    val showTopAlbums: Boolean = true,
    val topAlbumsLimit: Int = 4,
    val widthPercent: Int = 86,
    val followScreenCorner: Boolean = true,
    val cornerRadiusDp: Int = 28,
    val showBorder: Boolean = true,
    val sidebarBlurOffset: Int = 0,
    val backdropBlur: Boolean = true,
    val fullScreenBlurOffset: Int = 0,
) {
    fun normalized(): HomeSidebarConfig = copy(
        sources = sources.ifEmpty { setOf(ListeningSource.LOCAL) },
        topSongsLimit = if (topSongsLimit in HOME_SIDEBAR_TOP_SONG_LIMITS) topSongsLimit else 6,
        topAlbumsLimit = if (topAlbumsLimit in HOME_SIDEBAR_TOP_ALBUM_LIMITS) topAlbumsLimit else 4,
        widthPercent = widthPercent.coerceIn(HOME_SIDEBAR_WIDTH_PERCENT_RANGE),
        cornerRadiusDp = cornerRadiusDp.coerceIn(HOME_SIDEBAR_CORNER_DP_RANGE),
        sidebarBlurOffset = sidebarBlurOffset.coerceIn(HOME_SIDEBAR_BLUR_OFFSET_RANGE),
        fullScreenBlurOffset = fullScreenBlurOffset.coerceIn(HOME_SIDEBAR_BLUR_OFFSET_RANGE),
    )
}

enum class LocalBannerStyle {
    NONE,
    ROUNDED_CARD,
    IMMERSIVE,
    IMMERSIVE_GLASS,
    GLASS_POSTER,
    AURORA_AMBIENT,
}

enum class HomeBackgroundStyle {
    DEFAULT,
    COLOR,
    COLOR_BLUR,
}

/** 设置页与底栏页面的背景色来源。 */
enum class PageBackgroundMode(val prefValue: String) {
    DEFAULT("default"),
    CUSTOM("custom"),
    COVER_COLOR("cover_color"),
    COVER_COLOR_BLUR("cover_color_blur"),
    COVER_BLUR("cover_blur");

    companion object {
        fun fromPreference(raw: String?): PageBackgroundMode =
            entries.firstOrNull { it.prefValue == raw } ?: DEFAULT
    }
}

/** 底栏导航页顶部标题的显示方式。 */
enum class NavigationTitleMode(val prefValue: String) {
    COLLAPSED("collapsed"),
    NORMAL("normal"),
    HIDDEN("hidden");

    companion object {
        fun fromPreference(raw: String?): NavigationTitleMode =
            entries.firstOrNull { it.prefValue == raw } ?: NORMAL
    }
}

enum class ColorExtractionMode(val prefValue: String) {
    OFF("off"),
    OKLAB("oklab"),
    MONET("monet");

    companion object {
        fun fromPref(raw: String?, legacyMonet: Boolean = false): ColorExtractionMode = when (raw) {
            "off" -> OFF
            "oklab" -> OKLAB
            "monet" -> MONET
            else -> if (legacyMonet) MONET else OFF
        }
    }
}

enum class BannerMotionPlayMode {
    OFF,
    ONCE,
    REVERSE,
    LOOP,
}

enum class HomeBannerTarget(val imagePrefix: String) {
    LOCAL("banner"),
    NETEASE("netease-banner"),
    QQ("qq-banner"),
    KUGOU("kugou-banner"),
    BILIBILI("bilibili-banner"),
    SODA("soda-banner"),
    BODIAN("bodian-banner"),
    KUWO("kuwo-banner");
}

/** 首页音源对应的用户卡/横幅目标；扩展音源与酷狗等一样支持独立横幅与隐藏用户卡。 */
internal fun homeBannerTargetFor(provider: String?): HomeBannerTarget = when (provider) {
    "netease" -> HomeBannerTarget.NETEASE
    PROVIDER_QQ -> HomeBannerTarget.QQ
    PROVIDER_KUGOU -> HomeBannerTarget.KUGOU
    PROVIDER_BILIBILI -> HomeBannerTarget.BILIBILI
    PROVIDER_SODA -> HomeBannerTarget.SODA
    PROVIDER_BODIAN -> HomeBannerTarget.BODIAN
    PROVIDER_KUWO -> HomeBannerTarget.KUWO
    else -> HomeBannerTarget.LOCAL
}

enum class HomeSectionTarget {
    NETEASE,
    QQ,
    KUGOU,
    SODA,
    BODIAN,
    KUWO;

    val isExtra: Boolean get() = this == SODA || this == BODIAN || this == KUWO
}

/** 扩展音源的首页分区 ID：`song:<sectionId>` 与 `playlist:<sectionId>`，标题由首页数据实时提供。 */
internal fun homeSectionTargetForProvider(provider: String): HomeSectionTarget = when (provider) {
    PROVIDER_SODA -> HomeSectionTarget.SODA
    PROVIDER_BODIAN -> HomeSectionTarget.BODIAN
    PROVIDER_KUWO -> HomeSectionTarget.KUWO
    else -> HomeSectionTarget.KUGOU
}

internal fun homeSectionProvider(target: HomeSectionTarget): String = when (target) {
    HomeSectionTarget.SODA -> PROVIDER_SODA
    HomeSectionTarget.BODIAN -> PROVIDER_BODIAN
    HomeSectionTarget.KUWO -> PROVIDER_KUWO
    else -> ""
}

/** 媒体通知左右两个自定义按钮可执行的动作。 */
enum class NotificationButtonAction(val prefValue: String) {
    NONE("none"),
    FAVORITE("favorite"),
    PLAYBACK_MODE("playback_mode"),
    FLOATING_LYRICS("floating_lyrics"),
    SLEEP_TIMER("sleep_timer"),
    SHARE("share");

    companion object {
        fun fromPreference(raw: String?, default: NotificationButtonAction = NONE): NotificationButtonAction =
            entries.firstOrNull { it.prefValue == raw } ?: default
    }
}

internal val NETEASE_HOME_SECTION_IDS = listOf(
    "daily_radar",
    "liked",
    "personal_fm",
    "shuffle_pick",
    "singles",
    "recent",
    "recommend",
    "charts",
    "banners",
    "follow",
    "discover_albums",
)

internal val QQ_HOME_SECTION_IDS = listOf(
    "daily_radar",
    "liked",
    "shuffle_pick",
    "singles",
    "playlists",
    "charts",
    "discover_albums",
)

internal val KUGOU_HOME_SECTION_IDS = listOf(
    "daily_radar",
    "liked",
    "today_pick",
    "personal_fm",
    "shuffle_pick",
    "singles",
    "playlists",
    "charts",
)

internal fun defaultHomeSectionOrder(target: HomeSectionTarget): List<String> = when (target) {
    HomeSectionTarget.NETEASE -> NETEASE_HOME_SECTION_IDS
    HomeSectionTarget.QQ -> QQ_HOME_SECTION_IDS
    HomeSectionTarget.KUGOU -> KUGOU_HOME_SECTION_IDS
    HomeSectionTarget.SODA, HomeSectionTarget.BODIAN, HomeSectionTarget.KUWO -> emptyList()
}

/** 首页 3D CoverFlow 按分区独立开关；只给真正以横滑卡片展示歌曲/歌单的分区提供开关。 */
internal fun homeSectionSupportsCoverflow(target: HomeSectionTarget, sectionId: String): Boolean = when (target) {
    HomeSectionTarget.NETEASE -> sectionId == "singles" || sectionId == "recommend"
    HomeSectionTarget.QQ -> sectionId == "singles" || sectionId == "playlists"
    HomeSectionTarget.KUGOU -> sectionId == "daily_radar" || sectionId == "singles" || sectionId == "playlists"
    HomeSectionTarget.SODA, HomeSectionTarget.BODIAN, HomeSectionTarget.KUWO ->
        sectionId.startsWith("song:") || sectionId.startsWith("playlist:")
}

internal fun homeCoverflowKey(target: HomeSectionTarget, sectionId: String): String =
    "${target.name.lowercase()}:$sectionId"

internal val DEFAULT_HOME_COVERFLOW_SECTIONS: Set<String> = buildSet {
    HomeSectionTarget.entries.forEach { target ->
        when (target) {
            HomeSectionTarget.NETEASE -> { add(homeCoverflowKey(target, "singles")); add(homeCoverflowKey(target, "recommend")) }
            HomeSectionTarget.QQ -> { add(homeCoverflowKey(target, "singles")); add(homeCoverflowKey(target, "playlists")) }
            HomeSectionTarget.KUGOU -> {
                add(homeCoverflowKey(target, "daily_radar"))
                add(homeCoverflowKey(target, "singles"))
                add(homeCoverflowKey(target, "playlists"))
            }
            HomeSectionTarget.SODA, HomeSectionTarget.BODIAN, HomeSectionTarget.KUWO -> Unit
        }
    }
}

data class HomeSectionLayoutConfig(
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
) {
    /**
     * 三家首页有固定分区表；扩展音源的分区由首页接口动态返回，调用方需传入当前可用分区 ID。
     * 扩展音源在首页尚未加载（未提供 availableIds）时原样保留已存的顺序和隐藏集合，避免刷新前被清空。
     */
    fun normalized(
        target: HomeSectionTarget,
        availableIds: List<String>? = null,
    ): HomeSectionLayoutConfig {
        val defaults = availableIds ?: defaultHomeSectionOrder(target)
        if (target.isExtra && availableIds == null && defaults.isEmpty()) {
            return HomeSectionLayoutConfig(
                order = order.distinct(),
                hidden = hidden.toSet(),
            )
        }
        val valid = defaults.toSet()
        val seen = LinkedHashSet<String>(defaults.size)
        if (target == HomeSectionTarget.QQ && "daily_radar" !in order) seen.add("daily_radar")
        order.forEach { if (it in valid) seen.add(it) }
        defaults.forEach { seen.add(it) }
        val normalizedHidden = hidden.filterTo(LinkedHashSet()) { it in valid }
        val visibleOrder = seen.filter { it !in normalizedHidden }
        val hiddenOrder = seen.filter { it in normalizedHidden }
        return HomeSectionLayoutConfig(
            order = visibleOrder + hiddenOrder,
            hidden = normalizedHidden,
        )
    }
}

data class HomeBannerConfig(
    val style: LocalBannerStyle = LocalBannerStyle.NONE,
    val imagePath: String = "",
    val motionPlayMode: BannerMotionPlayMode = BannerMotionPlayMode.LOOP,
    val styleConfigs: Map<LocalBannerStyle, LocalBannerStyleConfig> = emptyMap(),
) {
    fun styleConfig(targetStyle: LocalBannerStyle = style): LocalBannerStyleConfig =
        (styleConfigs[targetStyle] ?: defaultLocalBannerStyleConfig(targetStyle)).normalized()

    fun withStyleConfig(
        targetStyle: LocalBannerStyle = style,
        transform: (LocalBannerStyleConfig) -> LocalBannerStyleConfig,
    ): HomeBannerConfig {
        val updated = transform(styleConfig(targetStyle)).normalized()
        return copy(styleConfigs = styleConfigs + (targetStyle to updated))
    }
}

data class LocalBannerStyleConfig(
    val heightDp: Int = 180,
    val glassRefraction: Int = 100,
    val glassBlur: Int = 100,
    val glassOpacity: Int = 100,
    val glassHighlight: Int = 100,
    val glassCorner: Int = 0,
    val glassDispersion: Boolean = true,
    val backgroundStyle: HomeBackgroundStyle = HomeBackgroundStyle.DEFAULT,
    val backgroundBlurDp: Int = 36,
) {
    fun normalized(): LocalBannerStyleConfig = copy(
        heightDp = heightDp.coerceIn(LOCAL_BANNER_HEIGHT_DP_RANGE),
        glassRefraction = glassRefraction.coerceIn(0, 200),
        glassBlur = glassBlur.coerceIn(0, 300),
        glassOpacity = glassOpacity.coerceIn(0, 250),
        glassHighlight = glassHighlight.coerceIn(0, 200),
        glassCorner = glassCorner.coerceIn(-64, 96),
        backgroundBlurDp = backgroundBlurDp.coerceIn(HOME_BACKGROUND_BLUR_DP_RANGE),
    )
}

internal fun defaultLocalBannerHeightDp(style: LocalBannerStyle): Int = when (style) {
    LocalBannerStyle.NONE -> LOCAL_BANNER_HEIGHT_DP_RANGE.first
    LocalBannerStyle.ROUNDED_CARD -> 180
    LocalBannerStyle.IMMERSIVE -> 210
    LocalBannerStyle.IMMERSIVE_GLASS -> 220
    LocalBannerStyle.GLASS_POSTER -> 206
    LocalBannerStyle.AURORA_AMBIENT -> 96
}

internal fun defaultLocalBannerStyleConfig(style: LocalBannerStyle): LocalBannerStyleConfig =
    LocalBannerStyleConfig(heightDp = defaultLocalBannerHeightDp(style)).normalized()

enum class AppGlassMaterial(val preferenceValue: String) {
    GLASS("glass"),
    HYPER_GLASS("hyper_glass"),
    SOFT_GLASS("soft_glass"),
    ALIVE("alive"),
    SOLID("solid");

    companion object {
        /**
         * 全局材质不再单独保存，完全由底部导航栏样式派生：
         * 液态玻璃走 Liquid Glass；HyperOS 底部归柔光玻璃，其余旧样式也已迁移到 HyperOS 底部。
         */
        fun forNavigation(navigation: String?): AppGlassMaterial = when (navigation) {
            "liquid_glass" -> GLASS
            // 流畅材质：关闭全部实时模糊采样与高级材质，由底部栏/迷你播放器等自带的纯色半透明表面接管。
            "smooth" -> SOLID
            else -> SOFT_GLASS
        }
    }
}

enum class LiquidGlassVersion(val number: Int) {
    V26(26),
    V27(27);

    companion object {
        fun fromPreference(value: Int): LiquidGlassVersion = entries.firstOrNull { it.number == value } ?: V26
    }
}

enum class SettingsIconStyle(val preferenceValue: String) {
    NONE("none"),
    ELEMENT("element"),
    ROUNDED("rounded"),
    CIRCLE("circle"),
    HOLLOW("hollow");

    companion object {
        fun fromPreference(value: String?): SettingsIconStyle =
            entries.firstOrNull { it.preferenceValue == value } ?: ROUNDED
    }
}

enum class UiScalePreset(val percent: Int?) {
    PERCENT_50(50),
    PERCENT_75(75),
    PERCENT_100(DEFAULT_UI_SCALE_PERCENT),
    PERCENT_125(125),
    PERCENT_150(150),
    CUSTOM(null);

    companion object {
        fun fromPreference(value: String?): UiScalePreset =
            entries.firstOrNull { it.name == value } ?: PERCENT_100
    }
}

enum class BottomNavigationTab(val key: String) {
    HOME("home"),
    CLOUD("cloud"),
    LOCAL("local"),
    MY("my"),
    GUESS("guess"),
    AGGREGATE("aggregate");

    companion object {
        val defaults = setOf(HOME, CLOUD, MY, GUESS, AGGREGATE)

        /** 1.0.2 之前的默认页签，用于给未自定义过的旧配置补上新增页签。 */
        internal val legacyDefaultKeys = setOf(HOME.key, CLOUD.key, LOCAL.key)
    }
}

data class Appearance(
    val navigation: String = "hyper_os",
    val liquidGlassVersion: LiquidGlassVersion = LiquidGlassVersion.V26,
    val settingsIconStyle: SettingsIconStyle = SettingsIconStyle.ROUNDED,
    val navigationOffsetDp: Int = 0,
    val uiScalePreset: UiScalePreset = UiScalePreset.PERCENT_100,
    val customUiScalePercentHundredths: Int = DEFAULT_UI_SCALE_PERCENT * 100,
    val labels: String = "icon_and_text",
    val predictive: Boolean = true,
    val maxBackProgress: Float = .9f,
    /** 一镜展开动画总开关；关闭后回到经典的滑动+淡入页面切换。 */
    val seamlessAnimationEnabled: Boolean = true,
    /** 一镜展开动画速率倍率（1=默认），作用于展开/收起弹簧刚度。 */
    val seamlessSpeed: Float = 1f,
    /** 一镜展开背景压暗强度（0..0.6）。 */
    val seamlessDim: Float = DEFAULT_SEAMLESS_DIM,
    /** 一镜展开 3D 透视倾斜。 */
    val seamlessTilt: Boolean = true,
    /** 一镜展开并行接管：第二条触发时第一条从当前进度反向收回、第二条优先展开，允许并行收尾。 */
    val seamlessParallelTakeover: Boolean = true,
    /** 私人 FM 玻璃舞台样式（Sonify 风格）；关闭恢复旧版渐变卡片。 */
    val personalFmGlassStage: Boolean = true,
    /** 一镜展开/收起与迷你播放器展开时的背景模糊程度（0=关闭，1=100%，2=200%）。 */
    val seamlessBackdropBlur: Float = DEFAULT_SEAMLESS_BACKDROP_BLUR,
    /** 仅一镜转场期间使用高刷，其余时间把窗口刷新率限制为 60Hz（省电）。 */
    val limitIdleRefresh60: Boolean = false,
    /** 解除应用内所有帧率限制：关闭其余限帧开关，页面/转场/播放器跟随屏幕最高刷新率运行。 */
    val unlockAllFrameRateLimits: Boolean = false,
    /** 应用内「减少动效」：关闭或简化非必要转场、列表揭示与视差。 */
    val reduceMotion: Boolean = false,
    /** 全局触感强度档位；DEFAULT 透传平台，OFF 静默。 */
    val hapticStrength: HapticStrength = HapticStrength.DEFAULT,
    /** 自定义触感强度（十倍率，1..30 = 0.1x..3x）。 */
    val customHapticStrengthTenths: Int = DEFAULT_HAPTIC_STRENGTH_TENTHS,
    /** 普通卡片/封面使用 60% 连续平滑圆角；关闭恢复标准圆角。 */
    val smoothCornerCards: Boolean = true,
    val theme: String = "system",
    val uiStyle: String = "hyper",
    val colorExtractionMode: ColorExtractionMode = ColorExtractionMode.OFF,
    val color: String = "system",
    val customColor: Int = 0xFF7962D9.toInt(),
    val palette: Int = 0,
    val colorSpec: Int = 0,
    /** 设置页与底栏页面的背景色来源；默认沿用原系统分组灰。 */
    val pageBackgroundMode: PageBackgroundMode = PageBackgroundMode.DEFAULT,
    val pageBackgroundColor: Int = 0xFFF2F2F7.toInt(),
    /** 底栏导航页顶部标题：收缩（小标题单行）/ 正常（大标题可滚动收起）/ 隐藏。 */
    val navigationTitleMode: NavigationTitleMode = NavigationTitleMode.NORMAL,
    val language: String = "zh",
    val homeContent: String = "kugou",
    /** 首页 3D CoverFlow 按分区独立开关（值为 homeCoverflowKey(target, sectionId)）；关闭的分区恢复普通横滑。 */
    val homeCoverflowSections: Set<String> = DEFAULT_HOME_COVERFLOW_SECTIONS,
    /** 扩展音源动态分区的 CoverFlow 默认开启；这里记录用户主动关闭的 key。 */
    val homeCoverflowDisabledSections: Set<String> = emptySet(),
    val whitelist: Boolean = false,
    val durationFilter: Boolean = false,
    val minimumSeconds: Int = 0,
    val blacklist: Set<String> = emptySet(),
    val filenameBlockRules: FilenameBlockRules = FilenameBlockRules(),
    val disableAdvancedMaterial: Boolean = false,
    val adaptIrregularCovers: Boolean = false,
    /** 当前生效的云端音源（由「我的」页面切换，首页/收藏/搜索跟随）；不再支持 "all"。 */
    val cloudSource: String = "kugou",
    /** 设置-云端中勾选展示的音源：只有勾选的音源才会出现在「我的」页面并可切换。 */
    val cloudVisibleSources: Set<String> = DEFAULT_CLOUD_VISIBLE_SOURCES,
    /** Cloud search provider, independent of the providers displayed in the Cloud tab. */
    val cloudSearchSource: String = "kugou",
    /** Pure local player mode: hides and disables every cloud feature. */
    val cloudDisabled: Boolean = false,
    val heartbeatEnabled: Boolean = true,
    val neteaseScrobbleEnabled: Boolean = true,
    val neteaseShowVipBadge: Boolean = false,
    val neteaseShowCloudUpload: Boolean = false,
    val qqShowVipBadge: Boolean = false,
    /** 只展示酷狗概念版，隐藏网易云与 QQ 音乐入口。 */
    val kugouOnly: Boolean = false,
    val kugouShowVipBadge: Boolean = false,
    val sodaShowVipBadge: Boolean = false,
    val bodianShowVipBadge: Boolean = false,
    val kuwoShowVipBadge: Boolean = false,
    val cloudShowVipLevel: Boolean = false,
    val localAvatarPath: String = "",
    val localUserName: String = "",
    val localHomeSignature: String = "",
    val localBannerStyle: LocalBannerStyle = LocalBannerStyle.NONE,
    val localBannerPath: String = "",
    val localBannerMotionPlayMode: BannerMotionPlayMode = BannerMotionPlayMode.LOOP,
    val localBannerGlassRefraction: Int = 100,
    val localBannerGlassBlur: Int = 100,
    val localBannerGlassOpacity: Int = 100,
    val localBannerGlassHighlight: Int = 100,
    val localBannerGlassCorner: Int = 0,
    val localBannerGlassDispersion: Boolean = true,
    val localBannerStyleConfigs: Map<LocalBannerStyle, LocalBannerStyleConfig> = emptyMap(),
    val neteaseBannerConfig: HomeBannerConfig = HomeBannerConfig(),
    val qqBannerConfig: HomeBannerConfig = HomeBannerConfig(),
    val kugouBannerConfig: HomeBannerConfig = HomeBannerConfig(),
    val sodaBannerConfig: HomeBannerConfig = HomeBannerConfig(),
    val bodianBannerConfig: HomeBannerConfig = HomeBannerConfig(),
    val kuwoBannerConfig: HomeBannerConfig = HomeBannerConfig(),
    /** 开启「彻底隐藏首页用户卡」的目标：隐藏对应首页的头像/用户名/签名/横幅并让排序分区顺位上移。 */
    val hiddenHomeUserCardTargets: Set<HomeBannerTarget> = emptySet(),
    val neteaseHomeLayout: HomeSectionLayoutConfig = HomeSectionLayoutConfig().normalized(HomeSectionTarget.NETEASE),
    val qqHomeLayout: HomeSectionLayoutConfig = HomeSectionLayoutConfig().normalized(HomeSectionTarget.QQ),
    val kugouHomeLayout: HomeSectionLayoutConfig = HomeSectionLayoutConfig().normalized(HomeSectionTarget.KUGOU),
    val sodaHomeLayout: HomeSectionLayoutConfig = HomeSectionLayoutConfig(),
    val bodianHomeLayout: HomeSectionLayoutConfig = HomeSectionLayoutConfig(),
    val kuwoHomeLayout: HomeSectionLayoutConfig = HomeSectionLayoutConfig(),
    val homeSidebar: HomeSidebarConfig = HomeSidebarConfig(),
    val search: SearchSettingsConfig = SearchSettingsConfig(),
    val bottomNavigationTabs: Set<BottomNavigationTab> = BottomNavigationTab.defaults,
    /** 用户拖动排序后的页签顺序；为空时按枚举默认顺序。 */
    val bottomNavigationOrder: List<BottomNavigationTab> = emptyList(),
    /** 聚合页：点击歌曲星标时自动加入本地收藏，不依赖云端收藏是否同步成功。 */
    val aggregateAutoCollectSongs: Boolean = true,
    /** 聚合页：收藏/取消收藏歌单时同步维护本地收藏歌单。 */
    val aggregateAutoCollectPlaylists: Boolean = true,
    /** 聚合页：收藏/取消收藏专辑时同步维护本地收藏专辑。 */
    val aggregateAutoCollectAlbums: Boolean = true,
    /** 媒体通知左右两个自定义按钮动作；默认左=悬浮歌词（与旧行为一致），右=无。 */
    val notificationLeftButton: NotificationButtonAction = NotificationButtonAction.FLOATING_LYRICS,
    val notificationRightButton: NotificationButtonAction = NotificationButtonAction.NONE,
) {
    /** 全局玻璃材质跟随底部导航栏样式，设置里不再单独提供入口。 */
    val appGlassMaterial: AppGlassMaterial get() = AppGlassMaterial.forNavigation(navigation)
    val monet: Boolean get() = colorExtractionMode == ColorExtractionMode.MONET
    val isOklabColor: Boolean get() = colorExtractionMode == ColorExtractionMode.OKLAB
    val dynamicColorEnabled: Boolean get() = colorExtractionMode != ColorExtractionMode.OFF
    internal val uiScale: Float get() = uiScalePreset.percent?.let { it / 100f }
        ?: (customUiScalePercentHundredths / 10_000f)

    fun visibleBottomNavigationTabs(): List<BottomNavigationTab> {
        val visible = BottomNavigationTab.entries.filter { tab ->
            tab in bottomNavigationTabs && !(cloudDisabled && (tab == BottomNavigationTab.CLOUD || tab == BottomNavigationTab.GUESS))
        }
        val ordered = if (bottomNavigationOrder.isEmpty()) {
            visible
        } else {
            val rank = bottomNavigationOrder.withIndex().associate { (index, tab) -> tab to index }
            visible.sortedBy { rank[it] ?: Int.MAX_VALUE }
        }
        return ordered.ifEmpty { listOf(BottomNavigationTab.HOME) }
    }

    /** 把某个页签前后移动一格，返回新的顺序。 */
    fun moveBottomNavigationTab(tab: BottomNavigationTab, forward: Boolean): List<BottomNavigationTab> {
        val order = visibleBottomNavigationTabs().toMutableList()
        val index = order.indexOf(tab)
        if (index < 0) return bottomNavigationOrder
        val target = (index + if (forward) -1 else 1).coerceIn(0, order.lastIndex)
        if (target == index) return if (bottomNavigationOrder.isEmpty()) order else bottomNavigationOrder
        order.removeAt(index)
        order.add(target, tab)
        return order
    }

    fun bannerStyleConfig(style: LocalBannerStyle): LocalBannerStyleConfig =
        (localBannerStyleConfigs[style] ?: defaultLocalBannerStyleConfig(style)).normalized()

    fun withBannerStyleConfig(
        style: LocalBannerStyle,
        transform: (LocalBannerStyleConfig) -> LocalBannerStyleConfig,
    ): Appearance {
        val updated = transform(bannerStyleConfig(style)).normalized()
        return copy(localBannerStyleConfigs = localBannerStyleConfigs + (style to updated))
    }

    fun bannerConfig(target: HomeBannerTarget): HomeBannerConfig = when (target) {
        HomeBannerTarget.LOCAL -> HomeBannerConfig(
            style = localBannerStyle,
            imagePath = localBannerPath,
            motionPlayMode = localBannerMotionPlayMode,
            styleConfigs = localBannerStyleConfigs,
        )
        HomeBannerTarget.NETEASE -> neteaseBannerConfig
        HomeBannerTarget.QQ -> qqBannerConfig
        HomeBannerTarget.KUGOU -> kugouBannerConfig
        HomeBannerTarget.SODA -> sodaBannerConfig
        HomeBannerTarget.BODIAN -> bodianBannerConfig
        HomeBannerTarget.KUWO -> kuwoBannerConfig
        HomeBannerTarget.BILIBILI -> HomeBannerConfig()
    }

    fun withBannerConfig(
        target: HomeBannerTarget,
        transform: (HomeBannerConfig) -> HomeBannerConfig,
    ): Appearance = when (target) {
        HomeBannerTarget.LOCAL -> {
            val next = transform(bannerConfig(HomeBannerTarget.LOCAL))
            copy(
                localBannerStyle = next.style,
                localBannerPath = next.imagePath,
                localBannerMotionPlayMode = next.motionPlayMode,
                localBannerStyleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
            )
        }
        HomeBannerTarget.NETEASE -> {
            val next = transform(neteaseBannerConfig)
            copy(neteaseBannerConfig = next.copy(styleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() }))
        }
        HomeBannerTarget.QQ -> {
            val next = transform(qqBannerConfig)
            copy(qqBannerConfig = next.copy(styleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() }))
        }
        HomeBannerTarget.KUGOU -> {
            val next = transform(kugouBannerConfig)
            copy(kugouBannerConfig = next.copy(styleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() }))
        }
        HomeBannerTarget.SODA -> {
            val next = transform(sodaBannerConfig)
            copy(sodaBannerConfig = next.copy(styleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() }))
        }
        HomeBannerTarget.BODIAN -> {
            val next = transform(bodianBannerConfig)
            copy(bodianBannerConfig = next.copy(styleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() }))
        }
        HomeBannerTarget.KUWO -> {
            val next = transform(kuwoBannerConfig)
            copy(kuwoBannerConfig = next.copy(styleConfigs = next.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() }))
        }
        HomeBannerTarget.BILIBILI -> this
    }

    fun hidesHomeUserCard(target: HomeBannerTarget): Boolean = target in hiddenHomeUserCardTargets

    fun homeLayout(target: HomeSectionTarget): HomeSectionLayoutConfig = when (target) {
        HomeSectionTarget.NETEASE -> neteaseHomeLayout.normalized(HomeSectionTarget.NETEASE)
        HomeSectionTarget.QQ -> qqHomeLayout.normalized(HomeSectionTarget.QQ)
        HomeSectionTarget.KUGOU -> kugouHomeLayout.normalized(HomeSectionTarget.KUGOU)
        HomeSectionTarget.SODA -> sodaHomeLayout.normalized(HomeSectionTarget.SODA)
        HomeSectionTarget.BODIAN -> bodianHomeLayout.normalized(HomeSectionTarget.BODIAN)
        HomeSectionTarget.KUWO -> kuwoHomeLayout.normalized(HomeSectionTarget.KUWO)
    }

    fun withHomeLayout(
        target: HomeSectionTarget,
        transform: (HomeSectionLayoutConfig) -> HomeSectionLayoutConfig,
    ): Appearance = when (target) {
        HomeSectionTarget.NETEASE -> copy(
            neteaseHomeLayout = transform(homeLayout(HomeSectionTarget.NETEASE)).normalized(HomeSectionTarget.NETEASE),
        )
        HomeSectionTarget.QQ -> copy(
            qqHomeLayout = transform(homeLayout(HomeSectionTarget.QQ)).normalized(HomeSectionTarget.QQ),
        )
        HomeSectionTarget.KUGOU -> copy(
            kugouHomeLayout = transform(homeLayout(HomeSectionTarget.KUGOU)).normalized(HomeSectionTarget.KUGOU),
        )
        HomeSectionTarget.SODA -> copy(sodaHomeLayout = transform(homeLayout(HomeSectionTarget.SODA)).normalized(HomeSectionTarget.SODA))
        HomeSectionTarget.BODIAN -> copy(bodianHomeLayout = transform(homeLayout(HomeSectionTarget.BODIAN)).normalized(HomeSectionTarget.BODIAN))
        HomeSectionTarget.KUWO -> copy(kuwoHomeLayout = transform(homeLayout(HomeSectionTarget.KUWO)).normalized(HomeSectionTarget.KUWO))
    }

    fun isHomeCoverflowEnabled(target: HomeSectionTarget, sectionId: String): Boolean {
        val key = homeCoverflowKey(target, sectionId)
        return if (target.isExtra) key !in homeCoverflowDisabledSections else key in homeCoverflowSections
    }
}

class AuraSettings(context: Context) {
    private val appContext = context.applicationContext
    var previewColor by mutableStateOf<Int?>(null)
    /** 页面背景色选择器拖动时的预览色，不写入设置。 */
    var previewPageBackgroundColor by mutableStateOf<Int?>(null)
    private val prefs = context.getSharedPreferences("aura.settings", Context.MODE_PRIVATE)
    var value by mutableStateOf(read()); private set
    private fun read(): Appearance {
        val legacyRefraction = prefs.getInt("localBannerGlassRefraction", 100).coerceIn(0, 200)
        val legacyBlur = prefs.getInt("localBannerGlassBlur", 100).coerceIn(0, 300)
        val legacyOpacity = prefs.getInt("localBannerGlassOpacity", 100).coerceIn(0, 250)
        val legacyHighlight = prefs.getInt("localBannerGlassHighlight", 100).coerceIn(0, 200)
        val legacyCorner = prefs.getInt("localBannerGlassCorner", 0).coerceIn(-64, 96)
        val legacyDispersion = prefs.getBoolean("localBannerGlassDispersion", true)
        val hasLegacyGlassOverrides = prefs.contains("localBannerGlassRefraction") ||
            prefs.contains("localBannerGlassBlur") ||
            prefs.contains("localBannerGlassOpacity") ||
            prefs.contains("localBannerGlassHighlight") ||
            prefs.contains("localBannerGlassCorner") ||
            prefs.contains("localBannerGlassDispersion")
        val legacyGlassTemplate = LocalBannerStyleConfig(
            glassRefraction = legacyRefraction,
            glassBlur = legacyBlur,
            glassOpacity = legacyOpacity,
            glassHighlight = legacyHighlight,
            glassCorner = legacyCorner,
            glassDispersion = legacyDispersion,
        )
        val styleConfigs = decodeBannerStyleConfigs(
            raw = prefs.getString("localBannerStyleConfigs", null),
            legacyGlassTemplate = if (hasLegacyGlassOverrides) legacyGlassTemplate else null,
        )
        val navigationTabKeys = prefs.getStringSet("bottomNavigationTabs", null).orEmpty()
        return Appearance(
            navigation = decodeNavigationPreference(prefs.getString("navigation", "hyper_os")),
            liquidGlassVersion = LiquidGlassVersion.fromPreference(prefs.getInt("liquidGlassVersion", 26)),
            settingsIconStyle = SettingsIconStyle.fromPreference(prefs.getString("settingsIconStyle", null)),
            navigationOffsetDp = prefs.getInt("navigationOffsetDp", 0).coerceIn(NAVIGATION_OFFSET_DP_RANGE),
            uiScalePreset = UiScalePreset.fromPreference(prefs.getString("uiScalePreset", null)),
            customUiScalePercentHundredths = prefs.getInt("customUiScalePercentHundredths", DEFAULT_UI_SCALE_PERCENT * 100)
                .coerceIn(UI_SCALE_PERCENT_HUNDREDTHS_RANGE),
            labels = prefs.getString("labels", "icon_and_text")!!,
            predictive = prefs.getBoolean("predictive", true),
            maxBackProgress = prefs.getFloat("backMaximum", .9f).coerceIn(.1f, 1f),
            seamlessAnimationEnabled = prefs.getBoolean("seamlessAnimationEnabled", true),
            seamlessSpeed = prefs.getFloat("seamlessSpeed", 1f).coerceIn(SEAMLESS_SPEED_RANGE),
            seamlessDim = prefs.getFloat("seamlessDim", DEFAULT_SEAMLESS_DIM).coerceIn(SEAMLESS_DIM_RANGE),
            seamlessTilt = prefs.getBoolean("seamlessTilt", true),
            seamlessParallelTakeover = prefs.getBoolean("seamlessParallelTakeover", true),
            personalFmGlassStage = prefs.getBoolean("personalFmGlassStage", true),
            seamlessBackdropBlur = run {
                val legacy = prefs.getBoolean("seamlessBackdropBlur", true)
                val scale = if (prefs.contains("seamlessBackdropBlurScale")) {
                    prefs.getFloat("seamlessBackdropBlurScale", DEFAULT_SEAMLESS_BACKDROP_BLUR)
                } else if (legacy) DEFAULT_SEAMLESS_BACKDROP_BLUR else 0f
                scale.coerceIn(SEAMLESS_BACKDROP_BLUR_RANGE)
            },
            limitIdleRefresh60 = prefs.getBoolean("limitIdleRefresh60", false),
            unlockAllFrameRateLimits = prefs.getBoolean("unlockAllFrameRateLimits", false),
            reduceMotion = prefs.getBoolean("reduceMotion", false),
            hapticStrength = HapticStrength.fromPreference(prefs.getString("hapticStrength", null)),
            customHapticStrengthTenths = prefs.getInt(
                "customHapticStrengthTenths",
                DEFAULT_HAPTIC_STRENGTH_TENTHS,
            ).coerceIn(CUSTOM_HAPTIC_STRENGTH_TENTHS_RANGE),
            smoothCornerCards = prefs.getBoolean("smoothCornerCards", true),
            theme = prefs.getString("theme", "system")!!,
            uiStyle = normalizeUiStyle(prefs.getString("uiStyle", "hyper")),
            colorExtractionMode = ColorExtractionMode.fromPref(
                raw = prefs.getString("colorExtractionMode", null),
                legacyMonet = prefs.getBoolean("monet", false),
            ),
            color = prefs.getString("color", "system")!!,
            customColor = prefs.getInt("customColor", 0xFF7962D9.toInt()),
            palette = prefs.getInt("palette", 0), colorSpec = prefs.getInt("colorSpec", 0),
            pageBackgroundMode = PageBackgroundMode.fromPreference(prefs.getString("pageBackgroundMode", null)),
            pageBackgroundColor = prefs.getInt("pageBackgroundColor", 0xFFF2F2F7.toInt()),
            navigationTitleMode = NavigationTitleMode.fromPreference(prefs.getString("navigationTitleMode", null)),
            language = prefs.getString("language", "zh")!!,
            homeContent = normalizeHomeContent(prefs.getString("homeContent", null)),
            homeCoverflowSections = prefs.getStringSet("homeCoverflowSections", null)?.toSet()
                ?: if (prefs.getBoolean("homeCoverflowEnabled", true)) DEFAULT_HOME_COVERFLOW_SECTIONS else emptySet(),
            homeCoverflowDisabledSections = prefs.getStringSet("homeCoverflowDisabledSections", emptySet()).orEmpty().toSet(),
            whitelist = prefs.getBoolean("whitelist", false),
            durationFilter = prefs.getBoolean("durationFilter", false),
            minimumSeconds = prefs.getInt("minimumSeconds", 0).coerceIn(SCAN_MINIMUM_SECONDS_RANGE),
            blacklist = prefs.getStringSet("blacklist", emptySet())!!.toSet(),
            filenameBlockRules = FilenameBlockRules(
                enabled = prefs.getBoolean("filenameBlockEnabled", true),
                keywords = prefs.getString("filenameBlockKeywords", "").orEmpty(),
                patterns = prefs.getString("filenameBlockPatterns", "").orEmpty(),
            ),
            disableAdvancedMaterial = prefs.getBoolean("disableAdvancedMaterial", false),
            adaptIrregularCovers = prefs.getBoolean("adaptIrregularCovers", false),
            cloudSource = prefs.getString("cloudSource", "kugou")!!.takeIf { it in CLOUD_SOURCE_VALUES } ?: "kugou",
            cloudVisibleSources = normalizeCloudVisibleSources(
                prefs.getStringSet("cloudVisibleSources", null) ?: DEFAULT_CLOUD_VISIBLE_SOURCES,
            ),
            cloudSearchSource = normalizeCloudSearchSource(prefs.getString("cloudSearchSource", null), prefs.getString("cloudSource", "kugou")),
            cloudDisabled = prefs.getBoolean("cloudDisabled", false),
            heartbeatEnabled = prefs.getBoolean("heartbeatEnabled", true),
            neteaseScrobbleEnabled = prefs.getBoolean("neteaseScrobbleEnabled", true),
            neteaseShowVipBadge = prefs.getBoolean("neteaseShowVipBadge", false),
            neteaseShowCloudUpload = !prefs.getBoolean("cloudDisabled", false) &&
                prefs.getBoolean("neteaseShowCloudUpload", false),
            qqShowVipBadge = prefs.getBoolean("qqShowVipBadge", false),
            kugouOnly = prefs.getBoolean("kugouOnly", true),
            kugouShowVipBadge = prefs.getBoolean("kugouShowVipBadge", false),
            sodaShowVipBadge = prefs.getBoolean("sodaShowVipBadge", false),
            bodianShowVipBadge = prefs.getBoolean("bodianShowVipBadge", false),
            kuwoShowVipBadge = prefs.getBoolean("kuwoShowVipBadge", false),
            cloudShowVipLevel = prefs.getBoolean("cloudShowVipLevel", false),
            localAvatarPath = prefs.getString("localAvatarPath", "").orEmpty(),
            localUserName = prefs.getString("localUserName", "").orEmpty(),
            localHomeSignature = prefs.getString("localHomeSignature", "").orEmpty(),
            localBannerStyle = LocalBannerStyle.entries.firstOrNull { it.name == prefs.getString("localBannerStyle", null) }
                ?: LocalBannerStyle.NONE,
            localBannerPath = prefs.getString("localBannerPath", "").orEmpty(),
            localBannerMotionPlayMode = BannerMotionPlayMode.entries.firstOrNull {
                it.name == prefs.getString("localBannerMotionPlayMode", null)
            } ?: BannerMotionPlayMode.LOOP,
            localBannerGlassRefraction = legacyRefraction,
            localBannerGlassBlur = legacyBlur,
            localBannerGlassOpacity = legacyOpacity,
            localBannerGlassHighlight = legacyHighlight,
            localBannerGlassCorner = legacyCorner,
            localBannerGlassDispersion = legacyDispersion,
            localBannerStyleConfigs = styleConfigs,
            neteaseBannerConfig = decodeHomeBannerConfig(prefs.getString("neteaseBannerConfig", null)),
            qqBannerConfig = decodeHomeBannerConfig(prefs.getString("qqBannerConfig", null)),
            kugouBannerConfig = decodeHomeBannerConfig(prefs.getString("kugouBannerConfig", null)),
            sodaBannerConfig = decodeHomeBannerConfig(prefs.getString("sodaBannerConfig", null)),
            bodianBannerConfig = decodeHomeBannerConfig(prefs.getString("bodianBannerConfig", null)),
            kuwoBannerConfig = decodeHomeBannerConfig(prefs.getString("kuwoBannerConfig", null)),
            hiddenHomeUserCardTargets = prefs.getStringSet("hiddenHomeUserCardTargets", null)
                .orEmpty().mapNotNull { name -> HomeBannerTarget.entries.firstOrNull { it.name == name } }.toSet(),
            neteaseHomeLayout = decodeHomeSectionLayout(prefs.getString("neteaseHomeLayout", null), HomeSectionTarget.NETEASE),
            qqHomeLayout = decodeHomeSectionLayout(prefs.getString("qqHomeLayout", null), HomeSectionTarget.QQ),
            kugouHomeLayout = decodeHomeSectionLayout(prefs.getString("kugouHomeLayout", null), HomeSectionTarget.KUGOU),
            sodaHomeLayout = decodeHomeSectionLayout(prefs.getString("sodaHomeLayout", null), HomeSectionTarget.SODA),
            bodianHomeLayout = decodeHomeSectionLayout(prefs.getString("bodianHomeLayout", null), HomeSectionTarget.BODIAN),
            kuwoHomeLayout = decodeHomeSectionLayout(prefs.getString("kuwoHomeLayout", null), HomeSectionTarget.KUWO),
            homeSidebar = decodeHomeSidebarConfig(prefs.getString("homeSidebarConfig", null)),
            search = decodeSearchSettingsConfig(prefs.getString("searchSettingsConfig", null)),
            bottomNavigationOrder = prefs.getString("bottomNavigationOrder", null).orEmpty()
                .split(',').mapNotNull { key -> BottomNavigationTab.entries.firstOrNull { it.key == key } },
            bottomNavigationTabs = resolveBottomNavigationTabs(prefs, navigationTabKeys),
            aggregateAutoCollectSongs = prefs.getBoolean("aggregateAutoCollectSongs", true),
            aggregateAutoCollectPlaylists = prefs.getBoolean("aggregateAutoCollectPlaylists", true),
            aggregateAutoCollectAlbums = prefs.getBoolean("aggregateAutoCollectAlbums", true),
            notificationLeftButton = NotificationButtonAction.fromPreference(
                prefs.getString("notificationLeftButton", null),
                NotificationButtonAction.FLOATING_LYRICS,
            ),
            notificationRightButton = NotificationButtonAction.fromPreference(
                prefs.getString("notificationRightButton", null),
            ),
        ).let { loaded ->
            val source = loaded.cloudSource.takeIf { it in CLOUD_SOURCE_VALUES } ?: "kugou"
            loaded.copy(
                kugouOnly = source == "kugou",
                homeContent = if (loaded.cloudDisabled) "local"
                    else loaded.homeContent.takeIf { it in homeContentSources } ?: source,
                cloudSource = source,
                cloudVisibleSources = normalizeCloudVisibleSources(loaded.cloudVisibleSources),
                cloudSearchSource = normalizeCloudSearchSource(loaded.cloudSearchSource, source),
            )
        }
    }

    /**
     * 读取底栏页签。旧版迁移只在「真正的旧默认配置」上执行一次：
     * 以前用 `legacyDefaultKeys.all { it in stored }` 判断，任何包含 首页/云端/本地 的
     * 自定义组合（例如把「猜你喜欢」换成「本地」、或调过顺序）都会被强行重置回默认，
     * 表现为重启后「本地」页签消失、顺序错乱。
     */
    private fun resolveBottomNavigationTabs(
        prefs: android.content.SharedPreferences,
        keys: Set<String>,
    ): Set<BottomNavigationTab> {
        val stored = BottomNavigationTab.entries.filter { it.key in keys }.toSet()
        if (stored.isEmpty()) return BottomNavigationTab.defaults
        val storedKeys = stored.mapTo(mutableSetOf()) { it.key }
        val migrated = prefs.getBoolean("bottomNavigationLegacyMigrated", false)
        val reordered = !prefs.getString("bottomNavigationOrder", null).isNullOrBlank()
        var result = stored
        if (!migrated && !reordered && storedKeys == BottomNavigationTab.legacyDefaultKeys) {
            // 只迁一次并把结果写回，避免第二次启动又读回旧值把默认页签顶掉。
            result = BottomNavigationTab.defaults
            prefs.edit()
                .putStringSet("bottomNavigationTabs", result.mapTo(mutableSetOf()) { it.key })
                .putBoolean("bottomNavigationLegacyMigrated", true)
                .apply()
        }
        // 新增的「聚合」页签只补一次；之后用户仍可在设置里自由隐藏或排序。
        val aggregateMigrated = prefs.getBoolean("bottomNavigationAggregateMigrated", false)
        if (!aggregateMigrated) {
            result = if (BottomNavigationTab.AGGREGATE in result) result else result + BottomNavigationTab.AGGREGATE
            prefs.edit()
                .putStringSet("bottomNavigationTabs", result.mapTo(mutableSetOf()) { it.key })
                .putBoolean("bottomNavigationAggregateMigrated", true)
                .apply()
        }
        return result
    }

    fun update(transform: (Appearance) -> Appearance) {
        val v = transform(value).let {
            val source = it.cloudSource.takeIf { s -> s in CLOUD_SOURCE_VALUES } ?: "kugou"
            it.copy(
                kugouOnly = source == "kugou",
                cloudSource = source,
                cloudVisibleSources = normalizeCloudVisibleSources(it.cloudVisibleSources),
                cloudSearchSource = normalizeCloudSearchSource(it.cloudSearchSource, source),
                uiStyle = normalizeUiStyle(it.uiStyle),
                neteaseShowCloudUpload = !it.cloudDisabled && it.neteaseShowCloudUpload,
                navigationOffsetDp = it.navigationOffsetDp.coerceIn(NAVIGATION_OFFSET_DP_RANGE),
                seamlessSpeed = it.seamlessSpeed.coerceIn(SEAMLESS_SPEED_RANGE),
                seamlessDim = it.seamlessDim.coerceIn(SEAMLESS_DIM_RANGE),
                seamlessBackdropBlur = it.seamlessBackdropBlur.coerceIn(SEAMLESS_BACKDROP_BLUR_RANGE),
                customUiScalePercentHundredths = it.customUiScalePercentHundredths.coerceIn(UI_SCALE_PERCENT_HUNDREDTHS_RANGE),
                bottomNavigationTabs = it.bottomNavigationTabs.ifEmpty { BottomNavigationTab.defaults },
                homeContent = if (it.cloudDisabled) "local" else it.homeContent.takeIf { h -> h in homeContentSources } ?: source,
                minimumSeconds = it.minimumSeconds.coerceIn(SCAN_MINIMUM_SECONDS_RANGE),
                localBannerGlassRefraction = it.localBannerGlassRefraction.coerceIn(0, 200),
                localBannerGlassBlur = it.localBannerGlassBlur.coerceIn(0, 300),
                localBannerGlassOpacity = it.localBannerGlassOpacity.coerceIn(0, 250),
                localBannerGlassHighlight = it.localBannerGlassHighlight.coerceIn(0, 200),
                localBannerGlassCorner = it.localBannerGlassCorner.coerceIn(-64, 96),
                localBannerStyleConfigs = it.localBannerStyleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                neteaseBannerConfig = it.neteaseBannerConfig.copy(
                    styleConfigs = it.neteaseBannerConfig.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                ),
                qqBannerConfig = it.qqBannerConfig.copy(
                    styleConfigs = it.qqBannerConfig.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                ),
                kugouBannerConfig = it.kugouBannerConfig.copy(
                    styleConfigs = it.kugouBannerConfig.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                ),
                sodaBannerConfig = it.sodaBannerConfig.copy(
                    styleConfigs = it.sodaBannerConfig.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                ),
                bodianBannerConfig = it.bodianBannerConfig.copy(
                    styleConfigs = it.bodianBannerConfig.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                ),
                kuwoBannerConfig = it.kuwoBannerConfig.copy(
                    styleConfigs = it.kuwoBannerConfig.styleConfigs.mapValues { (_, cfg) -> cfg.normalized() },
                ),
                neteaseHomeLayout = it.neteaseHomeLayout.normalized(HomeSectionTarget.NETEASE),
                qqHomeLayout = it.qqHomeLayout.normalized(HomeSectionTarget.QQ),
                kugouHomeLayout = it.kugouHomeLayout.normalized(HomeSectionTarget.KUGOU),
                sodaHomeLayout = it.sodaHomeLayout.normalized(HomeSectionTarget.SODA),
                bodianHomeLayout = it.bodianHomeLayout.normalized(HomeSectionTarget.BODIAN),
                kuwoHomeLayout = it.kuwoHomeLayout.normalized(HomeSectionTarget.KUWO),
                homeSidebar = it.homeSidebar.normalized(),
                search = it.search.normalized(),
                customHapticStrengthTenths = it.customHapticStrengthTenths
                    .coerceIn(CUSTOM_HAPTIC_STRENGTH_TENTHS_RANGE))
        }
        prefs.edit().putString("navigation", v.navigation).putString("labels", v.labels)
            .putInt("liquidGlassVersion", v.liquidGlassVersion.number)
            .putString("settingsIconStyle", v.settingsIconStyle.preferenceValue)
            .putInt("navigationOffsetDp", v.navigationOffsetDp)
            .putString("uiScalePreset", v.uiScalePreset.name)
            .putInt("customUiScalePercentHundredths", v.customUiScalePercentHundredths)
            .putStringSet("bottomNavigationTabs", v.bottomNavigationTabs.mapTo(mutableSetOf()) { it.key })
            .putString("bottomNavigationOrder", v.bottomNavigationOrder.joinToString(",") { it.key })
            .putBoolean("bottomNavigationLegacyMigrated", true)
            .putBoolean("bottomNavigationAggregateMigrated", true)
            .putBoolean("aggregateAutoCollectSongs", v.aggregateAutoCollectSongs)
            .putBoolean("aggregateAutoCollectPlaylists", v.aggregateAutoCollectPlaylists)
            .putBoolean("aggregateAutoCollectAlbums", v.aggregateAutoCollectAlbums)
            .putBoolean("predictive", v.predictive).putFloat("backMaximum", v.maxBackProgress)
            .putBoolean("seamlessAnimationEnabled", v.seamlessAnimationEnabled)
            .putFloat("seamlessSpeed", v.seamlessSpeed).putFloat("seamlessDim", v.seamlessDim)
            .putBoolean("seamlessTilt", v.seamlessTilt)
            .putBoolean("seamlessParallelTakeover", v.seamlessParallelTakeover)
            .putBoolean("personalFmGlassStage", v.personalFmGlassStage)
            .putFloat("seamlessBackdropBlurScale", v.seamlessBackdropBlur)
            .remove("seamlessBackdropBlur")
            .putBoolean("limitIdleRefresh60", v.limitIdleRefresh60)
            .putBoolean("unlockAllFrameRateLimits", v.unlockAllFrameRateLimits)
            .putBoolean("reduceMotion", v.reduceMotion)
            .putString("hapticStrength", v.hapticStrength.preferenceValue)
            .putInt("customHapticStrengthTenths", v.customHapticStrengthTenths)
            .putBoolean("smoothCornerCards", v.smoothCornerCards)
            .putString("theme", v.theme).putString("uiStyle", v.uiStyle)
            .putString("colorExtractionMode", v.colorExtractionMode.prefValue)
            .putBoolean("monet", v.colorExtractionMode == ColorExtractionMode.MONET)
            .putString("color", v.color)
            .putInt("customColor", v.customColor).putInt("palette", v.palette).putInt("colorSpec", v.colorSpec)
            .putString("pageBackgroundMode", v.pageBackgroundMode.prefValue)
            .putInt("pageBackgroundColor", v.pageBackgroundColor)
            .putString("navigationTitleMode", v.navigationTitleMode.prefValue)
            .putString("language", v.language).putBoolean("whitelist", v.whitelist)
            .putString("homeContent", v.homeContent)
            .putStringSet("homeCoverflowSections", v.homeCoverflowSections.toMutableSet())
            .putStringSet("homeCoverflowDisabledSections", v.homeCoverflowDisabledSections.toMutableSet())
            .putBoolean("homeCoverflowEnabled", v.homeCoverflowSections.isNotEmpty())
            .putBoolean("durationFilter", v.durationFilter).putInt("minimumSeconds", v.minimumSeconds)
            .putStringSet("blacklist", v.blacklist)
            .putBoolean("filenameBlockEnabled", v.filenameBlockRules.enabled)
            .putString("filenameBlockKeywords", v.filenameBlockRules.keywords)
            .putString("filenameBlockPatterns", v.filenameBlockRules.patterns)
            .putBoolean("disableAdvancedMaterial", v.disableAdvancedMaterial)
            .putBoolean("adaptIrregularCovers", v.adaptIrregularCovers)
            .putString("cloudSource", v.cloudSource).putString("cloudSearchSource", v.cloudSearchSource)
            .putStringSet("cloudVisibleSources", v.cloudVisibleSources)
            .putBoolean("cloudDisabled", v.cloudDisabled).putBoolean("heartbeatEnabled", v.heartbeatEnabled)
            .putBoolean("neteaseScrobbleEnabled", v.neteaseScrobbleEnabled)
            .putBoolean("neteaseShowVipBadge", v.neteaseShowVipBadge)
            .putBoolean("neteaseShowCloudUpload", v.neteaseShowCloudUpload)
            .putBoolean("qqShowVipBadge", v.qqShowVipBadge)
            .putBoolean("cloudShowVipLevel", v.cloudShowVipLevel)
            .putString("localAvatarPath", v.localAvatarPath)
            .putString("localUserName", v.localUserName)
            .putString("localHomeSignature", v.localHomeSignature)
            .putString("localBannerStyle", v.localBannerStyle.name)
            .putString("localBannerPath", v.localBannerPath)
            .putString("localBannerMotionPlayMode", v.localBannerMotionPlayMode.name)
            .putInt("localBannerGlassRefraction", v.localBannerGlassRefraction)
            .putInt("localBannerGlassBlur", v.localBannerGlassBlur)
            .putInt("localBannerGlassOpacity", v.localBannerGlassOpacity)
            .putInt("localBannerGlassHighlight", v.localBannerGlassHighlight)
            .putInt("localBannerGlassCorner", v.localBannerGlassCorner)
            .putBoolean("localBannerGlassDispersion", v.localBannerGlassDispersion)
            .putString("localBannerStyleConfigs", encodeBannerStyleConfigs(v.localBannerStyleConfigs))
            .putString("neteaseBannerConfig", encodeHomeBannerConfig(v.neteaseBannerConfig))
            .putString("qqBannerConfig", encodeHomeBannerConfig(v.qqBannerConfig))
            .putString("kugouBannerConfig", encodeHomeBannerConfig(v.kugouBannerConfig))
            .putString("sodaBannerConfig", encodeHomeBannerConfig(v.sodaBannerConfig))
            .putString("bodianBannerConfig", encodeHomeBannerConfig(v.bodianBannerConfig))
            .putString("kuwoBannerConfig", encodeHomeBannerConfig(v.kuwoBannerConfig))
            .putStringSet("hiddenHomeUserCardTargets", v.hiddenHomeUserCardTargets.mapTo(mutableSetOf()) { it.name })
            .putString("neteaseHomeLayout", encodeHomeSectionLayout(v.neteaseHomeLayout, HomeSectionTarget.NETEASE))
            .putString("qqHomeLayout", encodeHomeSectionLayout(v.qqHomeLayout, HomeSectionTarget.QQ))
            .putString("kugouHomeLayout", encodeHomeSectionLayout(v.kugouHomeLayout, HomeSectionTarget.KUGOU))
            .putString("sodaHomeLayout", encodeHomeSectionLayout(v.sodaHomeLayout, HomeSectionTarget.SODA))
            .putString("bodianHomeLayout", encodeHomeSectionLayout(v.bodianHomeLayout, HomeSectionTarget.BODIAN))
            .putString("kuwoHomeLayout", encodeHomeSectionLayout(v.kuwoHomeLayout, HomeSectionTarget.KUWO))
            .putBoolean("kugouOnly", v.kugouOnly)
            .putBoolean("kugouShowVipBadge", v.kugouShowVipBadge)
            .putBoolean("sodaShowVipBadge", v.sodaShowVipBadge)
            .putBoolean("bodianShowVipBadge", v.bodianShowVipBadge)
            .putBoolean("kuwoShowVipBadge", v.kuwoShowVipBadge)
            .putString("homeSidebarConfig", encodeHomeSidebarConfig(v.homeSidebar))
            .putString("searchSettingsConfig", encodeSearchSettingsConfig(v.search))
            .putString("notificationLeftButton", v.notificationLeftButton.prefValue)
            .putString("notificationRightButton", v.notificationRightButton.prefValue)
            .apply()
        value = v
        btm.m.auraplayer.widget.WidgetUpdateCoordinator.requestUpdate(appContext)
    }

    companion object {
        internal fun decodeBannerStyleConfigs(
            raw: String?,
            legacyGlassTemplate: LocalBannerStyleConfig? = null,
        ): Map<LocalBannerStyle, LocalBannerStyleConfig> {
            val json = raw?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
            return LocalBannerStyle.entries.filter { it != LocalBannerStyle.NONE }.associateWith { style ->
                val defaults = defaultLocalBannerStyleConfig(style)
                val base = if (legacyGlassTemplate != null &&
                    (style == LocalBannerStyle.GLASS_POSTER || style == LocalBannerStyle.IMMERSIVE_GLASS)
                ) {
                    legacyGlassTemplate.copy(heightDp = defaults.heightDp).normalized()
                } else {
                    defaults
                }
                val item = json?.optJSONObject(style.name) ?: return@associateWith base
                val bgStyle = HomeBackgroundStyle.entries.firstOrNull {
                    it.name == item.optString("backgroundStyle")
                } ?: base.backgroundStyle
                base.copy(
                    heightDp = item.optInt("heightDp", base.heightDp),
                    glassRefraction = item.optInt("glassRefraction", base.glassRefraction),
                    glassBlur = item.optInt("glassBlur", base.glassBlur),
                    glassOpacity = item.optInt("glassOpacity", base.glassOpacity),
                    glassHighlight = item.optInt("glassHighlight", base.glassHighlight),
                    glassCorner = item.optInt("glassCorner", base.glassCorner),
                    glassDispersion = item.optBoolean("glassDispersion", base.glassDispersion),
                    backgroundStyle = bgStyle,
                    backgroundBlurDp = item.optInt("backgroundBlurDp", base.backgroundBlurDp),
                ).normalized()
            }
        }

        internal fun encodeBannerStyleConfigs(configs: Map<LocalBannerStyle, LocalBannerStyleConfig>): String =
            encodeBannerStyleConfigsJson(configs).toString()

        private fun encodeBannerStyleConfigsJson(configs: Map<LocalBannerStyle, LocalBannerStyleConfig>): JSONObject =
            JSONObject().apply {
                LocalBannerStyle.entries.filter { it != LocalBannerStyle.NONE }.forEach { style ->
                    val cfg = (configs[style] ?: defaultLocalBannerStyleConfig(style)).normalized()
                    put(style.name, JSONObject().apply {
                        put("heightDp", cfg.heightDp)
                        put("glassRefraction", cfg.glassRefraction)
                        put("glassBlur", cfg.glassBlur)
                        put("glassOpacity", cfg.glassOpacity)
                        put("glassHighlight", cfg.glassHighlight)
                        put("glassCorner", cfg.glassCorner)
                        put("glassDispersion", cfg.glassDispersion)
                        put("backgroundStyle", cfg.backgroundStyle.name)
                        put("backgroundBlurDp", cfg.backgroundBlurDp)
                    })
                }
            }

        internal fun decodeHomeBannerConfig(raw: String?): HomeBannerConfig {
            val json = raw?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return HomeBannerConfig()
            val style = LocalBannerStyle.entries.firstOrNull { it.name == json.optString("style") }
                ?: LocalBannerStyle.NONE
            val imagePath = json.optString("imagePath", "")
            val motionPlayMode = BannerMotionPlayMode.entries.firstOrNull {
                it.name == json.optString("motionPlayMode")
            } ?: BannerMotionPlayMode.LOOP
            val styleConfigs = decodeBannerStyleConfigs(json.optJSONObject("styleConfigs")?.toString())
            return HomeBannerConfig(
                style = style,
                imagePath = imagePath,
                motionPlayMode = motionPlayMode,
                styleConfigs = styleConfigs,
            )
        }

        internal fun encodeHomeBannerConfig(config: HomeBannerConfig): String =
            JSONObject().apply {
                put("style", config.style.name)
                put("imagePath", config.imagePath)
                put("motionPlayMode", config.motionPlayMode.name)
                put("styleConfigs", encodeBannerStyleConfigsJson(config.styleConfigs))
            }.toString()

        internal fun decodeHomeSectionLayout(raw: String?, target: HomeSectionTarget): HomeSectionLayoutConfig {
            val json = raw?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return HomeSectionLayoutConfig().normalized(target)
            val orderArray = json.optJSONArray("order")
            val order = buildList {
                if (orderArray != null) {
                    for (i in 0 until orderArray.length()) {
                        orderArray.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            val hiddenArray = json.optJSONArray("hidden")
            val hidden = buildSet {
                if (hiddenArray != null) {
                    for (i in 0 until hiddenArray.length()) {
                        hiddenArray.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                    }
                }
            }
            return HomeSectionLayoutConfig(order = order, hidden = hidden).normalized(target)
        }

        internal fun encodeHomeSectionLayout(config: HomeSectionLayoutConfig, target: HomeSectionTarget): String {
            val normalized = config.normalized(target)
            return JSONObject().apply {
                put("order", JSONArray(normalized.order))
                put("hidden", JSONArray(normalized.hidden.toList()))
            }.toString()
        }

        internal fun decodeHomeSidebarConfig(raw: String?): HomeSidebarConfig {
            val json = raw?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return HomeSidebarConfig()
            val sourcesArray = json.optJSONArray("sources")
            val sources = if (sourcesArray != null) {
                buildSet {
                    for (i in 0 until sourcesArray.length()) {
                        ListeningSource.fromKey(sourcesArray.optString(i))?.let(::add)
                    }
                }.ifEmpty { ListeningSource.ALL_SET }
            } else {
                ListeningSource.ALL_SET
            }
            return HomeSidebarConfig(
                enabled = json.optBoolean("enabled", true),
                sources = sources,
                defaultPeriod = ArchivePeriod.fromKey(json.optString("defaultPeriod", null)),
                swipeGesture = if (json.has("swipeGesture")) {
                    SidebarSwipeGesture.fromKey(json.optString("swipeGesture"))
                } else if (json.optBoolean("swipeLeftToOpen", false)) {
                    SidebarSwipeGesture.LEFT
                } else {
                    SidebarSwipeGesture.DISABLED
                },
                showHeaderButton = json.optBoolean("showHeaderButton", true),
                showDurationCard = json.optBoolean("showDurationCard", true),
                showHeatmap = json.optBoolean("showHeatmap", true),
                showTopSongs = json.optBoolean("showTopSongs", true),
                topSongsLimit = json.optInt("topSongsLimit", 6),
                showTopAlbums = json.optBoolean("showTopAlbums", true),
                topAlbumsLimit = json.optInt("topAlbumsLimit", 4),
                widthPercent = json.optInt("widthPercent", 86),
                followScreenCorner = json.optBoolean("followScreenCorner", true),
                cornerRadiusDp = json.optInt("cornerRadiusDp", 28),
                showBorder = json.optBoolean("showBorder", true),
                sidebarBlurOffset = json.optInt("sidebarBlurOffset", 0),
                backdropBlur = json.optBoolean("backdropBlur", true),
                fullScreenBlurOffset = json.optInt("fullScreenBlurOffset", 0),
            ).normalized()
        }

        internal fun encodeHomeSidebarConfig(config: HomeSidebarConfig): String {
            val n = config.normalized()
            return JSONObject().apply {
                put("enabled", n.enabled)
                put("sources", JSONArray(n.sources.map { it.key }))
                put("defaultPeriod", n.defaultPeriod.key)
                put("swipeGesture", n.swipeGesture.key)
                put("showHeaderButton", n.showHeaderButton)
                put("showDurationCard", n.showDurationCard)
                put("showHeatmap", n.showHeatmap)
                put("showTopSongs", n.showTopSongs)
                put("topSongsLimit", n.topSongsLimit)
                put("showTopAlbums", n.showTopAlbums)
                put("topAlbumsLimit", n.topAlbumsLimit)
                put("widthPercent", n.widthPercent)
                put("followScreenCorner", n.followScreenCorner)
                put("cornerRadiusDp", n.cornerRadiusDp)
                put("showBorder", n.showBorder)
                put("sidebarBlurOffset", n.sidebarBlurOffset)
                put("backdropBlur", n.backdropBlur)
                put("fullScreenBlurOffset", n.fullScreenBlurOffset)
            }.toString()
        }

        internal fun decodeSearchSettingsConfig(raw: String?): SearchSettingsConfig {
            val json = raw?.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
                ?: return SearchSettingsConfig()
            val sourcesArray = json.optJSONArray("sources")
            val sources = if (sourcesArray != null) {
                buildSet {
                    for (i in 0 until sourcesArray.length()) {
                        SearchContentScope.fromKey(sourcesArray.optString(i))?.let(::add)
                    }
                }.ifEmpty { SearchContentScope.ALL_SET }
            } else {
                SearchContentScope.ALL_SET
            }
            val fieldsArray = json.optJSONArray("localFields")
            val localFields = if (fieldsArray != null) {
                buildSet {
                    for (i in 0 until fieldsArray.length()) {
                        LocalSearchField.fromKey(fieldsArray.optString(i))?.let(::add)
                    }
                }.ifEmpty { LocalSearchField.DEFAULT_SET }
            } else {
                LocalSearchField.DEFAULT_SET
            }
            val defaultScope = SearchContentScope.fromKey(json.optString("defaultScope")) ?: SearchContentScope.LOCAL
            val defaultCategory = SearchCategory.entries.firstOrNull {
                it.name == json.optString("defaultCategory")
            } ?: SearchCategory.ALL
            return SearchSettingsConfig(
                sources = sources,
                defaultScope = defaultScope,
                showCategoryTabs = json.optBoolean("showCategoryTabs", true),
                defaultCategory = defaultCategory,
                localFields = localFields,
                multiKeyword = json.optBoolean("multiKeyword", true),
                ignoreCase = json.optBoolean("ignoreCase", true),
                prioritizeTitleMatch = json.optBoolean("prioritizeTitleMatch", true),
                autoFocusKeyboard = json.optBoolean("autoFocusKeyboard", true),
                restoreSearchOnBack = json.optBoolean("restoreSearchOnBack", false),
                rememberQuery = json.optBoolean("rememberQuery", true),
                rememberFilters = json.optBoolean("rememberFilters", false),
                historyEnabled = json.optBoolean("historyEnabled", true),
                historyLimit = json.optInt("historyLimit", 10),
                debounceMs = json.optInt("debounceMs", 300),
                closeOnPlay = json.optBoolean("closeOnPlay", false),
                showResultMore = json.optBoolean("showResultMore", true),
                material = SearchMaterial.fromKey(json.optString("material")),
                fullScreenBlurPercent = json.optInt("fullScreenBlurPercent", 0),
                fullScreenOpacityPercent = json.optInt("fullScreenOpacityPercent", 0),
                fullScreenDarkenPercent = json.optInt("fullScreenDarkenPercent", 30),
                searchLyrics = json.optBoolean("searchLyrics", true),
            ).normalized()
        }

        internal fun encodeSearchSettingsConfig(config: SearchSettingsConfig): String {
            val n = config.normalized()
            return JSONObject().apply {
                put("sources", JSONArray(n.sources.map { it.key }))
                put("defaultScope", n.defaultScope.key)
                put("showCategoryTabs", n.showCategoryTabs)
                put("defaultCategory", n.defaultCategory.name)
                put("localFields", JSONArray(n.localFields.map { it.key }))
                put("multiKeyword", n.multiKeyword)
                put("ignoreCase", n.ignoreCase)
                put("prioritizeTitleMatch", n.prioritizeTitleMatch)
                put("autoFocusKeyboard", n.autoFocusKeyboard)
                put("restoreSearchOnBack", n.restoreSearchOnBack)
                put("rememberQuery", n.rememberQuery)
                put("rememberFilters", n.rememberFilters)
                put("historyEnabled", n.historyEnabled)
                put("historyLimit", n.historyLimit)
                put("debounceMs", n.debounceMs)
                put("closeOnPlay", n.closeOnPlay)
                put("showResultMore", n.showResultMore)
                put("material", n.material.key)
                put("fullScreenBlurPercent", n.fullScreenBlurPercent)
                put("fullScreenOpacityPercent", n.fullScreenOpacityPercent)
                put("fullScreenDarkenPercent", n.fullScreenDarkenPercent)
                put("searchLyrics", n.searchLyrics)
            }.toString()
        }
        fun normalizeCloudSearchSource(raw: String?, previousDisplaySource: String? = null): String = when (raw) {
            "all" -> "all"
            "qq" -> "qq"
            "kugou" -> "kugou"
            "netease" -> "netease"
            "bilibili" -> "bilibili"
            "soda" -> "soda"
            "bodian" -> "bodian"
            "kuwo" -> "kuwo"
            null -> when (previousDisplaySource) {
                "all" -> "all"
                "qq" -> "qq"
                "kugou" -> "kugou"
                "bilibili" -> "bilibili"
                "soda" -> "soda"
                "bodian" -> "bodian"
                "kuwo" -> "kuwo"
                else -> "netease"
            }
            else -> "netease"
        }

        /** 将持久化或外部传入的界面风格值规范化为已支持的选项。 */
        @JvmStatic
        fun normalizeUiStyle(raw: String?): String = when (raw) {
            "material" -> "material"
            "one" -> "one"
            else -> "hyper"
        }
    }
}

data class PlaybackHistorySnapshot(
    val recent: Map<String, Long>,
    val counts: Map<String, Int>,
)

internal fun parsePlaybackHistorySnapshot(values: Map<String, *>): PlaybackHistorySnapshot {
    val recent = HashMap<String, Long>()
    val counts = HashMap<String, Int>()
    for ((key, value) in values) {
        when {
            key.startsWith("recent.") -> (value as? Number)?.let { recent[key.removePrefix("recent.")] = it.toLong() }
            key.startsWith("count.") -> (value as? Number)?.let { counts[key.removePrefix("count.")] = it.toInt() }
        }
    }
    return PlaybackHistorySnapshot(recent, counts)
}

class LibraryHistory(context: Context) {
    private val prefs = context.getSharedPreferences("aura.library", Context.MODE_PRIVATE)
    private val lock = Any()
    var revision by mutableStateOf(0); private set
    private var favoritesSnapshot: Set<String>? = null
    private var favoriteAlbumsSnapshot: Set<String>? = null
    private var favoriteAlbumRecordMap: LinkedHashMap<String, CatalogAlbum>? = null
    private var playlistsSnapshot: List<LocalPlaylist>? = null
    private var searchHistorySnapshot: List<String>? = null
    private var playbackStatsCache: PlaybackStatsCache? = null

    private class PlaybackStatsCache(
        val recent: HashMap<String, Long>,
        val counts: HashMap<String, Int>,
    )

    fun favorites(): Set<String> = synchronized(lock) { favoritesLocked() }

    private fun favoritesLocked(): Set<String> =
        favoritesSnapshot ?: prefs.getStringSet("favorites", emptySet()).orEmpty().toSet().also { favoritesSnapshot = it }

    fun toggle(song: Song) {
        val key = song.key
        synchronized(lock) {
            val old = favoritesLocked()
            val updated = if (key in old) old - key else old + key
            prefs.edit().putStringSet("favorites", updated).apply()
            favoritesSnapshot = updated
        }
        revision++
    }

    fun favoriteAlbums(): Set<String> = synchronized(lock) { favoriteAlbumsLocked() }

    private fun favoriteAlbumsLocked(): Set<String> =
        favoriteAlbumsSnapshot ?: prefs.getStringSet("favorite_albums", emptySet()).orEmpty().toSet().also { favoriteAlbumsSnapshot = it }

    fun setFavoriteAlbum(key: String, favorite: Boolean, album: CatalogAlbum? = null) {
        synchronized(lock) {
            val old = favoriteAlbumsLocked()
            val updated = if (favorite) old + key else old - key
            val records = favoriteAlbumRecordMapLocked()
            if (favorite && album != null) records[key] = album
            else if (!favorite) records.remove(key)
            val editor = prefs.edit().putStringSet("favorite_albums", updated)
            editor.putString("favorite_album_records", recordsToJson(records)).apply()
            favoriteAlbumsSnapshot = updated
        }
        revision++
    }

    fun favoriteAlbumRecords(): List<CatalogAlbum> = synchronized(lock) {
        favoriteAlbumRecordMapLocked().values.toList()
    }

    private fun favoriteAlbumRecordMapLocked(): LinkedHashMap<String, CatalogAlbum> {
        favoriteAlbumRecordMap?.let { return it }
        val result = LinkedHashMap<String, CatalogAlbum>()
        runCatching {
            val records = JSONObject(prefs.getString("favorite_album_records", "{}") ?: "{}")
            records.keys().forEach { key ->
                records.optJSONObject(key)?.let { o ->
                    result[key] = CatalogAlbum(
                        id = o.optLong("id", 0L),
                        title = o.optString("title", ""),
                        artwork = o.optString("artwork", ""),
                        artistId = o.optLong("artistId", 0L),
                        artist = o.optString("artist", ""),
                        published = o.optLong("published", 0L),
                        count = o.optInt("count", 0),
                        provider = o.optString("provider", ""),
                        remoteId = o.optString("remoteId", ""),
                    )
                }
            }
        }
        favoriteAlbumRecordMap = result
        return result
    }

    private fun recordsToJson(records: Map<String, CatalogAlbum>): String {
        val json = JSONObject()
        records.forEach { (key, album) ->
            json.put(key, JSONObject()
                .put("id", album.id)
                .put("title", album.title)
                .put("artwork", album.artwork)
                .put("artistId", album.artistId)
                .put("artist", album.artist)
                .put("published", album.published)
                .put("count", album.count)
                .put("provider", album.provider)
                .put("remoteId", album.remoteId))
        }
        return json.toString()
    }

    private fun playbackStatsLocked(): PlaybackStatsCache {
        playbackStatsCache?.let { return it }
        val snapshot = parsePlaybackHistorySnapshot(prefs.all)
        return PlaybackStatsCache(HashMap(snapshot.recent), HashMap(snapshot.counts)).also { playbackStatsCache = it }
    }

    /** 最近播放/播放次数一次性快照：避免逐首查 SharedPreferences，也供首页重建与最近播放页共用。 */
    fun playbackHistorySnapshot(): PlaybackHistorySnapshot = synchronized(lock) {
        val stats = playbackStatsLocked()
        PlaybackHistorySnapshot(stats.recent.toMap(), stats.counts.toMap())
    }

    fun record(song: Song) {
        val key = song.key
        val now = System.currentTimeMillis()
        synchronized(lock) {
            val stats = playbackStatsLocked()
            val nextCount = (stats.counts[key] ?: 0) + 1
            stats.recent[key] = now
            stats.counts[key] = nextCount
            prefs.edit().putLong("recent.$key", now).putInt("count.$key", nextCount).apply()
        }
        revision++
    }

    fun recent(song: Song): Long = synchronized(lock) { playbackStatsLocked().recent[song.key] ?: 0L }

    fun count(song: Song): Int = synchronized(lock) { playbackStatsLocked().counts[song.key] ?: 0 }

    fun playlists(): List<LocalPlaylist> = synchronized(lock) { playlistsLocked() }

    private fun playlistsLocked(): List<LocalPlaylist> =
        playlistsSnapshot ?: runCatching {
            val array = JSONArray(prefs.getString("playlists", "[]"))
            List(array.length()) { i -> array.getJSONObject(i).let { o ->
                val ids = o.getJSONArray("songs")
                LocalPlaylist(o.getString("id"), o.getString("name"), List(ids.length()) { ids.getString(it) })
            } }
        }.getOrDefault(emptyList()).also { playlistsSnapshot = it }

    fun savePlaylists(playlists: List<LocalPlaylist>) {
        val snapshot = playlists.map { it.copy(songKeys = it.songKeys.toList()) }
        val data = JSONArray()
        snapshot.forEach { data.put(JSONObject().put("id", it.id).put("name", it.name).put("songs", JSONArray(it.songKeys))) }
        synchronized(lock) {
            prefs.edit().putString("playlists", data.toString()).commit()
            playlistsSnapshot = snapshot
        }
        revision++
    }

    fun searchHistory(): List<String> = synchronized(lock) { searchHistoryLocked() }

    private fun searchHistoryLocked(): List<String> =
        searchHistorySnapshot ?: runCatching {
            val array = JSONArray(prefs.getString("search_history", "[]"))
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optString(i).trim()
                    if (item.isNotEmpty() && item !in this) add(item)
                }
            }
        }.getOrDefault(emptyList()).also { searchHistorySnapshot = it }

    fun saveSearchHistory(entries: List<String>) {
        val snapshot = entries.toList()
        val data = JSONArray()
        snapshot.forEach { data.put(it) }
        synchronized(lock) {
            prefs.edit().putString("search_history", data.toString()).apply()
            searchHistorySnapshot = snapshot
        }
        revision++
    }
}
