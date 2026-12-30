package btm.m.auraplayer.ui.player
import top.yukonga.miuix.kmp.icon.symbol.SharedMembers
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.highlight.Highlight
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils.Companion.DialogLayout
import kotlin.math.roundToInt
import btm.m.auraplayer.ui.auraRoundedShape

import androidx.lifecycle.compose.collectAsStateWithLifecycle

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.R
import btm.m.auraplayer.data.creditedArtists
import btm.m.auraplayer.data.isBilibili
import btm.m.auraplayer.data.isKugou
import btm.m.auraplayer.data.isQq
import btm.m.auraplayer.data.netease
import btm.m.auraplayer.lyrics.LyricSize
import btm.m.auraplayer.playback.*
import btm.m.auraplayer.ui.*
import btm.m.auraplayer.ui.navigation.NavigationMaterial
import btm.m.auraplayer.ui.navigation.NavigationStyle
import btm.m.auraplayer.ui.navigation.withNavigationHighlight
import btm.m.auraplayer.ui.navigation.alive.AliveMaterial
import btm.m.auraplayer.ui.navigation.alive.aliveSurface
import btm.m.auraplayer.vocalsep.VocalSepManager
import com.kyant.backdrop.Backdrop as KyantBackdrop
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.glass.GlassNavigationBarDefaults
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Album2
import top.yukonga.miuix.kmp.icon.symbol.AppRecording
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.EditSubtitle
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Merge
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.SearchDevice
import top.yukonga.miuix.kmp.icon.symbol.Timer
import top.yukonga.miuix.kmp.icon.symbol.VolumeUp
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

@Composable
internal fun PlayerActionsSheet(
    model: AuraViewModel,
    show: Boolean,
    menuBackdrop: com.kyant.backdrop.Backdrop,
    lyricSizeInMoreSheet: Boolean,
    singAndTranslationInMoreSheet: Boolean,
    vocalSepInMoreSheet: Boolean,
    onAddToPlaylist: () -> Unit = {},
    onAudioOutput: (Rect?) -> Unit = {},
    onTogetherListen: (Rect?) -> Unit = {},
    togetherSummary: String = "",
    onPickPart: (() -> Unit)? = null,
    dismiss: () -> Unit,
    openPage: (String) -> Unit,
    closePlayer: () -> Unit,
    onBusy: (Boolean) -> Unit,
    expressive: PlayerExpressiveColors? = null,
    statusHintVisible: Boolean = false,
    statusHintText: String = "",
    onStatusHint: (String) -> Unit = {},
) {
    val sheetInk = Color(0xFF17161C)
    val sheetSubInk = Color(0xFF66636F)
    val baseExpressive = expressive ?: if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        LocalAuraExpressiveScheme.current?.toPlayerExpressiveColors()
    } else null
    // 更多面板固定为白色半透明；Material 分支保留分组卡片结构，但统一换成浅色表面与深色文字。
    val effectiveExpressive = baseExpressive?.copy(
        dark = false,
        surface = Color.White,
        surfaceContainerLow = Color.White,
        surfaceContainer = Color.White.copy(alpha = 0.46f),
        surfaceContainerHigh = Color.White.copy(alpha = 0.62f),
        surfaceContainerHighest = Color.White.copy(alpha = 0.78f),
        onSurface = sheetInk,
        onSurfaceVariant = sheetSubInk,
        primaryContainer = baseExpressive.primary.copy(alpha = 0.14f),
        onPrimaryContainer = baseExpressive.primary,
        secondaryContainer = baseExpressive.primary.copy(alpha = 0.14f),
        onSecondaryContainer = baseExpressive.primary,
        outlineVariant = sheetInk.copy(alpha = 0.10f),
        activeInk = sheetInk,
        secondaryInk = sheetSubInk,
        timeInk = sheetSubInk,
        iconInk = sheetSubInk,
        dragHandleColor = sheetInk.copy(alpha = 0.34f),
    )
    val song = rememberLastNonNull(model.current) ?: return
    val appContext = LocalContext.current.applicationContext as AuraApplication
    val effects = appContext.effects
    val effectsState by effects.state.collectAsStateWithLifecycle()
    val vocalStrength = VocalSepManager.strengthState.value
    val vocalEnabled = VocalSepManager.enabledState.value
    val vocalAvailable = VocalSepManager.availableState.value
    // Both menus include the actual stream when the catalogue has not arrived yet.
    val levels = model.qualityDetails.ifEmpty { streamQuality(model.streamInfo)?.let(::listOf).orEmpty() }
    var artists by remember(song.key) { mutableStateOf(song.creditedArtists()) }
    var audioInfoOpen by remember(song.key) { mutableStateOf(false) }
    // 倍速/定时生效后的临时胶囊由播放页顶层统一管理，避免面板内滚动位置把它带出视口。
    fun showStatusHint(text: String) = onStatusHint(text)
    LaunchedEffect(show, song.key) { if (show) artists = model.resolveSongArtists(song) }
    LaunchedEffect(show, song.key) { if (show && song.cloud) model.refreshQualities() }
    LaunchedEffect(show) { onBusy(show); if (!show) audioInfoOpen = false }
    DisposableEffect(Unit) { onDispose { onBusy(false) } }
    val foreground = sheetInk
    val titleColors = BasicComponentColors(foreground, foreground.copy(alpha = .35f))
    val summaryColors = BasicComponentColors(foreground.copy(alpha = .68f), foreground.copy(alpha = .3f))
    @Composable fun leading(icon: ImageVector) { Image(icon, null, Modifier.padding(end = 14.dp).size(24.dp), colorFilter = ColorFilter.tint(foreground)) }
    // 白色半透明面板固定走统一的浅色菜单行，不再跟随 OneUI 深色文字分支。
    // SheetActionRow 自己已带确认触感；Miuix ArrowPreference 分支在这里补一次同样的触感。
    val sheetHaptics = LocalHapticFeedback.current
    @Composable fun action(icon: ImageVector, title: String, summary: String? = null, enabled: Boolean = true,
                            position: SheetItemPosition = SheetItemPosition.SINGLE, click: () -> Unit) {
        if (effectiveExpressive != null) {
            SheetActionRow(icon, title, summary, enabled, expressive = effectiveExpressive, position = position, onClick = click)
        } else {
            ArrowPreference(title, summary = summary, titleColor = titleColors, summaryColor = summaryColors,
                startAction = { leading(icon) }, insideMargin = PaddingValues(horizontal = 20.dp, vertical = 12.dp), enabled = enabled,
                onClick = {
                    if (enabled) sheetHaptics.performAuraConfirm()
                    click()
                })
        }
    }
    @Composable fun divider() {
        if (effectiveExpressive == null) {
            HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 5.dp), color = foreground.copy(alpha = .13f))
        } else {
            Spacer(Modifier.height(10.dp))
        }
    }
    val sheetShape: Shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    // 白色半透明毛玻璃表面：与音质/收藏到歌单/音频输出子面板共享同一套 Alive 材质参数。
    val sheetModifier = Modifier.sharedAliveGlass(menuBackdrop, sheetShape)
    val sheetScrollState = rememberScrollState()
    // 每次打开「更多」都从顶部开始，不在下次打开时停在上一轮的滚动位置。
    LaunchedEffect(show) {
        if (show && sheetScrollState.value != 0) sheetScrollState.scrollTo(0)
    }
    // 点击「更多」先展开半屏（约到封面页歌名位置），继续上滑或从内容顶部上滑再展开到全屏。
    TwoDetentPlayerSheet(
        show = show,
        onDismissRequest = dismiss,
        sheetModifier = sheetModifier,
        shape = sheetShape,
        scrollState = sheetScrollState,
        dragHandleColor = effectiveExpressive?.dragHandleColor ?: foreground.copy(alpha = .45f),
    ) {
        CompositionLocalProvider(
            LocalSheetForceLight provides true,
            LocalSheetForegroundOverride provides foreground,
        ) {
        Box(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().verticalScroll(sheetScrollState).navigationBarsPadding().padding(bottom = 12.dp)) {
            if (effectiveExpressive != null) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(auraRoundedShape(24.dp))
                        .background(effectiveExpressive.surfaceContainerHigh)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Artwork(song.artwork, Modifier.size(56.dp), cornerRadius = 16.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(song.title, color = effectiveExpressive.onSurface, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                            color = effectiveExpressive.secondaryInk, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            } else {
                Row(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(song.artwork, Modifier.size(58.dp), cornerRadius = ListArtworkCornerRadius)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(song.title, color = foreground, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOf(song.artist, song.album).filter { it.isNotBlank() }.joinToString(" · "),
                            color = foreground.copy(alpha = .7f), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            divider()
            val group1Modifier = if (effectiveExpressive != null) Modifier.fillMaxWidth().padding(horizontal = 16.dp) else Modifier.fillMaxWidth()
            Column(group1Modifier, verticalArrangement = Arrangement.spacedBy(if (effectiveExpressive != null) 2.dp else 0.dp)) {
                if (song.cloud && !song.isBilibili) {
                    if (song.netease) {
                        SongDownloadPreference(model, song, show, menuBackdrop, expressive = effectiveExpressive, position = SheetItemPosition.TOP)
                    }
                    val current = model.streamInfo?.let { stream -> levels.firstOrNull { it.quality.level == stream.level } }
                        ?: levels.firstOrNull { it.quality == model.quality }
                    val summary = current?.let { cloudQualityText(it, model.streamInfo?.takeIf { s -> s.level == it.quality.level }, model.audioFormat, song.isQq, song.isKugou) }
                        ?: model.streamInfo?.let { stream -> StreamQuality.entries.firstOrNull { it.level == stream.level }?.let { cloudQualityText(CloudQuality(it, AudioDetails()), stream, model.audioFormat, song.isQq, song.isKugou) } }
                        ?: if (model.qualityLoading) tr("loading", "加载中…") else qualityName(model.quality, song.isQq, song.isKugou)
                    SheetDropdown(MiuixIcons.Symbol.AppRecording.toImageVector(), tr("select_quality", "选择音质"), summary, menuBackdrop,
                        DropdownEntry(buildList {
                            if (model.qualityError) add(DropdownItem(tr("quality_retry", "获取音质失败，点击重试"), onClick = model::refreshQualities))
                            addAll(qualityDropdownItems(levels, current?.quality ?: model.quality, { cloudQualityText(it, isQq = song.isQq, isKugou = song.isKugou) }) { model.selectQuality(it.quality) })
                            if (isEmpty()) add(DropdownItem(if (model.qualityLoading) tr("loading", "加载中…") else tr("quality_unavailable", "此歌曲暂无可用音质"), enabled = false))
                        }), expressive = effectiveExpressive, position = if (song.netease) SheetItemPosition.MIDDLE else SheetItemPosition.TOP)
                }
                if (song.isBilibili && onPickPart != null) {
                    action(MiuixIcons.Symbol.Playlist.toImageVector(), tr("bilibili_select_part", "选择分P"), position = SheetItemPosition.MIDDLE) {
                        dismiss()
                        onPickPart()
                    }
                }
                action(MiuixIcons.Symbol.VolumeUp.toImageVector(), tr("audio_effects", "音效"), presetName(effectsState.current),
                    position = if (song.cloud && !song.isBilibili) SheetItemPosition.BOTTOM else SheetItemPosition.SINGLE) { dismiss(); closePlayer(); openPage("audio_effects") }
            }
            divider()
            Column(group1Modifier, verticalArrangement = Arrangement.spacedBy(if (effectiveExpressive != null) 2.dp else 0.dp)) {
                val outputName = rememberActiveAudioOutputName(show)
                var audioOutputBounds by remember { mutableStateOf(Rect.Zero) }
                Box(Modifier.onGloballyPositioned { audioOutputBounds = it.boundsInWindow() }) {
                    action(MiuixIcons.Symbol.SearchDevice.toImageVector(), tr("audio_output", "音频输出"), outputName, position = SheetItemPosition.SINGLE) {
                        onAudioOutput(audioOutputBounds.takeIf { rect -> rect.width > 1f && rect.height > 1f })
                    }
                }
            }
            divider()
            Column(group1Modifier, verticalArrangement = Arrangement.spacedBy(if (effectiveExpressive != null) 2.dp else 0.dp)) {
                action(MiuixIcons.Symbol.Playlist.toImageVector(), tr("add_to_playlist", "收藏到歌单"), position = SheetItemPosition.SINGLE) {
                    dismiss()
                    onAddToPlaylist()
                }
            }
            divider()
            Column(group1Modifier, verticalArrangement = Arrangement.spacedBy(if (effectiveExpressive != null) 2.dp else 0.dp)) {
                var togetherBounds by remember { mutableStateOf(Rect.Zero) }
                Box(Modifier.onGloballyPositioned { togetherBounds = it.boundsInWindow() }) {
                    action(
                        MiuixIcons.Symbol.SharedMembers.toImageVector(),
                        tr("together_listen", "一起听"),
                        togetherSummary.ifBlank { tr("together_listen_summary", "和同一 Wi-Fi 下的朋友同步播放") },
                        position = SheetItemPosition.SINGLE,
                    ) {
                        dismiss()
                        onTogetherListen(togetherBounds.takeIf { rect -> rect.width > 1f && rect.height > 1f })
                    }
                }
            }
            fun openCollectionFromSheet(launch: () -> Unit) {
                dismiss()
                val beforeId = model.activeCollectionId
                launch()
                closePlayer()
                val afterId = model.activeCollectionId
                if (afterId > 0L && (afterId != beforeId || model.collection != null)) {
                    openPage("collection:$afterId")
                }
            }
            divider()
            Column(group1Modifier, verticalArrangement = Arrangement.spacedBy(if (effectiveExpressive != null) 2.dp else 0.dp)) {
                action(MiuixIcons.Symbol.Album2.toImageVector(), tr("album", "专辑"), song.album, !song.cloud || song.albumId > 0, position = SheetItemPosition.TOP) {
                    openCollectionFromSheet { model.openSongAlbum(song) }
                }
                val artistPos = SheetItemPosition.MIDDLE
                if (artists.size > 1) {
                    SheetDropdown(MiuixIcons.Symbol.ContactsCircle.toImageVector(), tr("artist", "艺术家"), song.artist, menuBackdrop,
                        DropdownEntry(artists.map { artist ->
                            DropdownItem(artist.name, enabled = !song.cloud || artist.id > 0,
                                icon = { modifier -> Artwork(artist.artwork, modifier.size(30.dp), circular = true) },
                                onClick = { openCollectionFromSheet { model.openSongArtist(song, artist) } })
                        }), expressive = effectiveExpressive, position = artistPos)
                } else action(MiuixIcons.Symbol.ContactsCircle.toImageVector(), tr("artist", "艺术家"), song.artist, !song.cloud || song.artistId > 0, position = artistPos) {
                    // 单歌手也走带歌手信息的分支：用已解析出的歌手条目（含当前音源歌手 id），旧数据/换源遗留可自愈。
                    openCollectionFromSheet { artists.firstOrNull()?.let { artist -> model.openSongArtist(song, artist) } ?: model.openSongArtist(song) }
                }
                if (song.cloud) {
                    action(
                        MiuixIcons.Symbol.Merge.toImageVector(),
                        tr("production_team", "制作团队"),
                        position = SheetItemPosition.BOTTOM,
                    ) {
                        model.rememberSongForCredits(song)
                        dismiss()
                        closePlayer()
                        openPage(songCreditsRoute(song))
                    }
                } else {
                    action(MiuixIcons.Symbol.File.toImageVector(), tr("tag_editor", "标签编辑器"), position = SheetItemPosition.MIDDLE) {
                        dismiss(); closePlayer(); openPage(tagEditorRoute(song))
                    }
                    action(MiuixIcons.Symbol.Info.toImageVector(), tr("audio_info", "音频信息"), position = SheetItemPosition.BOTTOM) {
                        audioInfoOpen = true
                    }
                }
            }
            divider()
            Column(group1Modifier, verticalArrangement = Arrangement.spacedBy(if (effectiveExpressive != null) 2.dp else 0.dp)) {
                val timerEnd = model.sleepTimerEnd
                val timerRunning = model.sleepRemaining > 0
                val albumEnd = tr("sleep_timer_album_end", "当前专辑播完")
                val queueEnd = tr("sleep_timer_queue_end", "当前队列播完")
                val trackEnd = tr("sleep_timer_track_end", "播完当前曲")
                SheetDropdown(
                    icon = MiuixIcons.Symbol.Timer.toImageVector(),
                    title = tr("sleep_timer", "定时关闭"),
                    summary = when (timerEnd) {
                        SleepTimerEnd.ALBUM -> albumEnd
                        SleepTimerEnd.QUEUE -> queueEnd
                        SleepTimerEnd.TRACK -> trackEnd
                        null -> if (timerRunning) timerText(model.sleepRemaining) else tr("timer_off", "未开启")
                    },
                    backdrop = menuBackdrop,
                    entry = DropdownEntry(buildList {
                        add(DropdownItem(tr("cancel_timer", "取消定时关闭"),
                            selected = !timerRunning && timerEnd == null, onClick = {
                                model.setSleepTimer(0)
                                showStatusHint(tr("sleep_timer_cancelled", "已取消定时关闭"))
                            }))
                        add(DropdownItem(albumEnd, selected = timerEnd == SleepTimerEnd.ALBUM,
                            onClick = {
                                model.setSleepTimerEnd(SleepTimerEnd.ALBUM)
                                showStatusHint(albumEnd)
                            }))
                        add(DropdownItem(queueEnd, selected = timerEnd == SleepTimerEnd.QUEUE,
                            onClick = {
                                model.setSleepTimerEnd(SleepTimerEnd.QUEUE)
                                showStatusHint(queueEnd)
                            }))
                        add(DropdownItem(trackEnd, selected = timerEnd == SleepTimerEnd.TRACK,
                            onClick = {
                                model.setSleepTimerEnd(SleepTimerEnd.TRACK)
                                showStatusHint(trackEnd)
                            }))
                        for (minutes in listOf(5, 10, 15, 30, 45, 60, 90, 120)) {
                            add(DropdownItem("$minutes ${tr("minutes", "分钟")}",
                                selected = timerRunning && model.playbackPreferences.sleepMinutes == minutes,
                                onClick = {
                                    model.setSleepTimer(minutes)
                                    showStatusHint(tr("sleep_timer_minutes_hint", "%1\$d 分钟后停止").format(minutes))
                                }))
                        }
                    }),
                    expressive = effectiveExpressive,
                    position = SheetItemPosition.TOP,
                )
                val showLyricSizeInMore = lyricSizeInMoreSheet || singAndTranslationInMoreSheet
                val showVocalSepInMore = vocalSepInMoreSheet
                val speedHasFollowing = singAndTranslationInMoreSheet || showVocalSepInMore || showLyricSizeInMore
                val speeds = listOf(.5f, .75f, 1f, 1.5f, 2f, 3f)
                SheetDropdown(MiuixIcons.Symbol.SearchDevice.toImageVector(), tr("playback_speed", "倍速播放"), speedText(model.playbackSpeed), menuBackdrop,
                    DropdownEntry(speeds.map { speed -> DropdownItem(speedText(speed), selected = speed == model.playbackSpeed, onClick = {
                        model.changePlaybackSpeed(speed)
                        showStatusHint(tr("playback_speed_hint", "倍速 %1\$s").format(speedText(speed)))
                    }) }),
                    expressive = effectiveExpressive,
                    position = if (speedHasFollowing) SheetItemPosition.MIDDLE else SheetItemPosition.BOTTOM)
                if (singAndTranslationInMoreSheet) {
                    val translateIcon = ImageVector.vectorResource(R.drawable.ic_player_translate)
                    val translationSummary = when {
                        model.showTranslation && model.showPronunciation -> tr("translation_summary_both", "翻译与发音已显示")
                        model.showTranslation -> tr("translation_summary_translation", "翻译已显示")
                        model.showPronunciation -> tr("translation_summary_pronunciation", "发音已显示")
                        else -> tr("translation_summary_off", "翻译与发音已关闭")
                    }
                    val translationItems = buildList {
                        add(DropdownItem(
                            if (model.showTranslation) tr("hide_translation", "隐藏翻译") else tr("show_translation", "显示翻译"),
                            selected = model.showTranslation,
                            onClick = { model.lyricsOptions(!model.showTranslation, model.showPronunciation) },
                        ))
                        add(DropdownItem(
                            if (model.showPronunciation) tr("hide_pronunciation", "隐藏发音") else tr("show_pronunciation", "显示发音"),
                            selected = model.showPronunciation,
                            onClick = { model.lyricsOptions(model.showTranslation, !model.showPronunciation) },
                        ))
                        if (model.hasDualTranslationSources) {
                            add(DropdownItem(
                                tr("translation_source_llm", "大模型翻译"),
                                selected = model.lyricTranslationSource == LyricTranslationSource.LLM,
                                onClick = { model.changeLyricTranslationSource(LyricTranslationSource.LLM) },
                            ))
                            add(DropdownItem(
                                tr("translation_source_network", "网络检索"),
                                selected = model.lyricTranslationSource == LyricTranslationSource.NETWORK,
                                onClick = { model.changeLyricTranslationSource(LyricTranslationSource.NETWORK) },
                            ))
                        }
                    }
                    SheetDropdown(
                        icon = translateIcon,
                        title = tr("lyric_translation_options", "翻译与发音"),
                        summary = translationSummary,
                        backdrop = menuBackdrop,
                        entry = DropdownEntry(translationItems),
                        expressive = effectiveExpressive,
                        position = if (showVocalSepInMore || showLyricSizeInMore) SheetItemPosition.MIDDLE else SheetItemPosition.BOTTOM,
                    )
                }
                if (showVocalSepInMore) {
                    val vocalSepIcon = ImageVector.vectorResource(R.drawable.ic_player_mic)
                    val vocalSepItems = buildList {
                        add(DropdownItem(
                            tr("vocal_sep_original", "原声 · 未分离"),
                            selected = !vocalEnabled || abs(vocalStrength - VocalSepManager.CENTER_STRENGTH) <= 0.02f,
                            onClick = { VocalSepManager.setStrength(VocalSepManager.CENTER_STRENGTH) },
                        ))
                        val presets = listOf(100, 75, 50, 25)
                        for (percent in presets) {
                            val target = VocalSepManager.CENTER_STRENGTH + percent / 200f
                            add(DropdownItem(
                                vocalSepSummaryText(target, enabled = true, available = true),
                                selected = vocalEnabled && abs(vocalStrength - target) <= 0.02f,
                                enabled = vocalAvailable,
                                onClick = { VocalSepManager.setStrength(target) },
                            ))
                        }
                        for (percent in presets.asReversed()) {
                            val target = VocalSepManager.CENTER_STRENGTH - percent / 200f
                            add(DropdownItem(
                                vocalSepSummaryText(target, enabled = true, available = true),
                                selected = vocalEnabled && abs(vocalStrength - target) <= 0.02f,
                                enabled = vocalAvailable,
                                onClick = { VocalSepManager.setStrength(target) },
                            ))
                        }
                    }
                    SheetDropdown(
                        icon = vocalSepIcon,
                        title = tr("vocal_sep_title", "人声与伴奏分离"),
                        summary = vocalSepSummaryText(vocalStrength, vocalEnabled, vocalAvailable),
                        backdrop = menuBackdrop,
                        entry = DropdownEntry(vocalSepItems),
                        expressive = effectiveExpressive,
                        position = if (showLyricSizeInMore) SheetItemPosition.MIDDLE else SheetItemPosition.BOTTOM,
                    )
                }
                if (showLyricSizeInMore) {
                    SheetDropdown(
                        icon = MiuixIcons.Symbol.EditSubtitle.toImageVector(),
                        title = tr("lyrics_size", "歌词大小"),
                        summary = lyricSizeLabel(model.lyricSize),
                        backdrop = menuBackdrop,
                        entry = DropdownEntry(LyricSize.entries.map { size ->
                            DropdownItem(
                                lyricSizeLabel(size),
                                selected = size == model.lyricSize,
                                onClick = { model.changeLyricSize(size) },
                            )
                        }),
                        expressive = effectiveExpressive,
                        position = SheetItemPosition.BOTTOM,
                    )
                }
            }
        }
        // 固定在面板顶部，不随内容滚动；外层播放页还会再绘制一份顶层胶囊，关闭面板后仍可见。
        AnimatedVisibility(
            visible = statusHintVisible,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp).zIndex(2f),
            enter = fadeIn(AuraMotion.scaledTween(220, easing = FastOutSlowInEasing)) +
                slideInVertically(AuraMotion.scaledTween(220, easing = FastOutSlowInEasing)) { -it / 2 },
            exit = fadeOut(AuraMotion.scaledTween(220, easing = FastOutSlowInEasing)) +
                slideOutVertically(AuraMotion.scaledTween(220, easing = FastOutSlowInEasing)) { -it / 2 },
        ) {
            PlayerStatusCapsule(
                text = statusHintText,
                model = model,
                backdrop = menuBackdrop,
                aliveMaterial = false,
                foreground = effectiveExpressive?.onSurface ?: foreground,
                fallbackBackground = effectiveExpressive?.surfaceContainerHigh ?: Color.White.copy(alpha = 0.82f),
            )
        }
        }
        }
    }
    if (!song.cloud) {
        AudioInfoDialog(
            song = song,
            show = audioInfoOpen,
            playingFormat = model.audioFormat.takeIf { model.current?.key == song.key },
            onDismissRequest = { audioInfoOpen = false },
        )
    }

}

/**
 * 播放器更多面板的两段式底部面板：
 * - 打开时只展开约半屏，顶部停在封面页歌名附近，仍能看到上方封面；
 * - 上滑面板/内容继续展开到接近全屏，下滑先收回半屏，再下滑/点遮罩/返回关闭。
 */
@Composable
private fun TwoDetentPlayerSheet(
    show: Boolean,
    onDismissRequest: () -> Unit,
    sheetModifier: Modifier,
    shape: Shape,
    scrollState: ScrollState,
    dragHandleColor: Color,
    content: @Composable () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var rendered by remember { mutableStateOf(show) }
    val slide = remember { Animatable(0f) }
    // 拖拽途中直接写普通状态（不再每个 pointer 事件 launch 一个协程），弹簧只负责松手归位。
    var detent by remember { mutableFloatStateOf(0f) }
    var settleJob by remember { mutableStateOf<Job?>(null) }
    var dragDownAccum by remember { mutableFloatStateOf(0f) }
    var dragOnlyCollapsing by remember { mutableStateOf(false) }
    fun settleDetentTo(target: Float) {
        settleJob?.cancel()
        settleJob = scope.launch {
            animate(
                initialValue = detent,
                targetValue = target.coerceIn(0f, 1f),
                animationSpec = spring(dampingRatio = 0.86f, stiffness = 430f),
            ) { value, _ -> detent = value }
        }
    }
    LaunchedEffect(show) {
        if (show) {
            settleJob?.cancel()
            rendered = true
            detent = 0f
            slide.snapTo(0f)
            slide.animateTo(1f, tween(280, easing = FastOutSlowInEasing))
        } else if (rendered) {
            slide.animateTo(0f, tween(200, easing = FastOutSlowInEasing))
            rendered = false
        }
    }
    if (!rendered) return
    val visibleState = remember { mutableStateOf(false) }
    SideEffect { visibleState.value = rendered }
    BackHandler(enabled = true) { onDismissRequest() }
    DialogLayout(
        visible = visibleState,
        enableWindowDim = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
        enableAutoLargeScreen = false,
        renderInRootScaffold = true,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val maxHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            // 半屏高度：从屏幕中部展开，正好到封面页歌名附近；继续上滑再扩到全屏。
            val collapsedHeightPx = maxHeightPx * 0.50f
            val expandedHeightPx = (maxHeightPx - with(density) { 48.dp.toPx() }).coerceAtLeast(collapsedHeightPx)
            val rangePx = (expandedHeightPx - collapsedHeightPx).coerceAtLeast(1f)
            val nested = remember(rangePx, collapsedHeightPx, scrollState) {
                object : NestedScrollConnection {
                    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                        // 手指上滑：先把半屏面板继续展开，完全展开后再让列表滚动。
                        if (available.y < 0f && detent < 1f) {
                            settleJob?.cancel()
                            val before = detent
                            val after = (before - available.y / rangePx).coerceIn(0f, 1f)
                            val consumed = (after - before) * rangePx
                            if (consumed > 0f) {
                                detent = after
                                return Offset(0f, -consumed)
                            }
                        }
                        // 在内容顶部继续下拉才收回面板，避免列表中途下滑被误判。
                        if (available.y > 0f && detent > 0f && scrollState.value == 0) {
                            settleJob?.cancel()
                            val before = detent
                            val after = (before - available.y / rangePx).coerceIn(0f, 1f)
                            val consumed = (before - after) * rangePx
                            if (consumed > 0f) {
                                detent = after
                                return Offset(0f, consumed)
                            }
                        }
                        return Offset.Zero
                    }
                    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                        if (available.y > 0f && detent > 0f && scrollState.value == 0) {
                            settleJob?.cancel()
                            val before = detent
                            val after = (before - available.y / rangePx).coerceIn(0f, 1f)
                            val used = (before - after) * rangePx
                            if (used > 0f) {
                                detent = after
                                return Offset(0f, used)
                            }
                        }
                        return Offset.Zero
                    }
                }
            }
            fun settleDetent() {
                if (dragOnlyCollapsing && detent <= 0.01f && dragDownAccum > collapsedHeightPx * 0.16f) {
                    dragDownAccum = 0f
                    dragOnlyCollapsing = false
                    onDismissRequest()
                    return
                }
                dragDownAccum = 0f
                dragOnlyCollapsing = false
                settleDetentTo(if (detent > 0.36f) 1f else 0f)
            }
            // 遮罩：点击关闭；alpha 在绘制层读取，展开动画期间不触发整棵面板重组。
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 0.32f * slide.value.coerceIn(0f, 1f) }
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest,
                    ),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    // 高度和上滑位移都在 layout 阶段读取动画值：拖拽/展开只重排这个浮层面板，不重组菜单内容。
                    .layout { measurable, constraints ->
                        val fraction = detent.coerceIn(0f, 1f)
                        val heightPx = (collapsedHeightPx + (expandedHeightPx - collapsedHeightPx) * fraction)
                            .roundToInt()
                            .coerceIn(0, constraints.maxHeight)
                        val placeable = measurable.measure(
                            constraints.copy(minHeight = heightPx, maxHeight = heightPx),
                        )
                        val y = ((1f - slide.value.coerceIn(0f, 1f)) * expandedHeightPx).roundToInt()
                        layout(placeable.width, placeable.height) {
                            placeable.place(0, y)
                        }
                    }
                    .clip(shape)
                    .then(sheetModifier)
                    .then(
                        // 空白面板区域拦截点击，避免穿透到遮罩。
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {},
                        )
                    )
                    .nestedScroll(nested),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .pointerInput(rangePx, collapsedHeightPx) {
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        settleJob?.cancel()
                                        dragDownAccum = 0f
                                        dragOnlyCollapsing = detent <= 0.001f
                                    },
                                    onVerticalDrag = { change, dragAmount ->
                                        change.consume()
                                        val before = detent
                                        val next = (before - dragAmount / rangePx).coerceIn(0f, 1f)
                                        if (dragAmount > 0f && before <= 0.001f) {
                                            dragDownAccum += dragAmount
                                            dragOnlyCollapsing = true
                                        } else if (dragAmount < 0f) {
                                            dragOnlyCollapsing = false
                                        }
                                        if (next != before) detent = next
                                    },
                                    onDragEnd = { settleDetent() },
                                    onDragCancel = {
                                        settleDetentTo(if (detent > 0.36f) 1f else 0f)
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(dragHandleColor),
                        )
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        content()
                    }
                }
            }
        }
    }
}

/** 倍速/定时等临时反馈胶囊：播放页与操作面板共用同一套固定玻璃外观。 */
@Composable
internal fun PlayerStatusCapsule(
    text: String,
    model: AuraViewModel,
    modifier: Modifier = Modifier,
    foreground: Color = MiuixTheme.colorScheme.onSurface,
    fallbackBackground: Color = MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = .92f),
    backdrop: KyantBackdrop? = null,
    miuixBackdrop: MiuixBackdrop? = null,
    aliveMaterial: Boolean = true,
) {
    val shape = RoundedCornerShape(999.dp)
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    Text(
        text = text,
        modifier = modifier
            .then(
                statusCapsuleMaterial(
                    navigationStyle = model.settings.value.navigation,
                    shape = shape,
                    fallbackBackground = fallbackBackground,
                    dark = dark,
                    aliveMaterial = aliveMaterial,
                    backdrop = backdrop,
                    miuixBackdrop = miuixBackdrop,
                ),
            )
            .padding(horizontal = 13.dp, vertical = 7.dp),
        color = foreground,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
    )
}

internal fun qualityDropdownItems(
    levels: List<CloudQuality>,
    selected: StreamQuality,
    label: (CloudQuality) -> String,
    onSelected: (CloudQuality) -> Unit,
): List<DropdownItem> = canonicalQualityOrder(levels).map { level ->
    DropdownItem(label(level), selected = level.quality == selected, onClick = { onSelected(level) })
}

internal fun cloudQualityText(value: CloudQuality, stream: StreamInfo? = null, format: androidx.media3.common.Format? = null, isQq: Boolean = false, isKugou: Boolean = false): String {
    var audio = value.audio
    if (stream != null) audio = audio.copy(codec = stream.codec.ifBlank { audio.codec }, sampleRate = stream.sampleRate.takeIf { it > 0 } ?: audio.sampleRate,
        bitrate = stream.bitrate.takeIf { it > 0 } ?: audio.bitrate, bits = stream.bits.takeIf { it > 0 } ?: audio.bits).withFormat(format)
    return buildList {
        add(qualityName(value.quality, isQq, isKugou)); if (audio.codec.isNotBlank()) add(audio.codec.uppercase())
        val specs = buildList {
            if (audio.sampleRate > 0) add("${java.text.DecimalFormat("0.###").format(audio.sampleRate / 1000.0)} ${tr("khz", "kHz")}")
            if (audio.bits > 0) add("${audio.bits}-${tr("bit", "bit")}")
            if (audio.bitrate > 0) add("${audio.bitrate / 1000}${tr("kbps", "kb/s")}")
        }
        if (specs.isNotEmpty()) add(specs.joinToString(" / "))
    }.joinToString(" · ")
}

internal fun cloudDownloadText(value: CloudQuality, song: btm.m.auraplayer.data.Song): String {
    val bytes = if (value.audio.bitrate > 0 && song.duration > 0)
        value.audio.bitrate.toLong() * song.duration / 1000L / 8L else 0L
    val size = if (bytes > 0) String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f)) else "—"
    return "${qualityName(value.quality, song.isQq, song.isKugou)} · $size"
}
internal fun timerText(ms: Long) = "${(ms + 999) / 60_000}:${((ms + 999) / 1000 % 60).toString().padStart(2, '0')}"
internal fun speedText(speed: Float) = speed.toString().removeSuffix(".0") + "×"
